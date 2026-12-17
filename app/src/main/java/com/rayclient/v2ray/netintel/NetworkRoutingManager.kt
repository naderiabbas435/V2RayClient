package com.rayclient.v2ray.netintel

import com.rayclient.v2ray.parser.V2RayConfigParser
import com.rayclient.v2ray.vpn.VpnState
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL

object NetworkRoutingManager {

    data class RouteSnapshot(
        val isVpnConnected: Boolean,
        val useLocalProxy: Boolean,
        val engineLabel: String
    )

    fun resolveProxy(useLocalProxy: Boolean): Proxy {
        return if (useLocalProxy) {
            Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", V2RayConfigParser.HTTP_PORT))
        } else {
            Proxy.NO_PROXY
        }
    }

    fun openConnection(urlStr: String, useLocalProxy: Boolean, timeoutMs: Int = 6000): HttpURLConnection {
        val url = URL(urlStr)
        return (url.openConnection(resolveProxy(useLocalProxy)) as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            useCaches = false
            setRequestProperty("User-Agent", "NuvixVPN/2.4 NetworkIntel")
        }
    }

    fun fetchText(urlStr: String, useLocalProxy: Boolean, timeoutMs: Int = 6000): Pair<Int, String> {
        var conn: HttpURLConnection? = null
        return try {
            conn = openConnection(urlStr, useLocalProxy, timeoutMs)
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(65536) } ?: ""
            code to body
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    fun verifyStillConnected(currentStateProvider: () -> VpnState, expectedConnected: Boolean): Boolean {
        if (!expectedConnected) return true
        return currentStateProvider() == VpnState.CONNECTED
    }
}
