package com.rayclient.v2ray.parser

import android.util.Base64
import com.rayclient.v2ray.model.V2RayConfig
import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed class NpvImportResult {
    data class Success(val configs: List<V2RayConfig>) : NpvImportResult()
    data class NeedsPassword(
        val fileType: String,
        val fileName: String,
        val rawBytes: ByteArray,
        val hint: String = ""
    ) : NpvImportResult()
    data class Error(val message: String) : NpvImportResult()
}

object NpvContainerParser {

    fun isNpvFile(fileName: String, rawText: String): Boolean {
        val lowerName = fileName.lowercase()
        val trimmed = rawText.trim()
        return lowerName.endsWith(".npvt") ||
            lowerName.endsWith(".npvs") ||
            trimmed.startsWith("NPVT1", ignoreCase = false) ||
            trimmed.startsWith("NPVTSUB1", ignoreCase = false) ||
            trimmed.startsWith("NPVO1", ignoreCase = false) ||
            trimmed.startsWith("NPVS", ignoreCase = false) ||
            trimmed.startsWith("NPVT-ENC:", ignoreCase = true) ||
            trimmed.startsWith("NPVS-ENC:", ignoreCase = true) ||
            trimmed.contains(""npvs1:")
    }

    fun inspectAndParse(fileName: String, rawBytes: ByteArray): NpvImportResult {
        val fileType = if (fileName.lowercase().endsWith(".npvt")) "NPVT" else "NPVS"
        val displayBase = fileName.substringBeforeLast('.').ifBlank { fileType }
        val text = rawBytes.toString(StandardCharsets.UTF_8).trim()

        // 1. Check for explicit password-protected JSON or prefixed containers
        if (looksPasswordProtected(text, rawBytes)) {
            return NpvImportResult.NeedsPassword(
                fileType = fileType,
                fileName = fileName,
                rawBytes = rawBytes,
                hint = "This $fileType file is password/code protected."
            )
        }

        // 2. Try parsing open NPVO1 / JSON / Base64 / share links
        val openConfigs = tryExtractOpenConfigs(text, fileType, displayBase, locked = false)
        if (openConfigs.isNotEmpty()) {
            return NpvImportResult.Success(openConfigs)
        }

        // 3. Legacy NPVT1 / NPVTSUB1 or binary NPVS container: prompt for password/code if locked
        if (text.startsWith("NPVT1") || text.startsWith("NPVTSUB1") || text.startsWith("NPVS") ||
            rawBytes.any { it < 0x09 }
        ) {
            return NpvImportResult.NeedsPassword(
                fileType = fileType,
                fileName = fileName,
                rawBytes = rawBytes,
                hint = "Enter the password or unlock code for $fileName."
            )
        }

        return NpvImportResult.Error("Unsupported or corrupted $fileType file.")
    }

    fun decryptWithPassword(
        fileType: String,
        fileName: String,
        rawBytes: ByteArray,
        password: String
    ): NpvImportResult {
        if (password.isEmpty()) {
            return NpvImportResult.Error("Please enter a password or code.")
        }
        val displayBase = fileName.substringBeforeLast('.').ifBlank { fileType }
        val text = rawBytes.toString(StandardCharsets.UTF_8).trim()

        // Try JSON encrypted container: {"salt":..., "iv":..., "data":..., "iterations":...}
        if (text.startsWith("{")) {
            val decrypted = tryDecryptJsonEnvelope(text, password)
            if (decrypted != null) {
                val cfgs = tryExtractOpenConfigs(decrypted, fileType, displayBase, locked = true)
                if (cfgs.isNotEmpty()) return NpvImportResult.Success(cfgs)
            }
            return NpvImportResult.Error("Incorrect password or code. Please try again.")
        }

        // Try prefixed encrypted container: NPVS-ENC:<base64> or NPVT-ENC:<base64>
        if (text.startsWith("NPVS-ENC:", ignoreCase = true) || text.startsWith("NPVT-ENC:", ignoreCase = true)) {
            val payloadB64 = text.substringAfter(":").trim()
            val decoded = runCatching { Base64.decode(payloadB64, Base64.DEFAULT) }.getOrNull()
            if (decoded != null) {
                val decrypted = tryDecryptSaltedBlob(decoded, password)
                if (decrypted != null) {
                    val cfgs = tryExtractOpenConfigs(decrypted, fileType, displayBase, locked = true)
                    if (cfgs.isNotEmpty()) return NpvImportResult.Success(cfgs)
                }
            }
            return NpvImportResult.Error("Incorrect password or code. Please try again.")
        }

        // Try OpenSSL "Salted__" format or generic PBKDF2 [16-byte salt][12-byte iv][ciphertext+tag]
        val rawDecoded = runCatching { Base64.decode(text, Base64.DEFAULT) }.getOrNull() ?: rawBytes
        val decryptedBlob = tryDecryptSaltedBlob(rawDecoded, password)
        if (decryptedBlob != null) {
            val cfgs = tryExtractOpenConfigs(decryptedBlob, fileType, displayBase, locked = true)
            if (cfgs.isNotEmpty()) return NpvImportResult.Success(cfgs)
        }

        if (text.startsWith("NPVT1") || text.startsWith("NPVTSUB1")) {
            return NpvImportResult.Error("Incorrect code, or this NPVT1 file uses a proprietary NapsternetV app-locked key.")
        }

        return NpvImportResult.Error("Incorrect password or code. Please try again.")
    }

    private fun looksPasswordProtected(text: String, rawBytes: ByteArray): Boolean {
        if (text.startsWith("NPVS-ENC:", ignoreCase = true) || text.startsWith("NPVT-ENC:", ignoreCase = true)) {
            return true
        }
        if (text.startsWith("{")) {
            val obj = runCatching { JSONObject(text) }.getOrNull() ?: return false
            if (obj.optBoolean("encrypted", false) || obj.optBoolean("locked", false) ||
                (obj.has("salt") && obj.has("data")) || (obj.has("iv") && obj.has("ciphertext"))
            ) {
                return true
            }
        }
        if (text.startsWith("U2FsdGVkX1")) return true // Base64 "Salted__"
        if (rawBytes.size > 16 && rawBytes.copyOfRange(0, 8).contentEquals("Salted__".toByteArray())) return true
        return false
    }

    private fun tryDecryptJsonEnvelope(jsonText: String, password: String): String? {
        return try {
            val obj = JSONObject(jsonText)
            val saltStr = obj.optString("salt", "")
            val ivStr = obj.optString("iv", obj.optString("nonce", ""))
            val dataStr = obj.optString("data", obj.optString("ciphertext", ""))
            val iterations = obj.optInt("iterations", 100000).coerceIn(1000, 500000)
            val algo = obj.optString("cipher", "AES-GCM").uppercase()
            if (saltStr.isEmpty() || ivStr.isEmpty() || dataStr.isEmpty()) return null

            val salt = Base64.decode(saltStr, Base64.DEFAULT)
            val iv = Base64.decode(ivStr, Base64.DEFAULT)
            val cipherBytes = Base64.decode(dataStr, Base64.DEFAULT)

            val keyBytes = derivePbkdf2(password, salt, iterations, 256)
            val keySpec = SecretKeySpec(keyBytes, "AES")

            val plain = if (algo.contains("CBC")) {
                val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
                c.init(Cipher.DECRYPT_MODE, keySpec, IvParameterSpec(iv))
                c.doFinal(cipherBytes)
            } else {
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
                c.doFinal(cipherBytes)
            }
            String(plain, StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun tryDecryptSaltedBlob(blob: ByteArray, password: String): String? {
        // Format A: [16-byte salt][12-byte GCM IV][ciphertext + 16-byte tag]
        if (blob.size > 44) {
            val res = runCatching {
                val salt = blob.copyOfRange(0, 16)
                val iv = blob.copyOfRange(16, 28)
                val ct = blob.copyOfRange(28, blob.size)
                val key = SecretKeySpec(derivePbkdf2(password, salt, 100000, 256), "AES")
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
                String(c.doFinal(ct), StandardCharsets.UTF_8)
            }.getOrNull()
            if (res != null && looksLikeConfigText(res)) return res
        }
        // Format B: OpenSSL "Salted__" + 8-byte salt + AES-256-CBC
        if (blob.size > 32 && blob.copyOfRange(0, 8).contentEquals("Salted__".toByteArray())) {
            val res = runCatching {
                val salt = blob.copyOfRange(8, 16)
                val ct = blob.copyOfRange(16, blob.size)
                val keyAndIv = derivePbkdf2(password, salt, 10000, 384)
                val key = SecretKeySpec(keyAndIv.copyOfRange(0, 32), "AES")
                val iv = IvParameterSpec(keyAndIv.copyOfRange(32, 48))
                val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
                c.init(Cipher.DECRYPT_MODE, key, iv)
                String(c.doFinal(ct), StandardCharsets.UTF_8)
            }.getOrNull()
            if (res != null && looksLikeConfigText(res)) return res
        }
        return null
    }

    private fun derivePbkdf2(password: String, salt: ByteArray, iterations: Int, keyBits: Int): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, keyBits)
        return factory.generateSecret(spec).encoded
    }

    private fun looksLikeConfigText(s: String): Boolean {
        val t = s.trim()
        return t.startsWith("{") || t.contains("vless://") || t.contains("vmess://") ||
            t.contains("trojan://") || t.contains("ss://") || t.contains("socks5://") ||
            t.contains("NPVO1") || t.contains("[Interface]")
    }

    private fun tryExtractOpenConfigs(
        rawText: String,
        containerProtocol: String,
        defaultName: String,
        locked: Boolean
    ): List<V2RayConfig> {
        var text = rawText.trim()
        if (text.startsWith("NPVO1")) {
            val after = text.removePrefix("NPVO1").trim()
            text = if (after.startsWith("{") || after.startsWith("[")) after else decodeB64Text(after)
        }

        // Try direct Base64 decode if not JSON/links yet
        if (!text.startsWith("{") && !text.startsWith("[") &&
            !text.contains("://") && !text.contains("[Interface]")
        ) {
            val b64 = decodeB64Text(text)
            if (looksLikeConfigText(b64)) {
                text = b64.trim()
            }
        }

        val results = mutableListOf<V2RayConfig>()

        // Case 1: JSON object or array (NPVO1 / Xray / container JSON)
        if (text.startsWith("{")) {
            val obj = runCatching { JSONObject(text) }.getOrNull()
            if (obj != null) {
                // Embedded share links list
                val linksArr = obj.optJSONArray("links") ?: obj.optJSONArray("configs") ?: obj.optJSONArray("servers")
                if (linksArr != null) {
                    for (i in 0 until linksArr.length()) {
                        val item = linksArr.opt(i)
                        if (item is String) {
                            V2RayConfigParser.parseSingleUri(item)?.let { cfg ->
                                results.add(wrapAsNpvConfig(cfg, containerProtocol, defaultName, locked))
                            }
                        } else if (item is JSONObject) {
                            val link = item.optString("link", item.optString("uri", ""))
                            if (link.isNotEmpty()) {
                                V2RayConfigParser.parseSingleUri(link)?.let { cfg ->
                                    results.add(wrapAsNpvConfig(cfg, containerProtocol, item.optString("name", defaultName), locked))
                                }
                            } else {
                                V2RayConfigParser.parseSingleUri(item.toString())?.let { cfg ->
                                    results.add(wrapAsNpvConfig(cfg, containerProtocol, defaultName, locked))
                                }
                            }
                        }
                    }
                }
                // Single Xray JSON
                if (results.isEmpty() && obj.has("outbounds")) {
                    V2RayConfigParser.parseSingleUri(text)?.let { cfg ->
                        results.add(wrapAsNpvConfig(cfg, containerProtocol, defaultName, locked))
                    }
                }
            }
        }

        // Case 2: Standard URI lines inside container
        if (results.isEmpty()) {
            val parsed = V2RayConfigParser.parseMultiple(text, defaultName)
            parsed.forEach { cfg ->
                results.add(wrapAsNpvConfig(cfg, containerProtocol, defaultName, locked))
            }
        }

        return results
    }

    private fun wrapAsNpvConfig(
        inner: V2RayConfig,
        containerProtocol: String,
        defaultName: String,
        locked: Boolean
    ): V2RayConfig {
        val lockText = if (locked) "Unlocked • ${inner.protocol}" else "Open • ${inner.protocol}"
        return inner.copy(
            remark = if (inner.remark.isBlank() || inner.remark == "${inner.address}:${inner.port}") defaultName else inner.remark,
            protocol = containerProtocol,
            transport = "${inner.protocol} • ${inner.transport}".trim(' ', '•'),
            extraMeta = lockText,
            isLockedContainer = locked
        )
    }

    private fun decodeB64Text(input: String): String {
        return try {
            val clean = input.trim().replace("-", "+").replace("_", "/")
            val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
            String(Base64.decode(padded, Base64.DEFAULT), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}
