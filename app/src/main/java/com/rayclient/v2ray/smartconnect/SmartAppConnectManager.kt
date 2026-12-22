package com.rayclient.v2ray.smartconnect

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

object SmartAppConnectManager {
    private const val PREFS_NAME = "nuvix_smart_connect"
    private const val KEY_ENABLED = "smart_enabled"
    private const val KEY_PACKAGES = "smart_packages"
    private const val KEY_DELAY_SEC = "smart_disconnect_delay_sec"

    private val _settings = MutableStateFlow(SmartConnectSettings())
    val settings: StateFlow<SmartConnectSettings> = _settings.asStateFlow()

    private val _connectionSource = MutableStateFlow(ConnectionSource.NONE)
    val connectionSource: StateFlow<ConnectionSource> = _connectionSource.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /**
     * When the user manually disconnects while inside a selected app, Smart App Connect
     * stays suppressed until the user exits all selected apps and enters one again.
     */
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

    fun getSettings(context: Context): SmartConnectSettings {
        init(context)
        return _settings.value
    }

    fun saveSettings(context: Context, updated: SmartConnectSettings) {
        init(context)
        val cleanPkgs = updated.selectedPackages
            .filter { it.isNotBlank() && it != context.packageName }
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
                appendLog("Smart App Connect enabled (${normalized.selectedPackages.size} apps, delay=${normalized.disconnectDelaySeconds}s)")
            } else {
                appendLog("Waiting for Usage Access permission")
            }
        } else {
            stopMonitorService(context)
            suppressedUntilExit = false
            appendLog("Smart App Connect disabled")
        }
    }

    fun summaryLabel(settings: SmartConnectSettings): String {
        if (!settings.enabled) return "Disabled"
        val count = settings.selectedPackages.size
        return "Active • $count ${if (count == 1) "app" else "apps"}"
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
        val updated = (_logs.value + line).takeLast(60)
        _logs.value = updated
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

    fun startMonitorService(context: Context) {
        runCatching {
            val intent = Intent(context, SmartAppConnectService::class.java).apply {
                action = SmartAppConnectService.ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    fun stopMonitorService(context: Context) {
        runCatching {
            val intent = Intent(context, SmartAppConnectService::class.java).apply {
                action = SmartAppConnectService.ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
