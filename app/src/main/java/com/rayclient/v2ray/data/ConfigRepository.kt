package com.rayclient.v2ray.data

import android.content.Context
import com.rayclient.v2ray.model.AccentPreset
import com.rayclient.v2ray.model.SubscriptionItem
import com.rayclient.v2ray.model.ThemeMode
import com.rayclient.v2ray.model.V2RayConfig
import org.json.JSONArray
import org.json.JSONObject

class ConfigRepository(context: Context) {
    private val prefs = context.getSharedPreferences("nuvix_vpn_prefs", Context.MODE_PRIVATE)

    fun saveConfigs(configs: List<V2RayConfig>) {
        val arr = JSONArray()
        configs.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("remark", c.remark)
                put("protocol", c.protocol)
                put("address", c.address)
                put("port", c.port)
                put("transport", c.transport)
                put("security", c.security)
                put("rawUri", c.rawUri)
                put("xrayJson", c.xrayJson)
                if (c.latencyMs != null) put("latencyMs", c.latencyMs)
                if (c.subscriptionId != null) put("subscriptionId", c.subscriptionId)
                if (c.extraMeta.isNotEmpty()) put("extraMeta", c.extraMeta)
                if (c.ovpnUsername.isNotEmpty()) put("ovpnUsername", c.ovpnUsername)
                if (c.ovpnPassword.isNotEmpty()) put("ovpnPassword", c.ovpnPassword)
                if (c.isLockedContainer) put("isLockedContainer", true)
            })
        }
        prefs.edit().putString("configs_json", arr.toString()).apply()
    }

    fun loadConfigs(): List<V2RayConfig> {
        val raw = prefs.getString("configs_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                V2RayConfig(
                    id = obj.getString("id"),
                    remark = obj.getString("remark"),
                    protocol = obj.getString("protocol"),
                    address = obj.getString("address"),
                    port = obj.getInt("port"),
                    transport = obj.optString("transport", "TCP"),
                    security = obj.optString("security", ""),
                    rawUri = obj.getString("rawUri"),
                    xrayJson = obj.optString("xrayJson", ""),
                    latencyMs = if (obj.has("latencyMs")) obj.getLong("latencyMs") else null,
                    subscriptionId = if (obj.has("subscriptionId")) obj.getString("subscriptionId") else null,
                    extraMeta = obj.optString("extraMeta", ""),
                    ovpnUsername = obj.optString("ovpnUsername", ""),
                    ovpnPassword = obj.optString("ovpnPassword", ""),
                    isLockedContainer = obj.optBoolean("isLockedContainer", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSubscriptions(subs: List<SubscriptionItem>) {
        val arr = JSONArray()
        subs.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("url", s.url)
                put("lastUpdatedMs", s.lastUpdatedMs)
            })
        }
        prefs.edit().putString("subscriptions_json", arr.toString()).apply()
    }

    fun loadSubscriptions(): List<SubscriptionItem> {
        val raw = prefs.getString("subscriptions_json", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                SubscriptionItem(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    url = obj.getString("url"),
                    lastUpdatedMs = obj.optLong("lastUpdatedMs", System.currentTimeMillis())
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getSelectedId(): String? = prefs.getString("selected_id", null)
    fun setSelectedId(id: String?) = prefs.edit().putString("selected_id", id).apply()

    fun getThemeMode(): ThemeMode {
        val name = prefs.getString("theme_mode", ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name
        return runCatching { ThemeMode.valueOf(name) }.getOrDefault(ThemeMode.SYSTEM)
    }
    fun setThemeMode(mode: ThemeMode) = prefs.edit().putString("theme_mode", mode.name).apply()

    fun getDynamicColor(): Boolean = prefs.getBoolean("dynamic_color", true)
    fun setDynamicColor(enabled: Boolean) = prefs.edit().putBoolean("dynamic_color", enabled).apply()

    fun getAccentPreset(): AccentPreset {
        val name = prefs.getString("accent_preset", AccentPreset.EMERALD.name) ?: AccentPreset.EMERALD.name
        return runCatching { AccentPreset.valueOf(name) }.getOrDefault(AccentPreset.EMERALD)
    }
    fun setAccentPreset(preset: AccentPreset) = prefs.edit().putString("accent_preset", preset.name).apply()
}
