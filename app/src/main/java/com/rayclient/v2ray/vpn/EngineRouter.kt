package com.rayclient.v2ray.vpn

import com.rayclient.v2ray.model.EngineMode
import com.rayclient.v2ray.model.V2RayConfig

enum class ResolvedEngine(val coreName: String) {
    XRAY("Xray Core"),
    SINGBOX("sing-box Core"),
    WIREGUARD("WireGuard Core"),
    OPENVPN("OpenVPN Core"),
    NPV("NPV Tunnel Core"),
    TELEGRAM("Telegram Proxy")
}

sealed class EngineResolution {
    data class Ready(
        val engine: ResolvedEngine,
        val protocolLabel: String
    ) : EngineResolution()

    data class Incompatible(
        val reason: String,
        val protocolLabel: String
    ) : EngineResolution()
}

object EngineRouter {

    fun protocolDisplayName(config: V2RayConfig): String {
        return when {
            config.protocol.equals("AWG", ignoreCase = true) -> "AmneziaWG"
            config.protocol.equals("WIREGUARD", ignoreCase = true) -> "WireGuard"
            config.protocol.equals("OPENVPN", ignoreCase = true) -> "OpenVPN"
            config.protocol.equals("HYSTERIA2", ignoreCase = true) -> "Hysteria2"
            config.protocol.equals("WEBPROXY", ignoreCase = true) -> "WebProxy"
            config.protocol.equals("MTPROTO", ignoreCase = true) -> "MTProto"
            config.protocol.equals("SOCKS5", ignoreCase = true) -> "SOCKS5"
            config.containerType.equals("NPV", ignoreCase = true) -> "NPV (${config.protocol})"
            else -> config.protocol
        }
    }

    fun resolve(config: V2RayConfig, mode: EngineMode): EngineResolution {
        val protoLabel = protocolDisplayName(config)
        val isTgProxy = TelegramProxyHelper.isTelegramProxy(config)
        val isTgCapable = TelegramProxyHelper.isTelegramCapable(config)
        val isWg = WireGuardManager.isWireGuardProtocol(config.protocol)
        val isOvpn = config.protocol.equals("OPENVPN", ignoreCase = true)
        val isNpv = config.containerType.equals("NPV", ignoreCase = true)
        val isSingBoxNative = SingBoxConfigBuilder.isSingBoxNativeProtocol(config.protocol)
        val hasXrayPayload = config.xrayJson.isNotBlank() && config.xrayJson.trim() != "{}"

        if (mode == EngineMode.AUTO) {
            return when {
                isTgProxy -> EngineResolution.Ready(ResolvedEngine.TELEGRAM, protoLabel)
                isWg -> EngineResolution.Ready(ResolvedEngine.WIREGUARD, protoLabel)
                isOvpn -> EngineResolution.Ready(ResolvedEngine.OPENVPN, protoLabel)
                isNpv -> EngineResolution.Ready(ResolvedEngine.NPV, protoLabel)
                isSingBoxNative -> EngineResolution.Ready(ResolvedEngine.SINGBOX, protoLabel)
                hasXrayPayload -> EngineResolution.Ready(ResolvedEngine.XRAY, protoLabel)
                else -> EngineResolution.Incompatible(
                    reason = "Unsupported or invalid config format (${config.protocol})",
                    protocolLabel = protoLabel
                )
            }
        }

        // Strict manual engine isolation — never silently falls back to another engine
        return when (mode) {
            EngineMode.XRAY -> when {
                isTgProxy || isWg || isOvpn || isSingBoxNative || !hasXrayPayload ->
                    EngineResolution.Incompatible(
                        reason = "Engine locked to Xray Core. $protoLabel is incompatible with Xray.",
                        protocolLabel = protoLabel
                    )
                else -> EngineResolution.Ready(ResolvedEngine.XRAY, protoLabel)
            }
            EngineMode.SINGBOX -> when {
                isTgProxy || isWg || isOvpn ->
                    EngineResolution.Incompatible(
                        reason = "Engine locked to sing-box Core. $protoLabel is incompatible with sing-box.",
                        protocolLabel = protoLabel
                    )
                else -> EngineResolution.Ready(ResolvedEngine.SINGBOX, protoLabel)
            }
            EngineMode.WIREGUARD -> when {
                !isWg -> EngineResolution.Incompatible(
                    reason = "Engine locked to WireGuard Core. $protoLabel is not a WireGuard/AmneziaWG config.",
                    protocolLabel = protoLabel
                )
                else -> EngineResolution.Ready(ResolvedEngine.WIREGUARD, protoLabel)
            }
            EngineMode.OPENVPN -> when {
                !isOvpn -> EngineResolution.Incompatible(
                    reason = "Engine locked to OpenVPN Core. $protoLabel is not an OpenVPN config.",
                    protocolLabel = protoLabel
                )
                else -> EngineResolution.Ready(ResolvedEngine.OPENVPN, protoLabel)
            }
            EngineMode.NPV -> when {
                !isNpv -> EngineResolution.Incompatible(
                    reason = "Engine locked to NPV Tunnel Core. $protoLabel is not an NPV config.",
                    protocolLabel = protoLabel
                )
                else -> EngineResolution.Ready(ResolvedEngine.NPV, protoLabel)
            }
            EngineMode.TELEGRAM -> when {
                !isTgCapable -> EngineResolution.Incompatible(
                    reason = "Engine locked to Telegram Proxy. $protoLabel cannot open in Telegram.",
                    protocolLabel = protoLabel
                )
                else -> EngineResolution.Ready(ResolvedEngine.TELEGRAM, protoLabel)
            }
            EngineMode.AUTO -> EngineResolution.Ready(ResolvedEngine.XRAY, protoLabel)
        }
    }
}
