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

    private val stateListener: VpnStatus.StateListener = java.lang.reflect.Proxy.newProxyInstance(
        VpnStatus.StateListener::class.java.classLoader,
        arrayOf(VpnStatus.StateListener::class.java)
    ) { _, method, args ->
        if (method.name == "updateState" && args != null && args.size >= 4) {
            val state = args[0] as? String
            val logmessage = args[1] as? String
            val level = args[3] as? ConnectionStatus
            val msg = logmessage?.takeIf { it.isNotBlank() } ?: state ?: ""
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
            if (line.contains("AUTH_FAILED", ignoreCase = true)) {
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
            VpnStatus.addStateListener(stateListener)
            VpnStatus.addLogListener(logListener)
            VpnStatus.addByteCountListener(byteListener)
            listenersRegistered = true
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

    fun clearAuthRequired() {
        _authRequired.value = false
    }

    fun start(
        context: Context,
        profileName: String,
        ovpnText: String,
        username: String = "",
        password: String = ""
    ): Result<Unit> {
        init(context)
        return try {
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

            if (username.isNotBlank()) vp.mUsername = username
            if (password.isNotBlank()) vp.mPassword = password

            val checkRes = vp.checkProfile(context)
            val checkName = runCatching { context.resources.getResourceEntryName(checkRes) }.getOrDefault("")
            if (checkName != "no_error_found" && checkRes != 0) {
                val errText = context.getString(checkRes)
                logs.add("Profile check: $errText")
                if (errText.contains("user", ignoreCase = true) ||
                    errText.contains("pass", ignoreCase = true) ||
                    errText.contains("auth", ignoreCase = true)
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
    }
}
