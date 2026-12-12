package com.rayclient.v2ray.vpn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.rayclient.v2ray.model.V2RayConfig
import de.blinkt.openvpn.VpnProfile
import de.blinkt.openvpn.core.ConfigParser
import de.blinkt.openvpn.core.ConnectionStatus
import de.blinkt.openvpn.core.IOpenVPNServiceInternal
import de.blinkt.openvpn.core.OpenVPNService
import de.blinkt.openvpn.core.ProfileManager
import de.blinkt.openvpn.core.VPNLaunchHelper
import de.blinkt.openvpn.core.VpnStatus
import java.io.StringReader

object OpenVpnManager {

    private var listenersRegistered = false
    private var appContext: Context? = null
    private var lastTxBytes = 0L
    private var lastRxBytes = 0L
    private var currentRemark = "OpenVPN Server"

    private val stateListener = VpnStatus.StateListener { _, logMessage, _, level, _ ->
        val ctx = appContext ?: return@StateListener
        if (V2RayVpnService.activeEngine.value != "OPENVPN") return@StateListener

        when (level) {
            ConnectionStatus.LEVEL_CONNECTED -> {
                val now = if (V2RayVpnService.connectedSinceMs.value > 0L) {
                    V2RayVpnService.connectedSinceMs.value
                } else {
                    System.currentTimeMillis()
                }
                V2RayVpnService.updateExternalState(
                    context = ctx,
                    state = VpnState.CONNECTED,
                    message = "Connected to $currentRemark (OpenVPN)",
                    serverName = currentRemark,
                    connectedSince = now
                )
                V2RayVpnService.updateExternalQuality(ConnectionQuality.GOOD, null)
            }
            ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED,
            ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET,
            ConnectionStatus.LEVEL_START,
            ConnectionStatus.LEVEL_WAITING_FOR_USER_INPUT -> {
                V2RayVpnService.updateExternalState(
                    context = ctx,
                    state = VpnState.CONNECTING,
                    message = logMessage?.ifBlank { "Connecting OpenVPN..." } ?: "Connecting OpenVPN...",
                    serverName = currentRemark,
                    connectedSince = 0L
                )
            }
            ConnectionStatus.LEVEL_AUTH_FAILED -> {
                V2RayVpnService.updateExternalState(
                    context = ctx,
                    state = VpnState.ERROR,
                    message = "OpenVPN authentication failed",
                    serverName = currentRemark,
                    connectedSince = 0L
                )
            }
            ConnectionStatus.LEVEL_NOTCONNECTED,
            ConnectionStatus.LEVEL_NONETWORK -> {
                if (V2RayVpnService.vpnState.value != VpnState.ERROR) {
                    V2RayVpnService.updateExternalState(
                        context = ctx,
                        state = VpnState.DISCONNECTED,
                        message = "Disconnected",
                        serverName = currentRemark,
                        connectedSince = 0L
                    )
                }
                V2RayVpnService.updateExternalTraffic(TrafficStats())
                V2RayVpnService.updateExternalQuality(ConnectionQuality.IDLE, null)
            }
            else -> {}
        }
    }

    private val byteCountListener = VpnStatus.ByteCountListener { inBytes, outBytes, diffInBytes, diffOutBytes ->
        if (V2RayVpnService.activeEngine.value != "OPENVPN") return@ByteCountListener
        lastRxBytes = inBytes
        lastTxBytes = outBytes
        V2RayVpnService.updateExternalTraffic(
            TrafficStats(
                txBytes = outBytes,
                rxBytes = inBytes,
                txSpeedBps = diffOutBytes.coerceAtLeast(0L),
                rxSpeedBps = diffInBytes.coerceAtLeast(0L)
            )
        )
    }

    @Synchronized
    private fun ensureListeners(context: Context) {
        appContext = context.applicationContext
        if (!listenersRegistered) {
            VpnStatus.addStateListener(stateListener)
            VpnStatus.addByteCountListener(byteCountListener)
            listenersRegistered = true
        }
    }

    fun start(context: Context, config: V2RayConfig) {
        ensureListeners(context)
        val ovpnText = config.ovpnConfig.ifBlank { config.rawUri }
        if (ovpnText.isBlank()) {
            V2RayVpnService.updateExternalState(
                context = context,
                state = VpnState.ERROR,
                message = "OpenVPN configuration is empty",
                serverName = config.remark,
                connectedSince = 0L
            )
            return
        }

        currentRemark = config.remark
        lastTxBytes = 0L
        lastRxBytes = 0L
        V2RayVpnService.setActiveEngine("OPENVPN")
        V2RayVpnService.updateExternalState(
            context = context,
            state = VpnState.CONNECTING,
            message = "Starting OpenVPN engine...",
            serverName = config.remark,
            connectedSince = 0L
        )
        V2RayVpnService.updateExternalQuality(ConnectionQuality.IDLE, null)

        try {
            val cp = ConfigParser()
            cp.parseConfig(StringReader(ovpnText))
            val profile: VpnProfile = cp.convertProfile()
            profile.mName = config.remark
            profile.mProfileCreator = context.packageName
            if (config.ovpnUsername.isNotBlank()) {
                profile.mUsername = config.ovpnUsername
            }
            if (config.ovpnPassword.isNotBlank()) {
                profile.mPassword = config.ovpnPassword
            }
            if (profile.mAllowedAppsVpn == null) {
                profile.mAllowedAppsVpn = HashSet()
            }
            setTemporaryProfileCompat(context, profile)
            VPNLaunchHelper.startOpenVpn(profile, context)
        } catch (e: Exception) {
            V2RayVpnService.updateExternalState(
                context = context,
                state = VpnState.ERROR,
                message = e.message ?: "Failed to start OpenVPN",
                serverName = config.remark,
                connectedSince = 0L
            )
        }
    }

    private fun setTemporaryProfileCompat(context: Context, profile: VpnProfile) {
        try {
            val methodTwoArgs = ProfileManager::class.java.methods.firstOrNull {
                it.name == "setTemporaryProfile" && it.parameterTypes.size == 2
            }
            if (methodTwoArgs != null) {
                methodTwoArgs.invoke(null, context, profile)
                return
            }
            val methodOneArg = ProfileManager::class.java.methods.firstOrNull {
                it.name == "setTemporaryProfile" && it.parameterTypes.size == 1
            }
            methodOneArg?.invoke(null, profile)
        } catch (_: Exception) {
        }
    }

    fun stop(context: Context) {
        ensureListeners(context)
        try {
            val intent = Intent(context, OpenVPNService::class.java).apply {
                action = OpenVPNService.START_SERVICE
            }
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    try {
                        val ovpnService = IOpenVPNServiceInternal.Stub.asInterface(service)
                        ovpnService?.stopVPN(false)
                    } catch (_: Exception) {
                    } finally {
                        try {
                            context.applicationContext.unbindService(this)
                        } catch (_: Exception) {
                        }
                    }
                }

                override fun onServiceDisconnected(name: ComponentName?) {}
            }
            context.applicationContext.bindService(intent, conn, Context.BIND_AUTO_CREATE)
        } catch (_: Exception) {
        }

        if (V2RayVpnService.activeEngine.value == "OPENVPN") {
            V2RayVpnService.updateExternalTraffic(TrafficStats())
            V2RayVpnService.updateExternalQuality(ConnectionQuality.IDLE, null)
            V2RayVpnService.updateExternalState(
                context = context,
                state = VpnState.DISCONNECTED,
                message = "Disconnected",
                serverName = currentRemark,
                connectedSince = 0L
            )
        }
    }
}
