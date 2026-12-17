package com.rayclient.v2ray.netintel

import com.rayclient.v2ray.net.LeakStatus
import com.rayclient.v2ray.net.PrivacyLeakTester

object PrivacyTestManager {

    fun runChecks(
        isVpnConnected: Boolean,
        useLocalProxy: Boolean,
        webRtcStatus: TestStatus = TestStatus.NOT_TESTED,
        webRtcDetail: String = "Tap Run WebRTC Check to probe ICE candidates inside an embedded WebView"
    ): List<PrivacyCheckItem> {
        val report = PrivacyLeakTester.runFullLeakTest(isVpnConnected, useLocalProxy)

        val ipv4Item = PrivacyCheckItem(
            id = "ipv4",
            title = "Public IPv4 Exposure",
            status = when (report.ipv4Status) {
                LeakStatus.PROTECTED -> TestStatus.PASS
                LeakStatus.LEAKED -> TestStatus.FAIL
                LeakStatus.UNCERTAIN -> TestStatus.WARNING
                LeakStatus.NOT_AVAILABLE -> TestStatus.UNKNOWN
                LeakStatus.NOT_TESTED -> TestStatus.NOT_TESTED
            },
            summary = report.publicIp.ifBlank { "-" },
            details = report.ipv4Detail
        )

        val ipv6Item = PrivacyCheckItem(
            id = "ipv6",
            title = "IPv6 Leak Test",
            status = when (report.ipv6Status) {
                LeakStatus.PROTECTED -> TestStatus.PASS
                LeakStatus.LEAKED -> TestStatus.FAIL
                LeakStatus.NOT_AVAILABLE -> TestStatus.UNKNOWN
                LeakStatus.UNCERTAIN -> TestStatus.WARNING
                LeakStatus.NOT_TESTED -> TestStatus.NOT_TESTED
            },
            summary = when (report.ipv6Status) {
                LeakStatus.PROTECTED -> "Protected"
                LeakStatus.LEAKED -> "Leak Detected"
                LeakStatus.NOT_AVAILABLE -> "Not Available"
                else -> "Unknown"
            },
            details = report.ipv6Detail
        )

        val dnsItem = PrivacyCheckItem(
            id = "dns",
            title = "DNS Leak & Resolver",
            status = when (report.dnsStatus) {
                LeakStatus.PROTECTED -> TestStatus.PASS
                LeakStatus.LEAKED -> TestStatus.FAIL
                LeakStatus.UNCERTAIN -> TestStatus.WARNING
                else -> TestStatus.UNKNOWN
            },
            summary = if (report.tunnelDnsIp != "-") report.tunnelDnsIp else "Unreachable",
            details = "${report.dnsDetail} • ISP DNS: ${report.ispDnsIp} • Provider: ${report.dnsProvider}"
        )

        val consistencyItem = PrivacyCheckItem(
            id = "consistency",
            title = "IP / Multi-Source Consistency",
            status = when (report.isIpConsistent) {
                true -> TestStatus.PASS
                false -> TestStatus.WARNING
                null -> TestStatus.UNKNOWN
            },
            summary = report.ipConsistency,
            details = "Compares exit IP across independent endpoints (ipify and ipwho.is)."
        )

        val tlsCheck = runCatching {
            val (code, _) = NetworkRoutingManager.fetchText("https://www.cloudflare.com/cdn-cgi/trace", useLocalProxy, 5000)
            if (code in 200..399) TestStatus.PASS to "Valid TLS certificate (HTTP $code)"
            else TestStatus.WARNING to "TLS connected, HTTP $code"
        }.getOrElse { err ->
            TestStatus.FAIL to (err.message ?: "TLS handshake failed")
        }

        val tlsItem = PrivacyCheckItem(
            id = "tls",
            title = "TLS & Certificate Validity",
            status = tlsCheck.first,
            summary = if (tlsCheck.first == TestStatus.PASS) "Valid" else tlsCheck.first.name,
            details = tlsCheck.second
        )

        val webRtcItem = PrivacyCheckItem(
            id = "webrtc",
            title = "WebRTC Leak Test (WebView)",
            status = webRtcStatus,
            summary = when (webRtcStatus) {
                TestStatus.PASS -> "No Local Leak"
                TestStatus.WARNING -> "Candidates Found"
                TestStatus.FAIL -> "Leak Detected"
                TestStatus.UNKNOWN -> "Unknown"
                TestStatus.NOT_TESTED -> "Not Tested"
            },
            details = webRtcDetail
        )

        return listOf(ipv4Item, ipv6Item, dnsItem, consistencyItem, tlsItem, webRtcItem)
    }
}
