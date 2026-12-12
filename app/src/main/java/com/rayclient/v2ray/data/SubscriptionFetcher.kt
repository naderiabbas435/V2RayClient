package com.rayclient.v2ray.data

import android.util.Base64
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.parser.V2RayConfigParser
import java.net.HttpURLConnection
import java.net.URL

object SubscriptionFetcher {

    fun fetchConfigs(subUrl: String, subscriptionId: String): List<V2RayConfig> {
        val url = URL(subUrl.trim())
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 15000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "v2rayNG/1.8.0")
        }

        val code = conn.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code")
        }

        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
        conn.disconnect()

        val decodedText = decodeSubscriptionBody(body)
        return V2RayConfigParser.parseMultiple(decodedText).map {
            it.copy(subscriptionId = subscriptionId)
        }
    }

    private fun decodeSubscriptionBody(body: String): String {
        val lower = body.lowercase()
        if (lower.contains("vless://") ||
            lower.contains("vmess://") ||
            lower.contains("trojan://") ||
            lower.contains("ss://") ||
            body.startsWith("{")
        ) {
            return body
        }
        return try {
            val cleaned = body.filterNot { it.isWhitespace() }
                .replace('-', '+')
                .replace('_', '/')
                .let { s -> s + "=".repeat((4 - s.length % 4) % 4) }
            String(Base64.decode(cleaned, Base64.DEFAULT), Charsets.UTF_8)
        } catch (_: Exception) {
            body
        }
    }
}
