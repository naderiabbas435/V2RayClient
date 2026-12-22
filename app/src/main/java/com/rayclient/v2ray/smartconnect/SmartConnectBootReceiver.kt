package com.rayclient.v2ray.smartconnect

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restarts Smart App Connect monitoring after device reboot if enabled.
 */
class SmartConnectBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            SmartAppConnectManager.init(context)
            if (SmartAppConnectManager.getSettings(context).enabled &&
                SmartAppConnectManager.hasUsageAccessPermission(context)
            ) {
                SmartAppConnectManager.startMonitorService(context)
            }
        }
    }
}
