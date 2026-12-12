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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.rayclient.v2ray.data.ConfigRepository
import com.rayclient.v2ray.data.SubscriptionFetcher
import com.rayclient.v2ray.model.SubscriptionItem
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.parser.V2RayConfigParser
import com.rayclient.v2ray.vpn.TrafficStats
import com.rayclient.v2ray.vpn.V2RayVpnService
import com.rayclient.v2ray.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import libv2ray.Libv2ray

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    secondary = Color(0xFF34D399),
                    background = Color(0xFF0B1120),
                    surface = Color(0xFF162032),
                    onBackground = Color(0xFFF8FAFC),
                    onSurface = Color(0xFFF8FAFC)
                )
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NuvixVpnScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NuvixVpnScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ConfigRepository(context) }

    var configs by remember { mutableStateOf(repo.loadConfigs()) }
    var subscriptions by remember { mutableStateOf(repo.loadSubscriptions()) }
    var selectedId by remember { mutableStateOf(repo.getSelectedId() ?: configs.firstOrNull()?.id) }

    var showAddDialog by remember { mutableStateOf(false) }
    var showSubDialog by remember { mutableStateOf(false) }
    var isTestingPing by remember { mutableStateOf(false) }
    var isUpdatingSubs by remember { mutableStateOf(false) }

    val vpnState by V2RayVpnService.vpnState.collectAsState()
    val statusMsg by V2RayVpnService.statusMessage.collectAsState()
    val trafficStats by V2RayVpnService.trafficStats.collectAsState()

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
                Toast.makeText(context, "Please select or import a config first", Toast.LENGTH_SHORT).show()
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
        Toast.makeText(context, "Imported ${parsed.size} config(s)", Toast.LENGTH_SHORT).show()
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
            Toast.makeText(context, "Subscription URL detected - paste in Subscription dialog", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(context, "Added ${fetched.size} configs from subscription", Toast.LENGTH_SHORT).show()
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
                Toast.makeText(context, "Updated $totalUpdated config(s)", Toast.LENGTH_SHORT).show()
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
                val delay = try {
                    Libv2ray.measureOutboundDelay(cfg.xrayJson, "https://www.gstatic.com/generate_204")
                } catch (_: Exception) {
                    -1L
                }
                cfg.copy(latencyMs = delay)
            }
            withContext(Dispatchers.Main) {
                configs = tested
                repo.saveConfigs(tested)
                isTestingPing = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.nuvix_logo),
                            contentDescription = "Nuvix VPN",
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("Nuvix VPN", fontWeight = FontWeight.Bold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                actions = {
                    IconButton(onClick = { testAllPings() }, enabled = !isTestingPing) {
                        Icon(Icons.Default.NetworkCheck, contentDescription = "Test Ping")
                    }
                    IconButton(onClick = { showSubDialog = true }) {
                        Icon(Icons.Default.CloudDownload, contentDescription = "Subscriptions")
                    }
                    IconButton(onClick = { importFromClipboard() }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Import from Clipboard")
                    }
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add Config")
                    }
                }
            )
        },
        bottomBar = {
            ConnectionBottomBar(
                vpnState = vpnState,
                statusMsg = statusMsg,
                stats = trafficStats,
                onToggle = { toggleConnection() }
            )
        }
    ) { padding ->
        if (configs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        "No configs yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.Gray
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = { showSubDialog = true }) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add Subscription Link")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { importFromClipboard() }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Import from Clipboard")
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { showAddDialog = true }) {
                        Text("Paste Config Manually")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(configs, key = { it.id }) { config ->
                    ConfigCard(
                        config = config,
                        isSelected = config.id == selectedId,
                        onSelect = {
                            selectedId = config.id
                            repo.setSelectedId(config.id)
                        },
                        onDelete = {
                            val updated = configs.filterNot { it.id == config.id }
                            configs = updated
                            repo.saveConfigs(updated)
                            if (selectedId == config.id) {
                                selectedId = updated.firstOrNull()?.id
                                repo.setSelectedId(selectedId)
                            }
                        }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        var textInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Import V2Ray Config") },
            text = {
                OutlinedTextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    label = { Text("vless://, vmess://, trojan://, ss:// or JSON") },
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
            title = { Text("Subscription Links") },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = subName,
                        onValueChange = { subName = it },
                        label = { Text("Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = subUrl,
                        onValueChange = { subUrl = it },
                        label = { Text("https://... subscription URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (subscriptions.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Saved Subscriptions", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            TextButton(
                                onClick = { updateAllSubscriptions() },
                                enabled = !isUpdatingSubs
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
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
                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color.Gray)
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
fun ConfigCard(
    config: V2RayConfig,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() },
        shape = RoundedCornerShape(12.dp),
        border = if (isSelected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = config.protocol,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (config.latencyMs != null) {
                val pingText = if (config.latencyMs >= 0) "${config.latencyMs} ms" else "Timeout"
                val pingColor = when {
                    config.latencyMs < 0 -> Color(0xFFEF4444)
                    config.latencyMs < 300 -> Color(0xFF34D399)
                    else -> Color(0xFFFBBF24)
                }
                Text(
                    text = pingText,
                    color = pingColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Gray)
            }
        }
    }
}

@Composable
fun ConnectionBottomBar(
    vpnState: VpnState,
    statusMsg: String,
    stats: TrafficStats,
    onToggle: () -> Unit
) {
    val isConnected = vpnState == VpnState.CONNECTED
    val isConnecting = vpnState == VpnState.CONNECTING
    val buttonColor = when (vpnState) {
        VpnState.CONNECTED -> Color(0xFF10B981)
        VpnState.CONNECTING -> Color(0xFFF59E0B)
        VpnState.ERROR -> Color(0xFFEF4444)
        VpnState.DISCONNECTED -> MaterialTheme.colorScheme.primary
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 8.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = when (vpnState) {
                        VpnState.CONNECTED -> "Connected"
                        VpnState.CONNECTING -> "Connecting..."
                        VpnState.ERROR -> "Error"
                        VpnState.DISCONNECTED -> "Disconnected"
                    },
                    fontWeight = FontWeight.Bold,
                    color = buttonColor
                )
                Text(
                    text = if (isConnected) {
                        "↑ ${formatBytes(stats.txSpeedBps)}/s  ↓ ${formatBytes(stats.rxSpeedBps)}/s  |  Total: ${formatBytes(stats.txBytes + stats.rxBytes)}"
                    } else {
                        statusMsg
                    },
                    fontSize = 12.sp,
                    color = Color.Gray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FloatingActionButton(
                onClick = onToggle,
                shape = CircleShape,
                containerColor = buttonColor,
                contentColor = Color.White
            ) {
                if (isConnecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = "Connect")
                }
            }
        }
    }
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
