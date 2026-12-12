package com.rayclient.v2ray.parser

import com.rayclient.v2ray.model.V2RayConfig

data class OpenVpnParsedFields(
    val host: String = "",
    val port: Int = 1194,
    val proto: String = "udp",
    val cipher: String = "",
    val auth: String = ""
)

object OpenVpnParser {

    fun looksLikeOvpn(text: String, fileName: String = ""): Boolean {
        if (fileName.endsWith(".ovpn", ignoreCase = true)) return true
        val lower = text.lowercase()
        val hasRemote = Regex("(?m)^\\s*remote\\s+\\S+").containsMatchIn(lower)
        val hasOvpnMarker = lower.contains("dev tun") ||
            lower.contains("dev tap") ||
            lower.contains("<ca>") ||
            lower.contains("<tls-auth>") ||
            lower.contains("<tls-crypt>") ||
            Regex("(?m)^\\s*client\\s*$").containsMatchIn(lower)
        return hasRemote && hasOvpnMarker
    }

    fun extractFields(ovpnText: String): OpenVpnParsedFields {
        var host = ""
        var port = 1194
        var proto = "udp"
        var cipher = ""
        var auth = ""
        var explicitPort: Int? = null
        var explicitProto: String? = null

        ovpnText.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";") || line.startsWith("<")) {
                return@forEach
            }
            val parts = line.split(Regex("\\s+"))
            if (parts.isEmpty()) return@forEach
            when (parts[0].lowercase()) {
                "remote" -> {
                    if (host.isEmpty() && parts.size >= 2) {
                        host = parts[1].trim()
                        if (parts.size >= 3) {
                            parts[2].toIntOrNull()?.let { port = it }
                        }
                        if (parts.size >= 4) {
                            val p = parts[3].lowercase()
                            if (p.startsWith("tcp") || p.startsWith("udp")) {
                                proto = if (p.startsWith("tcp")) "tcp" else "udp"
                            }
                        }
                    }
                }
                "port" -> {
                    if (parts.size >= 2) {
                        explicitPort = parts[1].toIntOrNull()
                    }
                }
                "proto" -> {
                    if (parts.size >= 2) {
                        val p = parts[1].lowercase()
                        explicitProto = if (p.startsWith("tcp")) "tcp" else "udp"
                    }
                }
                "cipher" -> {
                    if (parts.size >= 2) cipher = parts[1]
                }
                "data-ciphers" -> {
                    if (cipher.isEmpty() && parts.size >= 2) {
                        cipher = parts[1].substringBefore(':')
                    }
                }
                "auth" -> {
                    if (parts.size >= 2) auth = parts[1]
                }
            }
        }

        return OpenVpnParsedFields(
            host = host,
            port = explicitPort ?: port,
            proto = explicitProto ?: proto,
            cipher = cipher,
            auth = auth
        )
    }

    fun parse(ovpnText: String, fileName: String = ""): V2RayConfig? {
        val trimmed = ovpnText.trim()
        if (trimmed.isEmpty()) return null
        val fields = extractFields(trimmed)
        if (fields.host.isBlank()) return null

        val cleanName = fileName
            .substringAfterLast('/')
            .removeSuffix(".ovpn")
            .removeSuffix(".OVPN")
            .trim()
            .ifBlank { "${fields.host}:${fields.port}" }

        return V2RayConfig(
            remark = cleanName,
            protocol = "OVPN",
            address = fields.host,
            port = fields.port.coerceIn(1, 65535),
            transport = fields.proto.uppercase(),
            security = fields.cipher.ifBlank { "TLS" },
            rawUri = trimmed,
            xrayJson = "{}",
            ovpnConfig = trimmed,
            sourceFileName = fileName.substringAfterLast('/')
        )
    }

    fun applyEdits(
        originalOvpn: String,
        host: String,
        port: Int,
        proto: String,
        cipher: String,
        auth: String
    ): String {
        val normalizedProto = if (proto.lowercase().startsWith("tcp")) "tcp" else "udp"
        var replacedRemote = false
        var replacedProto = false
        var replacedCipher = false
        var replacedAuth = false

        val lines = originalOvpn.lines().map { rawLine ->
            val trimmed = rawLine.trim()
            val parts = trimmed.split(Regex("\\s+"))
            when (parts.firstOrNull()?.lowercase()) {
                "remote" -> {
                    if (!replacedRemote) {
                        replacedRemote = true
                        "remote ${host.trim()} $port"
                    } else rawLine
                }
                "proto" -> {
                    replacedProto = true
                    "proto $normalizedProto"
                }
                "cipher" -> {
                    if (cipher.isNotBlank()) {
                        replacedCipher = true
                        "cipher ${cipher.trim()}"
                    } else rawLine
                }
                "auth" -> {
                    if (auth.isNotBlank()) {
                        replacedAuth = true
                        "auth ${auth.trim()}"
                    } else rawLine
                }
                else -> rawLine
            }
        }.toMutableList()

        if (!replacedRemote && host.isNotBlank()) {
            lines.add(0, "remote ${host.trim()} $port")
        }
        if (!replacedProto) {
            lines.add(1.coerceAtMost(lines.size), "proto $normalizedProto")
        }
        if (!replacedCipher && cipher.isNotBlank()) {
            lines.add("cipher ${cipher.trim()}")
        }
        if (!replacedAuth && auth.isNotBlank()) {
            lines.add("auth ${auth.trim()}")
        }
        return lines.joinToString("\n")
    }
}
