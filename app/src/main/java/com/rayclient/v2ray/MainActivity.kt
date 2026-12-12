package com.rayclient.v2ray

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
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
import com.rayclient.v2ray.parser.V2RayConfigParser
import com.rayclient.v2ray.vpn.TrafficStats
import com.rayclient.v2ray.vpn.V2RayVpnService
import com.rayclient.v2ray.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import libv2ray.Libv2ray

enum class NavTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    SERVERS("Servers", Icons.Rounded.Dns),
    STATS("Statistics", Icons.Rounded.BarChart),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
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
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    accentPreset: AccentPreset,
    onAccentChange: (AccentPreset) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(NavTab.HOME) }
    var configs by remember { mutableStateOf(repo.loadConfigs()) }
    var subscriptions by remember { mutableStateOf(repo.loadSubscriptions()) }
    var selectedId by remember { mutableStateOf(repo.getSelectedId() ?: configs.firstOrNull()?.id) }

    var showAddDialog by remember { mutableStateOf(false) }
    var showSubDialog by remember { mutableStateOf(false) }
    var isTestingPing by remember { mutableStateOf(false) }
    var isUpdatingSubs by remember { mutableStateOf(false) }
    var exitLocation by remember { mutableStateOf<ExitLocation?>(null) }
    var leakReport by remember { mutableStateOf(LeakTestReport()) }
    var isRunningLeakTest by remember { mutableStateOf(false) }

    val vpnState by V2RayVpnService.vpnState.collectAsState()
    val statusMsg by V2RayVpnService.statusMessage.collectAsState()
    val trafficStats by V2RayVpnService.trafficStats.collectAsState()
    val connectedSinceMs by V2RayVpnService.connectedSinceMs.collectAsState()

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

    fun startVpnService(config: V2RayConfig) {
        val intent = Intent(context, V2RayVpnService::class.java).apply {
            action = V2RayVpnService.ACTION_CONNECT
            putExtra(V2RayVpnService.EXTRA_XRAY_JSON, config.xrayJson)
            putExtra(V2RayVpnService.EXTRA_REMARK, config.remark)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val active = configs.find { it.id == selectedId }
            if (active != null) startVpnService(active)
        } else {
            Toast.makeText(context, "VPN permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleConnection() {
        if (vpnState == VpnState.CONNECTED || vpnState == VpnState.CONNECTING) {
            val intent = Intent(context, V2RayVpnService::class.java).apply {
                action = V2RayVpnService.ACTION_DISCONNECT
            }
            context.startService(intent)
        } else {
            val active = configs.find { it.id == selectedId }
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

    fun importText(text: String) {
        val parsed = V2RayConfigParser.parseMultiple(text)
        if (parsed.isEmpty()) {
            Toast.makeText(context, "No valid vless/vmess/trojan/ss config found", Toast.LENGTH_SHORT).show()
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

    fun testAllPings() {
        if (configs.isEmpty() || isTestingPing) return
        isTestingPing = true
        scope.launch(Dispatchers.IO) {
            Libv2ray.initCoreEnv(context.filesDir.absolutePath, "")
            val tested = configs.map { cfg ->
                val delayMs = try {
                    Libv2ray.measureOutboundDelay(cfg.xrayJson, "https://www.gstatic.com/generate_204")
                } catch (_: Exception) {
                    -1L
                }
                cfg.copy(latencyMs = delayMs)
            }
            withContext(Dispatchers.Main) {
                configs = tested
                repo.saveConfigs(tested)
                isTestingPing = false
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

    val activeConfig = configs.find { it.id == selectedId }

    Scaffold(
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
                    if (currentTab == NavTab.SERVERS) {
                        IconButton(onClick = { testAllPings() }, enabled = !isTestingPing) {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = "Test Ping")
                        }
                        IconButton(onClick = { showSubDialog = true }) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = "Subscriptions")
                        }
                        IconButton(onClick = { importFromClipboard() }) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = "Import Clipboard")
                        }
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add Config")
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
                    isTestingPing = isTestingPing,
                    onToggleConnect = { toggleConnection() },
                    onSelectServerClick = { currentTab = NavTab.SERVERS },
                    onPingClick = { testAllPings() },
                    onRunLeakTest = { runLeakTest() }
                )
                NavTab.SERVERS -> ServersScreen(
                    configs = configs,
                    selectedId = selectedId,
                    isTestingPing = isTestingPing,
                    onSelect = {
                        selectedId = it.id
                        repo.setSelectedId(it.id)
                    },
                    onDelete = { cfg ->
                        val updated = configs.filterNot { it.id == cfg.id }
                        configs = updated
                        repo.saveConfigs(updated)
                        if (selectedId == cfg.id) {
                            selectedId = updated.firstOrNull()?.id
                            repo.setSelectedId(selectedId)
                        }
                    },
                    onOpenSubs = { showSubDialog = true },
                    onImportClipboard = { importFromClipboard() },
                    onOpenAdd = { showAddDialog = true },
                    onTestAll = { testAllPings() }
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
                    label = { Text("vless://, vmess://, trojan://, ss:// or JSON") },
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
fun DashboardScreen(
    vpnState: VpnState,
    statusMsg: String,
    activeConfig: V2RayConfig?,
    exitLocation: ExitLocation?,
    leakReport: LeakTestReport,
    isRunningLeakTest: Boolean,
    stats: TrafficStats,
    elapsedSeconds: Long,
    isTestingPing: Boolean,
    onToggleConnect: () -> Unit,
    onSelectServerClick: () -> Unit,
    onPingClick: () -> Unit,
    onRunLeakTest: () -> Unit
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
        // One UI style Hero Header Card
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 26.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = stateColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = when (vpnState) {
                            VpnState.CONNECTED -> "Protected • Connected"
                            VpnState.CONNECTING -> "Establishing Tunnel..."
                            VpnState.ERROR -> "Connection Error"
                            VpnState.DISCONNECTED -> "Not Connected"
                        },
                        color = stateColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                Spacer(Modifier.height(22.dp))

                // Animated Hero Connect / Disconnect Button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(176.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(164.dp)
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
                            .size(134.dp)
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
                                        modifier = Modifier.size(38.dp)
                                    )
                                } else {
                                    Icon(
                                        Icons.Rounded.PowerSettingsNew,
                                        contentDescription = "Toggle VPN",
                                        tint = Color.White,
                                        modifier = Modifier.size(44.dp)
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

                Spacer(Modifier.height(16.dp))

                Text(
                    text = if (vpnState == VpnState.ERROR) statusMsg else formatDuration(elapsedSeconds),
                    fontSize = if (vpnState == VpnState.ERROR) 12.sp else 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (vpnState == VpnState.ERROR) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Active Server Card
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
                        Icon(
                            Icons.Rounded.Dns,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeConfig?.remark ?: "No Server Selected",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isConnected && exitLocation != null -> "${exitLocation.flagEmoji} ${exitLocation.countryName} • ${exitLocation.ip}"
                            isConnected -> "Detecting exit location..."
                            activeConfig != null -> "${activeConfig.protocol} • ${activeConfig.address}:${activeConfig.port}"
                            else -> "Tap to choose or add a server"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (activeConfig != null) {
                    TextButton(onClick = onPingClick, enabled = !isTestingPing) {
                        val lat = activeConfig.latencyMs
                        val pingLabel = when {
                            isTestingPing -> "..."
                            lat == null -> "Ping"
                            lat < 0 -> "Timeout"
                            else -> "$lat ms"
                        }
                        Text(pingLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Live Speed & Usage Grid (2x2 One UI Cards)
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
                title = "Duration",
                value = formatDuration(elapsedSeconds),
                icon = Icons.Rounded.Timer,
                accent = Color(0xFFA78BFA),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(14.dp))

        IpLeakProtectionCard(
            report = leakReport,
            isRunning = isRunningLeakTest,
            onRunTest = onRunLeakTest
        )
    }
}

@Composable
fun IpLeakProtectionCard(
    report: LeakTestReport,
    isRunning: Boolean,
    onRunTest: () -> Unit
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
                Text("IP Leak Protection", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (report.privacyScore != null) {
                    val scoreColor = when {
                        report.privacyScore >= 80 -> Color(0xFF10B981)
                        report.privacyScore >= 50 -> Color(0xFFF59E0B)
                        else -> Color(0xFFEF4444)
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = scoreColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "Privacy Status: ${report.privacyScore}/100",
                            color = scoreColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            LeakStatusRow("IPv4", report.ipv4Status, report.ipv4Detail)
            LeakStatusRow("IPv6", report.ipv6Status, report.ipv6Detail)
            LeakStatusRow("DNS", report.dnsStatus, report.dnsDetail)
            LeakStatusRow("WebRTC", report.webrtcStatus, report.webrtcDetail)

            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Public IP", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(report.publicIp, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Proxy Detection", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                Text(
                    report.proxyDetection,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = onRunTest,
                enabled = !isRunning,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isRunning) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Testing Tunnel...")
                } else {
                    Text("Run Leak Test", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun LeakStatusRow(label: String, status: LeakStatus, detail: String) {
    val (badge, color) = when (status) {
        LeakStatus.PROTECTED -> "Protected" to Color(0xFF10B981)
        LeakStatus.LEAKED -> "Leaked" to Color(0xFFEF4444)
        LeakStatus.UNCERTAIN -> "Uncertain" to Color(0xFFF59E0B)
        LeakStatus.NOT_TESTED -> "Not Tested" to Color(0xFF94A3B8)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(8.dp))
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.width(64.dp))
        Text(
            text = badge,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            modifier = Modifier.width(78.dp)
        )
        Text(
            text = detail,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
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
    selectedId: String?,
    isTestingPing: Boolean,
    onSelect: (V2RayConfig) -> Unit,
    onDelete: (V2RayConfig) -> Unit,
    onOpenSubs: () -> Unit,
    onImportClipboard: () -> Unit,
    onOpenAdd: () -> Unit,
    onTestAll: () -> Unit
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
                    "Import a subscription link or paste a config to get started.",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = onOpenSubs, shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Subscription Link")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onImportClipboard, shape = RoundedCornerShape(16.dp)) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Import from Clipboard")
                }
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onOpenAdd) {
                    Text("Paste Config Manually")
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${configs.size} Servers",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    TextButton(onClick = onTestAll, enabled = !isTestingPing) {
                        Text(if (isTestingPing) "Testing..." else "Ping All")
                    }
                }
            }
            items(configs, key = { it.id }) { config ->
                val isSelected = config.id == selectedId
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(config) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = config.protocol,
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = config.remark,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${config.address}:${config.port}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (config.latencyMs != null) {
                            val pingText = if (config.latencyMs >= 0) "${config.latencyMs} ms" else "Timeout"
                            val pingColor = when {
                                config.latencyMs < 0 -> Color(0xFFEF4444)
                                config.latencyMs < 300 -> Color(0xFF10B981)
                                else -> Color(0xFFF59E0B)
                            }
                            Text(
                                text = pingText,
                                color = pingColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                        IconButton(onClick = { onDelete(config) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color.Gray)
                        }
                    }
                }
            }
        }
    }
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

        // Theme Mode Card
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

        // Material You Dynamic Color & Accent Color Card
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

        // Subscriptions shortcut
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

        // About Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Nuvix VPN v1.2.0", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(
                    "Material You • One UI Inspired • Home Widget Ready",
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

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024) return String.format("%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format("%.2f GB", gb)
}
