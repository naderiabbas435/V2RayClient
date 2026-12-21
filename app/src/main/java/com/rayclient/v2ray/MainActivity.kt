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
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.TextFields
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
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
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
import com.rayclient.v2ray.vpn.EngineResolution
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
import com.rayclient.v2ray.ui.NuvixTypography
import com.rayclient.v2ray.ui.NuvixColors
import com.rayclient.v2ray.ui.NuvixMeshBackground
import com.rayclient.v2ray.ui.NuvixGlassCard
import com.rayclient.v2ray.ui.NuvixGlowBadge
import com.rayclient.v2ray.ui.NuvixSparkline
import com.rayclient.v2ray.ui.NuvixHeroBackdrop
import com.rayclient.v2ray.ui.NuvixFloatingBottomNav
import com.rayclient.v2ray.ui.NuvixNavItem
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.text.TextStyle
import com.rayclient.v2ray.ui.PersianFont
import com.rayclient.v2ray.ui.EnglishFont
import com.rayclient.v2ray.ui.DarkPalette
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
import libv2ray.Libv2ray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class NavTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    SERVERS("Servers", Icons.Rounded.Dns),
    STATS("Network", Icons.Rounded.BarChart),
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
            var darkPalette by remember { mutableStateOf(repo.getDarkPalette()) }
            var persianFont by remember { mutableStateOf(repo.getPersianFont()) }
            var englishFont by remember { mutableStateOf(repo.getEnglishFont()) }
            var fontScalePct by remember { mutableStateOf(repo.getFontScalePct()) }
            var pingGoodMs by remember { mutableStateOf(repo.getPingGoodMs()) }
            var pingWarnMs by remember { mutableStateOf(repo.getPingWarnMs()) }

            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }

            val colorScheme = remember(isDark, dynamicColor, accentPreset, darkPalette) {
                if (dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                } else {
                    val primary = Color(accentPreset.primaryHex)
                    val secondary = Color(accentPreset.secondaryHex)
                    if (isDark) {
                        when (darkPalette) {
                            DarkPalette.EMERALD -> darkColorScheme(
                                primary = Color(0xFF10B981),
                                secondary = Color(0xFF38BDF8),
                                background = Color(0xFF071311),
                                surface = Color(0xFF0E211E),
                                surfaceVariant = Color(0xFF16332E),
                                onBackground = Color(0xFFECFDF5),
                                onSurface = Color(0xFFECFDF5),
                                onSurfaceVariant = Color(0xFF8FB3AA)
                            )
                            DarkPalette.NAVY -> darkColorScheme(
                                primary = primary,
                                secondary = secondary,
                                background = Color(0xFF090E1A),
                                surface = Color(0xFF111A2E),
                                surfaceVariant = Color(0xFF1B2742),
                                onBackground = Color(0xFFF8FAFC),
                                onSurface = Color(0xFFF8FAFC),
                                onSurfaceVariant = Color(0xFF94A3B8)
                            )
                        }
                    } else {
                        lightColorScheme(
                            primary = NuvixColors.Emerald,
                            secondary = NuvixColors.Upload,
                            background = NuvixColors.LightBgMid,
                            surface = NuvixColors.LightGlassStrong,
                            surfaceVariant = Color(0x99D4F5EE),
                            onBackground = NuvixColors.LightTextPrimary,
                            onSurface = NuvixColors.LightTextPrimary,
                            onSurfaceVariant = NuvixColors.LightTextSecondary
                        )
                    }
                }
            }

            val nuvixTypography = remember(this@MainActivity, englishFont, persianFont) {
                NuvixTypography.buildTypography(this@MainActivity, englishFont, persianFont)
            }
            val currentDensity = LocalDensity.current
            val scaledDensity = remember(currentDensity, fontScalePct) {
                Density(
                    density = currentDensity.density,
                    fontScale = (fontScalePct / 100f).coerceIn(0.85f, 1.30f)
                )
            }
            CompositionLocalProvider(LocalDensity provides scaledDensity) {
            MaterialTheme(colorScheme = colorScheme, typography = nuvixTypography) {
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
                        },
                        darkPalette = darkPalette,
                        onDarkPaletteChange = {
                            darkPalette = it
                            repo.setDarkPalette(it)
                        },
                        persianFont = persianFont,
                        onPersianFontChange = {
                            persianFont = it
                            repo.setPersianFont(it)
                        },
                        englishFont = englishFont,
                        onEnglishFontChange = {
                            englishFont = it
                            repo.setEnglishFont(it)
                        },
                        fontScalePct = fontScalePct,
                        onFontScalePctChange = {
                            fontScalePct = it
                            repo.setFontScalePct(it)
                        },
                        pingGoodMs = pingGoodMs,
                        pingWarnMs = pingWarnMs,
                        onPingThresholdsChange = { good, warn ->
                            pingGoodMs = good
                            pingWarnMs = warn
                            repo.setPingThresholds(good, warn)
                        }
                    )
                }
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
    onAccentChange: (AccentPreset) -> Unit,
    darkPalette: DarkPalette,
    onDarkPaletteChange: (DarkPalette) -> Unit,
    persianFont: PersianFont,
    onPersianFontChange: (PersianFont) -> Unit,
    englishFont: EnglishFont,
    onEnglishFontChange: (EnglishFont) -> Unit,
    fontScalePct: Int,
    onFontScalePctChange: (Int) -> Unit,
    pingGoodMs: Int,
    pingWarnMs: Int,
    onPingThresholdsChange: (Int, Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(NavTab.HOME) }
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

    fun stopOtherEnginesExcept(keep: ResolvedEngine) {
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
                val payload = if (useSingBox) {
                    try {
                        SingBoxConfigBuilder.build(config)
                    } catch (e: Exception) {
                        Toast.makeText(context, e.message ?: "Failed to build sing-box config", Toast.LENGTH_LONG).show()
                        return
                    }
                } else {
                    config.xrayJson
                }
                runCatching {
                    val intent = Intent(context, V2RayVpnService::class.java).apply {
                        action = V2RayVpnService.ACTION_CONNECT
                        putExtra(V2RayVpnService.EXTRA_XRAY_JSON, payload)
                        putExtra(V2RayVpnService.EXTRA_REMARK, config.remark)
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
            val delayMs = withTimeoutOrNull(3000L) {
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
                        Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
                        Libv2ray.measureOutboundDelay(target.xrayJson, "https://www.gstatic.com/generate_204")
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
                runCatching { Libv2ray.initCoreEnv(context.filesDir.absolutePath, "") }
            }
            val sem = Semaphore(10)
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
                                val delayMs = withTimeoutOrNull(3000L) {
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
                                            Libv2ray.measureOutboundDelay(cfg.xrayJson, "https://www.gstatic.com/generate_204")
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
            onBack = { editingConfig = null }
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

    val isDarkUi = isSystemInDarkTheme() && repo.getThemeMode() == ThemeMode.SYSTEM || repo.getThemeMode() == ThemeMode.DARK
    NuvixMeshBackground(isDark = isDarkUi) {
    Scaffold(
        containerColor = Color.Transparent,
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
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Nuvix VPN",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 19.sp,
                                    lineHeight = 20.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (currentTab == NavTab.HOME) {
                                    Text(
                                        text = "Secure • Fast • Reliable",
                                        fontSize = 10.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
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
            NuvixFloatingBottomNav(
                items = NavTab.entries.map { tab ->
                    NuvixNavItem(
                        label = tab.label,
                        icon = tab.icon,
                        selected = currentTab == tab,
                        onClick = { currentTab = tab }
                    )
                }
            )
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
                NavTab.SETTINGS -> SettingsScreen(
                    engineMode = engineMode,
                    onEngineModeChange = {
                        engineMode = it
                        repo.setEngineMode(it)
                    },
                    themeMode = themeMode,
                    onThemeModeChange = onThemeModeChange,
                    dynamicColor = dynamicColor,
                    onDynamicColorChange = onDynamicColorChange,
                    accentPreset = accentPreset,
                    onAccentChange = onAccentChange,
                    darkPalette = darkPalette,
                    onDarkPaletteChange = onDarkPaletteChange,
                    persianFont = persianFont,
                    onPersianFontChange = onPersianFontChange,
                    englishFont = englishFont,
                    onEnglishFontChange = onEnglishFontChange,
                    fontScalePct = fontScalePct,
                    onFontScalePctChange = onFontScalePctChange,
                    pingGoodMs = pingGoodMs,
                    pingWarnMs = pingWarnMs,
                    onPingThresholdsChange = onPingThresholdsChange,
                    onOpenSubs = { showSubDialog = true }
                )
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
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val isConnected = vpnState == VpnState.CONNECTED
    val isConnecting = vpnState == VpnState.CONNECTING
    val isError = vpnState == VpnState.ERROR

    // Smooth rolling sparkline histories (real live metrics!)
    val rxHistory = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    val txHistory = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    val jitterHistory = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }
    val lossHistory = remember { mutableStateListOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f) }

    LaunchedEffect(stats.rxSpeedBps, stats.txSpeedBps, vpnState) {
        rxHistory.add(if (isConnected) stats.rxSpeedBps.toFloat() else 0f)
        if (rxHistory.size > 14) rxHistory.removeAt(0)
        txHistory.add(if (isConnected) stats.txSpeedBps.toFloat() else 0f)
        if (txHistory.size > 14) txHistory.removeAt(0)
    }
    LaunchedEffect(jitterMs, packetLossPct) {
        jitterHistory.add((jitterMs ?: 0.0).toFloat())
        if (jitterHistory.size > 14) jitterHistory.removeAt(0)
        lossHistory.add((packetLossPct ?: 0.0).toFloat())
        if (lossHistory.size > 14) lossHistory.removeAt(0)
    }

    val stateRingColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> NuvixColors.EmeraldBright
            VpnState.CONNECTING -> Color(0xFFF59E0B)
            VpnState.DISCONNECTING -> Color(0xFF38BDF8)
            VpnState.ERROR -> NuvixColors.Danger
            VpnState.DISCONNECTED -> Color(0xFF4F8A82)
        },
        animationSpec = tween(420),
        label = "ringColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "heroPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isConnecting) 1.12f else if (isConnected) 1.06f else 1.01f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isConnecting) 900 else 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    val activeResolution = remember(activeConfig, engineMode) {
        activeConfig?.let { EngineRouter.resolve(it, engineMode) }
    }

    val tnumStyle = TextStyle(fontFeatureSettings = "tnum")

    // Fits cleanly on a single screen without scrolling on standard phones;
    // gracefully scrolls on ultra-short / split-screen windows.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(bottom = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Engine & Active Protocol glassmorphic pill bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NuvixGlassCard(
                isDark = isDark,
                cornerRadius = 999.dp,
                modifier = Modifier.weight(0.42f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = if (isDark) NuvixColors.EmeraldBright else NuvixColors.EmeraldDeep,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Engine: ${engineMode.label}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            NuvixGlassCard(
                isDark = isDark,
                cornerRadius = 999.dp,
                onClick = {
                    when {
                        activeConfig != null && WireGuardManager.isWireGuardProtocol(activeConfig.protocol) -> onOpenWgLog()
                        activeConfig != null && activeConfig.protocol.equals("OPENVPN", ignoreCase = true) -> onOpenOvpnLog()
                        activeConfig != null && activeConfig.protocol.equals("SINGBOX", ignoreCase = true) -> onOpenSingBoxLog()
                    }
                },
                modifier = Modifier.weight(0.58f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Rounded.RocketLaunch,
                        contentDescription = null,
                        tint = if (activeResolution is EngineResolution.Incompatible) NuvixColors.Danger else NuvixColors.Emerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    val protoLabel = when (activeResolution) {
                        is EngineResolution.Ready -> "Active: ${activeResolution.protocolLabel}"
                        is EngineResolution.Incompatible -> "${activeResolution.protocolLabel} • Incompatible"
                        null -> "No Protocol"
                    }
                    Text(
                        text = protoLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 2. Hero Power Button (bigger multi-layered neon glow) + Real Dotted World Map + Dark-Glass Timer Pill
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(262.dp)
        ) {
            NuvixHeroBackdrop(
                glowColor = stateRingColor,
                isConnected = isConnected,
                modifier = Modifier.fillMaxSize()
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(182.dp)
                ) {
                    // Layer 1: Wide breathing neon radial glow
                    Box(
                        modifier = Modifier
                            .size(180.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(
                                        stateRingColor.copy(alpha = if (isConnected || isConnecting) 0.50f else 0.22f),
                                        stateRingColor.copy(alpha = if (isConnected) 0.16f else 0.05f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    // Layer 2: Frosted luminous mid ring
                    Box(
                        modifier = Modifier
                            .size(156.dp)
                            .clip(CircleShape)
                            .background(Color.Transparent)
                            .border(2.5.dp, stateRingColor.copy(alpha = 0.72f), CircleShape)
                    )
                    // Layer 3: Deep emerald glass sphere with bright neon inner ring (pure Box, zero Surface white box)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(140.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    if (isConnected) listOf(Color(0xFF0A6D57), Color(0xFF022B24))
                                    else if (isConnecting) listOf(Color(0xFF6B5010), Color(0xFF2B2006))
                                    else if (isError) listOf(Color(0xFF721D1D), Color(0xFF2E0B0B))
                                    else listOf(Color(0xFF174E47), Color(0xFF082622))
                                ),
                                CircleShape
                            )
                            .border(2.5.dp, stateRingColor, CircleShape)
                            .clickable(onClick = onToggleConnect)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (isConnecting) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 3.2.dp,
                                    modifier = Modifier.size(40.dp)
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.PowerSettingsNew,
                                    contentDescription = "Toggle VPN",
                                    tint = Color.White,
                                    modifier = Modifier.size(46.dp)
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = when {
                                    isConnected -> "Connected"
                                    isConnecting -> "Connecting"
                                    isError -> "Retry"
                                    else -> "Connect"
                                },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            if (isConnected) {
                                Spacer(Modifier.height(2.dp))
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = NuvixColors.EmeraldBright,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                // Pure dark-emerald frosted glass Timer Pill with soft outer glow (wider & balanced)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .widthIn(min = 216.dp)
                        .background(
                            Brush.radialGradient(
                                listOf(stateRingColor.copy(alpha = if (isConnected) 0.24f else 0.10f), Color.Transparent)
                            ),
                            RoundedCornerShape(999.dp)
                        )
                        .padding(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xE0072E29), Color(0xEE13544B), Color(0xE0072E29))
                            ),
                            RoundedCornerShape(999.dp)
                        )
                        .border(1.dp, stateRingColor.copy(alpha = if (isConnected) 0.55f else 0.30f), RoundedCornerShape(999.dp))
                        .clickable(enabled = isError && activeConfig != null && WireGuardManager.isWireGuardProtocol(activeConfig.protocol)) {
                            onOpenWgLog()
                        }
                        .padding(horizontal = 32.dp, vertical = 8.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = if (isError) NuvixColors.Danger else NuvixColors.EmeraldBright,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                text = if (isError) statusMsg.take(26) else formatDuration(elapsedSeconds),
                                color = if (isError) Color(0xFFFCA5A5) else Color.White,
                                style = tnumStyle,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (isError) 12.sp else 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val lastConnText = if (lastConnectedAtMs > 0L) {
                            "Last Connected: ${formatHourMinute(lastConnectedAtMs)}"
                        } else {
                            "Last Connected: Not Connected"
                        }
                        Text(
                            text = lastConnText,
                            fontSize = 10.sp,
                            color = Color.White.copy(alpha = 0.80f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // 3. Seamless Glass-to-Teal Split Active Server Card (left: server | right: compact Ping)
        val pingCtx = LocalContext.current
        val pGood = remember(pingCtx) { ConfigRepository(pingCtx).getPingGoodMs() }
        val pWarn = remember(pingCtx) { ConfigRepository(pingCtx).getPingWarnMs() }
        val displayLatency = if (isConnected && liveLatencyMs != null) liveLatencyMs else activeConfig?.latencyMs
        val pingColor = when {
            displayLatency == null -> NuvixColors.EmeraldBright
            displayLatency < 0 -> Color(0xFFFCA5A5)
            displayLatency < pGood -> NuvixColors.EmeraldBright
            displayLatency < pWarn -> Color(0xFFFCD34D)
            else -> Color(0xFFFCA5A5)
        }

        val serverShape = RoundedCornerShape(20.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(serverShape)
                .background(
                    Brush.horizontalGradient(
                        if (isDark) listOf(Color(0xC20E302C), Color(0xCC0D463F), Color(0xE00A352F))
                        else listOf(Color(0xA6FFFFFF), Color(0x88DFF8F2), Color(0xCC124C45))
                    ),
                    serverShape
                )
                .border(1.dp, NuvixColors.glassBorder(isDark), serverShape)
                .clickable(onClick = onSelectServerClick)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(NuvixColors.Emerald.copy(alpha = 0.16f))
                            .border(1.dp, Color(0x66FFFFFF), RoundedCornerShape(12.dp))
                    ) {
                        if (isConnected && exitLocation != null && exitLocation.flagEmoji.isNotBlank()) {
                            Text(exitLocation.flagEmoji, fontSize = 20.sp)
                        } else {
                            Icon(Icons.Rounded.Dns, contentDescription = null, tint = NuvixColors.EmeraldDeep, modifier = Modifier.size(20.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = activeConfig?.remark ?: "No Server Selected",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (activeConfig != null) {
                                Spacer(Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(NuvixColors.Emerald.copy(alpha = 0.20f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = activeConfig.protocol,
                                        color = if (isDark) NuvixColors.EmeraldBright else NuvixColors.EmeraldDeep,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = when {
                                isConnected && exitLocation != null -> "${exitLocation.countryName} • ${exitLocation.ip}"
                                activeConfig != null -> "${activeConfig.address}:${activeConfig.port}"
                                else -> "Tap to select a server"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Hairline divider before compact Ping zone
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .padding(vertical = 10.dp)
                        .background(Color.White.copy(alpha = 0.35f))
                )

                // Compact Ping zone (78.dp)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(78.dp)
                        .fillMaxHeight()
                        .clickable(enabled = activeConfig != null && !isTestingPing) { onPingClick() }
                        .padding(horizontal = 6.dp, vertical = 10.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val pingLabel = when {
                            isTestingPing -> "..."
                            displayLatency == null -> "Tap"
                            displayLatency < 0 -> "Err"
                            else -> "$displayLatency ms"
                        }
                        Text(
                            text = pingLabel,
                            color = pingColor,
                            style = tnumStyle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1
                        )
                        Text(
                            text = "Ping",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 4. 2x2 Live Metrics Grid with Glowing Badges & Smooth Sparklines
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NuvixSparkMetricCard(
                isDark = isDark,
                title = "Download Live",
                value = "${formatBytes(stats.rxSpeedBps)}/s",
                icon = Icons.Rounded.ArrowDownward,
                accent = NuvixColors.Download,
                points = rxHistory.toList(),
                modifier = Modifier.weight(1f)
            )
            NuvixSparkMetricCard(
                isDark = isDark,
                title = "Upload Live",
                value = "${formatBytes(stats.txSpeedBps)}/s",
                icon = Icons.Rounded.ArrowUpward,
                accent = NuvixColors.Upload,
                points = txHistory.toList(),
                modifier = Modifier.weight(1f)
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val jitterLabel = jitterMs?.let { String.format(java.util.Locale.US, "%.1f ms", it) } ?: "N/A"
            val lossLabel = packetLossPct?.let { String.format(java.util.Locale.US, "%.0f %%", it) } ?: "N/A"
            NuvixSparkMetricCard(
                isDark = isDark,
                title = "Jitter",
                value = jitterLabel,
                icon = Icons.Rounded.GraphicEq,
                accent = NuvixColors.Jitter,
                points = jitterHistory.toList(),
                modifier = Modifier.weight(1f)
            )
            NuvixSparkMetricCard(
                isDark = isDark,
                title = "Packet Loss",
                value = lossLabel,
                icon = Icons.Rounded.Shield,
                accent = NuvixColors.PacketLoss,
                points = lossHistory.toList(),
                modifier = Modifier.weight(1f)
            )
        }

        // 5. Merged Glass Total Download / Total Upload Card
        NuvixGlassCard(
            isDark = isDark,
            cornerRadius = 20.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    NuvixGlowBadge(icon = Icons.Rounded.ArrowDownward, color = NuvixColors.Download, size = 34.dp, iconSize = 17.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Total Download", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Text(formatBytes(sessionTotalRxBytes), style = tnumStyle, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                    }
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(34.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                )
                Spacer(Modifier.width(12.dp))
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    NuvixGlowBadge(icon = Icons.Rounded.ArrowUpward, color = NuvixColors.Upload, size = 34.dp, iconSize = 17.dp)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Total Upload", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        Text(formatBytes(sessionTotalTxBytes), style = tnumStyle, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun NuvixSparkMetricCard(
    isDark: Boolean,
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    points: List<Float>,
    modifier: Modifier = Modifier
) {
    NuvixGlassCard(
        isDark = isDark,
        cornerRadius = 18.dp,
        accentTint = accent,
        modifier = modifier
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NuvixGlowBadge(icon = icon, color = accent, size = 32.dp, iconSize = 16.dp)
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = value,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            NuvixSparkline(
                points = points,
                color = accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(top = 8.dp)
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
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.16f)),
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = MaterialTheme.colorScheme.onSurface,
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
                                .padding(start = if (isMultiSelectMode) 6.dp else 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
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
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
                            IconButton(onClick = { onToggleFavorite(config) }, modifier = Modifier.size(34.dp)) {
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
                                        val pingCtx = LocalContext.current
                                        val pGood = remember(pingCtx) { ConfigRepository(pingCtx).getPingGoodMs() }
                                        val pWarn = remember(pingCtx) { ConfigRepository(pingCtx).getPingWarnMs() }
                                        val pingColor = when {
                                            config.latencyMs == null -> MaterialTheme.colorScheme.primary
                                            config.latencyMs < 0 -> Color(0xFFEF4444)
                                            config.latencyMs < pGood -> Color(0xFF10B981)
                                            config.latencyMs < pWarn -> Color(0xFFF59E0B)
                                            else -> Color(0xFFEF4444)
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
                                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    engineMode: EngineMode,
    onEngineModeChange: (EngineMode) -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    accentPreset: AccentPreset,
    onAccentChange: (AccentPreset) -> Unit,
    darkPalette: DarkPalette,
    onDarkPaletteChange: (DarkPalette) -> Unit,
    persianFont: PersianFont,
    onPersianFontChange: (PersianFont) -> Unit,
    englishFont: EnglishFont,
    onEnglishFontChange: (EnglishFont) -> Unit,
    fontScalePct: Int,
    onFontScalePctChange: (Int) -> Unit,
    pingGoodMs: Int,
    pingWarnMs: Int,
    onPingThresholdsChange: (Int, Int) -> Unit,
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

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Protocol Engine", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    engineMode.subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EngineMode.entries.chunked(2).forEach { rowModes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowModes.forEach { mode ->
                                FilterChip(
                                    selected = engineMode == mode,
                                    onClick = { onEngineModeChange(mode) },
                                    label = {
                                        Text(
                                            mode.label,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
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
                Spacer(Modifier.height(12.dp))
                Text("Dark Theme Palette", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DarkPalette.entries.forEach { pal ->
                        FilterChip(
                            selected = darkPalette == pal,
                            onClick = { onDarkPaletteChange(pal) },
                            label = { Text(pal.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.TextFields, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Appearance & Typography", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Spacer(Modifier.height(12.dp))

                Text("Persian Font", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    PersianFont.entries.forEach { pf ->
                        FilterChip(
                            selected = persianFont == pf,
                            onClick = { onPersianFontChange(pf) },
                            label = { Text(pf.label, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("English Font", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EnglishFont.entries.forEach { ef ->
                        FilterChip(
                            selected = englishFont == ef,
                            onClick = { onEnglishFontChange(ef) },
                            label = { Text(ef.label, maxLines = 1) }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Font Size ($fontScalePct%)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NuvixTypography.FONT_SCALE_OPTIONS.forEach { pct ->
                        FilterChip(
                            selected = fontScalePct == pct,
                            onClick = { onFontScalePctChange(pct) },
                            label = { Text("$pct%") }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Live Preview • پیش‌نمایش زنده", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(4.dp))
                        Text("Nuvix VPN • Connected — 142.8 KB/s", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("اتصال پایدار و سریع • پینگ ۴۲ میلی‌ثانیه", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Ping Color Thresholds (Good / Warn)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(Triple(100, 250, "Strict"), Triple(150, 350, "Balanced"), Triple(200, 500, "Relaxed")).forEach { (g, w, label) ->
                        FilterChip(
                            selected = pingGoodMs == g && pingWarnMs == w,
                            onClick = { onPingThresholdsChange(g, w) },
                            label = { Text("$label", maxLines = 1) },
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
