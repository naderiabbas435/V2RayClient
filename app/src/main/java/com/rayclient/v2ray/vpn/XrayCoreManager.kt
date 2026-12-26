package com.rayclient.v2ray.vpn

import android.content.Context
import com.rayclient.v2ray.parser.V2RayConfigParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.TimeUnit

object XrayCoreManager {

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    @Volatile
    private var activeProcess: Process? = null

    @Volatile
    private var cachedVersion: String? = null

    fun getBinaryPath(context: Context): String =
        "${context.applicationInfo.nativeLibraryDir}/libxray.so"

    fun isAvailable(context: Context): Boolean = File(getBinaryPath(context)).exists()

    private fun appendLog(line: String) {
        val current = _logs.value.toMutableList()
        current.add(line)
        if (current.size > 300) {
            current.removeAt(0)
        }
        _logs.value = current
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun ensureGeoAssets(context: Context) {
        listOf("geoip.dat", "geosite.dat").forEach { name ->
            val out = File(context.filesDir, name)
            if (!out.exists() || out.length() == 0L) {
                runCatching {
                    context.assets.open(name).use { inp ->
                        out.outputStream().use { dst -> inp.copyTo(dst) }
                    }
                }
            }
        }
    }

    fun extractConciseError(raw: String): String {
        val lines = raw.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .filterNot { it.startsWith("Xray ") && it.contains("Penetrates Everything") }
            .filterNot { it.startsWith("A unified platform for anti-censorship") }
        val errorLine = lines.lastOrNull {
            it.contains("Failed to start", ignoreCase = true) ||
                it.contains("error", ignoreCase = true) ||
                it.contains("invalid", ignoreCase = true) ||
                it.contains("unknown", ignoreCase = true) ||
                it.contains("cannot", ignoreCase = true)
        } ?: lines.lastOrNull() ?: return "Invalid Xray configuration"
        val stripped = errorLine
            .substringAfterLast(" > ")
            .replace(Regex("""Failed to start:\s*main:\s*failed to load config files:\s*\[[^\]]*\]\s*>?\s*"""), "")
            .trim()
        return (if (stripped.isNotBlank()) stripped else errorLine).take(220)
    }

    fun getVersion(context: Context): String {
        cachedVersion?.let { return it }
        val bin = getBinaryPath(context)
        if (!File(bin).exists()) return "libxray.so missing"
        return runCatching {
            val proc = ProcessBuilder(bin, "version")
                .redirectErrorStream(true)
                .start()
            val firstLine = proc.inputStream.bufferedReader().readLine()?.trim().orEmpty()
            proc.waitFor(3, TimeUnit.SECONDS)
            if (proc.isAlive) proc.destroyForcibly()
            val ver = firstLine.ifBlank { "Official Xray-core" }
            cachedVersion = ver
            ver
        }.getOrDefault("Official Xray-core")
    }

    fun normalizeJsonForXray26(rawJson: String): String = runCatching {
        val root = JSONObject(rawJson)
        val outbounds = root.optJSONArray("outbounds") ?: return rawJson
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            val proto = ob.optString("protocol", "").lowercase()
            val settings = ob.optJSONObject("settings")

            if (settings != null) {
                when (proto) {
                    "vless" -> {
                        val vnext = settings.optJSONArray("vnext")?.optJSONObject(0)
                        if (vnext != null) {
                            val flat = JSONObject()
                            flat.put("address", vnext.optString("address"))
                            flat.put("port", vnext.optInt("port"))
                            val user = vnext.optJSONArray("users")?.optJSONObject(0)
                            if (user != null) {
                                flat.put("id", user.optString("id"))
                                val enc = user.optString("encryption", "none")
                                if (enc.isNotEmpty()) flat.put("encryption", enc)
                                val flow = user.optString("flow", "")
                                if (flow.isNotEmpty()) flat.put("flow", flow)
                                if (user.has("level")) flat.put("level", user.optInt("level", 0))
                            }
                            ob.put("settings", flat)
                        }
                    }
                    "vmess" -> {
                        val vnext = settings.optJSONArray("vnext")?.optJSONObject(0)
                        if (vnext != null) {
                            val flat = JSONObject()
                            flat.put("address", vnext.optString("address"))
                            flat.put("port", vnext.optInt("port"))
                            val user = vnext.optJSONArray("users")?.optJSONObject(0)
                            if (user != null) {
                                flat.put("id", user.optString("id"))
                                val sec = user.optString("security", "auto")
                                if (sec.isNotEmpty()) flat.put("security", sec)
                                if (user.has("level")) flat.put("level", user.optInt("level", 0))
                            }
                            ob.put("settings", flat)
                        }
                    }
                    "trojan" -> {
                        val srv = settings.optJSONArray("servers")?.optJSONObject(0)
                        if (srv != null) {
                            val flat = JSONObject()
                            flat.put("address", srv.optString("address"))
                            flat.put("port", srv.optInt("port"))
                            flat.put("password", srv.optString("password"))
                            if (srv.has("level")) flat.put("level", srv.optInt("level", 0))
                            ob.put("settings", flat)
                        }
                    }
                    "shadowsocks" -> {
                        val srv = settings.optJSONArray("servers")?.optJSONObject(0)
                        if (srv != null) {
                            val flat = JSONObject()
                            flat.put("address", srv.optString("address"))
                            flat.put("port", srv.optInt("port"))
                            flat.put("method", srv.optString("method"))
                            flat.put("password", srv.optString("password"))
                            if (srv.has("level")) flat.put("level", srv.optInt("level", 0))
                            ob.put("settings", flat)
                        }
                    }
                    "socks" -> {
                        val srv = settings.optJSONArray("servers")?.optJSONObject(0)
                        if (srv != null) {
                            val flat = JSONObject()
                            flat.put("address", srv.optString("address"))
                            flat.put("port", srv.optInt("port"))
                            val user = srv.optJSONArray("users")?.optJSONObject(0)
                            if (user != null) {
                                val u = user.optString("user", "")
                                val p = user.optString("pass", "")
                                if (u.isNotEmpty()) flat.put("user", u)
                                if (p.isNotEmpty()) flat.put("pass", p)
                            }
                            if (srv.has("level")) flat.put("level", srv.optInt("level", 0))
                            ob.put("settings", flat)
                        }
                    }
                }
            }

            val ss = ob.optJSONObject("streamSettings") ?: continue
            val ws = ss.optJSONObject("wsSettings")
            if (ws != null) {
                val headers = ws.optJSONObject("headers")
                if (headers != null && headers.has("Host") && !ws.has("host")) {
                    val h = headers.optString("Host", "").trim()
                    if (h.isNotEmpty()) ws.put("host", h)
                    headers.remove("Host")
                    if (headers.length() == 0) ws.remove("headers")
                }
            }
            val tls = ss.optJSONObject("tlsSettings")
            if (tls != null) {
                val alpn = tls.optJSONArray("alpn")
                if (alpn != null) {
                    val clean = JSONArray()
                    for (j in 0 until alpn.length()) {
                        val v = alpn.optString(j, "").trim()
                        if (v.isNotEmpty()) clean.put(v)
                    }
                    if (clean.length() > 0) tls.put("alpn", clean) else tls.remove("alpn")
                }
            }
        }
        root.toString()
    }.getOrDefault(rawJson)

    fun startProcess(
        context: Context,
        configJson: String,
        socksPort: Int = V2RayConfigParser.SOCKS_PORT
    ) {
        stopProcess()
        clearLogs()

        val bin = getBinaryPath(context)
        if (!File(bin).exists()) {
            throw IllegalStateException("Official Xray binary (libxray.so) not found in APK")
        }
        ensureGeoAssets(context)

        val withAntiDpi = AntiDpiManager.injectIntoXrayJson(configJson, AntiDpiManager.getSettings(context))
        val normalized = normalizeJsonForXray26(withAntiDpi)
        val cfgFile = File(context.filesDir, "xray-active.json")
        cfgFile.writeText(normalized)

        // Start Xray directly without a redundant pre-flight subprocess (cuts connect latency in half)
        val pb = ProcessBuilder(bin, "run", "-c", cfgFile.absolutePath)
            .redirectErrorStream(true)
        pb.environment()["XRAY_LOCATION_ASSET"] = context.filesDir.absolutePath
        pb.environment()["GOGC"] = "100"
        val proc = pb.start()
        activeProcess = proc

        val readerThread = Thread {
            try {
                BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        line?.let { appendLog(it) }
                    }
                }
            } catch (_: Exception) {
            }
        }.apply {
            isDaemon = true
            start()
        }

        val deadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < deadline) {
            if (!proc.isAlive) {
                runCatching { readerThread.join(400L) }
                val tail = extractConciseError(_logs.value.joinToString("\n"))
                throw IllegalStateException(tail)
            }
            if (isPortOpen("127.0.0.1", socksPort, 100)) {
                appendLog("[nuvix] Official Xray-core ready on 127.0.0.1:$socksPort")
                return
            }
            Thread.sleep(60L)
        }
        appendLog("[nuvix] Started Xray-core (port check timed out)")
    }

    fun stopProcess() {
        val proc = activeProcess ?: return
        activeProcess = null
        try {
            proc.destroy()
            if (!proc.waitFor(1500L, TimeUnit.MILLISECONDS)) {
                proc.destroyForcibly()
            }
        } catch (_: Exception) {
            runCatching { proc.destroyForcibly() }
        }
    }

    fun measureLiveDelay(socksPort: Int = V2RayConfigParser.SOCKS_PORT): Long {
        return probeViaRawSocks5(
            socksPort = socksPort,
            targetHost = "www.gstatic.com",
            targetPort = 80,
            path = "/generate_204",
            timeoutMs = 4500,
            warmKeepAlive = true
        )
    }

    fun measurePing(context: Context, xrayJson: String): Long {
        val bin = getBinaryPath(context)
        if (!File(bin).exists() || xrayJson.isBlank()) return -1L

        val localPort = runCatching {
            ServerSocket(0).use { it.localPort }
        }.getOrElse { return -1L }

        // Minimal single-outbound config: NO routing, NO dns, NO geoip/geosite load!
        val withAntiDpi = AntiDpiManager.injectIntoXrayJson(xrayJson, AntiDpiManager.getSettings(context))
        val probeJson = buildMinimalProbeJson(normalizeJsonForXray26(withAntiDpi), localPort) ?: return -1L
        val tempFile = File(context.cacheDir, "xray-ping-${UUID.randomUUID()}.json")
        var proc: Process? = null
        return try {
            tempFile.writeText(probeJson)
            val pb = ProcessBuilder(bin, "run", "-c", tempFile.absolutePath)
                .redirectErrorStream(true)
            pb.environment()["GOMAXPROCS"] = "1"
            pb.environment()["GOGC"] = "200"
            proc = pb.start()

            val deadline = System.currentTimeMillis() + 3000L
            var ready = false
            while (System.currentTimeMillis() < deadline && proc.isAlive) {
                if (isPortOpen("127.0.0.1", localPort, 60)) {
                    ready = true
                    break
                }
                Thread.sleep(35L)
            }
            if (!ready) {
                val out = runCatching { proc.inputStream.bufferedReader().readText() }.getOrDefault("")
                if (out.isNotBlank()) appendLog("[ping-failed] ${extractConciseError(out)}")
                return -1L
            }
            // Raw SOCKS5 with ATYP=0x03 (remote DNS inside Xray) + keep-alive warm RTT
            probeViaRawSocks5(
                socksPort = localPort,
                targetHost = "www.gstatic.com",
                targetPort = 80,
                path = "/generate_204",
                timeoutMs = 4500,
                warmKeepAlive = true
            )
        } catch (e: Exception) {
            appendLog("[ping-error] ${e.message ?: "unknown"}")
            -1L
        } finally {
            runCatching { proc?.destroy() }
            runCatching {
                if (proc?.waitFor(200L, TimeUnit.MILLISECONDS) == false) {
                    proc.destroyForcibly()
                }
            }
            tempFile.delete()
        }
    }

    private fun buildMinimalProbeJson(normalizedJson: String, port: Int): String? = runCatching {
        val src = JSONObject(normalizedJson)
        val outbounds = src.optJSONArray("outbounds") ?: return null
        var proxyOutbound: JSONObject? = null
        val byTag = HashMap<String, JSONObject>()
        for (i in 0 until outbounds.length()) {
            val ob = outbounds.optJSONObject(i) ?: continue
            val tag = ob.optString("tag", "")
            if (tag.isNotBlank()) byTag[tag] = ob
            val proto = ob.optString("protocol", "").lowercase()
            if (proxyOutbound == null && proto !in listOf("freedom", "blackhole", "dns")) {
                proxyOutbound = ob
            }
        }
        val selected = proxyOutbound ?: outbounds.optJSONObject(0) ?: return null
        val keptOutbounds = JSONArray().put(selected)
        val addedTags = HashSet<String>()
        selected.optString("tag", "").takeIf { it.isNotBlank() }?.let { addedTags.add(it) }

        // Preserve chained dialerProxy outbounds (such as TLS Fragment freedom outbound)
        var cursor: JSONObject? = selected
        var depth = 0
        while (cursor != null && depth < 4) {
            val dialerTag = cursor.optJSONObject("streamSettings")
                ?.optJSONObject("sockopt")
                ?.optString("dialerProxy", "")
                ?.trim()
                .orEmpty()
            if (dialerTag.isNotBlank() && !addedTags.contains(dialerTag)) {
                val target = byTag[dialerTag]
                if (target != null) {
                    keptOutbounds.put(target)
                    addedTags.add(dialerTag)
                    cursor = target
                } else {
                    break
                }
            } else {
                break
            }
            depth++
        }

        val socksInbound = JSONObject().apply {
            put("tag", "probe-in")
            put("port", port)
            put("listen", "127.0.0.1")
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("auth", "noauth")
                put("udp", false)
            })
        }
        JSONObject().apply {
            put("log", JSONObject().put("loglevel", "none"))
            put("inbounds", JSONArray().put(socksInbound))
            put("outbounds", keptOutbounds)
        }.toString()
    }.getOrNull()

    private fun isPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Raw SOCKS5 client using ATYP=0x03 (domain name) so Xray ALWAYS resolves DNS remotely
     * instead of Android Java SocksSocketImpl resolving locally on poisoned/filtered DNS.
     * When warmKeepAlive=true, measures the second HTTP 204 round-trip over the same tunnel
     * to report true 1-RTT latency rather than inflated cold-handshake time.
     */
    private fun probeViaRawSocks5(
        socksPort: Int,
        targetHost: String,
        targetPort: Int,
        path: String,
        timeoutMs: Int,
        warmKeepAlive: Boolean
    ): Long {
        return try {
            Socket().use { socket ->
                socket.tcpNoDelay = true
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress("127.0.0.1", socksPort), timeoutMs)

                val out = socket.getOutputStream()
                val inp = DataInputStream(BufferedInputStream(socket.getInputStream()))

                // SOCKS5 Greeting: VER=5, NMETHODS=1, METHOD=0 (no auth)
                out.write(byteArrayOf(0x05, 0x01, 0x00))
                out.flush()
                val gVer = inp.readUnsignedByte()
                val gMethod = inp.readUnsignedByte()
                if (gVer != 0x05 || gMethod != 0x00) return -1L

                // SOCKS5 CONNECT with ATYP=0x03 (domain string, zero local DNS)
                val hostBytes = targetHost.toByteArray(StandardCharsets.US_ASCII)
                val req = ByteArray(7 + hostBytes.size)
                req[0] = 0x05
                req[1] = 0x01 // CONNECT
                req[2] = 0x00 // RSV
                req[3] = 0x03 // DOMAINNAME
                req[4] = hostBytes.size.toByte()
                System.arraycopy(hostBytes, 0, req, 5, hostBytes.size)
                req[5 + hostBytes.size] = ((targetPort shr 8) and 0xFF).toByte()
                req[6 + hostBytes.size] = (targetPort and 0xFF).toByte()
                out.write(req)
                out.flush()

                val rVer = inp.readUnsignedByte()
                val rRep = inp.readUnsignedByte()
                inp.readUnsignedByte() // RSV
                val atyp = inp.readUnsignedByte()
                if (rVer != 0x05 || rRep != 0x00) return -1L

                // Consume bound address + port
                when (atyp) {
                    0x01 -> inp.skipBytes(4 + 2)
                    0x03 -> {
                        val len = inp.readUnsignedByte()
                        inp.skipBytes(len + 2)
                    }
                    0x04 -> inp.skipBytes(16 + 2)
                    else -> return -1L
                }

                val httpReq = (
                    "GET $path HTTP/1.1\r\n" +
                    "Host: $targetHost\r\n" +
                    "User-Agent: curl/8.0\r\n" +
                    "Connection: ${if (warmKeepAlive) "keep-alive" else "close"}\r\n\r\n"
                ).toByteArray(StandardCharsets.US_ASCII)

                val firstStart = System.currentTimeMillis()
                out.write(httpReq)
                out.flush()
                val firstOk = readHttpStatusAndDrain(inp)
                if (!firstOk) return -1L
                val firstRtt = (System.currentTimeMillis() - firstStart).coerceAtLeast(1L)

                if (!warmKeepAlive) return firstRtt

                // Second request over the already-established tunnel = true 1-RTT latency
                return try {
                    val secondStart = System.currentTimeMillis()
                    out.write(httpReq)
                    out.flush()
                    if (readHttpStatusAndDrain(inp)) {
                        (System.currentTimeMillis() - secondStart).coerceAtLeast(1L)
                    } else {
                        firstRtt
                    }
                } catch (_: Exception) {
                    firstRtt
                }
            }
        } catch (_: Exception) {
            -1L
        }
    }

    private fun readHttpStatusAndDrain(inp: DataInputStream): Boolean {
        val lineBuf = StringBuilder(128)
        var statusLine: String? = null
        var contentLength = 0
        while (true) {
            lineBuf.setLength(0)
            var prev = -1
            while (true) {
                val b = inp.read()
                if (b == -1) return false
                if (b == '\n'.code) {
                    if (prev == '\r'.code && lineBuf.isNotEmpty()) {
                        lineBuf.setLength(lineBuf.length - 1)
                    }
                    break
                }
                lineBuf.append(b.toChar())
                prev = b
                if (lineBuf.length > 4096) return false
            }
            val line = lineBuf.toString()
            if (statusLine == null) {
                statusLine = line
                if (!line.startsWith("HTTP/")) return false
            } else if (line.isEmpty()) {
                break
            } else if (line.startsWith("Content-Length:", ignoreCase = true)) {
                contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
            }
        }
        if (contentLength > 0 && contentLength <= 65536) {
            inp.skipBytes(contentLength)
        }
        val code = statusLine.split(" ").getOrNull(1)?.toIntOrNull() ?: return false
        return code in 200..399
    }
}
