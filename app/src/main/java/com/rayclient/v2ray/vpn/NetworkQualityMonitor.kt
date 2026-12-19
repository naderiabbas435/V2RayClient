package com.rayclient.v2ray.vpn

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

data class NetworkQualitySnapshot(
    val jitterMs: Double? = null,
    val packetLossPct: Double? = null,
    val samplesTotal: Int = 0,
    val samplesOk: Int = 0,
    val pathLabel: String = "Disconnected",
    val isMeasuring: Boolean = false
)

/**
 * Measures real Jitter (mean absolute consecutive RTT delta, ms) and Packet Loss (%)
 * using lightweight HTTPS HEAD/204 probes routed through the active VPN tunnel.
 * Never returns fabricated/random numbers; returns null (displayed as N/A) on failure.
 */
object NetworkQualityMonitor {
    private val _snapshot = MutableStateFlow(NetworkQualitySnapshot())
    val snapshot: StateFlow<NetworkQualitySnapshot> = _snapshot.asStateFlow()

    private val probeUrls = listOf(
        "https://www.gstatic.com/generate_204",
        "https://cp.cloudflare.com/generate_204"
    )

    fun reset(pathLabel: String = "Disconnected") {
        _snapshot.value = NetworkQualitySnapshot(pathLabel = pathLabel)
    }

    suspend fun measure(isVpnConnected: Boolean, sampleCount: Int = 5) = withContext(Dispatchers.IO) {
        val path = if (isVpnConnected) "VPN Tunnel" else "Direct Network"
        _snapshot.value = _snapshot.value.copy(isMeasuring = true, pathLabel = path)

        val rtts = mutableListOf<Long>()
        var failures = 0

        for (i in 0 until sampleCount) {
            val urlStr = probeUrls[i % probeUrls.size]
            val rtt = probeOnce(urlStr)
            if (rtt != null && rtt >= 0L) {
                rtts.add(rtt)
            } else {
                failures++
            }
        }

        val total = rtts.size + failures
        val lossPct = if (total > 0) (failures.toDouble() / total.toDouble()) * 100.0 else null
        val jitterMs = when {
            rtts.size >= 2 -> {
                var sumDelta = 0.0
                for (i in 1 until rtts.size) {
                    sumDelta += abs(rtts[i] - rtts[i - 1]).toDouble()
                }
                sumDelta / (rtts.size - 1).toDouble()
            }
            rtts.size == 1 -> 0.0
            else -> null
        }

        _snapshot.value = NetworkQualitySnapshot(
            jitterMs = if (rtts.isNotEmpty()) jitterMs else null,
            packetLossPct = if (total > 0) lossPct else null,
            samplesTotal = total,
            samplesOk = rtts.size,
            pathLabel = path,
            isMeasuring = false
        )
    }

    private fun probeOnce(urlStr: String): Long? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            val start = SystemClock.elapsedRealtime()
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 2500
                readTimeout = 2500
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Connection", "close")
            }
            val code = conn.responseCode
            val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            if (code in 200..399) elapsed else null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
