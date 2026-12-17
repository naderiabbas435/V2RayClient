package com.rayclient.v2ray.netintel

import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLException

object ServiceCompatibilityManager {

    fun runUrlTest(
        serviceName: String,
        rawUrl: String,
        useLocalProxy: Boolean
    ): ServiceTestReport {
        val urlStr = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl.trim() else "https://${rawUrl.trim()}"
        val startAll = System.currentTimeMillis()
        val stages = mutableListOf<ServiceStageResult>()
        var httpCode: Int? = null
        var finalUrl = urlStr
        var bodySnippet = ""
        var failure = FailureCause.NONE
        var rank = CompatibilityRank.UNKNOWN

        val parsedUrl = runCatching { URL(urlStr) }.getOrNull()
        if (parsedUrl == null || parsedUrl.host.isNullOrBlank()) {
            return ServiceTestReport(
                serviceName = serviceName,
                url = urlStr,
                checkedAtMs = System.currentTimeMillis(),
                rank = CompatibilityRank.FAILED,
                failureCause = FailureCause.NETWORK_ERROR,
                totalLatencyMs = 0L,
                httpCode = null,
                finalUrl = urlStr,
                stages = listOf(ServiceStageResult("URL Parse", TestStatus.FAIL, "Invalid URL format")),
                summary = "Invalid URL"
            )
        }

        val host = parsedUrl.host
        val port = if (parsedUrl.port > 0) parsedUrl.port else if (parsedUrl.protocol == "https") 443 else 80

        // 1. DNS Resolution
        val dnsStart = System.currentTimeMillis()
        val resolvedIp = runCatching { InetAddress.getByName(host).hostAddress }.getOrNull()
        val dnsMs = (System.currentTimeMillis() - dnsStart).coerceAtLeast(1L)
        if (resolvedIp != null) {
            stages.add(ServiceStageResult("DNS Resolution", TestStatus.PASS, "$host -> $resolvedIp", dnsMs))
        } else {
            stages.add(ServiceStageResult("DNS Resolution", TestStatus.FAIL, "Unable to resolve $host", dnsMs))
            if (!useLocalProxy) {
                return ServiceTestReport(
                    serviceName = serviceName,
                    url = urlStr,
                    checkedAtMs = System.currentTimeMillis(),
                    rank = CompatibilityRank.FAILED,
                    failureCause = FailureCause.DNS_ERROR,
                    totalLatencyMs = System.currentTimeMillis() - startAll,
                    httpCode = null,
                    finalUrl = urlStr,
                    stages = stages,
                    summary = "DNS resolution failed"
                )
            }
        }

        // 2. TCP Connectivity (only direct/TUN mode; proxy mode tunnels TCP)
        if (!useLocalProxy && resolvedIp != null) {
            val tcpStart = System.currentTimeMillis()
            val tcpOk = Socket().use { s ->
                runCatching {
                    s.connect(InetSocketAddress(resolvedIp, port), 4500)
                    true
                }.getOrDefault(false)
            }
            val tcpMs = (System.currentTimeMillis() - tcpStart).coerceAtLeast(1L)
            stages.add(
                ServiceStageResult(
                    "TCP Connectivity",
                    if (tcpOk) TestStatus.PASS else TestStatus.FAIL,
                    if (tcpOk) "Connected to $resolvedIp:$port" else "TCP connect timeout/refused",
                    tcpMs
                )
            )
            if (!tcpOk) {
                return ServiceTestReport(
                    serviceName = serviceName,
                    url = urlStr,
                    checkedAtMs = System.currentTimeMillis(),
                    rank = CompatibilityRank.FAILED,
                    failureCause = FailureCause.NETWORK_ERROR,
                    totalLatencyMs = System.currentTimeMillis() - startAll,
                    httpCode = null,
                    finalUrl = urlStr,
                    stages = stages,
                    summary = "TCP connection failed"
                )
            }
        } else {
            stages.add(ServiceStageResult("TCP Connectivity", TestStatus.UNKNOWN, "Routed via local proxy tunnel"))
        }

        // 3–7. TLS, SSL Cert, HTTP Response, Redirect, Content Read
        var conn: HttpURLConnection? = null
        val httpStart = System.currentTimeMillis()
        try {
            conn = NetworkRoutingManager.openConnection(urlStr, useLocalProxy, 7000)
            httpCode = conn.responseCode
            val httpMs = (System.currentTimeMillis() - httpStart).coerceAtLeast(1L)
            finalUrl = conn.url?.toString() ?: urlStr

            if (conn is HttpsURLConnection) {
                val cert = runCatching { conn.serverCertificates.firstOrNull() }.getOrNull()
                stages.add(ServiceStageResult("TLS & SSL Cert", TestStatus.PASS, if (cert != null) "Certificate verified" else "HTTPS session established"))
            } else {
                stages.add(ServiceStageResult("TLS & SSL Cert", TestStatus.WARNING, "Plain HTTP (no TLS)"))
            }

            stages.add(
                ServiceStageResult(
                    "HTTP Response",
                    when (httpCode) {
                        in 200..299 -> TestStatus.PASS
                        in 300..399 -> TestStatus.WARNING
                        401, 403, 451 -> TestStatus.FAIL
                        else -> TestStatus.WARNING
                    },
                    "HTTP $httpCode",
                    httpMs
                )
            )

            val redirected = finalUrl != urlStr
            stages.add(
                ServiceStageResult(
                    "Redirect Check",
                    if (redirected) TestStatus.WARNING else TestStatus.PASS,
                    if (redirected) "Redirected -> $finalUrl" else "Direct URL"
                )
            )

            val stream = if (httpCode in 200..399) conn.inputStream else conn.errorStream
            bodySnippet = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(8000) } ?: ""
            stages.add(
                ServiceStageResult(
                    "Content Read",
                    if (bodySnippet.isNotBlank()) TestStatus.PASS else TestStatus.WARNING,
                    "${bodySnippet.length} chars read"
                )
            )

            val lowerBody = bodySnippet.lowercase()
            val geoBlocked = httpCode == 451 ||
                lowerBody.contains("not available in your country") ||
                lowerBody.contains("unsupported_country") ||
                lowerBody.contains("region is not supported") ||
                lowerBody.contains("service unavailable in your region")

            when {
                geoBlocked -> {
                    rank = CompatibilityRank.BLOCKED
                    failure = FailureCause.GEO_RESTRICTION
                }
                httpCode == 401 -> {
                    rank = CompatibilityRank.ACCESSIBLE
                    failure = FailureCause.AUTH_ERROR
                }
                httpCode == 403 -> {
                    rank = CompatibilityRank.BLOCKED
                    failure = FailureCause.HTTP_ERROR
                }
                httpCode in 200..399 -> {
                    rank = CompatibilityRank.ACCESSIBLE
                    failure = FailureCause.NONE
                }
                else -> {
                    rank = CompatibilityRank.LIMITED
                    failure = FailureCause.HTTP_ERROR
                }
            }
        } catch (se: SSLException) {
            stages.add(ServiceStageResult("TLS & SSL Cert", TestStatus.FAIL, se.message ?: "TLS/SSL error"))
            rank = CompatibilityRank.FAILED
            failure = FailureCause.TLS_ERROR
        } catch (e: Throwable) {
            stages.add(ServiceStageResult("HTTP Response", TestStatus.FAIL, e.message ?: e::class.java.simpleName))
            rank = CompatibilityRank.FAILED
            failure = FailureCause.NETWORK_ERROR
        } finally {
            runCatching { conn?.disconnect() }
        }

        val totalMs = (System.currentTimeMillis() - startAll).coerceAtLeast(1L)
        val summary = when (rank) {
            CompatibilityRank.ACCESSIBLE -> "Reachable (HTTP ${httpCode ?: "-"}). API/auth check required to confirm full functionality."
            CompatibilityRank.BLOCKED -> "Blocked (${failure.label}, HTTP ${httpCode ?: "-"})"
            CompatibilityRank.LIMITED -> "Limited access (HTTP ${httpCode ?: "-"})"
            CompatibilityRank.FAILED -> "Failed (${failure.label})"
            CompatibilityRank.FUNCTIONAL -> "Confirmed functional"
            CompatibilityRank.UNKNOWN -> "Insufficient data"
        }

        return ServiceTestReport(
            serviceName = serviceName,
            url = urlStr,
            checkedAtMs = System.currentTimeMillis(),
            rank = rank,
            failureCause = failure,
            totalLatencyMs = totalMs,
            httpCode = httpCode,
            finalUrl = finalUrl,
            stages = stages,
            summary = summary
        )
    }

    /**
     * Optional real non-destructive Gemini API functionality check.
     * API key is used only in memory for this single request and never persisted.
     */
    fun testGeminiApiKey(apiKey: String, useLocalProxy: Boolean): ServiceTestReport {
        val cleanKey = apiKey.trim()
        val url = "https://generativelanguage.googleapis.com/v1beta/models?key=$cleanKey"
        val t0 = System.currentTimeMillis()
        val stages = mutableListOf<ServiceStageResult>()
        return try {
            val (code, body) = NetworkRoutingManager.fetchText(url, useLocalProxy, 8000)
            val ms = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            val hasModels = body.contains("\"models\"")
            when {
                code in 200..299 && hasModels -> {
                    stages.add(ServiceStageResult("Gemini API Models Endpoint", TestStatus.PASS, "Valid JSON models list returned", ms))
                    ServiceTestReport(
                        serviceName = "Gemini API",
                        url = "generativelanguage.googleapis.com",
                        checkedAtMs = System.currentTimeMillis(),
                        rank = CompatibilityRank.FUNCTIONAL,
                        failureCause = FailureCause.NONE,
                        totalLatencyMs = ms,
                        httpCode = code,
                        finalUrl = "generativelanguage.googleapis.com",
                        stages = stages,
                        summary = "Confirmed: Gemini API responded with valid model list.",
                        authStatus = "Authenticated",
                        functionalityStatus = "Confirmed (API)"
                    )
                }
                code == 400 && body.lowercase().contains("location") -> {
                    stages.add(ServiceStageResult("Gemini API Region", TestStatus.FAIL, "User location not supported", ms))
                    ServiceTestReport(
                        serviceName = "Gemini API",
                        url = "generativelanguage.googleapis.com",
                        checkedAtMs = System.currentTimeMillis(),
                        rank = CompatibilityRank.BLOCKED,
                        failureCause = FailureCause.GEO_RESTRICTION,
                        totalLatencyMs = ms,
                        httpCode = code,
                        finalUrl = "generativelanguage.googleapis.com",
                        stages = stages,
                        summary = "Blocked: Geographic restriction from Gemini API.",
                        authStatus = "Unknown",
                        functionalityStatus = "Blocked (Region)"
                    )
                }
                code == 401 || code == 403 || code == 400 -> {
                    stages.add(ServiceStageResult("Gemini API Auth", TestStatus.FAIL, "HTTP $code: check API key / permissions", ms))
                    ServiceTestReport(
                        serviceName = "Gemini API",
                        url = "generativelanguage.googleapis.com",
                        checkedAtMs = System.currentTimeMillis(),
                        rank = CompatibilityRank.LIMITED,
                        failureCause = FailureCause.AUTH_ERROR,
                        totalLatencyMs = ms,
                        httpCode = code,
                        finalUrl = "generativelanguage.googleapis.com",
                        stages = stages,
                        summary = "API reachable, but key rejected or restricted (HTTP $code).",
                        authStatus = "Rejected",
                        functionalityStatus = "Unverified"
                    )
                }
                else -> {
                    stages.add(ServiceStageResult("Gemini API", TestStatus.WARNING, "HTTP $code", ms))
                    ServiceTestReport(
                        serviceName = "Gemini API",
                        url = "generativelanguage.googleapis.com",
                        checkedAtMs = System.currentTimeMillis(),
                        rank = CompatibilityRank.LIMITED,
                        failureCause = FailureCause.HTTP_ERROR,
                        totalLatencyMs = ms,
                        httpCode = code,
                        finalUrl = "generativelanguage.googleapis.com",
                        stages = stages,
                        summary = "Unexpected HTTP $code from Gemini API."
                    )
                }
            }
        } catch (e: Throwable) {
            val ms = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            stages.add(ServiceStageResult("Gemini API", TestStatus.FAIL, e.message ?: "Network error", ms))
            ServiceTestReport(
                serviceName = "Gemini API",
                url = "generativelanguage.googleapis.com",
                checkedAtMs = System.currentTimeMillis(),
                rank = CompatibilityRank.FAILED,
                failureCause = FailureCause.NETWORK_ERROR,
                totalLatencyMs = ms,
                httpCode = null,
                finalUrl = "generativelanguage.googleapis.com",
                stages = stages,
                summary = "Failed to reach Gemini API."
            )
        }
    }
}
