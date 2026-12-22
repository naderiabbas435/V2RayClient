package com.rayclient.v2ray.dns

import android.content.Context
import android.content.SharedPreferences
import com.rayclient.v2ray.model.EngineMode
import com.rayclient.v2ray.vpn.ResolvedEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.UUID

enum class DnsMode(val label: String, val shortLabel: String, val description: String) {
    SYSTEM(
        label = "System DNS",
        shortLabel = "System",
        description = "Use your device's default network DNS without overriding."
    ),
    CUSTOM(
        label = "Custom DNS",
        shortLabel = "Custom",
        description = "Specify IPv4 or IPv6 primary and secondary DNS servers."
    ),
    DOH(
        label = "DNS over HTTPS (DoH)",
        shortLabel = "DoH",
        description = "Encrypt DNS queries over HTTPS (e.g. https://cloudflare-dns.com/dns-query)."
    ),
    DOT(
        label = "DNS over TLS (DoT)",
        shortLabel = "DoT",
        description = "Encrypt DNS queries over TLS (e.g. dns.google:853)."
    )
}

data class DnsPreset(
    val id: String,
    val name: String,
    val mode: DnsMode,
    val primary: String,
    val secondary: String = "",
    val dotPort: Int = 853,
    val isBuiltIn: Boolean = false
)

data class DnsSettings(
    val enabled: Boolean = false,
    val mode: DnsMode = DnsMode.SYSTEM,
    val primary: String = "1.1.1.1",
    val secondary: String = "8.8.8.8",
    val dohUrl: String = "https://cloudflare-dns.com/dns-query",
    val dotHost: String = "dns.google",
    val dotPort: Int = 853,
    val selectedPresetId: String? = "cf_std"
)

data class DnsSupportStatus(
    val supported: Boolean,
    val note: String
)

object DnsSettingsManager {
    private const val PREFS_NAME = "nuvix_dns_settings"
    private const val KEY_ENABLED = "dns_enabled"
    private const val KEY_MODE = "dns_mode"
    private const val KEY_PRIMARY = "dns_primary"
    private const val KEY_SECONDARY = "dns_secondary"
    private const val KEY_DOH_URL = "dns_doh_url"
    private const val KEY_DOT_HOST = "dns_dot_host"
    private const val KEY_DOT_PORT = "dns_dot_port"
    private const val KEY_PRESET_ID = "dns_preset_id"
    private const val KEY_CUSTOM_PRESETS = "dns_custom_presets"

    val builtInPresets: List<DnsPreset> = listOf(
        DnsPreset("cf_std", "Cloudflare", DnsMode.CUSTOM, "1.1.1.1", "1.0.0.1", isBuiltIn = true),
        DnsPreset("google_std", "Google DNS", DnsMode.CUSTOM, "8.8.8.8", "8.8.4.4", isBuiltIn = true),
        DnsPreset("quad9_std", "Quad9", DnsMode.CUSTOM, "9.9.9.9", "149.112.112.112", isBuiltIn = true),
        DnsPreset("cf_v6", "Cloudflare IPv6", DnsMode.CUSTOM, "2606:4700:4700::1111", "2606:4700:4700::1001", isBuiltIn = true),
        DnsPreset("cf_doh", "Cloudflare DoH", DnsMode.DOH, "https://cloudflare-dns.com/dns-query", isBuiltIn = true),
        DnsPreset("google_doh", "Google DoH", DnsMode.DOH, "https://dns.google/dns-query", isBuiltIn = true),
        DnsPreset("adguard_doh", "AdGuard DoH", DnsMode.DOH, "https://dns.adguard-dns.com/dns-query", isBuiltIn = true),
        DnsPreset("cf_dot", "Cloudflare DoT", DnsMode.DOT, "one.one.one.one", dotPort = 853, isBuiltIn = true),
        DnsPreset("google_dot", "Google DoT", DnsMode.DOT, "dns.google", dotPort = 853, isBuiltIn = true)
    )

    private val _settings = MutableStateFlow(DnsSettings())
    val settings: StateFlow<DnsSettings> = _settings.asStateFlow()

    private val _customPresets = MutableStateFlow<List<DnsPreset>>(emptyList())
    val customPresets: StateFlow<List<DnsPreset>> = _customPresets.asStateFlow()

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = prefs(context)
            val modeName = p.getString(KEY_MODE, DnsMode.SYSTEM.name) ?: DnsMode.SYSTEM.name
            val mode = runCatching { DnsMode.valueOf(modeName) }.getOrDefault(DnsMode.SYSTEM)
            _settings.value = DnsSettings(
                enabled = p.getBoolean(KEY_ENABLED, false),
                mode = mode,
                primary = p.getString(KEY_PRIMARY, "1.1.1.1") ?: "1.1.1.1",
                secondary = p.getString(KEY_SECONDARY, "8.8.8.8") ?: "8.8.8.8",
                dohUrl = p.getString(KEY_DOH_URL, "https://cloudflare-dns.com/dns-query")
                    ?: "https://cloudflare-dns.com/dns-query",
                dotHost = p.getString(KEY_DOT_HOST, "dns.google") ?: "dns.google",
                dotPort = p.getInt(KEY_DOT_PORT, 853).coerceIn(1, 65535),
                selectedPresetId = p.getString(KEY_PRESET_ID, null)
            )
            _customPresets.value = loadCustomPresets(p)
            initialized = true
        }
    }

    fun getSettings(context: Context): DnsSettings {
        init(context)
        return _settings.value
    }

    fun saveSettings(context: Context, updated: DnsSettings) {
        init(context)
        val normalized = updated.copy(
            primary = updated.primary.trim(),
            secondary = updated.secondary.trim(),
            dohUrl = updated.dohUrl.trim(),
            dotHost = updated.dotHost.trim(),
            dotPort = updated.dotPort.coerceIn(1, 65535)
        )
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, normalized.enabled)
            .putString(KEY_MODE, normalized.mode.name)
            .putString(KEY_PRIMARY, normalized.primary)
            .putString(KEY_SECONDARY, normalized.secondary)
            .putString(KEY_DOH_URL, normalized.dohUrl)
            .putString(KEY_DOT_HOST, normalized.dotHost)
            .putInt(KEY_DOT_PORT, normalized.dotPort)
            .putString(KEY_PRESET_ID, normalized.selectedPresetId)
            .apply()
        _settings.value = normalized
    }

    fun resetToDefault(context: Context) {
        saveSettings(context, DnsSettings())
    }

    fun allPresets(context: Context): List<DnsPreset> {
        init(context)
        return builtInPresets + _customPresets.value
    }

    fun addOrUpdateCustomPreset(
        context: Context,
        name: String,
        mode: DnsMode,
        primary: String,
        secondary: String = "",
        dotPort: Int = 853,
        existingId: String? = null
    ): DnsPreset {
        init(context)
        val id = existingId ?: ("custom_" + UUID.randomUUID().toString().take(8))
        val preset = DnsPreset(
            id = id,
            name = name.trim().ifBlank { "Custom DNS" },
            mode = mode,
            primary = primary.trim(),
            secondary = secondary.trim(),
            dotPort = dotPort.coerceIn(1, 65535),
            isBuiltIn = false
        )
        val current = _customPresets.value.toMutableList()
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) current[idx] = preset else current.add(preset)
        persistCustomPresets(prefs(context), current)
        _customPresets.value = current
        return preset
    }

    fun deleteCustomPreset(context: Context, id: String) {
        init(context)
        val current = _customPresets.value.filterNot { it.id == id }
        persistCustomPresets(prefs(context), current)
        _customPresets.value = current
        if (_settings.value.selectedPresetId == id) {
            saveSettings(context, _settings.value.copy(selectedPresetId = null))
        }
    }

    private fun loadCustomPresets(p: SharedPreferences): List<DnsPreset> {
        val raw = p.getString(KEY_CUSTOM_PRESETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<DnsPreset>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val mode = runCatching {
                    DnsMode.valueOf(obj.optString("mode", DnsMode.CUSTOM.name))
                }.getOrDefault(DnsMode.CUSTOM)
                list.add(
                    DnsPreset(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        name = obj.optString("name", "Custom"),
                        mode = mode,
                        primary = obj.optString("primary", ""),
                        secondary = obj.optString("secondary", ""),
                        dotPort = obj.optInt("dotPort", 853).coerceIn(1, 65535),
                        isBuiltIn = false
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun persistCustomPresets(p: SharedPreferences, list: List<DnsPreset>) {
        val arr = JSONArray()
        list.forEach { preset ->
            arr.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("mode", preset.mode.name)
                    put("primary", preset.primary)
                    put("secondary", preset.secondary)
                    put("dotPort", preset.dotPort)
                }
            )
        }
        p.edit().putString(KEY_CUSTOM_PRESETS, arr.toString()).apply()
    }

    // Strict, offline-safe validation helpers
    private val ipv4Regex = Regex(
        "^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$"
    )
    private val ipv6Regex = Regex(
        "^(([0-9a-fA-F]{1,4}:){7}[0-9a-fA-F]{1,4}|([0-9a-fA-F]{1,4}:){1,7}:|([0-9a-fA-F]{1,4}:){1,6}:[0-9a-fA-F]{1,4}|([0-9a-fA-F]{1,4}:){1,5}(:[0-9a-fA-F]{1,4}){1,2}|([0-9a-fA-F]{1,4}:){1,4}(:[0-9a-fA-F]{1,4}){1,3}|([0-9a-fA-F]{1,4}:){1,3}(:[0-9a-fA-F]{1,4}){1,4}|([0-9a-fA-F]{1,4}:){1,2}(:[0-9a-fA-F]{1,4}){1,5}|[0-9a-fA-F]{1,4}:((:[0-9a-fA-F]{1,4}){1,6})|:((:[0-9a-fA-F]{1,4}){1,7}|:)|::1)$"
    )
    private val hostnameRegex = Regex(
        "^(?=.{1,253}$)([a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,63}$"
    )

    fun isValidIp(value: String): Boolean {
        val v = value.trim()
        if (v.isEmpty()) return false
        return ipv4Regex.matches(v) || ipv6Regex.matches(v)
    }

    fun isValidDohUrl(value: String): Boolean {
        val v = value.trim()
        if (!v.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val uri = URI(v)
            val host = uri.host ?: return@runCatching false
            host.isNotBlank() && (isValidIp(host) || hostnameRegex.matches(host))
        }.getOrDefault(false)
    }

    fun isValidDotHost(value: String): Boolean {
        val v = value.trim()
        if (v.isEmpty()) return false
        return isValidIp(v) || hostnameRegex.matches(v)
    }

    fun validate(settings: DnsSettings): String? {
        if (!settings.enabled || settings.mode == DnsMode.SYSTEM) return null
        return when (settings.mode) {
            DnsMode.SYSTEM -> null
            DnsMode.CUSTOM -> {
                if (!isValidIp(settings.primary)) "Enter a valid IPv4 or IPv6 primary DNS address."
                else if (settings.secondary.isNotBlank() && !isValidIp(settings.secondary)) {
                    "Secondary DNS must be a valid IPv4 or IPv6 address."
                } else null
            }
            DnsMode.DOH -> {
                if (!isValidDohUrl(settings.dohUrl)) "Enter a valid HTTPS DoH URL (e.g. https://cloudflare-dns.com/dns-query)."
                else null
            }
            DnsMode.DOT -> {
                if (!isValidDotHost(settings.dotHost)) "Enter a valid DoT hostname or IP (e.g. dns.google)."
                else if (settings.dotPort !in 1..65535) "DoT port must be between 1 and 65535."
                else null
            }
        }
    }

    fun getSupport(engineMode: EngineMode, mode: DnsMode): DnsSupportStatus {
        return when (engineMode) {
            EngineMode.AUTO, EngineMode.XRAY, EngineMode.SINGBOX, EngineMode.NPV ->
                DnsSupportStatus(true, "Supported on ${engineMode.label}")
            EngineMode.WIREGUARD -> when (mode) {
                DnsMode.SYSTEM, DnsMode.CUSTOM ->
                    DnsSupportStatus(true, "Supported on WireGuard / AmneziaWG")
                DnsMode.DOH, DnsMode.DOT ->
                    DnsSupportStatus(false, "Unsupported: WireGuard/AmneziaWG only supports plain IPv4/IPv6 DNS in config.")
            }
            EngineMode.OPENVPN -> when (mode) {
                DnsMode.SYSTEM, DnsMode.CUSTOM ->
                    DnsSupportStatus(true, "Supported on OpenVPN")
                DnsMode.DOH, DnsMode.DOT ->
                    DnsSupportStatus(false, "Unsupported: OpenVPN only supports plain IPv4/IPv6 DNS overrides.")
            }
            EngineMode.TELEGRAM ->
                DnsSupportStatus(false, "Unsupported: Telegram Proxy does not create a device VPN tunnel.")
        }
    }

    fun getResolvedSupport(engine: ResolvedEngine, mode: DnsMode): DnsSupportStatus {
        return when (engine) {
            ResolvedEngine.XRAY, ResolvedEngine.SINGBOX, ResolvedEngine.NPV ->
                DnsSupportStatus(true, "Supported on ${engine.coreName}")
            ResolvedEngine.WIREGUARD -> when (mode) {
                DnsMode.SYSTEM, DnsMode.CUSTOM -> DnsSupportStatus(true, "Supported on WireGuard Core")
                DnsMode.DOH, DnsMode.DOT -> DnsSupportStatus(false, "Unsupported on WireGuard Core")
            }
            ResolvedEngine.OPENVPN -> when (mode) {
                DnsMode.SYSTEM, DnsMode.CUSTOM -> DnsSupportStatus(true, "Supported on OpenVPN Core")
                DnsMode.DOH, DnsMode.DOT -> DnsSupportStatus(false, "Unsupported on OpenVPN Core")
            }
            ResolvedEngine.TELEGRAM ->
                DnsSupportStatus(false, "Unsupported on Telegram Proxy")
        }
    }

    fun summaryLabel(settings: DnsSettings): String {
        if (!settings.enabled || settings.mode == DnsMode.SYSTEM) return "System DNS"
        return when (settings.mode) {
            DnsMode.SYSTEM -> "System DNS"
            DnsMode.CUSTOM -> if (settings.secondary.isNotBlank()) {
                "Custom • ${settings.primary}, ${settings.secondary}"
            } else {
                "Custom • ${settings.primary}"
            }
            DnsMode.DOH -> "DoH • ${settings.dohUrl.removePrefix("https://")}"
            DnsMode.DOT -> "DoT • ${settings.dotHost}:${settings.dotPort}"
        }
    }

    /**
     * DNS IP addresses to register on Android's VpnService.Builder.
     * Returns an empty list for System DNS (no override).
     * For DoH/DoT, returns safe bootstrap IPs so initial tunnel queries resolve without looping.
     */
    fun resolveBuilderDnsServers(settings: DnsSettings): List<String> {
        if (!settings.enabled || settings.mode == DnsMode.SYSTEM) return emptyList()
        return when (settings.mode) {
            DnsMode.SYSTEM -> emptyList()
            DnsMode.CUSTOM -> buildList {
                if (isValidIp(settings.primary)) add(settings.primary.trim())
                if (settings.secondary.isNotBlank() && isValidIp(settings.secondary)) add(settings.secondary.trim())
            }
            DnsMode.DOH, DnsMode.DOT -> listOf("1.1.1.1", "8.8.8.8")
        }
    }

    /**
     * Injects custom DNS / DoH / DoT directly into an Xray JSON config payload.
     */
    fun injectIntoXrayJson(rawJson: String, settings: DnsSettings): String {
        if (!settings.enabled || settings.mode == DnsMode.SYSTEM) return rawJson
        if (validate(settings) != null) return rawJson
        return runCatching {
            val root = JSONObject(rawJson)
            val servers = JSONArray()
            when (settings.mode) {
                DnsMode.SYSTEM -> return rawJson
                DnsMode.CUSTOM -> {
                    servers.put(settings.primary.trim())
                    if (settings.secondary.isNotBlank()) servers.put(settings.secondary.trim())
                }
                DnsMode.DOH -> {
                    servers.put(settings.dohUrl.trim())
                }
                DnsMode.DOT -> {
                    val host = settings.dotHost.trim()
                    val formatted = if (settings.dotPort == 853) "tls://$host" else "tls://$host:${settings.dotPort}"
                    servers.put(formatted)
                }
            }
            root.put("dns", JSONObject().apply {
                put("servers", servers)
                put("queryStrategy", "UseIP")
            })
            root.toString()
        }.getOrDefault(rawJson)
    }

    /**
     * Injects custom DNS / DoH / DoT directly into a sing-box JSON config payload.
     */
    fun injectIntoSingBoxJson(rawJson: String, settings: DnsSettings): String {
        if (!settings.enabled || settings.mode == DnsMode.SYSTEM) return rawJson
        if (validate(settings) != null) return rawJson
        return runCatching {
            val root = JSONObject(rawJson)
            val servers = JSONArray()
            when (settings.mode) {
                DnsMode.SYSTEM -> return rawJson
                DnsMode.CUSTOM -> {
                    servers.put(JSONObject().apply {
                        put("tag", "nuvix-primary")
                        put("address", settings.primary.trim())
                    })
                    if (settings.secondary.isNotBlank()) {
                        servers.put(JSONObject().apply {
                            put("tag", "nuvix-secondary")
                            put("address", settings.secondary.trim())
                        })
                    }
                }
                DnsMode.DOH -> {
                    servers.put(JSONObject().apply {
                        put("tag", "nuvix-doh")
                        put("address", settings.dohUrl.trim())
                    })
                }
                DnsMode.DOT -> {
                    val host = settings.dotHost.trim()
                    val addr = if (settings.dotPort == 853) "tls://$host" else "tls://$host:${settings.dotPort}"
                    servers.put(JSONObject().apply {
                        put("tag", "nuvix-dot")
                        put("address", addr)
                    })
                }
            }
            servers.put(JSONObject().apply {
                put("tag", "nuvix-local")
                put("address", "local")
                put("detour", "direct")
            })
            root.put("dns", JSONObject().apply {
                put("servers", servers)
                put("final", servers.getJSONObject(0).getString("tag"))
            })
            root.toString(2)
        }.getOrDefault(rawJson)
    }
}
