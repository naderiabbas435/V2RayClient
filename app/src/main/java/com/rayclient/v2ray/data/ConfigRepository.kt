package com.rayclient.v2ray.data

import android.content.Context
import com.rayclient.v2ray.model.V2RayConfig

class ConfigRepository(context: Context) {
    private val prefs = context.getSharedPreferences("v2ray_client_prefs", Context.MODE_PRIVATE)

    fun loadConfigs(): List<V2RayConfig> {
        val raw = prefs.getString(KEY_CONFIGS, "") ?: ""
        return V2RayConfig.listFromJson(raw)
    }

    fun saveConfigs(configs: List<V2RayConfig>) {
        prefs.edit().putString(KEY_CONFIGS, V2RayConfig.listToJson(configs)).apply()
    }

    fun getSelectedId(): String? = prefs.getString(KEY_SELECTED_ID, null)

    fun setSelectedId(id: String?) {
        prefs.edit().putString(KEY_SELECTED_ID, id).apply()
    }

    companion object {
        private const val KEY_CONFIGS = "configs_json"
        private const val KEY_SELECTED_ID = "selected_config_id"
    }
}
