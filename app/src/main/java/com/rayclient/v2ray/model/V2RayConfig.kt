package com.rayclient.v2ray.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class V2RayConfig(
    val id: String = UUID.randomUUID().toString(),
    val remark: String,
    val protocol: String,
    val address: String,
    val port: Int,
    val transport: String = "",
    val security: String = "",
    val rawUri: String,
    val xrayJson: String,
    val latencyMs: Long? = null,
    val subscriptionId: String? = null,
    val containerType: String = "",
    val isFavorite: Boolean = false,
    val categories: Set<String> = emptySet(),
    val inAll: Boolean = true,
    val pinnedByFolder: Map<String, Long> = emptyMap()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("remark", remark)
        put("protocol", protocol)
        put("address", address)
        put("port", port)
        put("transport", transport)
        put("security", security)
        put("rawUri", rawUri)
        put("xrayJson", xrayJson)
        if (latencyMs != null) put("latencyMs", latencyMs)
        if (subscriptionId != null) put("subscriptionId", subscriptionId)
        if (containerType.isNotBlank()) put("containerType", containerType)
        if (isFavorite) put("isFavorite", true)
        if (categories.isNotEmpty()) put("categories", JSONArray(categories.toList()))
        if (!inAll) put("inAll", false)
        if (pinnedByFolder.isNotEmpty()) {
            val pinObj = JSONObject()
            pinnedByFolder.forEach { (k, v) -> pinObj.put(k, v) }
            put("pinnedByFolder", pinObj)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): V2RayConfig = V2RayConfig(
            id = obj.optString("id", UUID.randomUUID().toString()),
            remark = obj.optString("remark", "Server"),
            protocol = obj.optString("protocol", "UNKNOWN"),
            address = obj.optString("address", ""),
            port = obj.optInt("port", 443),
            transport = obj.optString("transport", ""),
            security = obj.optString("security", ""),
            rawUri = obj.optString("rawUri", ""),
            xrayJson = obj.optString("xrayJson", "{}"),
            latencyMs = if (obj.has("latencyMs") && !obj.isNull("latencyMs")) obj.getLong("latencyMs") else null,
            subscriptionId = if (obj.has("subscriptionId") && !obj.isNull("subscriptionId")) obj.getString("subscriptionId") else null,
            containerType = obj.optString("containerType", ""),
            isFavorite = obj.optBoolean("isFavorite", false),
            categories = run {
                val arr = obj.optJSONArray("categories")
                if (arr == null) emptySet()
                else (0 until arr.length()).mapNotNull { i ->
                    arr.optString(i).takeIf { it.isNotBlank() }
                }.toSet()
            },
            inAll = obj.optBoolean("inAll", true),
            pinnedByFolder = run {
                val pinObj = obj.optJSONObject("pinnedByFolder") ?: return@run emptyMap()
                val map = LinkedHashMap<String, Long>()
                val keys = pinObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val ts = pinObj.optLong(k, 0L)
                    if (k.isNotBlank() && ts > 0L) map[k] = ts
                }
                map
            }
        )

        fun listToJson(list: List<V2RayConfig>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(jsonStr: String): List<V2RayConfig> {
            if (jsonStr.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(jsonStr)
                (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

data class SubscriptionItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val url: String,
    val lastUpdatedMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("url", url)
        put("lastUpdatedMs", lastUpdatedMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): SubscriptionItem = SubscriptionItem(
            id = obj.optString("id", UUID.randomUUID().toString()),
            name = obj.optString("name", "Subscription"),
            url = obj.optString("url", ""),
            lastUpdatedMs = obj.optLong("lastUpdatedMs", 0L)
        )

        fun listToJson(list: List<SubscriptionItem>): String {
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            return arr.toString()
        }

        fun listFromJson(jsonStr: String): List<SubscriptionItem> {
            if (jsonStr.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(jsonStr)
                (0 until arr.length()).map { fromJson(arr.getJSONObject(it)) }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}

enum class ThemeMode {
    SYSTEM, DARK, LIGHT
}

enum class AccentPreset(val label: String, val primaryHex: Long, val secondaryHex: Long) {
    OCEAN("Ocean Cyan", 0xFF0EA5E9, 0xFF38BDF8),
    SAMSUNG("One Blue", 0xFF2563EB, 0xFF60A5FA),
    EMERALD("Emerald", 0xFF10B981, 0xFF34D399),
    VIOLET("Violet", 0xFF8B5CF6, 0xFFA78BFA),
    CORAL("Coral", 0xFFF43F5E, 0xFFFB7185)
}

enum class EngineMode(val label: String, val subtitle: String) {
    AUTO("Auto", "Smart detect (Xray, sing-box, WireGuard, OpenVPN, NPV)"),
    XRAY("Xray", "Force Xray Core (VLESS, VMess, Trojan, SS, WG, SOCKS)"),
    SINGBOX("sing-box", "Force sing-box Core (Hysteria2, TUIC, Reality, VLESS, VMess, Trojan, SS, WG)"),
    WIREGUARD("WireGuard", "Force official WireGuard Core (.conf, wireguard://, wg://, awg://)"),
    OPENVPN("OpenVPN", "Force official OpenVPN Core (.ovpn profiles)"),
    NPV("NPV Tunnel", "Force NPV Tunnel (.npvt / .npvs) profiles"),
    TELEGRAM("Telegram", "Open MTProto & SOCKS5 proxies directly in Telegram")
}
