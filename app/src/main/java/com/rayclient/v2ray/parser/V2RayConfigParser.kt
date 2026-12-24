package com.rayclient.v2ray.parser

import android.net.Uri
import android.util.Base64
import com.rayclient.v2ray.model.V2RayConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder

data class EditableConfigFields(
    val protocol: String = "VLESS",
    val remark: String = "",
    val address: String = "",
    val port: String = "443",
    val uuidOrPassword: String = "",
    val encryption: String = "none",
    val alterId: String = "0",
    val flow: String = "",
    val network: String = "tcp",
    val path: String = "/",
    val hostHeader: String = "",
    val security: String = "none",
    val sni: String = "",
    val fingerprint: String = "chrome",
    val alpn: String = "",
    val publicKey: String = "",
    val shortId: String = "",
    val spiderX: String = "/",
    val ssMethod: String = "aes-256-gcm",
    val ssPlugin: String = "",
    val ssPluginOpts: String = "",
    val socksUser: String = "",
    val wgPublicKey: String = "",
    val wgAddress: String = "10.0.0.2/32",
    val wgMtu: String = "1420",
    val wgDns: String = "1.1.1.1, 8.8.8.8",
    val wgPresharedKey: String = "",
    val wgAllowedIps: String = "0.0.0.0/0, ::/0",
    val wgKeepalive: String = "25",
    val wgReserved: String = "",
    val awgJc: String = "",
    val awgJmin: String = "",
    val awgJmax: String = "",
    val awgS1: String = "",
    val awgS2: String = "",
    val awgH1: String = "",
    val awgH2: String = "",
    val awgH3: String = "",
    val awgH4: String = ""
)

object V2RayConfigParser {

    const val SOCKS_PORT = 10808
    const val HTTP_PORT = 10809

    fun isOpenVpnConfig(text: String): Boolean {
        val lower = text.lowercase()
        val hasClientOrDev = Regex("(^|\\n)\\s*(client|dev\\s+tun|dev\\s+tap)\\b").containsMatchIn(lower)
        val hasRemoteOrInline = Regex("(^|\\n)\\s*(remote\\s+|proto\\s+|<ca>|<cert>|<key>|<tls-auth>|<tls-crypt>)").containsMatchIn(lower)
        return (hasClientOrDev && hasRemoteOrInline) ||
            (lower.contains("<ca>") && lower.contains("remote "))
    }

    fun needsAuthUserPass(ovpnText: String): Boolean {
        val hasDirective = Regex("(^|\\n)\\s*auth-user-pass(\\s|\\r|\\n|$)", RegexOption.IGNORE_CASE)
            .containsMatchIn(ovpnText)
        val hasInlineAuth = ovpnText.contains("<auth-user-pass>", ignoreCase = true)
        return hasDirective && !hasInlineAuth
    }

    fun parseOpenVpn(rawText: String, fileName: String = ""): V2RayConfig? {
        val cleaned = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        if (cleaned.isBlank() || !isOpenVpnConfig(cleaned)) return null

        var remoteHost = ""
        var remotePort = 1194
        var proto = "udp"
        for (line in cleaned.lines()) {
            val t = line.trim()
            if (t.startsWith("#") || t.startsWith(";")) continue
            val parts = t.split(Regex("\\s+"))
            when (parts.firstOrNull()?.lowercase()) {
                "remote" -> {
                    if (parts.size >= 2 && remoteHost.isBlank()) {
                        remoteHost = parts[1]
                        if (parts.size >= 3) {
                            remotePort = parts[2].toIntOrNull() ?: remotePort
                        }
                        if (parts.size >= 4) {
                            proto = if (parts[3].contains("tcp", ignoreCase = true)) "tcp" else "udp"
                        }
                    }
                }
                "port" -> {
                    if (parts.size >= 2) {
                        remotePort = parts[1].toIntOrNull() ?: remotePort
                    }
                }
                "proto" -> {
                    if (parts.size >= 2) {
                        proto = if (parts[1].contains("tcp", ignoreCase = true)) "tcp" else "udp"
                    }
                }
            }
        }

        val cleanName = fileName
            .substringAfterLast('/')
            .removeSuffix(".ovpn")
            .removeSuffix(".OVPN")
            .trim()
        val remark = cleanName.ifBlank {
            if (remoteHost.isNotBlank()) "OpenVPN ($remoteHost)" else "OpenVPN"
        }

        return V2RayConfig(
            remark = remark,
            protocol = "OPENVPN",
            address = remoteHost.ifBlank { "openvpn" },
            port = remotePort,
            transport = proto.uppercase(),
            security = if (cleaned.contains("<tls-crypt>", ignoreCase = true)) "tls-crypt"
            else if (cleaned.contains("<tls-auth>", ignoreCase = true)) "tls-auth"
            else "TLS",
            rawUri = cleaned,
            xrayJson = cleaned
        )
    }

    fun parseMultiple(input: String, fileName: String = ""): List<V2RayConfig> {
        val trimmed = input.removePrefix("\uFEFF").trim()
        if (isOpenVpnConfig(trimmed) || fileName.endsWith(".ovpn", ignoreCase = true)) {
            return listOfNotNull(parseOpenVpn(trimmed, fileName))
        }
        if (trimmed.startsWith("{")) {
            return listOfNotNull(parseRawJson(trimmed))
        }
        if (trimmed.contains("[Interface]") && trimmed.contains("[Peer]")) {
            return listOfNotNull(parseWireGuardConf(trimmed, fileName.ifBlank { "WireGuard" }))
        }
        val sanitizedInput = trimmed
            .replace("&amp;", "&", ignoreCase = true)
            .replace("\u00A0", " ")
            .replace(Regex("[\u200B-\u200F\u202A-\u202E\u2060-\u206F\uFEFF]"), "")

        val vpnLineStartRegex = Regex(
            "^(?:vless|vmess|trojan|ss|hysteria2|hy2|tuic|ssh)://",
            RegexOption.IGNORE_CASE
        )
        val multiUriInLineRegex = Regex(
            "(?:vless|vmess|trojan|ss|socks5|socks|hysteria2|hy2|tuic|ssh|wireguard|wg|awg)://[^\\s\"'<>()\\[\\]{}]+|tg:(?://)?(?:proxy|socks|webproxy)/?\\?[^\\s\"'<>()\\[\\]{}]+|(?:https?://)?(?:t\\.me|telegram\\.me|telegram\\.dog)/(?:proxy|socks|webproxy)/?\\?[^\\s\"'<>()\\[\\]{}]+",
            RegexOption.IGNORE_CASE
        )

        val results = mutableListOf<V2RayConfig>()
        val seenRaw = HashSet<String>()

        fun addParsed(rawCandidate: String) {
            val cleaned = rawCandidate.trim().trimEnd('.', ',', ';', '!', '?', '،', '؛', '؟', ')', ']', '}')
            val normalized = when {
                cleaned.startsWith("t.me/", ignoreCase = true) ||
                    cleaned.startsWith("telegram.me/", ignoreCase = true) ||
                    cleaned.startsWith("telegram.dog/", ignoreCase = true) -> "https://$cleaned"
                cleaned.startsWith("tg:proxy", ignoreCase = true) -> "tg://" + cleaned.substring(3)
                cleaned.startsWith("tg:socks", ignoreCase = true) -> "tg://" + cleaned.substring(3)
                cleaned.startsWith("tg:webproxy", ignoreCase = true) -> "tg://" + cleaned.substring(3)
                else -> cleaned
            }
            val cfg = parseSingleUri(normalized) ?: return
            val key = "${cfg.protocol}|${cfg.address.lowercase()}|${cfg.port}|${cfg.rawUri}"
            if (seenRaw.add(key)) {
                results.add(cfg)
            }
        }

        for (rawLine in sanitizedInput.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val matches = multiUriInLineRegex.findAll(line).toList()
            // Only parse the whole line when it is a standalone VPN URI (which may have spaces in #remark)
            if (vpnLineStartRegex.containsMatchIn(line) && matches.size == 1 && !line.contains("<")) {
                addParsed(line)
            } else {
                for (m in matches) {
                    addParsed(m.value)
                }
            }
        }
        return results
    }

    fun parseSingleUri(uriStr: String): V2RayConfig? {
        return try {
            when {
                uriStr.startsWith("vless://", ignoreCase = true) -> parseVless(uriStr)
                uriStr.startsWith("vmess://", ignoreCase = true) -> parseVmess(uriStr)
                uriStr.startsWith("trojan://", ignoreCase = true) -> parseTrojan(uriStr)
                uriStr.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(uriStr)
                uriStr.startsWith("wireguard://", ignoreCase = true) ||
                    uriStr.startsWith("wg://", ignoreCase = true) ||
                    uriStr.startsWith("awg://", ignoreCase = true) -> parseWireGuardUri(uriStr)
                uriStr.startsWith("socks5://", ignoreCase = true) ||
                    uriStr.startsWith("socks://", ignoreCase = true) -> parseSocks(uriStr)
                uriStr.startsWith("hysteria2://", ignoreCase = true) ||
                    uriStr.startsWith("hy2://", ignoreCase = true) -> parseHysteria2(uriStr)
                uriStr.startsWith("tuic://", ignoreCase = true) -> parseTuic(uriStr)
                uriStr.startsWith("ssh://", ignoreCase = true) -> parseSsh(uriStr)
                uriStr.startsWith("tg://webproxy", ignoreCase = true) ||
                    uriStr.startsWith("tg:webproxy", ignoreCase = true) ||
                    uriStr.contains("t.me/webproxy", ignoreCase = true) ||
                    uriStr.contains("telegram.me/webproxy", ignoreCase = true) ||
                    uriStr.contains("telegram.dog/webproxy", ignoreCase = true) -> parseWebProxy(uriStr)
                uriStr.startsWith("tg://proxy", ignoreCase = true) ||
                    uriStr.startsWith("tg:proxy", ignoreCase = true) ||
                    uriStr.contains("t.me/proxy", ignoreCase = true) ||
                    uriStr.contains("telegram.me/proxy", ignoreCase = true) ||
                    uriStr.contains("telegram.dog/proxy", ignoreCase = true) -> parseMtproto(uriStr)
                uriStr.startsWith("tg://socks", ignoreCase = true) ||
                    uriStr.startsWith("tg:socks", ignoreCase = true) ||
                    uriStr.contains("t.me/socks", ignoreCase = true) ||
                    uriStr.contains("telegram.me/socks", ignoreCase = true) ||
                    uriStr.contains("telegram.dog/socks", ignoreCase = true) -> parseTgSocks(uriStr)
                uriStr.trim().startsWith("{") -> parseRawJson(uriStr.trim())
                uriStr.contains("[Interface]") && uriStr.contains("[Peer]") -> parseWireGuardConf(uriStr, "WireGuard")
                isOpenVpnConfig(uriStr) -> parseOpenVpn(uriStr, "OpenVPN")
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun extractEditableFields(config: V2RayConfig): EditableConfigFields {
        val raw = config.rawUri.trim()
        return when (config.protocol.uppercase()) {
            "VLESS" -> runCatching {
                val uri = Uri.parse(raw)
                EditableConfigFields(
                    protocol = "VLESS",
                    remark = config.remark,
                    address = uri.host ?: config.address,
                    port = (if (uri.port > 0) uri.port else config.port).toString(),
                    uuidOrPassword = uri.userInfo ?: "",
                    encryption = uri.getQueryParameter("encryption") ?: "none",
                    flow = uri.getQueryParameter("flow") ?: "",
                    network = uri.getQueryParameter("type") ?: "tcp",
                    path = uri.getQueryParameter("path") ?: uri.getQueryParameter("serviceName") ?: "/",
                    hostHeader = uri.getQueryParameter("host") ?: "",
                    security = uri.getQueryParameter("security") ?: "none",
                    sni = uri.getQueryParameter("sni") ?: "",
                    fingerprint = uri.getQueryParameter("fp") ?: "chrome",
                    alpn = uri.getQueryParameter("alpn") ?: "",
                    publicKey = uri.getQueryParameter("pbk") ?: "",
                    shortId = uri.getQueryParameter("sid") ?: "",
                    spiderX = uri.getQueryParameter("spx") ?: "/"
                )
            }.getOrDefault(EditableConfigFields(protocol = "VLESS", remark = config.remark, address = config.address, port = config.port.toString()))

            "VMESS" -> runCatching {
                val b64 = raw.removePrefix("vmess://").trim()
                val obj = JSONObject(decodeBase64(b64))
                EditableConfigFields(
                    protocol = "VMESS",
                    remark = config.remark,
                    address = obj.optString("add", config.address),
                    port = obj.optString("port", config.port.toString()),
                    uuidOrPassword = obj.optString("id", ""),
                    alterId = obj.optString("aid", "0"),
                    encryption = obj.optString("scy", "auto").ifEmpty { "auto" },
                    network = obj.optString("net", "tcp").ifEmpty { "tcp" },
                    path = obj.optString("path", "/"),
                    hostHeader = obj.optString("host", ""),
                    security = obj.optString("tls", "none").ifEmpty { "none" },
                    sni = obj.optString("sni", ""),
                    fingerprint = obj.optString("fp", ""),
                    alpn = obj.optString("alpn", "")
                )
            }.getOrDefault(EditableConfigFields(protocol = "VMESS", remark = config.remark, address = config.address, port = config.port.toString()))

            "TROJAN" -> runCatching {
                val uri = Uri.parse(raw)
                EditableConfigFields(
                    protocol = "TROJAN",
                    remark = config.remark,
                    address = uri.host ?: config.address,
                    port = (if (uri.port > 0) uri.port else config.port).toString(),
                    uuidOrPassword = uri.userInfo ?: "",
                    network = uri.getQueryParameter("type") ?: "tcp",
                    path = uri.getQueryParameter("path") ?: uri.getQueryParameter("serviceName") ?: "/",
                    hostHeader = uri.getQueryParameter("host") ?: "",
                    security = uri.getQueryParameter("security") ?: "tls",
                    sni = uri.getQueryParameter("sni") ?: "",
                    fingerprint = uri.getQueryParameter("fp") ?: "chrome",
                    alpn = uri.getQueryParameter("alpn") ?: "",
                    publicKey = uri.getQueryParameter("pbk") ?: "",
                    shortId = uri.getQueryParameter("sid") ?: "",
                    spiderX = uri.getQueryParameter("spx") ?: "/"
                )
            }.getOrDefault(EditableConfigFields(protocol = "TROJAN", remark = config.remark, address = config.address, port = config.port.toString()))

            "SS" -> runCatching {
                val withoutScheme = raw.removePrefix("ss://")
                val mainPart = withoutScheme.substringBefore('#')
                val authorityPart = mainPart.substringBefore('?')
                val queryPart = mainPart.substringAfter('?', "")
                val (method, pass) = if (authorityPart.contains("@")) {
                    val userInfoRaw = authorityPart.substringBeforeLast('@')
                    val decoded = if (userInfoRaw.contains(":")) userInfoRaw else decodeBase64(userInfoRaw)
                    decoded.substringBefore(':') to decoded.substringAfter(':')
                } else {
                    val decoded = decodeBase64(authorityPart)
                    val userPart = decoded.substringBeforeLast('@')
                    userPart.substringBefore(':') to userPart.substringAfter(':')
                }
                val pluginRaw = if (queryPart.contains("plugin=")) {
                    URLDecoder.decode(Uri.parse("http://x?$queryPart").getQueryParameter("plugin") ?: "", "UTF-8")
                } else ""
                val pluginName = pluginRaw.substringBefore(';', pluginRaw)
                val pluginOpts = if (pluginRaw.contains(';')) pluginRaw.substringAfter(';') else ""
                EditableConfigFields(
                    protocol = "SS",
                    remark = config.remark,
                    address = config.address,
                    port = config.port.toString(),
                    uuidOrPassword = pass,
                    ssMethod = method,
                    ssPlugin = pluginName,
                    ssPluginOpts = pluginOpts
                )
            }.getOrDefault(EditableConfigFields(protocol = "SS", remark = config.remark, address = config.address, port = config.port.toString()))

            "SOCKS5" -> runCatching {
                val uri = Uri.parse(raw.replaceFirst("socks5://", "socks://", ignoreCase = true))
                val userInfo = uri.userInfo ?: ""
                EditableConfigFields(
                    protocol = "SOCKS5",
                    remark = config.remark,
                    address = uri.host ?: config.address,
                    port = (if (uri.port > 0) uri.port else config.port).toString(),
                    socksUser = userInfo.substringBefore(':', ""),
                    uuidOrPassword = if (userInfo.contains(':')) userInfo.substringAfter(':') else ""
                )
            }.getOrDefault(EditableConfigFields(protocol = "SOCKS5", remark = config.remark, address = config.address, port = config.port.toString()))

            "WG", "WIREGUARD", "AWG" -> {
                val map = mutableMapOf<String, String>()
                config.rawUri.lines().forEach { rawLine ->
                    val l = rawLine.trim()
                    val eq = l.indexOf('=')
                    if (eq > 0 && !l.startsWith("#") && !l.startsWith("[")) {
                        map[l.substring(0, eq).trim().lowercase()] = l.substring(eq + 1).trim()
                    }
                }
                EditableConfigFields(
                    protocol = config.protocol,
                    remark = config.remark,
                    address = config.address,
                    port = config.port.toString(),
                    uuidOrPassword = map["privatekey"] ?: "",
                    wgPublicKey = map["publickey"] ?: "",
                    wgAddress = map["address"] ?: "10.0.0.2/32",
                    wgMtu = map["mtu"] ?: "1420",
                    wgDns = map["dns"] ?: "1.1.1.1, 8.8.8.8",
                    wgPresharedKey = map["presharedkey"] ?: "",
                    wgAllowedIps = map["allowedips"] ?: "0.0.0.0/0, ::/0",
                    wgKeepalive = map["persistentkeepalive"] ?: "25",
                    wgReserved = map["reserved"] ?: "",
                    awgJc = map["jc"] ?: "",
                    awgJmin = map["jmin"] ?: "",
                    awgJmax = map["jmax"] ?: "",
                    awgS1 = map["s1"] ?: "",
                    awgS2 = map["s2"] ?: "",
                    awgH1 = map["h1"] ?: "",
                    awgH2 = map["h2"] ?: "",
                    awgH3 = map["h3"] ?: "",
                    awgH4 = map["h4"] ?: ""
                )
            }
            else -> EditableConfigFields(
                protocol = config.protocol,
                remark = config.remark,
                address = config.address,
                port = config.port.toString()
            )
        }
    }

    fun buildUriFromFields(f: EditableConfigFields): String {
        val portNum = f.port.toIntOrNull()?.coerceIn(1, 65535) ?: 443
        val encRemark = URLEncoder.encode(f.remark.ifBlank { "${f.address}:$portNum" }, "UTF-8").replace("+", "%20")

        return when (f.protocol.uppercase()) {
            "VLESS" -> {
                val params = mutableListOf<String>()
                params.add("encryption=${encParam(f.encryption.ifBlank { "none" })}")
                params.add("security=${encParam(f.security.ifBlank { "none" })}")
                params.add("type=${encParam(f.network.ifBlank { "tcp" })}")
                if (f.flow.isNotBlank()) params.add("flow=${encParam(f.flow)}")
                if (f.sni.isNotBlank()) params.add("sni=${encParam(f.sni)}")
                if (f.fingerprint.isNotBlank()) params.add("fp=${encParam(f.fingerprint)}")
                if (f.alpn.isNotBlank()) params.add("alpn=${encParam(f.alpn)}")
                if (f.network == "grpc") {
                    if (f.path.isNotBlank()) params.add("serviceName=${encParam(f.path)}")
                } else {
                    if (f.path.isNotBlank()) params.add("path=${encParam(f.path)}")
                }
                if (f.hostHeader.isNotBlank()) params.add("host=${encParam(f.hostHeader)}")
                if (f.security == "reality") {
                    if (f.publicKey.isNotBlank()) params.add("pbk=${encParam(f.publicKey)}")
                    if (f.shortId.isNotBlank()) params.add("sid=${encParam(f.shortId)}")
                    if (f.spiderX.isNotBlank()) params.add("spx=${encParam(f.spiderX)}")
                }
                "vless://${f.uuidOrPassword.trim()}@${f.address.trim()}:$portNum?${params.joinToString("&")}#$encRemark"
            }

            "VMESS" -> {
                val obj = JSONObject().apply {
                    put("v", "2")
                    put("ps", f.remark.ifBlank { "${f.address}:$portNum" })
                    put("add", f.address.trim())
                    put("port", portNum.toString())
                    put("id", f.uuidOrPassword.trim())
                    put("aid", f.alterId.ifBlank { "0" })
                    put("scy", f.encryption.ifBlank { "auto" })
                    put("net", f.network.ifBlank { "tcp" })
                    put("type", "none")
                    put("host", f.hostHeader.trim())
                    put("path", f.path.ifBlank { "/" })
                    put("tls", f.security.ifBlank { "none" })
                    if (f.sni.isNotBlank()) put("sni", f.sni.trim())
                    if (f.fingerprint.isNotBlank()) put("fp", f.fingerprint.trim())
                    if (f.alpn.isNotBlank()) put("alpn", f.alpn.trim())
                }
                val b64 = Base64.encodeToString(obj.toString().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                "vmess://$b64"
            }

            "TROJAN" -> {
                val params = mutableListOf<String>()
                params.add("security=${encParam(f.security.ifBlank { "tls" })}")
                params.add("type=${encParam(f.network.ifBlank { "tcp" })}")
                if (f.sni.isNotBlank()) params.add("sni=${encParam(f.sni)}")
                if (f.fingerprint.isNotBlank()) params.add("fp=${encParam(f.fingerprint)}")
                if (f.alpn.isNotBlank()) params.add("alpn=${encParam(f.alpn)}")
                if (f.network == "grpc") {
                    if (f.path.isNotBlank()) params.add("serviceName=${encParam(f.path)}")
                } else {
                    if (f.path.isNotBlank()) params.add("path=${encParam(f.path)}")
                }
                if (f.hostHeader.isNotBlank()) params.add("host=${encParam(f.hostHeader)}")
                if (f.security == "reality") {
                    if (f.publicKey.isNotBlank()) params.add("pbk=${encParam(f.publicKey)}")
                    if (f.shortId.isNotBlank()) params.add("sid=${encParam(f.shortId)}")
                    if (f.spiderX.isNotBlank()) params.add("spx=${encParam(f.spiderX)}")
                }
                "trojan://${encParam(f.uuidOrPassword.trim())}@${f.address.trim()}:$portNum?${params.joinToString("&")}#$encRemark"
            }

            "SS" -> {
                val creds = "${f.ssMethod.ifBlank { "aes-256-gcm" }}:${f.uuidOrPassword}"
                val b64 = Base64.encodeToString(creds.toByteArray(Charsets.UTF_8), Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
                val pluginQuery = if (f.ssPlugin.isNotBlank()) {
                    val full = if (f.ssPluginOpts.isNotBlank()) "${f.ssPlugin};${f.ssPluginOpts}" else f.ssPlugin
                    "?plugin=${encParam(full)}"
                } else ""
                "ss://$b64@${f.address.trim()}:$portNum$pluginQuery#$encRemark"
            }

            "SOCKS5" -> {
                val auth = if (f.socksUser.isNotBlank()) "${encParam(f.socksUser)}:${encParam(f.uuidOrPassword)}@" else ""
                "socks5://$auth${f.address.trim()}:$portNum#$encRemark"
            }

            "WG", "WIREGUARD", "AWG" -> buildString {
                appendLine("[Interface]")
                appendLine("PrivateKey = ${f.uuidOrPassword.trim()}")
                appendLine("Address = ${f.wgAddress.trim().ifBlank { "10.0.0.2/32" }}")
                if (f.wgDns.isNotBlank()) appendLine("DNS = ${f.wgDns.trim()}")
                appendLine("MTU = ${f.wgMtu.trim().ifBlank { "1420" }}")
                if (f.awgJc.isNotBlank()) appendLine("Jc = ${f.awgJc.trim()}")
                if (f.awgJmin.isNotBlank()) appendLine("Jmin = ${f.awgJmin.trim()}")
                if (f.awgJmax.isNotBlank()) appendLine("Jmax = ${f.awgJmax.trim()}")
                if (f.awgS1.isNotBlank()) appendLine("S1 = ${f.awgS1.trim()}")
                if (f.awgS2.isNotBlank()) appendLine("S2 = ${f.awgS2.trim()}")
                if (f.awgH1.isNotBlank()) appendLine("H1 = ${f.awgH1.trim()}")
                if (f.awgH2.isNotBlank()) appendLine("H2 = ${f.awgH2.trim()}")
                if (f.awgH3.isNotBlank()) appendLine("H3 = ${f.awgH3.trim()}")
                if (f.awgH4.isNotBlank()) appendLine("H4 = ${f.awgH4.trim()}")
                appendLine()
                appendLine("[Peer]")
                appendLine("PublicKey = ${f.wgPublicKey.trim()}")
                if (f.wgPresharedKey.isNotBlank()) appendLine("PresharedKey = ${f.wgPresharedKey.trim()}")
                appendLine("Endpoint = ${f.address.trim()}:${f.port.trim().ifBlank { "51820" }}")
                appendLine("AllowedIPs = ${f.wgAllowedIps.trim().ifBlank { "0.0.0.0/0, ::/0" }}")
                appendLine("PersistentKeepalive = ${f.wgKeepalive.trim().ifBlank { "25" }}")
                if (f.wgReserved.isNotBlank()) appendLine("Reserved = ${f.wgReserved.trim()}")
            }
            else -> ""
        }
    }

    private fun encParam(v: String): String = URLEncoder.encode(v, "UTF-8").replace("+", "%20")

    private fun parseRawJson(jsonStr: String): V2RayConfig? {
        return try {
            val obj = JSONObject(jsonStr)
            val outbounds = obj.optJSONArray("outbounds")
            val firstOutbound = outbounds?.optJSONObject(0)
            val isSingBoxJson = firstOutbound != null && firstOutbound.has("type") && !firstOutbound.has("protocol")
            if (isSingBoxJson) {
                val sbType = firstOutbound!!.optString("type", "sing-box").uppercase()
                val server = firstOutbound.optString("server", "custom")
                val port = firstOutbound.optInt("server_port", 443)
                return V2RayConfig(
                    remark = obj.optString("remark", "sing-box ($sbType)"),
                    protocol = if (sbType in setOf("HYSTERIA2", "TUIC", "SSH", "VLESS", "VMESS", "TROJAN", "SHADOWSOCKS", "WIREGUARD", "SOCKS")) sbType else "SINGBOX",
                    address = server,
                    port = port,
                    transport = "sing-box JSON",
                    security = if (firstOutbound.optJSONObject("tls")?.optBoolean("enabled") == true) "tls" else "",
                    rawUri = jsonStr,
                    xrayJson = obj.toString(2)
                )
            }
            val protocol = firstOutbound?.optString("protocol", "CUSTOM")?.uppercase() ?: "CUSTOM"
            if (!obj.has("inbounds")) {
                obj.put("inbounds", defaultInbounds())
            }
            V2RayConfig(
                remark = "Custom JSON ($protocol)",
                protocol = protocol,
                address = "custom",
                port = 443,
                transport = "JSON",
                security = "",
                rawUri = jsonStr,
                xrayJson = obj.toString(2)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseHysteria2(uriStr: String): V2RayConfig {
        val normalized = if (uriStr.startsWith("hy2://", ignoreCase = true)) {
            "hysteria2://" + uriStr.substring(6)
        } else uriStr
        val uri = Uri.parse(normalized)
        val host = uri.host ?: throw IllegalArgumentException("Missing host")
        val port = if (uri.port > 0) uri.port else 443
        val remark = decodeFragment(uri.fragment, "$host:$port")
        val obfs = uri.getQueryParameter("obfs") ?: ""
        return V2RayConfig(
            remark = remark,
            protocol = "HYSTERIA2",
            address = host,
            port = port,
            transport = if (obfs.isNotBlank()) "quic ($obfs)" else "quic",
            security = "tls",
            rawUri = uriStr,
            xrayJson = "{}"
        )
    }

    private fun parseTuic(uriStr: String): V2RayConfig {
        val uri = Uri.parse(uriStr)
        val host = uri.host ?: throw IllegalArgumentException("Missing host")
        val port = if (uri.port > 0) uri.port else 443
        val remark = decodeFragment(uri.fragment, "$host:$port")
        val cc = uri.getQueryParameter("congestion_control") ?: "bbr"
        return V2RayConfig(
            remark = remark,
            protocol = "TUIC",
            address = host,
            port = port,
            transport = "quic ($cc)",
            security = "tls",
            rawUri = uriStr,
            xrayJson = "{}"
        )
    }

    private fun parseWebProxy(uriStr: String): V2RayConfig {
        val normalized = if (uriStr.trim().startsWith("tg:webproxy", ignoreCase = true)) {
            "tg://" + uriStr.trim().substring(3)
        } else {
            uriStr.trim()
        }
        val uri = Uri.parse(normalized)
        val rawServer = uri.getQueryParameter("server")?.trim()?.takeIf { it.isNotEmpty() }
            ?: uri.getQueryParameter("host")?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("Missing server")
        val hostAndPort = rawServer.substringBefore("/")
        val cleanHost = if (hostAndPort.contains(":") && !hostAndPort.startsWith("[")) {
            hostAndPort.substringBefore(":")
        } else {
            hostAndPort
        }
        val embeddedPort = if (hostAndPort.contains(":") && !hostAndPort.startsWith("[")) {
            hostAndPort.substringAfter(":").toIntOrNull()
        } else null
        val port = uri.getQueryParameter("port")?.toIntOrNull() ?: embeddedPort ?: 443
        val secret = uri.getQueryParameter("secret")?.trim() ?: ""
        val remark = decodeFragment(uri.fragment, "WebProxy $cleanHost")
        val rawTgUri = buildString {
            append("tg://webproxy?server=${encParam(rawServer)}")
            if (port != 443) append("&port=$port")
            if (secret.isNotEmpty()) append("&secret=${encParam(secret)}")
        }
        return V2RayConfig(
            remark = remark,
            protocol = "WEBPROXY",
            address = cleanHost,
            port = port,
            transport = "webproxy",
            security = "https",
            rawUri = rawTgUri,
            xrayJson = "{}",
            containerType = "TELEGRAM"
        )
    }

    private fun parseMtproto(uriStr: String): V2RayConfig {
        val uri = Uri.parse(uriStr.trim())
        val server = uri.getQueryParameter("server")?.trim()?.takeIf { it.isNotEmpty() } ?: throw IllegalArgumentException("Missing server")
        val port = uri.getQueryParameter("port")?.toIntOrNull() ?: 443
        val secret = uri.getQueryParameter("secret")?.trim()?.takeIf { it.isNotEmpty() } ?: throw IllegalArgumentException("Missing secret")
        val remark = decodeFragment(uri.fragment, "MTProto $server:$port")
        return V2RayConfig(
            remark = remark,
            protocol = "MTPROTO",
            address = server,
            port = port,
            transport = "mtproto",
            security = "tls",
            rawUri = "tg://proxy?server=$server&port=$port&secret=$secret",
            xrayJson = "{}",
            containerType = "TELEGRAM"
        )
    }

    private fun parseTgSocks(uriStr: String): V2RayConfig {
        val uri = Uri.parse(uriStr.trim())
        val server = uri.getQueryParameter("server")?.trim()?.takeIf { it.isNotEmpty() } ?: throw IllegalArgumentException("Missing server")
        val port = uri.getQueryParameter("port")?.toIntOrNull() ?: 1080
        val user = uri.getQueryParameter("user") ?: ""
        val pass = uri.getQueryParameter("pass") ?: ""
        val remark = decodeFragment(uri.fragment, "SOCKS5 $server:$port")
        val authPart = if (user.isNotEmpty()) "${encParam(user)}:${encParam(pass)}@" else ""
        val socksUri = "socks5://$authPart$server:$port"
        val baseSocks = runCatching { parseSocks(socksUri) }.getOrNull()
        return V2RayConfig(
            remark = remark,
            protocol = "TG_SOCKS",
            address = server,
            port = port,
            transport = if (user.isNotEmpty()) "socks5 (auth)" else "socks5",
            security = "none",
            rawUri = uriStr.trim(),
            xrayJson = baseSocks?.xrayJson ?: "{}",
            containerType = "TELEGRAM"
        )
    }

    private fun parseSsh(uriStr: String): V2RayConfig {
        val uri = Uri.parse(uriStr)
        val host = uri.host ?: throw IllegalArgumentException("Missing host")
        val port = if (uri.port > 0) uri.port else 22
        val remark = decodeFragment(uri.fragment, "$host:$port")
        return V2RayConfig(
            remark = remark,
            protocol = "SSH",
            address = host,
            port = port,
            transport = "ssh",
            security = "ssh",
            rawUri = uriStr,
            xrayJson = "{}"
        )
    }

    private fun parseVless(uriStr: String): V2RayConfig {
        val uri = Uri.parse(uriStr)
        val uuid = uri.userInfo ?: throw IllegalArgumentException("Missing UUID")
        val host = uri.host ?: throw IllegalArgumentException("Missing host")
        val port = if (uri.port > 0) uri.port else 443
        val remark = decodeFragment(uri.fragment, "$host:$port")

        val encryption = uri.getQueryParameter("encryption") ?: "none"
        val flow = uri.getQueryParameter("flow") ?: ""
        val security = uri.getQueryParameter("security") ?: "none"
        val network = uri.getQueryParameter("type") ?: "tcp"

        val userObj = JSONObject().apply {
            put("id", uuid)
            put("encryption", encryption)
            if (flow.isNotEmpty()) put("flow", flow)
        }

        val vnextObj = JSONObject().apply {
            put("address", host)
            put("port", port)
            put("users", JSONArray().put(userObj))
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vless")
            put("settings", JSONObject().put("vnext", JSONArray().put(vnextObj)))
            put("streamSettings", buildStreamSettings(uri, network, security))
        }

        return V2RayConfig(
            remark = remark,
            protocol = "VLESS",
            address = host,
            port = port,
            transport = network.uppercase(),
            security = if (security != "none") security.uppercase() else "",
            rawUri = uriStr,
            xrayJson = wrapXrayConfig(outbound)
        )
    }

    private fun parseVmess(uriStr: String): V2RayConfig {
        val b64 = uriStr.removePrefix("vmess://").trim()
        val jsonStr = decodeBase64(b64)
        val vmess = JSONObject(jsonStr)

        val host = vmess.getString("add")
        val port = vmess.optString("port", "443").toIntOrNull() ?: vmess.optInt("port", 443)
        val uuid = vmess.getString("id")
        val alterId = vmess.optString("aid", "0").toIntOrNull() ?: vmess.optInt("aid", 0)
        val scy = vmess.optString("scy", "auto").ifEmpty { "auto" }
        val remark = vmess.optString("ps", "$host:$port").ifEmpty { "$host:$port" }
        val network = vmess.optString("net", "tcp").ifEmpty { "tcp" }
        val tls = vmess.optString("tls", "none").ifEmpty { "none" }
        val sni = vmess.optString("sni", "")
        val wsHost = vmess.optString("host", "")
        val wsPath = vmess.optString("path", "/")
        val headerType = vmess.optString("type", "none")
        val fp = vmess.optString("fp", "")
        val alpn = vmess.optString("alpn", "")

        val userObj = JSONObject().apply {
            put("id", uuid)
            put("alterId", alterId)
            put("security", scy)
        }

        val vnextObj = JSONObject().apply {
            put("address", host)
            put("port", port)
            put("users", JSONArray().put(userObj))
        }

        val stream = JSONObject().apply {
            put("network", network)
            put("security", tls)
            put("sockopt", defaultSockopt())
            if (tls == "tls") {
                put("tlsSettings", JSONObject().apply {
                    val serverName = sni.ifEmpty { wsHost.ifEmpty { host } }
                    if (serverName.isNotEmpty()) put("serverName", serverName)
                    if (fp.isNotEmpty()) put("fingerprint", fp)
                    val alpnList = alpn.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (alpnList.isNotEmpty()) put("alpn", JSONArray(alpnList))
                })
            }
            when (network) {
                "ws" -> put("wsSettings", JSONObject().apply {
                    put("path", wsPath.ifEmpty { "/" })
                    if (wsHost.isNotEmpty()) {
                        put("host", wsHost)
                    }
                })
                "xhttp", "splithttp" -> put("xhttpSettings", JSONObject().apply {
                    put("path", wsPath.ifEmpty { "/" })
                    if (wsHost.isNotEmpty()) put("host", wsHost)
                })
                "grpc" -> put("grpcSettings", JSONObject().apply {
                    put("serviceName", wsPath)
                })
                "tcp" -> if (headerType == "http") {
                    put("tcpSettings", JSONObject().apply {
                        put("header", JSONObject().apply {
                            put("type", "http")
                            if (wsHost.isNotEmpty()) {
                                put("request", JSONObject().put("headers", JSONObject().put("Host", JSONArray().put(wsHost))))
                            }
                        })
                    })
                }
            }
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "vmess")
            put("settings", JSONObject().put("vnext", JSONArray().put(vnextObj)))
            put("streamSettings", stream)
        }

        return V2RayConfig(
            remark = remark,
            protocol = "VMESS",
            address = host,
            port = port,
            transport = network.uppercase(),
            security = if (tls != "none") tls.uppercase() else "",
            rawUri = uriStr,
            xrayJson = wrapXrayConfig(outbound)
        )
    }

    private fun parseTrojan(uriStr: String): V2RayConfig {
        val uri = Uri.parse(uriStr)
        val password = uri.userInfo ?: throw IllegalArgumentException("Missing password")
        val host = uri.host ?: throw IllegalArgumentException("Missing host")
        val port = if (uri.port > 0) uri.port else 443
        val remark = decodeFragment(uri.fragment, "$host:$port")
        val security = uri.getQueryParameter("security") ?: "tls"
        val network = uri.getQueryParameter("type") ?: "tcp"

        val serverObj = JSONObject().apply {
            put("address", host)
            put("port", port)
            put("password", password)
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "trojan")
            put("settings", JSONObject().put("servers", JSONArray().put(serverObj)))
            put("streamSettings", buildStreamSettings(uri, network, security))
        }

        return V2RayConfig(
            remark = remark,
            protocol = "TROJAN",
            address = host,
            port = port,
            transport = network.uppercase(),
            security = if (security != "none") security.uppercase() else "",
            rawUri = uriStr,
            xrayJson = wrapXrayConfig(outbound)
        )
    }

    private fun parseShadowsocks(uriStr: String): V2RayConfig {
        val withoutScheme = uriStr.removePrefix("ss://")
        val hashIndex = withoutScheme.indexOf('#')
        val remarkRaw = if (hashIndex >= 0) withoutScheme.substring(hashIndex + 1) else ""
        val mainPart = if (hashIndex >= 0) withoutScheme.substring(0, hashIndex) else withoutScheme
        val queryIndex = mainPart.indexOf('?')
        val authorityPart = if (queryIndex >= 0) mainPart.substring(0, queryIndex) else mainPart

        val (method, password, host, port) = if (authorityPart.contains("@")) {
            val atIdx = authorityPart.lastIndexOf('@')
            val userInfoRaw = authorityPart.substring(0, atIdx)
            val hostPort = authorityPart.substring(atIdx + 1)
            val decodedUser = if (userInfoRaw.contains(":")) userInfoRaw else decodeBase64(userInfoRaw)
            val colonIdx = decodedUser.indexOf(':')
            val m = decodedUser.substring(0, colonIdx)
            val p = decodedUser.substring(colonIdx + 1)
            val hpColon = hostPort.lastIndexOf(':')
            val h = hostPort.substring(0, hpColon).trim('[', ']')
            val pt = hostPort.substring(hpColon + 1).toInt()
            listOf(m, p, h, pt.toString())
        } else {
            val decoded = decodeBase64(authorityPart)
            val atIdx = decoded.lastIndexOf('@')
            val userPart = decoded.substring(0, atIdx)
            val hostPort = decoded.substring(atIdx + 1)
            val colonIdx = userPart.indexOf(':')
            val hpColon = hostPort.lastIndexOf(':')
            listOf(
                userPart.substring(0, colonIdx),
                userPart.substring(colonIdx + 1),
                hostPort.substring(0, hpColon).trim('[', ']'),
                hostPort.substring(hpColon + 1)
            )
        }

        val remark = decodeFragment(remarkRaw.ifEmpty { null }, "$host:$port")
        val serverObj = JSONObject().apply {
            put("address", host)
            put("port", port.toInt())
            put("method", method)
            put("password", password)
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "shadowsocks")
            put("settings", JSONObject().put("servers", JSONArray().put(serverObj)))
            put("streamSettings", JSONObject().put("sockopt", defaultSockopt()))
        }

        return V2RayConfig(
            remark = remark,
            protocol = "SS",
            address = host,
            port = port.toInt(),
            transport = "AEAD",
            security = "",
            rawUri = uriStr,
            xrayJson = wrapXrayConfig(outbound)
        )
    }

    private fun parseSocks(uriStr: String): V2RayConfig {
        val normalized = uriStr.replaceFirst("socks5://", "socks://", ignoreCase = true)
        val uri = Uri.parse(normalized)
        val host = uri.host ?: throw IllegalArgumentException("Missing host")
        val port = if (uri.port > 0) uri.port else 1080
        val remark = decodeFragment(uri.fragment, "$host:$port")
        val userInfo = uri.userInfo

        val serverObj = JSONObject().apply {
            put("address", host)
            put("port", port)
            if (!userInfo.isNullOrBlank() && userInfo.contains(":")) {
                val user = userInfo.substringBefore(":")
                val pass = userInfo.substringAfter(":")
                put("users", JSONArray().put(JSONObject().apply {
                    put("user", user)
                    put("pass", pass)
                }))
            }
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "socks")
            put("settings", JSONObject().put("servers", JSONArray().put(serverObj)))
            put("streamSettings", JSONObject().put("sockopt", defaultSockopt()))
        }

        return V2RayConfig(
            remark = remark,
            protocol = "SOCKS5",
            address = host,
            port = port,
            transport = "SOCKS5",
            security = "",
            rawUri = uriStr,
            xrayJson = wrapXrayConfig(outbound)
        )
    }

    private fun parseWireGuardConf(conf: String, defaultName: String): V2RayConfig? {
        var privateKey = ""
        var address = "10.0.0.2/32"
        var dns = "1.1.1.1, 8.8.8.8"
        var publicKey = ""
        var presharedKey = ""
        var endpoint = ""
        var allowedIps = "0.0.0.0/0, ::/0"
        var keepAlive = 25
        var mtu = 1420
        var reservedStr = ""
        var hasAmnezia = false

        conf.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith(";") || line.startsWith("[")) return@forEach
            val idx = line.indexOf('=')
            if (idx <= 0) return@forEach
            val key = line.substring(0, idx).trim().lowercase()
            val value = line.substring(idx + 1).trim()
            when (key) {
                "privatekey" -> privateKey = value
                "address" -> address = value
                "dns" -> dns = value
                "mtu" -> mtu = value.toIntOrNull() ?: 1420
                "publickey" -> publicKey = value
                "presharedkey" -> presharedKey = value
                "endpoint" -> endpoint = value
                "allowedips" -> allowedIps = value
                "persistentkeepalive" -> keepAlive = value.toIntOrNull() ?: 25
                "reserved" -> reservedStr = value
                "jc", "jmin", "jmax", "s1", "s2", "s3", "s4", "h1", "h2", "h3", "h4", "i1", "i2", "i3", "i4", "i5",
                "headerprotectionkey", "contentpaddingaddition", "rekeyaftertime", "rekeytimeout",
                "rejectaftertime", "keepalivetimeout", "maxhandshakeattempts", "randomtrailers", "disablecookies" -> hasAmnezia = true
            }
        }

        if (privateKey.isBlank() || publicKey.isBlank() || endpoint.isBlank()) return null
        val epColon = endpoint.lastIndexOf(':')
        if (epColon <= 0) return null
        val host = endpoint.substring(0, epColon).trim('[', ']')
        val port = endpoint.substring(epColon + 1).toIntOrNull() ?: 51820

        val addrArr = JSONArray().apply {
            address.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) }
            if (length() == 0) put("10.0.0.2/32")
        }
        val allowedArr = JSONArray().apply {
            allowedIps.split(",").map { it.trim() }.filter { it.isNotEmpty() }.forEach { put(it) }
            if (length() == 0) {
                put("0.0.0.0/0")
                put("::/0")
            }
        }

        val peer = JSONObject().apply {
            put("publicKey", publicKey)
            if (presharedKey.isNotBlank()) put("preSharedKey", presharedKey)
            put("endpoint", "$host:$port")
            put("allowedIPs", allowedArr)
            put("keepAlive", keepAlive)
        }

        val settingsObj = JSONObject().apply {
            put("secretKey", privateKey)
            put("address", addrArr)
            put("peers", JSONArray().put(peer))
            put("mtu", mtu)
            if (reservedStr.isNotBlank()) {
                val resInts = reservedStr.split(",").mapNotNull { it.trim().toIntOrNull() }
                if (resInts.size == 3) {
                    put("reserved", JSONArray(resInts))
                }
            }
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "wireguard")
            put("settings", settingsObj)
        }

        return V2RayConfig(
            remark = defaultName,
            protocol = if (hasAmnezia) "AWG" else "WG",
            address = host,
            port = port,
            transport = if (hasAmnezia) "AWG" else "UDP",
            security = if (hasAmnezia) "AMNEZIAWG" else "WIREGUARD",
            rawUri = conf,
            xrayJson = wrapXrayConfig(outbound)
        )
    }

    private fun parseWireGuardUri(uriStr: String): V2RayConfig? {
        val raw = uriStr.trim()
        val normalized = when {
            raw.startsWith("wg://", ignoreCase = true) -> "wireguard://" + raw.substring(5)
            raw.startsWith("awg://", ignoreCase = true) -> "wireguard://" + raw.substring(6)
            else -> raw
        }
        val uri = Uri.parse(normalized)
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = if (uri.port > 0) uri.port else 51820
        val privateKey = uri.userInfo?.let { URLDecoder.decode(it, "UTF-8") }?.takeIf { it.isNotBlank() }
            ?: uri.getQueryParameter("privatekey")
            ?: return null
        val publicKey = uri.getQueryParameter("publickey")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val address = uri.getQueryParameter("address")?.trim()?.ifBlank { "10.0.0.2/32" } ?: "10.0.0.2/32"
        val dns = uri.getQueryParameter("dns")?.trim()?.ifBlank { "1.1.1.1, 8.8.8.8" } ?: "1.1.1.1, 8.8.8.8"
        val mtu = uri.getQueryParameter("mtu")?.toIntOrNull() ?: 1420
        val presharedKey = uri.getQueryParameter("presharedkey")?.trim() ?: ""
        val allowedIps = uri.getQueryParameter("allowedips")?.trim()?.ifBlank { "0.0.0.0/0, ::/0" } ?: "0.0.0.0/0, ::/0"
        val keepAlive = uri.getQueryParameter("keepalive")?.toIntOrNull() ?: 25
        val reserved = uri.getQueryParameter("reserved")?.trim() ?: ""
        val jc = uri.getQueryParameter("jc")?.trim() ?: ""
        val jmin = uri.getQueryParameter("jmin")?.trim() ?: ""
        val jmax = uri.getQueryParameter("jmax")?.trim() ?: ""
        val s1 = uri.getQueryParameter("s1")?.trim() ?: ""
        val s2 = uri.getQueryParameter("s2")?.trim() ?: ""
        val h1 = uri.getQueryParameter("h1")?.trim() ?: ""
        val h2 = uri.getQueryParameter("h2")?.trim() ?: ""
        val h3 = uri.getQueryParameter("h3")?.trim() ?: ""
        val h4 = uri.getQueryParameter("h4")?.trim() ?: ""

        val remark = decodeFragment(uri.fragment, "WG $host:$port")
        val confText = buildString {
            appendLine("[Interface]")
            appendLine("PrivateKey = $privateKey")
            appendLine("Address = $address")
            appendLine("DNS = $dns")
            appendLine("MTU = $mtu")
            if (jc.isNotEmpty()) appendLine("Jc = $jc")
            if (jmin.isNotEmpty()) appendLine("Jmin = $jmin")
            if (jmax.isNotEmpty()) appendLine("Jmax = $jmax")
            if (s1.isNotEmpty()) appendLine("S1 = $s1")
            if (s2.isNotEmpty()) appendLine("S2 = $s2")
            if (h1.isNotEmpty()) appendLine("H1 = $h1")
            if (h2.isNotEmpty()) appendLine("H2 = $h2")
            if (h3.isNotEmpty()) appendLine("H3 = $h3")
            if (h4.isNotEmpty()) appendLine("H4 = $h4")
            appendLine()
            appendLine("[Peer]")
            appendLine("PublicKey = $publicKey")
            if (presharedKey.isNotEmpty()) appendLine("PresharedKey = $presharedKey")
            appendLine("Endpoint = $host:$port")
            appendLine("AllowedIPs = $allowedIps")
            appendLine("PersistentKeepalive = $keepAlive")
            if (reserved.isNotEmpty()) appendLine("Reserved = $reserved")
        }
        return parseWireGuardConf(confText, remark)
    }

    private fun buildStreamSettings(uri: Uri, network: String, security: String): JSONObject {
        val host = uri.host ?: ""
        val sni = uri.getQueryParameter("sni") ?: host
        val fp = uri.getQueryParameter("fp") ?: "chrome"
        val alpn = uri.getQueryParameter("alpn") ?: ""
        val pcs = uri.getQueryParameter("pcs") ?: ""

        return JSONObject().apply {
            put("network", network)
            put("security", security)
            put("sockopt", defaultSockopt())
            when (security) {
                "tls" -> put("tlsSettings", JSONObject().apply {
                    if (sni.isNotEmpty()) put("serverName", sni)
                    if (fp.isNotEmpty()) put("fingerprint", fp)
                    val alpnList = alpn.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    if (alpnList.isNotEmpty()) put("alpn", JSONArray(alpnList))
                    if (pcs.isNotEmpty()) put("pinnedPeerCertSha256", pcs)
                })
                "reality" -> put("realitySettings", JSONObject().apply {
                    put("serverName", sni)
                    put("fingerprint", fp.ifEmpty { "chrome" })
                    put("publicKey", uri.getQueryParameter("pbk") ?: "")
                    put("shortId", uri.getQueryParameter("sid") ?: "")
                    val spx = uri.getQueryParameter("spx") ?: "/"
                    put("spiderX", spx)
                })
            }
            when (network) {
                "ws" -> put("wsSettings", JSONObject().apply {
                    put("path", uri.getQueryParameter("path") ?: "/")
                    val wsHost = uri.getQueryParameter("host") ?: ""
                    if (wsHost.isNotEmpty()) {
                        put("host", wsHost)
                    }
                })
                "httpupgrade" -> put("httpupgradeSettings", JSONObject().apply {
                    put("path", uri.getQueryParameter("path") ?: "/")
                    val huHost = uri.getQueryParameter("host") ?: ""
                    if (huHost.isNotEmpty()) put("host", huHost)
                })
                "xhttp", "splithttp" -> put("xhttpSettings", JSONObject().apply {
                    put("path", uri.getQueryParameter("path") ?: "/")
                    val xHost = uri.getQueryParameter("host") ?: ""
                    if (xHost.isNotEmpty()) put("host", xHost)
                })
                "grpc" -> put("grpcSettings", JSONObject().apply {
                    put("serviceName", uri.getQueryParameter("serviceName") ?: "")
                    put("multiMode", uri.getQueryParameter("mode") == "multi")
                })
            }
        }
    }

    private fun defaultSockopt(): JSONObject = JSONObject().apply {
        put("tcpKeepAliveInterval", 15)
        put("tcpNoDelay", true)
    }

    private fun defaultInbounds(): JSONArray = JSONArray().apply {
        put(JSONObject().apply {
            put("tag", "socks-in")
            put("port", SOCKS_PORT)
            put("listen", "127.0.0.1")
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("auth", "noauth")
                put("udp", true)
            })
            put("sniffing", JSONObject().apply {
                put("enabled", true)
                put("destOverride", JSONArray().put("http").put("tls").put("quic"))
            })
        })
        put(JSONObject().apply {
            put("tag", "http-in")
            put("port", HTTP_PORT)
            put("listen", "127.0.0.1")
            put("protocol", "http")
        })
    }

    private fun wrapXrayConfig(proxyOutbound: JSONObject): String {
        val root = JSONObject().apply {
            put("log", JSONObject().put("loglevel", "warning"))
            put("policy", JSONObject().apply {
                put("levels", JSONObject().apply {
                    put("0", JSONObject().apply {
                        put("handshake", 6)
                        put("connIdle", 300)
                        put("uplinkOnly", 2)
                        put("downlinkOnly", 5)
                        put("bufferSize", 512)
                    })
                })
            })
            put("inbounds", defaultInbounds())
            put("outbounds", JSONArray().apply {
                put(proxyOutbound)
                put(JSONObject().apply {
                    put("tag", "direct")
                    put("protocol", "freedom")
                    put("streamSettings", JSONObject().put("sockopt", defaultSockopt()))
                })
                put(JSONObject().apply {
                    put("tag", "block")
                    put("protocol", "blackhole")
                })
            })
            put("dns", JSONObject().apply {
                put("servers", JSONArray().put("1.1.1.1").put("8.8.8.8"))
            })
            put("routing", JSONObject().apply {
                put("domainStrategy", "IPIfNonMatch")
                put("rules", JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "field")
                        put("ip", JSONArray().apply {
                            put("127.0.0.0/8")
                            put("10.0.0.0/8")
                            put("172.16.0.0/12")
                            put("192.168.0.0/16")
                        })
                        put("outboundTag", "direct")
                    })
                })
            })
        }
        return root.toString(2)
    }

    private fun decodeFragment(fragment: String?, fallback: String): String {
        if (fragment.isNullOrBlank()) return fallback
        return try {
            URLDecoder.decode(fragment, "UTF-8").ifBlank { fallback }
        } catch (_: Exception) {
            fragment
        }
    }

    private fun decodeBase64(input: String): String {
        val padded = input.replace('-', '+').replace('_', '/')
            .let { s -> s + "=".repeat((4 - s.length % 4) % 4) }
        return String(Base64.decode(padded, Base64.DEFAULT), Charsets.UTF_8)
    }
}
