package com.rayclient.v2ray.smartconnect

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ConnectionSource(val label: String) {
    NONE("None"),
    MANUAL("Manual Connection"),
    SMART_APP("Smart App Connection")
}

data class SmartConnectSettings(
    val enabled: Boolean = false,
    val selectedPackages: Set<String> = emptySet(),
    val disconnectDelaySeconds: Int = 5
)

/**
 * Represents a selectable app entry across user profiles (main, Dual/Clone, Work Profile).
 * selectionKey is "$userSerial:$packageName" for profile-aware entries.
 */
data class SmartAppEntry(
    val selectionKey: String,
    val packageName: String,
    val userSerial: Long,
    val label: String,
    val profileBadge: String? = null
)

object SmartAppConnectManager {
    private const val PREFS_NAME = "nuvix_smart_connect"
    private const val KEY_ENABLED = "smart_enabled"
    private const val KEY_PACKAGES = "smart_packages"
    private const val KEY_DELAY_SEC = "smart_disconnect_delay_sec"
    const val LEGACY_CHANNEL_ID = "nuvix_smart_connect_channel"

    private val _settings = MutableStateFlow(SmartConnectSettings())
    val settings: StateFlow<SmartConnectSettings> = _settings.asStateFlow()

    private val _connectionSource = MutableStateFlow(ConnectionSource.NONE)
    val connectionSource: StateFlow<ConnectionSource> = _connectionSource.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    var suppressedUntilExit: Boolean = false

    @Volatile
    private var initialized = false

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            removeLegacyMonitoringChannel(context)
            val p = prefs(context)
            val pkgs = p.getStringSet(KEY_PACKAGES, emptySet())?.toSet() ?: emptySet()
            _settings.value = SmartConnectSettings(
                enabled = p.getBoolean(KEY_ENABLED, false),
                selectedPackages = pkgs,
                disconnectDelaySeconds = p.getInt(KEY_DELAY_SEC, 5).coerceIn(0, 60)
            )
            initialized = true
        }
    }

    /**
     * Deletes the legacy persistent Smart App Connect monitoring notification channel
     * so no leftover monitoring notification/channel remains. VPN channels are untouched.
     */
    fun removeLegacyMonitoringChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.cancel(4201)
                nm?.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            }
        }
    }

    fun getSettings(context: Context): SmartConnectSettings {
        init(context)
        return _settings.value
    }

    fun saveSettings(context: Context, updated: SmartConnectSettings) {
        init(context)
        val self = context.packageName
        val cleanPkgs = updated.selectedPackages
            .filter { key ->
                val pkg = extractPackageName(key)
                pkg.isNotBlank() && pkg != self
            }
            .toSet()
        val normalized = updated.copy(
            selectedPackages = cleanPkgs,
            disconnectDelaySeconds = updated.disconnectDelaySeconds.coerceIn(0, 60)
        )
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, normalized.enabled)
            .putStringSet(KEY_PACKAGES, normalized.selectedPackages)
            .putInt(KEY_DELAY_SEC, normalized.disconnectDelaySeconds)
            .apply()
        _settings.value = normalized

        if (normalized.enabled) {
            if (hasUsageAccessPermission(context)) {
                startMonitorService(context)
                appendLog("Smart App Connect enabled (${normalized.selectedPackages.size} items, delay=${normalized.disconnectDelaySeconds}s)")
            } else {
                appendLog("Waiting for Usage Access permission")
            }
        } else {
            stopMonitorService(context)
            suppressedUntilExit = false
            appendLog("Smart App Connect disabled")
        }
    }

    fun extractPackageName(selectionKey: String): String {
        val idx = selectionKey.indexOf(':')
        return if (idx >= 0) selectionKey.substring(idx + 1).trim() else selectionKey.trim()
    }

    /**
     * Checks whether a foreground event packageName matches any selected entry
     * (supports both legacy "com.pkg" keys and profile-aware "serial:com.pkg" keys).
     */
    fun matchesSelectedPackage(selectedKeys: Set<String>, eventPackageName: String): Boolean {
        if (selectedKeys.isEmpty() || eventPackageName.isBlank()) return false
        return selectedKeys.any { key ->
            key == eventPackageName || extractPackageName(key) == eventPackageName
        }
    }

    fun summaryLabel(settings: SmartConnectSettings): String {
        if (!settings.enabled) return "Disabled"
        val count = settings.selectedPackages.size
        return "Active • $count ${if (count == 1) "app" else "apps"}"
    }

    /**
     * Loads apps across ALL accessible user profiles (Main, Dual/Clone, Work Profile)
     * via LauncherApps so cloned apps appear as separate selectable entries.
     */
    suspend fun loadSelectableApps(context: Context): List<SmartAppEntry> = withContext(Dispatchers.IO) {
        val self = context.packageName
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
        val primaryHandle: UserHandle = Process.myUserHandle()
        val primarySerial = userManager?.getSerialNumberForUser(primaryHandle) ?: 0L

        val results = linkedMapOf<String, SmartAppEntry>()

        if (launcherApps != null && userManager != null) {
            val profiles = runCatching { launcherApps.profiles }.getOrDefault(listOf(primaryHandle))
            for (profile in profiles) {
                val serial = runCatching { userManager.getSerialNumberForUser(profile) }.getOrDefault(0L)
                val isPrimary = profile == primaryHandle || serial == primarySerial
                val badge = if (isPrimary) null else "Clone / Work"
                val activities = runCatching { launcherApps.getActivityList(null, profile) }.getOrDefault(emptyList())
                for (info in activities) {
                    val pkg = info.applicationInfo.packageName
                    if (pkg == self) continue
                    val key = "$serial:$pkg"
                    if (key in results) continue
                    val rawLabel = runCatching { info.label.toString() }.getOrDefault(pkg).ifBlank { pkg }
                    results[key] = SmartAppEntry(
                        selectionKey = key,
                        packageName = pkg,
                        userSerial = serial,
                        label = rawLabel,
                        profileBadge = badge
                    )
                }
            }
        }

        // Fallback: include any user-installed apps in primary profile not returned by LauncherApps
        val pm = context.packageManager
        val installed = runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
        for (info in installed) {
            if (info.packageName == self) continue
            val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem && pm.getLaunchIntentForPackage(info.packageName) == null) continue
            val key = "$primarySerial:${info.packageName}"
            if (key in results) continue
            val label = runCatching { pm.getApplicationLabel(info).toString() }
                .getOrDefault(info.packageName)
                .ifBlank { info.packageName }
            results[key] = SmartAppEntry(
                selectionKey = key,
                packageName = info.packageName,
                userSerial = primarySerial,
                label = label,
                profileBadge = null
            )
        }

        results.values.sortedWith(compareBy({ it.label.lowercase() }, { it.userSerial }))
    }

    fun loadAppIcon(context: Context, entry: SmartAppEntry): Drawable? {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val userManager = context.getSystemService(Context.USER_SERVICE) as? UserManager
        if (launcherApps != null && userManager != null) {
            val handle = runCatching { userManager.getUserForSerialNumber(entry.userSerial) }.getOrNull()
            if (handle != null) {
                val info = runCatching { launcherApps.getActivityList(entry.packageName, handle).firstOrNull() }.getOrNull()
                if (info != null) {
                    return runCatching { info.getBadgedIcon(0) }.getOrNull()
                }
            }
        }
        return runCatching {
            context.packageManager.getApplicationIcon(entry.packageName)
        }.getOrNull()
    }

    fun markManualConnect() {
        _connectionSource.value = ConnectionSource.MANUAL
        suppressedUntilExit = false
        _lastError.value = null
    }

    fun markManualDisconnect() {
        if (_connectionSource.value == ConnectionSource.SMART_APP) {
            suppressedUntilExit = true
            appendLog("User disconnected manually — auto-reconnect paused until exit")
        }
        _connectionSource.value = ConnectionSource.NONE
    }

    fun markSmartConnect(serverName: String) {
        _connectionSource.value = ConnectionSource.SMART_APP
        _lastError.value = null
        appendLog("Auto-connected to $serverName")
    }

    fun markDisconnected() {
        _connectionSource.value = ConnectionSource.NONE
    }

    fun recordError(message: String) {
        _lastError.value = message
        appendLog("ERROR: $message")
    }

    fun appendLog(message: String) {
        val ts = timeFmt.format(Date())
        val line = "[$ts] $message"
        _logs.value = (_logs.value + line).takeLast(60)
    }

    fun clearLogs() {
        _logs.value = emptyList()
        _lastError.value = null
    }

    fun hasUsageAccessPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                val fallback = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun openBatteryOptimizationSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }
    }

    /**
     * Starts SmartAppConnectService as a standard background Service (no startForeground,
     * so no permanent "Monitoring X selected apps" notification is displayed).
     */
    fun startMonitorService(context: Context) {
        removeLegacyMonitoringChannel(context)
        runCatching {
            val intent = Intent(context, SmartAppConnectService::class.java).apply {
                action = SmartAppConnectService.ACTION_START
            }
            context.startService(intent)
        }.onFailure {
            appendLog("Background service start skipped: ${it.message}")
        }
    }

    fun stopMonitorService(context: Context) {
        removeLegacyMonitoringChannel(context)
        runCatching {
            val intent = Intent(context, SmartAppConnectService::class.java).apply {
                action = SmartAppConnectService.ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
