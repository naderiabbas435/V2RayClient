package com.rayclient.v2ray.parser

import android.os.Build
import android.util.Base64
import com.rayclient.v2ray.model.V2RayConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed class NpvInspectResult {
    data class Open(val configs: List<V2RayConfig>) : NpvInspectResult()
    data class AppLocked(val reason: String) : NpvInspectResult()
    data object NeedsPassword : NpvInspectResult()
    data class Error(val message: String) : NpvInspectResult()
}

object NpvContainerParser {

    fun isNpvFile(fileName: String, bytes: ByteArray): Boolean {
        if (fileName.endsWith(".npvt", ignoreCase = true) || fileName.endsWith(".npvs", ignoreCase = true)) {
            return true
        }
        val head = bytes.take(16).toByteArray().toString(StandardCharsets.UTF_8)
        return head.startsWith("NPVO1") || head.startsWith("NPVT1") || head.startsWith("NPVTSUB1") || head.startsWith("npvs1:")
    }

    fun inspect(bytes: ByteArray, fileName: String = ""): NpvInspectResult {
        if (bytes.isEmpty()) return NpvInspectResult.Error("Empty NPV file")

        val rawText = bytes.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trim()
        val head = bytes.take(16).toByteArray().toString(StandardCharsets.UTF_8)

        // 1. Check proprietary NPVT1 / NPVTSUB1 white-box headers
        if (head.startsWith("NPVT1") || head.startsWith("NPVTSUB1")) {
            return NpvInspectResult.AppLocked(
                "This file uses NPV Tunnel's proprietary white-box encryption (NPVT1) and is locked to the official NPV Tunnel app. Export as NPVO1 or use a password-protected file."
            )
        }

        // 2. Check binary NPVS Gen-1 / Gen-2 envelopes (version byte 0, 1, 5 with non-printable payload)
        if (fileName.endsWith(".npvs", ignoreCase = true) && bytes.size > 16) {
            val firstByte = bytes[0].toInt() and 0xFF
            val printableCount = bytes.take(32).count { b ->
                val v = b.toInt() and 0xFF
                v in 9..13 || v in 32..126
            }
            if ((firstByte == 0 || firstByte == 1 || firstByte == 5) && printableCount < 20) {
                return NpvInspectResult.NeedsPassword
            }
        }

        // 3. Try open NPVO1 / npvs1: / JSON / Base64 / plain URIs
        val openConfigs = tryExtractOpenConfigs(rawText, fileName)
        if (openConfigs.isNotEmpty()) {
            return NpvInspectResult.Open(openConfigs)
        }

        // 4. Try gzip/zlib compressed open payload
        val decompressed = tryDecompress(bytes)
        if (decompressed != null) {
            val decText = decompressed.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trim()
            val decConfigs = tryExtractOpenConfigs(decText, fileName)
            if (decConfigs.isNotEmpty()) {
                return NpvInspectResult.Open(decConfigs)
            }
        }

        // 5. Encrypted binary container -> prompt for password
        return NpvInspectResult.NeedsPassword
    }

    fun unlockWithPassword(bytes: ByteArray, password: String, fileName: String = ""): NpvInspectResult {
        if (password.isBlank()) return NpvInspectResult.Error("Password cannot be empty")

        val textCandidate = bytes.toString(StandardCharsets.UTF_8).trim()
        val rawBlob = if (textCandidate.matches(Regex("^[A-Za-z0-9+/=\\r\\n_-]{24,}$"))) {
            try {
                Base64.decode(textCandidate.replace("-", "+").replace("_", "/"), Base64.DEFAULT)
            } catch (_: Exception) {
                bytes
            }
        } else {
            bytes
        }

        val candidates = mutableListOf<ByteArray>()
        candidates.add(rawBlob)
        if (rawBlob !== bytes) candidates.add(bytes)

        for (blob in candidates) {
            // Try common PBKDF2-HMAC-SHA256 layouts:
            // Layout A: [16B salt][12B IV][ciphertext+tag] (AES-GCM)
            // Layout B: [16B salt][16B IV][ciphertext] (AES-CBC / AES-CTR)
            // Layout C: [8B header/version][16B salt][12B IV][ciphertext]
            val offsets = listOf(0, 4, 8, 12, 16)
            val iterations = listOf(10000, 100000, 1000, 65536)

            for (off in offsets) {
                if (blob.size <= off + 32) continue
                val salt = blob.copyOfRange(off, off + 16)
                for (iter in iterations) {
                    val keyBytes = derivePbkdf2(password, salt, iter, 32) ?: continue
                    val keySpec = SecretKeySpec(keyBytes, "AES")

                    // AES-GCM (12B IV)
                    if (blob.size > off + 28) {
                        val iv12 = blob.copyOfRange(off + 16, off + 28)
                        val ct = blob.copyOfRange(off + 28, blob.size)
                        decryptAesGcm(keySpec, iv12, ct)?.let { plain ->
                            val parsed = parseDecryptedBytes(plain, fileName)
                            if (parsed.isNotEmpty()) return NpvInspectResult.Open(parsed)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            decryptChaCha20(keyBytes, iv12, ct)?.let { plain ->
                                val parsed = parseDecryptedBytes(plain, fileName)
                                if (parsed.isNotEmpty()) return NpvInspectResult.Open(parsed)
                            }
                        }
                    }

                    // AES-CBC / AES-CTR (16B IV)
                    if (blob.size > off + 32) {
                        val iv16 = blob.copyOfRange(off + 16, off + 32)
                        val ct = blob.copyOfRange(off + 32, blob.size)
                        for (mode in listOf("AES/CBC/PKCS5Padding", "AES/CTR/NoPadding")) {
                            decryptAes(mode, keySpec, iv16, ct)?.let { plain ->
                                val parsed = parseDecryptedBytes(plain, fileName)
                                if (parsed.isNotEmpty()) return NpvInspectResult.Open(parsed)
                            }
                        }
                    }
                }
            }
        }

        return NpvInspectResult.Error("Incorrect password or unsupported NPV encryption format.")
    }

    private fun parseDecryptedBytes(plain: ByteArray, fileName: String): List<V2RayConfig> {
        val text = plain.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trim()
        val direct = tryExtractOpenConfigs(text, fileName)
        if (direct.isNotEmpty()) return direct
        val decomp = tryDecompress(plain) ?: return emptyList()
        return tryExtractOpenConfigs(decomp.toString(StandardCharsets.UTF_8).trim(), fileName)
    }

    private fun tryExtractOpenConfigs(rawText: String, fileName: String): List<V2RayConfig> {
        if (rawText.isBlank()) return emptyList()
        val baseName = fileName.substringAfterLast('/').removeSuffix(".npvt").removeSuffix(".npvs").trim()
        val cleaned = rawText
            .removePrefix("NPVO1:")
            .removePrefix("NPVO1")
            .trim()

        // Try direct JSON object or array
        val jsonConfigs = extractFromJsonText(cleaned, baseName)
        if (jsonConfigs.isNotEmpty()) return jsonConfigs.map { it.copy(containerType = "NPV") }

        // Try Base64 decoding
        if (cleaned.length >= 16 && !cleaned.contains("://") && !cleaned.startsWith("{")) {
            val b64 = try {
                Base64.decode(cleaned.replace("-", "+").replace("_", "/"), Base64.DEFAULT)
                    .toString(StandardCharsets.UTF_8).trim()
            } catch (_: Exception) {
                ""
            }
            if (b64.isNotBlank()) {
                val b64Json = extractFromJsonText(b64, baseName)
                if (b64Json.isNotEmpty()) return b64Json.map { it.copy(containerType = "NPV") }
                val b64Lines = V2RayConfigParser.parseMultiple(b64, baseName)
                if (b64Lines.isNotEmpty()) return b64Lines.map { it.copy(containerType = "NPV") }
            }
        }

        // Try direct URI lines (vless://, vmess://, trojan://, ss://, socks://, npvs1:...)
        val uriLines = cleaned.lines()
            .map { it.trim().removePrefix("npvs1:") }
            .filter { it.isNotBlank() }
            .joinToString("\n")
        val direct = V2RayConfigParser.parseMultiple(uriLines, baseName)
        return direct.map { it.copy(containerType = "NPV") }
    }

    private fun extractFromJsonText(text: String, fallbackName: String): List<V2RayConfig> {
        val t = text.trim()
        val results = mutableListOf<V2RayConfig>()
        if (t.startsWith("{")) {
            try {
                val obj = JSONObject(t)
                // Full Xray JSON config
                if (obj.has("outbounds")) {
                    V2RayConfigParser.parseSingleUri(t)?.let {
                        results.add(it.copy(remark = fallbackName.ifBlank { it.remark }))
                    }
                    return results
                }
                // NapsternetV JSON wrapper: configs / servers / profiles / links / v2rayConfig
                for (key in listOf("configs", "servers", "profiles", "links", "items")) {
                    val arr = obj.optJSONArray(key)
                    if (arr != null) {
                        results.addAll(extractFromJsonArray(arr, fallbackName))
                    }
                }
                for (strKey in listOf("v2rayConfig", "xrayConfig", "config", "link", "uri", "payload")) {
                    val s = obj.optString(strKey, "").trim()
                    if (s.isNotBlank()) {
                        results.addAll(tryExtractOpenConfigs(s, fallbackName))
                    }
                }
                // Single NapsternetV node JSON (protocol/address/port/id)
                if (results.isEmpty() && obj.has("protocol") && obj.has("address")) {
                    val uri = buildUriFromNpvNode(obj)
                    if (uri.isNotBlank()) {
                        V2RayConfigParser.parseSingleUri(uri)?.let { results.add(it) }
                    }
                }
            } catch (_: Exception) {
            }
        } else if (t.startsWith("[")) {
            try {
                results.addAll(extractFromJsonArray(JSONArray(t), fallbackName))
            } catch (_: Exception) {
            }
        }
        return results
    }

    private fun extractFromJsonArray(arr: JSONArray, fallbackName: String): List<V2RayConfig> {
        val out = mutableListOf<V2RayConfig>()
        for (i in 0 until arr.length()) {
            val item = arr.opt(i)
            when (item) {
                is String -> out.addAll(tryExtractOpenConfigs(item, fallbackName))
                is JSONObject -> out.addAll(extractFromJsonText(item.toString(), fallbackName))
            }
        }
        return out
    }

    private fun buildUriFromNpvNode(obj: JSONObject): String {
        val proto = obj.optString("protocol", "").lowercase()
        val addr = obj.optString("address", obj.optString("host", ""))
        val port = obj.optInt("port", 443)
        val id = obj.optString("id", obj.optString("uuid", obj.optString("password", "")))
        val remark = obj.optString("remark", obj.optString("name", "NPV Server"))
        if (addr.isBlank() || id.isBlank()) return ""
        return when (proto) {
            "vless" -> "vless://$id@$addr:$port?type=${obj.optString("network", "tcp")}&security=${obj.optString("security", "none")}#$remark"
            "trojan" -> "trojan://$id@$addr:$port?type=${obj.optString("network", "tcp")}#$remark"
            else -> ""
        }
    }

    private fun tryDecompress(bytes: ByteArray): ByteArray? {
        try {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { return it.readBytes() }
        } catch (_: Exception) {
        }
        try {
            InflaterInputStream(ByteArrayInputStream(bytes)).use { return it.readBytes() }
        } catch (_: Exception) {
        }
        return null
    }

    private fun derivePbkdf2(password: String, salt: ByteArray, iterations: Int, keyBytesLen: Int): ByteArray? {
        return try {
            val spec = PBEKeySpec(password.toCharArray(), salt, iterations, keyBytesLen * 8)
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptAesGcm(key: SecretKeySpec, iv: ByteArray, ct: ByteArray): ByteArray? {
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(128, iv))
            cipher.doFinal(ct)
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptAes(transform: String, key: SecretKeySpec, iv: ByteArray, ct: ByteArray): ByteArray? {
        return try {
            val cipher = Cipher.getInstance(transform)
            cipher.init(Cipher.DECRYPT_MODE, key, IvParameterSpec(iv))
            cipher.doFinal(ct)
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptChaCha20(keyBytes: ByteArray, nonce: ByteArray, ct: ByteArray): ByteArray? {
        return try {
            val cipher = Cipher.getInstance("ChaCha20-Poly1305")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "ChaCha20"), IvParameterSpec(nonce))
            cipher.doFinal(ct)
        } catch (_: Exception) {
            null
        }
    }
}
