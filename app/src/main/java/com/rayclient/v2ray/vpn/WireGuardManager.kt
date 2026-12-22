package com.rayclient.v2ray.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.rayclient.v2ray.MainActivity
import com.rayclient.v2ray.dns.DnsMode
import com.rayclient.v2ray.dns.DnsSettingsManager
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.splittunnel.SplitMode
import com.rayclient.v2ray.splittunnel.SplitTunnelingManager
import com.wgtunnel.backend.AndroidApplicationProvider
import com.wgtunnel.backend.Backend
import com.wgtunnel.backend.BackendRuntime
import com.wgtunnel.backend.Tunnel
import com.wgtunnel.backend.TunnelBackend
import com.wgtunnel.backend.model.BackendMode
import com.wgtunnel.backend.service.RuntimeManager
import com.wgtunnel.backend.state.BackendStatus
import com.wgtunnel.backend.system.NetworkMonitor
import com.wgtunnel.backend.system.NetworkSnapshot
import com.wgtunnel.parser.Config
import com.wgtunnel.parser.ConfigParseException
import com.wgtunnel.parser.crypto.Key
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
import java.util.concurrent.atomic.AtomicBoolean

object WireGuardManager {
    private const val TAG = "WireGuardManager"
    private const val NOTIF_CHANNEL_ID = "nuvix_wg_tunnel_channel"
    private const val VPN_NOTIF_ID = VpnNotificationManager.NOTIFICATION_ID
    private const val PROXY_NOTIF_ID = 4102
    private const val ACTIVE_TUNNEL_ID = 1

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

    private var backend: Backend? = null
    private var statusObserverJob: Job? = null
    private var statsTickJob: Job? = null
    private val isTransitioning = AtomicBoolean(false)

    private var lastTxBytes = 0L
    private var lastRxBytes = 0L
    private var lastStatsTimeMs = 0L
    private var lastUidTxBytes = -1L
    private var lastUidRxBytes = -1L
    @Volatile private var appContext: Context? = null
    @Volatile private var activeRemark: String = "AmneziaWG"

    private val canonicalInterfaceKeys = mapOf(
        "privatekey" to "PrivateKey",
        "address" to "Address",
        "dns" to "DNS",
        "mtu" to "MTU",
        "listenport" to "ListenPort",
        "fwmark" to "FwMark",
        "includedapplications" to "IncludedApplications",
        "excludedapplications" to "ExcludedApplications",
        "jc" to "Jc",
        "jmin" to "Jmin",
        "jmax" to "Jmax",
        "s1" to "S1",
        "s2" to "S2",
        "s3" to "S3",
        "s4" to "S4",
        "h1" to "H1",
        "h2" to "H2",
        "h3" to "H3",
        "h4" to "H4",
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

    private val awgKeys = setOf(
        "jc", "jmin", "jmax",
        "s1", "s2", "s3", "s4",
        "h1", "h2", "h3", "h4",
        "i1", "i2", "i3", "i4", "i5",
        "headerprotectionkey", "contentpaddingaddition",
        "rekeyaftertime", "rekeytimeout", "rejectaftertime",
        "keepalivetimeout", "maxhandshakeattempts",
        "randomtrailers", "disablecookies"
    )

    private class NuvixWgAppProvider(
        override val context: Context
    ) : AndroidApplicationProvider {
        override val vpnNotificationId: Int = VPN_NOTIF_ID
        override val proxyNotificationId: Int = PROXY_NOTIF_ID

        private fun ensureChannel() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(NotificationManager::class.java) ?: return
                if (nm.getNotificationChannel(NOTIF_CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            NOTIF_CHANNEL_ID,
                            "AmneziaWG / WireGuard",
                            NotificationManager.IMPORTANCE_LOW
                        ).apply {
                            description = "Active WireGuard / AmneziaWG tunnel status"
                        }
                    )
                }
            }
        }

        private fun buildNotification(title: String, text: String): Notification {
            return VpnNotificationManager.build(
                context = context,
                serverName = activeRemark.ifBlank { "AmneziaWG" },
                protocol = "AMNEZIAWG",
                status = text,
                stats = _trafficStats.value
            )
        }

        override val vpnInitNotification: Notification
            get() = buildNotification("Nuvix VPN", "Starting AmneziaWG tunnel...")

        override val proxyInitNotification: Notification
            get() = buildNotification("Nuvix VPN", "Starting WireGuard proxy...")

        override fun createVpnConfigurePendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            return PendingIntent.getActivity(
                context,
                1,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        override suspend fun buildVpnPersistentNotification(status: BackendStatus): Notification {
            val active = status.activeTunnels[ACTIVE_TUNNEL_ID]
            val text = when (active?.transportState) {
                is Tunnel.State.Up.Healthy -> "Connected • $activeRemark"
                is Tunnel.State.Up.HandshakeFailure -> "Connecting / Handshake waiting..."
                is Tunnel.State.Starting -> "Connecting..."
                is Tunnel.State.Stopping -> "Disconnecting..."
                else -> "Disconnected"
            }
            return buildNotification("Nuvix VPN • AmneziaWG", text)
        }

        override suspend fun buildProxyPersistentNotification(status: BackendStatus): Notification {
            return buildNotification("Nuvix VPN • Proxy", "WireGuard proxy active")
        }

        override fun refreshStatusUi() {
            NuvixTileService.requestTileUpdate(context)
        }
    }

    private class SimpleNetworkMonitor : NetworkMonitor {
        private val _state = MutableStateFlow<NetworkSnapshot?>(null)
        override val networkState: StateFlow<NetworkSnapshot?> = _state.asStateFlow()
    }

    private class NuvixTunnel(
        override val id: Int,
        override val name: String,
        private val onState: (Tunnel.State) -> Unit
    ) : Tunnel {
        override val isMetered: Boolean = false
        override val scriptsEnabled: Boolean = false
        override val ipStrategy: Tunnel.IpStrategy = Tunnel.IpStrategy.Ipv4Only
        override val features: Set<Tunnel.Feature> = setOf(
            Tunnel.Feature.ActiveConfigMonitor(intervalSeconds = 2)
        )

        override fun updateState(state: Tunnel.State) {
            onState(state)
        }
    }

    private fun ensureBackend(context: Context): Backend {
        val existing = backend
        if (existing != null) return existing

        val appCtx = context.applicationContext
        appContext = appCtx
        val provider = NuvixWgAppProvider(appCtx)
        val monitor = SimpleNetworkMonitor()
        val created = TunnelBackend(scope, provider, monitor)
        val sharedRuntimeManager = runCatching {
            created.javaClass.getDeclaredField("runtimeManager").apply {
                isAccessible = true
            }.get(created) as RuntimeManager
        }.getOrElse {
            RuntimeManager(provider)
        }
        BackendRuntime.install(sharedRuntimeManager, created, provider)
        backend = created
        observeBackendStatus(created)
        return created
    }

    private fun observeBackendStatus(b: Backend) {
        statusObserverJob?.cancel()
        statusObserverJob = scope.launch {
            b.status.collect { status ->
                val active = status.activeTunnels[ACTIVE_TUNNEL_ID]
                if (active == null) {
                    if (_vpnState.value == VpnState.CONNECTED || _vpnState.value == VpnState.DISCONNECTING) {
                        _vpnState.value = VpnState.DISCONNECTED
                        _statusMessage.value = "Disconnected"
                        _connectedSinceMs.value = 0L
                        _trafficStats.value = TrafficStats()
                        lastTxBytes = 0L
                        lastRxBytes = 0L
                        lastStatsTimeMs = 0L
                        lastUidTxBytes = -1L
                        lastUidRxBytes = -1L
                    }
                    return@collect
                }

                val nowMs = System.currentTimeMillis()
                val dtSec = if (lastStatsTimeMs > 0L) ((nowMs - lastStatsTimeMs) / 1000.0).coerceAtLeast(0.5) else 1.0
                val peers = active.activeConfig?.peers.orEmpty()
                val tx = peers.sumOf { it.txBytes ?: 0L }
                val rx = peers.sumOf { it.rxBytes ?: 0L }
                val peerTxSpd = if (lastStatsTimeMs > 0L && tx >= lastTxBytes) ((tx - lastTxBytes) / dtSec).toLong() else 0L
                val peerRxSpd = if (lastStatsTimeMs > 0L && rx >= lastRxBytes) ((rx - lastRxBytes) / dtSec).toLong() else 0L
                lastTxBytes = tx
                lastRxBytes = rx
                lastStatsTimeMs = nowMs

                val uid = android.os.Process.myUid()
                val uidTx = android.net.TrafficStats.getUidTxBytes(uid)
                val uidRx = android.net.TrafficStats.getUidRxBytes(uid)
                val uidTxSpd = if (uidTx >= 0L && lastUidTxBytes >= 0L && uidTx >= lastUidTxBytes) ((uidTx - lastUidTxBytes) / dtSec).toLong() else 0L
                val uidRxSpd = if (uidRx >= 0L && lastUidRxBytes >= 0L && uidRx >= lastUidRxBytes) ((uidRx - lastUidRxBytes) / dtSec).toLong() else 0L
                if (uidTx >= 0L) lastUidTxBytes = uidTx
                if (uidRx >= 0L) lastUidRxBytes = uidRx

                val txSpd = if (peerTxSpd > 0L) peerTxSpd else uidTxSpd
                val rxSpd = if (peerRxSpd > 0L) peerRxSpd else uidRxSpd

                when (active.transportState) {
                    is Tunnel.State.Starting -> {
                        _vpnState.value = VpnState.CONNECTING
                        _statusMessage.value = "Connecting (AmneziaWG)..."
                    }
                    is Tunnel.State.Up.Healthy -> {
                        _vpnState.value = VpnState.CONNECTED
                        _statusMessage.value = "Connected (AmneziaWG)"
                        if (_connectedSinceMs.value == 0L) {
                            _connectedSinceMs.value = System.currentTimeMillis()
                        }
                        _trafficStats.value = TrafficStats(
                            txBytes = tx,
                            rxBytes = rx,
                            txSpeedBps = txSpd,
                            rxSpeedBps = rxSpd
                        )
                    }
                    is Tunnel.State.Up.HandshakeFailure -> {
                        _vpnState.value = VpnState.CONNECTED
                        _statusMessage.value = "Connected (Handshake waiting...)"
                        if (_connectedSinceMs.value == 0L) {
                            _connectedSinceMs.value = System.currentTimeMillis()
                        }
                        _trafficStats.value = TrafficStats(
                            txBytes = tx,
                            rxBytes = rx,
                            txSpeedBps = txSpd,
                            rxSpeedBps = rxSpd
                        )
                    }
                    is Tunnel.State.Stopping -> {
                        _vpnState.value = VpnState.DISCONNECTING
                        _statusMessage.value = "Disconnecting..."
                    }
                    is Tunnel.State.Down -> {
                        if (_vpnState.value != VpnState.ERROR) {
                            _vpnState.value = VpnState.DISCONNECTED
                            _statusMessage.value = "Disconnected"
                        }
                        _connectedSinceMs.value = 0L
                        _trafficStats.value = TrafficStats()
                        lastTxBytes = 0L
                        lastRxBytes = 0L
                        lastStatsTimeMs = 0L
                        lastUidTxBytes = -1L
                        lastUidRxBytes = -1L
                    }
                }
            }
        }
    }

    private fun startLogTickLoop(b: Backend) {
        statsTickJob?.cancel()
        statsTickJob = scope.launch {
            var tick = 0
            var prevTickMs = System.currentTimeMillis()
            var prevUidTx = android.net.TrafficStats.getUidTxBytes(android.os.Process.myUid())
            var prevUidRx = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid())
            while (isActive && (_vpnState.value == VpnState.CONNECTED || _vpnState.value == VpnState.CONNECTING)) {
                delay(1000)
                val nowMs = System.currentTimeMillis()
                val dtSec = ((nowMs - prevTickMs) / 1000.0).coerceAtLeast(0.5)
                prevTickMs = nowMs

                val active = b.status.value.activeTunnels[ACTIVE_TUNNEL_ID]
                val peers = active?.activeConfig?.peers.orEmpty()
                val tx = peers.sumOf { it.txBytes ?: 0L }
                val rx = peers.sumOf { it.rxBytes ?: 0L }

                val uid = android.os.Process.myUid()
                val curUidTx = android.net.TrafficStats.getUidTxBytes(uid)
                val curUidRx = android.net.TrafficStats.getUidRxBytes(uid)
                val uidTxSpd = if (curUidTx >= 0L && prevUidTx >= 0L && curUidTx >= prevUidTx) ((curUidTx - prevUidTx) / dtSec).toLong() else 0L
                val uidRxSpd = if (curUidRx >= 0L && prevUidRx >= 0L && curUidRx >= prevUidRx) ((curUidRx - prevUidRx) / dtSec).toLong() else 0L
                if (curUidTx >= 0L) prevUidTx = curUidTx
                if (curUidRx >= 0L) prevUidRx = curUidRx

                if (_vpnState.value == VpnState.CONNECTED) {
                    val current = _trafficStats.value
                    val liveTxSpd = if (uidTxSpd > 0L) uidTxSpd else current.txSpeedBps
                    val liveRxSpd = if (uidRxSpd > 0L) uidRxSpd else current.rxSpeedBps
                    val liveTxTotal = if (tx > 0L) tx else (current.txBytes + uidTxSpd)
                    val liveRxTotal = if (rx > 0L) rx else (current.rxBytes + uidRxSpd)
                    val updated = TrafficStats(
                        txBytes = liveTxTotal,
                        rxBytes = liveRxTotal,
                        txSpeedBps = liveTxSpd,
                        rxSpeedBps = liveRxSpd
                    )
                    _trafficStats.value = updated
                    appContext?.let { ctx ->
                        VpnNotificationManager.notify(
                            context = ctx,
                            serverName = activeRemark.ifBlank { "AmneziaWG" },
                            protocol = "AMNEZIAWG",
                            status = "Connected",
                            stats = updated
                        )
                    }
                }

                if (tick % 5 == 0) {
                    if (rx == 0L && uidRxSpd == 0L) {
                        appendLog("t=${tick}s: state=${active?.transportState ?: "none"} TX=${tx}B RX=${rx}B")
                    } else if (tick <= 15) {
                        appendLog("t=${tick}s: HEALTHY TX=${tx}B RX=${rx}B")
                    }
                }
                tick++
            }
        }
    }

    private fun appendLog(msg: String) {
        val current = _logs.value
        _logs.value = (current + msg).takeLast(160)
    }

    fun syncState(context: Context) {
        val b = backend ?: return
        val active = b.status.value.activeTunnels[ACTIVE_TUNNEL_ID]
        if (active == null) {
            if (_vpnState.value == VpnState.CONNECTED) {
                _vpnState.value = VpnState.DISCONNECTED
                _statusMessage.value = "Disconnected"
                _connectedSinceMs.value = 0L
                _trafficStats.value = TrafficStats()
            }
        } else if (active.transportState is Tunnel.State.Up) {
            if (_vpnState.value != VpnState.CONNECTED) {
                _vpnState.value = VpnState.CONNECTED
                _statusMessage.value = "Connected (AmneziaWG)"
                if (_connectedSinceMs.value == 0L) {
                    _connectedSinceMs.value = System.currentTimeMillis()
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
        val priv = Key.generatePrivateKey()
        val pub = Key.generatePublicKey(priv)
        return priv.toBase64() to pub.toBase64()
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
            return sanitizeConfForBackend(raw)
        }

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
            allowedIps.split(",").map { it.trim() }.filter { it.isNotEmpty() && !it.contains(":") }
                .joinToString(", ").ifBlank { "0.0.0.0/0" }
        } else allowedIps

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

    private fun sanitizeConfForBackend(rawConf: String): String {
        var section = ""
        var hasDns = false
        var hasMtu = false
        var hasIpv6Address = false
        val interfaceMap = linkedMapOf<String, String>()
        val peerBlocks = mutableListOf<LinkedHashMap<String, String>>()
        var currentPeer: LinkedHashMap<String, String>? = null

        for (rawLine in rawConf.replace("\r\n", "\n").replace("\r", "\n").lines()) {
            val noComment = rawLine.replace(Regex("\\s+[#;].*$"), "").trim()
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

        if (!hasMtu) interfaceMap["MTU"] = "1280"

        val ctxForRules = appContext
        if (ctxForRules != null) {
            val dnsCfg = DnsSettingsManager.getSettings(ctxForRules)
            if (dnsCfg.enabled && dnsCfg.mode == DnsMode.CUSTOM && DnsSettingsManager.validate(dnsCfg) == null) {
                val dnsList = buildList {
                    add(dnsCfg.primary.trim())
                    if (dnsCfg.secondary.isNotBlank()) add(dnsCfg.secondary.trim())
                }
                interfaceMap["DNS"] = dnsList.joinToString(", ")
                hasDns = true
            }
            val splitCfg = SplitTunnelingManager.getSettings(ctxForRules)
            if (splitCfg.enabled) {
                val validPkgs = SplitTunnelingManager.getValidInstalledPackages(ctxForRules, splitCfg.selectedPackages)
                interfaceMap.remove("IncludedApplications")
                interfaceMap.remove("ExcludedApplications")
                when (splitCfg.mode) {
                    SplitMode.INCLUDE -> {
                        if (validPkgs.isNotEmpty()) {
                            interfaceMap["IncludedApplications"] = validPkgs.joinToString(", ")
                        } else {
                            interfaceMap["ExcludedApplications"] = ctxForRules.packageName
                        }
                    }
                    SplitMode.EXCLUDE -> {
                        val excl = (validPkgs + ctxForRules.packageName).distinct()
                        interfaceMap["ExcludedApplications"] = excl.joinToString(", ")
                    }
                }
            }
        }

        val finalLines = mutableListOf<String>()
        finalLines.add("[Interface]")
        interfaceMap.forEach { (k, v) -> finalLines.add("$k = $v") }
        if (!hasDns) finalLines.add("DNS = 1.1.1.1, 8.8.8.8")

        for (peer in peerBlocks) {
            if (peer.isEmpty()) continue
            val rawAllowed = peer["AllowedIPs"]
            if (rawAllowed.isNullOrBlank()) {
                peer["AllowedIPs"] = if (hasIpv6Address) "0.0.0.0/0, ::/0" else "0.0.0.0/0"
            } else if (!hasIpv6Address && rawAllowed.contains("::/0")) {
                val v4Only = rawAllowed.split(",").map { it.trim() }.filter { it.isNotEmpty() && !it.contains(":") }
                if (v4Only.isNotEmpty()) peer["AllowedIPs"] = v4Only.joinToString(", ")
            }
            if (!peer.containsKey("PersistentKeepalive")) peer["PersistentKeepalive"] = "25"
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
        _statusMessage.value = "Connecting (AmneziaWG)..."
        _connectedSinceMs.value = 0L
        _trafficStats.value = TrafficStats()
        lastTxBytes = 0L
        lastRxBytes = 0L
        _logs.value = emptyList()
        activeRemark = config.remark.ifBlank { "AmneziaWG" }
        appendLog("Starting WG Tunnel Core 1.9.9: ${config.remark} (${config.address}:${config.port})")

        scope.launch {
            try {
                val b = ensureBackend(context)
                runCatching { b.stopAllActiveTunnels() }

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

                var parseMode = "raw"
                val parsedConfig: Config = if (isRawConf) {
                    try {
                        Config.parseQuickString(rawTrimmed)
                    } catch (rawErr: Exception) {
                        appendLog("Raw parse failed (${rawErr::class.java.simpleName}: ${rawErr.message}), trying sanitized...")
                        parseMode = "sanitized"
                        val clean = buildStandardConf(config)
                        Config.parseQuickString(clean)
                    }
                } else {
                    parseMode = "reconstructed"
                    val clean = buildStandardConf(config)
                    Config.parseQuickString(clean)
                }

                val iface = parsedConfig.`interface`
                appendLog(
                    "Mode=$parseMode | peers=${parsedConfig.peers.size} | HPK=${!iface.headerProtectionKey.isNullOrBlank()}"
                )

                val cleanId = config.id.replace(Regex("[^A-Za-z0-9]"), "").take(8).ifBlank { "0" }
                val safeName = "nuvix_$cleanId"
                val namedConfig = parsedConfig.withName(safeName)

                val tunnel = NuvixTunnel(ACTIVE_TUNNEL_ID, safeName) { st ->
                    appendLog("Tunnel state -> $st")
                }

                val startResult = b.start(tunnel, BackendMode.Vpn(namedConfig))
                if (startResult.isSuccess) {
                    appendLog("WG Tunnel Core UP ($safeName)")
                    startLogTickLoop(b)
                } else {
                    val err = startResult.exceptionOrNull()
                    val msg = err?.message ?: err?.javaClass?.simpleName ?: "Unknown start failure"
                    _vpnState.value = VpnState.ERROR
                    _statusMessage.value = "AWG: $msg"
                    _connectedSinceMs.value = 0L
                    appendLog("Start failed: $msg")
                }
            } catch (e: Throwable) {
                val msg = if (e is ConfigParseException) {
                    "${e.message}"
                } else {
                    e.message?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
                }
                Log.e(TAG, "AmneziaWG start failed: $msg", e)
                _vpnState.value = VpnState.ERROR
                _statusMessage.value = "AWG: $msg"
                _connectedSinceMs.value = 0L
                appendLog("Error: ${e::class.java.simpleName}: $msg")
            } finally {
                isTransitioning.set(false)
            }
        }
    }

    fun stop(context: Context) {
        statsTickJob?.cancel()
        statsTickJob = null
        scope.launch {
            runCatching {
                val b = backend ?: return@runCatching
                b.stop(ACTIVE_TUNNEL_ID)
            }
            _vpnState.value = VpnState.DISCONNECTED
            _statusMessage.value = "Disconnected"
            _connectedSinceMs.value = 0L
            _trafficStats.value = TrafficStats()
            lastTxBytes = 0L
            lastRxBytes = 0L
            appendLog("AmneziaWG tunnel stopped")
        }
    }
}
