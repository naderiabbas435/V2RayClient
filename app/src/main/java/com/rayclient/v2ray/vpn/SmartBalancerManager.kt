package com.rayclient.v2ray.vpn

import android.content.Context
import android.content.SharedPreferences
import com.rayclient.v2ray.model.V2RayConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class SmartBalancerSettings(
    val enabled: Boolean = false,
    val maxNodes: Int = 6,
    val probeIntervalSec: Int = 30
)

/**
 * Official XTLS/Xray-core observatory + leastPing balancer builder.
 * Combines top N Xray-compatible configs into a single tunnel so Xray switches
 * seamlessly between healthy servers without dropping the Android VPN interface.
 */
object SmartBalancerManager {
    private const val PREFS_NAME = "nuvix_smart_balancer"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_MAX_NODES = "max_nodes"
    private const val KEY_PROBE_INTERVAL = "probe_interval"

    val nodeCountOptions = listOf(3, 5, 8)
    val intervalOptions = listOf(15, 30, 60)

    private val _settings = MutableStateFlow(SmartBalancerSettings())
    val settings: StateFlow<SmartBalancerSettings> = _settings.asStateFlow()

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = prefs(context)
            _settings.value = SmartBalancerSettings(
                enabled = p.getBoolean(KEY_ENABLED, false),
                maxNodes = p.getInt(KEY_MAX_NODES, 6).coerceIn(2, 12),
                probeIntervalSec = p.getInt(KEY_PROBE_INTERVAL, 30).coerceIn(10, 120)
            )
            initialized = true
        }
    }

    fun getSettings(context: Context): SmartBalancerSettings {
        init(context)
        return _settings.value
    }

    fun saveSettings(context: Context, updated: SmartBalancerSettings) {
        init(context)
        val normalized = updated.copy(
            maxNodes = updated.maxNodes.coerceIn(2, 12),
            probeIntervalSec = updated.probeIntervalSec.coerceIn(10, 120)
        )
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, normalized.enabled)
            .putInt(KEY_MAX_NODES, normalized.maxNodes)
            .putInt(KEY_PROBE_INTERVAL, normalized.probeIntervalSec)
            .apply()
        _settings.value = normalized
    }

    fun summaryLabel(s: SmartBalancerSettings): String {
        return if (!s.enabled) {
            "Off (single server)"
        } else {
            "Active • Top ${s.maxNodes} servers • ${s.probeIntervalSec}s probe"
        }
    }

    fun isXrayEligible(cfg: V2RayConfig): Boolean {
        val proto = cfg.protocol.uppercase()
        return proto in listOf("VLESS", "VMESS", "TROJAN", "SHADOWSOCKS", "SOCKS") &&
            cfg.xrayJson.isNotBlank() && cfg.xrayJson != "{}"
    }

    /**
     * Builds a unified Xray 26+ JSON config with observatory + routing.balancers (leastPing).
     * Returns null if fewer than 2 valid outbound nodes can be assembled.
     */
    fun buildBalancerJson(
        context: Context,
        primaryConfig: V2RayConfig,
        allConfigs: List<V2RayConfig>,
        settings: SmartBalancerSettings
    ): Pair<String, Int>? {
        val candidates = mutableListOf<V2RayConfig>()
        if (isXrayEligible(primaryConfig)) {
            candidates.add(primaryConfig)
        }
        val others = allConfigs
            .filter { it.id != primaryConfig.id && isXrayEligible(it) }
            .sortedWith(
                compareBy<V2RayConfig> {
                    val lat = it.latencyMs
                    if (lat != null && lat > 0L) 0 else 1
                }.thenBy {
                    val lat = it.latencyMs
                    if (lat != null && lat > 0L) lat else Long.MAX_VALUE
                }
            )
        candidates.addAll(others)
        val picked = candidates.take(settings.maxNodes)
        if (picked.size < 2) return null

        return runCatching {
            val antiDpi = AntiDpiManager.getSettings(context)
            val baseJson = XrayCoreManager.normalizeJsonForXray26(
                AntiDpiManager.injectIntoXrayJson(primaryConfig.xrayJson, antiDpi)
            )
            val root = JSONObject(baseJson)
            val outbounds = JSONArray()
            val selectorTags = JSONArray()
            val extraOutboundTags = HashSet<String>()
            val extraOutbounds = mutableListOf<JSONObject>()

            picked.forEachIndexed { idx, cfg ->
                val normalized = XrayCoreManager.normalizeJsonForXray26(
                    AntiDpiManager.injectIntoXrayJson(cfg.xrayJson, antiDpi)
                )
                val cfgObj = JSONObject(normalized)
                val cfgOuts = cfgObj.optJSONArray("outbounds") ?: return@forEachIndexed
                var mainOb: JSONObject? = null
                val byTag = HashMap<String, JSONObject>()
                for (i in 0 until cfgOuts.length()) {
                    val ob = cfgOuts.optJSONObject(i) ?: continue
                    val t = ob.optString("tag", "")
                    if (t.isNotBlank()) byTag[t] = ob
                    val proto = ob.optString("protocol", "").lowercase()
                    if (mainOb == null && proto !in listOf("freedom", "blackhole", "dns")) {
                        mainOb = JSONObject(ob.toString())
                    }
                }
                val ob = mainOb ?: return@forEachIndexed
                val nodeTag = "bal-node-$idx"
                ob.put("tag", nodeTag)
                outbounds.put(ob)
                selectorTags.put(nodeTag)

                // Keep any referenced dialerProxy outbound (e.g. nuvix-fragment) once
                val dialerTag = ob.optJSONObject("streamSettings")
                    ?.optJSONObject("sockopt")
                    ?.optString("dialerProxy", "")
                    ?.trim()
                    .orEmpty()
                if (dialerTag.isNotBlank() && !extraOutboundTags.contains(dialerTag)) {
                    byTag[dialerTag]?.let { helper ->
                        extraOutbounds.add(JSONObject(helper.toString()))
                        extraOutboundTags.add(dialerTag)
                    }
                }
            }

            if (selectorTags.length() < 2) return null

            // Append helper outbounds + standard direct/block
            extraOutbounds.forEach { outbounds.put(it) }
            if (!extraOutboundTags.contains("direct")) {
                outbounds.put(JSONObject().apply {
                    put("tag", "direct")
                    put("protocol", "freedom")
                })
            }
            if (!extraOutboundTags.contains("block")) {
                outbounds.put(JSONObject().apply {
                    put("tag", "block")
                    put("protocol", "blackhole")
                })
            }
            root.put("outbounds", outbounds)

            // Official Xray Observatory
            val observatory = JSONObject().apply {
                put("subjectSelector", selectorTags)
                put("probeURL", "http://www.gstatic.com/generate_204")
                put("probeInterval", "${settings.probeIntervalSec}s")
                put("enableConcurrency", true)
            }
            root.put("observatory", observatory)

            // Official Xray Routing Balancer (leastPing)
            val routing = root.optJSONObject("routing") ?: JSONObject().also { root.put("routing", it) }
            val balancer = JSONObject().apply {
                put("tag", "nuvix-auto-balancer")
                put("selector", selectorTags)
                put("strategy", JSONObject().put("type", "leastPing"))
            }
            routing.put("balancers", JSONArray().put(balancer))

            val rules = routing.optJSONArray("rules") ?: JSONArray()
            val updatedRules = JSONArray()
            for (i in 0 until rules.length()) {
                val r = rules.optJSONObject(i) ?: continue
                if (r.optString("outboundTag") == "proxy") {
                    r.remove("outboundTag")
                    r.put("balancerTag", "nuvix-auto-balancer")
                }
                updatedRules.put(r)
            }
            // Catch-all rule sending all TCP/UDP traffic through the balancer
            updatedRules.put(JSONObject().apply {
                put("type", "field")
                put("network", "tcp,udp")
                put("balancerTag", "nuvix-auto-balancer")
            })
            routing.put("rules", updatedRules)

            root.toString() to selectorTags.length()
        }.getOrNull()
    }
}
