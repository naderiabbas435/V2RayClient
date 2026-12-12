package com.rayclient.v2ray.model

import java.util.UUID

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Dark"),
    LIGHT("Light")
}

enum class AccentPreset(val label: String, val primaryHex: Long, val secondaryHex: Long) {
    EMERALD("Nuvix Emerald", 0xFF10B981, 0xFF38BDF8),
    OCEAN("Ocean Blue", 0xFF3B82F6, 0xFF06B6D4),
    VIOLET("Royal Violet", 0xFF8B5CF6, 0xFFEC4899),
    AMBER("Solar Amber", 0xFFF59E0B, 0xFFF97316),
    CRIMSON("Crimson", 0xFFEF4444, 0xFFF43F5E)
}

data class V2RayConfig(
    val id: String = UUID.randomUUID().toString(),
    val remark: String,
    val protocol: String,
    val address: String,
    val port: Int,
    val transport: String = "TCP",
    val security: String = "",
    val rawUri: String,
    val xrayJson: String,
    val latencyMs: Long? = null,
    val subscriptionId: String? = null,
    val extraMeta: String = "",
    val ovpnUsername: String = "",
    val ovpnPassword: String = "",
    val isLockedContainer: Boolean = false
)

data class SubscriptionItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val lastUpdatedMs: Long = System.currentTimeMillis()
)
