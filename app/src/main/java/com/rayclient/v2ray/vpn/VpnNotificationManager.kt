package com.rayclient.v2ray.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.rayclient.v2ray.MainActivity
import com.rayclient.v2ray.R
import com.rayclient.v2ray.data.ConfigRepository
import java.util.Locale

/**
 * Single centralized notification builder & updater for ALL VPN engines:
 * V2Ray/Xray, Sing-box, WireGuard/AmneziaWG, and OpenVPN.
 * Always displays the official monochrome Nuvix emblem (R.drawable.ic_stat_nuvix).
 */
object VpnNotificationManager {
    const val CHANNEL_ID = "nuvix_vpn_status"
    const val NOTIFICATION_ID = 1001
    private const val MIN_UPDATE_INTERVAL_MS = 1400L

    @Volatile private var lastUpdateMs = 0L
    @Volatile var currentExitIp: String = ""
    @Volatile var currentCountry: String = ""

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Nuvix VPN Status",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Unified VPN connection status and live speed"
                    setShowBadge(false)
                    enableLights(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                mgr.createNotificationChannel(channel)
            }
        }
    }

    fun build(
        context: Context,
        serverName: String,
        protocol: String,
        status: String,
        stats: TrafficStats? = null,
        ongoing: Boolean = true,
        country: String = currentCountry,
        exitIp: String = currentExitIp
    ): Notification {
        ensureChannel(context)
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cleanName = serverName.ifBlank {
            val repo = runCatching { ConfigRepository(context) }.getOrNull()
            val selected = repo?.let { r ->
                val list = r.loadConfigs()
                list.find { it.id == r.getSelectedId() } ?: list.firstOrNull()
            }
            selected?.remark ?: "Nuvix VPN"
        }
        val cleanProto = protocol.ifBlank { "VPN" }.uppercase(Locale.getDefault())
        val countryPart = country.takeIf { it.isNotBlank() }?.let { " • $it" } ?: ""
        val title = "$cleanName • $cleanProto$countryPart"

        val speedPart = if (stats != null) {
            "↓ ${formatSpeed(stats.rxSpeedBps)} • ↑ ${formatSpeed(stats.txSpeedBps)}"
        } else {
            ""
        }
        val ipPart = if (exitIp.isNotBlank()) "IP: $exitIp" else ""
        val contentText = buildList {
            if (status.isNotBlank()) add(status)
            if (speedPart.isNotBlank()) add(speedPart)
            if (ipPart.isNotBlank() && speedPart.isBlank()) add(ipPart)
        }.joinToString(" | ").ifBlank { "Nuvix VPN" }

        val bigText = buildList {
            add("Status: ${status.ifBlank { "Active" }}")
            add("Protocol: $cleanProto")
            if (country.isNotBlank()) add("Location: $country")
            if (exitIp.isNotBlank()) add("Exit IP: $exitIp")
            if (speedPart.isNotBlank()) add("Speed: $speedPart")
        }.joinToString("\n")

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_nuvix)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun notify(
        context: Context,
        serverName: String,
        protocol: String,
        status: String,
        stats: TrafficStats? = null,
        ongoing: Boolean = true,
        force: Boolean = false
    ) {
        val now = System.currentTimeMillis()
        if (!force && now - lastUpdateMs < MIN_UPDATE_INTERVAL_MS) return
        lastUpdateMs = now
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        val n = build(
            context = context,
            serverName = serverName,
            protocol = protocol,
            status = status,
            stats = stats,
            ongoing = ongoing
        )
        runCatching { mgr.notify(NOTIFICATION_ID, n) }
    }

    fun cancel(context: Context) {
        lastUpdateMs = 0L
        currentExitIp = ""
        currentCountry = ""
        val mgr = context.getSystemService(NotificationManager::class.java) ?: return
        runCatching { mgr.cancel(NOTIFICATION_ID) }
    }

    private fun formatSpeed(bps: Long): String {
        val v = bps.coerceAtLeast(0L)
        if (v < 1024) return "$v B/s"
        val kb = v / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB/s", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB/s", mb)
        return String.format(Locale.US, "%.2f GB/s", mb / 1024.0)
    }
}
