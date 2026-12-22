package com.rayclient.v2ray.vpn

import android.content.Context
import android.content.Intent
import com.rayclient.v2ray.MainActivity
import com.rayclient.v2ray.dns.DnsMode
import com.rayclient.v2ray.dns.DnsSettingsManager
import com.rayclient.v2ray.splittunnel.SplitMode
import com.rayclient.v2ray.splittunnel.SplitTunnelingManager
import de.blinkt.openvpn.VpnProfile
import de.blinkt.openvpn.core.ConfigParser
import de.blinkt.openvpn.core.ConnectionStatus
import de.blinkt.openvpn.core.LogItem
import de.blinkt.openvpn.core.OpenVPNService
import de.blinkt.openvpn.core.ProfileManager
import de.blinkt.openvpn.core.VPNLaunchHelper
import de.blinkt.openvpn.core.VpnStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.StringReader

object OpenVpnManager {
    private val _vpnState = MutableStateFlow(VpnState.DISCONNECTED)
    val vpnState: StateFlow<VpnState> = _vpnState.asStateFlow()

    private val _statusMessage = MutableStateFlow("Disconnected")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _trafficStats = MutableStateFlow(TrafficStats())
    val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

    private val _connectedSinceMs = MutableStateFlow(0L)
    val connectedSinceMs: StateFlow<Long> = _connectedSinceMs.asStateFlow()

    private val _authRequired = MutableStateFlow(false)
    val authRequired: StateFlow<Boolean> = _authRequired.asStateFlow()

    private val logBuffer = java.util.concurrent.CopyOnWriteArrayList<String>()
    private val _logsFlow = MutableStateFlow<List<String>>(emptyList())
    val logsFlow: StateFlow<List<String>> = _logsFlow.asStateFlow()

    private var listenersRegistered = false
    private var appContext: Context? = null
    @Volatile private var activeProfileNeedsAuth = false
    @Volatile private var activeRemark = "OpenVPN"

    fun appendLog(line: String) {
        if (line.isBlank()) return
        logBuffer.add(line)
        while (logBuffer.size > 250) {
            runCatching { logBuffer.removeAt(0) }
        }
        _logsFlow.value = logBuffer.toList()
    }

    fun clearLogs() {
        logBuffer.clear()
        _logsFlow.value = emptyList()
    }

    private fun removeXmlSection(text: String, tag: String): String {
        val openTag = "<$tag>"
        val closeTag = "</$tag>"
        var out = text
        var guard = 0
        while (guard++ < 20) {
            val start = out.indexOf(openTag, ignoreCase = true)
            if (start < 0) break
            val end = out.indexOf(closeTag, start + openTag.length, ignoreCase = true)
            out = if (end >= 0) {
                out.removeRange(start, end + closeTag.length)
            } else {
                out.substring(0, start)
            }
        }
        return out
    }

    private fun stripCertKeyLines(text: String): String {
        var cleaned = removeXmlSection(text, "cert")
        cleaned = removeXmlSection(cleaned, "key")
        cleaned = removeXmlSection(cleaned, "pkcs12")
        val sb = StringBuilder(cleaned.length + 32)
        for (rawLine in cleaned.lines()) {
            val t = rawLine.trim()
            val low = t.lowercase()
            if (low.startsWith("cert ") || low.startsWith("cert\t") || low == "cert" ||
                low.startsWith("key ") || low.startsWith("key\t") || low == "key" ||
                low.startsWith("pkcs12 ") || low.startsWith("pkcs12\t") || low == "pkcs12"
            ) {
                continue
            }
            sb.append(rawLine).append('\n')
        }
        sb.append("setenv CLIENT_CERT 0\n")
        return sb.toString()
    }

    private fun normalizeOvpn(raw: String): String {
        val invisible = setOf('\uFEFF', '\u200B', '\u200C', '\u200D', '\u200E', '\u200F')
        var text = buildString(raw.length) {
            for (ch in raw) {
                if (ch !in invisible) append(ch)
            }
        }.replace("\r\n", "\n").replace("\r", "\n")

        val tags = listOf("ca", "cert", "key", "tls-auth", "tls-crypt", "tls-crypt-v2", "dh", "secret", "pkcs12", "extra-certs")
        for (tag in tags) {
            text = text.replace("<$tag>", "\n<$tag>\n", ignoreCase = true)
            text = text.replace("</$tag>", "\n</$tag>\n", ignoreCase = true)
        }

        // Fast O(n) extraction if private key was accidentally placed inside <cert>
        if (!text.contains("<key>", ignoreCase = true) && text.contains("<cert>", ignoreCase = true)) {
            val cs = text.indexOf("<cert>", ignoreCase = true)
            val ce = text.indexOf("</cert>", cs + 6, ignoreCase = true)
            if (cs >= 0 && ce > cs) {
                val body = text.substring(cs + 6, ce)
                val pkStart = body.indexOf("-----BEGIN ")
                val pkTypeEnd = if (pkStart >= 0) body.indexOf("PRIVATE KEY-----", pkStart) else -1
                if (pkStart >= 0 && pkTypeEnd > pkStart) {
                    val pkEndMarker = body.indexOf("-----END ", pkTypeEnd)
                    val pkEnd = if (pkEndMarker >= 0) body.indexOf("PRIVATE KEY-----", pkEndMarker) else -1
                    if (pkEnd > pkEndMarker) {
                        val pkFinish = pkEnd + "PRIVATE KEY-----".length
                        val extractedKey = body.substring(pkStart, pkFinish).trim()
                        val cleanedCert = body.removeRange(pkStart, pkFinish).trim()
                        text = text.substring(0, cs) +
                            "<cert>\n$cleanedCert\n</cert>\n<key>\n$extractedKey\n</key>" +
                            text.substring(ce + 7)
                    }
                }
            }
        }
        return text.trim() + "\n"
    }

    private fun hasAuthUserPass(ovpnText: String): Boolean {
        var inBlock = false
        for (rawLine in ovpnText.lines()) {
            val line = rawLine.trim()
            if (line.startsWith("<") && line.endsWith(">")) {
                inBlock = !line.startsWith("</")
                continue
            }
            if (inBlock || line.isEmpty() || line.startsWith("#") || line.startsWith(";")) continue
            val tokens = line.split(Regex("\\s+"))
            if (tokens.firstOrNull()?.equals("auth-user-pass", ignoreCase = true) == true) {
                return true
            }
        }
        return false
    }

    private fun describeSource(value: String?): String = when {
        value.isNullOrBlank() -> "none"
        value.startsWith("[[INLINE]]") -> "inline(${value.length}ch)"
        else -> "file"
    }

    private fun inspectAndroidConfLine(context: Context, lineNo: Int): String? {
        return try {
            val f = java.io.File(context.cacheDir, "android.conf")
            if (!f.exists()) return null
            val lines = f.readLines()
            val idx = lineNo - 1
            if (idx !in lines.indices) return null
            val raw = lines[idx].trim()
            val tokens = raw.split(Regex("\\s+"))
            val head = tokens.firstOrNull().orEmpty()
            val argCount = (tokens.size - 1).coerceAtLeast(0)
            val safeArg = if (head.equals("key", true) || head.equals("cert", true) || head.equals("ca", true) || head.equals("secret", true)) {
                val second = tokens.getOrNull(1).orEmpty()
                when {
                    second.isEmpty() -> "<missing-arg>"
                    second.startsWith("[[INLINE]]") -> "<inline>"
                    else -> "<path len=${second.length}>"
                }
            } else {
                "<args=$argCount>"
            }
            "android.conf:$lineNo -> '$head' $safeArg"
        } catch (_: Throwable) {
            null
        }
    }

    private val stateListener: VpnStatus.StateListener = java.lang.reflect.Proxy.newProxyInstance(
        VpnStatus.StateListener::class.java.classLoader,
        arrayOf(VpnStatus.StateListener::class.java)
    ) { proxy, method, args ->
        when (method.name) {
            "equals" -> return@newProxyInstance proxy === args?.firstOrNull()
            "hashCode" -> return@newProxyInstance System.identityHashCode(proxy)
            "toString" -> return@newProxyInstance "NuvixOpenVpnStateListener"
        }
        if (method.name == "updateState" && args != null && args.size >= 4) {
            val state = args[0] as? String
            val logmessage = args[1] as? String
            val level = args[3] as? ConnectionStatus
            val msg = logmessage?.takeIf { it.isNotBlank() } ?: state ?: ""
            when (level) {
                ConnectionStatus.LEVEL_CONNECTED -> {
                    _vpnState.value = VpnState.CONNECTED
                    _statusMessage.value = "Connected (OpenVPN)"
                    appContext?.let { ctx ->
                        VpnNotificationManager.notify(ctx, activeRemark, "OPENVPN", "Connected", _trafficStats.value, force = true)
                        NuvixTileService.requestTileUpdate(ctx)
                    }
                    if (_connectedSinceMs.value == 0L) {
                        _connectedSinceMs.value = System.currentTimeMillis()
                    }
                    _authRequired.value = false
                }
                ConnectionStatus.LEVEL_AUTH_FAILED -> {
                    _vpnState.value = VpnState.ERROR
                    _statusMessage.value = if (activeProfileNeedsAuth) {
                        "OpenVPN authentication failed"
                    } else {
                        "OpenVPN rejected by server (AUTH_FAILED)"
                    }
                    _connectedSinceMs.value = 0L
                    appendLog("STATE: AUTH_FAILED (needsAuth=$activeProfileNeedsAuth)")
                    if (activeProfileNeedsAuth) {
                        _authRequired.value = true
                    }
                }
                ConnectionStatus.LEVEL_CONNECTING_SERVER_REPLIED,
                ConnectionStatus.LEVEL_CONNECTING_NO_SERVER_REPLY_YET,
                ConnectionStatus.LEVEL_START,
                ConnectionStatus.LEVEL_WAITING_FOR_USER_INPUT -> {
                    _vpnState.value = VpnState.CONNECTING
                    _statusMessage.value = if (msg.isNotBlank()) "OpenVPN: $msg" else "Connecting OpenVPN..."
                }
                ConnectionStatus.LEVEL_NONETWORK -> {
                    _vpnState.value = VpnState.CONNECTING
                    _statusMessage.value = "OpenVPN: Waiting for network"
                }
                ConnectionStatus.LEVEL_VPNPAUSED -> {
                    _vpnState.value = VpnState.CONNECTING
                    _statusMessage.value = "OpenVPN: Paused"
                }
                ConnectionStatus.LEVEL_NOTCONNECTED,
                ConnectionStatus.UNKNOWN_LEVEL,
                null -> {
                    if (_vpnState.value != VpnState.ERROR) {
                        _vpnState.value = VpnState.DISCONNECTED
                        _statusMessage.value = "Disconnected"
                    }
                    _connectedSinceMs.value = 0L
                    _trafficStats.value = TrafficStats()
                }
                else -> Unit
            }
        }
        null
    } as VpnStatus.StateListener

    private val logListener = VpnStatus.LogListener { logItem: LogItem ->
        val ctx = appContext
        val line = try {
            if (ctx != null) logItem.getString(ctx) else logItem.toString()
        } catch (_: Exception) {
            logItem.toString()
        }
        if (line.isNotBlank()) {
            appendLog(line)
            if (line.contains("AUTH_FAILED", ignoreCase = true) && activeProfileNeedsAuth) {
                _authRequired.value = true
            }
            val optErrMatch = Regex("android\\.conf:(\\d+):").find(line)
            if (optErrMatch != null && ctx != null) {
                val lineNo = optErrMatch.groupValues[1].toIntOrNull()
                if (lineNo != null) {
                    inspectAndroidConfLine(ctx, lineNo)?.let { detail ->
                        appendLog("DIAG: $detail")
                    }
                }
            }
        }
    }

    private val byteListener = VpnStatus.ByteCountListener { inBytes, outBytes, diffInBytes, diffOutBytes ->
        _trafficStats.value = TrafficStats(
            txBytes = outBytes.coerceAtLeast(0L),
            rxBytes = inBytes.coerceAtLeast(0L),
            txSpeedBps = diffOutBytes.coerceAtLeast(0L),
            rxSpeedBps = diffInBytes.coerceAtLeast(0L)
        )
        if (_vpnState.value == VpnState.CONNECTED) {
            appContext?.let { ctx -> VpnNotificationManager.notify(ctx, activeRemark, "OPENVPN", "Connected", _trafficStats.value) }
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext

        if (!listenersRegistered) {
            VpnStatus.addStateListener(stateListener)
            VpnStatus.addLogListener(logListener)
            VpnStatus.addByteCountListener(byteListener)
            listenersRegistered = true
        }
    }

    fun release() {
        if (listenersRegistered) {
            try {
                VpnStatus.removeStateListener(stateListener)
                VpnStatus.removeLogListener(logListener)
                VpnStatus.removeByteCountListener(byteListener)
            } catch (_: Throwable) {
            }
            listenersRegistered = false
        }
    }

    fun clearError() {
        if (_vpnState.value == VpnState.ERROR) {
            _vpnState.value = VpnState.DISCONNECTED
            _statusMessage.value = "Disconnected"
        }
        _authRequired.value = false
        activeProfileNeedsAuth = false
        appContext?.let {
            VpnNotificationManager.cancel(it)
            NuvixTileService.requestTileUpdate(it)
        }
    }

    fun clearAuthRequired() {
        _authRequired.value = false
    }

    fun start(
        context: Context,
        profileName: String,
        ovpnText: String,
        username: String = "",
        password: String = ""
    ): Result<Unit> {
        appendLog("start() entered (ovpnLen=${ovpnText.length})")
        init(context)
        return try {
            activeRemark = profileName.ifBlank { "OpenVPN" }
            val cleanOvpn = normalizeOvpn(ovpnText)
            appendLog("normalized (len=${cleanOvpn.length})")
            val profileNeedsAuth = hasAuthUserPass(cleanOvpn)
            activeProfileNeedsAuth = profileNeedsAuth
            _authRequired.value = false
            _vpnState.value = VpnState.CONNECTING
            _statusMessage.value = "Starting OpenVPN..."
            val hasCa = cleanOvpn.contains("<ca>", ignoreCase = true)
            val hasCert = cleanOvpn.contains("<cert>", ignoreCase = true)
            val hasKey = cleanOvpn.contains("<key>", ignoreCase = true)
            val hasTlsAuth = cleanOvpn.contains("<tls-auth>", ignoreCase = true)
            val hasTlsCrypt = cleanOvpn.contains("<tls-crypt>", ignoreCase = true)
            val hasKeyLine = Regex("(?m)^\\s*key(\\s|$)", RegexOption.IGNORE_CASE).containsMatchIn(cleanOvpn)
            appendLog("Parsing .ovpn profile ($profileName)... [auth-user-pass=$profileNeedsAuth]")
            appendLog("Sections: ca=$hasCa cert=$hasCert key=$hasKey tls-auth=$hasTlsAuth tls-crypt=$hasTlsCrypt keyDirective=$hasKeyLine")

            val cp = ConfigParser()
            cp.parseConfig(StringReader(cleanOvpn))
            val vp: VpnProfile = cp.convertProfile()
            vp.mName = profileName.ifBlank { "OpenVPN" }
            vp.mProfileCreator = context.packageName
            appendLog(
                "Parsed: authType=${vp.mAuthenticationType} ca=${describeSource(vp.mCaFilename)} " +
                    "cert=${describeSource(vp.mClientCertFilename)} key=${describeSource(vp.mClientKeyFilename)}"
            )

            if (username.isNotBlank()) vp.mUsername = username
            if (password.isNotBlank()) vp.mPassword = password

            var effectiveVp = vp
            val certMissing = vp.mClientCertFilename.isNullOrBlank()
            val keyMissing = vp.mClientKeyFilename.isNullOrBlank()
            val rawCheckRes = runCatching { vp.checkProfile(context) }.getOrDefault(0)
            val rawCheckText = runCatching { if (rawCheckRes != 0) context.getString(rawCheckRes) else "" }.getOrDefault("")
            val checkMentionsCert = rawCheckText.contains("cert", ignoreCase = true) || rawCheckText.contains("key file", ignoreCase = true)
            val needsCertCompat = (certMissing != keyMissing) ||
                checkMentionsCert ||
                (certMissing && keyMissing && (
                    vp.mAuthenticationType == VpnProfile.TYPE_CERTIFICATES ||
                        vp.mAuthenticationType == VpnProfile.TYPE_USERPASS_CERTIFICATES ||
                        vp.mAuthenticationType == VpnProfile.TYPE_KEYSTORE ||
                        vp.mAuthenticationType == VpnProfile.TYPE_PKCS12
                    ))
            if (needsCertCompat) {
                appendLog("WARN: Auto-bypassing missing/incomplete client cert (certMissing=$certMissing keyMissing=$keyMissing authType=${vp.mAuthenticationType}) -> CLIENT_CERT 0")
                val strippedOvpn = stripCertKeyLines(cleanOvpn)
                val cp2 = ConfigParser()
                cp2.parseConfig(StringReader(strippedOvpn))
                val vp2: VpnProfile = cp2.convertProfile()
                vp2.mName = profileName.ifBlank { "OpenVPN" }
                vp2.mProfileCreator = context.packageName
                vp2.mClientCertFilename = null
                vp2.mClientKeyFilename = null
                vp2.mAlias = null
                if (username.isNotBlank()) vp2.mUsername = username
                if (password.isNotBlank()) vp2.mPassword = password
                if (vp2.mAuthenticationType != VpnProfile.TYPE_USERPASS) {
                    vp2.mAuthenticationType = VpnProfile.TYPE_USERPASS
                }
                val curCustom = vp2.mCustomConfigOptions ?: ""
                if (!curCustom.contains("CLIENT_CERT", ignoreCase = true)) {
                    vp2.mCustomConfigOptions = (curCustom.trim() + "\nsetenv CLIENT_CERT 0").trim()
                    vp2.mUseCustomConfig = true
                }
                effectiveVp = vp2
                appendLog(
                    "Reparsed: authType=${effectiveVp.mAuthenticationType} ca=${describeSource(effectiveVp.mCaFilename)} " +
                        "cert=${describeSource(effectiveVp.mClientCertFilename)} key=${describeSource(effectiveVp.mClientKeyFilename)} custom=${effectiveVp.mUseCustomConfig}"
                )
            }

            val checkRes = effectiveVp.checkProfile(context)
            val checkName = runCatching { context.resources.getResourceEntryName(checkRes) }.getOrDefault("")
            if (checkName != "no_error_found" && checkRes != 0) {
                val errText = context.getString(checkRes)
                appendLog("Profile check: $errText")
                val isUserPassMissing = checkName.contains("user", ignoreCase = true) ||
                    checkName.contains("password", ignoreCase = true) ||
                    errText.contains("username", ignoreCase = true) ||
                    errText.contains("password", ignoreCase = true)
                if (profileNeedsAuth && isUserPassMissing && username.isBlank() && password.isBlank()) {
                    _vpnState.value = VpnState.DISCONNECTED
                    _authRequired.value = true
                    return Result.failure(IllegalStateException("AUTH_REQUIRED:$errText"))
                }
            }

            // Speed up OpenVPN 2.7 / OpenSSL 4.1.0 connection & dead-IP rotation
            // Classic TLS groups avoid oversized X25519MLKEM768 ClientHello stalls on middleboxes/older servers.
            val existingCustom = effectiveVp.mCustomConfigOptions ?: ""
            val lowerOvpn = cleanOvpn.lowercase()
            val extraOpts = mutableListOf<String>()
            if (!lowerOvpn.contains("tls-groups") && !existingCustom.contains("tls-groups", ignoreCase = true)) {
                extraOpts.add("tls-groups X25519:secp256r1")
            }
            if (!lowerOvpn.contains("hand-window") && !existingCustom.contains("hand-window", ignoreCase = true)) {
                extraOpts.add("hand-window 12")
            }
            if (!lowerOvpn.contains("connect-timeout") && !existingCustom.contains("connect-timeout", ignoreCase = true)) {
                extraOpts.add("connect-timeout 6")
            }
            if (!lowerOvpn.contains("connect-retry ") && !existingCustom.contains("connect-retry ", ignoreCase = true)) {
                extraOpts.add("connect-retry 1 2")
            }
            if (extraOpts.isNotEmpty()) {
                effectiveVp.mCustomConfigOptions = (existingCustom.trim() + "\n" + extraOpts.joinToString("\n")).trim()
                effectiveVp.mUseCustomConfig = true
                appendLog("Tuning: ${extraOpts.joinToString(", ")}")
            }

            // Apply Custom DNS (OpenVPN supports IPv4/IPv6 DNS overrides only)
            val dnsCfg = DnsSettingsManager.getSettings(context)
            if (dnsCfg.enabled && dnsCfg.mode == DnsMode.CUSTOM && DnsSettingsManager.validate(dnsCfg) == null) {
                effectiveVp.mOverrideDNS = true
                effectiveVp.mDNS1 = dnsCfg.primary.trim()
                effectiveVp.mDNS2 = dnsCfg.secondary.trim()
                appendLog("DNS override: ${effectiveVp.mDNS1}${if (effectiveVp.mDNS2.isNotBlank()) ", ${effectiveVp.mDNS2}" else ""}")
            }

            // Apply Split Tunneling via OpenVPN VpnProfile fields
            val splitCfg = SplitTunnelingManager.getSettings(context)
            if (splitCfg.enabled) {
                val validPkgs = SplitTunnelingManager.getValidInstalledPackages(context, splitCfg.selectedPackages)
                effectiveVp.mAllowedAppsVpn = HashSet(validPkgs)
                when (splitCfg.mode) {
                    SplitMode.INCLUDE -> {
                        effectiveVp.mAllowedAppsVpnAreDisallowed = false
                        effectiveVp.mAllowAppVpnBypass = false
                    }
                    SplitMode.EXCLUDE -> {
                        effectiveVp.mAllowedAppsVpnAreDisallowed = true
                        effectiveVp.mAllowAppVpnBypass = false
                    }
                }
                appendLog("Split Tunneling: ${splitCfg.mode.name} (${validPkgs.size} apps)")
            }

            appendLog("Launching OpenVPN (ics-openvpn v0.7.69)...")
            ProfileManager.setTemporaryProfile(context, effectiveVp)
            launchOpenVpnSafe(effectiveVp, context)
            Result.success(Unit)
        } catch (e: Throwable) {
            val msg = e.message ?: e::class.java.simpleName
            _vpnState.value = VpnState.ERROR
            _statusMessage.value = msg
            appendLog("ERROR: $msg")
            Result.failure(e)
        }
    }

    private fun launchOpenVpnSafe(vp: VpnProfile, context: Context) {
        val cls = VPNLaunchHelper::class.java
        val m4 = cls.methods.firstOrNull { it.name == "startOpenVpn" && it.parameterTypes.size == 4 }
        if (m4 != null) {
            m4.invoke(null, vp, context, "NuvixVPN", true)
            return
        }
        val m3 = cls.methods.firstOrNull { it.name == "startOpenVpn" && it.parameterTypes.size == 3 }
        if (m3 != null) {
            m3.invoke(null, vp, context, "NuvixVPN")
            return
        }
        val m2 = cls.methods.firstOrNull { it.name == "startOpenVpn" && it.parameterTypes.size == 2 }
        if (m2 != null) {
            m2.invoke(null, vp, context)
            return
        }
        throw IllegalStateException("No compatible startOpenVpn method found")
    }

    fun stop(context: Context) {
        try {
            val intent = Intent(context, OpenVPNService::class.java).apply {
                action = "de.blinkt.openvpn.DISCONNECT_VPN"
            }
            context.startService(intent)
        } catch (_: Throwable) {
        }
        _vpnState.value = VpnState.DISCONNECTED
        _statusMessage.value = "Disconnected"
        _connectedSinceMs.value = 0L
        _trafficStats.value = TrafficStats()
        _authRequired.value = false
        activeProfileNeedsAuth = false
    }

    fun measurePing(ovpnText: String, fallbackHost: String, fallbackPort: Int, fallbackProto: String): Long {
        val remotes = mutableListOf<Triple<String, Int, String>>()
        var globalPort = fallbackPort.takeIf { it in 1..65535 } ?: 1194
        var globalProto = if (fallbackProto.equals("TCP", ignoreCase = true)) "TCP" else "UDP"
        for (line in ovpnText.lines()) {
            val t = line.trim()
            if (t.startsWith("#") || t.startsWith(";")) continue
            val parts = t.split(Regex("\\s+"))
            when (parts.firstOrNull()?.lowercase()) {
                "port" -> parts.getOrNull(1)?.toIntOrNull()?.let { globalPort = it }
                "proto" -> parts.getOrNull(1)?.let {
                    globalProto = if (it.contains("tcp", ignoreCase = true)) "TCP" else "UDP"
                }
                "remote" -> {
                    val host = parts.getOrNull(1)?.trim().orEmpty()
                    if (host.isNotBlank()) {
                        val pt = parts.getOrNull(2)?.toIntOrNull() ?: globalPort
                        val pr = parts.getOrNull(3)?.let {
                            if (it.contains("tcp", ignoreCase = true)) "TCP" else "UDP"
                        } ?: globalProto
                        remotes.add(Triple(host, pt, pr))
                    }
                }
            }
        }
        if (remotes.isEmpty() && fallbackHost.isNotBlank() && fallbackHost != "openvpn") {
            remotes.add(Triple(fallbackHost, globalPort, globalProto))
        }
        if (remotes.isEmpty()) return -1L

        var best = -1L
        for ((host, port, proto) in remotes.take(3)) {
            val ms = probeEndpoint(host, port, proto)
            if (ms > 0 && (best < 0 || ms < best)) {
                best = ms
            }
        }
        return best
    }

    private fun probeEndpoint(host: String, port: Int, proto: String): Long {
        val addr = try {
            java.net.InetAddress.getByName(host)
        } catch (_: Exception) {
            return -1L
        }
        if (proto == "TCP") {
            return try {
                val start = android.os.SystemClock.elapsedRealtime()
                java.net.Socket().use { sock ->
                    sock.connect(java.net.InetSocketAddress(addr, port), 2500)
                }
                (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            } catch (_: Exception) {
                -1L
            }
        }
        // UDP: Send OpenVPN P_CONTROL_HARD_RESET_CLIENT_V2 (0x38 + 8B sessionId + 0x00000000 + 0x00)
        val udpMs = try {
            val pkt = ByteArray(14)
            pkt[0] = 0x38.toByte()
            val sid = ByteArray(8)
            java.security.SecureRandom().nextBytes(sid)
            System.arraycopy(sid, 0, pkt, 1, 8)
            java.net.DatagramSocket().use { ds ->
                ds.soTimeout = 1800
                val start = android.os.SystemClock.elapsedRealtime()
                ds.send(java.net.DatagramPacket(pkt, pkt.size, addr, port))
                val buf = ByteArray(128)
                ds.receive(java.net.DatagramPacket(buf, buf.size))
                (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            }
        } catch (_: Exception) {
            -1L
        }
        if (udpMs > 0) return udpMs

        // Fallback for tls-auth/tls-crypt UDP servers that drop unauthenticated packets:
        val tcpFallback = try {
            val start = android.os.SystemClock.elapsedRealtime()
            java.net.Socket().use { sock ->
                sock.connect(java.net.InetSocketAddress(addr, port), 1200)
            }
            (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
        } catch (_: Exception) {
            -1L
        }
        if (tcpFallback > 0) return tcpFallback

        return try {
            val start = android.os.SystemClock.elapsedRealtime()
            if (addr.isReachable(1200)) {
                (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
            } else -1L
        } catch (_: Exception) {
            -1L
        }
    }
}
