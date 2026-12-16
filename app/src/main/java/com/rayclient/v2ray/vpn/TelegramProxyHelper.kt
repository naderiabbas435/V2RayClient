package com.rayclient.v2ray.vpn

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import com.rayclient.v2ray.model.V2RayConfig
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class TelegramAppInfo(
    val appName: String,
    val packageName: String,
    val icon: Drawable
)

object TelegramProxyHelper {

    fun isTelegramProxyLink(text: String): Boolean {
        val t = text.trim().lowercase()
        return t.startsWith("tg://proxy") ||
            t.startsWith("tg:proxy") ||
            t.startsWith("tg://socks") ||
            t.startsWith("tg:socks") ||
            t.startsWith("tg://webproxy") ||
            t.startsWith("tg:webproxy") ||
            t.contains("t.me/proxy") ||
            t.contains("t.me/socks") ||
            t.contains("t.me/webproxy") ||
            t.contains("telegram.me/proxy") ||
            t.contains("telegram.me/socks") ||
            t.contains("telegram.me/webproxy") ||
            t.contains("telegram.dog/proxy") ||
            t.contains("telegram.dog/socks") ||
            t.contains("telegram.dog/webproxy")
    }

    fun isTelegramProxy(config: V2RayConfig): Boolean {
        val p = config.protocol.uppercase()
        return p == "MTPROTO" || p == "TG_SOCKS" || p == "WEBPROXY" ||
            ((p == "SOCKS" || p == "SOCKS5") && config.containerType.equals("TELEGRAM", ignoreCase = true))
    }

    fun isTelegramCapable(config: V2RayConfig): Boolean {
        val p = config.protocol.uppercase()
        return p == "MTPROTO" || p == "TG_SOCKS" || p == "WEBPROXY" || p == "SOCKS" || p == "SOCKS5"
    }

    fun buildTelegramUri(config: V2RayConfig): String {
        val raw = config.rawUri.trim()
        val p = config.protocol.uppercase()
        if (p == "WEBPROXY") {
            val uri = runCatching { Uri.parse(raw) }.getOrNull()
            val server = uri?.getQueryParameter("server")?.takeIf { it.isNotBlank() } ?: config.address
            val portParam = uri?.getQueryParameter("port")?.toIntOrNull()
            val secret = uri?.getQueryParameter("secret") ?: ""
            return buildString {
                append("tg://webproxy?server=${enc(server)}")
                if (portParam != null) append("&port=$portParam")
                else if (config.port > 0 && config.port != 443) append("&port=${config.port}")
                if (secret.isNotBlank()) append("&secret=${enc(secret)}")
            }
        }
        if (p == "MTPROTO") {
            val uri = runCatching { Uri.parse(raw) }.getOrNull()
            val server = uri?.getQueryParameter("server")?.takeIf { it.isNotBlank() } ?: config.address
            val port = uri?.getQueryParameter("port")?.toIntOrNull() ?: config.port
            val secret = uri?.getQueryParameter("secret") ?: ""
            return "tg://proxy?server=${enc(server)}&port=$port&secret=${enc(secret)}"
        }

        // TG_SOCKS or SOCKS / SOCKS5
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        val server = uri?.getQueryParameter("server")?.takeIf { it.isNotBlank() }
            ?: uri?.host?.takeIf { it.isNotBlank() }
            ?: config.address
        val port = uri?.getQueryParameter("port")?.toIntOrNull()
            ?: (if ((uri?.port ?: -1) > 0) uri!!.port else config.port)
        val userFromQuery = uri?.getQueryParameter("user") ?: ""
        val passFromQuery = uri?.getQueryParameter("pass") ?: ""
        val userInfoParts = (uri?.userInfo ?: "").split(":", limit = 2)
        val user = userFromQuery.ifBlank { userInfoParts.getOrElse(0) { "" } }
        val pass = passFromQuery.ifBlank { userInfoParts.getOrElse(1) { "" } }

        return buildString {
            append("tg://socks?server=${enc(server)}&port=$port")
            if (user.isNotBlank()) append("&user=${enc(user)}")
            if (pass.isNotBlank()) append("&pass=${enc(pass)}")
        }
    }

    fun findInstalledTelegramApps(context: Context): List<TelegramAppInfo> {
        val pm = context.packageManager
        val probes = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("tg://proxy?server=1.1.1.1&port=443&secret=dd00000000000000000000000000000000")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/proxy?server=1.1.1.1&port=443&secret=dd00000000000000000000000000000000"))
        )
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PackageManager.MATCH_ALL
        } else {
            PackageManager.MATCH_DEFAULT_ONLY
        }
        val resolved = probes.flatMap { probeIntent ->
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(probeIntent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(probeIntent, flags)
                }
            } catch (_: Exception) {
                emptyList()
            }
        }

        val seen = HashSet<String>()
        val apps = mutableListOf<TelegramAppInfo>()
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (!seen.add(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.ifBlank { pkg } ?: pkg
            val icon = ri.loadIcon(pm)
            apps.add(TelegramAppInfo(appName = label, packageName = pkg, icon = icon))
        }

        return apps.sortedWith(
            compareBy<TelegramAppInfo> {
                when (it.packageName) {
                    "org.telegram.messenger" -> 0
                    "org.telegram.messenger.web" -> 1
                    "org.thunderdog.challegram" -> 2
                    else -> 3
                }
            }.thenBy { it.appName.lowercase() }
        )
    }

    fun launchInTelegram(context: Context, config: V2RayConfig, packageName: String): Boolean {
        return try {
            val tgUri = buildTelegramUri(config)
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(tgUri)).apply {
                setPackage(packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun launchSystemChooser(context: Context, config: V2RayConfig): Boolean {
        return try {
            val tgUri = buildTelegramUri(config)
            val target = Intent(Intent.ACTION_VIEW, Uri.parse(tgUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            val chooser = Intent.createChooser(target, "Select Telegram App").apply {
                addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun measurePing(config: V2RayConfig): Long {
        val host = config.address.trim()
        val port = config.port
        if (host.isBlank() || port <= 0) return -1L

        val isSocks = config.protocol.uppercase() in setOf("TG_SOCKS", "SOCKS", "SOCKS5")
        val socket = Socket()
        return try {
            val start = System.currentTimeMillis()
            socket.connect(InetSocketAddress(host, port), 2500)
            socket.soTimeout = 2500

            if (isSocks) {
                val (user, pass) = extractSocksCreds(config.rawUri)
                val out = socket.getOutputStream()
                val inp = socket.getInputStream()

                if (user.isNotEmpty()) {
                    out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
                } else {
                    out.write(byteArrayOf(0x05, 0x01, 0x00))
                }
                out.flush()

                val ver = inp.read()
                val method = inp.read()
                if (ver != 0x05 || method == 0xFF || method < 0) {
                    return -1L
                }
                if (method == 0x02) {
                    val uBytes = user.toByteArray(StandardCharsets.UTF_8)
                    val pBytes = pass.toByteArray(StandardCharsets.UTF_8)
                    val auth = ByteArray(3 + uBytes.size + pBytes.size)
                    auth[0] = 0x01
                    auth[1] = uBytes.size.toByte()
                    System.arraycopy(uBytes, 0, auth, 2, uBytes.size)
                    auth[2 + uBytes.size] = pBytes.size.toByte()
                    System.arraycopy(pBytes, 0, auth, 3 + uBytes.size, pBytes.size)
                    out.write(auth)
                    out.flush()
                    val authVer = inp.read()
                    val authStatus = inp.read()
                    if (authVer < 0 || authStatus != 0x00) {
                        return -1L
                    }
                }
            }

            (System.currentTimeMillis() - start).coerceAtLeast(1L)
        } catch (_: Exception) {
            -1L
        } finally {
            try {
                socket.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun extractSocksCreds(rawUri: String): Pair<String, String> {
        val uri = runCatching { Uri.parse(rawUri.trim()) }.getOrNull() ?: return Pair("", "")
        val qUser = uri.getQueryParameter("user") ?: ""
        val qPass = uri.getQueryParameter("pass") ?: ""
        if (qUser.isNotBlank() || qPass.isNotBlank()) return Pair(qUser, qPass)
        val parts = (uri.userInfo ?: "").split(":", limit = 2)
        return Pair(parts.getOrElse(0) { "" }, parts.getOrElse(1) { "" })
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
