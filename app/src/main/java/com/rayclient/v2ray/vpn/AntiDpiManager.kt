package com.rayclient.v2ray.vpn

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class FragmentPreset(
    val label: String,
    val packets: String,
    val length: String,
    val interval: String
) {
    BALANCED("Balanced", "tlshello", "100-200", "10-20"),
    AGGRESSIVE("Aggressive", "tlshello", "10-30", "10-20"),
    CUSTOM("Custom", "tlshello", "100-200", "10-20")
}

data class AntiDpiSettings(
    val fragmentEnabled: Boolean = false,
    val fragmentPreset: FragmentPreset = FragmentPreset.BALANCED,
    val fragmentPackets: String = "tlshello",
    val fragmentLength: String = "100-200",
    val fragmentInterval: String = "10-20",
    val utlsOverride: String = "auto"
)

object AntiDpiManager {
    private const val PREFS_NAME = "nuvix_anti_dpi_settings"
    private const val KEY_FRAG_ENABLED = "frag_enabled"
    private const val KEY_FRAG_PRESET = "frag_preset"
    private const val KEY_FRAG_PACKETS = "frag_packets"
    private const val KEY_FRAG_LENGTH = "frag_length"
    private const val KEY_FRAG_INTERVAL = "frag_interval"
    private const val KEY_UTLS_OVERRIDE = "utls_override"
    const val FRAGMENT_OUTBOUND_TAG = "nuvix-fragment"

    val utlsOptions: List<String> = listOf("auto", "chrome", "firefox", "safari", "ios", "edge", "randomized")

    private val _settings = MutableStateFlow(AntiDpiSettings())
    val settings: StateFlow<AntiDpiSettings> = _settings.asStateFlow()

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = prefs(context)
            val presetName = p.getString(KEY_FRAG_PRESET, FragmentPreset.BALANCED.name) ?: FragmentPreset.BALANCED.name
            val preset = runCatching { FragmentPreset.valueOf(presetName) }.getOrDefault(FragmentPreset.BALANCED)
            _settings.value = AntiDpiSettings(
                fragmentEnabled = p.getBoolean(KEY_FRAG_ENABLED, false),
                fragmentPreset = preset,
                fragmentPackets = p.getString(KEY_FRAG_PACKETS, preset.packets) ?: preset.packets,
                fragmentLength = p.getString(KEY_FRAG_LENGTH, preset.length) ?: preset.length,
                fragmentInterval = p.getString(KEY_FRAG_INTERVAL, preset.interval) ?: preset.interval,
                utlsOverride = p.getString(KEY_UTLS_OVERRIDE, "auto") ?: "auto"
            )
            initialized = true
        }
    }

    fun getSettings(context: Context): AntiDpiSettings {
        init(context)
        return _settings.value
    }

    fun saveSettings(context: Context, updated: AntiDpiSettings) {
        init(context)
        val normalized = updated.copy(
            fragmentPackets = updated.fragmentPackets.trim().ifBlank { "tlshello" },
            fragmentLength = updated.fragmentLength.trim().ifBlank { "100-200" },
            fragmentInterval = updated.fragmentInterval.trim().ifBlank { "10-20" },
            utlsOverride = updated.utlsOverride.trim().lowercase().ifBlank { "auto" }
        )
        prefs(context).edit()
            .putBoolean(KEY_FRAG_ENABLED, normalized.fragmentEnabled)
            .putString(KEY_FRAG_PRESET, normalized.fragmentPreset.name)
            .putString(KEY_FRAG_PACKETS, normalized.fragmentPackets)
            .putString(KEY_FRAG_LENGTH, normalized.fragmentLength)
            .putString(KEY_FRAG_INTERVAL, normalized.fragmentInterval)
            .putString(KEY_UTLS_OVERRIDE, normalized.utlsOverride)
            .apply()
        _settings.value = normalized
    }

    fun summaryLabel(s: AntiDpiSettings): String {
        val parts = mutableListOf<String>()
        if (s.fragmentEnabled) {
            parts.add("Fragment: ${s.fragmentPreset.label}")
        }
        if (s.utlsOverride != "auto") {
            parts.add("uTLS: ${s.utlsOverride}")
        }
        return if (parts.isEmpty()) "Default (off)" else parts.joinToString(" • ")
    }

    fun injectIntoXrayJson(rawJson: String, s: AntiDpiSettings): String {
        if (rawJson.contains("nuvix-auto-balancer")) return rawJson
        if (!s.fragmentEnabled && s.utlsOverride == "auto") return rawJson
        return runCatching {
            val root = JSONObject(rawJson)
            val outbounds = root.optJSONArray("outbounds") ?: return rawJson

            var primaryOutbound: JSONObject? = null
            for (i in 0 until outbounds.length()) {
                val ob = outbounds.optJSONObject(i) ?: continue
                val proto = ob.optString("protocol", "").lowercase()
                if (proto !in listOf("freedom", "blackhole", "dns")) {
                    primaryOutbound = ob
                    break
                }
            }
            val proxy = primaryOutbound ?: return rawJson
            val ss = proxy.optJSONObject("streamSettings") ?: JSONObject().also { proxy.put("streamSettings", it) }
            val security = ss.optString("security", "").lowercase()

            // 1. Optional uTLS Fingerprint Override
            if (s.utlsOverride != "auto") {
                if (security == "tls") {
                    val tls = ss.optJSONObject("tlsSettings") ?: JSONObject().also { ss.put("tlsSettings", it) }
                    tls.put("fingerprint", s.utlsOverride)
                } else if (security == "reality") {
                    val reality = ss.optJSONObject("realitySettings") ?: JSONObject().also { ss.put("realitySettings", it) }
                    reality.put("fingerprint", s.utlsOverride)
                }
            }

            // 2. Optional TLS Fragment via dialerProxy (strictly for standard TLS; avoids breaking REALITY handshakes)
            if (s.fragmentEnabled && security == "tls") {
                val sockopt = ss.optJSONObject("sockopt") ?: JSONObject().also { ss.put("sockopt", it) }
                if (!sockopt.has("dialerProxy") || sockopt.optString("dialerProxy").isBlank()) {
                    sockopt.put("dialerProxy", FRAGMENT_OUTBOUND_TAG)
                    var hasFrag = false
                    for (i in 0 until outbounds.length()) {
                        if (outbounds.optJSONObject(i)?.optString("tag") == FRAGMENT_OUTBOUND_TAG) {
                            hasFrag = true
                            break
                        }
                    }
                    if (!hasFrag) {
                        val fragOutbound = JSONObject().apply {
                            put("tag", FRAGMENT_OUTBOUND_TAG)
                            put("protocol", "freedom")
                            put("settings", JSONObject().apply {
                                put("domainStrategy", "UseIPv4")
                                put("fragment", JSONObject().apply {
                                    put("packets", s.fragmentPackets.ifBlank { "tlshello" })
                                    put("length", s.fragmentLength.ifBlank { "100-200" })
                                    put("interval", s.fragmentInterval.ifBlank { "10-20" })
                                })
                            })
                            put("streamSettings", JSONObject().apply {
                                put("sockopt", JSONObject().apply {
                                    put("tcpNoDelay", true)
                                })
                            })
                        }
                        outbounds.put(fragOutbound)
                    }
                }
            }

            root.toString()
        }.getOrDefault(rawJson)
    }
}
