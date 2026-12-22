package com.rayclient.v2ray.smartconnect

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Optional cross-user foreground app detector for Dual / Cloned / Parallel Apps.
 * Android's UsageStatsManager only sees User 0 events on many OEM ROMs (e.g., MIUI/HyperOS Dual Apps user 999),
 * whereas TYPE_WINDOW_STATE_CHANGED delivers the real packageName across all user profiles.
 * Reads ZERO screen content (canRetrieveWindowContent=false).
 */
class SmartAppConnectAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg.isBlank() || pkg == packageName) return
        SmartAppConnectManager.init(this)
        if (!SmartAppConnectManager.getSettings(this).enabled) return
        SmartAppConnectService.notifyForegroundPackage(this, pkg)
    }

    override fun onInterrupt() {
        // No ongoing speech/feedback to interrupt
    }
}
