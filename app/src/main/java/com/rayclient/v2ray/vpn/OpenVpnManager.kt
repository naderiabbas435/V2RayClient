package com.rayclient.v2ray.vpn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import com.rayclient.v2ray.model.V2RayConfig
import java.io.Reader
import java.io.StringReader
import java.lang.reflect.Proxy

object OpenVpnManager {

    private var listenersRegistered = false
    private var appContext: Context? = null
    private var currentRemark = "OpenVPN Server"

    @Synchronized
    private fun ensureListeners(context: Context) {
        appContext = context.applicationContext
        if (listenersRegistered) return
        try {
            val vpnStatusCls = Class.forName("de.blinkt.openvpn.core.VpnStatus")
            val stateListenerCls = Class.forName("de.blinkt.openvpn.core.VpnStatus\$StateListener")
            val byteListenerCls = Class.forName("de.blinkt.openvpn.core.VpnStatus\$ByteCountListener")

            val stateProxy = Proxy.newProxyInstance(
                stateListenerCls.classLoader,
                arrayOf(stateListenerCls)
            ) { _, method, args ->
                if (method.name == "updateState" && args != null && args.size >= 4) {
                    val logMessage = args[1] as? String
                    val levelName = args[3]?.toString() ?: ""
                    handleStateUpdate(levelName, logMessage)
                }
                null
            }

            val byteProxy = Proxy.newProxyInstance(
                byteListenerCls.classLoader,
                arrayOf(byteListenerCls)
            ) { _, method, args ->
                if (method.name == "updateByteCount" && args != null && args.size >= 4) {
                    val inBytes = (args[0] as? Number)?.toLong() ?: 0L
                    val outBytes = (args[1] as? Number)?.toLong() ?: 0L
                    val diffIn = (args[2] as? Number)?.toLong() ?: 0L
                    val diffOut = (args[3] as? Number)?.toLong() ?: 0L
                    if (V2RayVpnService.activeEngine.value == "OPENVPN") {
                        V2RayVpnService.updateExternalTraffic(
                            TrafficStats(
                                txBytes = outBytes,
                                rxBytes = inBytes,
                                txSpeedBps = diffOut.coerceAtLeast(0L),
                                rxSpeedBps = diffIn.coerceAtLeast(0L)
                            )
                        )
                    }
                }
                null
            }

            vpnStatusCls.getMethod("addStateListener", stateListenerCls).invoke(null, stateProxy)
            vpnStatusCls.getMethod("addByteCountListener", byteListenerCls).invoke(null, byteProxy)
            listenersRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun handleStateUpdate(levelName: String, logMessage: String?) {
        val ctx = appContext ?: return
        if (V2RayVpnService.activeEngine.value != "OPENVPN") return

        when (levelName) {
            "LEVEL_CONNECTED" -> {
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
            "LEVEL_CONNECTING_SERVER_REPLIED",
            "LEVEL_CONNECTING_NO_SERVER_REPLY_YET",
            "LEVEL_START",
            "LEVEL_WAITING_FOR_USER_INPUT" -> {
                V2RayVpnService.updateExternalState(
                    context = ctx,
                    state = VpnState.CONNECTING,
                    message = logMessage?.ifBlank { "Connecting OpenVPN..." } ?: "Connecting OpenVPN...",
                    serverName = currentRemark,
                    connectedSince = 0L
                )
            }
            "LEVEL_AUTH_FAILED" -> {
                V2RayVpnService.updateExternalState(
                    context = ctx,
                    state = VpnState.ERROR,
                    message = "OpenVPN authentication failed",
                    serverName = currentRemark,
                    connectedSince = 0L
                )
            }
            "LEVEL_NOTCONNECTED",
            "LEVEL_NONETWORK" -> {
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
            val parserCls = Class.forName("de.blinkt.openvpn.core.ConfigParser")
            val cp = parserCls.getDeclaredConstructor().newInstance()
            parserCls.getMethod("parseConfig", Reader::class.java).invoke(cp, StringReader(ovpnText))
            val profile = parserCls.getMethod("convertProfile").invoke(cp)
                ?: throw IllegalStateException("Failed to convert OpenVPN profile")

            val profileCls = profile.javaClass
            runCatching { profileCls.getField("mName").set(profile, config.remark) }
            runCatching { profileCls.getField("mProfileCreator").set(profile, context.packageName) }
            if (config.ovpnUsername.isNotBlank()) {
                runCatching { profileCls.getField("mUsername").set(profile, config.ovpnUsername) }
            }
            if (config.ovpnPassword.isNotBlank()) {
                runCatching { profileCls.getField("mPassword").set(profile, config.ovpnPassword) }
            }
            runCatching {
                val allowedField = profileCls.getField("mAllowedAppsVpn")
                if (allowedField.get(profile) == null) {
                    allowedField.set(profile, HashSet<String>())
                }
            }

            // ProfileManager.setTemporaryProfile(context, profile) or (profile)
            val pmCls = Class.forName("de.blinkt.openvpn.core.ProfileManager")
            val setTemp2 = pmCls.methods.firstOrNull { it.name == "setTemporaryProfile" && it.parameterTypes.size == 2 }
            if (setTemp2 != null) {
                setTemp2.invoke(null, context, profile)
            } else {
                val setTemp1 = pmCls.methods.firstOrNull { it.name == "setTemporaryProfile" && it.parameterTypes.size == 1 }
                setTemp1?.invoke(null, profile)
            }

            // VPNLaunchHelper.startOpenVpn(profile, context, ...)
            val helperCls = Class.forName("de.blinkt.openvpn.core.VPNLaunchHelper")
            val start2 = helperCls.methods.firstOrNull { it.name == "startOpenVpn" && it.parameterTypes.size == 2 }
            val start4 = helperCls.methods.firstOrNull { it.name == "startOpenVpn" && it.parameterTypes.size == 4 }
            when {
                start2 != null -> start2.invoke(null, profile, context)
                start4 != null -> start4.invoke(null, profile, context, "NuvixVPN", true)
                else -> throw IllegalStateException("OpenVPN launch helper method not found")
            }
        } catch (e: Exception) {
            val msg = e.cause?.message ?: e.message ?: "Failed to start OpenVPN"
            V2RayVpnService.updateExternalState(
                context = context,
                state = VpnState.ERROR,
                message = msg,
                serverName = config.remark,
                connectedSince = 0L
            )
        }
    }

    fun stop(context: Context) {
        ensureListeners(context)
        try {
            val serviceCls = Class.forName("de.blinkt.openvpn.core.OpenVPNService")
            val startAction = runCatching {
                serviceCls.getField("START_SERVICE").get(null) as? String
            }.getOrNull() ?: "de.blinkt.openvpn.START_SERVICE"

            val intent = Intent(context, serviceCls).apply {
                action = startAction
            }
            val conn = object : ServiceConnection {
                override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                    try {
                        val stubCls = Class.forName("de.blinkt.openvpn.core.IOpenVPNServiceInternal\$Stub")
                        val iface = stubCls.getMethod("asInterface", IBinder::class.java).invoke(null, service)
                        if (iface != null) {
                            iface.javaClass.getMethod("stopVPN", Boolean::class.javaPrimitiveType).invoke(iface, false)
                        }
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
