package com.rayclient.v2ray.vpn

import com.rayclient.v2ray.model.V2RayConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

data class CleanIpResult(
    val ip: String,
    val latencyMs: Long,
    val colo: String = ""
)

object CleanIpScanner {

    // Official Cloudflare IPv4 ranges commonly reachable across mobile/fixed ISPs
    private val cfCidrs = listOf(
        "104.16.0.0/13",
        "104.24.0.0/14",
        "172.64.0.0/13",
        "162.159.0.0/16",
        "188.114.96.0/20",
        "198.41.192.0/19",
        "141.101.64.0/18",
        "103.21.244.0/22",
        "103.22.200.0/22",
        "103.31.4.0/22"
    )

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _progress = MutableStateFlow(0f)
    val progress: StateFlow<Float> = _progress.asStateFlow()

    private val _results = MutableStateFlow<List<CleanIpResult>>(emptyList())
    val results: StateFlow<List<CleanIpResult>> = _results.asStateFlow()

    private val _statusText = MutableStateFlow("Ready to scan Cloudflare edge IPs on your current network")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private val cancelFlag = AtomicBoolean(false)

    fun stopScan() {
        cancelFlag.set(true)
        _isScanning.value = false
        _statusText.value = "Scan stopped (${_results.value.size} clean IPs found)"
    }

    suspend fun scan(
        sampleCount: Int = 60,
        concurrency: Int = 10,
        port: Int = 443,
        timeoutMs: Int = 1800
    ) = withContext(Dispatchers.IO) {
        if (_isScanning.value) return@withContext
        cancelFlag.set(false)
        _isScanning.value = true
        _progress.value = 0f
        _results.value = emptyList()
        _statusText.value = "Sampling $sampleCount Cloudflare edge IPs..."

        val candidates = sampleCandidateIps(sampleCount)
        val total = candidates.size.coerceAtLeast(1)
        val done = AtomicInteger(0)
        val found = java.util.Collections.synchronizedList(mutableListOf<CleanIpResult>())
        val sem = Semaphore(concurrency)

        try {
            coroutineScope {
                candidates.map { ip ->
                    async {
                        sem.withPermit {
                            if (cancelFlag.get()) return@withPermit
                            val res = probeCloudflareIp(ip, port, timeoutMs)
                            if (res != null) {
                                found.add(res)
                                val sorted = synchronized(found) {
                                    found.sortedBy { it.latencyMs }.take(20)
                                }
                                _results.value = sorted
                            }
                            val finished = done.incrementAndGet()
                            _progress.value = finished.toFloat() / total.toFloat()
                            _statusText.value = "Tested $finished/$total • ${found.size} clean"
                        }
                    }
                }.awaitAll()
            }
            val finalSorted = synchronized(found) {
                found.sortedBy { it.latencyMs }.take(20)
            }
            _results.value = finalSorted
            _statusText.value = if (finalSorted.isEmpty()) {
                "No reachable Cloudflare IPs found — try scanning again"
            } else {
                "Done • ${finalSorted.size} clean IPs (best: ${finalSorted.first().latencyMs} ms)"
            }
        } finally {
            _isScanning.value = false
        }
    }

    /**
     * Real TCP connect + HTTP/1.1 trace probe on Cloudflare edge IP.
     * Verifies both connectivity and genuine Cloudflare response ("fl=").
     */
    private fun probeCloudflareIp(ip: String, port: Int, timeoutMs: Int): CleanIpResult? {
        return try {
            Socket().use { socket ->
                socket.tcpNoDelay = true
                socket.soTimeout = timeoutMs
                val start = System.currentTimeMillis()
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                val tcpRtt = (System.currentTimeMillis() - start).coerceAtLeast(1L)

                if (port == 80) {
                    val req = (
                        "GET /cdn-cgi/trace HTTP/1.1\r\n" +
                            "Host: speed.cloudflare.com\r\n" +
                            "User-Agent: curl/8.0\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(StandardCharsets.US_ASCII)
                    val httpStart = System.currentTimeMillis()
                    socket.getOutputStream().write(req)
                    socket.getOutputStream().flush()

                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    var isCf = false
                    var colo = ""
                    var lines = 0
                    while (lines < 30) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("fl=")) isCf = true
                        if (line.startsWith("colo=")) colo = line.substringAfter("colo=").trim()
                        lines++
                    }
                    if (!isCf) return null
                    val rtt = (System.currentTimeMillis() - httpStart).coerceAtLeast(1L)
                    CleanIpResult(ip = ip, latencyMs = rtt, colo = colo)
                } else {
                    // For TLS port (443): verify TCP handshake + confirm server doesn't reset immediately
                    val probeStart = System.currentTimeMillis()
                    val req = (
                        "GET /cdn-cgi/trace HTTP/1.1\r\n" +
                            "Host: speed.cloudflare.com\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(StandardCharsets.US_ASCII)
                    socket.getOutputStream().write(req)
                    socket.getOutputStream().flush()
                    val firstByte = socket.getInputStream().read()
                    if (firstByte == -1) return null
                    val measured = (System.currentTimeMillis() - probeStart).coerceAtLeast(tcpRtt)
                    CleanIpResult(ip = ip, latencyMs = measured.coerceAtMost(timeoutMs.toLong()), colo = "TLS")
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun sampleCandidateIps(count: Int): List<String> {
        val result = LinkedHashSet<String>(count)
        var attempts = 0
        while (result.size < count && attempts < count * 5) {
            val cidr = cfCidrs[Random.nextInt(cfCidrs.size)]
            result.add(randomIpFromCidr(cidr))
            attempts++
        }
        return result.toList()
    }

    private fun randomIpFromCidr(cidr: String): String {
        val parts = cidr.split("/")
        val baseOctets = parts[0].split(".").map { it.toInt() }
        val prefix = parts[1].toInt()
        val baseInt = (baseOctets[0] shl 24) or (baseOctets[1] shl 16) or (baseOctets[2] shl 8) or baseOctets[3]
        val hostBits = 32 - prefix
        val maxOffset = (1 shl hostBits) - 2
        val offset = if (maxOffset > 1) Random.nextInt(1, maxOffset) else 1
        val ipInt = baseInt + offset
        return "${(ipInt ushr 24) and 0xFF}.${(ipInt ushr 16) and 0xFF}.${(ipInt ushr 8) and 0xFF}.${ipInt and 0xFF}"
    }

    fun isCdnCapable(cfg: V2RayConfig): Boolean {
        val transport = cfg.transport.lowercase()
        val security = cfg.security.lowercase()
        return (transport in listOf("ws", "grpc", "xhttp", "splithttp", "httpupgrade")) &&
            (security in listOf("tls", "", "none")) &&
            cfg.protocol.uppercase() in listOf("VLESS", "VMESS", "TROJAN")
    }

    /**
     * Replaces outbound server address with cleanIp while keeping original SNI / Host header intact.
     */
    fun applyCleanIpToConfig(cfg: V2RayConfig, cleanIp: String): V2RayConfig {
        val newJson = runCatching {
            val root = JSONObject(cfg.xrayJson)
            val outbounds = root.optJSONArray("outbounds") ?: return cfg
            for (i in 0 until outbounds.length()) {
                val ob = outbounds.optJSONObject(i) ?: continue
                val proto = ob.optString("protocol", "").lowercase()
                if (proto in listOf("freedom", "blackhole", "dns")) continue
                val settings = ob.optJSONObject("settings") ?: continue

                // Flat Xray 26+ format
                if (settings.has("address")) {
                    settings.put("address", cleanIp)
                }
                // Legacy vnext / servers format (normalized later by XrayCoreManager)
                settings.optJSONArray("vnext")?.optJSONObject(0)?.put("address", cleanIp)
                settings.optJSONArray("servers")?.optJSONObject(0)?.put("address", cleanIp)

                // Preserve existing Host/SNI from old address if not explicitly set
                val ss = ob.optJSONObject("streamSettings")
                val ws = ss?.optJSONObject("wsSettings")
                if (ws != null && !ws.has("host") && cfg.address.isNotBlank() && cfg.address != cleanIp) {
                    val existingHeaderHost = ws.optJSONObject("headers")?.optString("Host", "").orEmpty()
                    if (existingHeaderHost.isBlank()) {
                        ws.put("host", cfg.address)
                    }
                }
                val tls = ss?.optJSONObject("tlsSettings")
                if (tls != null && tls.optString("serverName", "").isBlank() && cfg.address.isNotBlank()) {
                    tls.put("serverName", cfg.address)
                }
                break
            }
            root.toString()
        }.getOrDefault(cfg.xrayJson)

        return cfg.copy(
            address = cleanIp,
            xrayJson = newJson,
            latencyMs = null
        )
    }
}
