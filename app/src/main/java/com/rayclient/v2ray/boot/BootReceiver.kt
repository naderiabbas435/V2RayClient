package com.rayclient.v2ray.boot

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.data.ConfigRepository
import com.rayclient.v2ray.vpn.EngineResolution
import com.rayclient.v2ray.vpn.EngineRouter
import com.rayclient.v2ray.vpn.NuvixTileService
import com.rayclient.v2ray.vpn.OpenVpnManager
import com.rayclient.v2ray.vpn.ResolvedEngine
import com.rayclient.v2ray.vpn.SingBoxConfigBuilder
import com.rayclient.v2ray.vpn.V2RayVpnService
import com.rayclient.v2ray.vpn.WireGuardManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED) return

        val appCtx = context.applicationContext
        AutoBootManager.init(appCtx)
        val cfg = AutoBootManager.state.value
        if (!cfg.enabled) return

        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        scope.launch {
            try {
                // 1. Verify VPN permission was previously granted by user
                if (!AutoBootManager.hasVpnPermission(appCtx)) {
                    val msg = "VPN permission required — open Nuvix VPN once to grant access."
                    AutoBootManager.update { it.copy(lastBootStatus = msg) }
                    AutoBootManager.postBootNotification(appCtx, "Auto Connect on Boot Paused", msg)
                    return@launch
                }

                // 2. Locate target config (last used or explicitly selected)
                val repo = ConfigRepository(appCtx)
                val configs = repo.loadConfigs()
                val targetCfg = if (cfg.useLastConfig) {
                    configs.find { it.id == repo.getSelectedId() } ?: configs.firstOrNull()
                } else {
                    configs.find { it.id == cfg.selectedConfigId }
                        ?: configs.find { it.id == repo.getSelectedId() }
                }

                if (targetCfg == null) {
                    val msg = "No valid server configuration found for Auto Connect."
                    AutoBootManager.update { it.copy(lastBootStatus = msg) }
                    AutoBootManager.postBootNotification(appCtx, "Auto Connect on Boot Skipped", msg)
                    return@launch
                }

                // 3. Optionally wait for network with bounded attempts
                val maxAttempts = if (cfg.retryOnFailure) 3 else 1
                var connectedAttemptStarted = false
                for (attempt in 1..maxAttempts) {
                    if (cfg.waitForNetwork && !AutoBootManager.hasNetwork(appCtx)) {
                        AutoBootManager.update {
                            it.copy(lastBootStatus = "Waiting for network (attempt $attempt/$maxAttempts)…")
                        }
                        if (attempt < maxAttempts) {
                            delay(cfg.retryIntervalSec.coerceIn(15, 120) * 1000L)
                            continue
                        } else {
                            val msg = "No internet connection available after boot."
                            AutoBootManager.update { it.copy(lastBootStatus = msg) }
                            AutoBootManager.postBootNotification(appCtx, "Auto Connect on Boot Waiting", msg)
                            return@launch
                        }
                    }

                    // 4. Resolve engine & start using existing Nuvix engines
                    val resolution = EngineRouter.resolve(targetCfg, repo.getEngineMode())
                    if (resolution !is EngineResolution.Ready) {
                        val reason = (resolution as? EngineResolution.Incompatible)?.reason ?: "Engine incompatible"
                        AutoBootManager.update { it.copy(lastBootStatus = "Failed: $reason") }
                        AutoBootManager.postBootNotification(appCtx, "Auto Connect on Boot Failed", reason)
                        return@launch
                    }

                    val engine = resolution.engine
                    if (engine == ResolvedEngine.TELEGRAM) {
                        val msg = "Telegram Proxy cannot auto-connect as a VPN."
                        AutoBootManager.update { it.copy(lastBootStatus = msg) }
                        AutoBootManager.postBootNotification(appCtx, "Auto Connect on Boot Skipped", msg)
                        return@launch
                    }

                    val started = runCatching {
                        when (engine) {
                            ResolvedEngine.WIREGUARD -> {
                                WireGuardManager.start(appCtx, targetCfg)
                                true
                            }
                            ResolvedEngine.OPENVPN -> {
                                val (u, p) = repo.getOpenVpnCreds(targetCfg.id)
                                OpenVpnManager.start(appCtx, targetCfg.remark, targetCfg.xrayJson, u, p)
                                true
                            }
                            ResolvedEngine.XRAY, ResolvedEngine.SINGBOX, ResolvedEngine.NPV -> {
                                val useSingBox = engine == ResolvedEngine.SINGBOX ||
                                    (engine == ResolvedEngine.NPV && SingBoxConfigBuilder.isSingBoxNativeProtocol(targetCfg.protocol))
                                val payload = if (useSingBox) SingBoxConfigBuilder.build(targetCfg) else targetCfg.xrayJson
                                val serviceIntent = Intent(appCtx, V2RayVpnService::class.java).apply {
                                    this.action = V2RayVpnService.ACTION_CONNECT
                                    putExtra(V2RayVpnService.EXTRA_XRAY_JSON, payload)
                                    putExtra(V2RayVpnService.EXTRA_REMARK, targetCfg.remark)
                                    putExtra(V2RayVpnService.EXTRA_ENGINE, if (useSingBox) "singbox" else "xray")
                                }
                                ContextCompat.startForegroundService(appCtx, serviceIntent)
                                true
                            }
                            ResolvedEngine.TELEGRAM -> false
                        }
                    }.getOrElse { err ->
                        AutoBootManager.update {
                            it.copy(lastBootStatus = "Boot start error (attempt $attempt): ${err.message ?: "unknown"}")
                        }
                        false
                    }

                    if (started) {
                        connectedAttemptStarted = true
                        NuvixTileService.requestTileUpdate(appCtx)
                        val msg = "Started ${targetCfg.remark} (${engine.coreName}) after boot"
                        AutoBootManager.update { it.copy(lastBootStatus = msg) }
                        AutoBootManager.postBootNotification(appCtx, "Auto Connect on Boot", msg)
                        break
                    } else if (attempt < maxAttempts) {
                        delay(cfg.retryIntervalSec.coerceIn(15, 120) * 1000L)
                    }
                }

                if (!connectedAttemptStarted) {
                    val msg = "Could not start VPN after $maxAttempts attempt(s). Open Nuvix VPN to check."
                    AutoBootManager.update { it.copy(lastBootStatus = msg) }
                    AutoBootManager.postBootNotification(appCtx, "Auto Connect on Boot Failed", msg)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
