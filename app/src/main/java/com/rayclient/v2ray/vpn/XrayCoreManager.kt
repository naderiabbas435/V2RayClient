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
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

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
        // Strip verbose "Failed to start: main: failed to load config files: [/data/...json] > "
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

            // Migrate Xray 26.12.22 removed "settings.vnext" / "settings.servers" -> flat "settings"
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

            // Normalize WS host and TLS ALPN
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

    fun checkConfig(context: Context, configJson: String): String? {
        val bin = getBinaryPath(context)
        if (!File(bin).exists()) return "Official Xray binary (libxray.so) not found"
        ensureGeoAssets(context)
        val checkFile = File(context.cacheDir, "xray-check-${UUID.randomUUID()}.json")
        return try {
            checkFile.writeText(normalizeJsonForXray26(configJson))
            val pb = ProcessBuilder(bin, "run", "-test", "-c", checkFile.absolutePath)
                .redirectErrorStream(true)
            pb.environment()["XRAY_LOCATION_ASSET"] = context.filesDir.absolutePath
            val proc = pb.start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            val exited = proc.waitFor(10, TimeUnit.SECONDS)
            if (!exited) {
                proc.destroyForcibly()
                return "Xray config validation timed out"
            }
            if (proc.exitValue() == 0) {
                null
            } else {
                appendLog("[check-failed] $out")
                extractConciseError(out)
            }
        } catch (e: Exception) {
            e.message ?: "Xray config check failed"
        } finally {
            checkFile.delete()
        }
    }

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

        val checkErr = checkConfig(context, configJson)
        if (checkErr != null) {
            appendLog("[config-error] $checkErr")
            throw IllegalStateException(checkErr)
        }

        val cfgFile = File(context.filesDir, "xray-active.json")
        cfgFile.writeText(normalizeJsonForXray26(configJson))

        val pb = ProcessBuilder(bin, "run", "-c", cfgFile.absolutePath)
            .redirectErrorStream(true)
        pb.environment()["XRAY_LOCATION_ASSET"] = context.filesDir.absolutePath
        val proc = pb.start()
        activeProcess = proc

        Thread {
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
                val tail = extractConciseError(_logs.value.joinToString("\n"))
                throw IllegalStateException("Xray exited: $tail")
            }
            if (isPortOpen("127.0.0.1", socksPort, 150)) {
                appendLog("[nuvix] Official Xray-core ready on 127.0.0.1:$socksPort")
                return
            }
            Thread.sleep(100L)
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
        return probeViaSocks(socksPort, "https://www.gstatic.com/generate_204", 5000)
    }

    fun measurePing(context: Context, xrayJson: String): Long {
        val bin = getBinaryPath(context)
        if (!File(bin).exists() || xrayJson.isBlank()) return -1L
        ensureGeoAssets(context)

        val localPort = runCatching {
            ServerSocket(0).use { it.localPort }
        }.getOrElse { return -1L }

        val probeJson = rewriteInboundForProbe(xrayJson, localPort) ?: return -1L
        val tempFile = File(context.cacheDir, "xray-ping-${UUID.randomUUID()}.json")
        var proc: Process? = null
        return try {
            tempFile.writeText(normalizeJsonForXray26(probeJson))
            val pb = ProcessBuilder(bin, "run", "-c", tempFile.absolutePath)
                .redirectErrorStream(true)
            pb.environment()["XRAY_LOCATION_ASSET"] = context.filesDir.absolutePath
            proc = pb.start()

            val deadline = System.currentTimeMillis() + 4500L
            var ready = false
            while (System.currentTimeMillis() < deadline && proc.isAlive) {
                if (isPortOpen("127.0.0.1", localPort, 100)) {
                    ready = true
                    break
                }
                Thread.sleep(80L)
            }
            if (!ready) {
                val out = runCatching { proc.inputStream.bufferedReader().readText() }.getOrDefault("")
                if (out.isNotBlank()) appendLog("[ping-failed] ${extractConciseError(out)}")
                return -1L
            }
            probeViaSocks(localPort, "https://www.gstatic.com/generate_204", 5000)
        } catch (e: Exception) {
            appendLog("[ping-error] ${e.message ?: "unknown"}")
            -1L
        } finally {
            runCatching { proc?.destroy() }
            runCatching {
                if (proc?.waitFor(300L, TimeUnit.MILLISECONDS) == false) {
                    proc.destroyForcibly()
                }
            }
            tempFile.delete()
        }
    }

    private fun rewriteInboundForProbe(xrayJson: String, port: Int): String? = runCatching {
        val root = JSONObject(xrayJson)
        val socksInbound = JSONObject().apply {
            put("tag", "probe-socks")
            put("port", port)
            put("listen", "127.0.0.1")
            put("protocol", "socks")
            put("settings", JSONObject().apply {
                put("auth", "noauth")
                put("udp", false)
            })
        }
        root.put("inbounds", JSONArray().put(socksInbound))
        root.put("log", JSONObject().apply { put("loglevel", "warning") })
        root.toString()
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

    private fun probeViaSocks(socksPort: Int, targetUrl: String, timeoutMs: Int): Long {
        var conn: HttpsURLConnection? = null
        return try {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", socksPort))
            val start = System.currentTimeMillis()
            conn = (URL(targetUrl).openConnection(proxy) as HttpsURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                useCaches = false
                instanceFollowRedirects = false
                requestMethod = "GET"
            }
            val code = conn.responseCode
            if (code in 200..399) (System.currentTimeMillis() - start).coerceAtLeast(1L) else -1L
        } catch (_: Exception) {
            -1L
        } finally {
            runCatching { conn?.disconnect() }
        }
    }
}
