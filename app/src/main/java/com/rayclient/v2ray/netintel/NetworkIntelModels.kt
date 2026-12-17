package com.rayclient.v2ray.netintel

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class TestStatus {
    PASS, WARNING, FAIL, UNKNOWN, NOT_TESTED
}

enum class CompatibilityRank(val label: String) {
    FUNCTIONAL("Functional"),
    ACCESSIBLE("Accessible"),
    LIMITED("Limited"),
    BLOCKED("Blocked"),
    FAILED("Failed"),
    UNKNOWN("Unknown")
}

enum class FailureCause(val label: String) {
    NONE("None"),
    NETWORK_ERROR("Network Error"),
    DNS_ERROR("DNS Error"),
    TLS_ERROR("TLS Error"),
    HTTP_ERROR("HTTP Error"),
    GEO_RESTRICTION("Geographic Restriction"),
    AUTH_ERROR("Authentication Error"),
    UNKNOWN_ERROR("Unknown Error")
}

data class IpSourceResult(
    val sourceName: String,
    val ip: String,
    val country: String,
    val countryCode: String,
    val city: String,
    val isp: String,
    val asn: String,
    val networkType: String
)

data class IpIntelReport(
    val checkedAtMs: Long = 0L,
    val ipv4: String = "-",
    val ipv6: String = "-",
    val country: String = "-",
    val countryCode: String = "",
    val city: String = "-",
    val isp: String = "-",
    val asn: String = "-",
    val networkType: String = "Unknown",
    val vpnHeuristic: String = "Unknown",
    val hasGeoMismatch: Boolean = false,
    val sources: List<IpSourceResult> = emptyList(),
    val note: String = ""
)

data class PrivacyCheckItem(
    val id: String,
    val title: String,
    val status: TestStatus,
    val summary: String,
    val details: String
)

data class ServiceStageResult(
    val stageName: String,
    val status: TestStatus,
    val detail: String,
    val latencyMs: Long? = null
)

data class ServicePreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val category: String,
    val url: String,
    val isCustom: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("category", category)
        put("url", url)
        put("isCustom", isCustom)
    }

    companion object {
        fun fromJson(obj: JSONObject): ServicePreset = ServicePreset(
            id = obj.optString("id", UUID.randomUUID().toString()),
            name = obj.optString("name", "Service"),
            category = obj.optString("category", "Custom"),
            url = obj.optString("url", ""),
            isCustom = obj.optBoolean("isCustom", true)
        )

        fun defaults(): List<ServicePreset> = listOf(
            ServicePreset("gemini", "Gemini", "AI", "https://gemini.google.com", false),
            ServicePreset("chatgpt", "ChatGPT", "AI", "https://chatgpt.com", false),
            ServicePreset("claude", "Claude", "AI", "https://claude.ai", false),
            ServicePreset("perplexity", "Perplexity", "AI", "https://www.perplexity.ai", false),
            ServicePreset("github", "GitHub", "Dev", "https://github.com", false),
            ServicePreset("gitlab", "GitLab", "Dev", "https://gitlab.com", false),
            ServicePreset("google", "Google Services", "Dev", "https://www.google.com", false),
            ServicePreset("youtube", "YouTube", "Streaming", "https://www.youtube.com", false),
            ServicePreset("binance", "Binance", "Finance", "https://api.binance.com/api/v3/ping", false),
            ServicePreset("coinbase", "Coinbase", "Finance", "https://api.coinbase.com/v2/time", false)
        )
    }
}

data class ServiceTestReport(
    val serviceName: String,
    val url: String,
    val checkedAtMs: Long,
    val rank: CompatibilityRank,
    val failureCause: FailureCause,
    val totalLatencyMs: Long,
    val httpCode: Int?,
    val finalUrl: String,
    val stages: List<ServiceStageResult>,
    val summary: String,
    val authStatus: String = "Not Tested",
    val functionalityStatus: String = "Not Verified"
)

data class AppTestRecord(
    val packageName: String,
    val appName: String,
    val rank: CompatibilityRank,
    val note: String,
    val checkedAtMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("packageName", packageName)
        put("appName", appName)
        put("rank", rank.name)
        put("note", note)
        put("checkedAtMs", checkedAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): AppTestRecord = AppTestRecord(
            packageName = obj.optString("packageName", ""),
            appName = obj.optString("appName", ""),
            rank = runCatching { CompatibilityRank.valueOf(obj.optString("rank", "UNKNOWN")) }.getOrDefault(CompatibilityRank.UNKNOWN),
            note = obj.optString("note", ""),
            checkedAtMs = obj.optLong("checkedAtMs", 0L)
        )
    }
}

data class ConfigComparisonRow(
    val configId: String,
    val configName: String,
    val protocol: String,
    val ipCountry: String,
    val dnsStatus: TestStatus,
    val httpsStatus: TestStatus,
    val serviceRank: CompatibilityRank,
    val latencyMs: Long?,
    val failureCause: FailureCause
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("configId", configId)
        put("configName", configName)
        put("protocol", protocol)
        put("ipCountry", ipCountry)
        put("dnsStatus", dnsStatus.name)
        put("httpsStatus", httpsStatus.name)
        put("serviceRank", serviceRank.name)
        if (latencyMs != null) put("latencyMs", latencyMs)
        put("failureCause", failureCause.name)
    }

    companion object {
        fun fromJson(obj: JSONObject): ConfigComparisonRow = ConfigComparisonRow(
            configId = obj.optString("configId", ""),
            configName = obj.optString("configName", "Server"),
            protocol = obj.optString("protocol", "-"),
            ipCountry = obj.optString("ipCountry", "-"),
            dnsStatus = runCatching { TestStatus.valueOf(obj.optString("dnsStatus", "UNKNOWN")) }.getOrDefault(TestStatus.UNKNOWN),
            httpsStatus = runCatching { TestStatus.valueOf(obj.optString("httpsStatus", "UNKNOWN")) }.getOrDefault(TestStatus.UNKNOWN),
            serviceRank = runCatching { CompatibilityRank.valueOf(obj.optString("serviceRank", "UNKNOWN")) }.getOrDefault(CompatibilityRank.UNKNOWN),
            latencyMs = if (obj.has("latencyMs") && !obj.isNull("latencyMs")) obj.getLong("latencyMs") else null,
            failureCause = runCatching { FailureCause.valueOf(obj.optString("failureCause", "NONE")) }.getOrDefault(FailureCause.NONE)
        )
    }
}

object NetIntelJson {
    fun presetsToJson(list: List<ServicePreset>): String = JSONArray().apply {
        list.forEach { put(it.toJson()) }
    }.toString()

    fun presetsFromJson(raw: String): List<ServicePreset> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { ServicePreset.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun appRecordsToJson(list: List<AppTestRecord>): String = JSONArray().apply {
        list.forEach { put(it.toJson()) }
    }.toString()

    fun appRecordsFromJson(raw: String): List<AppTestRecord> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { AppTestRecord.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun comparisonsToJson(list: List<ConfigComparisonRow>): String = JSONArray().apply {
        list.forEach { put(it.toJson()) }
    }.toString()

    fun comparisonsFromJson(raw: String): List<ConfigComparisonRow> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { ConfigComparisonRow.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }
}
