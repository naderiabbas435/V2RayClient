package com.rayclient.v2ray.monitor

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.RandomAccessFile
import java.util.Calendar

object MonitorRepository {
    private const val PREFS_NAME = "nuvix_monitor_prefs"
    private const val ALERT_CHANNEL_ID = "nuvix_monitor_alerts"
    private const val ALERT_COOLDOWN_MS = 15L * 60_000L

    private const val KEY_HISTORY_ENABLED = "history_enabled"
    private const val KEY_LIVE_CHARTS = "live_charts_enabled"
    private const val KEY_SAMPLE_INTERVAL = "sample_interval_sec"
    private const val KEY_RETENTION_DAYS = "retention_days"
    private const val KEY_ALERTS_ENABLED = "alerts_enabled"
    private const val KEY_RAM_THRESHOLD = "ram_alert_threshold"
    private const val KEY_CPU_THRESHOLD = "cpu_alert_threshold"
    private const val KEY_TEMP_THRESHOLD = "battery_temp_threshold"

    private const val KEY_DAILY_DATE = "daily_date_key"
    private const val KEY_DAILY_RX = "daily_rx_bytes"
    private const val KEY_DAILY_TX = "daily_tx_bytes"
    private const val KEY_DAILY_CONNECTS = "daily_connects"
    private const val KEY_DAILY_DISCONNECTS = "daily_disconnects"
    private const val KEY_DAILY_VPN_SEC = "daily_vpn_sec"
    private const val KEY_HOUR_KEY = "hour_key"
    private const val KEY_HOURLY_RX = "hourly_rx_bytes"
    private const val KEY_HOURLY_TX = "hourly_tx_bytes"

    private var db: MonitorDatabase? = null
    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null

    private val _config = MutableStateFlow(MonitorConfig())
    val config: StateFlow<MonitorConfig> = _config.asStateFlow()

    private val _liveSnapshot = MutableStateFlow(MonitorLiveSnapshot())
    val liveSnapshot: StateFlow<MonitorLiveSnapshot> = _liveSnapshot.asStateFlow()

    private val _historyVersion = MutableStateFlow(0L)
    val historyVersion: StateFlow<Long> = _historyVersion.asStateFlow()

    // Delta tracking
    private var lastProcCpuTotal: Long = -1L
    private var lastProcCpuIdle: Long = -1L
    private var cpuProcStatRestricted: Boolean = false
    private var lastAppCpuMs: Long = -1L
    private var lastAppWallMs: Long = -1L
    private var lastTrafficRx: Long = -1L
    private var lastTrafficTx: Long = -1L
    private var lastTrafficWallMs: Long = -1L
    private var lastInternalSizeBytes: Long = 0L
    private var lastInternalSizeCalcMs: Long = 0L
    private var lastPruneMs: Long = 0L
    private val lastAlertTimes = mutableMapOf<String, Long>()

    // Active VPN session tracking
    private var activeSessionStartMs: Long = 0L
    private var activeSessionConfig: String = ""
    private var activeSessionEngine: String = ""
    private var activeSessionLastRx: Long = 0L
    private var activeSessionLastTx: Long = 0L
    private var activeSessionPingSum: Long = 0L
    private var activeSessionPingCount: Int = 0
    private var activeSessionJitterSum: Double = 0.0
    private var activeSessionJitterCount: Int = 0
    private var activeSessionLossSum: Double = 0.0
    private var activeSessionLossCount: Int = 0
    private var lastKnownVpnConnected: Boolean = false

    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        db = MonitorDatabase(ctx)
        prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        loadConfig()
        ensureDailyRollover()
        pruneIfNeeded(force = true)
    }

    private fun loadConfig() {
        val p = prefs ?: return
        _config.value = MonitorConfig(
            historyEnabled = p.getBoolean(KEY_HISTORY_ENABLED, true),
            liveChartsEnabled = p.getBoolean(KEY_LIVE_CHARTS, true),
            sampleIntervalSec = p.getInt(KEY_SAMPLE_INTERVAL, 10).coerceIn(5, 60),
            retentionDays = p.getInt(KEY_RETENTION_DAYS, 14).coerceIn(7, 30),
            alertsEnabled = p.getBoolean(KEY_ALERTS_ENABLED, false),
            ramAlertThresholdPct = p.getInt(KEY_RAM_THRESHOLD, 90).coerceIn(50, 99),
            cpuAlertThresholdPct = p.getInt(KEY_CPU_THRESHOLD, 85).coerceIn(50, 99),
            batteryTempAlertC = p.getFloat(KEY_TEMP_THRESHOLD, 43.0f).coerceIn(36f, 55f)
        )
    }

    fun updateConfig(update: MonitorConfig) {
        _config.value = update
        prefs?.edit()?.apply {
            putBoolean(KEY_HISTORY_ENABLED, update.historyEnabled)
            putBoolean(KEY_LIVE_CHARTS, update.liveChartsEnabled)
            putInt(KEY_SAMPLE_INTERVAL, update.sampleIntervalSec)
            putInt(KEY_RETENTION_DAYS, update.retentionDays)
            putBoolean(KEY_ALERTS_ENABLED, update.alertsEnabled)
            putInt(KEY_RAM_THRESHOLD, update.ramAlertThresholdPct)
            putInt(KEY_CPU_THRESHOLD, update.cpuAlertThresholdPct)
            putFloat(KEY_TEMP_THRESHOLD, update.batteryTempAlertC)
            apply()
        }
        pruneIfNeeded(force = true)
    }

    fun clearHistory() {
        db?.clearAll()
        _historyVersion.value = System.currentTimeMillis()
        _liveSnapshot.value = _liveSnapshot.value.copy(
            dbSizeBytes = db?.getDatabaseSizeBytes() ?: 0L,
            sampleCount = 0
        )
    }

    fun onVpnStateChanged(
        connected: Boolean,
        configName: String,
        engineName: String,
        rxBytes: Long,
        txBytes: Long,
        finalStatus: String = if (connected) "Connected" else "Disconnected"
    ) {
        val ctx = appContext ?: return
        ensureDailyRollover()
        val now = System.currentTimeMillis()

        if (connected && !lastKnownVpnConnected) {
            lastKnownVpnConnected = true
            activeSessionStartMs = now
            activeSessionConfig = configName.ifBlank { "Unnamed Config" }
            activeSessionEngine = engineName.ifBlank { "Unknown" }
            activeSessionLastRx = rxBytes.coerceAtLeast(0L)
            activeSessionLastTx = txBytes.coerceAtLeast(0L)
            activeSessionPingSum = 0L
            activeSessionPingCount = 0
            activeSessionJitterSum = 0.0
            activeSessionJitterCount = 0
            activeSessionLossSum = 0.0
            activeSessionLossCount = 0
            lastTrafficRx = rxBytes.coerceAtLeast(0L)
            lastTrafficTx = txBytes.coerceAtLeast(0L)
            lastTrafficWallMs = SystemClock.elapsedRealtime()
            prefs?.let { p ->
                p.edit().putInt(KEY_DAILY_CONNECTS, p.getInt(KEY_DAILY_CONNECTS, 0) + 1).apply()
            }
        } else if (!connected && lastKnownVpnConnected) {
            lastKnownVpnConnected = false
            val durationSec = ((now - activeSessionStartMs) / 1000L).coerceAtLeast(0L)
            if (activeSessionStartMs > 0L) {
                val record = VpnSessionRecord(
                    configName = activeSessionConfig,
                    engineName = activeSessionEngine,
                    startTimeMs = activeSessionStartMs,
                    endTimeMs = now,
                    durationSec = durationSec,
                    rxBytes = activeSessionLastRx,
                    txBytes = activeSessionLastTx,
                    avgPingMs = if (activeSessionPingCount > 0) activeSessionPingSum / activeSessionPingCount else null,
                    avgJitterMs = if (activeSessionJitterCount > 0) activeSessionJitterSum / activeSessionJitterCount else null,
                    avgLossPct = if (activeSessionLossCount > 0) activeSessionLossSum / activeSessionLossCount else null,
                    finalStatus = finalStatus
                )
                db?.insertSession(record)
                prefs?.let { p ->
                    p.edit()
                        .putInt(KEY_DAILY_DISCONNECTS, p.getInt(KEY_DAILY_DISCONNECTS, 0) + 1)
                        .putLong(KEY_DAILY_VPN_SEC, p.getLong(KEY_DAILY_VPN_SEC, 0L) + durationSec)
                        .apply()
                }
                _historyVersion.value = now
            }
            activeSessionStartMs = 0L
            lastTrafficRx = -1L
            lastTrafficTx = -1L
            lastTrafficWallMs = -1L
        } else if (connected && activeSessionStartMs > 0L) {
            if (rxBytes >= 0L) activeSessionLastRx = rxBytes
            if (txBytes >= 0L) activeSessionLastTx = txBytes
            if (engineName.isNotBlank()) activeSessionEngine = engineName
            if (configName.isNotBlank()) activeSessionConfig = configName
        }

        // Refresh snapshot counters quietly
        val p = prefs ?: return
        _liveSnapshot.value = _liveSnapshot.value.copy(
            todayConnectCount = p.getInt(KEY_DAILY_CONNECTS, 0),
            todayDisconnectCount = p.getInt(KEY_DAILY_DISCONNECTS, 0),
            totalVpnDurationSec = p.getLong(KEY_DAILY_VPN_SEC, 0L) +
                if (lastKnownVpnConnected && activeSessionStartMs > 0L) ((now - activeSessionStartMs) / 1000L).coerceAtLeast(0L) else 0L,
            dbSizeBytes = db?.getDatabaseSizeBytes() ?: 0L
        )
        // Unused guard lint satisfaction
        ctx.packageName
    }

    fun collectAndStoreSample(
        vpnConnected: Boolean,
        engineName: String,
        totalRxBytes: Long,
        totalTxBytes: Long,
        pingMs: Long?,
        jitterMs: Double?,
        packetLossPct: Double?,
        persist: Boolean
    ) {
        val ctx = appContext ?: return
        ensureDailyRollover()
        val now = System.currentTimeMillis()
        val elapsedNow = SystemClock.elapsedRealtime()

        // 1. RAM (real ActivityManager + Debug.MemoryInfo)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024.0 * 1024.0)
        val availRamMb = memInfo.availMem / (1024.0 * 1024.0)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0.0)
        val appPssMb = runCatching {
            val dmi = Debug.MemoryInfo()
            Debug.getMemoryInfo(dmi)
            dmi.totalPss / 1024.0
        }.getOrDefault(0.0)

        // 2. Battery (real sticky broadcast)
        val batteryIntent = runCatching {
            ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = tempTenths / 10f
        val voltageMv = batteryIntent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val healthCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
        val batteryHealth = when (healthCode) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Voltage"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Unknown"
        }
        val batteryTech = batteryIntent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.ifBlank { "Unknown" } ?: "Unknown"
        val pluggedCode = batteryIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val batteryPlugged = when (pluggedCode) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }

        // 3. CPU (honest real OS reads — no fake data!)
        val cpuSystemPct = readSystemCpuPct()
        val cpuAppPct = readAppCpuPct(elapsedNow)
        val coreFreqs = readCpuCoreFreqsMhz()
        val validFreqs = coreFreqs.filterNotNull()
        val avgFreq = if (validFreqs.isNotEmpty()) validFreqs.average().toInt() else null

        // 4. Thermal (PowerManager API 29+)
        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
                pm.currentThermalStatus
            }.getOrDefault(-1)
        } else -1
        val thermalLabel = thermalStatusLabel(thermalStatus)
        val isThrottling = thermalStatus >= 3 // THERMAL_STATUS_SEVERE

        // 5. Network rates & daily/hourly deltas (avoiding VPN/physical double counting)
        var rxBps = 0L
        var txBps = 0L
        if (vpnConnected && totalRxBytes >= 0L && totalTxBytes >= 0L) {
            activeSessionLastRx = totalRxBytes
            activeSessionLastTx = totalTxBytes
            if (lastTrafficWallMs > 0L && elapsedNow > lastTrafficWallMs) {
                val dtSec = (elapsedNow - lastTrafficWallMs) / 1000.0
                val dRx = (totalRxBytes - lastTrafficRx).coerceAtLeast(0L)
                val dTx = (totalTxBytes - lastTrafficTx).coerceAtLeast(0L)
                if (dtSec > 0.1) {
                    rxBps = (dRx / dtSec).toLong()
                    txBps = (dTx / dtSec).toLong()
                }
                if (dRx > 0L || dTx > 0L) {
                    prefs?.let { p ->
                        p.edit()
                            .putLong(KEY_DAILY_RX, p.getLong(KEY_DAILY_RX, 0L) + dRx)
                            .putLong(KEY_DAILY_TX, p.getLong(KEY_DAILY_TX, 0L) + dTx)
                            .putLong(KEY_HOURLY_RX, p.getLong(KEY_HOURLY_RX, 0L) + dRx)
                            .putLong(KEY_HOURLY_TX, p.getLong(KEY_HOURLY_TX, 0L) + dTx)
                            .apply()
                    }
                }
            }
            lastTrafficRx = totalRxBytes
            lastTrafficTx = totalTxBytes
            lastTrafficWallMs = elapsedNow

            if (pingMs != null && pingMs > 0L) {
                activeSessionPingSum += pingMs
                activeSessionPingCount++
            }
            if (jitterMs != null && jitterMs >= 0.0) {
                activeSessionJitterSum += jitterMs
                activeSessionJitterCount++
            }
            if (packetLossPct != null && packetLossPct >= 0.0) {
                activeSessionLossSum += packetLossPct
                activeSessionLossCount++
            }
        }

        // 6. Storage (StatFs + cached app internal size)
        val statFs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val storageTotalGb = if (statFs != null) statFs.totalBytes / (1024.0 * 1024.0 * 1024.0) else 0.0
        val storageFreeGb = if (statFs != null) statFs.availableBytes / (1024.0 * 1024.0 * 1024.0) else 0.0
        val storageUsedGb = (storageTotalGb - storageFreeGb).coerceAtLeast(0.0)

        if (elapsedNow - lastInternalSizeCalcMs > 30_000L || lastInternalSizeCalcMs == 0L) {
            lastInternalSizeCalcMs = elapsedNow
            lastInternalSizeBytes = folderSizeBytes(ctx.filesDir) + folderSizeBytes(ctx.cacheDir)
        }
        val appInternalMb = lastInternalSizeBytes / (1024.0 * 1024.0)
        val dbBytes = db?.getDatabaseSizeBytes() ?: 0L

        val sample = MonitorSample(
            ts = now,
            ramTotalMb = totalRamMb,
            ramUsedMb = usedRamMb,
            ramAvailMb = availRamMb,
            appPssMb = appPssMb,
            batteryPct = batteryPct,
            batteryCharging = isCharging,
            batteryTempC = batteryTempC,
            batteryVoltageMv = voltageMv,
            batteryHealth = batteryHealth,
            batteryTech = batteryTech,
            batteryPlugged = batteryPlugged,
            cpuSystemPct = cpuSystemPct,
            cpuAppPct = cpuAppPct,
            cpuFreqAvgMhz = avgFreq,
            thermalStatus = thermalStatus,
            rxBytesPerSec = rxBps,
            txBytesPerSec = txBps,
            pingMs = pingMs,
            jitterMs = jitterMs,
            packetLossPct = packetLossPct,
            storageTotalGb = storageTotalGb,
            storageUsedGb = storageUsedGb,
            appInternalMb = appInternalMb,
            dbSizeKb = dbBytes / 1024L,
            vpnConnected = vpnConnected,
            engineName = if (vpnConnected) engineName.ifBlank { "Unknown" } else "None"
        )

        if (persist && _config.value.historyEnabled) {
            db?.insertSample(sample)
            pruneIfNeeded(force = false)
            _historyVersion.value = now
        }

        val alertSummary = evaluateAlerts(ctx, sample, thermalLabel)
        val comparison = computeComparisonPair(now - 7L * 24L * 3_600_000L)
        val p = prefs
        val liveDuration = (p?.getLong(KEY_DAILY_VPN_SEC, 0L) ?: 0L) +
            if (lastKnownVpnConnected && activeSessionStartMs > 0L) ((now - activeSessionStartMs) / 1000L).coerceAtLeast(0L) else 0L

        _liveSnapshot.value = MonitorLiveSnapshot(
            latest = sample,
            cpuCoreFreqsMhz = coreFreqs,
            cpuRestrictedReason = if (cpuProcStatRestricted) "System CPU % restricted by Android 8+ SELinux" else null,
            thermalLabel = thermalLabel,
            isThrottling = isThrottling,
            activeAlertSummary = alertSummary,
            dbSizeBytes = db?.getDatabaseSizeBytes() ?: 0L,
            sampleCount = db?.getSampleCount() ?: 0,
            dailyRxBytes = p?.getLong(KEY_DAILY_RX, 0L) ?: 0L,
            dailyTxBytes = p?.getLong(KEY_DAILY_TX, 0L) ?: 0L,
            hourlyRxBytes = p?.getLong(KEY_HOURLY_RX, 0L) ?: 0L,
            hourlyTxBytes = p?.getLong(KEY_HOURLY_TX, 0L) ?: 0L,
            todayConnectCount = p?.getInt(KEY_DAILY_CONNECTS, 0) ?: 0,
            todayDisconnectCount = p?.getInt(KEY_DAILY_DISCONNECTS, 0) ?: 0,
            totalVpnDurationSec = liveDuration,
            comparison = comparison
        )
    }

    fun getSamplesForRange(range: MonitorTimeRange): List<MonitorSample> {
        val since = System.currentTimeMillis() - range.durationMs
        return db?.querySamplesSince(since, maxPoints = 160) ?: emptyList()
    }

    fun getSessions(limit: Int = 60): List<VpnSessionRecord> {
        return db?.querySessions(limit) ?: emptyList()
    }

    fun getEngineComparison(range: MonitorTimeRange): List<EngineComparisonRow> {
        val since = System.currentTimeMillis() - range.durationMs
        return db?.queryEngineComparison(since) ?: emptyList()
    }

    fun getDeviceInfo(): DeviceInfoSnapshot {
        val ctx = appContext
        val am = ctx?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = memInfo.totalMem / (1024.0 * 1024.0)

        val statFs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalStorageGb = if (statFs != null) statFs.totalBytes / (1024.0 * 1024.0 * 1024.0) else 0.0

        val dm = ctx?.resources?.displayMetrics
        val resolution = if (dm != null) "${dm.widthPixels} × ${dm.heightPixels}" else "Unknown"
        val dpi = dm?.densityDpi ?: 0

        val maxFreq = runCatching {
            val f = File("/sys/devices/system/cpu/cpu0/cpufreq/cpuinfo_max_freq")
            if (f.canRead()) f.readText().trim().toIntOrNull()?.div(1000) else null
        }.getOrNull()

        val kernel = System.getProperty("os.version")?.ifBlank { "Unknown" } ?: "Unknown"
        val securityPatch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Build.VERSION.SECURITY_PATCH else "N/A"
        val latest = _liveSnapshot.value.latest
        val batterySummary = "${latest.batteryPct}% • ${latest.batteryTempC}°C • ${latest.batteryHealth} • ${latest.batteryTech}"

        val networkSummary = runCatching {
            val cm = ctx?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            when {
                caps == null -> "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN Tunnel Active"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Connected"
            }
        }.getOrDefault("Unknown")

        return DeviceInfoSnapshot(
            manufacturer = Build.MANUFACTURER.ifBlank { "Unknown" },
            model = Build.MODEL.ifBlank { "Unknown" },
            brand = Build.BRAND.ifBlank { "Unknown" },
            androidVersion = Build.VERSION.RELEASE.ifBlank { "Unknown" },
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = securityPatch,
            kernelVersion = kernel,
            abiList = Build.SUPPORTED_ABIS.joinToString(", "),
            cpuCores = Runtime.getRuntime().availableProcessors(),
            maxCpuFreqMhz = maxFreq,
            totalRamMb = totalRamMb,
            totalStorageGb = totalStorageGb,
            screenResolution = resolution,
            densityDpi = dpi,
            batterySummary = batterySummary,
            networkSummary = networkSummary
        )
    }

    private fun readSystemCpuPct(): Double? {
        return try {
            RandomAccessFile("/proc/stat", "r").use { reader ->
                val line = reader.readLine() ?: return null
                val toks = line.trim().split(Regex("\\s+"))
                if (toks.size < 5) return null
                val user = toks[1].toLong()
                val nice = toks[2].toLong()
                val system = toks[3].toLong()
                val idle = toks[4].toLong()
                val iowait = toks.getOrNull(5)?.toLongOrNull() ?: 0L
                val irq = toks.getOrNull(6)?.toLongOrNull() ?: 0L
                val softirq = toks.getOrNull(7)?.toLongOrNull() ?: 0L
                val total = user + nice + system + idle + iowait + irq + softirq
                val idleAll = idle + iowait

                val result = if (lastProcCpuTotal >= 0L && total > lastProcCpuTotal) {
                    val dTotal = (total - lastProcCpuTotal).toDouble()
                    val dIdle = (idleAll - lastProcCpuIdle).coerceAtLeast(0L).toDouble()
                    ((dTotal - dIdle) / dTotal * 100.0).coerceIn(0.0, 100.0)
                } else null

                lastProcCpuTotal = total
                lastProcCpuIdle = idleAll
                cpuProcStatRestricted = false
                result
            }
        } catch (_: Throwable) {
            cpuProcStatRestricted = true
            null
        }
    }

    private fun readAppCpuPct(elapsedWallMs: Long): Double {
        val cpuMs = Process.getElapsedCpuTime()
        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val pct = if (lastAppWallMs > 0L && elapsedWallMs > lastAppWallMs) {
            val dWall = (elapsedWallMs - lastAppWallMs).toDouble()
            val dCpu = (cpuMs - lastAppCpuMs).coerceAtLeast(0L).toDouble()
            (dCpu / (dWall * cores) * 100.0).coerceIn(0.0, 100.0)
        } else 0.0
        lastAppCpuMs = cpuMs
        lastAppWallMs = elapsedWallMs
        return pct
    }

    private fun readCpuCoreFreqsMhz(): List<Int?> {
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 16)
        return (0 until cores).map { idx ->
            runCatching {
                val f = File("/sys/devices/system/cpu/cpu$idx/cpufreq/scaling_cur_freq")
                if (f.canRead()) f.readText().trim().toIntOrNull()?.div(1000) else null
            }.getOrNull()
        }
    }

    private fun computeComparisonPair(sinceMs: Long): ComparisonPair {
        val samples = db?.querySamplesSince(sinceMs, maxPoints = 400) ?: return ComparisonPair()
        val conn = samples.filter { it.vpnConnected }
        val disc = samples.filter { !it.vpnConnected }

        val connDropPerHr = estimateBatteryDropPerHour(conn)
        val discDropPerHr = estimateBatteryDropPerHour(disc)

        return ComparisonPair(
            connectedCount = conn.size,
            disconnectedCount = disc.size,
            connectedAvgPssMb = conn.takeIf { it.isNotEmpty() }?.map { it.appPssMb }?.average(),
            disconnectedAvgPssMb = disc.takeIf { it.isNotEmpty() }?.map { it.appPssMb }?.average(),
            connectedAvgAppCpuPct = conn.takeIf { it.isNotEmpty() }?.map { it.cpuAppPct }?.average(),
            disconnectedAvgAppCpuPct = disc.takeIf { it.isNotEmpty() }?.map { it.cpuAppPct }?.average(),
            connectedAvgTempC = conn.takeIf { it.isNotEmpty() }?.map { it.batteryTempC.toDouble() }?.average(),
            disconnectedAvgTempC = disc.takeIf { it.isNotEmpty() }?.map { it.batteryTempC.toDouble() }?.average(),
            connectedBatteryDropPerHr = connDropPerHr,
            disconnectedBatteryDropPerHr = discDropPerHr
        )
    }

    private fun estimateBatteryDropPerHour(samples: List<MonitorSample>): Double? {
        if (samples.size < 4) return null
        var totalDropPct = 0.0
        var totalHours = 0.0
        for (i in 1 until samples.size) {
            val prev = samples[i - 1]
            val curr = samples[i]
            val dtMs = curr.ts - prev.ts
            if (dtMs in 5_000L..120_000L && !prev.batteryCharging && !curr.batteryCharging) {
                val drop = (prev.batteryPct - curr.batteryPct).toDouble()
                if (drop >= 0.0) {
                    totalDropPct += drop
                    totalHours += dtMs / 3_600_000.0
                }
            }
        }
        if (totalHours < 0.05) return null
        return (totalDropPct / totalHours).coerceIn(0.0, 100.0)
    }

    private fun evaluateAlerts(ctx: Context, sample: MonitorSample, thermalLabel: String): String? {
        val cfg = _config.value
        val active = mutableListOf<String>()
        if (sample.ramUsedPct >= cfg.ramAlertThresholdPct) {
            active.add("RAM ${"%.0f".format(sample.ramUsedPct)}%")
            if (cfg.alertsEnabled) maybeNotifyAlert(ctx, "ram", "High RAM Usage", "System RAM reached ${"%.1f".format(sample.ramUsedPct)}%")
        }
        val cpuCheck = sample.cpuSystemPct ?: sample.cpuAppPct
        if (cpuCheck >= cfg.cpuAlertThresholdPct) {
            active.add("CPU ${"%.0f".format(cpuCheck)}%")
            if (cfg.alertsEnabled) maybeNotifyAlert(ctx, "cpu", "High CPU Usage", "CPU usage reached ${"%.1f".format(cpuCheck)}%")
        }
        if (sample.batteryTempC >= cfg.batteryTempAlertC) {
            active.add("Temp ${"%.1f".format(sample.batteryTempC)}°C")
            if (cfg.alertsEnabled) maybeNotifyAlert(ctx, "temp", "High Battery Temperature", "Battery temperature is ${"%.1f".format(sample.batteryTempC)}°C")
        }
        if (sample.thermalStatus >= 3) {
            active.add("Thermal: $thermalLabel")
            if (cfg.alertsEnabled) maybeNotifyAlert(ctx, "thermal", "Thermal Throttling Risk", "Android thermal status is $thermalLabel")
        }
        return active.takeIf { it.isNotEmpty() }?.joinToString(" • ")
    }

    private fun maybeNotifyAlert(ctx: Context, key: String, title: String, text: String) {
        val now = System.currentTimeMillis()
        val prev = lastAlertTimes[key] ?: 0L
        if (now - prev < ALERT_COOLDOWN_MS) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        lastAlertTimes[key] = now
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(ALERT_CHANNEL_ID, "Monitor Alerts", NotificationManager.IMPORTANCE_DEFAULT)
            nm.createNotificationChannel(ch)
        }
        val notification = NotificationCompat.Builder(ctx, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_nuvix)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        nm.notify(4200 + key.hashCode().and(0xFF), notification)
    }

    private fun pruneIfNeeded(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastPruneMs < 30L * 60_000L) return
        lastPruneMs = now
        val cutoff = now - _config.value.retentionDays * 24L * 3_600_000L
        db?.pruneOlderThan(cutoff)
    }

    private fun ensureDailyRollover() {
        val p = prefs ?: return
        val cal = Calendar.getInstance()
        val dayKey = cal.get(Calendar.YEAR) * 1000 + cal.get(Calendar.DAY_OF_YEAR)
        val hourKey = dayKey * 100 + cal.get(Calendar.HOUR_OF_DAY)
        val ed = p.edit()
        if (p.getInt(KEY_DAILY_DATE, -1) != dayKey) {
            ed.putInt(KEY_DAILY_DATE, dayKey)
            ed.putLong(KEY_DAILY_RX, 0L)
            ed.putLong(KEY_DAILY_TX, 0L)
            ed.putInt(KEY_DAILY_CONNECTS, 0)
            ed.putInt(KEY_DAILY_DISCONNECTS, 0)
            ed.putLong(KEY_DAILY_VPN_SEC, 0L)
        }
        if (p.getInt(KEY_HOUR_KEY, -1) != hourKey) {
            ed.putInt(KEY_HOUR_KEY, hourKey)
            ed.putLong(KEY_HOURLY_RX, 0L)
            ed.putLong(KEY_HOURLY_TX, 0L)
        }
        ed.apply()
    }

    private fun folderSizeBytes(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        val stack = ArrayDeque<File>()
        stack.add(dir)
        var visited = 0
        while (stack.isNotEmpty() && visited < 400) {
            val f = stack.removeLast()
            visited++
            if (f.isFile) {
                total += f.length()
            } else if (f.isDirectory) {
                f.listFiles()?.forEach { stack.add(it) }
            }
        }
        return total
    }

    fun thermalStatusLabel(status: Int): String = when (status) {
        0 -> "Normal"
        1 -> "Light"
        2 -> "Moderate"
        3 -> "Severe (Throttling)"
        4 -> "Critical"
        5 -> "Emergency"
        6 -> "Shutdown"
        else -> "Unavailable (API < 29)"
    }

    fun computeStats(values: List<Double>): MetricStats? {
        if (values.isEmpty()) return null
        return MetricStats(
            min = values.minOrNull() ?: 0.0,
            max = values.maxOrNull() ?: 0.0,
            avg = values.average()
        )
    }
}
