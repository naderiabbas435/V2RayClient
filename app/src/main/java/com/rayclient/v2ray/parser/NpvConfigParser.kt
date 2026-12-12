package com.rayclient.v2ray.parser

import android.os.Build
import android.util.Base64
import com.rayclient.v2ray.model.V2RayConfig
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import javax.crypto.AEADBadTagException
import javax.crypto.BadPaddingException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

sealed class NpvParseResult {
    data class Success(val configs: List<V2RayConfig>) : NpvParseResult()
    data class PasswordRequired(
        val fileName: String,
        val fileType: String,
        val rawBytes: ByteArray,
        val errorMessage: String? = null
    ) : NpvParseResult()
    data class Error(val message: String) : NpvParseResult()
}

object NpvConfigParser {

    fun detectFileType(fileName: String, rawBytes: ByteArray): String {
        val lower = fileName.lowercase()
        if (lower.endsWith(".npvs")) return "NPVS"
        if (lower.endsWith(".npvt")) return "NPVT"
        val head = rawBytes.take(16).toByteArray().toString(Charsets.UTF_8)
        return when {
            head.startsWith("NPVS") || head.startsWith("NPVO") || head.contains("npvs1:") -> "NPVS"
            else -> "NPVT"
        }
    }

    fun parse(rawBytes: ByteArray, fileName: String, password: String? = null): NpvParseResult {
        if (rawBytes.isEmpty()) {
            return NpvParseResult.Error("File is empty")
        }
        val fileType = detectFileType(fileName, rawBytes)
        val cleanName = fileName
            .substringAfterLast('/')
            .removeSuffix(".npvt")
            .removeSuffix(".NPVT")
            .removeSuffix(".npvs")
            .removeSuffix(".NPVS")
            .trim()

        // 1. Check OpenSSL "Salted__" binary format
        if (rawBytes.size > 16 && rawBytes.copyOfRange(0, 8).contentEquals("Salted__".toByteArray(Charsets.US_ASCII))) {
            if (password.isNullOrEmpty()) {
                return NpvParseResult.PasswordRequired(fileName, fileType, rawBytes)
            }
            val decrypted = decryptOpenSslSalted(rawBytes, password)
                ?: return NpvParseResult.PasswordRequired(
                    fileName,
                    fileType,
                    rawBytes,
                    "Incorrect password or code. Please try again."
                )
            return parsePlainPayload(decrypted, fileName, cleanName, fileType, wasProtected = true)
        }

        // 2. Try UTF-8 text / JSON / Base64 inspection
        val text = rawBytes.toString(Charsets.UTF_8).trim()
        val decodedText = tryDecodeBase64Text(text)
        val candidateText = decodedText ?: text

        // 2a. Check JSON encrypted envelope
        if (candidateText.startsWith("{")) {
            val jsonObj = runCatching { JSONObject(candidateText) }.getOrNull()
            if (jsonObj != null && isEncryptedJsonEnvelope(jsonObj)) {
                if (password.isNullOrEmpty()) {
                    return NpvParseResult.PasswordRequired(fileName, fileType, rawBytes)
                }
                val decrypted = decryptJsonEnvelope(jsonObj, password)
                    ?: return NpvParseResult.PasswordRequired(
                        fileName,
                        fileType,
                        rawBytes,
                        "Incorrect password or code. Please try again."
                    )
                return parsePlainPayload(decrypted, fileName, cleanName, fileType, wasProtected = true)
            }
        }

        // 2b. Check NPVS binary envelope (NPVS header with version/flag byte)
        if (rawBytes.size >= 36 && rawBytes.copyOfRange(0, 4).contentEquals("NPVS".toByteArray(Charsets.US_ASCII))) {
            val flags = rawBytes[5].toInt() and 0xFF
            val needsPassword = (flags and 0x01) != 0 || rawBytes[4].toInt() in listOf(1, 2, 5)
            if (needsPassword) {
                if (password.isNullOrEmpty()) {
                    return NpvParseResult.PasswordRequired(fileName, fileType, rawBytes)
                }
                val decrypted = decryptBinaryEnvelope(rawBytes, password)
                    ?: return NpvParseResult.PasswordRequired(
                        fileName,
                        fileType,
                        rawBytes,
                        "Incorrect password or code. Please try again."
                    )
                return parsePlainPayload(decrypted, fileName, cleanName, fileType, wasProtected = true)
            }
        }

        // 2c. Check NPVT1 / NPVO1 / open container
        val plainResult = parsePlainPayload(candidateText, fileName, cleanName, fileType, wasProtected = !password.isNullOrEmpty())
        if (plainResult is NpvParseResult.Success) {
            return plainResult
        }

        // 3. Fallback: if rawBytes looks like high-entropy encrypted binary or locked base64
        if (password.isNullOrEmpty() && looksEncryptedOrLocked(rawBytes, text)) {
            return NpvParseResult.PasswordRequired(fileName, fileType, rawBytes)
        }
        if (!password.isNullOrEmpty()) {
            // Try generic PBKDF2-HMAC-SHA256 + AES-GCM / AES-CBC on raw or base64 bytes
            val rawCipherBytes = runCatching { Base64.decode(text, Base64.DEFAULT) }.getOrNull() ?: rawBytes
            val decrypted = tryGenericDecrypt(rawCipherBytes, password)
            if (decrypted != null) {
                val res = parsePlainPayload(decrypted, fileName, cleanName, fileType, wasProtected = true)
                if (res is NpvParseResult.Success) return res
            }
            return NpvParseResult.PasswordRequired(
                fileName,
                fileType,
                rawBytes,
                "Incorrect password or code. Please try again."
            )
        }

        return NpvParseResult.Error("Unsupported or invalid $fileType file")
    }

    private fun parsePlainPayload(
        payload: String,
        fileName: String,
        cleanName: String,
        fileType: String,
        wasProtected: Boolean
    ): NpvParseResult {
        val trimmed = payload.trim()
        val normalized = when {
            trimmed.startsWith("NPVO1") -> trimmed.removePrefix("NPVO1").trim()
            trimmed.startsWith("NPVT1") -> trimmed.removePrefix("NPVT1").trim()
            trimmed.startsWith("NPVTSUB1") -> trimmed.removePrefix("NPVTSUB1").trim()
            else -> trimmed
        }

        val extracted = mutableListOf<V2RayConfig>()

        // Try JSON extraction first
        if (normalized.startsWith("{") || normalized.startsWith("[")) {
            extractFromJson(normalized, cleanName).forEach { extracted.add(it) }
        }

        // Also extract any proxy URIs or OpenVPN / WireGuard blocks in the text
        if (extracted.isEmpty()) {
            val uriMatches = Regex("""(vless|vmess|trojan|ss|socks5|socks|wg|wireguard)://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
                .findAll(normalized)
                .map { it.value }
                .toList()

            if (uriMatches.isNotEmpty()) {
                uriMatches.forEach { uri ->
                    V2RayConfigParser.parseSingleUri(uri)?.let { extracted.add(it) }
                }
            } else if (OpenVpnParser.looksLikeOvpn(normalized, fileName)) {
                OpenVpnParser.parse(normalized, fileName)?.let { extracted.add(it) }
            } else {
                V2RayConfigParser.parseMultiple(normalized, cleanName).forEach { extracted.add(it) }
            }
        }

        if (extracted.isEmpty()) {
            return NpvParseResult.Error("No valid proxy or tunnel config found inside $fileType file")
        }

        val wrapped = extracted.mapIndexed { idx, cfg ->
            val fallbackRemark = if (extracted.size == 1 && cleanName.isNotBlank()) {
                if (cfg.remark == "${cfg.address}:${cfg.port}" || cfg.remark.startsWith("Custom JSON")) cleanName else cfg.remark
            } else if (cfg.remark.isBlank()) {
                "$cleanName #${idx + 1}"
            } else {
                cfg.remark
            }
            cfg.copy(
                remark = fallbackRemark,
                protocol = fileType,
                sourceFileName = fileName.substringAfterLast('/'),
                isPasswordProtected = wasProtected,
                rawUri = if (wasProtected) "" else cfg.rawUri
            )
        }
        return NpvParseResult.Success(wrapped)
    }

    private fun extractFromJson(jsonStr: String, defaultName: String): List<V2RayConfig> {
        val result = mutableListOf<V2RayConfig>()
        try {
            if (jsonStr.startsWith("[")) {
                val arr = JSONArray(jsonStr)
                for (i in 0 until arr.length()) {
                    val item = arr.opt(i)
                    when (item) {
                        is String -> V2RayConfigParser.parseSingleUri(item)?.let { result.add(it) }
                        is JSONObject -> result.addAll(extractFromJsonObject(item, defaultName))
                    }
                }
            } else {
                val obj = JSONObject(jsonStr)
                result.addAll(extractFromJsonObject(obj, defaultName))
            }
        } catch (_: Exception) {
        }
        return result
    }

    private fun extractFromJsonObject(obj: JSONObject, defaultName: String): List<V2RayConfig> {
        val result = mutableListOf<V2RayConfig>()

        // Direct Xray config
        if (obj.has("outbounds")) {
            V2RayConfigParser.parseSingleUri(obj.toString())?.let { result.add(it) }
            return result
        }

        // OpenVPN wrapped in JSON
        val ovpnRaw = obj.optString("ovpn", obj.optString("ovpnConfig", ""))
        if (ovpnRaw.isNotBlank()) {
            OpenVpnParser.parse(ovpnRaw, obj.optString("remark", defaultName))?.let { result.add(it) }
        }

        // Nested arrays: configs, servers, proxies, items
        listOf("configs", "servers", "proxies", "items", "profiles").forEach { key ->
            val arr = obj.optJSONArray(key)
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    when (val el = arr.opt(i)) {
                        is String -> {
                            val clean = el.removePrefix("npvs1:").trim()
                            val decoded = tryDecodeBase64Text(clean) ?: clean
                            V2RayConfigParser.parseSingleUri(decoded)?.let { result.add(it) }
                        }
                        is JSONObject -> result.addAll(extractFromJsonObject(el, defaultName))
                    }
                }
            }
        }

        // Single URI or token field
        listOf("uri", "link", "url", "config", "v2rayConfig", "xrayConfig", "token").forEach { key ->
            val value = obj.optString(key, "").trim()
            if (value.isNotEmpty()) {
                val clean = value.removePrefix("npvs1:").trim()
                val decoded = tryDecodeBase64Text(clean) ?: clean
                V2RayConfigParser.parseSingleUri(decoded)?.let {
                    val remark = obj.optString("remark", obj.optString("name", obj.optString("ps", it.remark)))
                    result.add(it.copy(remark = remark.ifBlank { it.remark }))
                }
            }
        }

        return result
    }

    private fun isEncryptedJsonEnvelope(obj: JSONObject): Boolean {
        val lockedFlag = obj.optBoolean("locked", false) ||
            obj.optBoolean("encrypted", false) ||
            obj.optBoolean("passwordProtected", false) ||
            obj.optBoolean("isProtected", false)
        val hasCipherFields = (obj.has("ciphertext") || obj.has("payload") || obj.has("data")) &&
            (obj.has("salt") || obj.has("iv") || obj.has("nonce"))
        return lockedFlag || hasCipherFields
    }

    private fun decryptJsonEnvelope(obj: JSONObject, password: String): String? {
        return try {
            val cipherName = obj.optString("cipher", "AES-GCM").uppercase()
            val saltB64 = obj.optString("salt", "")
            val ivB64 = obj.optString("iv", obj.optString("nonce", ""))
            val dataB64 = obj.optString("ciphertext", obj.optString("payload", obj.optString("data", "")))
            val iterations = obj.optInt("iterations", 100000).coerceIn(1000, 500000)

            if (dataB64.isBlank()) return null
            val salt = if (saltB64.isNotBlank()) Base64.decode(saltB64, Base64.DEFAULT) else ByteArray(16)
            val iv = Base64.decode(ivB64, Base64.DEFAULT)
            val cipherBytes = Base64.decode(dataB64, Base64.DEFAULT)
            val key = derivePbkdf2Key(password, salt, iterations, 32)

            val plainBytes = when {
                cipherName.contains("CHACHA") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    val cipher = Cipher.getInstance("ChaCha20-Poly1305")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "ChaCha20"), IvParameterSpec(iv))
                    cipher.doFinal(cipherBytes)
                }
                cipherName.contains("CBC") -> {
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                    cipher.doFinal(cipherBytes)
                }
                else -> {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                    cipher.doFinal(cipherBytes)
                }
            }
            val text = plainBytes.toString(Charsets.UTF_8)
            if (looksLikeValidDecryptedText(text)) text else null
        } catch (_: AEADBadTagException) {
            null
        } catch (_: BadPaddingException) {
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptOpenSslSalted(rawBytes: ByteArray, password: String): String? {
        return try {
            val salt = rawBytes.copyOfRange(8, 16)
            val ciphertext = rawBytes.copyOfRange(16, rawBytes.size)
            // Try PBKDF2-HMAC-SHA256 first, then legacy EVP_BytesToKey MD5
            val attempts = listOf(
                derivePbkdf2KeyIv(password, salt, 10000),
                evpBytesToKeyMd5(password.toByteArray(Charsets.UTF_8), salt)
            )
            for ((key, iv) in attempts) {
                try {
                    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                    val plain = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
                    if (looksLikeValidDecryptedText(plain)) return plain
                } catch (_: Exception) {
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun decryptBinaryEnvelope(rawBytes: ByteArray, password: String): String? {
        return try {
            // Envelope layout: [4B magic "NPVS"][1B version][1B flags][16B salt][12B nonce][ciphertext+16B tag]
            if (rawBytes.size < 4 + 2 + 16 + 12 + 16) return null
            val salt = rawBytes.copyOfRange(6, 22)
            val nonce = rawBytes.copyOfRange(22, 34)
            val ciphertext = rawBytes.copyOfRange(34, rawBytes.size)
            val key = derivePbkdf2Key(password, salt, 100000, 32)

            // Try AES-GCM and ChaCha20-Poly1305
            try {
                val gcm = Cipher.getInstance("AES/GCM/NoPadding")
                gcm.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
                val plain = gcm.doFinal(ciphertext).toString(Charsets.UTF_8)
                if (looksLikeValidDecryptedText(plain)) return plain
            } catch (_: Exception) {
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val chacha = Cipher.getInstance("ChaCha20-Poly1305")
                    chacha.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "ChaCha20"), IvParameterSpec(nonce))
                    val plain = chacha.doFinal(ciphertext).toString(Charsets.UTF_8)
                    if (looksLikeValidDecryptedText(plain)) return plain
                } catch (_: Exception) {
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun tryGenericDecrypt(rawCipherBytes: ByteArray, password: String): String? {
        if (rawCipherBytes.size < 32) return null
        return try {
            val salt = rawCipherBytes.copyOfRange(0, 16)
            val iv = rawCipherBytes.copyOfRange(16, 28)
            val ct = rawCipherBytes.copyOfRange(28, rawCipherBytes.size)
            val key = derivePbkdf2Key(password, salt, 100000, 32)
            val gcm = Cipher.getInstance("AES/GCM/NoPadding")
            gcm.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            val plain = gcm.doFinal(ct).toString(Charsets.UTF_8)
            if (looksLikeValidDecryptedText(plain)) plain else null
        } catch (_: Exception) {
            null
        }
    }

    private fun derivePbkdf2Key(password: String, salt: ByteArray, iterations: Int, lengthBytes: Int): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, lengthBytes * 8)
        return factory.generateSecret(spec).encoded
    }

    private fun derivePbkdf2KeyIv(password: String, salt: ByteArray, iterations: Int): Pair<ByteArray, ByteArray> {
        val keyIv = derivePbkdf2Key(password, salt, iterations, 48)
        return keyIv.copyOfRange(0, 32) to keyIv.copyOfRange(32, 48)
    }

    private fun evpBytesToKeyMd5(password: ByteArray, salt: ByteArray): Pair<ByteArray, ByteArray> {
        val md = MessageDigest.getInstance("MD5")
        val derived = ByteArray(48)
        var offset = 0
        var prev = ByteArray(0)
        while (offset < 48) {
            md.reset()
            if (prev.isNotEmpty()) md.update(prev)
            md.update(password)
            md.update(salt)
            prev = md.digest()
            val copyLen = minOf(prev.size, 48 - offset)
            System.arraycopy(prev, 0, derived, offset, copyLen)
            offset += copyLen
        }
        return derived.copyOfRange(0, 32) to derived.copyOfRange(32, 48)
    }

    private fun tryDecodeBase64Text(input: String): String? {
        if (input.isBlank() || input.contains("://") || input.startsWith("{") || input.startsWith("[")) return null
        val cleaned = input.replace("\\s".toRegex(), "")
        if (cleaned.length < 12) return null
        return try {
            val padded = cleaned.replace('-', '+').replace('_', '/')
                .let { s -> s + "=".repeat((4 - s.length % 4) % 4) }
            val bytes = Base64.decode(padded, Base64.DEFAULT)
            val str = String(bytes, Charsets.UTF_8).trim()
            if (looksLikeValidDecryptedText(str)) str else null
        } catch (_: Exception) {
            null
        }
    }

    private fun looksLikeValidDecryptedText(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        return t.startsWith("{") ||
            t.startsWith("[") ||
            t.startsWith("NPVO") ||
            t.startsWith("NPVT") ||
            t.contains("vless://", ignoreCase = true) ||
            t.contains("vmess://", ignoreCase = true) ||
            t.contains("trojan://", ignoreCase = true) ||
            t.contains("ss://", ignoreCase = true) ||
            t.contains("socks", ignoreCase = true) ||
            t.contains("npvs1:", ignoreCase = true) ||
            t.contains("[Interface]") ||
            OpenVpnParser.looksLikeOvpn(t)
    }

    private fun looksEncryptedOrLocked(rawBytes: ByteArray, text: String): Boolean {
        val nonPrintable = rawBytes.count { b ->
            val u = b.toInt() and 0xFF
            u < 9 || (u in 14..31) || u == 0x7F
        }
        if (rawBytes.isNotEmpty() && nonPrintable.toFloat() / rawBytes.size > 0.15f) return true
        val trimmed = text.trim()
        return trimmed.startsWith("NPVS") || trimmed.startsWith("NPVT") || trimmed.startsWith("U2FsdGVkX1")
    }
}
