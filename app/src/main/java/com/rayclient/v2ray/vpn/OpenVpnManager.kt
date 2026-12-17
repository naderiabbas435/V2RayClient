package com.rayclient.v2ray.vpn

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.mutableStateListOf
import com.rayclient.v2ray.MainActivity
import de.blinkt.openvpn.VpnProfile
import de.blinkt.openvpn.core.ConfigParser
import de.blinkt.openvpn.core.ConnectionStatus
import de.blinkt.openvpn.core.LogItem
import de.blinkt.openvpn.core.OpenVPNService
import de.blinkt.openvpn.core.ProfileManager
import de.blinkt.openvpn.core.VPNLaunchHelper
import de.blinkt.openvpn.core.VpnStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.StringReader

object OpenVpnManager {
    private val _vpnState = MutableStateFlow(VpnState.DISCONNECTED)
    val vpnState: StateFlow<VpnState> = _vpnState.asStateFlow()

    private val _statusMessage = MutableStateFlow("Disconnected")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _trafficStats = MutableStateFlow(TrafficStats())
    val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

    private val _connectedSinceMs = MutableStateFlow(0L)
    val connectedSinceMs: StateFlow<Long> = _connectedSinceMs.asStateFlow()

    private val _authRequired = MutableStateFlow(false)
    val authRequired: StateFlow<Boolean> = _authRequired.asStateFlow()

    val logs = mutableStateListOf<String>()

    private var listenersRegistered = false
    private var appContext: Context? = null
    private var activeConfigId: String? = null
    private val isStopping = java.util.concurrent.atomic.AtomicBoolean(false)

    private val stateListener: VpnStatus.StateListener = java.lang.reflect.Proxy.newProxyInstance(
        VpnStatus.StateListener::class.java.classLoader,
        arrayOf(VpnStatus.StateListener::class.java)
    ) { proxy, method, args ->
        when (method.name) {
            "equals" -> return@newProxyInstance proxy === args?.firstOrNull()
            "hashCode" -> return@newProxyInstance System.identityHashCode(proxy)
            "toString" -> return@newProxyInstance "NuvixOpenVpnStateListener"
        }
        if (method.name == "updateState" && args != null && args.size >= 4) {
            val state = args[0] as? String
            val logmessage = args[1] as? String
            val level = args[3] as? ConnectionStatus
            val msg = logmessage?.takeIf { it.isNotBlank() } ?: state ?: ""
            if (isStopping.get() && level != ConnectionStatus.LEVEL_NOTCONNECTED && level != ConnectionStatus.UNKNOWN_LEVEL && level != null) {
                return@newProxyInstance null
            }
            if (activeConfigId == null && (level == ConnectionStatus.LEVEL_CONNECTED || level == ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED || level == ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET || level == ConnectionStatus.LEVEL_START)) {
                return@newProxyInstance null
            }
            when (level) {
                ConnectionStatus.LEVEL_CONNECTED -> {
                    _vpnState.value = VpnState.CONNECTED
                    _statusMessage.value = "Connected (OpenVPN)"
                    if (_connectedSinceMs.value == 0L) {
                        _connectedSinceMs.value = System.currentTimeMillis()
                    }
                    _authRequired.value = false
                }
                ConnectionStatus.LEVEL_AUTH_FAILED -> {
                    _vpnState.value = VpnState.ERROR
                    _statusMessage.value = "OpenVPN authentication failed"
                    _connectedSinceMs.value = 0L
                    _authRequired.value = true
                }
                ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED,
                ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET,
                ConnectionStatus.LEVEL_START,
                ConnectionStatus.LEVEL_WAITING_FOR_USER_INPUT -> {
                    _vpnState.value = VpnState.CONNECTING
                    _statusMessage.value = if (msg.isNotBlank()) "OpenVPN: $msg" else "Connecting OpenVPN..."
                }
                ConnectionStatus.LEVEL_NONETWORK -> {
                    _vpnState.value = VpnState.CONNECTING
                    _statusMessage.value = "OpenVPN: Waiting for network"
                }
                ConnectionStatus.LEVEL_VPNPAUSED -> {
                    _vpnState.value = VpnState.CONNECTING
                    _statusMessage.value = "OpenVPN: Paused"
                }
                ConnectionStatus.LEVEL_NOTCONNECTED,
                ConnectionStatus.UNKNOWN_LEVEL,
                null -> {
                    if (_vpnState.value != VpnState.ERROR) {
                        _vpnState.value = VpnState.DISCONNECTED
                        _statusMessage.value = "Disconnected"
                    }
                    _connectedSinceMs.value = 0L
                    _trafficStats.value = TrafficStats()
                }
                else -> Unit
            }
        }
        null
    } as VpnStatus.StateListener

    private val logListener = VpnStatus.LogListener { logItem: LogItem ->
        val ctx = appContext
        val line = try {
            if (ctx != null) logItem.getString(ctx) else logItem.toString()
        } catch (_: Exception) {
            logItem.toString()
        }
        if (line.isNotBlank()) {
            logs.add(line)
            if (logs.size > 250) {
                logs.removeAt(0)
            }
            if (!isStopping.get() && activeConfigId != null && line.contains("AUTH_FAILED", ignoreCase = true)) {
                _authRequired.value = true
            }
        }
    }

    private val byteListener = VpnStatus.ByteCountListener { inBytes, outBytes, diffInBytes, diffOutBytes ->
        _trafficStats.value = TrafficStats(
            txBytes = outBytes.coerceAtLeast(0L),
            rxBytes = inBytes.coerceAtLeast(0L),
            txSpeedBps = diffOutBytes.coerceAtLeast(0L),
            rxSpeedBps = diffInBytes.coerceAtLeast(0L)
        )
    }

    fun init(context: Context) {
        appContext = context.applicationContext

        if (!listenersRegistered) {
            try {
                VpnStatus.addStateListener(stateListener)
                VpnStatus.addLogListener(logListener)
                VpnStatus.addByteCountListener(byteListener)
                listenersRegistered = true
            } catch (_: Throwable) {
            }
        }
    }

    fun release() {
        if (listenersRegistered) {
            try {
                VpnStatus.removeStateListener(stateListener)
                VpnStatus.removeLogListener(logListener)
                VpnStatus.removeByteCountListener(byteListener)
            } catch (_: Throwable) {
            }
            listenersRegistered = false
        }
    }

    fun clearError() {
        if (_vpnState.value == VpnState.ERROR) {
            _vpnState.value = VpnState.DISCONNECTED
            _statusMessage.value = "Disconnected"
        }
        _authRequired.value = false
    }

    fun clearAuthRequired() {
        _authRequired.value = false
    }

    private fun requiresUserPassAuth(ovpnText: String): Boolean {
        var inInlineBlock = false
        var hasInlineAuthBlock = false
        var hasActiveAuthUserPassNoFile = false
        for (rawLine in ovpnText.replace("\r\n", "\n").replace("\r", "\n").lines()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("<") && !trimmed.startsWith("</")) {
                inInlineBlock = true
                if (trimmed.equals("<auth-user-pass>", ignoreCase = true)) {
                    hasInlineAuthBlock = true
                }
                continue
            }
            if (trimmed.startsWith("</")) {
                inInlineBlock = false
                continue
            }
            if (inInlineBlock || trimmed.startsWith("#") || trimmed.startsWith(";")) continue
            val parts = trimmed.split(Regex("\\s+"))
            val directive = parts.firstOrNull()?.lowercase() ?: continue
            if (directive == "auth-user-pass") {
                // Only prompt if there is no credentials file argument (parts.size == 1)
                if (parts.size == 1) {
                    hasActiveAuthUserPassNoFile = true
                }
            }
        }
        return hasActiveAuthUserPassNoFile && !hasInlineAuthBlock
    }

    fun start(
        context: Context,
        profileName: String,
        ovpnText: String,
        username: String = "",
        password: String = "",
        configId: String = ""
    ): Result<Unit> {
        init(context)
        return try {
            isStopping.set(false)
            activeConfigId = configId.ifBlank { profileName }
            _authRequired.value = false
            _vpnState.value = VpnState.CONNECTING
            _statusMessage.value = "Starting OpenVPN..."
            logs.clear()
            logs.add("Parsing .ovpn profile ($profileName)...")

            val cp = ConfigParser()
            cp.parseConfig(StringReader(ovpnText))
            val vp: VpnProfile = cp.convertProfile()
            vp.mName = profileName.ifBlank { "OpenVPN" }
            vp.mProfileCreator = context.packageName

            val needsUserPass = requiresUserPassAuth(ovpnText)
            vp.mUsername = if (needsUserPass) username else ""
            vp.mPassword = if (needsUserPass) password else ""
            runCatching {
                vp.javaClass.getDeclaredField("mTransientPW").apply { isAccessible = true; set(vp, null) }
            }
            runCatching {
                vp.javaClass.getDeclaredField("mTransientPCKS12PW").apply { isAccessible = true; set(vp, null) }
            }
            if (needsUserPass && username.isBlank() && password.isBlank()) {
                _vpnState.value = VpnState.DISCONNECTED
                _authRequired.value = true
                return Result.failure(IllegalStateException("AUTH_REQUIRED:Username and password required by this OpenVPN config"))
            }

            val checkRes = vp.checkProfile(context)
            val checkName = runCatching { context.resources.getResourceEntryName(checkRes) }.getOrDefault("")
            if (checkName != "no_error_found" && checkRes != 0) {
                val errText = runCatching { context.getString(checkRes) }.getOrDefault(checkName)
                logs.add("Profile check: $errText ($checkName)")
                if (needsUserPass &&
                    (checkName.contains("user", ignoreCase = true) || checkName.contains("password", ignoreCase = true))
                ) {
                    _vpnState.value = VpnState.DISCONNECTED
                    _authRequired.value = true
                    return Result.failure(IllegalStateException("AUTH_REQUIRED:$errText"))
                }
            }

            ProfileManager.setTemporaryProfile(context, vp)
            launchOpenVpnSafe(vp, context)
            Result.success(Unit)
        } catch (e: Exception) {
            _vpnState.value = VpnState.ERROR
            _statusMessage.value = e.message ?: "OpenVPN start failed"
            logs.add("ERROR: ${e.message}")
            Result.failure(e)
        }
    }

    private fun launchOpenVpnSafe(vp: VpnProfile, context: Context) {
        val cls = VPNLaunchHelper::class.java
        val m4 = cls.methods.firstOrNull { it.name == "startOpenVpn" && it.parameterTypes.size == 4 }
        if (m4 != null) {
            m4.invoke(null, vp, context, "NuvixVPN", true)
            return
        }
        val m3 = cls.methods.firstOrNull { it.name == "startOpenVpn" && it.parameterTypes.size == 3 }
        if (m3 != null) {
            m3.invoke(null, vp, context, "NuvixVPN")
            return
        }
        val m2 = cls.methods.firstOrNull { it.name == "startOpenVpn" && it.parameterTypes.size == 2 }
        if (m2 != null) {
            m2.invoke(null, vp, context)
            return
        }
        throw IllegalStateException("No compatible startOpenVpn method found")
    }

    fun stop(context: Context) {
        isStopping.set(true)
        activeConfigId = null
        _authRequired.value = false
        _vpnState.value = VpnState.DISCONNECTING
        _statusMessage.value = "Disconnecting..."
        try {
            val intent = Intent(context, OpenVPNService::class.java).apply {
                action = "de.blinkt.openvpn.DISCONNECT_VPN"
            }
            context.startService(intent)
        } catch (_: Throwable) {
        }
        _vpnState.value = VpnState.DISCONNECTED
        _statusMessage.value = "Disconnected"
        _connectedSinceMs.value = 0L
        _trafficStats.value = TrafficStats()
        isStopping.set(false)
    }

    fun measurePing(ovpnText: String, fallbackHost: String, fallbackPort: Int, fallbackProto: String): Long {
        val remotes = mutableListOf<Triple<String, Int, String>>()
        var globalPort = fallbackPort.takeIf { it in 1..65535 } ?: 1194
        var globalProto = if (fallbackProto.equals("TCP", ignoreCase = true)) "TCP" else "UDP"
        for (line in ovpnText.lines()) {
            val t = line.trim()
            if (t.startsWith("#") || t.startsWith(";")) continue
            val parts = t.split(Regex("\\s+"))
            when (parts.firstOrNull()?.lowercase()) {
                "port" -> parts.getOrNull(1)?.toIntOrNull()?.let { globalPort = it }
                "proto" -> parts.getOrNull(1)?.let {
                    globalProto = if (it.contains("tcp", ignoreCase = true)) "TCP" else "UDP"
                }
                "remote" -> {
                    val host = parts.getOrNull(1)?.trim().orEmpty()
                    if (host.isNotBlank()) {
                        val pt = parts.getOrNull(2)?.toIntOrNull() ?: globalPort
                        val pr = parts.getOrNull(3)?.let {
                            if (it.contains("tcp", ignoreCase = true)) "TCP" else "UDP"
                        } ?: globalProto
                        remotes.add(Triple(host, pt, pr))
                    }
                }
            }
        }
        if (remotes.isEmpty() && fallbackHost.isNotBlank() && fallbackHost != "openvpn") {
            remotes.add(Triple(fallbackHost, globalPort, globalProto))
        }
        if (remotes.isEmpty()) return -1L

        var best = -1L
        for ((host, port, proto) in remotes.take(3)) {
            val ms = probeEndpoint(host, port, proto)
            if (ms > 0 && (best < 0 || ms < best)) {
                best = ms
            }
        }
        return best
    }

    private fun probeEndpoint(host: String, port: Int, proto: String): Long {
        val addr = try {
            java.net.InetAddress.getByName(host)
        } catch (_: Exception) {
            return -1L
        }
        if (proto == "TCP") {
            return try {
                val start = android.os.SystemClock.elapsedRealtime()
                java.net.Socket().use { sock ->
                    sock.connect(java.net.InetSocketAddress(addr, port), 2500)
                }
                (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            } catch (_: Exception) {
                -1L
            }
        }
        // UDP: Send OpenVPN P_CONTROL_HARD_RESET_CLIENT_V2 (0x38 + 8B sessionId + 0x00000000 + 0x00)
        val udpMs = try {
            val pkt = ByteArray(14)
            pkt[0] = 0x38.toByte()
            val sid = ByteArray(8)
            java.security.SecureRandom().nextBytes(sid)
            System.arraycopy(sid, 0, pkt, 1, 8)
            java.net.DatagramSocket().use { ds ->
                ds.soTimeout = 1800
                val start = android.os.SystemClock.elapsedRealtime()
                ds.send(java.net.DatagramPacket(pkt, pkt.size, addr, port))
                val buf = ByteArray(128)
                ds.receive(java.net.DatagramPacket(buf, buf.size))
                (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            }
        } catch (_: Exception) {
            -1L
        }
        if (udpMs > 0) return udpMs

        // Fallback for tls-auth/tls-crypt UDP servers that drop unauthenticated packets:
        val tcpFallback = try {
            val start = android.os.SystemClock.elapsedRealtime()
            java.net.Socket().use { sock ->
                sock.connect(java.net.InetSocketAddress(addr, port), 1200)
            }
            (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
        } catch (_: Exception) {
            -1L
        }
        if (tcpFallback > 0) return tcpFallback

        return try {
            val start = android.os.SystemClock.elapsedRealtime()
            if (addr.isReachable(1200)) {
                (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            } else -1L
        } catch (_: Exception) {
            -1L
        }
    }
}
