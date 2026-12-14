package com.rayclient.v2ray.vpn

import android.net.Uri
import android.util.Base64
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.parser.V2RayConfigParser
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

object SingBoxConfigBuilder {

    fun isSingBoxNativeProtocol(protocol: String): Boolean {
        val p = protocol.uppercase()
        return p == "HYSTERIA2" || p == "HY2" || p == "TUIC" || p == "SSH" || p == "SINGBOX"
    }

    fun build(
        config: V2RayConfig,
        socksPort: Int = V2RayConfigParser.SOCKS_PORT,
        clashApiPort: Int = 9090
    ): String {
        val raw = config.rawUri.trim()
        // If user imported a native sing-box JSON config directly
        if (raw.startsWith("{")) {
            try {
                val obj = JSONObject(raw)
                val outbounds = obj.optJSONArray("outbounds")
                val first = outbounds?.optJSONObject(0)
                if (first != null && first.has("type") && !first.has("protocol")) {
                    obj.put("inbounds", JSONArray().put(socksInbound(socksPort)))
                    if (clashApiPort > 0 && !obj.has("experimental")) {
                        obj.put(
                            "experimental",
                            JSONObject().put(
                                "clash_api",
                                JSONObject().put("external_controller", "127.0.0.1:$clashApiPort")
                            )
                        )
                    }
                    return obj.toString(2)
                }
            } catch (_: Exception) {
            }
        }

        val proxyOutbound = buildOutbound(config)
            ?: throw IllegalArgumentException("Unsupported protocol for sing-box: ${config.protocol}")

        val root = JSONObject().apply {
            put("log", JSONObject().apply {
                put("level", "info")
                put("timestamp", true)
            })
            put("inbounds", JSONArray().put(socksInbound(socksPort)))
            put("outbounds", JSONArray().apply {
                put(proxyOutbound)
                put(JSONObject().apply {
                    put("type", "direct")
                    put("tag", "direct")
                })
            })
            put("route", JSONObject().apply {
                put("final", "proxy")
                put("rules", JSONArray().put(JSONObject().apply {
                    put("ip_is_private", true)
                    put("outbound", "direct")
                }))
            })
            if (clashApiPort > 0) {
                put("experimental", JSONObject().apply {
                    put("clash_api", JSONObject().apply {
                        put("external_controller", "127.0.0.1:$clashApiPort")
                    })
                })
            }
        }
        return root.toString(2)
    }

    private fun socksInbound(port: Int): JSONObject = JSONObject().apply {
        put("type", "socks")
        put("tag", "socks-in")
        put("listen", "127.0.0.1")
        put("listen_port", port)
    }

    private fun buildOutbound(config: V2RayConfig): JSONObject? {
        val raw = config.rawUri.trim()
        val proto = config.protocol.uppercase()

        if (proto == "HYSTERIA2" || proto == "HY2" ||
            raw.startsWith("hysteria2://", true) || raw.startsWith("hy2://", true)
        ) {
            return buildHysteria2FromUri(raw, config)
        }
        if (proto == "TUIC" || raw.startsWith("tuic://", true)) {
            return buildTuicFromUri(raw, config)
        }
        if (proto == "SSH" || raw.startsWith("ssh://", true)) {
            return buildSshFromUri(raw, config)
        }
        if (raw.startsWith("vless://", true)) return buildVlessFromUri(raw)
        if (raw.startsWith("vmess://", true)) return buildVmessFromUri(raw)
        if (raw.startsWith("trojan://", true)) return buildTrojanFromUri(raw)
        if (raw.startsWith("ss://", true)) return buildShadowsocksFromUri(raw)
        if (raw.startsWith("socks5://", true) || raw.startsWith("socks://", true)) return buildSocksFromUri(raw)

        // Fallback: convert from stored xrayJson outbound
        return buildFromXrayJson(config)
    }

    private fun buildHysteria2FromUri(raw: String, config: V2RayConfig): JSONObject {
        val normalized = if (raw.startsWith("hy2://", true)) "hysteria2://" + raw.substring(6) else raw
        val uri = Uri.parse(normalized)
        val host = uri.host ?: config.address
        val port = if (uri.port > 0) uri.port else config.port
        val password = uri.userInfo ?: ""
        val sni = uri.getQueryParameter("sni") ?: host
        val insecure = uri.getQueryParameter("insecure") == "1" || uri.getQueryParameter("allowInsecure") == "1"
        val alpn = uri.getQueryParameter("alpn")
        val obfs = uri.getQueryParameter("obfs") ?: ""
        val obfsPass = uri.getQueryParameter("obfs-password") ?: ""

        return JSONObject().apply {
            put("type", "hysteria2")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("password", password)
            if (obfs.equals("salamander", ignoreCase = true) && obfsPass.isNotBlank()) {
                put("obfs", JSONObject().apply {
                    put("type", "salamander")
                    put("password", obfsPass)
                })
            }
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", sni)
                put("insecure", insecure)
                if (!alpn.isNullOrBlank()) {
                    put("alpn", JSONArray(alpn.split(",").map { it.trim() }.filter { it.isNotEmpty() }))
                }
            })
        }
    }

    private fun buildTuicFromUri(raw: String, config: V2RayConfig): JSONObject {
        val uri = Uri.parse(raw)
        val host = uri.host ?: config.address
        val port = if (uri.port > 0) uri.port else config.port
        val userInfo = uri.userInfo ?: ""
        val parts = userInfo.split(":", limit = 2)
        val uuid = parts.getOrElse(0) { "" }
        val password = parts.getOrElse(1) { "" }
        val cc = uri.getQueryParameter("congestion_control") ?: "bbr"
        val udpMode = uri.getQueryParameter("udp_relay_mode") ?: "native"
        val sni = uri.getQueryParameter("sni") ?: host
        val insecure = uri.getQueryParameter("allow_insecure") == "1" || uri.getQueryParameter("insecure") == "1"
        val alpn = uri.getQueryParameter("alpn") ?: "h3"

        return JSONObject().apply {
            put("type", "tuic")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("uuid", uuid)
            if (password.isNotBlank()) put("password", password)
            put("congestion_control", cc)
            put("udp_relay_mode", udpMode)
            put("tls", JSONObject().apply {
                put("enabled", true)
                put("server_name", sni)
                put("insecure", insecure)
                put("alpn", JSONArray(alpn.split(",").map { it.trim() }.filter { it.isNotEmpty() }))
            })
        }
    }

    private fun buildSshFromUri(raw: String, config: V2RayConfig): JSONObject {
        val uri = Uri.parse(raw)
        val host = uri.host ?: config.address
        val port = if (uri.port > 0) uri.port else config.port
        val userInfo = uri.userInfo ?: ""
        val parts = userInfo.split(":", limit = 2)
        val user = URLDecoder.decode(parts.getOrElse(0) { "root" }, "UTF-8")
        val pass = URLDecoder.decode(parts.getOrElse(1) { "" }, "UTF-8")
        return JSONObject().apply {
            put("type", "ssh")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("user", user)
            put("password", pass)
        }
    }

    private fun buildVlessFromUri(raw: String): JSONObject {
        val uri = Uri.parse(raw)
        val uuid = uri.userInfo ?: ""
        val host = uri.host ?: ""
        val port = if (uri.port > 0) uri.port else 443
        val flow = uri.getQueryParameter("flow") ?: ""
        val security = uri.getQueryParameter("security") ?: "none"
        val network = uri.getQueryParameter("type") ?: "tcp"

        return JSONObject().apply {
            put("type", "vless")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("uuid", uuid)
            if (flow.isNotBlank()) put("flow", flow)
            buildTlsObject(
                security = security,
                sni = uri.getQueryParameter("sni") ?: uri.getQueryParameter("host") ?: host,
                fp = uri.getQueryParameter("fp") ?: "",
                alpn = uri.getQueryParameter("alpn") ?: "",
                insecure = uri.getQueryParameter("allowInsecure") == "1",
                pbk = uri.getQueryParameter("pbk") ?: "",
                sid = uri.getQueryParameter("sid") ?: ""
            )?.let { put("tls", it) }
            buildTransportObject(
                network = network,
                path = uri.getQueryParameter("path") ?: uri.getQueryParameter("serviceName") ?: "/",
                host = uri.getQueryParameter("host") ?: uri.getQueryParameter("authority") ?: ""
            )?.let { put("transport", it) }
        }
    }

    private fun buildTrojanFromUri(raw: String): JSONObject {
        val uri = Uri.parse(raw)
        val password = uri.userInfo ?: ""
        val host = uri.host ?: ""
        val port = if (uri.port > 0) uri.port else 443
        val security = uri.getQueryParameter("security") ?: "tls"
        val network = uri.getQueryParameter("type") ?: "tcp"

        return JSONObject().apply {
            put("type", "trojan")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("password", password)
            buildTlsObject(
                security = security,
                sni = uri.getQueryParameter("sni") ?: uri.getQueryParameter("host") ?: host,
                fp = uri.getQueryParameter("fp") ?: "",
                alpn = uri.getQueryParameter("alpn") ?: "",
                insecure = uri.getQueryParameter("allowInsecure") == "1",
                pbk = uri.getQueryParameter("pbk") ?: "",
                sid = uri.getQueryParameter("sid") ?: ""
            )?.let { put("tls", it) }
            buildTransportObject(
                network = network,
                path = uri.getQueryParameter("path") ?: uri.getQueryParameter("serviceName") ?: "/",
                host = uri.getQueryParameter("host") ?: ""
            )?.let { put("transport", it) }
        }
    }

    private fun buildVmessFromUri(raw: String): JSONObject {
        val b64 = raw.removePrefix("vmess://").trim()
        val pad = (4 - (b64.length % 4)) % 4
        val decoded = Base64.decode(b64 + "=".repeat(pad), Base64.DEFAULT).toString(StandardCharsets.UTF_8)
        val obj = JSONObject(decoded)
        val host = obj.optString("add", "")
        val port = obj.optString("port", "443").toIntOrNull() ?: 443
        val uuid = obj.optString("id", "")
        val aid = obj.optString("aid", "0").toIntOrNull() ?: 0
        val scy = obj.optString("scy", "auto").ifBlank { "auto" }
        val net = obj.optString("net", "tcp").ifBlank { "tcp" }
        val tls = obj.optString("tls", "")

        return JSONObject().apply {
            put("type", "vmess")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("uuid", uuid)
            put("security", scy)
            put("alter_id", aid)
            if (tls.equals("tls", true)) {
                buildTlsObject(
                    security = "tls",
                    sni = obj.optString("sni", "").ifBlank { obj.optString("host", host) },
                    fp = obj.optString("fp", ""),
                    alpn = obj.optString("alpn", ""),
                    insecure = obj.optString("insecure", "0") == "1",
                    pbk = "",
                    sid = ""
                )?.let { put("tls", it) }
            }
            buildTransportObject(
                network = net,
                path = obj.optString("path", "/"),
                host = obj.optString("host", "")
            )?.let { put("transport", it) }
        }
    }

    private fun buildShadowsocksFromUri(raw: String): JSONObject {
        val uri = Uri.parse(raw)
        val host = uri.host ?: ""
        val port = if (uri.port > 0) uri.port else 8388
        val userInfoRaw = uri.userInfo ?: ""
        val decodedInfo = if (userInfoRaw.contains(":")) {
            userInfoRaw
        } else {
            try {
                val pad = (4 - (userInfoRaw.length % 4)) % 4
                Base64.decode(userInfoRaw + "=".repeat(pad), Base64.URL_SAFE or Base64.NO_WRAP)
                    .toString(StandardCharsets.UTF_8)
            } catch (_: Exception) {
                userInfoRaw
            }
        }
        val parts = decodedInfo.split(":", limit = 2)
        return JSONObject().apply {
            put("type", "shadowsocks")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("method", parts.getOrElse(0) { "aes-256-gcm" })
            put("password", parts.getOrElse(1) { "" })
        }
    }

    private fun buildSocksFromUri(raw: String): JSONObject {
        val uri = Uri.parse(raw)
        val host = uri.host ?: ""
        val port = if (uri.port > 0) uri.port else 1080
        val userInfo = uri.userInfo ?: ""
        val parts = userInfo.split(":", limit = 2)
        return JSONObject().apply {
            put("type", "socks")
            put("tag", "proxy")
            put("server", host)
            put("server_port", port)
            put("version", "5")
            if (parts.isNotEmpty() && parts[0].isNotBlank()) put("username", parts[0])
            if (parts.size > 1 && parts[1].isNotBlank()) put("password", parts[1])
        }
    }

    private fun buildFromXrayJson(config: V2RayConfig): JSONObject? {
        return try {
            val root = JSONObject(config.xrayJson)
            val ob = root.optJSONArray("outbounds")?.optJSONObject(0) ?: return null
            val proto = ob.optString("protocol", "").lowercase()
            val settings = ob.optJSONObject("settings") ?: JSONObject()
            val stream = ob.optJSONObject("streamSettings") ?: JSONObject()
            val network = stream.optString("network", "tcp")
            val security = stream.optString("security", "none")

            val tlsObj = when (security) {
                "tls" -> {
                    val t = stream.optJSONObject("tlsSettings") ?: JSONObject()
                    val alpnArr = t.optJSONArray("alpn")
                    val alpnStr = if (alpnArr != null) {
                        (0 until alpnArr.length()).joinToString(",") { alpnArr.optString(it) }
                    } else ""
                    buildTlsObject(
                        security = "tls",
                        sni = t.optString("serverName", config.address),
                        fp = t.optString("fingerprint", ""),
                        alpn = alpnStr,
                        insecure = t.optBoolean("allowInsecure", false),
                        pbk = "",
                        sid = ""
                    )
                }
                "reality" -> {
                    val r = stream.optJSONObject("realitySettings") ?: JSONObject()
                    buildTlsObject(
                        security = "reality",
                        sni = r.optString("serverName", config.address),
                        fp = r.optString("fingerprint", "chrome"),
                        alpn = "",
                        insecure = false,
                        pbk = r.optString("publicKey", ""),
                        sid = r.optString("shortId", "")
                    )
                }
                else -> null
            }

            val transportObj = when (network) {
                "ws" -> {
                    val ws = stream.optJSONObject("wsSettings") ?: JSONObject()
                    buildTransportObject("ws", ws.optString("path", "/"), ws.optJSONObject("headers")?.optString("Host", "") ?: "")
                }
                "grpc" -> {
                    val g = stream.optJSONObject("grpcSettings") ?: JSONObject()
                    buildTransportObject("grpc", g.optString("serviceName", ""), "")
                }
                "httpupgrade" -> {
                    val hu = stream.optJSONObject("httpupgradeSettings") ?: JSONObject()
                    buildTransportObject("httpupgrade", hu.optString("path", "/"), hu.optString("host", ""))
                }
                else -> null
            }

            when (proto) {
                "vless" -> {
                    val vnext = settings.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                    val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                    JSONObject().apply {
                        put("type", "vless")
                        put("tag", "proxy")
                        put("server", vnext.optString("address", config.address))
                        put("server_port", vnext.optInt("port", config.port))
                        put("uuid", user.optString("id", ""))
                        user.optString("flow", "").takeIf { it.isNotBlank() }?.let { put("flow", it) }
                        tlsObj?.let { put("tls", it) }
                        transportObj?.let { put("transport", it) }
                    }
                }
                "vmess" -> {
                    val vnext = settings.optJSONArray("vnext")?.optJSONObject(0) ?: return null
                    val user = vnext.optJSONArray("users")?.optJSONObject(0) ?: return null
                    JSONObject().apply {
                        put("type", "vmess")
                        put("tag", "proxy")
                        put("server", vnext.optString("address", config.address))
                        put("server_port", vnext.optInt("port", config.port))
                        put("uuid", user.optString("id", ""))
                        put("security", user.optString("security", "auto"))
                        put("alter_id", user.optInt("alterId", 0))
                        tlsObj?.let { put("tls", it) }
                        transportObj?.let { put("transport", it) }
                    }
                }
                "trojan" -> {
                    val srv = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                    JSONObject().apply {
                        put("type", "trojan")
                        put("tag", "proxy")
                        put("server", srv.optString("address", config.address))
                        put("server_port", srv.optInt("port", config.port))
                        put("password", srv.optString("password", ""))
                        tlsObj?.let { put("tls", it) }
                        transportObj?.let { put("transport", it) }
                    }
                }
                "shadowsocks" -> {
                    val srv = settings.optJSONArray("servers")?.optJSONObject(0) ?: return null
                    JSONObject().apply {
                        put("type", "shadowsocks")
                        put("tag", "proxy")
                        put("server", srv.optString("address", config.address))
                        put("server_port", srv.optInt("port", config.port))
                        put("method", srv.optString("method", "aes-256-gcm"))
                        put("password", srv.optString("password", ""))
                    }
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildTlsObject(
        security: String,
        sni: String,
        fp: String,
        alpn: String,
        insecure: Boolean,
        pbk: String,
        sid: String
    ): JSONObject? {
        if (security != "tls" && security != "reality") return null
        return JSONObject().apply {
            put("enabled", true)
            if (sni.isNotBlank()) put("server_name", sni)
            put("insecure", insecure)
            if (alpn.isNotBlank()) {
                put("alpn", JSONArray(alpn.split(",").map { it.trim() }.filter { it.isNotEmpty() }))
            }
            val effectiveFp = fp.ifBlank { if (security == "reality") "chrome" else "" }
            if (effectiveFp.isNotBlank()) {
                put("utls", JSONObject().apply {
                    put("enabled", true)
                    put("fingerprint", effectiveFp)
                })
            }
            if (security == "reality" && pbk.isNotBlank()) {
                put("reality", JSONObject().apply {
                    put("enabled", true)
                    put("public_key", pbk)
                    if (sid.isNotBlank()) put("short_id", sid)
                })
            }
        }
    }

    private fun buildTransportObject(network: String, path: String, host: String): JSONObject? {
        return when (network.lowercase()) {
            "ws" -> JSONObject().apply {
                put("type", "ws")
                put("path", path.ifBlank { "/" })
                if (host.isNotBlank()) {
                    put("headers", JSONObject().put("Host", host))
                }
            }
            "grpc" -> JSONObject().apply {
                put("type", "grpc")
                put("service_name", path.removePrefix("/"))
            }
            "httpupgrade" -> JSONObject().apply {
                put("type", "httpupgrade")
                put("path", path.ifBlank { "/" })
                if (host.isNotBlank()) put("host", host)
            }
            "http", "h2" -> JSONObject().apply {
                put("type", "http")
                put("path", path.ifBlank { "/" })
                if (host.isNotBlank()) put("host", JSONArray().put(host))
            }
            else -> null
        }
    }
}
