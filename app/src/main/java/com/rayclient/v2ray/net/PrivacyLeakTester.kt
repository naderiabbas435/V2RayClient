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
    NOT_AVAILABLE,
    UNCERTAIN,
    LEAKED
}

data class ExitLocation(
    val ip: String,
    val countryName: String,
    val countryCode: String,
    val flagEmoji: String
)

data class LeakTestReport(
    val testedAtMs: Long? = null,
    val ipv4Status: LeakStatus = LeakStatus.NOT_TESTED,
    val ipv4Detail: String = "Not tested",
    val ipv6Status: LeakStatus = LeakStatus.NOT_TESTED,
    val ipv6Detail: String = "Not tested",
    val dnsStatus: LeakStatus = LeakStatus.NOT_TESTED,
    val dnsDetail: String = "Not tested",
    val webrtcStatus: LeakStatus = LeakStatus.NOT_TESTED,
    val webrtcDetail: String = "Android native app cannot probe browser WebRTC ICE candidates",
    val publicIp: String = "-",
    val directIspIp: String = "-",
    val dnsProvider: String = "-",
    val tunnelDnsIp: String = "-",
    val ispDnsIp: String = "-",
    val ipConsistency: String = "Not tested",
    val isIpConsistent: Boolean? = null,
    val privacyScore: Int? = null,
    val testCoveragePercent: Int? = null
)

object PrivacyLeakTester {

    const val WEIGHT_IPV4 = 25
    const val WEIGHT_IPV6 = 20
    const val WEIGHT_DNS = 35
    const val WEIGHT_WEBRTC = 20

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
            setRequestProperty("User-Agent", "NuvixVPN/1.3")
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

    fun fetchExitLocation(useLocalProxy: Boolean = true): ExitLocation? {
        // 1) ipwho.is
        try {
            val raw = fetchUrl("https://ipwho.is/", useTunnel = useLocalProxy, timeoutMs = 5000)
            val obj = JSONObject(raw)
            if (obj.optBoolean("success", true)) {
                val ip = obj.optString("ip", "")
                val country = obj.optString("country", "")
                val code = obj.optString("country_code", "")
                if (ip.isNotBlank() && code.isNotBlank()) {
                    return ExitLocation(
                        ip = ip,
                        countryName = country.ifBlank { code },
                        countryCode = code,
                        flagEmoji = countryCodeToFlag(code)
                    )
                }
            }
        } catch (_: Exception) {
        }

        // 2) ipapi.co fallback
        try {
            val raw = fetchUrl("https://ipapi.co/json/", useTunnel = useLocalProxy, timeoutMs = 5000)
            val obj = JSONObject(raw)
            val ip = obj.optString("ip", "")
            val country = obj.optString("country_name", "")
            val code = obj.optString("country_code", "")
            if (ip.isNotBlank() && code.isNotBlank()) {
                return ExitLocation(
                    ip = ip,
                    countryName = country.ifBlank { code },
                    countryCode = code,
                    flagEmoji = countryCodeToFlag(code)
                )
            }
        } catch (_: Exception) {
        }

        // 3) api.ip.sb fallback
        try {
            val raw = fetchUrl("https://api.ip.sb/geoip", useTunnel = useLocalProxy, timeoutMs = 5000)
            val obj = JSONObject(raw)
            val ip = obj.optString("ip", "")
            val country = obj.optString("country", "")
            val code = obj.optString("country_code", "")
            if (ip.isNotBlank() && code.isNotBlank()) {
                return ExitLocation(
                    ip = ip,
                    countryName = country.ifBlank { code },
                    countryCode = code,
                    flagEmoji = countryCodeToFlag(code)
                )
            }
        } catch (_: Exception) {
        }

        return null
    }

    fun runFullLeakTest(isVpnConnected: Boolean, useLocalProxy: Boolean = true): LeakTestReport {
        val now = System.currentTimeMillis()
        if (!isVpnConnected) {
            val directIp = try {
                JSONObject(fetchUrl("https://api4.ipify.org?format=json", useTunnel = false, timeoutMs = 6000))
                    .optString("ip", "-")
            } catch (_: Exception) {
                "-"
            }
            val (ispDnsIp, ispDnsProvider) = fetchDnsResolver(useTunnel = false)
            return LeakTestReport(
                testedAtMs = now,
                ipv4Status = if (directIp != "-") LeakStatus.LEAKED else LeakStatus.UNCERTAIN,
                ipv4Detail = if (directIp != "-") "Exposed ($directIp)" else "Offline or unreachable",
                ipv6Status = LeakStatus.NOT_AVAILABLE,
                ipv6Detail = "VPN disconnected",
                dnsStatus = if (ispDnsIp != "-") LeakStatus.LEAKED else LeakStatus.UNCERTAIN,
                dnsDetail = if (ispDnsIp != "-") "Direct ISP DNS ($ispDnsIp)" else "Unreachable",
                webrtcStatus = LeakStatus.NOT_TESTED,
                publicIp = directIp,
                directIspIp = directIp,
                dnsProvider = ispDnsProvider.ifBlank { "-" },
                ispDnsIp = ispDnsIp,
                ipConsistency = "VPN disconnected",
                isIpConsistent = null,
                privacyScore = 0,
                testCoveragePercent = if (directIp != "-" && ispDnsIp != "-") 60 else 0
            )
        }

        // 1. Direct ISP baseline IPv4 vs Tunnel IPv4 (2 independent endpoints for IP Consistency)
        val directIpv4 = try {
            JSONObject(fetchUrl("https://api4.ipify.org?format=json", useTunnel = false, timeoutMs = 6000))
                .optString("ip", "")
        } catch (_: Exception) {
            ""
        }

        val ipifyTunnelV4 = try {
            JSONObject(fetchUrl("https://api4.ipify.org?format=json", useTunnel = useLocalProxy, timeoutMs = 8000))
                .optString("ip", "")
        } catch (_: Exception) {
            ""
        }

        val exitLoc = fetchExitLocation(useLocalProxy = useLocalProxy)
        val ipwhoTunnelV4 = exitLoc?.ip ?: ""
        val tunnelIpv4 = ipifyTunnelV4.ifBlank { ipwhoTunnelV4 }

        val (ipv4Status, ipv4Detail) = when {
            tunnelIpv4.isBlank() -> LeakStatus.UNCERTAIN to "Tunnel IPv4 check failed"
            directIpv4.isBlank() -> LeakStatus.UNCERTAIN to "Exit: $tunnelIpv4 (ISP baseline offline)"
            tunnelIpv4 != directIpv4 -> LeakStatus.PROTECTED to "Masked ($tunnelIpv4 != ISP $directIpv4)"
            else -> LeakStatus.LEAKED to "Matches ISP IP ($tunnelIpv4)"
        }

        // 2. IP Consistency check across independent endpoints
        val (consistencyText, isConsistent) = when {
            ipifyTunnelV4.isNotBlank() && ipwhoTunnelV4.isNotBlank() -> {
                if (ipifyTunnelV4 == ipwhoTunnelV4) {
                    "Consistent ($ipifyTunnelV4)" to true
                } else {
                    "Mismatch ($ipifyTunnelV4 vs $ipwhoTunnelV4)" to false
                }
            }
            tunnelIpv4.isNotBlank() -> "Single source only ($tunnelIpv4)" to null
            else -> "Unavailable" to null
        }

        // 3. IPv6 Leak Detection (3 clean states: Protected, Leak Detected, Not Available)
        val localGlobalIpv6 = findNonTunnelGlobalIpv6()
        val directIpv6 = try {
            JSONObject(fetchUrl("https://api6.ipify.org?format=json", useTunnel = false, timeoutMs = 5000))
                .optString("ip", "")
        } catch (_: Exception) {
            ""
        }
        val tunnelIpv6 = try {
            JSONObject(fetchUrl("https://api6.ipify.org?format=json", useTunnel = useLocalProxy, timeoutMs = 5000))
                .optString("ip", "")
        } catch (_: Exception) {
            ""
        }

        val (ipv6Status, ipv6Detail) = when {
            directIpv6.isNotBlank() && tunnelIpv6 == directIpv6 ->
                LeakStatus.LEAKED to "Matches ISP IPv6 ($tunnelIpv6)"
            localGlobalIpv6.isNotEmpty() && directIpv6.isNotBlank() && tunnelIpv6.isBlank() ->
                LeakStatus.PROTECTED to "ISP IPv6 blocked inside tunnel"
            tunnelIpv6.isNotBlank() && directIpv6.isNotBlank() && tunnelIpv6 != directIpv6 ->
                LeakStatus.PROTECTED to "IPv6 masked ($tunnelIpv6)"
            tunnelIpv6.isBlank() && directIpv6.isBlank() && localGlobalIpv6.isEmpty() ->
                LeakStatus.NOT_AVAILABLE to "Device/network has no IPv6"
            else ->
                LeakStatus.NOT_AVAILABLE to "IPv6 unavailable or unrouted"
        }

        // 4. Real DNS Leak Detection: compare Direct ISP DNS Resolver vs Tunnel DNS Resolver
        val (ispDnsIp, _) = fetchDnsResolver(useTunnel = false)
        val (tunnelDnsIp, tunnelDnsGeo) = fetchDnsResolver(useTunnel = useLocalProxy)
        val dnsProvider = extractDnsProvider(tunnelDnsGeo)

        val (dnsStatus, dnsDetail) = when {
            tunnelDnsIp == "-" ->
                LeakStatus.UNCERTAIN to "Tunnel DNS resolver unreachable"
            ispDnsIp != "-" && tunnelDnsIp == ispDnsIp ->
                LeakStatus.LEAKED to "Matches ISP resolver ($tunnelDnsIp)"
            directIpv4.isNotBlank() && tunnelDnsIp == directIpv4 ->
                LeakStatus.LEAKED to "Resolver matches ISP IP ($tunnelDnsIp)"
            else ->
                LeakStatus.PROTECTED to "Tunnel resolver: $tunnelDnsIp"
        }

        // 5. WebRTC stays NOT_TESTED honestly on Android native
        val webrtcStatus = LeakStatus.NOT_TESTED

        // 6. Weighted Privacy Score & Test Coverage
        var score = 0
        var coveredWeight = 0

        if (ipv4Status == LeakStatus.PROTECTED || ipv4Status == LeakStatus.LEAKED) {
            coveredWeight += WEIGHT_IPV4
            if (ipv4Status == LeakStatus.PROTECTED) score += WEIGHT_IPV4
        }
        if (ipv6Status == LeakStatus.PROTECTED || ipv6Status == LeakStatus.LEAKED) {
            coveredWeight += WEIGHT_IPV6
            if (ipv6Status == LeakStatus.PROTECTED) score += WEIGHT_IPV6
        }
        if (dnsStatus == LeakStatus.PROTECTED || dnsStatus == LeakStatus.LEAKED) {
            coveredWeight += WEIGHT_DNS
            if (dnsStatus == LeakStatus.PROTECTED) score += WEIGHT_DNS
        }
        // WebRTC is NOT_TESTED -> 0 score and 0 coverage

        return LeakTestReport(
            testedAtMs = now,
            ipv4Status = ipv4Status,
            ipv4Detail = ipv4Detail,
            ipv6Status = ipv6Status,
            ipv6Detail = ipv6Detail,
            dnsStatus = dnsStatus,
            dnsDetail = dnsDetail,
            webrtcStatus = webrtcStatus,
            publicIp = tunnelIpv4.ifBlank { "-" },
            directIspIp = directIpv4.ifBlank { "-" },
            dnsProvider = dnsProvider,
            tunnelDnsIp = tunnelDnsIp,
            ispDnsIp = ispDnsIp,
            ipConsistency = consistencyText,
            isIpConsistent = isConsistent,
            privacyScore = score.coerceIn(0, 100),
            testCoveragePercent = coveredWeight.coerceIn(0, 100)
        )
    }

    private fun fetchDnsResolver(useTunnel: Boolean): Pair<String, String> {
        return try {
            val raw = fetchUrl("https://edns.ip-api.com/json", useTunnel = useTunnel, timeoutMs = 8000)
            val dnsObj = JSONObject(raw).optJSONObject("dns")
            val ip = dnsObj?.optString("ip", "")?.ifBlank { "-" } ?: "-"
            val geo = dnsObj?.optString("geo", "") ?: ""
            ip to geo
        } catch (_: Exception) {
            "-" to ""
        }
    }

    private fun extractDnsProvider(geo: String): String {
        if (geo.isBlank()) return "Unknown"
        val lower = geo.lowercase()
        return when {
            lower.contains("google") -> "Google"
            lower.contains("cloudflare") -> "Cloudflare"
            lower.contains("quad9") -> "Quad9"
            lower.contains("opendns") || lower.contains("cisco") -> "OpenDNS"
            lower.contains("nextdns") -> "NextDNS"
            lower.contains("adguard") -> "AdGuard"
            else -> geo.substringAfter(" - ", geo).trim().ifBlank { "Unknown" }
        }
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
