package com.rayclient.v2ray.parser

import android.content.Context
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
    data class Open(val configs: List<V2RayConfig>, val creatorMessage: String = "") : NpvInspectResult()
    data class AppLocked(val reason: String) : NpvInspectResult()
    data class NeedsPassword(val creatorMessage: String = "") : NpvInspectResult()
    data class Error(val message: String) : NpvInspectResult()
}

object NpvContainerParser {

    fun isNpvFile(fileName: String, bytes: ByteArray): Boolean {
        if (fileName.endsWith(".npvt", ignoreCase = true) || fileName.endsWith(".npvs", ignoreCase = true)) {
            return true
        }
        val head = bytes.take(16).toByteArray().toString(StandardCharsets.UTF_8)
        return head.startsWith("NPVO1") ||
            head.startsWith("NPVT1") ||
            head.startsWith("NPVTSUB1") ||
            head.startsWith("NPVS") ||
            head.startsWith("TlBWUw") ||
            head.startsWith("npvs1:")
    }

    fun inspect(context: Context, bytes: ByteArray, fileName: String = ""): NpvInspectResult {
        if (bytes.isEmpty()) return NpvInspectResult.Error("Empty NPV file")
        val baseName = fileName.substringAfterLast('/').removeSuffix(".npvt").removeSuffix(".npvs").trim()

        // 1. Try full White-Box AES + NPVS Gen-1/Gen-2 + NPVO1 decryptor first
        when (val wb = NpvWhiteBoxDecryptor.decrypt(context, bytes)) {
            is NpvDecryptOutcome.Success -> {
                val parsed = parseExtractedOutcome(wb, baseName)
                if (parsed.isNotEmpty()) {
                    return NpvInspectResult.Open(parsed, wb.creatorMessage)
                }
            }
            is NpvDecryptOutcome.NeedsPassword -> {
                return NpvInspectResult.NeedsPassword(wb.creatorMessage)
            }
            is NpvDecryptOutcome.Failure -> {
                val head = bytes.take(16).toByteArray().toString(StandardCharsets.UTF_8)
                if (head.startsWith("NPVT1") || head.startsWith("NPVTSUB1")) {
                    return NpvInspectResult.Error(wb.reason)
                }
            }
        }

        // 2. Try open JSON / Base64 / URI / gzip fallback
        val rawText = bytes.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trim()
        val openConfigs = tryExtractOpenConfigs(rawText, fileName)
        if (openConfigs.isNotEmpty()) {
            return NpvInspectResult.Open(openConfigs)
        }

        val decompressed = tryDecompress(bytes)
        if (decompressed != null) {
            val decText = decompressed.toString(StandardCharsets.UTF_8).removePrefix("\uFEFF").trim()
            val decConfigs = tryExtractOpenConfigs(decText, fileName)
            if (decConfigs.isNotEmpty()) {
                return NpvInspectResult.Open(decConfigs)
            }
        }

        return NpvInspectResult.NeedsPassword()
    }

    fun unlockWithPassword(context: Context, bytes: ByteArray, password: String, fileName: String = ""): NpvInspectResult {
        if (password.isBlank()) return NpvInspectResult.Error("Password cannot be empty")
        val baseName = fileName.substringAfterLast('/').removeSuffix(".npvt").removeSuffix(".npvs").trim()

        // 1. Try NPVS Gen-1 / Gen-2 password unwrap via NpvWhiteBoxDecryptor
        when (val wb = NpvWhiteBoxDecryptor.decrypt(context, bytes, password)) {
            is NpvDecryptOutcome.Success -> {
                val parsed = parseExtractedOutcome(wb, baseName)
                if (parsed.isNotEmpty()) {
                    return NpvInspectResult.Open(parsed, wb.creatorMessage)
                }
            }
            is NpvDecryptOutcome.Failure -> {
                if (bytes.size >= 4 && bytes[0] == 'N'.code.toByte() && bytes[1] == 'P'.code.toByte() &&
                    bytes[2] == 'V'.code.toByte() && bytes[3] == 'S'.code.toByte()
                ) {
                    return NpvInspectResult.Error(wb.reason)
                }
            }
            is NpvDecryptOutcome.NeedsPassword -> return NpvInspectResult.NeedsPassword(wb.creatorMessage)
        }

        // 2. Fallback generic PBKDF2-HMAC-SHA256 layouts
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

        val candidates = if (rawBlob !== bytes) listOf(rawBlob, bytes) else listOf(bytes)
        for (blob in candidates) {
            val offsets = listOf(0, 4, 8, 12, 16)
            val iterations = listOf(10000, 100000, 1000, 65536)
            for (off in offsets) {
                if (blob.size <= off + 32) continue
                val salt = blob.copyOfRange(off, off + 16)
                for (iter in iterations) {
                    val keyBytes = derivePbkdf2(password, salt, iter, 32) ?: continue
                    val keySpec = SecretKeySpec(keyBytes, "AES")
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

    private fun parseExtractedOutcome(outcome: NpvDecryptOutcome.Success, baseName: String): List<V2RayConfig> {
        val results = mutableListOf<V2RayConfig>()
        for (link in outcome.links) {
            V2RayConfigParser.parseSingleUri(link)?.let { cfg ->
                results.add(cfg.copy(containerType = "NPV"))
            } ?: run {
                V2RayConfigParser.parseMultiple(link, baseName).forEach { cfg ->
                    results.add(cfg.copy(containerType = "NPV"))
                }
            }
        }
        if (results.isEmpty()) {
            for (blk in outcome.rawBlocks) {
                results.addAll(tryExtractOpenConfigs(blk, baseName))
            }
        }
        return results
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
        val cleaned = NpvWhiteBoxDecryptor.decodeSentinels(
            rawText.removePrefix("NPVO1:").removePrefix("NPVO1").trim()
        )

        val wbLinks = NpvWhiteBoxDecryptor.extractLinksFromAnyText(cleaned)
        if (wbLinks.isNotEmpty()) {
            val parsed = wbLinks.mapNotNull { V2RayConfigParser.parseSingleUri(it) }
            if (parsed.isNotEmpty()) return parsed.map { it.copy(containerType = "NPV") }
        }

        if (cleaned.length >= 16 && !cleaned.contains("://") && !cleaned.startsWith("{")) {
            val b64 = try {
                Base64.decode(cleaned.replace("-", "+").replace("_", "/"), Base64.DEFAULT)
                    .toString(StandardCharsets.UTF_8).trim()
            } catch (_: Exception) {
                ""
            }
            if (b64.isNotBlank()) {
                val b64Lines = V2RayConfigParser.parseMultiple(b64, baseName)
                if (b64Lines.isNotEmpty()) return b64Lines.map { it.copy(containerType = "NPV") }
            }
        }

        val direct = V2RayConfigParser.parseMultiple(cleaned, baseName)
        return direct.map { it.copy(containerType = "NPV") }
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
