package com.rayclient.v2ray

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.VpnService
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.pointer.pointerInput
import com.rayclient.v2ray.netintel.NetworkIntelligenceScreen
import com.rayclient.v2ray.ui.PortraitCaptureActivity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.data.ConfigRepository
import com.rayclient.v2ray.data.SubscriptionFetcher
import com.rayclient.v2ray.model.AccentPreset
import com.rayclient.v2ray.model.SubscriptionItem
import com.rayclient.v2ray.model.EngineMode
import com.rayclient.v2ray.model.ThemeMode
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.net.ExitLocation
import com.rayclient.v2ray.net.LeakStatus
import com.rayclient.v2ray.net.LeakTestReport
import com.rayclient.v2ray.net.PrivacyLeakTester
import com.rayclient.v2ray.parser.NpvContainerParser
import com.rayclient.v2ray.parser.NpvInspectResult
import com.rayclient.v2ray.parser.V2RayConfigParser
import com.rayclient.v2ray.ui.ConfigEditorScreen
import com.rayclient.v2ray.ui.QrCodeHelper
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.rayclient.v2ray.vpn.ConnectionQuality
import com.rayclient.v2ray.vpn.AntiDpiManager
import com.rayclient.v2ray.ui.CleanIpScannerScreen
import com.rayclient.v2ray.vpn.CleanIpScanner
import com.rayclient.v2ray.vpn.SmartBalancerManager
import com.rayclient.v2ray.vpn.SmartBalancerSettings
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.AutoAwesome
import com.rayclient.v2ray.vpn.AntiDpiSettings
import com.rayclient.v2ray.vpn.FragmentPreset
import androidx.compose.material.icons.rounded.Shield
import com.rayclient.v2ray.vpn.EngineResolution
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.ui.draw.rotate
import com.rayclient.v2ray.dns.DnsSettingsManager
import com.rayclient.v2ray.dns.DnsSettingsScreen
import com.rayclient.v2ray.splittunnel.SplitTunnelingManager
import com.rayclient.v2ray.splittunnel.SplitTunnelingScreen
import androidx.compose.material.icons.rounded.AutoMode
import com.rayclient.v2ray.smartconnect.SmartAppConnectManager
import com.rayclient.v2ray.smartconnect.SmartAppConnectScreen
import com.rayclient.v2ray.monitor.MonitorRepository
import com.rayclient.v2ray.monitor.MonitorRootScreen
import com.rayclient.v2ray.monitor.MonitorSection
import com.rayclient.v2ray.vpn.EngineRouter
import com.rayclient.v2ray.vpn.ResolvedEngine
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.core.graphics.drawable.toBitmap
import com.rayclient.v2ray.vpn.NetworkQualityMonitor
import com.rayclient.v2ray.vpn.NuvixTileService
import com.rayclient.v2ray.vpn.OpenVpnManager
import com.rayclient.v2ray.BuildConfig
import com.rayclient.v2ray.vpn.WireGuardManager
import com.rayclient.v2ray.vpn.SingBoxConfigBuilder
import com.rayclient.v2ray.vpn.SingBoxManager
import com.rayclient.v2ray.vpn.TelegramProxyHelper
import com.rayclient.v2ray.vpn.TrafficStats
import com.rayclient.v2ray.vpn.V2RayVpnService
import com.rayclient.v2ray.vpn.VpnState
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.rayclient.v2ray.vpn.XrayCoreManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NavTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    SERVERS("Servers", Icons.Rounded.Dns),
    STATS("Network", Icons.Rounded.BarChart),
    MONITOR("Monitor", Icons.Rounded.Analytics),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    private val pendingOpenUri = mutableStateOf<android.net.Uri?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
            pendingOpenUri.value = null
            pendingOpenUri.value = intent.data
            intent.data = null
            intent.action = Intent.ACTION_MAIN
        }
    }

    override fun onResume() {
        super.onResume()
        WireGuardManager.syncState(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        OpenVpnManager.init(this)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = java.io.StringWriter()
                throwable.printStackTrace(java.io.PrintWriter(sw))
                getSharedPreferences("nuvix_crash", Context.MODE_PRIVATE)
                    .edit()
                    .putString("last_crash", sw.toString().take(4000))
                    .apply()
            }
            prevHandler?.uncaughtException(thread, throwable)
        }
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            pendingOpenUri.value = intent.data
            intent.data = null
            intent.action = Intent.ACTION_MAIN
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val repo = remember { ConfigRepository(context) }

            var themeMode by remember { mutableStateOf(repo.getThemeMode()) }
            var dynamicColor by remember { mutableStateOf(repo.getDynamicColor()) }
            var accentPreset by remember { mutableStateOf(repo.getAccentPreset()) }

            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            val colorScheme = remember(isDark, dynamicColor, accentPreset) {
                if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else {
                    val primary = Color(accentPreset.primaryHex)
                    val secondary = Color(accentPreset.secondaryHex)
                    if (isDark) {
                        darkColorScheme(
                            primary = primary,
                            secondary = secondary,
                            background = Color(0xFF090D16),
                            surface = Color(0xFF131B2E),
                            surfaceVariant = Color(0xFF1C2740),
                            onBackground = Color(0xFFF8FAFC),
                            onSurface = Color(0xFFF8FAFC)
                        )
                    } else {
                        lightColorScheme(
                            primary = primary,
                            secondary = secondary,
                            background = Color(0xFFF3F6FC),
                            surface = Color(0xFFFFFFFF),
                            surfaceVariant = Color(0xFFE6EDF8),
                            onBackground = Color(0xFF0F172A),
                            onSurface = Color(0xFF0F172A)
                        )
                    }
                }
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NuvixApp(
                        repo = repo,
                        pendingOpenUri = pendingOpenUri.value,
                        onOpenUriHandled = { pendingOpenUri.value = null },
                        themeMode = themeMode,
                        onThemeModeChange = {
                            themeMode = it
                            repo.setThemeMode(it)
                        },
                        dynamicColor = dynamicColor,
                        onDynamicColorChange = {
                            dynamicColor = it
                            repo.setDynamicColor(it)
                        },
                        accentPreset = accentPreset,
                        onAccentChange = {
                            accentPreset = it
                            repo.setAccentPreset(it)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuvixApp(
    repo: ConfigRepository,
    pendingOpenUri: android.net.Uri?,
    onOpenUriHandled: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    accentPreset: AccentPreset,
    onAccentChange: (AccentPreset) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(NavTab.HOME) }
    var activeSettingsSubScreen by remember { mutableStateOf<String?>(null) }
    var activeMonitorSection by remember { mutableStateOf(MonitorSection.DASHBOARD) }
    var engineMenuExpanded by remember { mutableStateOf(false) }
    var lastBackPressTimeMs by remember { mutableStateOf(0L) }
    var showLeakDetailsScreen by remember { mutableStateOf(false) }

    var configs by remember { mutableStateOf(repo.loadConfigs()) }
    var subscriptions by remember { mutableStateOf(repo.loadSubscriptions()) }
    var selectedId by remember { mutableStateOf(repo.getSelectedId() ?: configs.firstOrNull()?.id) }
    var engineMode by remember { mutableStateOf(repo.getEngineMode()) }
    var showOvpnLogDialog by remember { mutableStateOf(false) }
    var showWgLogDialog by remember { mutableStateOf(false) }
    var showSingBoxLogDialog by remember { mutableStateOf(false) }
    var ovpnAuthTarget by remember { mutableStateOf<V2RayConfig?>(null) }
    var ovpnAuthUser by remember { mutableStateOf("") }
    var ovpnAuthPass by remember { mutableStateOf("") }
    var ovpnAuthError by remember { mutableStateOf<String?>(null) }
    var npvPasswordBytes by remember { mutableStateOf<ByteArray?>(null) }
    var npvPasswordFileName by remember { mutableStateOf("") }
    var npvPasswordInput by remember { mutableStateOf("") }
    var npvPasswordError by remember { mutableStateOf<String?>(null) }

    var showAddSheet by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showCreateWgDialog by remember { mutableStateOf(false) }
    var showSubDialog by remember { mutableStateOf(false) }
    var editingConfig by remember { mutableStateOf<V2RayConfig?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var protocolFilter by remember { mutableStateOf("ALL") }
    var sortMode by remember { mutableStateOf("DEFAULT") }
    var isMultiSelectMode by remember { mutableStateOf(false) }
    var multiSelectIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var deleteMenuExpanded by remember { mutableStateOf(false) }
    var pendingDeleteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDeleteLabel by remember { mutableStateOf("") }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var customCategories by remember { mutableStateOf(repo.loadCustomCategories()) }
    var showCreateCategoryDialog by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var categoryToDelete by remember { mutableStateOf<String?>(null) }
    var categoryToRename by remember { mutableStateOf<String?>(null) }
    var renameCategoryInput by remember { mutableStateOf("") }
    var isImportingFiles by remember { mutableStateOf(false) }
    var importSummaryDialog by remember { mutableStateOf<String?>(null) }
    val qualitySnap by NetworkQualityMonitor.snapshot.collectAsState()
    var categoryAssignTargets by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAssignCategoryDialog by remember { mutableStateOf(false) }
    var qrShareConfig by remember { mutableStateOf<V2RayConfig?>(null) }

    var isTestingPing by remember { mutableStateOf(false) }
    var testingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pingCompleted by remember { mutableIntStateOf(0) }
    var pingTotal by remember { mutableIntStateOf(0) }
    var pingAllJob by remember { mutableStateOf<Job?>(null) }
    var isUpdatingSubs by remember { mutableStateOf(false) }
    var exitLocation by remember { mutableStateOf<ExitLocation?>(null) }
    var lastCrashText by remember {
        mutableStateOf(
            context.getSharedPreferences("nuvix_crash", Context.MODE_PRIVATE).getString("last_crash", null)
        )
    }
    var leakReport by remember { mutableStateOf(LeakTestReport()) }
    var isRunningLeakTest by remember { mutableStateOf(false) }

    val xrayState by V2RayVpnService.vpnState.collectAsState()
    val xrayStatusMsg by V2RayVpnService.statusMessage.collectAsState()
    val xrayStats by V2RayVpnService.trafficStats.collectAsState()
    val xrayConnectedSinceMs by V2RayVpnService.connectedSinceMs.collectAsState()
    var lastConnectedTimeMs by remember { mutableLongStateOf(repo.getLastConnectedAtMs()) }
    var sessionTotalRxBytes by remember { mutableLongStateOf(0L) }
    var sessionTotalTxBytes by remember { mutableLongStateOf(0L) }
    var pendingFolderImportAction by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    var showFolderImportChoiceDialog by remember { mutableStateOf(false) }
    var folderImportOnlyCurrent by remember { mutableStateOf(true) }
    val xrayLiveLatencyMs by V2RayVpnService.liveLatencyMs.collectAsState()
    val xrayConnectionQuality by V2RayVpnService.connectionQuality.collectAsState()
    var externalLiveLatencyMs by remember { mutableStateOf<Long?>(null) }
    var externalConnectionQuality by remember { mutableStateOf(ConnectionQuality.IDLE) }

    val ovpnState by OpenVpnManager.vpnState.collectAsState()
    val ovpnStatusMsg by OpenVpnManager.statusMessage.collectAsState()
    val ovpnStats by OpenVpnManager.trafficStats.collectAsState()
    val ovpnConnectedSinceMs by OpenVpnManager.connectedSinceMs.collectAsState()
    val ovpnAuthRequired by OpenVpnManager.authRequired.collectAsState()

    val wgState by WireGuardManager.vpnState.collectAsState()
    val wgStatusMsg by WireGuardManager.statusMessage.collectAsState()
    val wgStats by WireGuardManager.trafficStats.collectAsState()
    val wgConnectedSinceMs by WireGuardManager.connectedSinceMs.collectAsState()

    val isOvpnActive = ovpnState == VpnState.CONNECTED || ovpnState == VpnState.CONNECTING || ovpnState == VpnState.DISCONNECTING
    val isWgActive = wgState == VpnState.CONNECTED || wgState == VpnState.CONNECTING || wgState == VpnState.DISCONNECTING
    val vpnState = when {
        xrayState == VpnState.DISCONNECTING || ovpnState == VpnState.DISCONNECTING || wgState == VpnState.DISCONNECTING -> VpnState.DISCONNECTING
        xrayState == VpnState.CONNECTED || ovpnState == VpnState.CONNECTED || wgState == VpnState.CONNECTED -> VpnState.CONNECTED
        xrayState == VpnState.CONNECTING || ovpnState == VpnState.CONNECTING || wgState == VpnState.CONNECTING -> VpnState.CONNECTING
        ovpnState == VpnState.ERROR || wgState == VpnState.ERROR || xrayState == VpnState.ERROR -> VpnState.ERROR
        else -> VpnState.DISCONNECTED
    }
    val statusMsg = when {
        isWgActive || wgState == VpnState.ERROR -> wgStatusMsg
        isOvpnActive || ovpnState == VpnState.ERROR -> ovpnStatusMsg
        else -> xrayStatusMsg
    }
    val trafficStats = when {
        vpnState != VpnState.CONNECTED -> TrafficStats()
        isWgActive -> wgStats
        isOvpnActive -> ovpnStats
        else -> xrayStats
    }
    val connectedSinceMs = when {
        isWgActive -> wgConnectedSinceMs
        isOvpnActive -> ovpnConnectedSinceMs
        else -> xrayConnectedSinceMs
    }
    val liveLatencyMs = if (isWgActive || isOvpnActive) externalLiveLatencyMs else xrayLiveLatencyMs
    val connectionQuality = if (isWgActive || isOvpnActive) externalConnectionQuality else xrayConnectionQuality

    LaunchedEffect(vpnState, isWgActive, isOvpnActive) {
        if (vpnState == VpnState.CONNECTED && (isWgActive || isOvpnActive)) {
            externalConnectionQuality = ConnectionQuality.IDLE
            delay(150)
            val probeUrls = listOf(
                "http://connectivitycheck.gstatic.com/generate_204",
                "https://cp.cloudflare.com/generate_204",
                "https://www.gstatic.com/generate_204"
            )
            while (true) {
                val rtt = withContext(Dispatchers.IO) {
                    val ch = kotlinx.coroutines.channels.Channel<Long>(probeUrls.size)
                    val jobs = probeUrls.map { probeUrl ->
                        launch {
                            var conn: java.net.HttpURLConnection? = null
                            try {
                                val t0 = System.currentTimeMillis()
                                conn = (java.net.URL(probeUrl).openConnection(java.net.Proxy.NO_PROXY) as java.net.HttpURLConnection).apply {
                                    connectTimeout = 2200
                                    readTimeout = 2200
                                    instanceFollowRedirects = false
                                    useCaches = false
                                }
                                val code = conn.responseCode
                                if (code in 200..399) {
                                    ch.trySend((System.currentTimeMillis() - t0).coerceAtLeast(1L))
                                }
                            } catch (_: Throwable) {
                            } finally {
                                runCatching { conn?.disconnect() }
                            }
                        }
                    }
                    val fastest = kotlinx.coroutines.withTimeoutOrNull(2400L) { ch.receive() } ?: -1L
                    jobs.forEach { it.cancel() }
                    ch.close()
                    fastest
                }
                externalLiveLatencyMs = if (rtt > 0) rtt else null
                externalConnectionQuality = when {
                    rtt < 0L -> ConnectionQuality.POOR
                    rtt < 350L -> ConnectionQuality.EXCELLENT
                    rtt < 750L -> ConnectionQuality.GOOD
                    else -> ConnectionQuality.UNSTABLE
                }
                delay(8000)
            }
        } else {
            externalLiveLatencyMs = null
            externalConnectionQuality = ConnectionQuality.IDLE
        }
    }

    // Monitor telemetry initialization, session tracking & lightweight sampling
    val monitorConfig by MonitorRepository.config.collectAsState()
    val monitorActiveConfig = configs.find { it.id == selectedId }
    val monitorActiveEngineLabel = when {
        isWgActive -> "WireGuard / AmneziaWG"
        isOvpnActive -> "OpenVPN"
        else -> when (engineMode) {
            EngineMode.SINGBOX -> "sing-box"
            EngineMode.XRAY -> "Xray"
            else -> monitorActiveConfig?.let { EngineRouter.protocolDisplayName(it) } ?: "Auto"
        }
    }
    LaunchedEffect(Unit) {
        MonitorRepository.init(context)
    }
    LaunchedEffect(vpnState, selectedId, isWgActive, isOvpnActive) {
        MonitorRepository.onVpnStateChanged(
            connected = vpnState == VpnState.CONNECTED,
            configName = monitorActiveConfig?.remark ?: "Unnamed Config",
            engineName = monitorActiveEngineLabel,
            rxBytes = trafficStats.rxBytes,
            txBytes = trafficStats.txBytes,
            finalStatus = when (vpnState) {
                VpnState.CONNECTED -> "Connected"
                VpnState.ERROR -> "Error"
                else -> "Disconnected"
            }
        )
    }
    LaunchedEffect(monitorConfig.sampleIntervalSec, monitorConfig.historyEnabled, monitorConfig.liveChartsEnabled, currentTab) {
        while (true) {
            val isMonitorVisible = currentTab == NavTab.MONITOR
            val shouldCollect = isMonitorVisible || monitorConfig.historyEnabled
            if (shouldCollect) {
                MonitorRepository.collectAndStoreSample(
                    vpnConnected = vpnState == VpnState.CONNECTED,
                    engineName = monitorActiveEngineLabel,
                    totalRxBytes = trafficStats.rxBytes,
                    totalTxBytes = trafficStats.txBytes,
                    pingMs = liveLatencyMs?.takeIf { it > 0L },
                    jitterMs = qualitySnap.jitterMs,
                    packetLossPct = qualitySnap.packetLossPct,
                    persist = monitorConfig.historyEnabled
                )
            }
            val delaySec = if (isMonitorVisible && monitorConfig.liveChartsEnabled) {
                monitorConfig.sampleIntervalSec.coerceIn(5, 60)
            } else {
                monitorConfig.sampleIntervalSec.coerceAtLeast(15)
            }
            kotlinx.coroutines.delay(delaySec * 1000L)
        }
    }

    LaunchedEffect(vpnState) {
        NuvixTileService.requestTileUpdate(context)
        if (vpnState == VpnState.CONNECTED) {
            kotlinx.coroutines.delay(1800L)
            while (true) {
                NetworkQualityMonitor.measure(isVpnConnected = true, sampleCount = 5)
                kotlinx.coroutines.delay(25_000L)
            }
        } else {
            NetworkQualityMonitor.reset(
                pathLabel = if (vpnState == VpnState.CONNECTING) "Connecting..." else "Disconnected"
            )
        }
    }

    LaunchedEffect(ovpnAuthRequired) {
        if (ovpnAuthRequired) {
            val active = configs.find { it.id == selectedId }
            if (active != null && active.protocol.equals("OPENVPN", ignoreCase = true)) {
                val (u, p) = repo.getOpenVpnCreds(active.id)
                ovpnAuthUser = u
                ovpnAuthPass = p
                ovpnAuthError = "Username & password required by OpenVPN server"
                ovpnAuthTarget = active
            }
            OpenVpnManager.clearAuthRequired()
        }
    }

    LaunchedEffect(vpnState, selectedId, isWgActive, isOvpnActive) {
        if (vpnState == VpnState.CONNECTED) {
            val useLocalProxy = !(isWgActive || isOvpnActive)
            var loc: ExitLocation? = null
            for (waitMs in longArrayOf(250L, 700L, 1400L, 2500L)) {
                delay(waitMs)
                loc = withContext(Dispatchers.IO) {
                    runCatching { PrivacyLeakTester.fetchExitLocation(useLocalProxy = useLocalProxy) }.getOrNull()
                }
                if (loc != null) break
            }
            exitLocation = loc
        } else if (vpnState == VpnState.DISCONNECTED || vpnState == VpnState.ERROR) {
            exitLocation = null
        }
    }

    LaunchedEffect(vpnState) {
        when (vpnState) {
            VpnState.CONNECTING -> {
                sessionTotalRxBytes = 0L
                sessionTotalTxBytes = 0L
            }
            VpnState.CONNECTED -> {
                val now = System.currentTimeMillis()
                lastConnectedTimeMs = now
                repo.setLastConnectedAtMs(now)
            }
            else -> Unit
        }
    }

    LaunchedEffect(vpnState, trafficStats) {
        if (vpnState == VpnState.CONNECTED) {
            sessionTotalRxBytes = trafficStats.rxBytes
            sessionTotalTxBytes = trafficStats.txBytes
        }
    }

    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(vpnState, connectedSinceMs) {
        if (vpnState == VpnState.CONNECTED && connectedSinceMs > 0L) {
            while (true) {
                elapsedSeconds = ((System.currentTimeMillis() - connectedSinceMs) / 1000L).coerceAtLeast(0L)
                delay(1000)
            }
        } else {
            elapsedSeconds = 0L
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    fun stopAllEngines() {
        if (xrayState == VpnState.CONNECTED || xrayState == VpnState.CONNECTING) {
            context.startService(Intent(context, V2RayVpnService::class.java).apply {
                action = V2RayVpnService.ACTION_DISCONNECT
            })
        }
        if (ovpnState == VpnState.CONNECTED || ovpnState == VpnState.CONNECTING) {
            OpenVpnManager.stop(context)
        }
        if (wgState == VpnState.CONNECTED || wgState == VpnState.CONNECTING) {
            WireGuardManager.stop(context)
        }
        V2RayVpnService.clearError()
        OpenVpnManager.clearError()
        WireGuardManager.clearError()
    }

    fun stopOtherEnginesExcept(keep: ResolvedEngine?) {
        if (keep != ResolvedEngine.WIREGUARD) {
            if (wgState == VpnState.CONNECTED || wgState == VpnState.CONNECTING) {
                runCatching { WireGuardManager.stop(context) }
            }
            WireGuardManager.clearError()
        }
        if (keep != ResolvedEngine.OPENVPN) {
            if (ovpnState == VpnState.CONNECTED || ovpnState == VpnState.CONNECTING) {
                runCatching { OpenVpnManager.stop(context) }
            }
            OpenVpnManager.clearError()
        }
        if (keep != ResolvedEngine.XRAY && keep != ResolvedEngine.SINGBOX && keep != ResolvedEngine.NPV) {
            if (xrayState == VpnState.CONNECTED || xrayState == VpnState.CONNECTING) {
                runCatching {
                    context.startService(Intent(context, V2RayVpnService::class.java).apply {
                        action = V2RayVpnService.ACTION_DISCONNECT
                    })
                }
            }
            V2RayVpnService.clearError()
        }
    }

    fun startSelectedEngine(config: V2RayConfig, overrideUser: String = "", overridePass: String = "") {
        val resolution = EngineRouter.resolve(config, engineMode)
        if (resolution is EngineResolution.Incompatible) {
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = resolution.reason,
                    actionLabel = "Use Auto",
                    duration = SnackbarDuration.Long
                )
                if (res == SnackbarResult.ActionPerformed) {
                    engineMode = EngineMode.AUTO
                    repo.setEngineMode(EngineMode.AUTO)
                    startSelectedEngine(config, overrideUser, overridePass)
                }
            }
            return
        }

        SmartAppConnectManager.markManualConnect()
        val targetEngine = (resolution as EngineResolution.Ready).engine
        when (targetEngine) {
            ResolvedEngine.TELEGRAM -> {
                if (!TelegramProxyHelper.launchSystemChooser(context, config)) {
                    Toast.makeText(context, "No Telegram app found on this device", Toast.LENGTH_SHORT).show()
                }
            }
            ResolvedEngine.WIREGUARD -> {
                stopOtherEnginesExcept(ResolvedEngine.WIREGUARD)
                runCatching { WireGuardManager.start(context, config) }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "WireGuard error", Toast.LENGTH_LONG).show()
                }
            }
            ResolvedEngine.OPENVPN -> {
                stopOtherEnginesExcept(ResolvedEngine.OPENVPN)
                OpenVpnManager.clearLogs()
                OpenVpnManager.appendLog("Connect tapped: ${config.remark} (${config.address}:${config.port})")
                val (savedUser, savedPass) = repo.getOpenVpnCreds(config.id)
                val u = overrideUser.ifBlank { savedUser }
                val p = overridePass.ifBlank { savedPass }
                scope.launch {
                    val res = withContext(Dispatchers.IO) {
                        runCatching {
                            OpenVpnManager.start(context, config.remark, config.xrayJson, u, p)
                        }.getOrElse { Result.failure(it) }
                    }
                    res.onFailure { err ->
                        if (err.message?.startsWith("AUTH_REQUIRED:") == true) {
                            ovpnAuthUser = u
                            ovpnAuthPass = p
                            ovpnAuthError = err.message?.removePrefix("AUTH_REQUIRED:")
                            ovpnAuthTarget = config
                        } else {
                            Toast.makeText(context, err.message ?: "OpenVPN error", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            ResolvedEngine.SINGBOX, ResolvedEngine.XRAY, ResolvedEngine.NPV -> {
                stopOtherEnginesExcept(targetEngine)
                val useSingBox = targetEngine == ResolvedEngine.SINGBOX ||
                    (targetEngine == ResolvedEngine.NPV && SingBoxConfigBuilder.isSingBoxNativeProtocol(config.protocol))
                val balancerSettings = SmartBalancerManager.getSettings(context)
                val balancerBuilt = if (!useSingBox && balancerSettings.enabled && SmartBalancerManager.isXrayEligible(config)) {
                    SmartBalancerManager.buildBalancerJson(context, config, configs, balancerSettings)
                } else {
                    null
                }
                val payload = if (useSingBox) {
                    try {
                        SingBoxConfigBuilder.build(config)
                    } catch (e: Exception) {
                        Toast.makeText(context, e.message ?: "Failed to build sing-box config", Toast.LENGTH_LONG).show()
                        return
                    }
                } else if (balancerBuilt != null) {
                    balancerBuilt.first
                } else {
                    config.xrayJson
                }
                val displayRemark = if (balancerBuilt != null) {
                    "Auto-Balancer (${balancerBuilt.second} nodes)"
                } else {
                    config.remark
                }
                runCatching {
                    val intent = Intent(context, V2RayVpnService::class.java).apply {
                        action = V2RayVpnService.ACTION_CONNECT
                        putExtra(V2RayVpnService.EXTRA_XRAY_JSON, payload)
                        putExtra(V2RayVpnService.EXTRA_REMARK, displayRemark)
                        putExtra(V2RayVpnService.EXTRA_ENGINE, if (useSingBox) "singbox" else "xray")
                    }
                    ContextCompat.startForegroundService(context, intent)
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Failed to start ${targetEngine.coreName}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val active = configs.find { it.id == selectedId }
            if (active != null) startSelectedEngine(active)
        } else {
            Toast.makeText(context, "VPN permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleConnection(targetConfig: V2RayConfig? = null) {
        val switchingServer = targetConfig != null && targetConfig.id != selectedId
        if (targetConfig != null) {
            selectedId = targetConfig.id
            repo.setSelectedId(targetConfig.id)
        }
        if ((vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING) && !switchingServer) {
            stopAllEngines()
        } else {
            val active = targetConfig ?: configs.find { it.id == selectedId }
            if (active == null) {
                currentTab = NavTab.SERVERS
                Toast.makeText(context, "Please add or select a server first", Toast.LENGTH_SHORT).show()
                return
            }
            if (TelegramProxyHelper.isTelegramProxy(active) ||
                (engineMode == EngineMode.TELEGRAM && TelegramProxyHelper.isTelegramCapable(active))
            ) {
                startSelectedEngine(active)
                return
            }
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                startSelectedEngine(active)
            }
        }
    }

    fun applyFolderMembership(list: List<V2RayConfig>, targetFolder: String?, onlyCurrentFolder: Boolean): List<V2RayConfig> {
        if (targetFolder.isNullOrBlank()) return list
        return list.map { cfg ->
            cfg.copy(
                categories = cfg.categories + targetFolder,
                inAll = !onlyCurrentFolder
            )
        }
    }

    fun dispatchFolderAwareImport(action: (onlyCurrentFolder: Boolean) -> Unit) {
        if (currentTab == NavTab.SERVERS && customCategories.contains(protocolFilter)) {
            folderImportOnlyCurrent = true
            pendingFolderImportAction = action
            showFolderImportChoiceDialog = true
        } else {
            action(false)
        }
    }

    fun importText(text: String, fileName: String = "", targetFolder: String? = null, onlyCurrentFolder: Boolean = false) {
        val parsed = applyFolderMembership(
            V2RayConfigParser.parseMultiple(text, fileName),
            targetFolder,
            onlyCurrentFolder
        )
        if (parsed.isEmpty()) {
            Toast.makeText(context, "No valid config found", Toast.LENGTH_SHORT).show()
            return
        }
        val updated = configs + parsed
        configs = updated
        repo.saveConfigs(updated)
        if (selectedId == null) {
            selectedId = parsed.first().id
            repo.setSelectedId(selectedId)
        }
        Toast.makeText(context, "Imported ${parsed.size} server(s)", Toast.LENGTH_SHORT).show()
    }

    fun importBytes(bytes: ByteArray, fileName: String = "", targetFolder: String? = null, onlyCurrentFolder: Boolean = false) {
        if (NpvContainerParser.isNpvFile(fileName, bytes)) {
            when (val res = NpvContainerParser.inspect(context, bytes, fileName)) {
                is NpvInspectResult.Open -> {
                    val prepared = applyFolderMembership(res.configs, targetFolder, onlyCurrentFolder)
                    val updated = configs + prepared
                    configs = updated
                    repo.saveConfigs(updated)
                    if (selectedId == null) {
                        selectedId = prepared.first().id
                        repo.setSelectedId(selectedId)
                    }
                    Toast.makeText(context, "Imported ${prepared.size} NPV server(s)", Toast.LENGTH_SHORT).show()
                }
                is NpvInspectResult.NeedsPassword -> {
                    npvPasswordBytes = bytes
                    npvPasswordFileName = fileName.ifBlank { "config.npvt" }
                    npvPasswordInput = ""
                    npvPasswordError = null
                }
                is NpvInspectResult.AppLocked -> {
                    Toast.makeText(context, res.reason, Toast.LENGTH_LONG).show()
                }
                is NpvInspectResult.Error -> {
                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                }
            }
            return
        }
        val text = bytes.toString(Charsets.UTF_8)
        importText(text, fileName, targetFolder, onlyCurrentFolder)
    }

    fun resolveDisplayName(uri: android.net.Uri): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported"
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/') ?: "Imported"
        }
    }

    LaunchedEffect(pendingOpenUri) {
        val uri = pendingOpenUri ?: return@LaunchedEffect
        try {
            val (bytes, name) = withContext(Dispatchers.IO) {
                val data = context.contentResolver.openInputStream(uri)
                    ?.use { it.readBytes() } ?: ByteArray(0)
                data to resolveDisplayName(uri)
            }
            importBytes(bytes, name)
            currentTab = NavTab.SERVERS
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to open file: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
            onOpenUriHandled()
        }
    }

    val qrScanLauncher = rememberLauncherForActivityResult(ScanContract()) { result ->
        val raw = result.contents?.trim()
        if (raw.isNullOrBlank()) return@rememberLauncherForActivityResult
        try {
            val parsed = V2RayConfigParser.parseMultiple(raw, "QR")
            if (parsed.isEmpty()) {
                Toast.makeText(context, "Invalid or unsupported QR config", Toast.LENGTH_LONG).show()
                return@rememberLauncherForActivityResult
            }
            val existingUris = configs.map { it.rawUri.trim() }.toSet()
            val unique = parsed.filterNot { existingUris.contains(it.rawUri.trim()) }
            if (unique.isEmpty()) {
                Toast.makeText(context, "This config already exists", Toast.LENGTH_SHORT).show()
                return@rememberLauncherForActivityResult
            }
            val activeFolder = if (currentTab == NavTab.SERVERS && customCategories.contains(protocolFilter)) protocolFilter else null
            if (activeFolder != null) {
                dispatchFolderAwareImport { onlyCurr ->
                    val prepared = applyFolderMembership(unique, activeFolder, onlyCurr)
                    val updated = configs + prepared
                    configs = updated
                    repo.saveConfigs(updated)
                    if (selectedId == null) {
                        selectedId = prepared.first().id
                        repo.setSelectedId(selectedId)
                    }
                    Toast.makeText(context, "Imported ${prepared.size} server(s) from QR", Toast.LENGTH_SHORT).show()
                }
            } else {
                val updated = configs + unique
                configs = updated
                repo.saveConfigs(updated)
                if (selectedId == null) {
                    selectedId = unique.first().id
                    repo.setSelectedId(selectedId)
                }
                Toast.makeText(context, "Imported ${unique.size} server(s) from QR", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Throwable) {
            Toast.makeText(context, "Failed to parse QR Code", Toast.LENGTH_LONG).show()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        if (uris.size == 1) {
            val uri = uris.first()
            try {
                val bytes = context.contentResolver.openInputStream(uri)
                    ?.use { it.readBytes() } ?: ByteArray(0)
                val name = resolveDisplayName(uri)
                val activeFolder = if (currentTab == NavTab.SERVERS && customCategories.contains(protocolFilter)) protocolFilter else null
                if (activeFolder != null) {
                    dispatchFolderAwareImport { onlyCurr -> importBytes(bytes, name, activeFolder, onlyCurr) }
                } else {
                    importBytes(bytes, name)
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to read file: ${e.message}", Toast.LENGTH_SHORT).show()
            }
            return@rememberLauncherForActivityResult
        }

        val activeFolder = if (currentTab == NavTab.SERVERS && customCategories.contains(protocolFilter)) protocolFilter else null
        isImportingFiles = true
        scope.launch {
            val existingKeys = configs.map { "${it.protocol}:${it.address}:${it.port}:${it.rawUri.take(80)}" }.toMutableSet()
            var importedCount = 0
            var duplicateCount = 0
            var invalidCount = 0
            var errorCount = 0
            val newlyAdded = mutableListOf<V2RayConfig>()

            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    try {
                        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        if (bytes == null || bytes.isEmpty()) {
                            invalidCount++
                            continue
                        }
                        val name = resolveDisplayName(uri)
                        val text = bytes.toString(Charsets.UTF_8)
                        val parsed = V2RayConfigParser.parseMultiple(text, name)
                        if (parsed.isEmpty()) {
                            invalidCount++
                            continue
                        }
                        for (cfg in parsed) {
                            val key = "${cfg.protocol}:${cfg.address}:${cfg.port}:${cfg.rawUri.take(80)}"
                            if (existingKeys.add(key)) {
                                val enriched = if (activeFolder != null) {
                                    cfg.copy(categories = cfg.categories + activeFolder)
                                } else cfg
                                newlyAdded.add(enriched)
                                importedCount++
                            } else {
                                duplicateCount++
                            }
                        }
                    } catch (_: Throwable) {
                        errorCount++
                    }
                }
            }

            if (newlyAdded.isNotEmpty()) {
                val updated = configs + newlyAdded
                configs = updated
                repo.saveConfigs(updated)
                if (selectedId == null) {
                    selectedId = newlyAdded.first().id
                    repo.setSelectedId(selectedId)
                }
            }
            isImportingFiles = false
            importSummaryDialog = buildString {
                appendLine("Selected files: ${uris.size}")
                appendLine("Imported: $importedCount")
                appendLine("Duplicates skipped: $duplicateCount")
                appendLine("Invalid / unsupported: $invalidCount")
                append("Read errors: $errorCount")
            }
        }
    }

    fun importFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipItem = clipboard.primaryClip?.getItemAt(0)
        val plainText = clipItem?.text?.toString()?.trim() ?: ""
        val htmlText = clipItem?.htmlText?.trim() ?: ""
        val combinedText = when {
            plainText.isBlank() && htmlText.isBlank() -> ""
            htmlText.isNotBlank() && (
                TelegramProxyHelper.isTelegramProxyLink(htmlText) ||
                htmlText.contains("vless://", ignoreCase = true) ||
                htmlText.contains("vmess://", ignoreCase = true) ||
                htmlText.contains("trojan://", ignoreCase = true) ||
                htmlText.contains("ss://", ignoreCase = true) ||
                htmlText.contains("socks5://", ignoreCase = true) ||
                htmlText.contains("hysteria2://", ignoreCase = true) ||
                htmlText.contains("hy2://", ignoreCase = true) ||
                htmlText.contains("tuic://", ignoreCase = true) ||
                htmlText.contains("ssh://", ignoreCase = true)
            ) -> "$plainText\n$htmlText"
            else -> plainText
        }
        if (combinedText.isBlank()) {
            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            return
        }
        if (!TelegramProxyHelper.isTelegramProxyLink(combinedText) &&
            (plainText.startsWith("http://", ignoreCase = true) || plainText.startsWith("https://", ignoreCase = true)) &&
            !plainText.contains("\n") &&
            !plainText.contains(" ")
        ) {
            showSubDialog = true
            Toast.makeText(context, "Subscription URL detected", Toast.LENGTH_SHORT).show()
            return
        }
        val activeFolder = if (currentTab == NavTab.SERVERS && customCategories.contains(protocolFilter)) protocolFilter else null
        if (activeFolder != null) {
            dispatchFolderAwareImport { onlyCurr -> importText(combinedText, "", activeFolder, onlyCurr) }
        } else {
            importText(combinedText)
        }
    }

    fun addSubscription(name: String, url: String, targetFolder: String? = null, onlyCurrentFolder: Boolean = false) {
        if (url.isBlank()) return
        if (TelegramProxyHelper.isTelegramProxyLink(url)) {
            importText(url)
            return
        }
        isUpdatingSubs = true
        val sub = SubscriptionItem(
            name = name.ifBlank { "Subscription ${subscriptions.size + 1}" },
            url = url.trim()
        )
        scope.launch(Dispatchers.IO) {
            try {
                val fetched = applyFolderMembership(
                    SubscriptionFetcher.fetchConfigs(sub.url, sub.id),
                    targetFolder,
                    onlyCurrentFolder
                )
                withContext(Dispatchers.Main) {
                    if (fetched.isEmpty()) {
                        Toast.makeText(context, "No configs found in subscription", Toast.LENGTH_SHORT).show()
                    } else {
                        val updatedSubs = subscriptions + sub
                        val updatedConfigs = configs + fetched
                        subscriptions = updatedSubs
                        configs = updatedConfigs
                        repo.saveSubscriptions(updatedSubs)
                        repo.saveConfigs(updatedConfigs)
                        if (selectedId == null) {
                            selectedId = fetched.first().id
                            repo.setSelectedId(selectedId)
                        }
                        Toast.makeText(context, "Added ${fetched.size} server(s)", Toast.LENGTH_SHORT).show()
                    }
                    isUpdatingSubs = false
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Failed: ${e.message}", Toast.LENGTH_LONG).show()
                    isUpdatingSubs = false
                }
            }
        }
    }

    fun updateAllSubscriptions() {
        if (subscriptions.isEmpty() || isUpdatingSubs) return
        isUpdatingSubs = true
        scope.launch(Dispatchers.IO) {
            var currentConfigs = configs
            var totalUpdated = 0
            val updatedSubs = subscriptions.map { sub ->
                try {
                    val fetched = SubscriptionFetcher.fetchConfigs(sub.url, sub.id)
                    if (fetched.isNotEmpty()) {
                        currentConfigs = currentConfigs.filterNot { it.subscriptionId == sub.id } + fetched
                        totalUpdated += fetched.size
                        sub.copy(lastUpdatedMs = System.currentTimeMillis())
                    } else sub
                } catch (_: Exception) {
                    sub
                }
            }
            withContext(Dispatchers.Main) {
                subscriptions = updatedSubs
                configs = currentConfigs
                repo.saveSubscriptions(updatedSubs)
                repo.saveConfigs(currentConfigs)
                if (selectedId != null && currentConfigs.none { it.id == selectedId }) {
                    selectedId = currentConfigs.firstOrNull()?.id
                    repo.setSelectedId(selectedId)
                }
                Toast.makeText(context, "Updated $totalUpdated server(s)", Toast.LENGTH_SHORT).show()
                isUpdatingSubs = false
            }
        }
    }

    fun testSinglePing(target: V2RayConfig) {
        if (testingIds.contains(target.id)) return
        testingIds = testingIds + target.id
        scope.launch(Dispatchers.IO) {
            val delayMs = withTimeoutOrNull(8500L) {
                try {
                    if (TelegramProxyHelper.isTelegramCapable(target)) {
                        TelegramProxyHelper.measurePing(target)
                    } else if (WireGuardManager.isWireGuardProtocol(target.protocol)) {
                        WireGuardManager.measurePing(target)
                    } else if (target.protocol.equals("OPENVPN", ignoreCase = true)) {
                        OpenVpnManager.measurePing(target.xrayJson, target.address, target.port, target.transport)
                    } else if (engineMode == EngineMode.SINGBOX || SingBoxConfigBuilder.isSingBoxNativeProtocol(target.protocol)) {
                        SingBoxManager.measurePing(context, target)
                    } else {
                        XrayCoreManager.measurePing(context, target.xrayJson)
                    }
                } catch (_: Exception) {
                    -1L
                }
            } ?: -1L
            withContext(Dispatchers.Main) {
                val updated = configs.map { if (it.id == target.id) it.copy(latencyMs = delayMs) else it }
                configs = updated
                repo.saveConfigs(updated)
                testingIds = testingIds - target.id
            }
        }
    }

    fun cancelPingAll() {
        pingAllJob?.cancel()
        pingAllJob = null
        isTestingPing = false
        testingIds = emptySet()
    }

    fun testAllPings(targetProtocol: String = "ALL") {
        val snapshot = when (targetProtocol) {
            "ALL" -> configs.filter { it.inAll }
            "FAVORITES" -> configs.filter { it.isFavorite }
            else -> if (customCategories.contains(targetProtocol)) {
                configs.filter { it.categories.contains(targetProtocol) }
            } else {
                configs.filter { it.inAll && it.protocol == targetProtocol }
            }
        }
        if (snapshot.isEmpty()) return
        if (isTestingPing) {
            cancelPingAll()
            return
        }
        isTestingPing = true
        testingIds = snapshot.map { it.id }.toSet()
        pingCompleted = 0
        pingTotal = snapshot.size

        val needsXrayCore = snapshot.any { cfg ->
            !TelegramProxyHelper.isTelegramCapable(cfg) &&
                !WireGuardManager.isWireGuardProtocol(cfg.protocol) &&
                !cfg.protocol.equals("OPENVPN", ignoreCase = true) &&
                !(engineMode == EngineMode.SINGBOX || SingBoxConfigBuilder.isSingBoxNativeProtocol(cfg.protocol))
        }

        pingAllJob = scope.launch(Dispatchers.IO) {
            if (needsXrayCore) {
                runCatching { XrayCoreManager.ensureGeoAssets(context) }
            }
            val sem = Semaphore(4)
            val resultMap = java.util.concurrent.ConcurrentHashMap<String, Long>()
            val doneIds = java.util.Collections.synchronizedSet(HashSet<String>())
            val dirty = java.util.concurrent.atomic.AtomicBoolean(false)

            val uiFlushJob = launch(Dispatchers.Main) {
                while (true) {
                    delay(180)
                    if (dirty.getAndSet(false)) {
                        val snapResults = HashMap(resultMap)
                        val snapDone = synchronized(doneIds) { HashSet(doneIds) }
                        configs = configs.map { cfg ->
                            val r = snapResults[cfg.id]
                            if (r != null) cfg.copy(latencyMs = r) else cfg
                        }
                        testingIds = testingIds - snapDone
                        pingCompleted = snapDone.size
                    }
                }
            }

            try {
                coroutineScope {
                    snapshot.map { cfg ->
                        async {
                            sem.withPermit {
                                val delayMs = withTimeoutOrNull(8000L) {
                                    try {
                                        if (TelegramProxyHelper.isTelegramCapable(cfg)) {
                                            TelegramProxyHelper.measurePing(cfg)
                                        } else if (WireGuardManager.isWireGuardProtocol(cfg.protocol)) {
                                            WireGuardManager.measurePing(cfg)
                                        } else if (cfg.protocol.equals("OPENVPN", ignoreCase = true)) {
                                            OpenVpnManager.measurePing(cfg.xrayJson, cfg.address, cfg.port, cfg.transport)
                                        } else if (engineMode == EngineMode.SINGBOX || SingBoxConfigBuilder.isSingBoxNativeProtocol(cfg.protocol)) {
                                            SingBoxManager.measurePing(context, cfg)
                                        } else {
                                            XrayCoreManager.measurePing(context, cfg.xrayJson)
                                        }
                                    } catch (_: Exception) {
                                        -1L
                                    }
                                } ?: -1L
                                resultMap[cfg.id] = delayMs
                                synchronized(doneIds) { doneIds.add(cfg.id) }
                                dirty.set(true)
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                uiFlushJob.cancel()
                withContext(Dispatchers.Main) {
                    val finalResults = HashMap(resultMap)
                    if (finalResults.isNotEmpty()) {
                        configs = configs.map { cfg ->
                            val r = finalResults[cfg.id]
                            if (r != null) cfg.copy(latencyMs = r) else cfg
                        }
                    }
                    repo.saveConfigs(configs)
                    isTestingPing = false
                    testingIds = emptySet()
                    pingAllJob = null
                }
            }
        }
    }

    fun deleteWithUndo(target: V2RayConfig) {
        val previous = configs
        val prevSelected = selectedId
        val updated = configs.filterNot { it.id == target.id }
        configs = updated
        repo.saveConfigs(updated)
        repo.removeOpenVpnCreds(listOf(target.id))
        multiSelectIds = multiSelectIds - target.id
        if (selectedId == target.id) {
            selectedId = updated.firstOrNull()?.id
            repo.setSelectedId(selectedId)
        }
        scope.launch {
            val res = snackbarHostState.showSnackbar(
                message = "Deleted ${target.remark}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed) {
                configs = previous
                selectedId = prevSelected
                repo.saveConfigs(previous)
                repo.setSelectedId(prevSelected)
            }
        }
    }

    fun bulkDeleteConfigs(targetIds: Set<String>) {
        if (targetIds.isEmpty()) return
        val actualIds = configs.asSequence().map { it.id }.filter { targetIds.contains(it) }.toSet()
        if (actualIds.isEmpty()) return
        val updated = configs.filterNot { actualIds.contains(it.id) }
        configs = updated
        repo.saveConfigs(updated)
        repo.removeOpenVpnCreds(actualIds)
        multiSelectIds = multiSelectIds - actualIds
        if (multiSelectIds.isEmpty()) {
            isMultiSelectMode = false
        }
        if (selectedId != null && actualIds.contains(selectedId)) {
            selectedId = updated.firstOrNull()?.id
            repo.setSelectedId(selectedId)
        }
        Toast.makeText(context, "Deleted ${actualIds.size} config(s)", Toast.LENGTH_SHORT).show()
    }

    fun runLeakTest() {
        if (isRunningLeakTest) return
        isRunningLeakTest = true
        scope.launch(Dispatchers.IO) {
            val report = PrivacyLeakTester.runFullLeakTest(vpnState == VpnState.CONNECTED, useLocalProxy = !(isWgActive || isOvpnActive))
            withContext(Dispatchers.Main) {
                leakReport = report
                isRunningLeakTest = false
            }
        }
    }

    // Unified 4-tier Back Navigation handler (supports hardware Back & Android Back Gesture)
    val handleUnifiedBack: () -> Unit = {
        when {
            // Priority 1: Dismiss open in-screen modes / expandable panels
            currentTab == NavTab.SERVERS && isMultiSelectMode -> {
                isMultiSelectMode = false
                multiSelectIds = emptySet()
            }
            currentTab == NavTab.SETTINGS && activeSettingsSubScreen == null && engineMenuExpanded -> {
                engineMenuExpanded = false
            }
            // Priority 2: Pop active internal subscreen back to its parent
            editingConfig != null -> {
                editingConfig = null
            }
            currentTab == NavTab.SETTINGS && activeSettingsSubScreen != null -> {
                activeSettingsSubScreen = null
            }
            currentTab == NavTab.MONITOR && activeMonitorSection != MonitorSection.DASHBOARD -> {
                activeMonitorSection = MonitorSection.DASHBOARD
            }
            // Priority 3: Return from any non-Home tab to Home
            currentTab != NavTab.HOME -> {
                currentTab = NavTab.HOME
            }
            // Priority 4: Double-back within 2s on Home to exit UI (keeps VPN service alive)
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressTimeMs < 2000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressTimeMs = now
                    Toast.makeText(context, "Press back again to exit", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    BackHandler(enabled = true) {
        handleUnifiedBack()
    }

    if (editingConfig != null) {
        val target = editingConfig!!
        ConfigEditorScreen(
            config = target,
            onSave = { updatedCfg ->
                val updatedList = configs.map { if (it.id == updatedCfg.id) updatedCfg else it }
                configs = updatedList
                repo.saveConfigs(updatedList)
                editingConfig = null
                Toast.makeText(context, "Saved changes", Toast.LENGTH_SHORT).show()
                if (selectedId == updatedCfg.id && (vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING)) {
                    startSelectedEngine(updatedCfg)
                }
            },
            onBack = { handleUnifiedBack() }
        )
        return
    }

    if (showLeakDetailsScreen) {
        PrivacyDetailsScreen(
            report = leakReport,
            isRunning = isRunningLeakTest,
            onRunTest = { runLeakTest() },
            onBack = { showLeakDetailsScreen = false }
        )
        return
    }

    val activeConfig = configs.find { it.id == selectedId }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            val visibleFilteredIds = remember(configs, searchQuery, protocolFilter, customCategories) {
                configs.asSequence()
                    .filter { cfg ->
                        val catMatch = when (protocolFilter) {
                            "ALL" -> cfg.inAll
                            "FAVORITES" -> cfg.isFavorite
                            else -> if (customCategories.contains(protocolFilter)) cfg.categories.contains(protocolFilter) else (cfg.inAll && cfg.protocol == protocolFilter)
                        }
                        catMatch &&
                            (searchQuery.isBlank() ||
                                cfg.remark.contains(searchQuery, ignoreCase = true) ||
                                cfg.address.contains(searchQuery, ignoreCase = true) ||
                                cfg.port.toString().contains(searchQuery) ||
                                cfg.protocol.contains(searchQuery, ignoreCase = true))
                    }
                    .map { it.id }
                    .toSet()
            }
            val categoryNonResponsiveIds = remember(configs, protocolFilter, customCategories) {
                configs.asSequence()
                    .filter { cfg ->
                        val catMatch = when (protocolFilter) {
                            "ALL" -> cfg.inAll
                            "FAVORITES" -> cfg.isFavorite
                            else -> if (customCategories.contains(protocolFilter)) cfg.categories.contains(protocolFilter) else (cfg.inAll && cfg.protocol == protocolFilter)
                        }
                        catMatch && cfg.latencyMs != null && cfg.latencyMs < 0
                    }
                    .map { it.id }
                    .toSet()
            }

            if (currentTab == NavTab.SERVERS && isMultiSelectMode && configs.isNotEmpty()) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = {
                            isMultiSelectMode = false
                            multiSelectIds = emptySet()
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Exit Multi-Select")
                        }
                    },
                    title = {
                        Text(
                            text = "${multiSelectIds.size} selected",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    actions = {
                        val allVisibleSelected = visibleFilteredIds.isNotEmpty() && visibleFilteredIds.all { multiSelectIds.contains(it) }
                        IconButton(onClick = {
                            multiSelectIds = if (allVisibleSelected) {
                                multiSelectIds - visibleFilteredIds
                            } else {
                                multiSelectIds + visibleFilteredIds
                            }
                        }) {
                            Icon(
                                Icons.Rounded.SelectAll,
                                contentDescription = "Select All",
                                tint = if (allVisibleSelected) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                        if (customCategories.contains(protocolFilter)) {
                            IconButton(
                                enabled = multiSelectIds.isNotEmpty(),
                                onClick = {
                                    var promoted = 0
                                    val updated = configs.map { cfg ->
                                        if (multiSelectIds.contains(cfg.id) && !cfg.inAll) {
                                            promoted++
                                            cfg.copy(inAll = true)
                                        } else cfg
                                    }
                                    configs = updated
                                    repo.saveConfigs(updated)
                                    Toast.makeText(
                                        context,
                                        if (promoted > 0) "Added $promoted config(s) to All" else "Selected configs are already in All",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.LibraryAdd,
                                    contentDescription = "Add to All",
                                    tint = if (multiSelectIds.isNotEmpty()) MaterialTheme.colorScheme.primary else LocalContentColor.current.copy(alpha = 0.38f)
                                )
                            }
                        }
                        val selectedInFolder = configs.filter { multiSelectIds.contains(it.id) }
                        val allSelectedPinned = selectedInFolder.isNotEmpty() && selectedInFolder.all { it.pinnedByFolder.containsKey(protocolFilter) }
                        IconButton(
                            enabled = multiSelectIds.isNotEmpty(),
                            onClick = {
                                val nowBase = System.currentTimeMillis()
                                var offset = 0L
                                val updated = configs.map { cfg ->
                                    if (multiSelectIds.contains(cfg.id)) {
                                        val nextMap = cfg.pinnedByFolder.toMutableMap()
                                        if (allSelectedPinned) {
                                            nextMap.remove(protocolFilter)
                                        } else {
                                            nextMap[protocolFilter] = nowBase + offset
                                            offset += 1L
                                        }
                                        cfg.copy(pinnedByFolder = nextMap)
                                    } else cfg
                                }
                                configs = updated
                                repo.saveConfigs(updated)
                                Toast.makeText(
                                    context,
                                    if (allSelectedPinned) "Unpinned ${multiSelectIds.size} config(s)" else "Pinned ${multiSelectIds.size} config(s)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        ) {
                            Icon(
                                Icons.Rounded.PushPin,
                                contentDescription = if (allSelectedPinned) "Unpin Selected" else "Pin Selected",
                                tint = if (allSelectedPinned) MaterialTheme.colorScheme.primary else LocalContentColor.current
                            )
                        }
                        IconButton(
                            enabled = multiSelectIds.isNotEmpty(),
                            onClick = {
                                val updated = configs.map { cfg ->
                                    if (multiSelectIds.contains(cfg.id)) cfg.copy(isFavorite = true) else cfg
                                }
                                configs = updated
                                repo.saveConfigs(updated)
                                Toast.makeText(context, "Added ${multiSelectIds.size} config(s) to Favorites", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(
                                Icons.Rounded.Star,
                                contentDescription = "Add to Favorites",
                                tint = if (multiSelectIds.isNotEmpty()) Color(0xFFF59E0B) else LocalContentColor.current.copy(alpha = 0.38f)
                            )
                        }
                        IconButton(
                            enabled = multiSelectIds.isNotEmpty(),
                            onClick = {
                                categoryAssignTargets = multiSelectIds
                                showAssignCategoryDialog = true
                            }
                        ) {
                            Icon(
                                Icons.Rounded.DriveFileMove,
                                contentDescription = "Assign Category"
                            )
                        }
                        IconButton(
                            enabled = multiSelectIds.isNotEmpty(),
                            onClick = {
                                val exactIds = configs.asSequence().map { it.id }.filter { multiSelectIds.contains(it) }.toSet()
                                if (exactIds.isNotEmpty()) {
                                    pendingDeleteIds = exactIds
                                    pendingDeleteLabel = "selected"
                                    showDeleteConfirmDialog = true
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete Selected",
                                tint = if (multiSelectIds.isNotEmpty()) Color(0xFFEF4444) else LocalContentColor.current.copy(alpha = 0.38f)
                            )
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                painter = painterResource(id = R.drawable.nuvix_logo),
                                contentDescription = "Nuvix VPN",
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Nuvix VPN",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    actions = {
                        if (currentTab == NavTab.SERVERS && configs.isNotEmpty()) {
                            IconButton(
                                modifier = Modifier.size(40.dp),
                                onClick = {
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) searchQuery = ""
                                }
                            ) {
                                Icon(
                                    Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    modifier = Modifier.size(22.dp),
                                    tint = if (showSearchBar) MaterialTheme.colorScheme.primary else LocalContentColor.current
                                )
                            }
                            IconButton(
                                modifier = Modifier.size(40.dp),
                                onClick = { testAllPings(protocolFilter) }
                            ) {
                                Icon(
                                    Icons.Rounded.Bolt,
                                    contentDescription = "Ping All",
                                    modifier = Modifier.size(22.dp),
                                    tint = if (isTestingPing) MaterialTheme.colorScheme.primary else LocalContentColor.current
                                )
                            }
                            Box {
                                IconButton(
                                    modifier = Modifier.size(40.dp),
                                    onClick = { sortMenuExpanded = true }
                                ) {
                                    Icon(
                                        Icons.Rounded.Sort,
                                        contentDescription = "Sort",
                                        modifier = Modifier.size(22.dp),
                                        tint = if (sortMode != "DEFAULT") MaterialTheme.colorScheme.primary else LocalContentColor.current
                                    )
                                }
                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    listOf(
                                        "DEFAULT" to "Default",
                                        "PING_ASC" to "Lowest Ping",
                                        "PING_DESC" to "Highest Ping",
                                        "NAME" to "Name (A-Z)",
                                        "PROTOCOL" to "Protocol"
                                    ).forEach { (key, title) ->
                                        DropdownMenuItem(
                                            text = { Text(title, fontWeight = if (sortMode == key) FontWeight.Bold else FontWeight.Normal) },
                                            trailingIcon = if (sortMode == key) {
                                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            onClick = {
                                                sortMenuExpanded = false
                                                sortMode = key
                                            }
                                        )
                                    }
                                }
                            }
                            Box {
                                IconButton(
                                    modifier = Modifier.size(40.dp),
                                    onClick = { deleteMenuExpanded = true }
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete",
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                DropdownMenu(
                                    expanded = deleteMenuExpanded,
                                    onDismissRequest = { deleteMenuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            val suffix = if (multiSelectIds.isNotEmpty()) " (${multiSelectIds.size})" else ""
                                            Text("Delete Selected$suffix")
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            deleteMenuExpanded = false
                                            if (multiSelectIds.isEmpty()) {
                                                isMultiSelectMode = true
                                                Toast.makeText(context, "Select configs to delete", Toast.LENGTH_SHORT).show()
                                            } else {
                                                val exactIds = configs.asSequence().map { it.id }.filter { multiSelectIds.contains(it) }.toSet()
                                                if (exactIds.isNotEmpty()) {
                                                    pendingDeleteIds = exactIds
                                                    pendingDeleteLabel = "selected"
                                                    showDeleteConfirmDialog = true
                                                }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete Non-Responsive (${categoryNonResponsiveIds.size})") },
                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            deleteMenuExpanded = false
                                            if (categoryNonResponsiveIds.isEmpty()) {
                                                Toast.makeText(context, "No non-responsive configs in this category", Toast.LENGTH_SHORT).show()
                                            } else {
                                                pendingDeleteIds = categoryNonResponsiveIds
                                                pendingDeleteLabel = "non-responsive"
                                                showDeleteConfirmDialog = true
                                            }
                                        }
                                    )
                                }
                            }
                            IconButton(
                                modifier = Modifier.size(40.dp),
                                onClick = { showAddSheet = true }
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "Add",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                NavTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (currentTab) {
                NavTab.HOME -> DashboardScreen(
                    vpnState = vpnState,
                    engineMode = engineMode,
                    onOpenOvpnLog = { showOvpnLogDialog = true },
                    onOpenWgLog = { showWgLogDialog = true },
                    onOpenSingBoxLog = { showSingBoxLogDialog = true },
                    statusMsg = statusMsg,
                    activeConfig = activeConfig,
                    exitLocation = exitLocation,
                    stats = trafficStats,
                    elapsedSeconds = elapsedSeconds,
                    lastConnectedAtMs = lastConnectedTimeMs,
                    sessionTotalRxBytes = sessionTotalRxBytes,
                    sessionTotalTxBytes = sessionTotalTxBytes,
                    jitterMs = qualitySnap.jitterMs,
                    packetLossPct = qualitySnap.packetLossPct,
                    qualityPath = qualitySnap.pathLabel,
                    liveLatencyMs = liveLatencyMs,
                    connectionQuality = connectionQuality,
                    isTestingPing = activeConfig?.let { testingIds.contains(it.id) } == true,
                    onToggleConnect = { toggleConnection() },
                    onSelectServerClick = { currentTab = NavTab.SERVERS },
                    onPingClick = { activeConfig?.let { testSinglePing(it) } }
                )
                NavTab.SERVERS -> ServersScreen(
                    configs = configs,
                    subscriptions = subscriptions,
                    selectedId = selectedId,
                    vpnState = vpnState,
                    searchQuery = searchQuery,
                    showSearchBar = showSearchBar,
                    protocolFilter = protocolFilter,
                    customCategories = customCategories,
                    sortMode = sortMode,
                    isMultiSelectMode = isMultiSelectMode,
                    multiSelectIds = multiSelectIds,
                    isTestingPing = isTestingPing,
                    testingIds = testingIds,
                    pingCompleted = pingCompleted,
                    pingTotal = pingTotal,
                    onSearchChange = { searchQuery = it },
                    onProtocolFilterChange = { protocolFilter = it },
                    onCreateCategoryClick = {
                        newCategoryName = ""
                        showCreateCategoryDialog = true
                    },
                    onDeleteCategoryClick = { cat -> categoryToDelete = cat },
                    onRenameCategoryClick = { cat ->
                        categoryToRename = cat
                        renameCategoryInput = cat
                    },
                    onTogglePin = { cfg ->
                        val nextMap = cfg.pinnedByFolder.toMutableMap()
                        val wasPinned = nextMap.containsKey(protocolFilter)
                        if (wasPinned) {
                            nextMap.remove(protocolFilter)
                        } else {
                            nextMap[protocolFilter] = System.currentTimeMillis()
                        }
                        val updated = configs.map {
                            if (it.id == cfg.id) it.copy(pinnedByFolder = nextMap) else it
                        }
                        configs = updated
                        repo.saveConfigs(updated)
                    },
                    onShareQr = { cfg -> qrShareConfig = cfg },
                    onToggleFavorite = { cfg ->
                        val updated = configs.map {
                            if (it.id == cfg.id) it.copy(isFavorite = !it.isFavorite) else it
                        }
                        configs = updated
                        repo.saveConfigs(updated)
                    },
                    onAssignCategory = { cfg ->
                        categoryAssignTargets = setOf(cfg.id)
                        showAssignCategoryDialog = true
                    },
                    onToggleMultiSelect = { cfg ->
                        if (!isMultiSelectMode) isMultiSelectMode = true
                        multiSelectIds = if (multiSelectIds.contains(cfg.id)) {
                            multiSelectIds - cfg.id
                        } else {
                            multiSelectIds + cfg.id
                        }
                    },
                    onCancelPingAll = { cancelPingAll() },
                    onSelect = {
                        if (selectedId != it.id) {
                            ovpnAuthTarget = null
                            ovpnAuthError = null
                            ovpnAuthUser = ""
                            ovpnAuthPass = ""
                            OpenVpnManager.clearAuthRequired()
                            WireGuardManager.clearError()
                            OpenVpnManager.clearError()
                            V2RayVpnService.clearError()
                        }
                        selectedId = it.id
                        repo.setSelectedId(it.id)
                    },
                    onTestSingle = { testSinglePing(it) },
                    onEdit = { editingConfig = it },
                    onCopy = { cfg ->
                        val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cb.setPrimaryClip(android.content.ClipData.newPlainText("Nuvix Config", cfg.rawUri))
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    },
                    onShare = { cfg ->
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, cfg.rawUri)
                        }
                        context.startActivity(Intent.createChooser(share, "Share Config"))
                    },
                    onDelete = { deleteWithUndo(it) },
                    onOpenSubs = { showSubDialog = true },
                    onImportClipboard = { importFromClipboard() },
                    onImportFile = { filePickerLauncher.launch(arrayOf("*/*")) },
                    onScanQr = {
                        val opts = ScanOptions().apply {
                            setCaptureActivity(PortraitCaptureActivity::class.java)
                            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                            setPrompt("Scan VPN Config QR Code")
                            setBeepEnabled(false)
                            setOrientationLocked(true)
                        }
                        qrScanLauncher.launch(opts)
                    },
                    onCreateWg = { showCreateWgDialog = true },
                    onOpenAdd = { showAddDialog = true }
                )
                NavTab.STATS -> NetworkIntelligenceScreen(
                    vpnState = vpnState,
                    useLocalProxy = !(isWgActive || isOvpnActive),
                    configs = configs,
                    activeConfig = activeConfig,
                    customCategories = customCategories
                )
                NavTab.MONITOR -> MonitorRootScreen(
                    activeSection = activeMonitorSection,
                    onSectionChange = { activeMonitorSection = it },
                    onBack = { handleUnifiedBack() },
                    vpnConnected = vpnState == VpnState.CONNECTED,
                    activeEngineName = monitorActiveEngineLabel
                )
                NavTab.SETTINGS -> {
                    LaunchedEffect(Unit) {
                        DnsSettingsManager.init(context)
                        AntiDpiManager.init(context)
                        SmartBalancerManager.init(context)
                        SplitTunnelingManager.init(context)
                        SmartAppConnectManager.init(context)
                    }
                    val dnsState by DnsSettingsManager.settings.collectAsState()
                    val antiDpiState by AntiDpiManager.settings.collectAsState()
                    val balancerState by SmartBalancerManager.settings.collectAsState()
                    val splitState by SplitTunnelingManager.settings.collectAsState()
                    val smartState by SmartAppConnectManager.settings.collectAsState()
                    val isAnyVpnConnected = vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING
                    val reconnectActiveVpn: () -> Unit = {
                        val activeCfg = configs.find { it.id == selectedId }
                        if (activeCfg != null) {
                            scope.launch {
                                stopOtherEnginesExcept(null)
                                kotlinx.coroutines.delay(450)
                                startSelectedEngine(activeCfg)
                            }
                        }
                    }

                    when (activeSettingsSubScreen) {
                        "dns" -> DnsSettingsScreen(
                            engineMode = engineMode,
                            isVpnConnected = isAnyVpnConnected,
                            onBack = { handleUnifiedBack() },
                            onApplyReconnect = reconnectActiveVpn
                        )
                        "split" -> SplitTunnelingScreen(
                            engineMode = engineMode,
                            isVpnConnected = isAnyVpnConnected,
                            onBack = { handleUnifiedBack() },
                            onApplyReconnect = reconnectActiveVpn
                        )
                        "clean_ip" -> {
                            val activeCfg = configs.find { it.id == selectedId }
                            CleanIpScannerScreen(
                                selectedServerName = activeCfg?.remark,
                                onApplyToSelected = { cleanIp ->
                                    if (activeCfg != null) {
                                        val updated = CleanIpScanner.applyCleanIpToConfig(activeCfg, cleanIp)
                                        configs = configs.map { if (it.id == activeCfg.id) updated else it }
                                        repo.saveConfigs(configs)
                                        Toast.makeText(context, "Updated ${activeCfg.remark} → $cleanIp", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onApplyToAllCdn = { cleanIp ->
                                    var updatedCount = 0
                                    configs = configs.map { cfg ->
                                        if (CleanIpScanner.isCdnCapable(cfg)) {
                                            updatedCount++
                                            CleanIpScanner.applyCleanIpToConfig(cfg, cleanIp)
                                        } else cfg
                                    }
                                    repo.saveConfigs(configs)
                                    Toast.makeText(context, "Updated $updatedCount CDN configs → $cleanIp", Toast.LENGTH_LONG).show()
                                },
                                onBack = { handleUnifiedBack() }
                            )
                        }
                        "smart_connect" -> {
                            val activeCfg = configs.find { it.id == selectedId }
                            SmartAppConnectScreen(
                                activeConfigName = activeCfg?.remark,
                                activeConfigProtocol = activeCfg?.let { EngineRouter.protocolDisplayName(it) },
                                onBack = { handleUnifiedBack() }
                            )
                        }
                        else -> SettingsScreen(
                            engineMode = engineMode,
                            onEngineModeChange = {
                                engineMode = it
                                repo.setEngineMode(it)
                            },
                            engineMenuExpanded = engineMenuExpanded,
                            onEngineMenuExpandedChange = { engineMenuExpanded = it },
                            antiDpiSettings = antiDpiState,
                            smartBalancerSettings = balancerState,
                            onSmartBalancerChange = { SmartBalancerManager.saveSettings(context, it) },
                            onOpenCleanIpScanner = {
                                engineMenuExpanded = false
                                activeSettingsSubScreen = "clean_ip"
                            },
                            onAntiDpiChange = { AntiDpiManager.saveSettings(context, it) },
                            dnsSummary = DnsSettingsManager.summaryLabel(dnsState),
                            onOpenDnsSettings = {
                                engineMenuExpanded = false
                                activeSettingsSubScreen = "dns"
                            },
                            splitSummary = SplitTunnelingManager.summaryLabel(splitState),
                            onOpenSplitTunneling = {
                                engineMenuExpanded = false
                                activeSettingsSubScreen = "split"
                            },
                            smartConnectSummary = SmartAppConnectManager.summaryLabel(smartState),
                            onOpenSmartAppConnect = {
                                engineMenuExpanded = false
                                activeSettingsSubScreen = "smart_connect"
                            },
                            onOpenMonitorSettings = {
                                engineMenuExpanded = false
                                activeMonitorSection = MonitorSection.SETTINGS
                                currentTab = NavTab.MONITOR
                            },
                            themeMode = themeMode,
                            onThemeModeChange = onThemeModeChange,
                            dynamicColor = dynamicColor,
                            onDynamicColorChange = onDynamicColorChange,
                            accentPreset = accentPreset,
                            onAccentChange = onAccentChange,
                            onOpenSubs = { showSubDialog = true }
                        )
                    }
                }
            }
        }
    }

    ovpnAuthTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { ovpnAuthTarget = null },
            title = { Text("OpenVPN Credentials", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        ovpnAuthError ?: "Enter username and password for ${target.remark}",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = ovpnAuthUser,
                        onValueChange = { ovpnAuthUser = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ovpnAuthPass,
                        onValueChange = { ovpnAuthPass = it },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    repo.saveOpenVpnCreds(target.id, ovpnAuthUser.trim(), ovpnAuthPass)
                    ovpnAuthTarget = null
                    startSelectedEngine(target, ovpnAuthUser.trim(), ovpnAuthPass)
                }) {
                    Text("Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { ovpnAuthTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showWgLogDialog) {
        val wgLogs by WireGuardManager.logs.collectAsState()
        AlertDialog(
            onDismissRequest = { showWgLogDialog = false },
            title = { Text("WireGuard / AWG Log", fontWeight = FontWeight.Bold) },
            text = {
                Box(modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        text = if (wgLogs.isEmpty()) "No WireGuard/AWG logs yet." else wgLogs.joinToString("\n"),
                        fontSize = 11.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showWgLogDialog = false }) { Text("Close") }
            },
            dismissButton = {
                TextButton(onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(android.content.ClipData.newPlainText("WG/AWG Log", wgLogs.joinToString("\n")))
                    Toast.makeText(context, "Log copied", Toast.LENGTH_SHORT).show()
                }) { Text("Copy") }
            }
        )
    }

    if (showSingBoxLogDialog) {
        val sbLogs by SingBoxManager.logs.collectAsState()
        AlertDialog(
            onDismissRequest = { showSingBoxLogDialog = false },
            title = { Text("sing-box Log", fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = if (sbLogs.isEmpty()) "No sing-box logs yet." else sbLogs.joinToString("\n"),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showSingBoxLogDialog = false }) { Text("Close") }
            }
        )
    }

    if (showOvpnLogDialog) {
        val ovpnLogs by OpenVpnManager.logsFlow.collectAsState()
        val logText = if (ovpnLogs.isEmpty()) "No OpenVPN logs yet." else ovpnLogs.joinToString("\n")
        AlertDialog(
            onDismissRequest = { showOvpnLogDialog = false },
            title = { Text("OpenVPN Live Log", fontWeight = FontWeight.Bold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 360.dp)
                        .verticalScroll(rememberScrollState())
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .padding(12.dp)
                ) {
                    Text(logText, fontSize = 11.sp, lineHeight = 16.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = {
                TextButton(onClick = { showOvpnLogDialog = false }) { Text("Close") }
            },
            dismissButton = {
                TextButton(onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(android.content.ClipData.newPlainText("OpenVPN Log", logText))
                    Toast.makeText(context, "OpenVPN log copied", Toast.LENGTH_SHORT).show()
                }) { Text("Copy") }
            }
        )
    }

    npvPasswordBytes?.let { lockedBytes ->
        AlertDialog(
            onDismissRequest = { npvPasswordBytes = null },
            title = { Text("Unlock NPV File", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter the password for $npvPasswordFileName",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = npvPasswordInput,
                        onValueChange = {
                            npvPasswordInput = it
                            npvPasswordError = null
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    npvPasswordError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when (val res = NpvContainerParser.unlockWithPassword(context, lockedBytes, npvPasswordInput, npvPasswordFileName)) {
                        is NpvInspectResult.Open -> {
                            val updated = configs + res.configs
                            configs = updated
                            repo.saveConfigs(updated)
                            if (selectedId == null) {
                                selectedId = res.configs.first().id
                                repo.setSelectedId(selectedId)
                            }
                            npvPasswordBytes = null
                            Toast.makeText(context, "Unlocked & imported ${res.configs.size} NPV server(s)", Toast.LENGTH_SHORT).show()
                        }
                        is NpvInspectResult.Error -> npvPasswordError = res.message
                        is NpvInspectResult.AppLocked -> npvPasswordError = res.reason
                        is NpvInspectResult.NeedsPassword -> npvPasswordError = "Password required"
                    }
                }) {
                    Text("Unlock & Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { npvPasswordBytes = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Add Server", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(4.dp))
                SheetOptionRow(Icons.Rounded.CloudDownload, "Add / Manage Subscriptions") {
                    showAddSheet = false
                    showSubDialog = true
                }
                SheetOptionRow(Icons.Rounded.ContentPaste, "Import from Clipboard") {
                    showAddSheet = false
                    importFromClipboard()
                }
                SheetOptionRow(Icons.Rounded.FileOpen, "Import from File (.txt, .conf, .json)") {
                    showAddSheet = false
                    filePickerLauncher.launch(arrayOf("*/*"))
                }
                SheetOptionRow(Icons.Rounded.QrCodeScanner, "Scan QR Code") {
                    showAddSheet = false
                    val opts = ScanOptions().apply {
                        setCaptureActivity(PortraitCaptureActivity::class.java)
                        setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        setPrompt("Scan VPN Config QR Code")
                        setBeepEnabled(false)
                        setOrientationLocked(true)
                    }
                    qrScanLauncher.launch(opts)
                }
                SheetOptionRow(Icons.Rounded.Add, "Paste Config Manually") {
                    showAddSheet = false
                    showAddDialog = true
                }
                SheetOptionRow(Icons.Rounded.Security, "Create WireGuard / AmneziaWG Tunnel") {
                    showAddSheet = false
                    showCreateWgDialog = true
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showFolderImportChoiceDialog && pendingFolderImportAction != null) {
        AlertDialog(
            onDismissRequest = {
                showFolderImportChoiceDialog = false
                pendingFolderImportAction = null
            },
            title = { Text("Add Configs", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Where should new configs be added?",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { folderImportOnlyCurrent = true }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = folderImportOnlyCurrent, onClick = { folderImportOnlyCurrent = true })
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text("Current Folder Only", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Only visible inside \"$protocolFilter\"", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { folderImportOnlyCurrent = false }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = !folderImportOnlyCurrent, onClick = { folderImportOnlyCurrent = false })
                        Spacer(Modifier.width(6.dp))
                        Column {
                            Text("All Folders", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Add to All, protocol tabs, and \"$protocolFilter\"", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val act = pendingFolderImportAction
                    val onlyCurr = folderImportOnlyCurrent
                    showFolderImportChoiceDialog = false
                    pendingFolderImportAction = null
                    act?.invoke(onlyCurr)
                }) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showFolderImportChoiceDialog = false
                    pendingFolderImportAction = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showCreateCategoryDialog) {
        val reservedNames = remember(configs) {
            (listOf("ALL", "FAVORITES") + configs.map { it.protocol.uppercase() }).toSet()
        }
        AlertDialog(
            onDismissRequest = { showCreateCategoryDialog = false },
            title = { Text("Create Category", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newCategoryName,
                    onValueChange = { newCategoryName = it },
                    label = { Text("Category Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = newCategoryName.trim()
                    when {
                        trimmed.isBlank() -> Toast.makeText(context, "Enter a category name", Toast.LENGTH_SHORT).show()
                        reservedNames.contains(trimmed.uppercase()) -> Toast.makeText(context, "Name is reserved", Toast.LENGTH_SHORT).show()
                        customCategories.any { it.equals(trimmed, ignoreCase = true) } -> Toast.makeText(context, "Category already exists", Toast.LENGTH_SHORT).show()
                        else -> {
                            val updatedCats = customCategories + trimmed
                            customCategories = updatedCats
                            repo.saveCustomCategories(updatedCats)
                            protocolFilter = trimmed
                            showCreateCategoryDialog = false
                        }
                    }
                }) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateCategoryDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (isImportingFiles) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Importing files...", fontWeight = FontWeight.Bold) },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    Text("Parsing and checking duplicates...")
                }
            },
            confirmButton = {}
        )
    }

    importSummaryDialog?.let { summary ->
        AlertDialog(
            onDismissRequest = { importSummaryDialog = null },
            title = { Text("Import Result", fontWeight = FontWeight.Bold) },
            text = { Text(summary, fontSize = 13.sp, lineHeight = 20.sp) },
            confirmButton = {
                Button(onClick = { importSummaryDialog = null }) { Text("OK") }
            }
        )
    }

    categoryToRename?.let { oldName ->
        AlertDialog(
            onDismissRequest = { categoryToRename = null },
            title = { Text("Rename Folder", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameCategoryInput,
                    onValueChange = { renameCategoryInput = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = renameCategoryInput.trim()
                    when {
                        trimmed.isBlank() -> Toast.makeText(context, "Folder name cannot be empty", Toast.LENGTH_SHORT).show()
                        trimmed == oldName -> categoryToRename = null
                        customCategories.any { it.equals(trimmed, ignoreCase = true) && it != oldName } ->
                            Toast.makeText(context, "A folder with this name already exists", Toast.LENGTH_SHORT).show()
                        else -> {
                            val updatedCats = customCategories.map { if (it == oldName) trimmed else it }
                            val updatedCfgs = configs.map { cfg ->
                                if (cfg.categories.contains(oldName)) {
                                    cfg.copy(categories = (cfg.categories - oldName) + trimmed)
                                } else cfg
                            }
                            customCategories = updatedCats
                            repo.saveCustomCategories(updatedCats)
                            configs = updatedCfgs
                            repo.saveConfigs(updatedCfgs)
                            if (protocolFilter == oldName) protocolFilter = trimmed
                            categoryToRename = null
                            Toast.makeText(context, "Renamed to \"$trimmed\"", Toast.LENGTH_SHORT).show()
                        }
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { categoryToRename = null }) { Text("Cancel") }
            }
        )
    }

    categoryToDelete?.let { cat ->
        val memberCount = configs.count { it.categories.contains(cat) }
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title = { Text("Delete Category", fontWeight = FontWeight.Bold) },
            text = {
                Text("Delete category \"$cat\"? $memberCount config(s) will remain safe in All and any other categories they belong to.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    onClick = {
                        val updatedCats = customCategories.filterNot { it == cat }
                        customCategories = updatedCats
                        repo.saveCustomCategories(updatedCats)
                        val updatedConfigs = configs.map { cfg ->
                            if (cfg.categories.contains(cat)) {
                                val nextCats = cfg.categories - cat
                                cfg.copy(categories = nextCats, inAll = cfg.inAll || nextCats.isEmpty())
                            } else cfg
                        }
                        configs = updatedConfigs
                        repo.saveConfigs(updatedConfigs)
                        if (protocolFilter == cat) protocolFilter = "ALL"
                        categoryToDelete = null
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { categoryToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showAssignCategoryDialog && categoryAssignTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showAssignCategoryDialog = false },
            title = { Text("Manage Categories", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (customCategories.isEmpty()) {
                        Text(
                            "No custom categories yet. Create one first.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    } else {
                        val targetConfigs = configs.filter { categoryAssignTargets.contains(it.id) }
                        customCategories.forEach { cat ->
                            val allInCat = targetConfigs.isNotEmpty() && targetConfigs.all { it.categories.contains(cat) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val updated = configs.map { cfg ->
                                            if (categoryAssignTargets.contains(cfg.id)) {
                                                val nextCats = if (allInCat) cfg.categories - cat else cfg.categories + cat
                                                cfg.copy(categories = nextCats)
                                            } else cfg
                                        }
                                        configs = updated
                                        repo.saveConfigs(updated)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = allInCat, onCheckedChange = null)
                                Spacer(Modifier.width(8.dp))
                                Text(cat, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = {
                        showAssignCategoryDialog = false
                        newCategoryName = ""
                        showCreateCategoryDialog = true
                    }) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Create New Category")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAssignCategoryDialog = false }) { Text("Done") }
            }
        )
    }

    if (showDeleteConfirmDialog && pendingDeleteIds.isNotEmpty()) {
        val exactCount = pendingDeleteIds.size
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text("Confirm Delete", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (pendingDeleteLabel == "selected") {
                        "Are you sure you want to delete $exactCount selected config(s)?"
                    } else {
                        "Are you sure you want to delete $exactCount non-responsive config(s)?"
                    }
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    onClick = {
                        val idsToDelete = pendingDeleteIds
                        showDeleteConfirmDialog = false
                        pendingDeleteIds = emptySet()
                        bulkDeleteConfigs(idsToDelete)
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDeleteConfirmDialog = false
                    pendingDeleteIds = emptySet()
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    qrShareConfig?.let { targetCfg ->
        val qrBitmap = remember(targetCfg.rawUri) {
            QrCodeHelper.generateQrBitmap(targetCfg.rawUri, 900)
        }
        AlertDialog(
            onDismissRequest = { qrShareConfig = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Share via QR Code",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = targetCfg.remark,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            tonalElevation = 1.dp
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Config QR Code",
                                modifier = Modifier
                                    .size(220.dp)
                                    .padding(10.dp)
                            )
                        }
                    } else {
                        Text(
                            text = "Config is too large or unsupported for QR Code.",
                            color = Color(0xFFEF4444),
                            fontSize = 13.sp
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "This QR Code contains sensitive connection credentials. Share only with people you trust.",
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                            )
                        }
                    }
                    if (qrBitmap != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val ok = QrCodeHelper.saveToGallery(context, qrBitmap, targetCfg.remark)
                                    Toast.makeText(
                                        context,
                                        if (ok) "Saved to Gallery (Pictures/NuvixVPN)" else "Failed to save image",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Save", fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val ok = QrCodeHelper.shareQrBitmap(context, qrBitmap, targetCfg.remark)
                                    if (!ok) Toast.makeText(context, "Failed to share QR Code", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Share", fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { qrShareConfig = null }) {
                    Text("Close")
                }
            }
        )
    }

    lastCrashText?.let { crash ->
        AlertDialog(
            onDismissRequest = {
                context.getSharedPreferences("nuvix_crash", Context.MODE_PRIVATE).edit().remove("last_crash").apply()
                lastCrashText = null
            },
            title = { Text("Previous Crash Log", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    crash.take(1500),
                    fontSize = 11.sp,
                    modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(android.content.ClipData.newPlainText("Crash Log", crash))
                    context.getSharedPreferences("nuvix_crash", Context.MODE_PRIVATE).edit().remove("last_crash").apply()
                    lastCrashText = null
                    Toast.makeText(context, "Crash log copied", Toast.LENGTH_SHORT).show()
                }) { Text("Copy & Dismiss") }
            },
            dismissButton = {
                TextButton(onClick = {
                    context.getSharedPreferences("nuvix_crash", Context.MODE_PRIVATE).edit().remove("last_crash").apply()
                    lastCrashText = null
                }) { Text("Dismiss") }
            }
        )
    }

    if (showCreateWgDialog) {
        val initialKp = remember { WireGuardManager.generateKeyPair() }
        var wgName by remember { mutableStateOf("WireGuard Tunnel") }
        var wgPriv by remember { mutableStateOf(initialKp.first) }
        var wgPubDisplay by remember { mutableStateOf(initialKp.second) }
        var wgAddr by remember { mutableStateOf("10.0.0.2/32") }
        var wgDns by remember { mutableStateOf("1.1.1.1, 8.8.8.8") }
        var wgMtu by remember { mutableStateOf("1420") }
        var wgPeerPub by remember { mutableStateOf("") }
        var wgEndpoint by remember { mutableStateOf("") }
        var wgAllowed by remember { mutableStateOf("0.0.0.0/0, ::/0") }
        AlertDialog(
            onDismissRequest = { showCreateWgDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("New WireGuard Tunnel", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val kp = WireGuardManager.generateKeyPair()
                            wgPriv = kp.first
                            wgPubDisplay = kp.second
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Regenerate KeyPair")
                    }
                    OutlinedTextField(value = wgName, onValueChange = { wgName = it }, label = { Text("Tunnel Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wgPubDisplay, onValueChange = {}, readOnly = true, label = { Text("Your Public Key (tap to copy)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wgPriv, onValueChange = { wgPriv = it }, label = { Text("Interface PrivateKey") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wgAddr, onValueChange = { wgAddr = it }, label = { Text("Interface Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wgDns, onValueChange = { wgDns = it }, label = { Text("DNS") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wgMtu, onValueChange = { wgMtu = it }, label = { Text("MTU") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wgPeerPub, onValueChange = { wgPeerPub = it }, label = { Text("Peer PublicKey") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wgEndpoint, onValueChange = { wgEndpoint = it }, label = { Text("Peer Endpoint (host:port)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = wgAllowed, onValueChange = { wgAllowed = it }, label = { Text("AllowedIPs") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val conf = buildString {
                        appendLine("[Interface]")
                        appendLine("PrivateKey = ${wgPriv.trim()}")
                        appendLine("Address = ${wgAddr.trim()}")
                        appendLine("DNS = ${wgDns.trim()}")
                        appendLine("MTU = ${wgMtu.trim().ifBlank { "1420" }}")
                        appendLine()
                        appendLine("[Peer]")
                        appendLine("PublicKey = ${wgPeerPub.trim()}")
                        appendLine("Endpoint = ${wgEndpoint.trim()}")
                        appendLine("AllowedIPs = ${wgAllowed.trim()}")
                        appendLine("PersistentKeepalive = 25")
                    }
                    importText(conf, "${wgName.trim().ifBlank { "WireGuard" }}.conf")
                    showCreateWgDialog = false
                }) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateWgDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddDialog) {
        var textInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Import Config", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("vless://, vmess://, trojan://, ss://, socks5://, WG or JSON") },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    val txt = textInput
                    showAddDialog = false
                    val activeFolder = if (currentTab == NavTab.SERVERS && customCategories.contains(protocolFilter)) protocolFilter else null
                    if (activeFolder != null) {
                        dispatchFolderAwareImport { onlyCurr -> importText(txt, "", activeFolder, onlyCurr) }
                    } else {
                        importText(txt)
                    }
                }) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSubDialog) {
        var subName by remember { mutableStateOf("") }
        var subUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSubDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Subscriptions", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = subName,
                        onValueChange = { subName = it },
                        label = { Text("Name (optional)") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = subUrl,
                        onValueChange = { subUrl = it },
                        label = { Text("https://... subscription URL") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (subscriptions.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Saved Links", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            TextButton(
                                onClick = { updateAllSubscriptions() },
                                enabled = !isUpdatingSubs
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Update All")
                            }
                        }
                        subscriptions.forEach { sub ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.name, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1)
                                    Text(sub.url, fontSize = 11.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = {
                                    val updatedSubs = subscriptions.filterNot { it.id == sub.id }
                                    val updatedConfigs = configs.filterNot { it.subscriptionId == sub.id }
                                    subscriptions = updatedSubs
                                    configs = updatedConfigs
                                    repo.saveSubscriptions(updatedSubs)
                                    repo.saveConfigs(updatedConfigs)
                                }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove", tint = Color.Gray)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isUpdatingSubs && subUrl.isNotBlank(),
                    onClick = {
                        val sName = subName
                    val sUrl = subUrl
                    val activeFolder = if (currentTab == NavTab.SERVERS && customCategories.contains(protocolFilter)) protocolFilter else null
                    if (activeFolder != null) {
                        dispatchFolderAwareImport { onlyCurr -> addSubscription(sName, sUrl, activeFolder, onlyCurr) }
                    } else {
                        addSubscription(sName, sUrl)
                    }
                        subName = ""
                        subUrl = ""
                    }
                ) {
                    Text(if (isUpdatingSubs) "Fetching..." else "Add & Fetch")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
fun SheetOptionRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}

@Composable
fun DashboardScreen(
    vpnState: VpnState,
    engineMode: EngineMode,
    onOpenOvpnLog: () -> Unit,
    onOpenWgLog: () -> Unit,
    onOpenSingBoxLog: () -> Unit,
    statusMsg: String,
    activeConfig: V2RayConfig?,
    exitLocation: ExitLocation?,
    stats: TrafficStats,
    elapsedSeconds: Long,
    lastConnectedAtMs: Long,
    sessionTotalRxBytes: Long,
    sessionTotalTxBytes: Long,
    jitterMs: Double? = null,
    packetLossPct: Double? = null,
    qualityPath: String = "Disconnected",
    liveLatencyMs: Long?,
    connectionQuality: ConnectionQuality,
    isTestingPing: Boolean,
    onToggleConnect: () -> Unit,
    onSelectServerClick: () -> Unit,
    onPingClick: () -> Unit
) {
    val isConnected = vpnState == VpnState.CONNECTED
    val isConnecting = vpnState == VpnState.CONNECTING

    val stateColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF10B981)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTING -> Color(0xFFF59E0B)
            VpnState.ERROR -> Color(0xFFEF4444)
            VpnState.DISCONNECTED -> MaterialTheme.colorScheme.primary
        },
        animationSpec = tween(400),
        label = "stateColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isConnecting) 1.16f else if (isConnected) 1.07f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isConnecting) 700 else 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (isConnecting) 0.96f else 1f,
        label = "buttonScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Hero Connect Card
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = stateColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = when (vpnState) {
                                VpnState.CONNECTED -> "Connected"
                                VpnState.CONNECTING -> "Connecting..."
                                VpnState.DISCONNECTING -> "Disconnecting..."
                                VpnState.ERROR -> "Error"
                                VpnState.DISCONNECTED -> "Disconnected"
                            },
                            color = stateColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    if (isConnected) {
                        val (qLabel, qColor) = when (connectionQuality) {
                            ConnectionQuality.EXCELLENT -> "Excellent" to Color(0xFF10B981)
                            ConnectionQuality.GOOD -> "Good" to Color(0xFFF59E0B)
                            ConnectionQuality.UNSTABLE -> "Unstable" to Color(0xFFF97316)
                            ConnectionQuality.POOR -> "Poor" to Color(0xFFEF4444)
                            ConnectionQuality.IDLE -> "Checking" to Color(0xFF94A3B8)
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = qColor.copy(alpha = 0.14f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(qColor)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(qLabel, color = qColor, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                val activeResolution = remember(activeConfig, engineMode) {
                    activeConfig?.let { EngineRouter.resolve(it, engineMode) }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "Engine: ${engineMode.label}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = when (activeResolution) {
                                is EngineResolution.Incompatible -> Color(0xFFEF4444).copy(alpha = 0.14f)
                                is EngineResolution.Ready -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                null -> MaterialTheme.colorScheme.surfaceVariant
                            }
                        ) {
                            val activeText = when (activeResolution) {
                                is EngineResolution.Ready ->
                                    "Active Protocol: ${activeResolution.protocolLabel} • ${activeResolution.engine.coreName}"
                                is EngineResolution.Incompatible ->
                                    "Active Protocol: ${activeResolution.protocolLabel} • Incompatible"
                                null -> "Active Protocol: None"
                            }
                            Text(
                                text = activeText,
                                modifier = (when {
                                    activeConfig != null && WireGuardManager.isWireGuardProtocol(activeConfig.protocol) ->
                                        Modifier.clickable { onOpenWgLog() }
                                    activeConfig != null && activeConfig.protocol.equals("OPENVPN", ignoreCase = true) ->
                                        Modifier.clickable { onOpenOvpnLog() }
                                    else -> Modifier
                                }).padding(horizontal = 12.dp, vertical = 5.dp),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when (activeResolution) {
                                    is EngineResolution.Incompatible -> Color(0xFFEF4444)
                                    is EngineResolution.Ready -> MaterialTheme.colorScheme.primary
                                    null -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                }

                Spacer(Modifier.height(12.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(172.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(160.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(stateColor.copy(alpha = if (isConnected || isConnecting) 0.18f else 0.08f))
                    )
                    Surface(
                        onClick = onToggleConnect,
                        shape = CircleShape,
                        shadowElevation = 10.dp,
                        color = Color.Transparent,
                        modifier = Modifier
                            .size(132.dp)
                            .scale(buttonScale)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(stateColor, stateColor.copy(alpha = 0.78f))
                                    )
                                )
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (isConnecting) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 3.dp,
                                        modifier = Modifier.size(36.dp)
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.PowerSettingsNew,
                                        contentDescription = "Toggle VPN",
                                        tint = Color.White,
                                        modifier = Modifier.size(42.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = when {
                                        isConnected -> "Disconnect"
                                        isConnecting -> "Connecting"
                                        else -> "Connect"
                                    },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Text(
                        text = if (vpnState == VpnState.ERROR) statusMsg else formatDuration(elapsedSeconds),
                        fontSize = if (vpnState == VpnState.ERROR) 12.sp else 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (vpnState == VpnState.ERROR) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (vpnState == VpnState.ERROR && activeConfig != null && WireGuardManager.isWireGuardProtocol(activeConfig.protocol)) {
                            Modifier.clickable { onOpenWgLog() }
                        } else {
                            Modifier
                        }
                    )
                }

                Spacer(Modifier.height(4.dp))
                val lastConnText = if (lastConnectedAtMs > 0L) {
                    "Last Connected: ${formatHourMinute(lastConnectedAtMs)}"
                } else {
                    "Last Connected: Not Connected"
                }
                Text(
                    text = lastConnText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Active Server Card with Exit Country, Protocol, and Latency
        Surface(
            onClick = onSelectServerClick,
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isConnected && exitLocation != null && exitLocation.flagEmoji.isNotBlank()) {
                            Text(exitLocation.flagEmoji, fontSize = 22.sp)
                        } else {
                            Icon(
                                Icons.Rounded.Dns,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = activeConfig?.remark ?: "No Server Selected",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (activeConfig != null) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = activeConfig.protocol,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = when {
                            isConnected && exitLocation != null -> "${exitLocation.countryName} • ${exitLocation.ip}"
                            isConnected -> "Detecting exit country..."
                            activeConfig != null -> "${activeConfig.address}:${activeConfig.port}"
                            else -> "Tap to choose or add a server"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeConfig != null) {
                    TextButton(onClick = onPingClick, enabled = !isTestingPing) {
                        val displayLatency = if (isConnected && liveLatencyMs != null) liveLatencyMs else activeConfig.latencyMs
                        val pingLabel = when {
                            isTestingPing -> "..."
                            displayLatency == null -> "Ping"
                            displayLatency < 0 -> "Timeout"
                            else -> "$displayLatency ms"
                        }
                        Text(pingLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Stable 2-Column Live & Session Traffic Grid (No Layout Shift)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Download Live",
                value = "${formatBytes(stats.rxSpeedBps)}/s",
                icon = Icons.Rounded.ArrowDownward,
                accent = Color(0xFF10B981),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Upload Live",
                value = "${formatBytes(stats.txSpeedBps)}/s",
                icon = Icons.Rounded.ArrowUpward,
                accent = Color(0xFF38BDF8),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Total Download",
                value = formatBytes(sessionTotalRxBytes),
                icon = Icons.Rounded.ArrowDownward,
                accent = Color(0xFF10B981),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Total Upload",
                value = formatBytes(sessionTotalTxBytes),
                icon = Icons.Rounded.ArrowUpward,
                accent = Color(0xFF38BDF8),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val jitterLabel = jitterMs?.let { String.format(java.util.Locale.US, "%.1f ms", it) } ?: "N/A"
            val lossLabel = packetLossPct?.let { String.format(java.util.Locale.US, "%.0f%%", it) } ?: "N/A"
            MetricCard(
                title = "Jitter",
                value = jitterLabel,
                icon = Icons.Rounded.Timeline,
                accent = Color(0xFF8B5CF6),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Packet Loss",
                value = lossLabel,
                icon = Icons.Rounded.SignalCellularAlt,
                accent = if ((packetLossPct ?: 0.0) > 10.0) Color(0xFFEF4444) else Color(0xFFF59E0B),
                modifier = Modifier.weight(1f)
            )
        }


    }
}

@Composable
fun PrivacyLeakCard(
    report: LeakTestReport,
    isRunning: Boolean,
    onRunTest: () -> Unit,
    onViewDetails: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Privacy & Leak Test", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }

            Spacer(Modifier.height(12.dp))

            LeakCompactRow("IPv4", report.ipv4Status, positiveLabel = "Protected")
            LeakCompactRow("IPv6", report.ipv6Status, positiveLabel = "No Leak Detected")
            LeakCompactRow("DNS", report.dnsStatus, positiveLabel = "No DNS Leak")
            LeakCompactRow("WebRTC", report.webrtcStatus, positiveLabel = "Protected")

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            Spacer(Modifier.height(8.dp))

            StatRow("Public IP", report.publicIp)
            Spacer(Modifier.height(4.dp))
            StatRow("DNS Provider", report.dnsProvider)

            if (report.privacyScore != null && report.testCoveragePercent != null) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                Spacer(Modifier.height(10.dp))
                val scoreColor = when {
                    report.privacyScore >= 80 -> Color(0xFF10B981)
                    report.privacyScore >= 50 -> Color(0xFFF59E0B)
                    else -> Color(0xFFEF4444)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Privacy Score: ${report.privacyScore}/100",
                        color = scoreColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Test Coverage: ${report.testCoveragePercent}%",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onRunTest,
                    enabled = !isRunning,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1.4f)
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Testing...")
                    } else {
                        Text("Run Full Privacy Test", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onViewDetails,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("View Details", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun LeakCompactRow(label: String, status: LeakStatus, positiveLabel: String) {
    val (text, color) = when (status) {
        LeakStatus.PROTECTED -> positiveLabel to Color(0xFF10B981)
        LeakStatus.LEAKED -> "Leak Detected" to Color(0xFFEF4444)
        LeakStatus.NOT_AVAILABLE -> "Not Available" to Color(0xFF94A3B8)
        LeakStatus.UNCERTAIN -> "Uncertain" to Color(0xFFF59E0B)
        LeakStatus.NOT_TESTED -> "Not Tested" to Color(0xFF94A3B8)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Spacer(Modifier.width(7.dp))
            Text(text, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyDetailsScreen(
    report: LeakTestReport,
    isRunning: Boolean,
    onRunTest: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Privacy & Leak Details", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Summary", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    StatRow(
                        "Last Tested",
                        if (report.testedAtMs != null) formatTimeShort(report.testedAtMs) else "Not tested yet"
                    )
                    StatRow(
                        "Privacy Score",
                        if (report.privacyScore != null) "${report.privacyScore}/100" else "-"
                    )
                    StatRow(
                        "Test Coverage",
                        if (report.testCoveragePercent != null) "${report.testCoveragePercent}%" else "-"
                    )
                    StatRow("Public Exit IP", report.publicIp)
                    StatRow("Direct ISP IP", report.directIspIp)
                    StatRow("IP Consistency", report.ipConsistency)
                }
            }

            DetailTestCard(
                title = "IPv4 Leak Check",
                weight = PrivacyLeakTester.WEIGHT_IPV4,
                status = report.ipv4Status,
                detail = report.ipv4Detail
            )
            DetailTestCard(
                title = "IPv6 Leak Check",
                weight = PrivacyLeakTester.WEIGHT_IPV6,
                status = report.ipv6Status,
                detail = report.ipv6Detail
            )
            DetailTestCard(
                title = "DNS Leak & Resolver Check",
                weight = PrivacyLeakTester.WEIGHT_DNS,
                status = report.dnsStatus,
                detail = "${report.dnsDetail} | Provider: ${report.dnsProvider} | ISP DNS: ${report.ispDnsIp}"
            )
            DetailTestCard(
                title = "WebRTC Leak Check",
                weight = PrivacyLeakTester.WEIGHT_WEBRTC,
                status = report.webrtcStatus,
                detail = report.webrtcDetail
            )

            Button(
                onClick = onRunTest,
                enabled = !isRunning,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isRunning) "Running Full Test..." else "Re-run Full Privacy Test", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun DetailTestCard(title: String, weight: Int, status: LeakStatus, detail: String) {
    val (label, color) = when (status) {
        LeakStatus.PROTECTED -> "Protected" to Color(0xFF10B981)
        LeakStatus.LEAKED -> "Leak Detected" to Color(0xFFEF4444)
        LeakStatus.NOT_AVAILABLE -> "Not Available" to Color(0xFF94A3B8)
        LeakStatus.UNCERTAIN -> "Uncertain" to Color(0xFFF59E0B)
        LeakStatus.NOT_TESTED -> "Not Tested" to Color(0xFF94A3B8)
    }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$title ($weight pts)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            Spacer(Modifier.height(6.dp))
            Text(detail, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        }
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyImportCard(
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(126.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ServersScreen(
    configs: List<V2RayConfig>,
    subscriptions: List<SubscriptionItem>,
    selectedId: String?,
    vpnState: VpnState,
    searchQuery: String,
    showSearchBar: Boolean,
    protocolFilter: String,
    customCategories: List<String>,
    sortMode: String,
    isMultiSelectMode: Boolean,
    multiSelectIds: Set<String>,
    isTestingPing: Boolean,
    testingIds: Set<String>,
    pingCompleted: Int,
    pingTotal: Int,
    onSearchChange: (String) -> Unit,
    onProtocolFilterChange: (String) -> Unit,
    onCreateCategoryClick: () -> Unit,
    onDeleteCategoryClick: (String) -> Unit,
    onRenameCategoryClick: (String) -> Unit,
    onTogglePin: (V2RayConfig) -> Unit,
    onShareQr: (V2RayConfig) -> Unit,
    onToggleFavorite: (V2RayConfig) -> Unit,
    onAssignCategory: (V2RayConfig) -> Unit,
    onToggleMultiSelect: (V2RayConfig) -> Unit,
    onCancelPingAll: () -> Unit,
    onSelect: (V2RayConfig) -> Unit,
    onTestSingle: (V2RayConfig) -> Unit,
    onEdit: (V2RayConfig) -> Unit,
    onCopy: (V2RayConfig) -> Unit,
    onShare: (V2RayConfig) -> Unit,
    onDelete: (V2RayConfig) -> Unit,
    onOpenSubs: () -> Unit,
    onImportClipboard: () -> Unit,
    onImportFile: () -> Unit,
    onScanQr: () -> Unit,
    onCreateWg: () -> Unit,
    onOpenAdd: () -> Unit
) {
    if (configs.isEmpty()) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Dns,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "No Servers Yet",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Choose any method below to add your first VPN configuration or subscription.",
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            Spacer(Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmptyImportCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.QrCodeScanner,
                    title = "Scan QR Code",
                    subtitle = "Import using camera",
                    accent = Color(0xFF0EA5E9),
                    onClick = onScanQr
                )
                EmptyImportCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.ContentPaste,
                    title = "Clipboard",
                    subtitle = "Paste URI or config",
                    accent = Color(0xFF10B981),
                    onClick = onImportClipboard
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmptyImportCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.FileOpen,
                    title = "Import File",
                    subtitle = ".txt, .conf, .json, .ovpn",
                    accent = Color(0xFFF59E0B),
                    onClick = onImportFile
                )
                EmptyImportCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.CloudDownload,
                    title = "Add from URL",
                    subtitle = "Subscription links",
                    accent = Color(0xFF6366F1),
                    onClick = onOpenSubs
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EmptyImportCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Add,
                    title = "Manual Entry",
                    subtitle = "Paste config text",
                    accent = Color(0xFF8B5CF6),
                    onClick = onOpenAdd
                )
                EmptyImportCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Security,
                    title = "WG / AWG Tunnel",
                    subtitle = "Create new tunnel",
                    accent = Color(0xFF14B8A6),
                    onClick = onCreateWg
                )
            }
        }
    } else {
        val allCount = remember(configs) {
            configs.count { it.inAll }
        }
        val protoCounts = remember(configs) {
            configs.filter { it.inAll }.groupingBy { it.protocol }.eachCount()
        }
        val favCount = remember(configs) {
            configs.count { it.isFavorite }
        }
        val availableProtocols = remember(configs, customCategories) {
            listOf("ALL", "FAVORITES") + protoCounts.keys.toList() + customCategories
        }
        val subMap = remember(subscriptions) {
            subscriptions.associateBy({ it.id }, { it.name })
        }
        val filtered = remember(configs, searchQuery, protocolFilter, customCategories, sortMode) {
            configs
                .filter { cfg ->
                    val catMatch = when (protocolFilter) {
                        "ALL" -> cfg.inAll
                        "FAVORITES" -> cfg.isFavorite
                        else -> if (customCategories.contains(protocolFilter)) {
                            cfg.categories.contains(protocolFilter)
                        } else {
                            cfg.inAll && cfg.protocol == protocolFilter
                        }
                    }
                    catMatch &&
                        (searchQuery.isBlank() ||
                            cfg.remark.contains(searchQuery, ignoreCase = true) ||
                            cfg.address.contains(searchQuery, ignoreCase = true) ||
                            cfg.port.toString().contains(searchQuery) ||
                            cfg.protocol.contains(searchQuery, ignoreCase = true))
                }
                .let { list ->
                    when (sortMode) {
                        "PING_ASC" -> list.sortedWith(compareBy {
                            when {
                                it.latencyMs == null -> Int.MAX_VALUE - 1
                                it.latencyMs < 0 -> Int.MAX_VALUE
                                else -> it.latencyMs.toInt()
                            }
                        })
                        "PING_DESC" -> list.sortedWith(compareByDescending {
                            when {
                                it.latencyMs == null -> -2
                                it.latencyMs < 0 -> -1
                                else -> it.latencyMs.toInt()
                            }
                        })
                        "NAME" -> list.sortedBy { it.remark.lowercase() }
                        "PROTOCOL" -> list.sortedBy { it.protocol }
                        else -> list
                    }
                }
                .let { list ->
                    val pinned = list
                        .filter { it.pinnedByFolder.containsKey(protocolFilter) }
                        .sortedByDescending { it.pinnedByFolder[protocolFilter] ?: 0L }
                    val unpinned = list.filterNot { it.pinnedByFolder.containsKey(protocolFilter) }
                    pinned + unpinned
                }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search name, IP, port, protocol...") },
                    singleLine = true,
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Filter, Sort Menu & Dead Cleanup Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                availableProtocols.forEach { proto ->
                    val isCustom = customCategories.contains(proto)
                    val label = when {
                        proto == "ALL" -> "All ($allCount)"
                        proto == "FAVORITES" -> "Favorites ($favCount)"
                        isCustom -> "$proto (${configs.count { it.categories.contains(proto) }})"
                        else -> "$proto (${protoCounts[proto] ?: 0})"
                    }
                    FilterChip(
                        selected = protocolFilter == proto,
                        onClick = { onProtocolFilterChange(proto) },
                        leadingIcon = if (proto == "FAVORITES") {
                            { Icon(Icons.Rounded.Star, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFFF59E0B)) }
                        } else null,
                        trailingIcon = if (isCustom) {
                            {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "Rename Folder",
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable { onRenameCategoryClick(proto) }
                                    )
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Delete Folder",
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable { onDeleteCategoryClick(proto) }
                                    )
                                }
                            }
                        } else null,
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }
                Surface(
                    onClick = onCreateCategoryClick,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "New Folder",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "New Folder",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (isTestingPing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            "Testing $pingCompleted / $pingTotal...",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { if (pingTotal > 0) pingCompleted.toFloat() / pingTotal.toFloat() else 0f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    TextButton(onClick = onCancelPingAll) {
                        Text("Cancel", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                    }
                }
            }

            val listState = rememberLazyListState()
            val listScope = rememberCoroutineScope()
            var showScrollButtons by remember { mutableStateOf(false) }

            LaunchedEffect(listState.isScrollInProgress) {
                if (listState.isScrollInProgress) {
                    showScrollButtons = true
                } else if (showScrollButtons) {
                    delay(2500L)
                    showScrollButtons = false
                }
            }

            val scrollButtonsAlpha by animateFloatAsState(
                targetValue = if (showScrollButtons && filtered.size > 4) 0.92f else 0f,
                animationSpec = tween(durationMillis = 250),
                label = "scroll_btns_alpha"
            )

            Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 16.dp, end = 18.dp, top = 4.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }, contentType = { "server" }) { config ->
                    val isSelected = config.id == selectedId
                    val isMultiSelected = multiSelectIds.contains(config.id)
                    val isThisConnected = isSelected && vpnState == VpnState.CONNECTED
                    val isTestingThis = testingIds.contains(config.id)
                    val protoColor = protocolColor(config.protocol)
                    var menuExpanded by remember { mutableStateOf(false) }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isMultiSelectMode && isMultiSelected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = when {
                            isMultiSelectMode && isMultiSelected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            isSelected -> BorderStroke(2.dp, if (isThisConnected) Color(0xFF10B981) else MaterialTheme.colorScheme.primary)
                            else -> null
                        },
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {
                                    if (isMultiSelectMode) onToggleMultiSelect(config) else onSelect(config)
                                },
                                onLongClick = { onToggleMultiSelect(config) }
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = if (isMultiSelectMode) 6.dp else 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isMultiSelectMode) {
                                Checkbox(
                                    checked = isMultiSelected,
                                    onCheckedChange = { onToggleMultiSelect(config) }
                                )
                            }
                            Surface(
                                color = protoColor.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = config.protocol,
                                    color = protoColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (config.pinnedByFolder.containsKey(protocolFilter)) {
                                        Icon(
                                            Icons.Rounded.PushPin,
                                            contentDescription = "Pinned",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (isThisConnected) Color(0xFF10B981) else MaterialTheme.colorScheme.primary)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(
                                        text = config.remark,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                }
                                Text(
                                    text = "${config.address}:${config.port}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subName = config.subscriptionId?.let { subMap[it] }
                                val transportSec = listOf(config.transport, config.security)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" • ")
                                if (transportSec.isNotBlank() || !subName.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (transportSec.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                            ) {
                                                Text(
                                                    text = transportSec,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        if (!subName.isNullOrBlank()) {
                                            Text(
                                                text = subName,
                                                fontSize = 10.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // Favorite Star Toggle
                            IconButton(onClick = { onToggleFavorite(config) }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    imageVector = if (config.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (config.isFavorite) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            // Dedicated Ping Button (Far Right before menu)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = when {
                                    isTestingThis -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    config.latencyMs == null -> MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    config.latencyMs < 0 -> Color(0xFFEF4444).copy(alpha = 0.12f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                },
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(enabled = !isTestingThis) { onTestSingle(config) }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    if (isTestingThis) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        val pingText = when {
                                            config.latencyMs == null -> "Ping"
                                            config.latencyMs < 0 -> "Timeout"
                                            else -> "${config.latencyMs} ms"
                                        }
                                        val pingColor = when {
                                            config.latencyMs == null -> MaterialTheme.colorScheme.primary
                                            config.latencyMs < 0 -> Color(0xFFEF4444)
                                            config.latencyMs < 150 -> Color(0xFF10B981)
                                            config.latencyMs < 400 -> Color(0xFFF59E0B)
                                            else -> Color(0xFFF97316)
                                        }
                                        Text(
                                            text = pingText,
                                            color = pingColor,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // 3-Dot Menu (Test Ping removed)
                            Box {
                                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More", modifier = Modifier.size(19.dp))
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    val isPinnedHere = config.pinnedByFolder.containsKey(protocolFilter)
                                    DropdownMenuItem(
                                        text = { Text(if (isPinnedHere) "Unpin" else "Pin") },
                                        leadingIcon = { Icon(Icons.Rounded.PushPin, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onTogglePin(config)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share via QR Code") },
                                        leadingIcon = { Icon(Icons.Rounded.QrCode2, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onShareQr(config)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Manage Categories") },
                                        leadingIcon = { Icon(Icons.Rounded.DriveFileMove, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onAssignCategory(config)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Edit / Details") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onEdit(config)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Copy Link") },
                                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onCopy(config)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Share") },
                                        leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onShare(config)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = Color(0xFFEF4444)) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color(0xFFEF4444)) },
                                        onClick = {
                                            menuExpanded = false
                                            onDelete(config)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Interactive Draggable Scrollbar (wide touch target, slim visual thumb)
            if (filtered.size > 5) {
                val totalItems = filtered.size.coerceAtLeast(1)
                val firstVisible by remember { derivedStateOf { listState.firstVisibleItemIndex } }
                val visibleCount by remember { derivedStateOf { listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1) } }
                val maxScroll = (totalItems - visibleCount).coerceAtLeast(1)
                var isDraggingBar by remember { mutableStateOf(false) }
                val progress = (firstVisible.toFloat() / maxScroll.toFloat()).coerceIn(0f, 1f)
                val thumbFraction = (visibleCount.toFloat() / totalItems.toFloat()).coerceIn(0.08f, 0.42f)

                BoxWithConstraints(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(end = 1.dp, top = 8.dp, bottom = 58.dp)
                        .width(24.dp)
                        .pointerInput(totalItems) {
                            detectTapGestures { offset ->
                                val ratio = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val target = (ratio * (totalItems - 1)).toInt().coerceIn(0, totalItems - 1)
                                listScope.launch { listState.scrollToItem(target) }
                            }
                        }
                        .pointerInput(totalItems) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    isDraggingBar = true
                                    showScrollButtons = true
                                },
                                onDragEnd = { isDraggingBar = false },
                                onDragCancel = { isDraggingBar = false },
                                onVerticalDrag = { change, _ ->
                                    change.consume()
                                    val ratio = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                    val target = (ratio * (totalItems - 1)).toInt().coerceIn(0, totalItems - 1)
                                    listScope.launch { listState.scrollToItem(target) }
                                }
                            )
                        }
                ) {
                    val trackHeight = maxHeight
                    val thumbHeight = (trackHeight * thumbFraction).coerceAtLeast(28.dp)
                    val topOffset = (trackHeight - thumbHeight) * progress
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 3.dp)
                            .offset(y = topOffset)
                            .width(if (isDraggingBar) 7.dp else 4.dp)
                            .height(thumbHeight)
                            .clip(RoundedCornerShape(50))
                            .background(
                                MaterialTheme.colorScheme.primary.copy(
                                    alpha = if (isDraggingBar || listState.isScrollInProgress) 0.92f else 0.38f
                                )
                            )
                    )
                }
            }

            // Compact Auto-Hiding Pill Dock for Fast Scroll to Top / Bottom
            if (filtered.size > 4 && scrollButtonsAlpha > 0.02f) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    tonalElevation = 3.dp,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 10.dp, bottom = 10.dp)
                        .alpha(scrollButtonsAlpha)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            modifier = Modifier.size(30.dp),
                            onClick = {
                                listScope.launch {
                                    if (listState.firstVisibleItemIndex > 25) listState.scrollToItem(0)
                                    else listState.animateScrollToItem(0)
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Scroll to Top",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            modifier = Modifier.size(30.dp),
                            onClick = {
                                val last = (filtered.size - 1).coerceAtLeast(0)
                                listScope.launch {
                                    if (last - listState.firstVisibleItemIndex > 25) listState.scrollToItem(last)
                                    else listState.animateScrollToItem(last)
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Scroll to Bottom",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            }
        }
    }
}

fun protocolColor(protocol: String): Color = when (protocol.uppercase()) {
    "VLESS" -> Color(0xFF3B82F6)
    "VMESS" -> Color(0xFF8B5CF6)
    "TROJAN" -> Color(0xFFEC4899)
    "SS" -> Color(0xFFF59E0B)
    "SOCKS5" -> Color(0xFF14B8A6)
    "TG_SOCKS" -> Color(0xFF0EA5E9)
    "MTPROTO" -> Color(0xFF229ED9)
    "WEBPROXY" -> Color(0xFF06B6D4)
    "WG", "WIREGUARD" -> Color(0xFF10B981)
    "AWG" -> Color(0xFF059669)
    else -> Color(0xFF64748B)
}

@Composable
fun StatisticsScreen(
    vpnState: VpnState,
    activeConfig: V2RayConfig?,
    stats: TrafficStats,
    elapsedSeconds: Long,
    totalServers: Int,
    totalSubs: Int
) {
    Box(modifier = Modifier.fillMaxSize())
}

@Composable
fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f), fontSize = 14.sp)
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

@Composable
fun SettingsScreen(
    engineMode: EngineMode,
    onEngineModeChange: (EngineMode) -> Unit,
    engineMenuExpanded: Boolean = false,
    onEngineMenuExpandedChange: (Boolean) -> Unit = {},
    antiDpiSettings: AntiDpiSettings = AntiDpiSettings(),
    smartBalancerSettings: SmartBalancerSettings = SmartBalancerSettings(),
    onSmartBalancerChange: (SmartBalancerSettings) -> Unit = {},
    onOpenCleanIpScanner: () -> Unit = {},
    onAntiDpiChange: (AntiDpiSettings) -> Unit = {},
    dnsSummary: String = "System DNS",
    onOpenDnsSettings: () -> Unit = {},
    splitSummary: String = "Disabled",
    onOpenSplitTunneling: () -> Unit = {},
    smartConnectSummary: String = "Disabled",
    onOpenSmartAppConnect: () -> Unit = {},
    onOpenMonitorSettings: () -> Unit = {},
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    accentPreset: AccentPreset,
    onAccentChange: (AccentPreset) -> Unit,
    onOpenSubs: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Appearance & Settings", fontWeight = FontWeight.Bold, fontSize = 20.sp)

        val arrowRotation by animateFloatAsState(
            targetValue = if (engineMenuExpanded) 180f else 0f,
            label = "engine_arrow"
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEngineMenuExpandedChange(!engineMenuExpanded) }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Protocol Engine", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            engineMode.subtitle,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
                    ) {
                        Text(
                            engineMode.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (engineMenuExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(arrowRotation)
                    )
                }

                AnimatedVisibility(
                    visible = engineMenuExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EngineMode.entries.filter { it != EngineMode.TELEGRAM }.forEach { mode ->
                            val isSelected = engineMode == mode
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onEngineModeChange(mode)
                                        onEngineMenuExpandedChange(false)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            mode.label,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 14.sp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        Text(
                                            mode.subtitle,
                                            fontSize = 11.sp,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Anti-DPI & Bypass Card
        var antiDpiExpanded by remember { mutableStateOf(false) }
        val antiDpiArrow by animateFloatAsState(
            targetValue = if (antiDpiExpanded) 180f else 0f,
            label = "antidpi_arrow"
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { antiDpiExpanded = !antiDpiExpanded }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Anti-DPI & Bypass", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            AntiDpiManager.summaryLabel(antiDpiSettings),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (antiDpiExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(antiDpiArrow)
                    )
                }

                AnimatedVisibility(
                    visible = antiDpiExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("TLS Fragment", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    "Splits TLS ClientHello on standard TLS configs to bypass SNI DPI",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = antiDpiSettings.fragmentEnabled,
                                onCheckedChange = { enabled ->
                                    onAntiDpiChange(antiDpiSettings.copy(fragmentEnabled = enabled))
                                }
                            )
                        }

                        if (antiDpiSettings.fragmentEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FragmentPreset.entries.forEach { preset ->
                                    val selected = antiDpiSettings.fragmentPreset == preset
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            onAntiDpiChange(
                                                if (preset == FragmentPreset.CUSTOM) {
                                                    antiDpiSettings.copy(fragmentPreset = preset)
                                                } else {
                                                    antiDpiSettings.copy(
                                                        fragmentPreset = preset,
                                                        fragmentPackets = preset.packets,
                                                        fragmentLength = preset.length,
                                                        fragmentInterval = preset.interval
                                                    )
                                                }
                                            )
                                        },
                                        label = { Text(preset.label, fontSize = 12.sp) }
                                    )
                                }
                            }
                            if (antiDpiSettings.fragmentPreset == FragmentPreset.CUSTOM) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = antiDpiSettings.fragmentLength,
                                        onValueChange = { v ->
                                            onAntiDpiChange(antiDpiSettings.copy(fragmentLength = v))
                                        },
                                        label = { Text("Length", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = antiDpiSettings.fragmentInterval,
                                        onValueChange = { v ->
                                            onAntiDpiChange(antiDpiSettings.copy(fragmentInterval = v))
                                        },
                                        label = { Text("Interval (ms)", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("uTLS Fingerprint", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AntiDpiManager.utlsOptions.forEach { fp ->
                                    val selected = antiDpiSettings.utlsOverride == fp
                                    FilterChip(
                                        selected = selected,
                                        onClick = {
                                            onAntiDpiChange(antiDpiSettings.copy(utlsOverride = fp))
                                        },
                                        label = {
                                            Text(
                                                fp.replaceFirstChar { it.uppercase() },
                                                fontSize = 12.sp
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Cloudflare Clean IP Scanner Entry
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenCleanIpScanner() }
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Radar,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cloudflare Clean IP Scanner", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Find fast reachable CDN edge IPs for your ISP",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Smart Balancer (Xray observatory + leastPing) Card
        var balancerExpanded by remember { mutableStateOf(false) }
        val balancerArrow by animateFloatAsState(
            targetValue = if (balancerExpanded) 180f else 0f,
            label = "balancer_arrow"
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { balancerExpanded = !balancerExpanded }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart Balancer (Auto-Failover)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            SmartBalancerManager.summaryLabel(smartBalancerSettings),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = if (balancerExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .rotate(balancerArrow)
                    )
                }

                AnimatedVisibility(
                    visible = balancerExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Enable leastPing Balancer", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    "Bundles top Xray nodes and switches seamlessly when a server drops",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = smartBalancerSettings.enabled,
                                onCheckedChange = { enabled ->
                                    onSmartBalancerChange(smartBalancerSettings.copy(enabled = enabled))
                                }
                            )
                        }

                        if (smartBalancerSettings.enabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Max Nodes", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SmartBalancerManager.nodeCountOptions.forEach { count ->
                                        FilterChip(
                                            selected = smartBalancerSettings.maxNodes == count,
                                            onClick = {
                                                onSmartBalancerChange(smartBalancerSettings.copy(maxNodes = count))
                                            },
                                            label = { Text("$count nodes", fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Health Check Interval", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SmartBalancerManager.intervalOptions.forEach { sec ->
                                        FilterChip(
                                            selected = smartBalancerSettings.probeIntervalSec == sec,
                                            onClick = {
                                                onSmartBalancerChange(smartBalancerSettings.copy(probeIntervalSec = sec))
                                            },
                                            label = { Text("${sec}s", fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // DNS Settings Entry
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenDnsSettings() }
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Dns,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("DNS Settings", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        dnsSummary,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Split Tunneling Entry
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenSplitTunneling() }
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.CallSplit,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Split Tunneling", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        splitSummary,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Smart App Connect Entry
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenSmartAppConnect() }
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.AutoMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Smart App Connect", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        smartConnectSummary,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Monitor Settings Entry
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onOpenMonitorSettings() }
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Monitor Settings", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "History, intervals, retention & alerts",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }


        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Theme Mode", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Material You Dynamic Color", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Match system wallpaper colors" else "Requires Android 12+",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    Switch(
                        checked = dynamicColor,
                        onCheckedChange = onDynamicColorChange,
                        enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    )
                }

                if (!dynamicColor || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Custom Accent Color", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AccentPreset.entries.forEach { preset ->
                            val selected = preset == accentPreset
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(preset.primaryHex))
                                    .clickable { onAccentChange(preset) }
                            ) {
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }

        val settingsContext = LocalContext.current
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { openPhoneInfoSettings(settingsContext) }
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.CellTower,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Radio Network", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Open system Phone Info & radio settings",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                )
            }
        }

                Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Nuvix VPN v${BuildConfig.VERSION_NAME}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "Material You • One UI Inspired • Weighted Privacy Diagnostics",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }
}

fun formatDuration(seconds: Long): String {
    val hrs = seconds / 3600
    val mins = (seconds % 3600) / 60
    val secs = seconds % 60
    return String.format("%02d:%02d:%02d", hrs, mins, secs)
}

fun formatHourMinute(tsMs: Long): String {
    return try {
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(tsMs))
    } catch (_: Exception) {
        "--:--"
    }
}

fun formatTimeShort(timestampMs: Long): String {
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return fmt.format(Date(timestampMs))
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}

fun openPhoneInfoSettings(context: Context) {
    val candidates = listOf(
        Intent().apply {
            component = ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
        Intent().apply {
            component = ComponentName("com.android.phone", "com.android.phone.RadioInfo")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
        Intent().apply {
            component = ComponentName("com.android.settings", "com.android.settings.RadioInfo")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
        Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName("com.android.settings", "com.android.settings.TestingSettings")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
        Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        },
        Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    )
    for (intent in candidates) {
        try {
            context.startActivity(intent)
            return
        } catch (_: Throwable) {
            // Try next fallback intent
        }
    }
    Toast.makeText(context, "Phone Info is not available on this device", Toast.LENGTH_SHORT).show()
}
