package com.rayclient.v2ray.net

import com.rayclient.v2ray.parser.V2RayConfigParser
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.Inet6Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.URL

enum class LeakStatus {
    NOT_TESTED,
    PROTECTED,
    UNCERTAIN,
    LEAKED
}

data class ExitLocation(
    val ip: String,
    val countryName: String,
    val countryCode: String,
    val flagEmoji: String,
    val isp: String,
    val isProxyOrHosting: Boolean?
)

data class LeakTestReport(
    val ipv4Status: LeakStatus = LeakStatus.NOT_TESTED,
    val ipv4Detail: String = "Not tested",
    val ipv6Status: LeakStatus = LeakStatus.NOT_TESTED,
    val ipv6Detail: String = "Not tested",
    val dnsStatus: LeakStatus = LeakStatus.NOT_TESTED,
    val dnsDetail: String = "Not tested",
    val webrtcStatus: LeakStatus = LeakStatus.NOT_TESTED,
    val webrtcDetail: String = "Not Tested (WebRTC requires browser ICE check)",
    val publicIp: String = "-",
    val proxyDetection: String = "Not tested",
    val privacyScore: Int? = null
)

object PrivacyLeakTester {

    private fun tunnelProxy(): Proxy =
        Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", V2RayConfigParser.HTTP_PORT))

    private fun fetchUrl(urlStr: String, useTunnel: Boolean, timeoutMs: Int = 8000): String {
        val url = URL(urlStr)
        val conn = (if (useTunnel) {
            url.openConnection(tunnelProxy())
        } else {
            url.openConnection(Proxy.NO_PROXY)
        }) as HttpURLConnection

        conn.apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "NuvixVPN/1.2")
        }

        val code = conn.responseCode
        if (code !in 200..299) {
            conn.disconnect()
            throw IllegalStateException("HTTP $code")
        }
        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        conn.disconnect()
        return body
    }

    fun fetchExitLocation(): ExitLocation? {
        return try {
            val raw = fetchUrl("https://ipwho.is/", useTunnel = true, timeoutMs = 10000)
            val obj = JSONObject(raw)
            if (!obj.optBoolean("success", true)) return null
            val ip = obj.optString("ip", "")
            val country = obj.optString("country", "Unknown")
            val code = obj.optString("country_code", "")
            val connObj = obj.optJSONObject("connection")
            val isp = connObj?.optString("isp", connObj.optString("org", "")) ?: ""
            val secObj = obj.optJSONObject("security")
            val isProxy = if (secObj != null) {
                secObj.optBoolean("proxy", false) ||
                    secObj.optBoolean("vpn", false) ||
                    secObj.optBoolean("hosting", false)
            } else null

            ExitLocation(
                ip = ip,
                countryName = country,
                countryCode = code,
                flagEmoji = countryCodeToFlag(code),
                isp = isp,
                isProxyOrHosting = isProxy
            )
        } catch (_: Exception) {
            null
        }
    }

    fun runFullLeakTest(isVpnConnected: Boolean): LeakTestReport {
        if (!isVpnConnected) {
            val directIp = try {
                val obj = JSONObject(fetchUrl("https://api4.ipify.org?format=json", useTunnel = false, timeoutMs = 6000))
                obj.optString("ip", "-")
            } catch (_: Exception) {
                "-"
            }
            return LeakTestReport(
                ipv4Status = LeakStatus.LEAKED,
                ipv4Detail = "VPN disconnected ($directIp)",
                ipv6Status = LeakStatus.UNCERTAIN,
                ipv6Detail = "VPN disconnected",
                dnsStatus = LeakStatus.LEAKED,
                dnsDetail = "Using ISP DNS (VPN off)",
                webrtcStatus = LeakStatus.NOT_TESTED,
                webrtcDetail = "Browser ICE check not available natively",
                publicIp = directIp,
                proxyDetection = "Direct Connection (No Proxy)",
                privacyScore = 0
            )
        }

        // 1. Direct ISP baseline IPv4 (app is excluded from TUN, so NO_PROXY hits real ISP)
        val directIpv4 = try {
            JSONObject(fetchUrl("https://api4.ipify.org?format=json", useTunnel = false, timeoutMs = 6000))
                .optString("ip", "")
        } catch (_: Exception) {
            ""
        }

        // 2. Tunnel IPv4 & Geo/Proxy info
        val exitLoc = fetchExitLocation()
        val tunnelIpv4 = exitLoc?.ip?.ifBlank { null } ?: try {
            JSONObject(fetchUrl("https://api4.ipify.org?format=json", useTunnel = true, timeoutMs = 8000))
                .optString("ip", "")
        } catch (_: Exception) {
            ""
        }

        val (ipv4Status, ipv4Detail) = when {
            tunnelIpv4.isBlank() -> LeakStatus.UNCERTAIN to "Could not reach IPv4 check"
            directIpv4.isBlank() -> LeakStatus.UNCERTAIN to "Exit: $tunnelIpv4 (ISP baseline unreachable)"
            tunnelIpv4 != directIpv4 -> LeakStatus.PROTECTED to "Masked ($tunnelIpv4)"
            else -> LeakStatus.LEAKED to "Matches ISP IP ($tunnelIpv4)"
        }

        // 3. IPv6 separate check (tunnel IPv6 + local non-TUN global IPv6 interfaces)
        val localGlobalIpv6 = findNonTunnelGlobalIpv6()
        val directIpv6 = try {
            JSONObject(fetchUrl("https://api6.ipify.org?format=json", useTunnel = false, timeoutMs = 5000))
                .optString("ip", "")
        } catch (_: Exception) {
            ""
        }
        val tunnelIpv6 = try {
            JSONObject(fetchUrl("https://api6.ipify.org?format=json", useTunnel = true, timeoutMs = 5000))
                .optString("ip", "")
        } catch (_: Exception) {
            ""
        }

        val (ipv6Status, ipv6Detail) = when {
            directIpv6.isNotBlank() && tunnelIpv6.isBlank() ->
                LeakStatus.PROTECTED to "IPv6 blocked inside tunnel"
            directIpv6.isNotBlank() && tunnelIpv6 == directIpv6 ->
                LeakStatus.LEAKED to "IPv6 matches ISP ($tunnelIpv6)"
            tunnelIpv6.isNotBlank() && directIpv6.isNotBlank() && tunnelIpv6 != directIpv6 ->
                LeakStatus.PROTECTED to "IPv6 masked"
            localGlobalIpv6.isNotEmpty() && directIpv6.isBlank() && tunnelIpv6.isBlank() ->
                LeakStatus.UNCERTAIN to "Local IPv6 interface present"
            tunnelIpv6.isBlank() && directIpv6.isBlank() ->
                LeakStatus.PROTECTED to "No IPv6 leak detected"
            else ->
                LeakStatus.UNCERTAIN to "IPv6 state indeterminate"
        }

        // 4. Real DNS Resolver check via edns.ip-api.com
        val (dnsStatus, dnsDetail) = try {
            val rawDns = fetchUrl("https://edns.ip-api.com/json", useTunnel = true, timeoutMs = 8000)
            val dnsObj = JSONObject(rawDns).optJSONObject("dns")
            val resolverIp = dnsObj?.optString("ip", "") ?: ""
            val resolverGeo = dnsObj?.optString("geo", "") ?: ""
            when {
                resolverIp.isBlank() -> LeakStatus.UNCERTAIN to "Resolver not reported"
                directIpv4.isNotBlank() && resolverIp == directIpv4 ->
                    LeakStatus.LEAKED to "ISP resolver exposed ($resolverIp)"
                else ->
                    LeakStatus.PROTECTED to "$resolverIp ($resolverGeo)".trim()
            }
        } catch (_: Exception) {
            LeakStatus.UNCERTAIN to "DNS resolver check failed"
        }

        // 5. WebRTC honest assessment (cannot be fully tested via HTTP on Android)
        val webrtcStatus = LeakStatus.UNCERTAIN
        val webrtcDetail = "Not Tested (requires browser WebRTC ICE)"

        // 6. Proxy detection
        val proxyText = when (exitLoc?.isProxyOrHosting) {
            true -> "Proxy / Datacenter IP (${exitLoc.isp.ifBlank { "Detected" }})"
            false -> "Clean Residential-like IP"
            null -> if (exitLoc?.isp?.isNotBlank() == true) exitLoc.isp else "Unknown"
        }

        // 7. Real Privacy Score calculation (max 95 without browser WebRTC verification)
        var score = 20 // Active VPN tunnel
        score += when (ipv4Status) {
            LeakStatus.PROTECTED -> 30
            LeakStatus.UNCERTAIN -> 10
            else -> 0
        }
        score += when (ipv6Status) {
            LeakStatus.PROTECTED -> 20
            LeakStatus.UNCERTAIN -> 10
            else -> 0
        }
        score += when (dnsStatus) {
            LeakStatus.PROTECTED -> 25
            LeakStatus.UNCERTAIN -> 10
            else -> 0
        }
        // WebRTC is UNCERTAIN/NOT_TESTED on native HTTP -> +0 out of 5

        return LeakTestReport(
            ipv4Status = ipv4Status,
            ipv4Detail = ipv4Detail,
            ipv6Status = ipv6Status,
            ipv6Detail = ipv6Detail,
            dnsStatus = dnsStatus,
            dnsDetail = dnsDetail,
            webrtcStatus = webrtcStatus,
            webrtcDetail = webrtcDetail,
            publicIp = tunnelIpv4.ifBlank { "-" },
            proxyDetection = proxyText,
            privacyScore = score.coerceIn(0, 100)
        )
    }

    private fun findNonTunnelGlobalIpv6(): List<String> {
        val result = mutableListOf<String>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return result
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val name = intf.name.lowercase()
                if (name.startsWith("tun") || name.startsWith("ppp")) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet6Address && !addr.isLinkLocalAddress && !addr.isLoopbackAddress && !addr.isSiteLocalAddress) {
                        result.add(addr.hostAddress ?: "")
                    }
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    fun countryCodeToFlag(code: String): String {
        val upper = code.trim().uppercase()
        if (upper.length != 2) return ""
        val first = Character.codePointAt(upper, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(upper, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}
