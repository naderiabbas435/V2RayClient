package com.rayclient.v2ray.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import com.rayclient.v2ray.MainActivity
import com.rayclient.v2ray.dns.DnsSettingsManager
import com.rayclient.v2ray.parser.V2RayConfigParser
import com.rayclient.v2ray.splittunnel.SplitTunnelingManager
import com.rayclient.v2ray.widget.NuvixWidgetProvider
import hev.htproxy.TProxyService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File
import kotlin.math.abs

enum class VpnState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    DISCONNECTING,
    ERROR
}

enum class ConnectionQuality {
    IDLE,
    EXCELLENT,
    GOOD,
    UNSTABLE,
    POOR
}

data class TrafficStats(
    val txBytes: Long = 0L,
    val rxBytes: Long = 0L,
    val txSpeedBps: Long = 0L,
    val rxSpeedBps: Long = 0L
)

class V2RayVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var tunInterface: ParcelFileDescriptor? = null
    private var coreController: CoreController? = null
    private var statsJob: Job? = null
    private var qualityJob: Job? = null
    private var activeXrayJson: String = ""
    private var activeEngine: String = "xray"

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                stopVpn()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                val xrayJson = intent.getStringExtra(EXTRA_XRAY_JSON) ?: return START_NOT_STICKY
                val remark = intent.getStringExtra(EXTRA_REMARK) ?: "Nuvix Server"
                val engine = intent.getStringExtra(EXTRA_ENGINE) ?: "xray"
                activeXrayJson = xrayJson
                activeEngine = engine
                _activeServerName.value = remark
                startForegroundNotification("Connecting to $remark...")
                NuvixWidgetProvider.updateAllWidgets(this)
        NuvixTileService.requestTileUpdate(this)
                serviceScope.launch {
                    startVpn(xrayJson, remark, engine)
                }
            }
        }
        return START_STICKY
    }

    private fun startVpn(configPayload: String, remark: String, engine: String = "xray") {
        try {
            _vpnState.value = VpnState.CONNECTING
            _statusMessage.value = if (engine == "singbox") "Starting sing-box core..." else "Starting Xray core..."
            _connectedSinceMs.value = 0L
            _connectionQuality.value = ConnectionQuality.IDLE
            _liveLatencyMs.value = null
            NuvixWidgetProvider.updateAllWidgets(this)
        NuvixTileService.requestTileUpdate(this)

            val dnsSettings = DnsSettingsManager.getSettings(this)
            val effectivePayload = if (engine == "singbox") {
                DnsSettingsManager.injectIntoSingBoxJson(configPayload, dnsSettings)
            } else {
                DnsSettingsManager.injectIntoXrayJson(configPayload, dnsSettings)
            }

            if (engine == "singbox") {
                SingBoxManager.startProcess(this, effectivePayload, V2RayConfigParser.SOCKS_PORT)
            } else {
                Libv2ray.initCoreEnv(filesDir.absolutePath, "")
                val controller = Libv2ray.newCoreController(object : CoreCallbackHandler {
                    override fun startup(): Long = 0
                    override fun shutdown(): Long = 0
                    override fun onEmitStatus(status: Long, msg: String?): Long {
                        if (!msg.isNullOrBlank()) {
                            _statusMessage.value = msg
                        }
                        return 0
                    }
                })
                coreController = controller
                controller.startLoop(effectivePayload, 0)
            }

            val builder = Builder()
                .setSession(remark)
                .setMtu(VPN_MTU)
                .addAddress("10.0.0.2", 30)
                .addRoute("0.0.0.0", 0)

            val builderDns = DnsSettingsManager.resolveBuilderDnsServers(dnsSettings)
            builderDns.forEach { server ->
                runCatching { builder.addDnsServer(server) }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            SplitTunnelingManager.applyToVpnBuilder(this, builder, packageName)

            val pfd = builder.establish() ?: throw IllegalStateException("Failed to establish TUN interface")
            tunInterface = pfd

            val tunnelConfig = File(filesDir, "tunnel.yml")
            tunnelConfig.writeText(
                buildString {
                    appendLine("tunnel:")
                    appendLine("  mtu: $VPN_MTU")
                    appendLine("socks5:")
                    appendLine("  port: ${V2RayConfigParser.SOCKS_PORT}")
                    appendLine("  address: 127.0.0.1")
                    appendLine("  udp: udp")
                    appendLine("misc:")
                    appendLine("  task-stack-size: 81920")
                    appendLine("  tcp-buffer-size: 65536")
                    appendLine("  udp-recv-buffer-size: 524288")
                    appendLine("  udp-copy-buffer-nums: 10")
                    appendLine("  connect-timeout: 5000")
                    appendLine("  read-write-timeout: 60000")
                }
            )

            val started = TProxyService.TProxyStartService(tunnelConfig.absolutePath, pfd.fd)
            if (!started) {
                throw IllegalStateException("Failed to start tun2socks service")
            }

            val now = System.currentTimeMillis()
            _connectedSinceMs.value = now
            _lastConnectedAtMs.value = now
            _vpnState.value = VpnState.CONNECTED
            _statusMessage.value = "Connected to $remark"
            startForegroundNotification("Connected: $remark")
            NuvixWidgetProvider.updateAllWidgets(this)
        NuvixTileService.requestTileUpdate(this)
            startStatsLoop()
            startQualityMonitorLoop()
        } catch (e: Exception) {
            _vpnState.value = VpnState.ERROR
            _statusMessage.value = e.message ?: "Connection failed"
            _connectedSinceMs.value = 0L
            _connectionQuality.value = ConnectionQuality.POOR
            NuvixWidgetProvider.updateAllWidgets(this)
        NuvixTileService.requestTileUpdate(this)
            stopVpn()
        }
    }

    private fun startStatsLoop() {
        statsJob?.cancel()
        statsJob = serviceScope.launch {
            var prevTx = 0L
            var prevRx = 0L
            while (isActive && _vpnState.value == VpnState.CONNECTED) {
                try {
                    val stats = TProxyService.TProxyGetStats()
                    if (stats.size >= 4) {
                        val tx = stats[1]
                        val rx = stats[3]
                        val txSpeed = (tx - prevTx).coerceAtLeast(0L)
                        val rxSpeed = (rx - prevRx).coerceAtLeast(0L)
                        prevTx = tx
                        prevRx = rx
                        _trafficStats.value = TrafficStats(
                            txBytes = tx,
                            rxBytes = rx,
                            txSpeedBps = txSpeed,
                            rxSpeedBps = rxSpeed
                        )
                    }
                } catch (_: Exception) {
                }
                delay(1000)
            }
        }
    }

    private fun startQualityMonitorLoop() {
        qualityJob?.cancel()
        qualityJob = serviceScope.launch {
            val recentSamples = mutableListOf<Long>()
            var failCount = 0
            while (isActive && _vpnState.value == VpnState.CONNECTED) {
                val delayMs = try {
                    if (activeEngine == "singbox") {
                        SingBoxManager.measureLiveDelay(V2RayConfigParser.SOCKS_PORT)
                    } else {
                        coreController?.measureDelay("https://www.gstatic.com/generate_204") ?: -1L
                    }
                } catch (_: Exception) {
                    -1L
                }

                if (delayMs > 0) {
                    failCount = 0
                    _liveLatencyMs.value = delayMs
                    recentSamples.add(delayMs)
                    if (recentSamples.size > 5) recentSamples.removeAt(0)

                    val avg = recentSamples.average()
                    val jitter = if (recentSamples.size >= 2) {
                        recentSamples.zipWithNext { a, b -> abs(a - b) }.average()
                    } else 0.0

                    _connectionQuality.value = when {
                        avg < 220 && jitter < 60 -> ConnectionQuality.EXCELLENT
                        avg < 450 && jitter < 130 -> ConnectionQuality.GOOD
                        avg < 900 -> ConnectionQuality.UNSTABLE
                        else -> ConnectionQuality.POOR
                    }
                } else {
                    failCount++
                    _connectionQuality.value = if (failCount >= 2) ConnectionQuality.POOR else ConnectionQuality.UNSTABLE
                }
                delay(15000)
            }
        }
    }

    private fun stopVpn() {
        statsJob?.cancel()
        statsJob = null
        qualityJob?.cancel()
        qualityJob = null

        try {
            if (TProxyService.TProxyIsRunning()) {
                TProxyService.TProxyStopService()
            }
        } catch (_: Exception) {
        }

        try {
            tunInterface?.close()
            tunInterface = null
        } catch (_: Exception) {
        }

        try {
            coreController?.stopLoop()
            coreController = null
        } catch (_: Exception) {
        }

        try {
            SingBoxManager.stopProcess()
        } catch (_: Exception) {
        }

        _trafficStats.value = TrafficStats()
        _connectedSinceMs.value = 0L
        _liveLatencyMs.value = null
        _connectionQuality.value = ConnectionQuality.IDLE
        if (_vpnState.value != VpnState.ERROR) {
            _vpnState.value = VpnState.DISCONNECTED
            _statusMessage.value = "Disconnected"
        }
        NuvixWidgetProvider.updateAllWidgets(this)
        NuvixTileService.requestTileUpdate(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopVpn()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopVpn()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundNotification(text: String) {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Nuvix VPN Status",
                NotificationManager.IMPORTANCE_LOW
            )
            manager.createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val disconnectIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, V2RayVpnService::class.java).apply { action = ACTION_DISCONNECT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        val notification = builder
            .setContentTitle("${_activeServerName.value.ifBlank { "Nuvix VPN" }} • ${if (activeEngine == "singbox") "SING-BOX" else "XRAY"}")
            .setContentText(text)
            .setSmallIcon(com.rayclient.v2ray.R.drawable.ic_stat_nuvix)
            .setContentIntent(openIntent)
            .addAction(
                Notification.Action.Builder(
                    null,
                    "Disconnect",
                    disconnectIntent
                ).build()
            )
            .setOngoing(true)
            .build()

        startForeground(NOTIFICATION_ID, notification)
    }

    companion object {
        const val ACTION_CONNECT = "com.rayclient.v2ray.CONNECT"
        const val ACTION_DISCONNECT = "com.rayclient.v2ray.DISCONNECT"
        const val EXTRA_XRAY_JSON = "extra_xray_json"
        const val EXTRA_REMARK = "extra_remark"
        const val EXTRA_ENGINE = "extra_engine"

        private const val CHANNEL_ID = "nuvix_vpn_channel"
        private const val NOTIFICATION_ID = 1001
        private const val VPN_MTU = 1500

        private val _vpnState = MutableStateFlow(VpnState.DISCONNECTED)
        val vpnState: StateFlow<VpnState> = _vpnState.asStateFlow()

        fun clearError() {
            if (_vpnState.value == VpnState.ERROR) {
                _vpnState.value = VpnState.DISCONNECTED
                _statusMessage.value = "Disconnected"
            }
        }

        private val _statusMessage = MutableStateFlow("Ready")
        val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

        private val _trafficStats = MutableStateFlow(TrafficStats())
        val trafficStats: StateFlow<TrafficStats> = _trafficStats.asStateFlow()

        private val _connectedSinceMs = MutableStateFlow(0L)
        val connectedSinceMs: StateFlow<Long> = _connectedSinceMs.asStateFlow()

        private val _lastConnectedAtMs = MutableStateFlow(0L)
        val lastConnectedAtMs: StateFlow<Long> = _lastConnectedAtMs.asStateFlow()

        private val _liveLatencyMs = MutableStateFlow<Long?>(null)
        val liveLatencyMs: StateFlow<Long?> = _liveLatencyMs.asStateFlow()

        private val _connectionQuality = MutableStateFlow(ConnectionQuality.IDLE)
        val connectionQuality: StateFlow<ConnectionQuality> = _connectionQuality.asStateFlow()

        private val _activeServerName = MutableStateFlow("No Server Selected")
        val activeServerName: StateFlow<String> = _activeServerName.asStateFlow()
    }
}
