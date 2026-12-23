package com.rayclient.v2ray.smartconnect

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

/**
 * Cross-user foreground app detector for Dual / Cloned / Parallel Apps and Work Profile.
 * Uses TYPE_WINDOW_STATE_CHANGED with fullscreen/class filtering to avoid false triggers
 * from transient popups, toasts, or system dialogs.
 * Reads ZERO screen content (canRetrieveWindowContent=false).
 */
class SmartAppConnectAccessibilityService : AccessibilityService() {

    private val transientClasses = setOf(
        "android.widget.Toast",
        "android.widget.PopupWindow",
        "android.app.Dialog",
        "android.app.AlertDialog"
    )

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.trim() ?: return
        if (pkg.isBlank() || pkg == packageName) return

        val cls = event.className?.toString().orEmpty()
        if (cls in transientClasses) return
        // Ignore small non-fullscreen floating overlays when class is clearly a widget/overlay
        if (!event.isFullScreen && (cls.startsWith("android.widget.") || cls.contains("InputMethod", ignoreCase = true))) {
            return
        }

        SmartAppConnectManager.init(this)
        if (!SmartAppConnectManager.getSettings(this).enabled) return
        SmartAppConnectService.notifyForegroundPackage(this, pkg)
    }

    override fun onInterrupt() {
        // No ongoing speech/feedback to interrupt
    }
}
