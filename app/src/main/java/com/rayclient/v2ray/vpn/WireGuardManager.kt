package com.rayclient.v2ray.vpn

import android.content.Context
import android.util.Log
import com.rayclient.v2ray.model.V2RayConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.BadConfigException
import org.amnezia.awg.config.Config
import org.amnezia.awg.crypto.KeyPair
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

object WireGuardManager {
    private const val TAG = "WireGuardManager"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _vpnState = MutableStateFlow(VpnState.DISCONNECTED)
    val vpnState: StateFlow<VpnState> = _vpnState.asStateFlow()

    private val _statusMessage = MutableStateFlow("Disconnected")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _trafficStats = MutableStateFlow(TrafficStats())
    val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

    private val _connectedSinceMs = MutableStateFlow(0L)
    val connectedSinceMs: StateFlow<Long> = _connectedSinceMs.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private var backend: GoBackend? = null
    private var activeTunnel: NuvixWgTunnel? = null
    private var activeConfigId: String? = null
    private var statsJob: Job? = null
    private var connectJob: Job? = null
    private val isTransitioning = AtomicBoolean(false)
    private val isStopping = AtomicBoolean(false)
    private val isTunnelVerifiedUp = AtomicBoolean(false)

    private val wgInterfaceKeys = mapOf(
        "privatekey" to "PrivateKey",
        "address" to "Address",
        "dns" to "DNS",
        "mtu" to "MTU",
        "listenport" to "ListenPort",
        "includedapplications" to "IncludedApplications",
        "excludedapplications" to "ExcludedApplications"
    )

    private val awgCoreKeys = mapOf(
        "jc" to "Jc",
        "jmin" to "Jmin",
        "jmax" to "Jmax",
        "s1" to "S1",
        "s2" to "S2",
        "h1" to "H1",
        "h2" to "H2",
        "h3" to "H3",
        "h4" to "H4"
    )

    private val awgExtendedKeys = mapOf(
        "s3" to "S3",
        "s4" to "S4",
        "i1" to "I1",
        "i2" to "I2",
        "i3" to "I3",
        "i4" to "I4",
        "i5" to "I5"
    )

    private val awgOnlyKeys = awgCoreKeys + awgExtendedKeys

    private val canonicalPeerKeys = mapOf(
        "publickey" to "PublicKey",
        "presharedkey" to "PresharedKey",
        "endpoint" to "Endpoint",
        "allowedips" to "AllowedIPs",
        "persistentkeepalive" to "PersistentKeepalive"
    )

    private class NuvixWgTunnel(
        private val tunnelName: String,
        private val onState: (Tunnel.State) -> Unit
    ) : Tunnel {
        override fun getName(): String = tunnelName
        override fun onStateChange(newState: Tunnel.State) {
            onState(newState)
        }
        override fun isIpv4ResolutionPreferred(): Boolean = true
    }

    private fun ensureBackend(context: Context): GoBackend {
        val existing = backend
        if (existing != null) return existing
        val appCtx = context.applicationContext
        val errors = mutableListOf<String>()
        val created = GoBackend::class.java.constructors
            .sortedBy { it.parameterCount }
            .firstNotNullOfOrNull { ctor ->
                try {
                    when (ctor.parameterCount) {
                        1 -> ctor.newInstance(appCtx) as GoBackend
                        2 -> {
                            val p1Type = ctor.parameterTypes[1]
                            val p1Val: Any? = when {
                                p1Type.isInterface -> java.lang.reflect.Proxy.newProxyInstance(
                                    p1Type.classLoader,
                                    arrayOf(p1Type)
                                ) { proxy, method, args ->
                                    when (method.name) {
                                        "equals" -> return@newProxyInstance proxy === args?.firstOrNull()
                                        "hashCode" -> return@newProxyInstance System.identityHashCode(proxy)
                                        "toString" -> return@newProxyInstance "NuvixWgProxy"
                                    }
                                    when (method.returnType) {
                                        Boolean::class.javaPrimitiveType -> false
                                        Int::class.javaPrimitiveType -> 0
                                        Long::class.javaPrimitiveType -> 0L
                                        else -> null
                                    }
                                }
                                else -> runCatching {
                                    p1Type.getConstructor(Context::class.java).newInstance(appCtx)
                                }.getOrElse {
                                    runCatching {
                                        p1Type.getDeclaredConstructor().newInstance()
                                    }.getOrNull()
                                }
                            }
                            ctor.newInstance(appCtx, p1Val) as GoBackend
                        }
                        else -> null
                    }
                } catch (t: Throwable) {
                    val cause = (t as? java.lang.reflect.InvocationTargetException)?.targetException ?: t
                    errors.add("${ctor.parameterTypes.joinToString { it.simpleName }}: ${cause::class.java.simpleName}: ${cause.message}")
                    null
                }
            } ?: error("Cannot instantiate GoBackend (${errors.joinToString("; ")})")
        backend = created
        return created
    }

    private fun appendLog(msg: String) {
        val current = _logs.value
        _logs.value = (current + msg).takeLast(180)
    }

    /**
     * Only reconciles state when a tunnel was genuinely started & verified.
     * Never promotes a DISCONNECTED state into a phantom CONNECTED on Activity resume.
     */
    fun syncState(context: Context) {
        if (isTransitioning.get() || isStopping.get()) return
        val gb = backend ?: return
        val tunnel = activeTunnel ?: return
        if (!isTunnelVerifiedUp.get()) return
        scope.launch {
            runCatching {
                val isUp = gb.runningTunnelNames.contains(tunnel.name)
                if (!isUp && _vpnState.value == VpnState.CONNECTED) {
                    isTunnelVerifiedUp.set(false)
                    activeTunnel = null
                    activeConfigId = null
                    _vpnState.value = VpnState.DISCONNECTED
                    _statusMessage.value = "Disconnected"
                    _connectedSinceMs.value = 0L
                    _trafficStats.value = TrafficStats()
                }
            }
        }
    }

    fun clearError() {
        if (_vpnState.value == VpnState.ERROR) {
            _vpnState.value = VpnState.DISCONNECTED
            _statusMessage.value = "Disconnected"
            _connectedSinceMs.value = 0L
            _trafficStats.value = TrafficStats()
        }
    }

    fun generateKeyPair(): Pair<String, String> {
        val kp = KeyPair()
        return kp.privateKey.toBase64() to kp.publicKey.toBase64()
    }

    fun isWireGuardProtocol(protocol: String): Boolean {
        val p = protocol.uppercase()
        return p == "WG" || p == "WIREGUARD" || p == "AWG"
    }

    private fun isAmneziaConfig(config: V2RayConfig): Boolean {
        if (config.protocol.equals("AWG", ignoreCase = true)) return true
        return config.rawUri.lines().any { line ->
            val t = line.trim()
            if (t.isEmpty() || t.startsWith("#") || t.startsWith(";") || t.startsWith("[")) return@any false
            val eq = t.indexOf('=')
            if (eq <= 0) return@any false
            t.substring(0, eq).trim().lowercase() in awgOnlyKeys.keys
        }
    }

    private fun normalizeCidrList(raw: String): String {
        return raw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(", ") { entry ->
                when {
                    entry.contains("/") -> entry
                    entry.contains(":") -> "$entry/128"
                    else -> "$entry/32"
                }
            }
    }

    private fun buildRedactedSummary(confText: String, isAwg: Boolean): String {
        val safeKeys = setOf("Address", "DNS", "MTU", "Endpoint", "AllowedIPs", "PersistentKeepalive", "Jc", "Jmin", "Jmax", "S1", "S2", "S3", "S4", "H1", "H2", "H3", "H4", "I1", "I2", "I3", "I4", "I5")
        val items = confText.lines().mapNotNull { l ->
            val eq = l.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val k = l.substring(0, eq).trim()
            val v = l.substring(eq + 1).trim()
            if (k in safeKeys) "$k=$v" else null
        }
        return "[${if (isAwg) "AWG" else "WG"}] " + items.joinToString(", ")
    }

    private fun prepareWireGuardConf(config: V2RayConfig): String {
        return buildConfInternal(config, includeAmnezia = false)
    }

    private fun prepareAmneziaWgConf(config: V2RayConfig, includeExtended: Boolean = true): String {
        return buildConfInternal(config, includeAmnezia = true, includeExtended = includeExtended)
    }

    private fun buildConfInternal(config: V2RayConfig, includeAmnezia: Boolean, includeExtended: Boolean = true): String {
        val raw = config.rawUri.trim()
        if (raw.contains("[Interface]", ignoreCase = true) && raw.contains("[Peer]", ignoreCase = true)) {
            return sanitizeIniConf(raw, includeAmnezia = includeAmnezia, includeExtended = includeExtended)
        }

        var privateKey = ""
        var address = "10.0.0.2/32"
        var mtu = 1420
        var publicKey = ""
        var endpoint = "${config.address}:${config.port}"
        var presharedKey = ""
        var allowedIps = "0.0.0.0/0, ::/0"
        var keepAlive = "25"
        val extraAwg = linkedMapOf<String, String>()

        runCatching {
            val root = JSONObject(config.xrayJson)
            val outbounds = root.optJSONArray("outbounds")
            if (outbounds != null && outbounds.length() > 0) {
                val settings = outbounds.getJSONObject(0).optJSONObject("settings")
                if (settings != null) {
                    privateKey = settings.optString("secretKey", "")
                    val addrArr = settings.optJSONArray("address")
                    if (addrArr != null && addrArr.length() > 0) {
                        address = (0 until addrArr.length()).joinToString(", ") { addrArr.getString(it) }
                    }
                    mtu = settings.optInt("mtu", 1420)
                    if (includeAmnezia) {
                        for ((kLower, canon) in awgOnlyKeys) {
                            val v = settings.optString(kLower, settings.optString(canon, "")).trim()
                            if (v.isNotEmpty()) extraAwg[canon] = v
                        }
                    }
                    val peers = settings.optJSONArray("peers")
                    if (peers != null && peers.length() > 0) {
                        val peer = peers.getJSONObject(0)
                        publicKey = peer.optString("publicKey", "")
                        endpoint = peer.optString("endpoint", endpoint)
                        presharedKey = peer.optString("preSharedKey", "")
                        val aArr = peer.optJSONArray("allowedIPs")
                        if (aArr != null && aArr.length() > 0) {
                            allowedIps = (0 until aArr.length()).joinToString(", ") { aArr.getString(it) }
                        }
                        val ka = peer.optInt("keepAlive", 25)
                        if (ka > 0) keepAlive = ka.toString()
                    }
                }
            }
        }

        return buildString {
            appendLine("[Interface]")
            appendLine("PrivateKey = $privateKey")
            appendLine("Address = ${normalizeCidrList(address)}")
            appendLine("DNS = 1.1.1.1, 8.8.8.8")
            appendLine("MTU = ${mtu.coerceIn(1280, 1500)}")
            if (includeAmnezia) extraAwg.forEach { (k, v) -> appendLine("$k = $v") }
            appendLine()
            appendLine("[Peer]")
            appendLine("PublicKey = $publicKey")
            if (presharedKey.isNotBlank()) appendLine("PresharedKey = $presharedKey")
            appendLine("Endpoint = $endpoint")
            appendLine("AllowedIPs = ${normalizeCidrList(allowedIps)}")
            appendLine("PersistentKeepalive = $keepAlive")
        }
    }

    private fun sanitizeIniConf(rawConf: String, includeAmnezia: Boolean, includeExtended: Boolean = true): String {
        val allowedInterface = when {
            includeAmnezia && includeExtended -> wgInterfaceKeys + awgCoreKeys + awgExtendedKeys
            includeAmnezia -> wgInterfaceKeys + awgCoreKeys
            else -> wgInterfaceKeys
        }
        var section = ""
        var hasDns = false
        var hasAllowedIps = false
        var hasKeepalive = false
        val interfaceMap = linkedMapOf<String, String>()
        val peerMap = linkedMapOf<String, String>()

        for (rawLine in rawConf.replace("\r\n", "\n").replace("\r", "\n").lines()) {
            val noComment = rawLine.replace(Regex("\\s+[#;].*$"), "").trim()
            if (noComment.isEmpty() || noComment.startsWith("#") || noComment.startsWith(";")) continue
            if (noComment.equals("[Interface]", ignoreCase = true)) { section = "interface"; continue }
            if (noComment.equals("[Peer]", ignoreCase = true)) { section = "peer"; continue }
            if (noComment.startsWith("[")) { section = ""; continue }

            val eqIdx = noComment.indexOf('=')
            if (eqIdx <= 0) continue
            val keyLower = noComment.substring(0, eqIdx).trim().lowercase()
            var value = noComment.substring(eqIdx + 1).trim()
            if (value.isEmpty()) continue

            when (section) {
                "interface" -> {
                    val canonKey = allowedInterface[keyLower] ?: continue
                    when (keyLower) {
                        "address" -> {
                            value = normalizeCidrList(value)
                            if (value.isEmpty()) continue
                        }
                        "dns" -> {
                            value = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                            if (value.isEmpty()) continue
                            hasDns = true
                        }
                        "mtu" -> {
                            value = (value.toIntOrNull() ?: 1420).coerceIn(1280, 1500).toString()
                        }
                        in awgExtendedKeys.keys -> {
                            // Keep raw S3/S4 numbers and I1-I5 CPS packet definitions intact
                        }
                        "h1", "h2", "h3", "h4" -> {
                            // Accept single unsigned 32-bit int OR AmneziaWG range "min-max"
                            if (!value.matches(Regex("^[0-9]+(-[0-9]+)?$"))) continue
                        }
                        in awgCoreKeys.keys -> {
                            val num = value.toLongOrNull() ?: continue
                            if (num < 0L) continue
                            value = num.toString()
                        }
                    }
                    interfaceMap[canonKey] = value
                }
                "peer" -> {
                    val canonKey = canonicalPeerKeys[keyLower] ?: continue
                    when (keyLower) {
                        "allowedips" -> {
                            value = normalizeCidrList(value)
                            if (value.isEmpty()) continue
                            hasAllowedIps = true
                        }
                        "persistentkeepalive" -> {
                            val ka = value.toIntOrNull() ?: 25
                            if (ka <= 0) continue
                            value = ka.toString()
                            hasKeepalive = true
                        }
                    }
                    peerMap[canonKey] = value
                }
            }
        }

        val jminVal = interfaceMap["Jmin"]?.toIntOrNull()
        val jmaxVal = interfaceMap["Jmax"]?.toIntOrNull()
        if (jminVal != null && jmaxVal != null && jminVal > jmaxVal) {
            interfaceMap["Jmin"] = jmaxVal.toString()
            interfaceMap["Jmax"] = jminVal.toString()
        }

        val finalLines = mutableListOf<String>()
        finalLines.add("[Interface]")
        interfaceMap.forEach { (k, v) -> finalLines.add("$k = $v") }
        if (!hasDns) finalLines.add("DNS = 1.1.1.1, 8.8.8.8")
        finalLines.add("")
        finalLines.add("[Peer]")
        peerMap.forEach { (k, v) -> finalLines.add("$k = $v") }
        if (!hasAllowedIps) finalLines.add("AllowedIPs = 0.0.0.0/0, ::/0")
        if (!hasKeepalive) finalLines.add("PersistentKeepalive = 25")
        return finalLines.joinToString("\n")
    }

    private fun quickTunnelConnectivityProbe(): Boolean {
        return try {
            val url = URL("https://connectivitycheck.gstatic.com/generate_204")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 2500
                readTimeout = 2500
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("Connection", "close")
            }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..399
        } catch (_: Throwable) {
            false
        }
    }

    fun measurePing(config: V2RayConfig): Long {
        val host = config.address.trim()
        if (host.isBlank()) return -1L
        return try {
            val startResolve = System.currentTimeMillis()
            val addr = java.net.InetAddress.getByName(host)
            val ip = addr.hostAddress ?: host
            val resolveMs = (System.currentTimeMillis() - startResolve).coerceAtLeast(1L)

            var proc: Process? = null
            try {
                proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "2", ip)
                    .redirectErrorStream(true)
                    .start()
                val output = proc.inputStream.bufferedReader().use { it.readText() }
                val exit = proc.waitFor()
                if (exit == 0) {
                    val m = Regex("time=([0-9]+(?:\\.[0-9]+)?)\\s*ms", RegexOption.IGNORE_CASE).find(output)
                    val parsedMs = m?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toLong()
                    if (parsedMs != null && parsedMs > 0L) return parsedMs
                    return resolveMs
                }
            } catch (_: Throwable) {
            } finally {
                runCatching { proc?.destroy() }
            }

            val t0 = System.currentTimeMillis()
            if (runCatching { addr.isReachable(1500) }.getOrDefault(false)) {
                return (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            }

            for (probePort in intArrayOf(443, 80)) {
                val s = java.net.Socket()
                try {
                    val tStart = System.currentTimeMillis()
                    s.connect(java.net.InetSocketAddress(ip, probePort), 1200)
                    return (System.currentTimeMillis() - tStart).coerceAtLeast(1L)
                } catch (_: Throwable) {
                } finally {
                    runCatching { s.close() }
                }
            }
            -1L
        } catch (_: Throwable) {
            -1L
        }
    }

    fun start(context: Context, config: V2RayConfig) {
        if (!isTransitioning.compareAndSet(false, true)) return
        isStopping.set(false)
        isTunnelVerifiedUp.set(false)
        statsJob?.cancel()
        connectJob?.cancel()

        val isAwg = isAmneziaConfig(config)
        val protoLabel = if (isAwg) "AmneziaWG" else "WireGuard"
        _vpnState.value = VpnState.CONNECTING
        _statusMessage.value = "Connecting ($protoLabel)..."
        _connectedSinceMs.value = 0L
        _trafficStats.value = TrafficStats()
        activeConfigId = config.id
        appendLog("Starting $protoLabel: ${config.remark} (${config.address}:${config.port})")

        connectJob = scope.launch {
            var gbRef: GoBackend? = null
            var tunnelRef: NuvixWgTunnel? = null
            try {
                val gb = ensureBackend(context)
                gbRef = gb
                activeTunnel?.let { prev ->
                    runCatching { gb.setState(prev, Tunnel.State.DOWN, null) }
                }

                // Separate config builder paths for AmneziaWG vs WireGuard
                val confText = if (isAwg) prepareAmneziaWgConf(config) else prepareWireGuardConf(config)
                appendLog("Prepared config: ${buildRedactedSummary(confText, isAwg)}")

                val wgConfig = try {
                    Config.parse(ByteArrayInputStream(confText.toByteArray(StandardCharsets.UTF_8)))
                } catch (bce: BadConfigException) {
                    val msg = "${bce.section}/${bce.location}: ${bce.reason} (${bce.text})"
                    appendLog("$protoLabel parse error (full): $msg")
                    if (isAwg) {
                        val coreConf = prepareAmneziaWgConf(config, includeExtended = false)
                        appendLog("Retrying with core AWG params (without S3/S4/I1-I5)...")
                        try {
                            Config.parse(ByteArrayInputStream(coreConf.toByteArray(StandardCharsets.UTF_8)))
                        } catch (bce2: BadConfigException) {
                            val msg2 = "${bce2.section}/${bce2.location}: ${bce2.reason} (${bce2.text})"
                            appendLog("$protoLabel parse error (core): $msg2")
                            throw IllegalStateException("$protoLabel config error: $msg2")
                        }
                    } else {
                        throw IllegalStateException("$protoLabel config error: $msg")
                    }
                }

                val cleanId = config.id.replace(Regex("[^A-Za-z0-9]"), "").take(8).ifBlank { "0" }
                val safeName = "nuvix_${if (isAwg) "awg" else "wg"}_$cleanId"

                val tunnel = NuvixWgTunnel(safeName) { st ->
                    if (st == Tunnel.State.DOWN && !isTransitioning.get() && !isStopping.get()) {
                        isTunnelVerifiedUp.set(false)
                        activeTunnel = null
                        activeConfigId = null
                        _vpnState.value = VpnState.DISCONNECTED
                        _statusMessage.value = "Disconnected"
                        _connectedSinceMs.value = 0L
                        _trafficStats.value = TrafficStats()
                    }
                }
                activeTunnel = tunnel
                tunnelRef = tunnel

                val newState = gb.setState(tunnel, Tunnel.State.UP, wgConfig)
                if (newState != Tunnel.State.UP || !gb.runningTunnelNames.contains(tunnel.name)) {
                    throw IllegalStateException("$protoLabel backend returned $newState")
                }

                _statusMessage.value = "Verifying handshake ($protoLabel)..."
                appendLog("$protoLabel TUN up (${runCatching { gb.version }.getOrDefault("ready")}), waiting for server response...")

                // Poll for real RX bytes or live HTTP 204 over the tunnel (up to 12s)
                var verified = false
                for (attempt in 1..12) {
                    if (isStopping.get() || !isActive) break
                    delay(1000)
                    val s = runCatching { gb.getStatistics(tunnel) }.getOrNull()
                    val rx = s?.totalRx() ?: 0L
                    val tx = s?.totalTx() ?: 0L
                    _trafficStats.value = TrafficStats(txBytes = tx, rxBytes = rx, txSpeedBps = 0L, rxSpeedBps = 0L)
                    if (rx > 0L) {
                        verified = true
                        appendLog("$protoLabel verified (rx=${rx}B, tx=${tx}B at ${attempt}s)")
                        break
                    }
                    if (attempt in listOf(1, 3, 6, 9, 12) && quickTunnelConnectivityProbe()) {
                        verified = true
                        appendLog("$protoLabel connectivity probe passed at ${attempt}s")
                        break
                    }
                }

                if (isStopping.get()) {
                    runCatching { gb.setState(tunnel, Tunnel.State.DOWN, null) }
                    activeTunnel = null
                    activeConfigId = null
                    isTunnelVerifiedUp.set(false)
                    _vpnState.value = VpnState.DISCONNECTED
                    _statusMessage.value = "Disconnected"
                    _trafficStats.value = TrafficStats()
                } else if (verified) {
                    isTunnelVerifiedUp.set(true)
                    _vpnState.value = VpnState.CONNECTED
                    _statusMessage.value = "Connected ($protoLabel)"
                    if (_connectedSinceMs.value == 0L) {
                        _connectedSinceMs.value = System.currentTimeMillis()
                    }
                    startStatsLoop(gb, tunnel)
                } else {
                    runCatching { gb.setState(tunnel, Tunnel.State.DOWN, null) }
                    activeTunnel = null
                    activeConfigId = null
                    isTunnelVerifiedUp.set(false)
                    _vpnState.value = VpnState.ERROR
                    _statusMessage.value = "$protoLabel: No handshake response (0 B RX)"
                    _connectedSinceMs.value = 0L
                    _trafficStats.value = TrafficStats()
                    appendLog("$protoLabel failed handshake after 12s (RX=${_trafficStats.value.rxBytes}B, TX=${_trafficStats.value.txBytes}B). Check endpoint/keys/AWG params.")
                }
            } catch (e: Throwable) {
                if (gbRef != null && tunnelRef != null) {
                    runCatching { gbRef.setState(tunnelRef, Tunnel.State.DOWN, null) }
                }
                activeTunnel = null
                activeConfigId = null
                isTunnelVerifiedUp.set(false)
                val root = (e as? java.lang.reflect.InvocationTargetException)?.targetException ?: e
                val detail = if (root is BadConfigException) {
                    "${root.section}/${root.location}: ${root.reason} (${root.text})"
                } else {
                    root.message?.takeIf { it.isNotBlank() }
                        ?: root.cause?.message?.takeIf { it.isNotBlank() }
                        ?: root::class.java.simpleName
                }
                Log.e(TAG, "$protoLabel start failed: $detail", root)
                _vpnState.value = VpnState.ERROR
                _statusMessage.value = detail
                _connectedSinceMs.value = 0L
                _trafficStats.value = TrafficStats()
                appendLog("$protoLabel error: ${root::class.java.simpleName}: $detail")
            } finally {
                isTransitioning.set(false)
            }
        }
    }

    private fun startStatsLoop(gb: GoBackend, tunnel: NuvixWgTunnel) {
        statsJob?.cancel()
        statsJob = scope.launch {
            var lastRx = 0L
            var lastTx = 0L
            while (isActive && !isStopping.get() && _vpnState.value == VpnState.CONNECTED) {
                runCatching {
                    val s = gb.getStatistics(tunnel)
                    val rx = s.totalRx()
                    val tx = s.totalTx()
                    val rxSpd = if (lastRx > 0L && rx >= lastRx) rx - lastRx else 0L
                    val txSpd = if (lastTx > 0L && tx >= lastTx) tx - lastTx else 0L
                    lastRx = rx
                    lastTx = tx
                    _trafficStats.value = TrafficStats(
                        txBytes = tx,
                        rxBytes = rx,
                        txSpeedBps = txSpd,
                        rxSpeedBps = rxSpd
                    )
                }
                delay(1000)
            }
        }
    }

    fun stop(context: Context) {
        isStopping.set(true)
        isTunnelVerifiedUp.set(false)
        statsJob?.cancel()
        statsJob = null
        connectJob?.cancel()
        connectJob = null
        _vpnState.value = VpnState.DISCONNECTING
        _statusMessage.value = "Disconnecting..."
        scope.launch {
            runCatching {
                val gb = ensureBackend(context)
                activeTunnel?.let { gb.setState(it, Tunnel.State.DOWN, null) }
            }
            activeTunnel = null
            activeConfigId = null
            _vpnState.value = VpnState.DISCONNECTED
            _statusMessage.value = "Disconnected"
            _connectedSinceMs.value = 0L
            _trafficStats.value = TrafficStats()
            isStopping.set(false)
            appendLog("WireGuard/AWG tunnel stopped")
        }
    }
}
