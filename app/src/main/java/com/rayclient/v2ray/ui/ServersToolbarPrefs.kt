package com.rayclient.v2ray.ui

import android.content.Context
import android.content.SharedPreferences

enum class ServersToolAction(val id: String, val label: String) {
    ADD("add", "Add Configuration"),
    IMPORT("import", "Import Configuration"),
    PING_ALL("ping", "Ping All"),
    SEARCH("search", "Search"),
    SORT("sort", "Sort Configurations"),
    EXPORT("export", "Export Configurations"),
    DELETE("delete", "Delete / Cleanup")
}

object ServersToolbarPrefs {
    private const val PREFS = "nuvix_servers_toolbar_prefs"
    private const val KEY_PINNED = "pinned_tool_ids"

    fun loadPinned(context: Context): List<ServersToolAction> {
        val sp: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = sp.getString(KEY_PINNED, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
            .mapNotNull { id -> ServersToolAction.entries.find { it.id == id.trim() } }
            .distinct()
    }

    fun savePinned(context: Context, list: List<ServersToolAction>) {
        val sp: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        sp.edit().putString(KEY_PINNED, list.distinct().joinToString(",") { it.id }).apply()
    }
}
