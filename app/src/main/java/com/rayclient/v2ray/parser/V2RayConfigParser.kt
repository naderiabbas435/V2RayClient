package com.rayclient.v2ray.parser

import android.net.Uri
import android.util.Base64
import com.rayclient.v2ray.model.V2RayConfig
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder

object V2RayConfigParser {

    const val SOCKS_PORT = 10808
    const val HTTP_PORT = 10809

    fun parseMultiple(input: String, fileName: String = ""): List<V2RayConfig> {
        val trimmed = input.trim()
        if (trimmed.startsWith("{")) {
            return listOfNotNull(parseRawJson(trimmed))
        }
        if (trimmed.contains("[Interface]") && trimmed.contains("[Peer]")) {
            return listOfNotNull(parseWireGuardConf(trimmed, fileName.ifBlank { "WireGuard" }))
        }
        return trimmed.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { parseSingleUri(it) }
    }

    fun parseSingleUri(uriStr: String): V2RayConfig? {
        return try {
            when {
                uriStr.startsWith("vless://", ignoreCase = true) -> parseVless(uriStr)
                uriStr.startsWith("vmess://", ignoreCase = true) -> parseVmess(uriStr)
                uriStr.startsWith("trojan://", ignoreCase = true) -> parseTrojan(uriStr)
                uriStr.startsWith("ss://", ignoreCase = true) -> parseShadowsocks(uriStr)
                uriStr.startsWith("socks5://", ignoreCase = true) ||
                    uriStr.startsWith("socks://", ignoreCase = true) -> parseSocks(uriStr)
                uriStr.trim().startsWith("{") -> parseRawJson(uriStr.trim())
                uriStr.contains("[Interface]") && uriStr.contains("[Peer]") -> parseWireGuardConf(uriStr, "WireGuard")
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseRawJson(jsonStr: String): V2RayConfig? {
        return try {
            val obj = JSONObject(jsonStr)
            val outbounds = obj.optJSONArray("outbounds")
            val firstOutbound = outbounds?.optJSONObject(0)
            val protocol = firstOutbound?.optString("protocol", "CUSTOM")?.uppercase() ?: "CUSTOM"
            if (!obj.has("inbounds")) {
                obj.put("inbounds", defaultInbounds())
            }
            V2RayConfig(
                remark = "Custom JSON ($protocol)",
                protocol = protocol,
                address = "custom",
                port = 443,
                transport = "json",
                security = "",
                rawUri = jsonStr,
                xrayJson = obj.toString(2)
            )
        } catch (_: Exception) {
            null
        }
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
                    if (alpn.isNotEmpty()) put("alpn", JSONArray(alpn.split(",")))
                })
            }
            when (network) {
                "ws" -> put("wsSettings", JSONObject().apply {
                    put("path", wsPath.ifEmpty { "/" })
                    if (wsHost.isNotEmpty()) {
                        put("headers", JSONObject().put("Host", wsHost))
                    }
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
        var publicKey = ""
        var endpoint = ""
        var mtu = 1420

        conf.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("[")) return@forEach
            val idx = line.indexOf('=')
            if (idx <= 0) return@forEach
            val key = line.substring(0, idx).trim().lowercase()
            val value = line.substring(idx + 1).trim()
            when (key) {
                "privatekey" -> privateKey = value
                "address" -> address = value.split(",").first().trim()
                "mtu" -> mtu = value.toIntOrNull() ?: 1420
                "publickey" -> publicKey = value
                "endpoint" -> endpoint = value
            }
        }

        if (privateKey.isBlank() || publicKey.isBlank() || endpoint.isBlank()) return null
        val epColon = endpoint.lastIndexOf(':')
        if (epColon <= 0) return null
        val host = endpoint.substring(0, epColon).trim('[', ']')
        val port = endpoint.substring(epColon + 1).toIntOrNull() ?: 51820

        val peer = JSONObject().apply {
            put("publicKey", publicKey)
            put("endpoint", "$host:$port")
            put("allowedIPs", JSONArray().put("0.0.0.0/0").put("::/0"))
        }

        val outbound = JSONObject().apply {
            put("tag", "proxy")
            put("protocol", "wireguard")
            put("settings", JSONObject().apply {
                put("secretKey", privateKey)
                put("address", JSONArray().put(address))
                put("peers", JSONArray().put(peer))
                put("mtu", mtu)
            })
        }

        return V2RayConfig(
            remark = defaultName,
            protocol = "WG",
            address = host,
            port = port,
            transport = "UDP",
            security = "NOISE",
            rawUri = conf,
            xrayJson = wrapXrayConfig(outbound)
        )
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
                    if (alpn.isNotEmpty()) put("alpn", JSONArray(alpn.split(",")))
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
                        put("headers", JSONObject().put("Host", wsHost))
                    }
                })
                "httpupgrade" -> put("httpupgradeSettings", JSONObject().apply {
                    put("path", uri.getQueryParameter("path") ?: "/")
                    val huHost = uri.getQueryParameter("host") ?: ""
                    if (huHost.isNotEmpty()) put("host", huHost)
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
