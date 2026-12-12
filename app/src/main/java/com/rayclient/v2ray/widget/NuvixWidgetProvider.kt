package com.rayclient.v2ray.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.MainActivity
import com.rayclient.v2ray.R
import com.rayclient.v2ray.data.ConfigRepository
import com.rayclient.v2ray.vpn.OpenVpnManager
import com.rayclient.v2ray.vpn.V2RayVpnService
import com.rayclient.v2ray.vpn.VpnState

class NuvixWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_WIDGET_TOGGLE) {
            val state = V2RayVpnService.vpnState.value
            if (state == VpnState.CONNECTED || state == VpnState.CONNECTING) {
                if (V2RayVpnService.activeEngine.value == "OPENVPN") {
                    OpenVpnManager.stop(context)
                } else {
                    val stopIntent = Intent(context, V2RayVpnService::class.java).apply {
                        action = V2RayVpnService.ACTION_DISCONNECT
                    }
                    context.startService(stopIntent)
                }
            } else {
                val repo = ConfigRepository(context)
                val configs = repo.loadConfigs()
                val selected = configs.find { it.id == repo.getSelectedId() } ?: configs.firstOrNull()
                val prepare = VpnService.prepare(context)
                if (selected != null && prepare == null) {
                    if (selected.protocol.equals("OVPN", ignoreCase = true) || selected.ovpnConfig.isNotBlank()) {
                        OpenVpnManager.start(context, selected)
                    } else {
                        val startIntent = Intent(context, V2RayVpnService::class.java).apply {
                            action = V2RayVpnService.ACTION_CONNECT
                            putExtra(V2RayVpnService.EXTRA_XRAY_JSON, selected.xrayJson)
                            putExtra(V2RayVpnService.EXTRA_REMARK, selected.remark)
                        }
                        ContextCompat.startForegroundService(context, startIntent)
                    }
                } else {
                    val openApp = Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    context.startActivity(openApp)
                }
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_TOGGLE = "com.rayclient.v2ray.WIDGET_TOGGLE"

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NuvixWidgetProvider::class.java))
            for (id in ids) {
                updateAppWidget(context, manager, id)
            }
        }

        private fun updateAppWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_nuvix)
            val state = V2RayVpnService.vpnState.value
            val repo = ConfigRepository(context)
            val configs = repo.loadConfigs()
            val selected = configs.find { it.id == repo.getSelectedId() } ?: configs.firstOrNull()

            val statusText = when (state) {
                VpnState.CONNECTED -> "Connected • ${selected?.remark ?: "Active"}"
                VpnState.CONNECTING -> "Connecting..."
                VpnState.ERROR -> "Error"
                VpnState.DISCONNECTED -> selected?.remark ?: "Disconnected"
            }

            val btnText = if (state == VpnState.CONNECTED || state == VpnState.CONNECTING) {
                "Disconnect"
            } else {
                "Connect"
            }

            views.setTextViewText(R.id.widget_status, statusText)
            views.setTextViewText(R.id.widget_toggle_btn, btnText)

            val toggleIntent = Intent(context, NuvixWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_TOGGLE
            }
            val togglePending = PendingIntent.getBroadcast(
                context,
                0,
                toggleIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_toggle_btn, togglePending)

            val openIntent = Intent(context, MainActivity::class.java)
            val openPending = PendingIntent.getActivity(
                context,
                1,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            manager.updateAppWidget(widgetId, views)
        }
    }
}
