package com.rayclient.v2ray.boot

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.MainActivity
import com.rayclient.v2ray.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AutoBootState(
    val enabled: Boolean = false,
    val useLastConfig: Boolean = true,
    val selectedConfigId: String? = null,
    val retryOnFailure: Boolean = true,
    val retryIntervalSec: Int = 30,
    val waitForNetwork: Boolean = true,
    val lastBootStatus: String = "No boot event yet"
)

object AutoBootManager {
    private const val PREFS = "nuvix_autoboot_prefs"
    private const val CHANNEL_ID = "nuvix_autoboot_alerts"
    private const val NOTIF_ID = 4401

    private const val KEY_ENABLED = "enabled"
    private const val KEY_USE_LAST = "use_last_config"
    private const val KEY_SELECTED_ID = "selected_config_id"
    private const val KEY_RETRY = "retry_on_failure"
    private const val KEY_RETRY_INTERVAL = "retry_interval_sec"
    private const val KEY_WAIT_NET = "wait_for_network"
    private const val KEY_LAST_STATUS = "last_boot_status"

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null

    private val _state = MutableStateFlow(AutoBootState())
    val state: StateFlow<AutoBootState> = _state.asStateFlow()

    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        load()
    }

    private fun load() {
        val p = prefs ?: return
        _state.value = AutoBootState(
            enabled = p.getBoolean(KEY_ENABLED, false),
            useLastConfig = p.getBoolean(KEY_USE_LAST, true),
            selectedConfigId = p.getString(KEY_SELECTED_ID, null),
            retryOnFailure = p.getBoolean(KEY_RETRY, true),
            retryIntervalSec = p.getInt(KEY_RETRY_INTERVAL, 30).coerceIn(15, 120),
            waitForNetwork = p.getBoolean(KEY_WAIT_NET, true),
            lastBootStatus = p.getString(KEY_LAST_STATUS, "No boot event yet") ?: "No boot event yet"
        )
    }

    fun update(transform: (AutoBootState) -> AutoBootState) {
        val next = transform(_state.value)
        _state.value = next
        prefs?.edit()?.apply {
            putBoolean(KEY_ENABLED, next.enabled)
            putBoolean(KEY_USE_LAST, next.useLastConfig)
            putString(KEY_SELECTED_ID, next.selectedConfigId)
            putBoolean(KEY_RETRY, next.retryOnFailure)
            putInt(KEY_RETRY_INTERVAL, next.retryIntervalSec)
            putBoolean(KEY_WAIT_NET, next.waitForNetwork)
            putString(KEY_LAST_STATUS, next.lastBootStatus)
            apply()
        }
    }

    fun summaryLabel(st: AutoBootState): String = when {
        !st.enabled -> "Disabled"
        st.useLastConfig -> "Enabled • Last Config"
        else -> "Enabled • Specific Config"
    }

    fun hasNetwork(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return@runCatching false
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)

    fun hasVpnPermission(context: Context): Boolean = runCatching {
        VpnService.prepare(context) == null
    }.getOrDefault(false)

    fun postBootNotification(context: Context, title: String, message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Auto Connect on Boot", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_nuvix)
            .setContentTitle(title)
            .setContentText(message)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID, notif)
    }
}
