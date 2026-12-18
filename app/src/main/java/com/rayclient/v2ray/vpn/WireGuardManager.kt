package com.rayclient.v2ray.vpn

import android.content.Context
import android.util.Log
import com.rayclient.v2ray.model.V2RayConfig
import org.amnezia.awg.backend.GoBackend
import org.amnezia.awg.backend.Tunnel
import org.amnezia.awg.config.BadConfigException
import org.amnezia.awg.config.Config
import org.amnezia.awg.crypto.KeyPair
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
import org.json.JSONObject
import java.io.ByteArrayInputStream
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
    private var statsJob: Job? = null
    private val isTransitioning = AtomicBoolean(false)

    private val canonicalInterfaceKeys = mapOf(
        "privatekey" to "PrivateKey",
        "address" to "Address",
        "dns" to "DNS",
        "mtu" to "MTU",
        "listenport" to "ListenPort",
        "includedapplications" to "IncludedApplications",
        "excludedapplications" to "ExcludedApplications",
        "jc" to "Jc",
        "jmin" to "Jmin",
        "jmax" to "Jmax",
        "s1" to "S1",
        "s2" to "S2",
        "h1" to "H1",
        "h2" to "H2",
        "h3" to "H3",
        "h4" to "H4",
        "s3" to "S3",
        "s4" to "S4",
        "i1" to "I1",
        "i2" to "I2",
        "i3" to "I3",
        "i4" to "I4",
        "i5" to "I5",
        "headerprotectionkey" to "HeaderProtectionKey",
        "contentpaddingaddition" to "ContentPaddingAddition",
        "rekeyaftertime" to "RekeyAfterTime",
        "rekeytimeout" to "RekeyTimeout",
        "rejectaftertime" to "RejectAfterTime",
        "keepalivetimeout" to "KeepaliveTimeout",
        "maxhandshakeattempts" to "MaxHandshakeAttempts",
        "randomtrailers" to "RandomTrailers",
        "disablecookies" to "DisableCookies"
    )

    private val canonicalPeerKeys = mapOf(
        "publickey" to "PublicKey",
        "presharedkey" to "PresharedKey",
        "endpoint" to "Endpoint",
        "allowedips" to "AllowedIPs",
        "persistentkeepalive" to "PersistentKeepalive"
    )

    private val awgCoreKeys = setOf("jc", "jmin", "jmax", "s1", "s2", "h1", "h2", "h3", "h4")
    private val awgKeys = awgCoreKeys + setOf(
        "s3", "s4", "i1", "i2", "i3", "i4", "i5",
        "headerprotectionkey", "contentpaddingaddition",
        "rekeyaftertime", "rekeytimeout", "rejectaftertime",
        "keepalivetimeout", "maxhandshakeattempts",
        "randomtrailers", "disablecookies"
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
        override fun isMetered(): Boolean = false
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
        _logs.value = (current + msg).takeLast(160)
    }

    fun syncState(context: Context) {
        val gb = backend ?: return
        val tunnel = activeTunnel ?: return
        scope.launch {
            runCatching {
                val running = gb.runningTunnelNames
                val isUp = running.contains(tunnel.name)
                if (isUp && _vpnState.value != VpnState.CONNECTED) {
                    _vpnState.value = VpnState.CONNECTED
                    _statusMessage.value = "Connected (WireGuard)"
                    if (_connectedSinceMs.value == 0L) {
                        _connectedSinceMs.value = System.currentTimeMillis()
                    }
                    if (statsJob == null || statsJob?.isActive != true) {
                        startStatsLoop(gb, tunnel)
                    }
                } else if (!isUp && _vpnState.value == VpnState.CONNECTED) {
                    _vpnState.value = VpnState.DISCONNECTED
                    _statusMessage.value = "Disconnected"
                    _connectedSinceMs.value = 0L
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

    fun buildStandardConf(config: V2RayConfig): String {
        val raw = config.rawUri.trim()
        if (raw.contains("[Interface]", ignoreCase = true) && raw.contains("[Peer]", ignoreCase = true)) {
            return sanitizeConfForGoBackend(raw, includeAmnezia = true)
        }

        // Reconstruct .conf from xrayJson outbound if imported via wireguard:// or JSON
        var privateKey = ""
        var address = "10.0.0.2/32"
        var mtu = 1280
        var publicKey = ""
        var endpoint = "${config.address}:${config.port}"
        var presharedKey = ""
        var allowedIps = "0.0.0.0/0"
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
                    val rawMtu = settings.optInt("mtu", 1280)
                    // Mobile-safe MTU prevents fragmentation & silent drops on LTE/4G networks
                    mtu = if (rawMtu in 576..1380) rawMtu else 1280
                    for (k in awgKeys) {
                        val canon = canonicalInterfaceKeys[k] ?: continue
                        val v = settings.optString(k, settings.optString(canon, "")).trim()
                        if (v.isNotEmpty()) extraAwg[canon] = v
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

        val hasIpv6Addr = address.contains(":")
        val safeAllowedIps = if (!hasIpv6Addr && allowedIps.contains("::/0")) {
            allowedIps.split(",").map { it.trim() }.filter { it.isNotEmpty() && !it.contains(":") }.joinToString(", ")
                .ifBlank { "0.0.0.0/0" }
        } else {
            allowedIps
        }

        return buildString {
            appendLine("[Interface]")
            appendLine("PrivateKey = $privateKey")
            appendLine("Address = ${normalizeCidrList(address)}")
            appendLine("DNS = 1.1.1.1, 8.8.8.8")
            appendLine("MTU = $mtu")
            extraAwg.forEach { (k, v) -> appendLine("$k = $v") }
            appendLine()
            appendLine("[Peer]")
            appendLine("PublicKey = $publicKey")
            if (presharedKey.isNotBlank()) appendLine("PresharedKey = $presharedKey")
            appendLine("Endpoint = $endpoint")
            appendLine("AllowedIPs = ${normalizeCidrList(safeAllowedIps)}")
            appendLine("PersistentKeepalive = $keepAlive")
        }
    }

    private fun sanitizeConfForGoBackend(rawConf: String, includeAmnezia: Boolean = true): String {
        var section = ""
        var hasDns = false
        var hasMtu = false
        var hasIpv6Address = false
        var hasAwg = false

        val interfaceMap = linkedMapOf<String, String>()
        val peerBlocks = mutableListOf<LinkedHashMap<String, String>>()
        var currentPeer: LinkedHashMap<String, String>? = null

        for (rawLine in rawConf.replace("\r\n", "\n").replace("\r", "\n").lines()) {
            val noComment = rawLine
                .replace(Regex("\\s+[#;].*$"), "")
                .trim()
            if (noComment.isEmpty() || noComment.startsWith("#") || noComment.startsWith(";")) continue
            if (noComment.equals("[Interface]", ignoreCase = true)) {
                section = "interface"
                continue
            }
            if (noComment.equals("[Peer]", ignoreCase = true)) {
                section = "peer"
                val newPeer = linkedMapOf<String, String>()
                peerBlocks.add(newPeer)
                currentPeer = newPeer
                continue
            }
            if (noComment.startsWith("[")) {
                section = ""
                continue
            }

            val eqIdx = noComment.indexOf('=')
            if (eqIdx <= 0) continue
            val keyLower = noComment.substring(0, eqIdx).trim().lowercase()
            var value = noComment.substring(eqIdx + 1).trim()
            if (value.isEmpty()) continue

            when (section) {
                "interface" -> {
                    val canonKey = canonicalInterfaceKeys[keyLower] ?: continue
                    if (keyLower in awgKeys) {
                        if (!includeAmnezia) continue
                        hasAwg = true
                    }
                    when (keyLower) {
                        "address" -> {
                            value = normalizeCidrList(value)
                            if (value.isEmpty()) continue
                            if (value.contains(":")) hasIpv6Address = true
                        }
                        "dns" -> {
                            value = value.split(",").map { it.trim() }.filter { it.isNotEmpty() }.joinToString(", ")
                            if (value.isEmpty()) continue
                            hasDns = true
                        }
                        "mtu" -> {
                            val parsed = value.toIntOrNull() ?: 1280
                            // Preserve explicit low MTUs (e.g. 1020 on AWG configs for Iran mobile DPI/MTU).
                            // Only clamp abnormally high MTUs (> 1380) that cause fragmentation.
                            value = parsed.coerceIn(576, 1380).toString()
                            hasMtu = true
                        }
                    }
                    interfaceMap[canonKey] = value
                }
                "peer" -> {
                    val targetPeer = currentPeer ?: continue
                    val canonKey = canonicalPeerKeys[keyLower] ?: continue
                    when (keyLower) {
                        "allowedips" -> {
                            value = normalizeCidrList(value)
                            if (value.isEmpty()) continue
                        }
                        "persistentkeepalive" -> {
                            val ka = value.toIntOrNull() ?: 25
                            if (ka <= 0) continue
                            value = ka.toString()
                        }
                    }
                    targetPeer[canonKey] = value
                }
            }
        }

        // For AWG configs with extra padding overhead, 1280 prevents fragmentation drops & speeds up throughput
        if (!hasMtu) {
            interfaceMap["MTU"] = "1280"
        } else if (hasAwg) {
            val curMtu = interfaceMap["MTU"]?.toIntOrNull() ?: 1280
            if (curMtu > 1280) interfaceMap["MTU"] = "1280"
        }

        // Avoid inverted Jmin/Jmax
        val jmin = interfaceMap["Jmin"]?.toIntOrNull()
        val jmax = interfaceMap["Jmax"]?.toIntOrNull()
        if (jmin != null && jmax != null && jmin > jmax) {
            interfaceMap["Jmin"] = jmax.toString()
            interfaceMap["Jmax"] = jmin.toString()
        }

        val finalLines = mutableListOf<String>()
        finalLines.add("[Interface]")
        interfaceMap.forEach { (k, v) -> finalLines.add("$k = $v") }
        if (!hasDns) finalLines.add("DNS = 1.1.1.1, 8.8.8.8")

        for (peer in peerBlocks) {
            if (peer.isEmpty()) continue
            // If interface has NO IPv6 address, strip ::/0 from AllowedIPs to prevent IPv6 Happy-Eyeballs stalls
            val rawAllowed = peer["AllowedIPs"]
            if (rawAllowed.isNullOrBlank()) {
                peer["AllowedIPs"] = if (hasIpv6Address) "0.0.0.0/0, ::/0" else "0.0.0.0/0"
            } else if (!hasIpv6Address && rawAllowed.contains("::/0")) {
                val v4Only = rawAllowed.split(",").map { it.trim() }.filter { it.isNotEmpty() && !it.contains(":") }
                if (v4Only.isNotEmpty()) peer["AllowedIPs"] = v4Only.joinToString(", ")
            }
            if (!peer.containsKey("PersistentKeepalive")) {
                peer["PersistentKeepalive"] = "25"
            }
            finalLines.add("")
            finalLines.add("[Peer]")
            peer.forEach { (k, v) -> finalLines.add("$k = $v") }
        }

        return finalLines.joinToString("\n")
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
        _vpnState.value = VpnState.CONNECTING
        _statusMessage.value = "Connecting (WireGuard)..."
        _connectedSinceMs.value = 0L
        _trafficStats.value = TrafficStats()
        _logs.value = emptyList()
        appendLog("Starting WireGuard tunnel: ${config.remark} (${config.address}:${config.port})")

        scope.launch {
            try {
                val gb = ensureBackend(context)
                activeTunnel?.let { prev ->
                    runCatching { gb.setState(prev, Tunnel.State.DOWN, null) }
                }

                val rawTrimmed = config.rawUri.replace("\r\n", "\n").replace("\r", "\n").trim()
                val isRawConf = rawTrimmed.contains("[Interface]", ignoreCase = true) && rawTrimmed.contains("[Peer]", ignoreCase = true)
                if (isRawConf) {
                    val keyNames = rawTrimmed.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith(";") && !it.startsWith("[") && it.contains("=") }
                        .map { it.substringBefore("=").trim() }
                        .distinct()
                    appendLog("Config keys: ${keyNames.joinToString(",")}")
                }
                var parseMode = "sanitized"
                val wgConfig = if (isRawConf) {
                    try {
                        parseMode = "raw"
                        Config.parse(ByteArrayInputStream(rawTrimmed.toByteArray(StandardCharsets.UTF_8)))
                    } catch (rawErr: BadConfigException) {
                        val badKey = rawErr.text?.toString()?.substringBefore("=")?.trim()?.take(32).orEmpty()
                        appendLog("Raw Config.parse failed (${rawErr.section}/${rawErr.location}: ${rawErr.reason} [$badKey]), trying sanitized...")
                        parseMode = "sanitized"
                        val confText = buildStandardConf(config)
                        try {
                            Config.parse(ByteArrayInputStream(confText.toByteArray(StandardCharsets.UTF_8)))
                        } catch (bce: BadConfigException) {
                            val bceKey = bce.text?.toString()?.substringBefore("=")?.trim()?.take(32).orEmpty()
                            appendLog("Sanitized parse failed: ${bce.section}/${bce.location}: ${bce.reason} [$bceKey]")
                            val isExplicitAwg = config.protocol.equals("AWG", ignoreCase = true)
                            if (isExplicitAwg) {
                                parseMode = "awg-core-only"
                                val coreOnly = confText.lines().filterNot { line ->
                                    val k = line.substringBefore('=').trim().lowercase()
                                    k in setOf("s3", "s4", "i1", "i2", "i3", "i4", "i5")
                                }.joinToString("\n")
                                Config.parse(ByteArrayInputStream(coreOnly.toByteArray(StandardCharsets.UTF_8)))
                            } else {
                                parseMode = "wg-fallback"
                                val stdConf = sanitizeConfForGoBackend(rawTrimmed, includeAmnezia = false)
                                Config.parse(ByteArrayInputStream(stdConf.toByteArray(StandardCharsets.UTF_8)))
                            }
                        }
                    }
                } else {
                    val confText = buildStandardConf(config)
                    Config.parse(ByteArrayInputStream(confText.toByteArray(StandardCharsets.UTF_8)))
                }

                // Log exact redacted UAPI config handed to awg-go native engine
                runCatching {
                    val iface = wgConfig.`interface`
                    val uapiRaw = listOf("toAwgUserspaceString", "toWgUserspaceString")
                        .firstNotNullOfOrNull { methodName ->
                            runCatching {
                                wgConfig.javaClass.getMethod(methodName).invoke(wgConfig) as? String
                            }.getOrNull()
                        } ?: run {
                            val ifaceParts = listOfNotNull(
                                "addrs=${iface.addresses.joinToString(",")}",
                                "mtu=${iface.mtu.orElse(0)}",
                                "dns=${iface.dnsServers.joinToString(",")}"
                            )
                            val peerParts = wgConfig.peers.mapIndexed { idx, p ->
                                "peer$idx[ep=${p.endpoint.map { it.toString() }.orElse("none")},allowed=${p.allowedIps.joinToString(",")},ka=${p.persistentKeepalive.orElse(0)}]"
                            }
                            (ifaceParts + peerParts).joinToString("\n")
                        }
                    val uapi = uapiRaw
                        .lines()
                        .filter { it.isNotBlank() }
                        .joinToString(" | ") { line ->
                            val t = line.trim()
                            if (t.startsWith("private_key=") || t.startsWith("preshared_key=") || t.startsWith("header_protection_key=")) {
                                t.substringBefore("=") + "=<redacted>"
                            } else t
                        }
                    appendLog("Mode=$parseMode | MTU=${iface.mtu.orElse(0)} | DNS=${iface.dnsServers.joinToString(",")}")
                    appendLog("UAPI: $uapi")
                }

                // Pure ASCII unique tunnel name <= 14 chars (safe for Linux IFNAMSIZ <= 15 & non-Latin/emoji remarks)
                val cleanId = config.id.replace(Regex("[^A-Za-z0-9]"), "").take(8).ifBlank { "0" }
                val safeName = "nuvix_$cleanId"

                val tunnel = NuvixWgTunnel(safeName) { st ->
                    when (st) {
                        Tunnel.State.UP -> {
                            _vpnState.value = VpnState.CONNECTED
                            _statusMessage.value = "Connected (WireGuard)"
                            if (_connectedSinceMs.value == 0L) {
                                _connectedSinceMs.value = System.currentTimeMillis()
                            }
                        }
                        Tunnel.State.DOWN -> {
                            _vpnState.value = VpnState.DISCONNECTED
                            _statusMessage.value = "Disconnected"
                            _connectedSinceMs.value = 0L
                        }
                        else -> Unit
                    }
                }
                activeTunnel = tunnel

                val newState = gb.setState(tunnel, Tunnel.State.UP, wgConfig)
                if (newState == Tunnel.State.UP) {
                    _vpnState.value = VpnState.CONNECTED
                    _statusMessage.value = "Connected (WireGuard)"
                    if (_connectedSinceMs.value == 0L) {
                        _connectedSinceMs.value = System.currentTimeMillis()
                    }
                    appendLog("WireGuard GoBackend UP (${runCatching { gb.version }.getOrDefault("ready")})")
                    startStatsLoop(gb, tunnel)
                } else {
                    _vpnState.value = VpnState.ERROR
                    _statusMessage.value = "WireGuard failed to start"
                    appendLog("WireGuard returned state: $newState")
                }
            } catch (e: Throwable) {
                val root = (e as? java.lang.reflect.InvocationTargetException)?.targetException ?: e
                val detail = if (root is BadConfigException) {
                    "${root.section}/${root.location}: ${root.reason} (${root.text})"
                } else {
                    root.message?.takeIf { it.isNotBlank() }
                        ?: root.cause?.message?.takeIf { it.isNotBlank() }
                        ?: root::class.java.simpleName
                }
                Log.e(TAG, "WireGuard start failed: $detail", root)
                _vpnState.value = VpnState.ERROR
                _statusMessage.value = "WG: $detail"
                _connectedSinceMs.value = 0L
                appendLog("WireGuard error: ${root::class.java.simpleName}: $detail")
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
            var tick = 0
            while (isActive && _vpnState.value == VpnState.CONNECTED) {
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
                    if (rx == 0L && tick % 5 == 0) {
                        appendLog("t=${tick}s: TX=${tx}B RX=${rx}B (waiting for server handshake reply)")
                    }
                }
                tick++
                delay(1000)
            }
        }
    }

    fun stop(context: Context) {
        statsJob?.cancel()
        statsJob = null
        scope.launch {
            runCatching {
                val gb = ensureBackend(context)
                activeTunnel?.let { gb.setState(it, Tunnel.State.DOWN, null) }
            }
            activeTunnel = null
            _vpnState.value = VpnState.DISCONNECTED
            _statusMessage.value = "Disconnected"
            _connectedSinceMs.value = 0L
            _trafficStats.value = TrafficStats()
            appendLog("WireGuard tunnel stopped")
        }
    }
}
