package com.rayclient.v2ray

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.provider.OpenableColumns
import ai.bongotech.bongovpn.BongoVpn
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.data.ConfigRepository
import com.rayclient.v2ray.data.SubscriptionFetcher
import com.rayclient.v2ray.model.AccentPreset
import com.rayclient.v2ray.model.SubscriptionItem
import com.rayclient.v2ray.model.ThemeMode
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.net.ExitLocation
import com.rayclient.v2ray.net.LeakStatus
import com.rayclient.v2ray.net.LeakTestReport
import com.rayclient.v2ray.net.PrivacyLeakTester
import com.rayclient.v2ray.parser.NpvContainerParser
import com.rayclient.v2ray.parser.NpvImportResult
import com.rayclient.v2ray.parser.V2RayConfigParser
import java.net.InetSocketAddress
import java.net.Socket
import com.rayclient.v2ray.ui.ConfigEditorScreen
import com.rayclient.v2ray.vpn.ConnectionQuality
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
    STATS("Statistics", Icons.Rounded.BarChart),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    private lateinit var bongoVpn: BongoVpn
    private var incomingUriState by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bongoVpn = BongoVpn(this)
        incomingUriState = extractIncomingUri(intent)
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
                        bongoVpn = bongoVpn,
                        incomingUri = incomingUriState,
                        onIncomingUriConsumed = { incomingUriState = null },
                        repo = repo,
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingUri(intent)?.let { uri ->
            incomingUriState = uri
        }
    }

    private fun extractIncomingUri(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
            else -> null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuvixApp(
    bongoVpn: BongoVpn,
    incomingUri: Uri?,
    onIncomingUriConsumed: () -> Unit,
    repo: ConfigRepository,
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
    var showLeakDetailsScreen by remember { mutableStateOf(false) }

    var configs by remember { mutableStateOf(repo.loadConfigs()) }
    var subscriptions by remember { mutableStateOf(repo.loadSubscriptions()) }
    var selectedId by remember { mutableStateOf(repo.getSelectedId() ?: configs.firstOrNull()?.id) }

    var showAddSheet by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showSubDialog by remember { mutableStateOf(false) }
    var editingConfig by remember { mutableStateOf<V2RayConfig?>(null) }
    var pendingLockedNpv by remember { mutableStateOf<NpvImportResult.NeedsPassword?>(null) }
    var npvPasswordError by remember { mutableStateOf<String?>(null) }
    var activeEngine by remember { mutableStateOf("XRAY") }
    var pendingOvpnAuthConfig by remember { mutableStateOf<V2RayConfig?>(null) }
    var showOvpnLogsDialog by remember { mutableStateOf(false) }
    val ovpnLogs by V2RayVpnService.ovpnLogs.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var protocolFilter by remember { mutableStateOf("ALL") }
    var sortMode by remember { mutableStateOf("DEFAULT") }

    var isTestingPing by remember { mutableStateOf(false) }
    var testingIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pingCompleted by remember { mutableIntStateOf(0) }
    var pingTotal by remember { mutableIntStateOf(0) }
    var pingAllJob by remember { mutableStateOf<Job?>(null) }
    var isUpdatingSubs by remember { mutableStateOf(false) }
    var exitLocation by remember { mutableStateOf<ExitLocation?>(null) }
    var leakReport by remember { mutableStateOf(LeakTestReport()) }
    var isRunningLeakTest by remember { mutableStateOf(false) }

    val vpnState by V2RayVpnService.vpnState.collectAsState()
    val statusMsg by V2RayVpnService.statusMessage.collectAsState()
    val trafficStats by V2RayVpnService.trafficStats.collectAsState()
    val connectedSinceMs by V2RayVpnService.connectedSinceMs.collectAsState()
    val lastConnectedAtMs by V2RayVpnService.lastConnectedAtMs.collectAsState()
    val liveLatencyMs by V2RayVpnService.liveLatencyMs.collectAsState()
    val connectionQuality by V2RayVpnService.connectionQuality.collectAsState()

    LaunchedEffect(vpnState, selectedId) {
        if (vpnState == VpnState.CONNECTED) {
            delay(800)
            val loc = withContext(Dispatchers.IO) { PrivacyLeakTester.fetchExitLocation() }
            exitLocation = loc
        } else if (vpnState == VpnState.DISCONNECTED || vpnState == VpnState.ERROR) {
            exitLocation = null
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

    DisposableEffect(bongoVpn) {
        bongoVpn.setVpnListener(object : BongoVpn.VpnListener {
            override fun onVpnConnected() {
                V2RayVpnService.appendOvpnLog("CONNECTED: OpenVPN tunnel established")
                V2RayVpnService.setExternalState(VpnState.CONNECTED, "Connected (OpenVPN)")
            }
            override fun onVpnStopped() {
                V2RayVpnService.appendOvpnLog("STOPPED: OpenVPN disconnected")
                if (activeEngine == "OVPN") {
                    V2RayVpnService.setExternalState(VpnState.DISCONNECTED, "Disconnected")
                }
            }
            override fun onStatusUpdate(status: String) {
                V2RayVpnService.appendOvpnLog("STATUS: $status")
                if (activeEngine == "OVPN" && V2RayVpnService.vpnState.value != VpnState.CONNECTED) {
                    V2RayVpnService.setExternalState(VpnState.CONNECTING, status)
                }
            }
            override fun onError(errorMessage: String) {
                V2RayVpnService.appendOvpnLog("ERROR: $errorMessage")
                if (activeEngine == "OVPN") {
                    V2RayVpnService.setExternalState(VpnState.ERROR, errorMessage)
                    val lower = errorMessage.lowercase()
                    if (lower.contains("auth") || lower.contains("username") || lower.contains("password")) {
                        val activeCfg = configs.find { it.id == selectedId }
                        if (activeCfg != null && activeCfg.protocol == "OVPN") {
                            pendingOvpnAuthConfig = activeCfg
                        }
                    }
                }
            }
            override fun onSpeedUpdate(downloadBytes: Long, uploadBytes: Long, downloadSpeed: Long, uploadSpeed: Long) {
                if (activeEngine == "OVPN") {
                    V2RayVpnService.updateExternalTraffic(downloadSpeed, uploadSpeed, downloadBytes, uploadBytes)
                }
            }
        })
        onDispose { }
    }

    var vpnPermTrigger by remember { mutableIntStateOf(0) }
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            vpnPermTrigger++
        } else {
            Toast.makeText(context, "VPN permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    fun startVpnService(config: V2RayConfig) {
        scope.launch {
            if (config.protocol == "OVPN") {
                if (activeEngine == "XRAY" && (vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING)) {
                    context.startService(Intent(context, V2RayVpnService::class.java).apply {
                        action = V2RayVpnService.ACTION_DISCONNECT
                    })
                    var waited = 0
                    while (V2RayVpnService.vpnState.value != VpnState.DISCONNECTED && waited < 1500) {
                        delay(100)
                        waited += 100
                    }
                } else if (activeEngine == "OVPN" && (vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING)) {
                    runCatching { bongoVpn.stopVpn() }
                    delay(500)
                }
                activeEngine = "OVPN"
                V2RayVpnService.clearOvpnLogs()
                V2RayVpnService.appendOvpnLog("Attaching profile: ${config.remark} (${config.address}:${config.port} ${config.transport})")
                V2RayVpnService.setExternalState(VpnState.CONNECTING, "Starting OpenVPN...", config.remark)
                try {
                    bongoVpn.attachFromString(config.rawUri, config.ovpnUsername, config.ovpnPassword)
                    val prepareIntent = VpnService.prepare(context)
                    if (prepareIntent == null || bongoVpn.hasVpnPermission()) {
                        V2RayVpnService.appendOvpnLog("Starting OpenVPN engine...")
                        bongoVpn.startVpn()
                    } else {
                        V2RayVpnService.appendOvpnLog("Requesting VPN permission...")
                        vpnPermissionLauncher.launch(prepareIntent)
                    }
                } catch (e: Exception) {
                    val msg = e.message ?: "Failed to start OpenVPN"
                    V2RayVpnService.appendOvpnLog("EXCEPTION: $msg")
                    V2RayVpnService.setExternalState(VpnState.ERROR, msg)
                }
            } else {
                if (config.xrayJson.isBlank()) {
                    Toast.makeText(context, "Config has no valid tunnel payload", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                if (activeEngine == "OVPN" && (vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING)) {
                    runCatching { bongoVpn.stopVpn() }
                    delay(600)
                }
                activeEngine = "XRAY"
                val intent = Intent(context, V2RayVpnService::class.java).apply {
                    action = V2RayVpnService.ACTION_CONNECT
                    putExtra(V2RayVpnService.EXTRA_XRAY_JSON, config.xrayJson)
                    putExtra(V2RayVpnService.EXTRA_REMARK, config.remark)
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }



    LaunchedEffect(vpnPermTrigger) {
        if (vpnPermTrigger > 0) {
            configs.find { it.id == selectedId }?.let { startVpnService(it) }
        }
    }

    fun toggleConnection(targetConfig: V2RayConfig? = null) {
        val switchingServer = targetConfig != null && targetConfig.id != selectedId
        if (targetConfig != null) {
            selectedId = targetConfig.id
            repo.setSelectedId(targetConfig.id)
        }
        if ((vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING) && !switchingServer) {
            if (activeEngine == "OVPN") {
                runCatching { bongoVpn.stopVpn() }
                V2RayVpnService.setExternalState(VpnState.DISCONNECTED, "Disconnected")
            } else {
                val intent = Intent(context, V2RayVpnService::class.java).apply {
                    action = V2RayVpnService.ACTION_DISCONNECT
                }
                context.startService(intent)
            }
        } else {
            val active = targetConfig ?: configs.find { it.id == selectedId }
            if (active == null) {
                currentTab = NavTab.SERVERS
                Toast.makeText(context, "Please add or select a server first", Toast.LENGTH_SHORT).show()
                return
            }
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                startVpnService(active)
            }
        }
    }

    fun importText(text: String, fileName: String = "") {
        val parsed = V2RayConfigParser.parseMultiple(text, fileName)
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

    fun addImportedConfigs(parsed: List<V2RayConfig>) {
        if (parsed.isEmpty()) return
        val updated = configs + parsed
        configs = updated
        repo.saveConfigs(updated)
        if (selectedId == null) {
            selectedId = parsed.first().id
            repo.setSelectedId(selectedId)
        }
        Toast.makeText(context, "Imported ${parsed.size} server(s)", Toast.LENGTH_SHORT).show()
    }

    fun importFromUri(uri: Uri, navigateToServers: Boolean = false) {
        try {
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Imported"
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx) ?: displayName
                    }
                }
            }
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            if (bytes.isEmpty()) {
                Toast.makeText(context, "Selected file is empty", Toast.LENGTH_SHORT).show()
                return
            }
            val text = bytes.toString(Charsets.UTF_8)
            if (NpvContainerParser.isNpvFile(displayName, text)) {
                when (val res = NpvContainerParser.inspectAndParse(displayName, bytes)) {
                    is NpvImportResult.Success -> {
                        addImportedConfigs(res.configs)
                        if (navigateToServers) currentTab = NavTab.SERVERS
                    }
                    is NpvImportResult.NeedsPassword -> {
                        npvPasswordError = null
                        pendingLockedNpv = res
                        if (navigateToServers) currentTab = NavTab.SERVERS
                    }
                    is NpvImportResult.Error -> {
                        Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                val parsed = V2RayConfigParser.parseMultiple(text, displayName)
                if (parsed.isEmpty()) {
                    Toast.makeText(context, "Unsupported or invalid config file ($displayName)", Toast.LENGTH_LONG).show()
                } else {
                    addImportedConfigs(parsed)
                    selectedId = parsed.first().id
                    repo.setSelectedId(selectedId)
                    if (navigateToServers) {
                        currentTab = NavTab.SERVERS
                        scope.launch {
                            val res = snackbarHostState.showSnackbar(
                                message = "Imported ${parsed.first().remark}",
                                actionLabel = "Connect",
                                duration = SnackbarDuration.Long
                            )
                            if (res == SnackbarResult.ActionPerformed) {
                                toggleConnection(parsed.first())
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Failed to read file: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            importFromUri(incomingUri, navigateToServers = true)
            onIncomingUriConsumed()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            importFromUri(uri, navigateToServers = false)
        }
    }

    fun importFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
        if (clipText.isNullOrBlank()) {
            Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
            return
        }
        if (clipText.startsWith("http://", ignoreCase = true) || clipText.startsWith("https://", ignoreCase = true)) {
            showSubDialog = true
            Toast.makeText(context, "Subscription URL detected", Toast.LENGTH_SHORT).show()
            return
        }
        importText(clipText)
    }

    fun addSubscription(name: String, url: String) {
        if (url.isBlank()) return
        isUpdatingSubs = true
        val sub = SubscriptionItem(
            name = name.ifBlank { "Subscription ${subscriptions.size + 1}" },
            url = url.trim()
        )
        scope.launch(Dispatchers.IO) {
            try {
                val fetched = SubscriptionFetcher.fetchConfigs(sub.url, sub.id)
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
            Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
            val delayMs: Long? = if (target.protocol == "OVPN") {
                if (target.transport.contains("TCP", true)) {
                    withTimeoutOrNull(3000L) {
                        try {
                            val start = System.currentTimeMillis()
                            Socket().use { s ->
                                s.connect(InetSocketAddress(target.address, target.port), 2500)
                            }
                            (System.currentTimeMillis() - start).coerceAtLeast(1L)
                        } catch (_: Exception) {
                            -1L
                        }
                    } ?: -1L
                } else {
                    null
                }
            } else if (target.xrayJson.isBlank()) {
                null
            } else {
                withTimeoutOrNull(3000L) {
                    try {
                        Libv2ray.measureOutboundDelay(target.xrayJson, "https://www.gstatic.com/generate_204")
                    } catch (_: Exception) {
                        -1L
                    }
                } ?: -1L
            }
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

    fun testAllPings() {
        if (configs.isEmpty()) return
        if (isTestingPing) {
            cancelPingAll()
            return
        }
        isTestingPing = true
        val snapshot = configs
        testingIds = snapshot.map { it.id }.toSet()
        pingCompleted = 0
        pingTotal = snapshot.size

        pingAllJob = scope.launch(Dispatchers.IO) {
            Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
            val sem = Semaphore(6)
            try {
                coroutineScope {
                    snapshot.map { cfg ->
                        async {
                            sem.withPermit {
                                val delayMs: Long? = if (cfg.protocol == "OVPN") {
                                    if (cfg.transport.contains("TCP", true)) {
                                        withTimeoutOrNull(3000L) {
                                            try {
                                                val start = System.currentTimeMillis()
                                                Socket().use { s ->
                                                    s.connect(InetSocketAddress(cfg.address, cfg.port), 2500)
                                                }
                                                (System.currentTimeMillis() - start).coerceAtLeast(1L)
                                            } catch (_: Exception) {
                                                -1L
                                            }
                                        } ?: -1L
                                    } else {
                                        null
                                    }
                                } else if (cfg.xrayJson.isBlank()) {
                                    null
                                } else {
                                    withTimeoutOrNull(3000L) {
                                        try {
                                            Libv2ray.measureOutboundDelay(cfg.xrayJson, "https://www.gstatic.com/generate_204")
                                        } catch (_: Exception) {
                                            -1L
                                        }
                                    } ?: -1L
                                }
                                withContext(Dispatchers.Main) {
                                    configs = configs.map {
                                        if (it.id == cfg.id) it.copy(latencyMs = delayMs) else it
                                    }
                                    testingIds = testingIds - cfg.id
                                    pingCompleted++
                                }
                            }
                        }
                    }.awaitAll()
                }
            } finally {
                withContext(Dispatchers.Main) {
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

    fun removeDeadServers() {
        val previous = configs
        val prevSelected = selectedId
        val updated = configs.filterNot { it.latencyMs != null && it.latencyMs < 0 }
        if (updated.size == configs.size) return
        val removedCount = configs.size - updated.size
        configs = updated
        repo.saveConfigs(updated)
        if (selectedId != null && updated.none { it.id == selectedId }) {
            selectedId = updated.firstOrNull()?.id
            repo.setSelectedId(selectedId)
        }
        scope.launch {
            val res = snackbarHostState.showSnackbar(
                message = "Removed $removedCount timed-out server(s)",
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

    fun runLeakTest() {
        if (isRunningLeakTest) return
        isRunningLeakTest = true
        scope.launch(Dispatchers.IO) {
            val report = PrivacyLeakTester.runFullLeakTest(vpnState == VpnState.CONNECTED)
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
                    startVpnService(updatedCfg)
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

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.nuvix_logo),
                            contentDescription = "Nuvix VPN",
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Nuvix VPN",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
                    if (currentTab == NavTab.SERVERS && configs.isNotEmpty()) {
                        IconButton(onClick = {
                            showSearchBar = !showSearchBar
                            if (!showSearchBar) searchQuery = ""
                        }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search")
                        }
                        IconButton(onClick = { testAllPings() }, enabled = !isTestingPing) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = "Ping All")
                        }
                        IconButton(onClick = { showAddSheet = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add")
                        }
                    }
                }
            )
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
                    statusMsg = statusMsg,
                    activeConfig = activeConfig,
                    exitLocation = exitLocation,
                    leakReport = leakReport,
                    isRunningLeakTest = isRunningLeakTest,
                    stats = trafficStats,
                    elapsedSeconds = elapsedSeconds,
                    lastConnectedAtMs = lastConnectedAtMs,
                    liveLatencyMs = liveLatencyMs,
                    connectionQuality = connectionQuality,
                    isTestingPing = isTestingPing,
                    onToggleConnect = { toggleConnection() },
                    onSelectServerClick = { currentTab = NavTab.SERVERS },
                    onPingClick = { testAllPings() },
                    onRunLeakTest = { runLeakTest() },
                    onViewLeakDetails = { showLeakDetailsScreen = true },
                    onViewOvpnLogs = if (activeConfig?.protocol == "OVPN" || ovpnLogs.isNotEmpty()) { { showOvpnLogsDialog = true } } else null
                )
                NavTab.SERVERS -> ServersScreen(
                    configs = configs,
                    subscriptions = subscriptions,
                    selectedId = selectedId,
                    vpnState = vpnState,
                    searchQuery = searchQuery,
                    showSearchBar = showSearchBar,
                    protocolFilter = protocolFilter,
                    sortMode = sortMode,
                    isTestingPing = isTestingPing,
                    testingIds = testingIds,
                    pingCompleted = pingCompleted,
                    pingTotal = pingTotal,
                    onSearchChange = { searchQuery = it },
                    onProtocolFilterChange = { protocolFilter = it },
                    onSortModeChange = { sortMode = it },
                    onCancelPingAll = { cancelPingAll() },
                    onSelect = {
                        selectedId = it.id
                        repo.setSelectedId(it.id)
                    },
                    onQuickConnect = { toggleConnection(it) },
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
                    onRemoveDead = { removeDeadServers() },
                    onOpenSubs = { showSubDialog = true },
                    onImportClipboard = { importFromClipboard() },
                    onImportFile = { filePickerLauncher.launch(arrayOf("*/*")) },
                    onOpenAdd = { showAddDialog = true }
                )
                NavTab.STATS -> StatisticsScreen(
                    vpnState = vpnState,
                    activeConfig = activeConfig,
                    stats = trafficStats,
                    elapsedSeconds = elapsedSeconds,
                    totalServers = configs.size,
                    totalSubs = subscriptions.size
                )
                NavTab.SETTINGS -> SettingsScreen(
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
                SheetOptionRow(Icons.Rounded.Add, "Paste Config Manually") {
                    showAddSheet = false
                    showAddDialog = true
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (pendingOvpnAuthConfig != null) {
        val targetCfg = pendingOvpnAuthConfig!!
        var userInput by remember(targetCfg.id) { mutableStateOf(targetCfg.ovpnUsername) }
        var passInput by remember(targetCfg.id) { mutableStateOf(targetCfg.ovpnPassword) }
        var showPass by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pendingOvpnAuthConfig = null },
            shape = RoundedCornerShape(28.dp),
            title = { Text("OpenVPN Authentication", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${targetCfg.remark} requires a username and password.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                    OutlinedTextField(
                        value = userInput,
                        onValueChange = { userInput = it },
                        label = { Text("Username") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = passInput,
                        onValueChange = { passInput = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(
                                    imageVector = if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = userInput.isNotBlank() || passInput.isNotBlank(),
                    onClick = {
                        val updatedCfg = targetCfg.copy(
                            ovpnUsername = userInput.trim(),
                            ovpnPassword = passInput
                        )
                        val updatedList = configs.map { if (it.id == updatedCfg.id) updatedCfg else it }
                        configs = updatedList
                        repo.saveConfigs(updatedList)
                        pendingOvpnAuthConfig = null
                        startVpnService(updatedCfg)
                    }
                ) {
                    Text("Save & Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingOvpnAuthConfig = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showOvpnLogsDialog) {
        AlertDialog(
            onDismissRequest = { showOvpnLogsDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("OpenVPN Connection Log", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (ovpnLogs.isEmpty()) {
                        Text("No OpenVPN logs yet.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    } else {
                        ovpnLogs.forEach { line ->
                            Text(line, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(android.content.ClipData.newPlainText("OpenVPN Logs", ovpnLogs.joinToString("\n")))
                    Toast.makeText(context, "Logs copied", Toast.LENGTH_SHORT).show()
                }) {
                    Text("Copy")
                }
            },
            dismissButton = {
                TextButton(onClick = { showOvpnLogsDialog = false }) {
                    Text("Close")
                }
            }
        )
    }

    if (pendingLockedNpv != null) {
        val locked = pendingLockedNpv!!
        var passwordInput by remember(locked.fileName) { mutableStateOf("") }
        var showPass by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                pendingLockedNpv = null
                npvPasswordError = null
            },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Protected ${locked.fileType} File", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = locked.hint.ifBlank { "Enter the password or unlock code for ${locked.fileName}." },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            npvPasswordError = null
                        },
                        label = { Text("Password / Unlock Code") },
                        singleLine = true,
                        isError = npvPasswordError != null,
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(
                                    imageVector = if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (npvPasswordError != null) {
                        Text(
                            text = npvPasswordError!!,
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    when (val res = NpvContainerParser.decryptWithPassword(
                        fileType = locked.fileType,
                        fileName = locked.fileName,
                        rawBytes = locked.rawBytes,
                        password = passwordInput
                    )) {
                        is NpvImportResult.Success -> {
                            addImportedConfigs(res.configs)
                            pendingLockedNpv = null
                            npvPasswordError = null
                        }
                        is NpvImportResult.Error -> {
                            npvPasswordError = res.message
                        }
                        is NpvImportResult.NeedsPassword -> {
                            npvPasswordError = "Password required."
                        }
                    }
                }) {
                    Text("Unlock & Import")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingLockedNpv = null
                    npvPasswordError = null
                }) {
                    Text("Cancel")
                }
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
                    label = { Text("vless://, vmess://, trojan://, ss://, socks5://, wg://, .ovpn or JSON") },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                )
            },
            confirmButton = {
                Button(onClick = {
                    importText(textInput)
                    showAddDialog = false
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
                        addSubscription(subName, subUrl)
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
    statusMsg: String,
    activeConfig: V2RayConfig?,
    exitLocation: ExitLocation?,
    leakReport: LeakTestReport,
    isRunningLeakTest: Boolean,
    stats: TrafficStats,
    elapsedSeconds: Long,
    lastConnectedAtMs: Long,
    liveLatencyMs: Long?,
    connectionQuality: ConnectionQuality,
    isTestingPing: Boolean,
    onToggleConnect: () -> Unit,
    onSelectServerClick: () -> Unit,
    onPingClick: () -> Unit,
    onRunLeakTest: () -> Unit,
    onViewLeakDetails: () -> Unit,
    onViewOvpnLogs: (() -> Unit)? = null
) {
    val isConnected = vpnState == VpnState.CONNECTED
    val isConnecting = vpnState == VpnState.CONNECTING

    val stateColor by animateColorAsState(
        targetValue = when (vpnState) {
            VpnState.CONNECTED -> Color(0xFF10B981)
            VpnState.CONNECTING -> Color(0xFFF59E0B)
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

                Spacer(Modifier.height(20.dp))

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

                Text(
                    text = if (vpnState == VpnState.ERROR) statusMsg else formatDuration(elapsedSeconds),
                    fontSize = if (vpnState == VpnState.ERROR) 12.sp else 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (vpnState == VpnState.ERROR) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (lastConnectedAtMs > 0L && !isConnected) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Last connection: ${formatTimeShort(lastConnectedAtMs)}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                    )
                }
                if (onViewOvpnLogs != null) {
                    TextButton(onClick = onViewOvpnLogs) {
                        Text("View OpenVPN Log", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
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

        // Live Speed & Usage Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Download",
                value = "${formatBytes(stats.rxSpeedBps)}/s",
                icon = Icons.Rounded.ArrowDownward,
                accent = Color(0xFF10B981),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Upload",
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
                title = "Data Used",
                value = formatBytes(stats.txBytes + stats.rxBytes),
                icon = Icons.Rounded.DataUsage,
                accent = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Server Latency",
                value = when {
                    isConnected && liveLatencyMs != null -> "$liveLatencyMs ms"
                    activeConfig?.latencyMs != null && activeConfig.latencyMs >= 0 -> "${activeConfig.latencyMs} ms"
                    else -> "-"
                },
                icon = Icons.Rounded.Speed,
                accent = Color(0xFFA78BFA),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(14.dp))

        PrivacyLeakCard(
            report = leakReport,
            isRunning = isRunningLeakTest,
            onRunTest = onRunLeakTest,
            onViewDetails = onViewLeakDetails
        )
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
fun ServersScreen(
    configs: List<V2RayConfig>,
    subscriptions: List<SubscriptionItem>,
    selectedId: String?,
    vpnState: VpnState,
    searchQuery: String,
    showSearchBar: Boolean,
    protocolFilter: String,
    sortMode: String,
    isTestingPing: Boolean,
    testingIds: Set<String>,
    pingCompleted: Int,
    pingTotal: Int,
    onSearchChange: (String) -> Unit,
    onProtocolFilterChange: (String) -> Unit,
    onSortModeChange: (String) -> Unit,
    onCancelPingAll: () -> Unit,
    onSelect: (V2RayConfig) -> Unit,
    onQuickConnect: (V2RayConfig) -> Unit,
    onTestSingle: (V2RayConfig) -> Unit,
    onEdit: (V2RayConfig) -> Unit,
    onCopy: (V2RayConfig) -> Unit,
    onShare: (V2RayConfig) -> Unit,
    onDelete: (V2RayConfig) -> Unit,
    onRemoveDead: () -> Unit,
    onOpenSubs: () -> Unit,
    onImportClipboard: () -> Unit,
    onImportFile: () -> Unit,
    onOpenAdd: () -> Unit
) {
    if (configs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text("No Servers Yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Import a subscription link, file, or config to get started.",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = onOpenSubs, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(0.78f)) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Subscription Link")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onImportClipboard, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(0.78f)) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Import from Clipboard")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onImportFile, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth(0.78f)) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Import from File")
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onOpenAdd) {
                    Text("Paste Config Manually")
                }
            }
        }
    } else {
        val protoCounts = remember(configs) {
            configs.groupingBy { it.protocol }.eachCount()
        }
        val availableProtocols = remember(configs) {
            listOf("ALL") + protoCounts.keys.toList()
        }
        val subMap = remember(subscriptions) {
            subscriptions.associateBy({ it.id }, { it.name })
        }
        val deadCount = remember(configs) {
            configs.count { it.latencyMs != null && it.latencyMs < 0 }
        }
        val filtered = remember(configs, searchQuery, protocolFilter, sortMode) {
            configs
                .filter { cfg ->
                    (protocolFilter == "ALL" || cfg.protocol == protocolFilter) &&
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
        }

        var sortMenuExpanded by remember { mutableStateOf(false) }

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
                    val label = if (proto == "ALL") {
                        "All (${configs.size})"
                    } else {
                        "$proto (${protoCounts[proto] ?: 0})"
                    }
                    FilterChip(
                        selected = protocolFilter == proto,
                        onClick = { onProtocolFilterChange(proto) },
                        label = { Text(label, fontSize = 12.sp) }
                    )
                }

                Box {
                    val sortLabel = when (sortMode) {
                        "PING_ASC" -> "Sort: Lowest Ping"
                        "PING_DESC" -> "Sort: Highest Ping"
                        "NAME" -> "Sort: Name"
                        "PROTOCOL" -> "Sort: Protocol"
                        else -> "Sort: Default"
                    }
                    FilterChip(
                        selected = sortMode != "DEFAULT",
                        onClick = { sortMenuExpanded = true },
                        leadingIcon = { Icon(Icons.Rounded.Sort, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(sortLabel, fontSize = 12.sp) }
                    )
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
                                    onSortModeChange(key)
                                }
                            )
                        }
                    }
                }

                if (deadCount > 0) {
                    AssistChip(
                        onClick = onRemoveDead,
                        leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Clean $deadCount Dead", fontSize = 12.sp) }
                    )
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

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { config ->
                    val isSelected = config.id == selectedId
                    val isThisConnected = isSelected && vpnState == VpnState.CONNECTED
                    val isTestingThis = testingIds.contains(config.id)
                    val protoColor = protocolColor(config.protocol)
                    var menuExpanded by remember { mutableStateOf(false) }

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = if (isSelected) BorderStroke(2.dp, if (isThisConnected) Color(0xFF10B981) else MaterialTheme.colorScheme.primary) else null,
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(config) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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

                            // Tappable Single-Server Ping Badge with Loading State
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isTestingThis) { onTestSingle(config) }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                if (isTestingThis) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    val pingText = when {
                                        config.latencyMs == null -> "--"
                                        config.latencyMs < 0 -> "Timeout"
                                        else -> "${config.latencyMs} ms"
                                    }
                                    val pingColor = when {
                                        config.latencyMs == null -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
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

                            // Quick Connect / Switch Icon
                            IconButton(onClick = { onQuickConnect(config) }, modifier = Modifier.size(34.dp)) {
                                Icon(
                                    Icons.Rounded.PowerSettingsNew,
                                    contentDescription = "Quick Connect",
                                    tint = if (isThisConnected) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }

                            // 3-Dot Menu
                            Box {
                                IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "More", modifier = Modifier.size(19.dp))
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Test Ping") },
                                        leadingIcon = { Icon(Icons.Rounded.NetworkCheck, contentDescription = null) },
                                        onClick = {
                                            menuExpanded = false
                                            onTestSingle(config)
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
        }
    }
}

fun protocolColor(protocol: String): Color = when (protocol.uppercase()) {
    "VLESS" -> Color(0xFF3B82F6)
    "VMESS" -> Color(0xFF8B5CF6)
    "TROJAN" -> Color(0xFFEC4899)
    "SS" -> Color(0xFFF59E0B)
    "SOCKS5" -> Color(0xFF14B8A6)
    "WG" -> Color(0xFF10B981)
    "OVPN" -> Color(0xFFF97316)
    "NPVT" -> Color(0xFFE11D48)
    "NPVS" -> Color(0xFF6366F1)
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Session Statistics", fontWeight = FontWeight.Bold, fontSize = 20.sp)

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StatRow("Status", vpnState.name)
                StatRow("Active Server", activeConfig?.remark ?: "None")
                StatRow("Protocol", activeConfig?.protocol ?: "-")
                StatRow("Session Time", formatDuration(elapsedSeconds))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Total Download",
                value = formatBytes(stats.rxBytes),
                icon = Icons.Rounded.ArrowDownward,
                accent = Color(0xFF10B981),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Total Upload",
                value = formatBytes(stats.txBytes),
                icon = Icons.Rounded.ArrowUpward,
                accent = Color(0xFF38BDF8),
                modifier = Modifier.weight(1f)
            )
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text("Library Summary", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                StatRow("Saved Servers", "$totalServers")
                StatRow("Subscriptions", "$totalSubs")
                StatRow("Engine", "Xray-core + hev-socks5-tunnel")
            }
        }
    }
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

        Surface(
            onClick = onOpenSubs,
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.CloudDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Manage Subscriptions", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Add or update subscription links", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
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
                Text("Nuvix VPN v1.3.0", fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
