package com.rayclient.v2ray.smartconnect

import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.data.ConfigRepository
import com.rayclient.v2ray.vpn.EngineResolution
import com.rayclient.v2ray.vpn.EngineRouter
import com.rayclient.v2ray.vpn.NuvixTileService
import com.rayclient.v2ray.vpn.OpenVpnManager
import com.rayclient.v2ray.vpn.ResolvedEngine
import com.rayclient.v2ray.vpn.SingBoxConfigBuilder
import com.rayclient.v2ray.vpn.V2RayVpnService
import com.rayclient.v2ray.vpn.VpnState
import com.rayclient.v2ray.vpn.WireGuardManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Lightweight background monitor service for Smart App Connect.
 * Runs WITHOUT startForeground() so NO permanent "Monitoring X apps" notification
 * appears in the Notification Bar, while VPN notifications remain 100% intact.
 * Uses UsageStatsManager.queryEvents() with profile-aware package matching.
 */
class SmartAppConnectService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var pendingDisconnectJob: Job? = null

    @Volatile private var lastForegroundPkg: String? = null
    @Volatile private var inSelectedApp: Boolean = false
    @Volatile private var attemptedForCurrentEntry: Boolean = false
    @Volatile private var lastEventQueryTimeMs: Long = 0L

    private val ignoredPackages = setOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod.latin",
        "com.samsung.android.honeyboard",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Ensure any lingering legacy monitoring notification/channel is cleared immediately
        SmartAppConnectManager.removeLegacyMonitoringChannel(this)

        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoringAndSelf()
                return START_NOT_STICKY
            }
            else -> {
                SmartAppConnectManager.init(this)
                if (!SmartAppConnectManager.getSettings(this).enabled) {
                    stopMonitoringAndSelf()
                    return START_NOT_STICKY
                }
                startMonitorLoop()
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        pendingDisconnectJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startMonitorLoop() {
        if (monitorJob?.isActive == true) return
        lastEventQueryTimeMs = System.currentTimeMillis() - 3000L
        monitorJob = scope.launch {
            while (isActive) {
                val cfg = SmartAppConnectManager.getSettings(this@SmartAppConnectService)
                if (!cfg.enabled) {
                    stopMonitoringAndSelf()
                    break
                }
                if (!SmartAppConnectManager.hasUsageAccessPermission(this@SmartAppConnectService)) {
                    delay(3000L)
                    continue
                }

                val fg = queryLatestForegroundPackage()
                if (fg != null && fg != packageName && fg !in ignoredPackages) {
                    if (fg != lastForegroundPkg) {
                        lastForegroundPkg = fg
                        handleForegroundChange(fg, cfg)
                    }
                }
                delay(1500L)
            }
        }
    }

    private fun queryLatestForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val begin = (lastEventQueryTimeMs - 1000L).coerceAtLeast(now - 60_000L)
        val events = runCatching { usm.queryEvents(begin, now) }.getOrNull() ?: return null
        val event = UsageEvents.Event()
        var latestPkg: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val isFg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
            } else {
                @Suppress("DEPRECATION")
                event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            }
            if (isFg && !event.packageName.isNullOrBlank()) {
                latestPkg = event.packageName
            }
        }
        lastEventQueryTimeMs = now
        return latestPkg
    }

    private fun handleForegroundChange(fgPackage: String, cfg: SmartConnectSettings) {
        val isTarget = SmartAppConnectManager.matchesSelectedPackage(cfg.selectedPackages, fgPackage)
        if (isTarget) {
            pendingDisconnectJob?.cancel()
            pendingDisconnectJob = null

            val wasInSelected = inSelectedApp
            inSelectedApp = true
            if (!wasInSelected) {
                attemptedForCurrentEntry = false
            }

            val state = combinedVpnState()
            if (state == VpnState.CONNECTED || state == VpnState.CONNECTING) {
                return
            }
            if (SmartAppConnectManager.suppressedUntilExit) {
                return
            }
            if (attemptedForCurrentEntry) {
                return
            }
            attemptedForCurrentEntry = true
            autoConnectLastConfig(fgPackage)
        } else if (inSelectedApp) {
            inSelectedApp = false
            attemptedForCurrentEntry = false
            SmartAppConnectManager.suppressedUntilExit = false

            if (SmartAppConnectManager.connectionSource.value != ConnectionSource.SMART_APP) {
                return
            }
            val delayMs = cfg.disconnectDelaySeconds.coerceIn(0, 60) * 1000L
            pendingDisconnectJob?.cancel()
            pendingDisconnectJob = scope.launch {
                if (delayMs > 0L) delay(delayMs)
                if (!inSelectedApp &&
                    SmartAppConnectManager.connectionSource.value == ConnectionSource.SMART_APP &&
                    SmartAppConnectManager.getSettings(this@SmartAppConnectService).enabled
                ) {
                    SmartAppConnectManager.appendLog("Exited selected apps — disconnecting VPN")
                    disconnectAllEngines()
                    SmartAppConnectManager.markDisconnected()
                }
            }
        }
    }

    private fun combinedVpnState(): VpnState {
        val states = listOf(
            V2RayVpnService.vpnState.value,
            WireGuardManager.vpnState.value,
            OpenVpnManager.vpnState.value
        )
        return when {
            states.any { it == VpnState.CONNECTED } -> VpnState.CONNECTED
            states.any { it == VpnState.CONNECTING } -> VpnState.CONNECTING
            states.any { it == VpnState.DISCONNECTING } -> VpnState.DISCONNECTING
            else -> VpnState.DISCONNECTED
        }
    }

    private fun autoConnectLastConfig(triggerApp: String) {
        val repo = ConfigRepository(applicationContext)
        val configs = repo.loadConfigs()
        val selected = configs.find { it.id == repo.getSelectedId() } ?: configs.firstOrNull()
        if (selected == null) {
            SmartAppConnectManager.recordError("No valid server config selected.")
            return
        }
        if (VpnService.prepare(applicationContext) != null) {
            SmartAppConnectManager.recordError("VPN permission not granted. Open Nuvix VPN once to allow.")
            return
        }
        val resolution = EngineRouter.resolve(selected, repo.getEngineMode())
        if (resolution !is EngineResolution.Ready) {
            val reason = (resolution as? EngineResolution.Incompatible)?.reason ?: "Engine incompatible"
            SmartAppConnectManager.recordError(reason)
            return
        }
        val target = resolution.engine
        if (target == ResolvedEngine.TELEGRAM) {
            SmartAppConnectManager.recordError("Telegram Proxy cannot auto-connect as a VPN.")
            return
        }

        SmartAppConnectManager.appendLog("Detected $triggerApp — starting ${selected.remark} (${target.coreName})")
        SmartAppConnectManager.markSmartConnect(selected.remark)

        when (target) {
            ResolvedEngine.WIREGUARD -> {
                stopOtherEnginesExcept(target)
                scope.launch {
                    runCatching { WireGuardManager.start(applicationContext, selected) }
                        .onFailure { SmartAppConnectManager.recordError(it.message ?: "WireGuard failed") }
                    NuvixTileService.requestTileUpdate(applicationContext)
                }
            }
            ResolvedEngine.OPENVPN -> {
                stopOtherEnginesExcept(target)
                val (u, p) = repo.getOpenVpnCreds(selected.id)
                scope.launch {
                    runCatching { OpenVpnManager.start(applicationContext, selected.remark, selected.xrayJson, u, p) }
                        .onFailure { SmartAppConnectManager.recordError(it.message ?: "OpenVPN failed") }
                    NuvixTileService.requestTileUpdate(applicationContext)
                }
            }
            ResolvedEngine.XRAY, ResolvedEngine.SINGBOX, ResolvedEngine.NPV -> {
                stopOtherEnginesExcept(target)
                val useSingBox = target == ResolvedEngine.SINGBOX ||
                    (target == ResolvedEngine.NPV && SingBoxConfigBuilder.isSingBoxNativeProtocol(selected.protocol))
                val payload = if (useSingBox) {
                    runCatching { SingBoxConfigBuilder.build(selected) }.getOrElse {
                        SmartAppConnectManager.recordError(it.message ?: "sing-box build failed")
                        SmartAppConnectManager.markDisconnected()
                        return
                    }
                } else {
                    selected.xrayJson
                }
                val intent = Intent(applicationContext, V2RayVpnService::class.java).apply {
                    action = V2RayVpnService.ACTION_CONNECT
                    putExtra(V2RayVpnService.EXTRA_XRAY_JSON, payload)
                    putExtra(V2RayVpnService.EXTRA_REMARK, selected.remark)
                    putExtra(V2RayVpnService.EXTRA_ENGINE, if (useSingBox) "singbox" else "xray")
                }
                runCatching {
                    ContextCompat.startForegroundService(applicationContext, intent)
                }.onFailure {
                    SmartAppConnectManager.recordError(it.message ?: "Failed to start VPN service")
                    SmartAppConnectManager.markDisconnected()
                }
            }
            ResolvedEngine.TELEGRAM -> Unit
        }
    }

    private fun stopOtherEnginesExcept(keep: ResolvedEngine?) {
        if (keep != ResolvedEngine.WIREGUARD) {
            runCatching { WireGuardManager.stop(applicationContext) }
        }
        if (keep != ResolvedEngine.OPENVPN) {
            runCatching { OpenVpnManager.stop(applicationContext) }
        }
        if (keep != ResolvedEngine.XRAY && keep != ResolvedEngine.SINGBOX && keep != ResolvedEngine.NPV) {
            runCatching {
                val i = Intent(applicationContext, V2RayVpnService::class.java).apply {
                    action = V2RayVpnService.ACTION_DISCONNECT
                }
                startService(i)
            }
        }
    }

    private fun disconnectAllEngines() {
        stopOtherEnginesExcept(null)
        NuvixTileService.requestTileUpdate(applicationContext)
    }

    private fun stopMonitoringAndSelf() {
        monitorJob?.cancel()
        pendingDisconnectJob?.cancel()
        stopSelf()
    }

    companion object {
        const val ACTION_START = "com.rayclient.v2ray.SMART_CONNECT_START"
        const val ACTION_STOP = "com.rayclient.v2ray.SMART_CONNECT_STOP"
    }
}
