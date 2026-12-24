package com.rayclient.v2ray.killswitch

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class KillSwitchState(
    val enabled: Boolean = false,
    val strictMode: Boolean = false,
    val autoReconnect: Boolean = true,
    val blockWithoutVpn: Boolean = false,
    val allowLocalNetwork: Boolean = true,
    val statusNotification: Boolean = true,
    val protectionActive: Boolean = false,
    val lastEvent: String = "Kill Switch is disabled"
)

object KillSwitchManager {
    private const val PREFS = "nuvix_killswitch_prefs"
    private const val CHANNEL_ID = "nuvix_killswitch_alerts"
    private const val NOTIF_ID = 4301

    private const val KEY_ENABLED = "enabled"
    private const val KEY_STRICT = "strict_mode"
    private const val KEY_AUTO_RECONNECT = "auto_reconnect"
    private const val KEY_BLOCK_NO_VPN = "block_without_vpn"
    private const val KEY_ALLOW_LAN = "allow_local_network"
    private const val KEY_STATUS_NOTIF = "status_notification"
    private const val KEY_PROTECTION_ACTIVE = "protection_active"
    private const val KEY_LAST_EVENT = "last_event"

    private var prefs: SharedPreferences? = null
    private var appContext: Context? = null

    private val _state = MutableStateFlow(KillSwitchState())
    val state: StateFlow<KillSwitchState> = _state.asStateFlow()

    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        load()
    }

    private fun load() {
        val p = prefs ?: return
        _state.value = KillSwitchState(
            enabled = p.getBoolean(KEY_ENABLED, false),
            strictMode = p.getBoolean(KEY_STRICT, false),
            autoReconnect = p.getBoolean(KEY_AUTO_RECONNECT, true),
            blockWithoutVpn = p.getBoolean(KEY_BLOCK_NO_VPN, false),
            allowLocalNetwork = p.getBoolean(KEY_ALLOW_LAN, true),
            statusNotification = p.getBoolean(KEY_STATUS_NOTIF, true),
            protectionActive = p.getBoolean(KEY_PROTECTION_ACTIVE, false),
            lastEvent = p.getString(KEY_LAST_EVENT, "Kill Switch is disabled") ?: "Kill Switch is disabled"
        )
    }

    fun update(transform: (KillSwitchState) -> KillSwitchState) {
        val next = transform(_state.value)
        _state.value = next
        prefs?.edit()?.apply {
            putBoolean(KEY_ENABLED, next.enabled)
            putBoolean(KEY_STRICT, next.strictMode)
            putBoolean(KEY_AUTO_RECONNECT, next.autoReconnect)
            putBoolean(KEY_BLOCK_NO_VPN, next.blockWithoutVpn)
            putBoolean(KEY_ALLOW_LAN, next.allowLocalNetwork)
            putBoolean(KEY_STATUS_NOTIF, next.statusNotification)
            putBoolean(KEY_PROTECTION_ACTIVE, next.protectionActive)
            putString(KEY_LAST_EVENT, next.lastEvent)
            apply()
        }
        val ctx = appContext ?: return
        if (!next.enabled) {
            cancelNotification(ctx)
        }
    }

    fun onVpnStateTransition(
        connected: Boolean,
        wasUnexpectedDrop: Boolean,
        isError: Boolean
    ) {
        val ctx = appContext ?: return
        val cur = _state.value
        if (!cur.enabled) {
            if (cur.protectionActive) {
                update { it.copy(protectionActive = false, lastEvent = "Kill Switch disabled") }
            }
            return
        }

        when {
            connected -> {
                update {
                    it.copy(
                        protectionActive = false,
                        lastEvent = "VPN connected — traffic protected by tunnel"
                    )
                }
                if (cur.statusNotification) {
                    postNotification(ctx, "Kill Switch Armed", "VPN tunnel is active and monitored.")
                }
            }
            wasUnexpectedDrop || isError -> {
                val msg = if (cur.strictMode || cur.blockWithoutVpn) {
                    "Connection lost — protection engaged (use Android Lockdown for full OS blocking)"
                } else {
                    "Connection lost — Kill Switch protection engaged"
                }
                update {
                    it.copy(
                        protectionActive = true,
                        lastEvent = msg
                    )
                }
                if (cur.statusNotification) {
                    postNotification(ctx, "Kill Switch Active", msg)
                }
            }
            else -> {
                // Intentional disconnect keeps protection armed status clear
                update {
                    it.copy(
                        protectionActive = cur.blockWithoutVpn,
                        lastEvent = if (cur.blockWithoutVpn) {
                            "Disconnected — Block Without VPN option active"
                        } else {
                            "VPN disconnected — Kill Switch standing by"
                        }
                    )
                }
            }
        }
    }

    fun openAndroidVpnSettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun summaryLabel(st: KillSwitchState): String = when {
        !st.enabled -> "Disabled"
        st.protectionActive -> "Active • Blocking Alert"
        st.strictMode -> "Enabled • Strict Mode"
        else -> "Enabled • Armed"
    }

    private fun postNotification(ctx: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return
            }
        }
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Kill Switch Status", NotificationManager.IMPORTANCE_HIGH)
            )
        }
        val notif = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_nuvix)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID, notif)
    }

    private fun cancelNotification(ctx: Context) {
        runCatching {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID)
        }
    }
}
