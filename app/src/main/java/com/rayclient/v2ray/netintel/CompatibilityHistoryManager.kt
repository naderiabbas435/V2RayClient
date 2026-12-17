package com.rayclient.v2ray.netintel

import android.content.Context

class CompatibilityHistoryManager(context: Context) {
    private val prefs = context.getSharedPreferences("nuvix_net_intel", Context.MODE_PRIVATE)

    fun loadCustomServices(): List<ServicePreset> {
        return NetIntelJson.presetsFromJson(prefs.getString(KEY_CUSTOM_SERVICES, "") ?: "")
    }

    fun saveCustomServices(list: List<ServicePreset>) {
        prefs.edit().putString(KEY_CUSTOM_SERVICES, NetIntelJson.presetsToJson(list)).apply()
    }

    fun loadAppRecords(): List<AppTestRecord> {
        return NetIntelJson.appRecordsFromJson(prefs.getString(KEY_APP_RECORDS, "") ?: "")
    }

    fun saveAppRecords(list: List<AppTestRecord>) {
        prefs.edit().putString(KEY_APP_RECORDS, NetIntelJson.appRecordsToJson(list.take(100))).apply()
    }

    fun loadComparisons(): List<ConfigComparisonRow> {
        return NetIntelJson.comparisonsFromJson(prefs.getString(KEY_COMPARISONS, "") ?: "")
    }

    fun saveComparisons(list: List<ConfigComparisonRow>) {
        prefs.edit().putString(KEY_COMPARISONS, NetIntelJson.comparisonsToJson(list.take(150))).apply()
    }

    companion object {
        private const val KEY_CUSTOM_SERVICES = "custom_services_json"
        private const val KEY_APP_RECORDS = "app_test_records_json"
        private const val KEY_COMPARISONS = "config_comparisons_json"
    }
}
