package com.rayclient.v2ray.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import ai.bongotech.bongovpn.BongoVpn
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.vpn.V2RayVpnService
import com.rayclient.v2ray.vpn.VpnState
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import libv2ray.Libv2ray
import java.net.InetSocketAddress
import java.net.Socket

enum class EngineKind {
    XRAY,
    WIREGUARD,
    OPENVPN,
    SOCKS5,
    MTPROTO,
    NPV,
    ROCKETVPN
}

object ProtocolDetector {
    fun engineFor(config: V2RayConfig): EngineKind {
        return when (config.protocol.uppercase()) {
            "WG" -> EngineKind.WIREGUARD
            "OVPN" -> EngineKind.OPENVPN
            "SOCKS5" -> EngineKind.SOCKS5
            "MTPROTO" -> EngineKind.MTPROTO
            "NPVT", "NPVS" -> EngineKind.NPV
            "ROCKET" -> EngineKind.ROCKETVPN
            else -> EngineKind.XRAY
        }
    }
}

class CoreManager(
    private val context: Context,
    private val bongoVpn: BongoVpn
) {
    var activeEngine: EngineKind = EngineKind.XRAY
        private set

    suspend fun stopActiveEngine() {
        when (activeEngine) {
            EngineKind.OPENVPN -> {
                runCatching { bongoVpn.stopVpn() }
                V2RayVpnService.setExternalState(VpnState.DISCONNECTED, "Disconnected")
                delay(550)
            }
            EngineKind.MTPROTO -> {
                V2RayVpnService.setExternalState(VpnState.DISCONNECTED, "Disconnected")
            }
            else -> {
                if (V2RayVpnService.vpnState.value == VpnState.CONNECTED ||
                    V2RayVpnService.vpnState.value == VpnState.CONNECTING
                ) {
                    context.startService(Intent(context, V2RayVpnService::class.java).apply {
                        action = V2RayVpnService.ACTION_DISCONNECT
                    })
                    var waited = 0
                    while (V2RayVpnService.vpnState.value != VpnState.DISCONNECTED && waited < 1500) {
                        delay(100)
                        waited += 100
                    }
                }
            }
        }
    }

    suspend fun connect(
        config: V2RayConfig,
        onNeedVpnPermission: (Intent) -> Unit,
        onMessage: (String) -> Unit
    ) {
        val targetEngine = ProtocolDetector.engineFor(config)

        if (targetEngine == EngineKind.MTPROTO) {
            activeEngine = EngineKind.MTPROTO
            val tgUri = Uri.parse(config.rawUri)
            val intent = Intent(Intent.ACTION_VIEW, tgUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (started) {
                V2RayVpnService.setExternalState(VpnState.CONNECTED, "Opened in Telegram (MTProto)", config.remark)
                onMessage("Opening MTProto proxy in Telegram...")
            } else {
                V2RayVpnService.setExternalState(VpnState.ERROR, "Telegram app not found for MTProto link", config.remark)
                onMessage("Telegram is not installed to open tg://proxy link")
            }
            return
        }

        // Stop previous tunnel cleanly if switching engines or profiles
        if (V2RayVpnService.vpnState.value == VpnState.CONNECTED ||
            V2RayVpnService.vpnState.value == VpnState.CONNECTING
        ) {
            stopActiveEngine()
        }

        if (targetEngine == EngineKind.OPENVPN) {
            activeEngine = EngineKind.OPENVPN
            V2RayVpnService.clearOvpnLogs()
            V2RayVpnService.appendOvpnLog("CoreManager -> OpenVPN Engine (${config.address}:${config.port} ${config.transport})")
            V2RayVpnService.setExternalState(VpnState.CONNECTING, "Starting OpenVPN...", config.remark)
            try {
                bongoVpn.attachFromString(config.rawUri, config.ovpnUsername, config.ovpnPassword)
                val prep = android.net.VpnService.prepare(context)
                if (prep == null || bongoVpn.hasVpnPermission()) {
                    V2RayVpnService.appendOvpnLog("OpenVPN permission OK, starting tunnel...")
                    bongoVpn.startVpn()
                } else {
                    V2RayVpnService.appendOvpnLog("Requesting Android VPN permission...")
                    onNeedVpnPermission(prep)
                }
            } catch (e: Exception) {
                val msg = e.message ?: "OpenVPN start failed"
                V2RayVpnService.appendOvpnLog("EXCEPTION: $msg")
                V2RayVpnService.setExternalState(VpnState.ERROR, msg)
            }
            return
        }

        // Xray, WireGuard, SOCKS5, NPVT/NPVS, RocketVPN -> Xray + hev-socks5-tunnel engine
        if (config.xrayJson.isBlank()) {
            onMessage("${config.protocol} config has no valid tunnel payload")
            return
        }
        activeEngine = targetEngine
        val intent = Intent(context, V2RayVpnService::class.java).apply {
            action = V2RayVpnService.ACTION_CONNECT
            putExtra(V2RayVpnService.EXTRA_XRAY_JSON, config.xrayJson)
            putExtra(V2RayVpnService.EXTRA_REMARK, config.remark)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    suspend fun ping(config: V2RayConfig): Long? {
        return when (ProtocolDetector.engineFor(config)) {
            EngineKind.MTPROTO -> {
                withTimeoutOrNull(3000L) {
                    try {
                        val start = System.currentTimeMillis()
                        Socket().use { s ->
                            s.connect(InetSocketAddress(config.address, config.port), 2500)
                        }
                        (System.currentTimeMillis() - start).coerceAtLeast(1L)
                    } catch (_: Exception) {
                        -1L
                    }
                } ?: -1L
            }
            EngineKind.OPENVPN -> {
                if (config.transport.contains("TCP", true)) {
                    withTimeoutOrNull(3000L) {
                        try {
                            val start = System.currentTimeMillis()
                            Socket().use { s ->
                                s.connect(InetSocketAddress(config.address, config.port), 2500)
                            }
                            (System.currentTimeMillis() - start).coerceAtLeast(1L)
                        } catch (_: Exception) {
                            -1L
                        }
                    } ?: -1L
                } else {
                    null
                }
            }
            else -> {
                if (config.xrayJson.isBlank()) return null
                withTimeoutOrNull(3000L) {
                    try {
                        Libv2ray.measureOutboundDelay(config.xrayJson, "https://www.gstatic.com/generate_204")
                    } catch (_: Exception) {
                        -1L
                    }
                } ?: -1L
            }
        }
    }
}
