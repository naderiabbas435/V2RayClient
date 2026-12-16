package com.rayclient.v2ray.data

import android.content.Context
import com.rayclient.v2ray.model.AccentPreset
import com.rayclient.v2ray.model.EngineMode
import com.rayclient.v2ray.model.SubscriptionItem
import com.rayclient.v2ray.model.ThemeMode
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.parser.V2RayConfigParser

class ConfigRepository(context: Context) {
    private val prefs = context.getSharedPreferences("v2ray_client_prefs", Context.MODE_PRIVATE)

    fun loadConfigs(): List<V2RayConfig> {
        val raw = prefs.getString(KEY_CONFIGS, "") ?: ""
        return V2RayConfig.listFromJson(raw).map { cfg ->
            if (cfg.protocol.equals("OPENVPN", ignoreCase = true)) {
                cfg
            } else if (cfg.rawUri.isNotBlank()) {
                val reparsed = V2RayConfigParser.parseSingleUri(cfg.rawUri)
                if (reparsed != null) {
                    cfg.copy(
                        xrayJson = reparsed.xrayJson,
                        transport = cfg.transport.ifBlank { reparsed.transport },
                        security = cfg.security.ifBlank { reparsed.security }
                    )
                } else cfg
            } else {
                cfg
            }
        }
    }

    fun saveConfigs(configs: List<V2RayConfig>) {
        prefs.edit().putString(KEY_CONFIGS, V2RayConfig.listToJson(configs)).apply()
    }

    fun loadSubscriptions(): List<SubscriptionItem> {
        val raw = prefs.getString(KEY_SUBS, "") ?: ""
        return SubscriptionItem.listFromJson(raw)
    }

    fun saveSubscriptions(subs: List<SubscriptionItem>) {
        prefs.edit().putString(KEY_SUBS, SubscriptionItem.listToJson(subs)).apply()
    }

    fun getSelectedId(): String? = prefs.getString(KEY_SELECTED_ID, null)

    fun setSelectedId(id: String?) {
        prefs.edit().putString(KEY_SELECTED_ID, id).apply()
    }

    fun getEngineMode(): EngineMode {
        val name = prefs.getString(KEY_ENGINE_MODE, EngineMode.AUTO.name)
        return try {
            EngineMode.valueOf(name ?: EngineMode.AUTO.name)
        } catch (_: Exception) {
            EngineMode.AUTO
        }
    }

    fun setEngineMode(mode: EngineMode) {
        prefs.edit().putString(KEY_ENGINE_MODE, mode.name).apply()
    }

    fun getOpenVpnCreds(configId: String): Pair<String, String> {
        val user = prefs.getString("ovpn_user_$configId", "") ?: ""
        val pass = prefs.getString("ovpn_pass_$configId", "") ?: ""
        return user to pass
    }

    fun saveOpenVpnCreds(configId: String, username: String, password: String) {
        prefs.edit()
            .putString("ovpn_user_$configId", username)
            .putString("ovpn_pass_$configId", password)
            .apply()
    }

    fun removeOpenVpnCreds(configIds: Collection<String>) {
        if (configIds.isEmpty()) return
        val editor = prefs.edit()
        configIds.forEach { id ->
            editor.remove("ovpn_user_$id")
            editor.remove("ovpn_pass_$id")
        }
        editor.apply()
    }

    fun getThemeMode(): ThemeMode {
        val name = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return try {
            ThemeMode.valueOf(name ?: ThemeMode.SYSTEM.name)
        } catch (_: Exception) {
            ThemeMode.SYSTEM
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun getDynamicColor(): Boolean = prefs.getBoolean(KEY_DYNAMIC_COLOR, true)

    fun setDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
    }

    fun getAccentPreset(): AccentPreset {
        val name = prefs.getString(KEY_ACCENT, AccentPreset.OCEAN.name)
        return try {
            AccentPreset.valueOf(name ?: AccentPreset.OCEAN.name)
        } catch (_: Exception) {
            AccentPreset.OCEAN
        }
    }

    fun setAccentPreset(preset: AccentPreset) {
        prefs.edit().putString(KEY_ACCENT, preset.name).apply()
    }

    fun loadCustomCategories(): List<String> {
        val raw = prefs.getString(KEY_CUSTOM_CATEGORIES, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                arr.optString(i).trim().takeIf { it.isNotBlank() }
            }.distinct()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomCategories(categories: List<String>) {
        val arr = org.json.JSONArray(categories.map { it.trim() }.filter { it.isNotBlank() }.distinct())
        prefs.edit().putString(KEY_CUSTOM_CATEGORIES, arr.toString()).apply()
    }

    fun getLastConnectedAtMs(): Long = prefs.getLong(KEY_LAST_CONNECTED_AT_MS, 0L)

    fun setLastConnectedAtMs(ts: Long) {
        prefs.edit().putLong(KEY_LAST_CONNECTED_AT_MS, ts).apply()
    }

    companion object {
        private const val KEY_LAST_CONNECTED_AT_MS = "last_connected_at_ms"
        private const val KEY_CUSTOM_CATEGORIES = "custom_categories_json"
        private const val KEY_CONFIGS = "configs_json"
        private const val KEY_SUBS = "subscriptions_json"
        private const val KEY_SELECTED_ID = "selected_config_id"
        private const val KEY_ENGINE_MODE = "engine_mode"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_ACCENT = "accent_preset"
    }
}
