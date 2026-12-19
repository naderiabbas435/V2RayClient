package com.rayclient.v2ray.vpn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.MainActivity
import com.rayclient.v2ray.R
import com.rayclient.v2ray.data.ConfigRepository
import com.rayclient.v2ray.model.V2RayConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Official Android Quick Settings Tile for Nuvix VPN.
 * Stays synchronized with the combined state of all engines (Xray, Sing-box, WireGuard/AWG, OpenVPN).
 */
class NuvixTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        val state = combinedState()
        when (state) {
            VpnState.CONNECTING, VpnState.DISCONNECTING -> {
                // Ignore duplicate taps while transitioning
                refreshTile()
                return
            }
            VpnState.CONNECTED -> {
                stopAllEngines(applicationContext)
                refreshTile()
                return
            }
            VpnState.DISCONNECTED, VpnState.ERROR -> {
                val repo = ConfigRepository(applicationContext)
                val configs = repo.loadConfigs()
                val selected = configs.find { it.id == repo.getSelectedId() } ?: configs.firstOrNull()
                if (selected == null) {
                    Toast.makeText(applicationContext, "No server selected in Nuvix VPN", Toast.LENGTH_SHORT).show()
                    openApp()
                    return
                }
                if (VpnService.prepare(applicationContext) != null) {
                    openApp()
                    return
                }
                startConfigViaRouter(applicationContext, repo, selected)
                refreshTile()
            }
        }
    }

    private fun openApp() {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = android.app.PendingIntent.getActivity(
                applicationContext,
                2001,
                intent,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun startConfigViaRouter(context: Context, repo: ConfigRepository, config: V2RayConfig) {
        val engineMode = repo.getEngineMode()
        val resolution = EngineRouter.resolve(engineMode, config)
        if (resolution !is EngineResolution.Ready) {
            openApp()
            return
        }
        val target = resolution.engine
        when (target) {
            ResolvedEngine.TELEGRAM -> openApp()
            ResolvedEngine.WIREGUARD -> {
                stopOtherEngines(context, target)
                tileScope.launch {
                    runCatching { WireGuardManager.start(context, config) }
                    requestTileUpdate(context)
                }
            }
            ResolvedEngine.OPENVPN -> {
                stopOtherEngines(context, target)
                val (u, p) = repo.getOpenVpnCreds(config.id)
                tileScope.launch {
                    runCatching { OpenVpnManager.start(context, config.remark, config.xrayJson, u, p) }
                    requestTileUpdate(context)
                }
            }
            ResolvedEngine.SINGBOX, ResolvedEngine.XRAY, ResolvedEngine.NPV -> {
                stopOtherEngines(context, target)
                val useSingBox = target == ResolvedEngine.SINGBOX ||
                    (target == ResolvedEngine.NPV && SingBoxConfigBuilder.isSingBoxNativeProtocol(config.protocol))
                val payload = if (useSingBox) {
                    runCatching { SingBoxConfigBuilder.build(config) }.getOrNull() ?: return openApp()
                } else {
                    config.xrayJson
                }
                val intent = Intent(context, V2RayVpnService::class.java).apply {
                    action = V2RayVpnService.ACTION_CONNECT
                    putExtra(V2RayVpnService.EXTRA_XRAY_JSON, payload)
                    putExtra(V2RayVpnService.EXTRA_REMARK, config.remark)
                    putExtra(V2RayVpnService.EXTRA_ENGINE, if (useSingBox) "singbox" else "xray")
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }

    private fun stopOtherEngines(context: Context, keep: ResolvedEngine) {
        if (keep != ResolvedEngine.WIREGUARD) runCatching { WireGuardManager.stop(context) }
        if (keep != ResolvedEngine.OPENVPN) runCatching { OpenVpnManager.stop(context) }
        if (keep != ResolvedEngine.XRAY && keep != ResolvedEngine.SINGBOX && keep != ResolvedEngine.NPV) {
            runCatching {
                context.startService(Intent(context, V2RayVpnService::class.java).apply {
                    action = V2RayVpnService.ACTION_DISCONNECT
                })
            }
        }
    }

    private fun stopAllEngines(context: Context) {
        runCatching { WireGuardManager.stop(context) }
        runCatching { OpenVpnManager.stop(context) }
        runCatching {
            context.startService(Intent(context, V2RayVpnService::class.java).apply {
                action = V2RayVpnService.ACTION_DISCONNECT
            })
        }
        VpnNotificationManager.cancel(context)
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val repo = ConfigRepository(applicationContext)
        val configs = repo.loadConfigs()
        val selected = configs.find { it.id == repo.getSelectedId() } ?: configs.firstOrNull()
        val state = combinedState()

        tile.icon = Icon.createWithResource(applicationContext, R.drawable.ic_stat_nuvix)
        tile.label = "Nuvix VPN"
        when (state) {
            VpnState.CONNECTED -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = selected?.remark ?: "Connected"
                }
            }
            VpnState.CONNECTING -> {
                tile.state = Tile.STATE_ACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Connecting..."
                }
            }
            VpnState.DISCONNECTING -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Disconnecting..."
                }
            }
            VpnState.ERROR -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = "Error"
                }
            }
            VpnState.DISCONNECTED -> {
                tile.state = Tile.STATE_INACTIVE
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = selected?.remark ?: "Disconnected"
                }
            }
        }
        tile.updateTile()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun combinedState(): VpnState {
            val xray = V2RayVpnService.vpnState.value
            val ovpn = OpenVpnManager.vpnState.value
            val wg = WireGuardManager.vpnState.value
            return when {
                xray == VpnState.DISCONNECTING || ovpn == VpnState.DISCONNECTING || wg == VpnState.DISCONNECTING -> VpnState.DISCONNECTING
                xray == VpnState.CONNECTED || ovpn == VpnState.CONNECTED || wg == VpnState.CONNECTED -> VpnState.CONNECTED
                xray == VpnState.CONNECTING || ovpn == VpnState.CONNECTING || wg == VpnState.CONNECTING -> VpnState.CONNECTING
                ovpn == VpnState.ERROR || wg == VpnState.ERROR || xray == VpnState.ERROR -> VpnState.ERROR
                else -> VpnState.DISCONNECTED
            }
        }

        fun requestTileUpdate(context: Context) {
            runCatching {
                requestListeningState(context, ComponentName(context, NuvixTileService::class.java))
            }
        }
    }
}
