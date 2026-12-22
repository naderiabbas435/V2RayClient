package com.rayclient.v2ray.splittunnel

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.VpnService
import com.rayclient.v2ray.model.EngineMode
import com.rayclient.v2ray.vpn.ResolvedEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

enum class SplitMode(val label: String, val description: String) {
    INCLUDE(
        label = "Include Selected Apps",
        description = "Only selected apps use the VPN tunnel. All others use direct internet."
    ),
    EXCLUDE(
        label = "Exclude Selected Apps",
        description = "All apps use the VPN tunnel except the selected apps."
    )
}

data class SplitTunnelSettings(
    val enabled: Boolean = false,
    val mode: SplitMode = SplitMode.EXCLUDE,
    val selectedPackages: Set<String> = emptySet()
)

data class AppEntry(
    val packageName: String,
    val label: String,
    val isSystemApp: Boolean
)

data class SplitSupportStatus(
    val supported: Boolean,
    val note: String
)

object SplitTunnelingManager {
    private const val PREFS_NAME = "nuvix_split_tunnel"
    private const val KEY_ENABLED = "split_enabled"
    private const val KEY_MODE = "split_mode"
    private const val KEY_PACKAGES = "split_packages"

    private val _settings = MutableStateFlow(SplitTunnelSettings())
    val settings: StateFlow<SplitTunnelSettings> = _settings.asStateFlow()

    @Volatile
    private var initialized = false

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val p = prefs(context)
            val modeName = p.getString(KEY_MODE, SplitMode.EXCLUDE.name) ?: SplitMode.EXCLUDE.name
            val mode = runCatching { SplitMode.valueOf(modeName) }.getOrDefault(SplitMode.EXCLUDE)
            val pkgs = p.getStringSet(KEY_PACKAGES, emptySet())?.toSet() ?: emptySet()
            _settings.value = SplitTunnelSettings(
                enabled = p.getBoolean(KEY_ENABLED, false),
                mode = mode,
                selectedPackages = pkgs
            )
            initialized = true
        }
    }

    fun getSettings(context: Context): SplitTunnelSettings {
        init(context)
        return _settings.value
    }

    fun saveSettings(context: Context, updated: SplitTunnelSettings) {
        init(context)
        val clean = updated.selectedPackages
            .filter { it.isNotBlank() && it != context.packageName }
            .toSet()
        val normalized = updated.copy(selectedPackages = clean)
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, normalized.enabled)
            .putString(KEY_MODE, normalized.mode.name)
            .putStringSet(KEY_PACKAGES, normalized.selectedPackages)
            .apply()
        _settings.value = normalized
    }

    fun getSupport(engineMode: EngineMode): SplitSupportStatus {
        return when (engineMode) {
            EngineMode.AUTO, EngineMode.XRAY, EngineMode.SINGBOX, EngineMode.NPV ->
                SplitSupportStatus(true, "Supported via shared VpnService")
            EngineMode.WIREGUARD ->
                SplitSupportStatus(true, "Supported via WireGuard/AmneziaWG per-app rules")
            EngineMode.OPENVPN ->
                SplitSupportStatus(true, "Supported via OpenVPN VpnProfile rules")
            EngineMode.TELEGRAM ->
                SplitSupportStatus(false, "Unsupported: Telegram Proxy does not use a device VPN tunnel.")
        }
    }

    fun getResolvedSupport(engine: ResolvedEngine): SplitSupportStatus {
        return when (engine) {
            ResolvedEngine.XRAY, ResolvedEngine.SINGBOX, ResolvedEngine.NPV,
            ResolvedEngine.WIREGUARD, ResolvedEngine.OPENVPN ->
                SplitSupportStatus(true, "Supported on ${engine.coreName}")
            ResolvedEngine.TELEGRAM ->
                SplitSupportStatus(false, "Unsupported on Telegram Proxy")
        }
    }

    fun summaryLabel(settings: SplitTunnelSettings): String {
        if (!settings.enabled) return "Disabled"
        val count = settings.selectedPackages.size
        val modeTag = if (settings.mode == SplitMode.INCLUDE) "Include" else "Exclude"
        return "$modeTag • $count ${if (count == 1) "app" else "apps"}"
    }

    /**
     * Filters stored packages against currently installed packages so uninstalled apps
     * never throw NameNotFoundException or leak stale entries into VpnService.Builder.
     */
    fun getValidInstalledPackages(context: Context, packages: Set<String>): Set<String> {
        if (packages.isEmpty()) return emptySet()
        val pm = context.packageManager
        val self = context.packageName
        return packages.filter { pkg ->
            pkg.isNotBlank() && pkg != self && runCatching {
                pm.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
        }.toSet()
    }

    /**
     * Loads installed apps off the main thread, sorted alphabetically by display label.
     */
    suspend fun loadInstalledApps(context: Context): List<AppEntry> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val self = context.packageName
        val apps = runCatching {
            pm.getInstalledApplications(PackageManager.GET_META_DATA)
        }.getOrDefault(emptyList())

        apps.asSequence()
            .filter { it.packageName != self }
            .filter { info ->
                // Keep all user-installed apps and system apps that have a launcher icon
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                !isSystem || pm.getLaunchIntentForPackage(info.packageName) != null
            }
            .map { info ->
                val label = runCatching { pm.getApplicationLabel(info).toString() }
                    .getOrDefault(info.packageName)
                    .ifBlank { info.packageName }
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                AppEntry(
                    packageName = info.packageName,
                    label = label,
                    isSystemApp = isSystem
                )
            }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun loadAppIcon(context: Context, packageName: String): Drawable? {
        return runCatching {
            context.packageManager.getApplicationIcon(packageName)
        }.getOrNull()
    }

    /**
     * Applies Split Tunneling strictly to Android's VpnService.Builder.
     * Android forbids combining addAllowedApplication and addDisallowedApplication on one Builder.
     */
    fun applyToVpnBuilder(
        context: Context,
        builder: VpnService.Builder,
        selfPackageName: String
    ) {
        val current = getSettings(context)
        val validPkgs = getValidInstalledPackages(context, current.selectedPackages)

        if (!current.enabled) {
            runCatching { builder.addDisallowedApplication(selfPackageName) }
            return
        }

        when (current.mode) {
            SplitMode.INCLUDE -> {
                if (validPkgs.isEmpty()) {
                    // Nothing selected in Include mode: avoid breaking tunnel loop by disallowing self
                    runCatching { builder.addDisallowedApplication(selfPackageName) }
                } else {
                    validPkgs.forEach { pkg ->
                        runCatching { builder.addAllowedApplication(pkg) }
                    }
                }
            }
            SplitMode.EXCLUDE -> {
                runCatching { builder.addDisallowedApplication(selfPackageName) }
                validPkgs.forEach { pkg ->
                    runCatching { builder.addDisallowedApplication(pkg) }
                }
            }
        }
    }
}
