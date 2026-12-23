package com.rayclient.v2ray.smartconnect

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.MainActivity
import com.rayclient.v2ray.R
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
 * Uses UsageStatsManager.queryEvents() to detect real foreground app transitions
 * without polling processes or disconnecting on transient system UI overlays.
 */
class SmartAppConnectService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null
    private var pendingDisconnectJob: Job? = null
    private var pendingDisambigJob: Job? = null

    @Volatile private var lastForegroundPkg: String? = null
    @Volatile private var lastUsageStatsPkg: String? = null
    @Volatile private var lastUsageStatsSeenAtMs: Long = 0L
    @Volatile private var screenInteractive: Boolean = true
    private var receiverRegistered: Boolean = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    screenInteractive = false
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    screenInteractive = true
                    // Reset foreground cache on unlock so returning to a selected app triggers cleanly
                    lastForegroundPkg = null
                    lastEventQueryTimeMs = System.currentTimeMillis() - 3000L
                }
            }
        }
    }
    @Volatile private var inSelectedApp: Boolean = false
    @Volatile private var attemptedForCurrentEntry: Boolean = false
    @Volatile private var activeSelectedPackage: String? = null
    @Volatile private var recoveryAttempts: Int = 0
    @Volatile private var lastAutoConnectAttemptMs: Long = 0L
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
        activeInstance = this
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        screenInteractive = pm?.isInteractive ?: true
        registerScreenReceiverIfNeeded()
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
                startForegroundCompat()
                startMonitorLoop()
                pendingExternalPkg?.let { queued ->
                    pendingExternalPkg = null
                    handleExternalForegroundPackage(queued)
                }
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        unregisterScreenReceiverIfNeeded()
        monitorJob?.cancel()
        pendingDisconnectJob?.cancel()
        pendingDisambigJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startForegroundCompat() {
        ensureChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Smart App Connect",
                        NotificationManager.IMPORTANCE_MIN
                    ).apply {
                        description = "Monitors selected apps to automatically manage VPN connection."
                        setShowBadge(false)
                    }
                )
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            3001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val count = SmartAppConnectManager.getSettings(this).selectedPackages.size
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_nuvix)
            .setContentTitle("Smart App Connect")
            .setContentText("Monitoring $count selected ${if (count == 1) "app" else "apps"}")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(pi)
            .build()
    }

    private fun registerScreenReceiverIfNeeded() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            registerReceiver(screenReceiver, filter)
            receiverRegistered = true
        }
    }

    private fun unregisterScreenReceiverIfNeeded() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(screenReceiver) }
        receiverRegistered = false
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
                    lastUsageStatsPkg = fg
                    lastUsageStatsSeenAtMs = System.currentTimeMillis()
                    if (fg != lastForegroundPkg) {
                        lastForegroundPkg = fg
                        handleForegroundChange(fg, cfg, fromUsageStats = true)
                    }
                }
                // Self-healing watchdog: if a SMART_APP VPN drops unexpectedly while the user
                // is still inside a selected app (e.g. after 30-45 min idle/server reset),
                // reconnect cleanly with a 15s cooldown and max 3 attempts per drop episode.
                if (screenInteractive && inSelectedApp && !SmartAppConnectManager.suppressedUntilExit &&
                    SmartAppConnectManager.connectionSource.value == ConnectionSource.SMART_APP
                ) {
                    val curState = combinedVpnState()
                    val nowMs = System.currentTimeMillis()
                    if (curState == VpnState.CONNECTED) {
                        recoveryAttempts = 0
                    } else if ((curState == VpnState.DISCONNECTED || curState == VpnState.ERROR) &&
                        recoveryAttempts < 3 &&
                        (nowMs - lastAutoConnectAttemptMs) >= 15_000L
                    ) {
                        val pkgToRecover = activeSelectedPackage ?: lastForegroundPkg ?: "active-app"
                        recoveryAttempts++
                        lastAutoConnectAttemptMs = nowMs
                        SmartAppConnectManager.appendLog(
                            "VPN dropped while inside $pkgToRecover — auto-recovering ($recoveryAttempts/3)"
                        )
                        autoConnectLastConfig(pkgToRecover)
                    }
                }

                delay(if (screenInteractive) 900L else 3000L)
            }
        }
    }

    private fun queryLatestForegroundPackage(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
        val now = System.currentTimeMillis()
        val begin = (lastEventQueryTimeMs - 1500L).coerceAtLeast(now - 60_000L)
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

    private fun handleForegroundChange(
        fgPackage: String,
        cfg: SmartConnectSettings,
        fromUsageStats: Boolean = true,
        forcedMatch: Boolean? = null
    ) {
        val primarySerial = SmartAppConnectManager.getPrimaryUserSerial(this)
        val isTarget = forcedMatch ?: if (fromUsageStats) {
            // UsageStatsManager reports User 0 (Main) ONLY — never match a Clone-only selection!
            SmartAppConnectManager.isPrimarySelected(cfg.selectedPackages, fgPackage, primarySerial)
        } else {
            SmartAppConnectManager.matchesSelectedPackage(cfg.selectedPackages, fgPackage)
        }
        if (isTarget) {
            // Cancel any pending disconnect if user switched between selected apps or returned quickly
            pendingDisconnectJob?.cancel()
            pendingDisconnectJob = null

            val wasInSelected = inSelectedApp
            inSelectedApp = true
            activeSelectedPackage = fgPackage
            if (!wasInSelected) {
                attemptedForCurrentEntry = false
                recoveryAttempts = 0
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
            lastAutoConnectAttemptMs = System.currentTimeMillis()
            autoConnectLastConfig(fgPackage)
        } else if (inSelectedApp) {
            inSelectedApp = false
            activeSelectedPackage = null
            attemptedForCurrentEntry = false
            recoveryAttempts = 0
            SmartAppConnectManager.suppressedUntilExit = false

            // Only auto-disconnect if VPN was started by Smart App Connect (never kill manual VPN!)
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    fun handleExternalForegroundPackage(fg: String) {
        if (fg.isBlank() || fg == packageName || fg in ignoredPackages) return
        val cfg = SmartAppConnectManager.getSettings(this)
        if (!cfg.enabled) return

        val primarySerial = SmartAppConnectManager.getPrimaryUserSerial(this)
        val mainSelected = SmartAppConnectManager.isPrimarySelected(cfg.selectedPackages, fg, primarySerial)
        val cloneSelected = SmartAppConnectManager.isCloneSelected(cfg.selectedPackages, fg, primarySerial)

        // If BOTH or NEITHER profile is selected for this package, handle immediately with zero delay
        if (mainSelected == cloneSelected) {
            pendingDisambigJob?.cancel()
            val resolvedKey = if (mainSelected) "both:$fg" else "none:$fg"
            if (resolvedKey != lastForegroundPkg) {
                lastForegroundPkg = resolvedKey
                handleForegroundChange(fg, cfg, fromUsageStats = false, forcedMatch = mainSelected)
            }
            return
        }

        // Only ONE profile (Main OR Clone) is selected!
        // Cancel any previous in-flight check to prevent races during rapid app switching.
        pendingDisambigJob?.cancel()
        pendingDisambigJob = scope.launch {
            delay(350L)
            val now = System.currentTimeMillis()
            val seenInUser0 = hasRecentUser0Resume(fg, windowMs = 4000L) ||
                (lastUsageStatsPkg == fg && (now - lastUsageStatsSeenAtMs) < 4000L)
            val isTarget = when {
                mainSelected && !cloneSelected -> seenInUser0
                cloneSelected && !mainSelected -> !seenInUser0
                else -> false
            }
            SmartAppConnectManager.appendLog(
                "Detect $fg: mainSel=$mainSelected cloneSel=$cloneSelected u0=$seenInUser0 -> ${if (isTarget) "MATCH" else "IGNORE"}"
            )
            val tag = if (seenInUser0) "u0:$fg" else "clone:$fg"
            if (tag != lastForegroundPkg) {
                lastForegroundPkg = tag
                handleForegroundChange(fg, cfg, fromUsageStats = false, forcedMatch = isTarget)
            }
        }
    }

    private fun hasRecentUser0Resume(pkg: String, windowMs: Long): Boolean {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return false
        val now = System.currentTimeMillis()
        // 1) Check UsageEvents in User 0
        val events = runCatching { usm.queryEvents(now - windowMs, now + 500L) }.getOrNull()
        if (events != null) {
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val isFg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    event.eventType == UsageEvents.Event.ACTIVITY_RESUMED
                } else {
                    @Suppress("DEPRECATION")
                    event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
                }
                if (isFg && event.packageName == pkg) {
                    return true
                }
            }
        }
        // 2) Fallback: check UsageStats.lastTimeUsed (updates synchronously on some OEM ROMs like MIUI/HyperOS)
        val statsList = runCatching {
            usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, now - 60_000L, now + 500L)
        }.getOrNull()
        if (!statsList.isNullOrEmpty()) {
            val recent = statsList.any { it.packageName == pkg && it.lastTimeUsed >= (now - windowMs) }
            if (recent) return true
        }
        return false
    }

    companion object {
        const val ACTION_START = "com.rayclient.v2ray.SMART_CONNECT_START"
        const val ACTION_STOP = "com.rayclient.v2ray.SMART_CONNECT_STOP"
        private const val CHANNEL_ID = "nuvix_smart_connect_channel"
        private const val NOTIFICATION_ID = 4201

        @Volatile
        private var activeInstance: SmartAppConnectService? = null

        @Volatile
        private var pendingExternalPkg: String? = null

        fun notifyForegroundPackage(context: Context, pkg: String) {
            val svc = activeInstance
            if (svc != null) {
                svc.handleExternalForegroundPackage(pkg)
            } else if (SmartAppConnectManager.getSettings(context).enabled) {
                pendingExternalPkg = pkg
                SmartAppConnectManager.startMonitorService(context)
            }
        }
    }
}
