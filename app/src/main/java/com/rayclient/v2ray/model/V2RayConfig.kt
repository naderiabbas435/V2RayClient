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
    val rawUri: String,
    val xrayJson: String,
    val latencyMs: Long? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("remark", remark)
        put("protocol", protocol)
        put("address", address)
        put("port", port)
        put("rawUri", rawUri)
        put("xrayJson", xrayJson)
        if (latencyMs != null) put("latencyMs", latencyMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): V2RayConfig = V2RayConfig(
            id = obj.optString("id", UUID.randomUUID().toString()),
            remark = obj.optString("remark", "Server"),
            protocol = obj.optString("protocol", "UNKNOWN"),
            address = obj.optString("address", ""),
            port = obj.optInt("port", 443),
            rawUri = obj.optString("rawUri", ""),
            xrayJson = obj.optString("xrayJson", "{}"),
            latencyMs = if (obj.has("latencyMs") && !obj.isNull("latencyMs")) obj.getLong("latencyMs") else null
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
