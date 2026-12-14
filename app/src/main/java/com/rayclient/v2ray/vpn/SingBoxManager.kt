package com.rayclient.v2ray.vpn

import android.content.Context
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.parser.V2RayConfigParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

object SingBoxManager {

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    @Volatile
    private var activeProcess: Process? = null

    fun getBinaryPath(context: Context): String =
        "${context.applicationInfo.nativeLibraryDir}/libsingbox.so"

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

    fun checkConfig(context: Context, configJson: String): String? {
        val bin = getBinaryPath(context)
        if (!File(bin).exists()) return "sing-box native binary (libsingbox.so) not found"
        val checkFile = File(context.cacheDir, "singbox-check-${UUID.randomUUID()}.json")
        return try {
            checkFile.writeText(configJson)
            val proc = ProcessBuilder(bin, "check", "-c", checkFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText().trim()
            val exited = proc.waitFor(5, TimeUnit.SECONDS)
            if (!exited) {
                proc.destroyForcibly()
                return "sing-box config check timed out"
            }
            if (proc.exitValue() == 0) null else out.ifBlank { "Invalid sing-box configuration" }
        } catch (e: Exception) {
            e.message ?: "sing-box check failed"
        } finally {
            checkFile.delete()
        }
    }

    fun startProcess(context: Context, configJson: String, socksPort: Int = V2RayConfigParser.SOCKS_PORT) {
        stopProcess()
        clearLogs()

        val bin = getBinaryPath(context)
        if (!File(bin).exists()) {
            throw IllegalStateException("sing-box core binary not found in APK")
        }

        val checkErr = checkConfig(context, configJson)
        if (checkErr != null) {
            appendLog("Config error: $checkErr")
            throw IllegalStateException(checkErr)
        }

        val configFile = File(context.filesDir, "singbox.json")
        configFile.writeText(configJson)

        val proc = ProcessBuilder(bin, "run", "-c", configFile.absolutePath)
            .directory(context.filesDir)
            .redirectErrorStream(true)
            .start()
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

        val deadline = System.currentTimeMillis() + 6000L
        while (System.currentTimeMillis() < deadline) {
            if (!isProcessAlive(proc)) {
                val tail = _logs.value.takeLast(5).joinToString(" | ")
                throw IllegalStateException("sing-box exited unexpectedly: ${tail.ifBlank { "check logs" }}")
            }
            if (isPortOpen("127.0.0.1", socksPort)) {
                return
            }
            Thread.sleep(100)
        }
        stopProcess()
        throw IllegalStateException("sing-box core did not become ready on port $socksPort")
    }

    fun stopProcess() {
        val proc = activeProcess
        activeProcess = null
        if (proc != null) {
            try {
                proc.destroy()
                if (!proc.waitFor(800, TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                }
            } catch (_: Exception) {
            }
        }
    }

    fun measureLiveDelay(socksPort: Int = V2RayConfigParser.SOCKS_PORT): Long {
        return try {
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", socksPort))
            val start = System.currentTimeMillis()
            val conn = (URL("https://www.gstatic.com/generate_204").openConnection(proxy) as HttpsURLConnection).apply {
                connectTimeout = 3000
                readTimeout = 3000
                useCaches = false
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..399) (System.currentTimeMillis() - start).coerceAtLeast(1L) else -1L
        } catch (_: Exception) {
            -1L
        }
    }

    fun measurePing(context: Context, config: V2RayConfig): Long {
        val bin = getBinaryPath(context)
        if (!File(bin).exists()) return -1L
        val port = findFreePort() ?: return -1L
        val tmpFile = File(context.cacheDir, "singbox-ping-${UUID.randomUUID()}.json")
        var proc: Process? = null
        return try {
            val cfgJson = SingBoxConfigBuilder.build(config, socksPort = port, clashApiPort = 0)
            tmpFile.writeText(cfgJson)
            proc = ProcessBuilder(bin, "run", "-c", tmpFile.absolutePath)
                .directory(context.cacheDir)
                .redirectErrorStream(true)
                .start()

            val readyDeadline = System.currentTimeMillis() + 2500L
            var ready = false
            while (System.currentTimeMillis() < readyDeadline) {
                if (!isProcessAlive(proc)) return -1L
                if (isPortOpen("127.0.0.1", port)) {
                    ready = true
                    break
                }
                Thread.sleep(60)
            }
            if (!ready) return -1L
            measureLiveDelay(port)
        } catch (_: Exception) {
            -1L
        } finally {
            try {
                proc?.destroyForcibly()
            } catch (_: Exception) {
            }
            tmpFile.delete()
        }
    }

    private fun findFreePort(): Int? = try {
        ServerSocket(0).use { it.localPort }
    } catch (_: Exception) {
        null
    }

    private fun isPortOpen(host: String, port: Int): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), 150)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isProcessAlive(proc: Process): Boolean {
        return try {
            proc.exitValue()
            false
        } catch (_: IllegalThreadStateException) {
            true
        }
    }
}
