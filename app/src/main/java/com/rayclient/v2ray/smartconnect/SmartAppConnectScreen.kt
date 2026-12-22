package com.rayclient.v2ray.smartconnect

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val smartAppIconCache = LruCache<String, Bitmap>(200)

@Composable
fun SmartAppConnectScreen(
    activeConfigName: String?,
    activeConfigProtocol: String?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { SmartAppConnectManager.init(context) }

    val saved by SmartAppConnectManager.settings.collectAsState()
    val connSource by SmartAppConnectManager.connectionSource.collectAsState()
    val logs by SmartAppConnectManager.logs.collectAsState()

    var hasUsagePermission by remember { mutableStateOf(SmartAppConnectManager.hasUsageAccessPermission(context)) }
    var ignoringBattery by remember { mutableStateOf(SmartAppConnectManager.isIgnoringBatteryOptimizations(context)) }
    var accessibilityEnabled by remember { mutableStateOf(SmartAppConnectManager.isAccessibilityEnabled(context)) }
    var showAppPicker by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsagePermission = SmartAppConnectManager.hasUsageAccessPermission(context)
                ignoringBattery = SmartAppConnectManager.isIgnoringBatteryOptimizations(context)
                accessibilityEnabled = SmartAppConnectManager.isAccessibilityEnabled(context)
                if (SmartAppConnectManager.getSettings(context).enabled && hasUsagePermission) {
                    SmartAppConnectManager.startMonitorService(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var allApps by remember { mutableStateOf<List<SmartAppEntry>>(emptyList()) }
    var loadingApps by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        loadingApps = true
        allApps = SmartAppConnectManager.loadSelectableApps(context)
        loadingApps = false
    }

    val byKey = remember(allApps) { allApps.associateBy { it.selectionKey } }
    val byPkg = remember(allApps) { allApps.associateBy { it.packageName } }
    val selectedEntries = remember(saved.selectedPackages, byKey, byPkg) {
        saved.selectedPackages.map { key ->
            byKey[key]
                ?: byPkg[SmartAppConnectManager.extractPackageName(key)]
                ?: SmartAppEntry(
                    selectionKey = key,
                    packageName = SmartAppConnectManager.extractPackageName(key),
                    userSerial = 0L,
                    label = SmartAppConnectManager.extractPackageName(key)
                )
        }.sortedWith(compareBy({ it.label.lowercase() }, { it.userSerial }))
    }

    if (showAppPicker) {
        BackHandler(enabled = true) { showAppPicker = false }
        SmartAppPickerView(
            apps = allApps,
            loading = loadingApps,
            initialSelected = saved.selectedPackages,
            onBack = { showAppPicker = false },
            onSave = { picked ->
                SmartAppConnectManager.saveSettings(
                    context,
                    saved.copy(selectedPackages = picked)
                )
                showAppPicker = false
                Toast.makeText(context, "${picked.size} apps saved", Toast.LENGTH_SHORT).show()
            }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Smart App Connect", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(
                    "Source: ${connSource.label}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (hasUsagePermission) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (hasUsagePermission) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = if (hasUsagePermission) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (hasUsagePermission) "Usage Access Granted" else "Usage Access Required",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Text(
                        if (hasUsagePermission) "Ready to detect foreground apps."
                        else "Grant Usage Access so Nuvix can detect when selected apps open.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!hasUsagePermission) {
                    TextButton(onClick = { SmartAppConnectManager.openUsageAccessSettings(context) }) {
                        Text("Grant", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Cross-user Dual / Cloned App Detection (Accessibility helper)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (accessibilityEnabled) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { SmartAppConnectManager.openAccessibilitySettings(context) }
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (accessibilityEnabled) Icons.Rounded.CheckCircle else Icons.Rounded.Apps,
                    contentDescription = null,
                    tint = if (accessibilityEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (accessibilityEnabled) "Dual / Clone Detection Active" else "Enable Dual / Clone App Detection",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Text(
                        if (accessibilityEnabled) "Accessibility helper detects Dual/Cloned apps across profiles."
                        else "Required on Xiaomi/Samsung ROMs where Usage Access cannot see Dual Apps (user 999).",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!accessibilityEnabled) {
                    TextButton(onClick = { SmartAppConnectManager.openAccessibilitySettings(context) }) {
                        Text("Enable", fontWeight = FontWeight.Bold)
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
                    Text("Enable Smart App Connect", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        "Auto-connect VPN when selected apps (incl. Cloned/Dual apps) open.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = saved.enabled,
                    onCheckedChange = { turnOn ->
                        if (turnOn && !hasUsagePermission) {
                            SmartAppConnectManager.openUsageAccessSettings(context)
                            Toast.makeText(context, "Please grant Usage Access first", Toast.LENGTH_SHORT).show()
                        }
                        SmartAppConnectManager.saveSettings(context, saved.copy(enabled = turnOn))
                    }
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
                Text("Target Config (Last Selected)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (!activeConfigName.isNullOrBlank()) {
                        "$activeConfigName" + if (!activeConfigProtocol.isNullOrBlank()) " • $activeConfigProtocol" else ""
                    } else {
                        "No valid config selected. Select one in Servers first."
                    },
                    fontSize = 13.sp,
                    color = if (!activeConfigName.isNullOrBlank()) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    fontWeight = FontWeight.Medium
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
                Text("Disconnect Grace Delay", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Prevents drops when switching apps or opening notifications.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0, 3, 5, 10, 15, 30).forEach { sec ->
                        FilterChip(
                            selected = saved.disconnectDelaySeconds == sec,
                            onClick = {
                                SmartAppConnectManager.saveSettings(
                                    context,
                                    saved.copy(disconnectDelaySeconds = sec)
                                )
                            },
                            label = { Text("${sec}s") }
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
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Selected Applications", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            "${saved.selectedPackages.size} selected",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(onClick = { showAppPicker = true }) {
                        Icon(Icons.Rounded.Apps, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Select")
                    }
                }

                if (selectedEntries.isEmpty()) {
                    Text(
                        "No apps selected yet. Tap Select to pick apps including Dual/Cloned versions.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    selectedEntries.forEach { app ->
                        SelectedAppRow(
                            app = app,
                            onRemove = {
                                SmartAppConnectManager.saveSettings(
                                    context,
                                    saved.copy(selectedPackages = saved.selectedPackages - app.selectionKey)
                                )
                            }
                        )
                    }
                }
            }
        }

        if (!ignoringBattery) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { SmartAppConnectManager.openBatteryOptimizationSettings(context) }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.BatteryChargingFull,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Allow Unrestricted Background", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(
                            "Tap to prevent Android from killing Smart App Connect in the background.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (logs.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Activity Log", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        TextButton(onClick = { SmartAppConnectManager.clearLogs() }) {
                            Text("Clear", fontSize = 12.sp)
                        }
                    }
                    logs.takeLast(8).reversed().forEach { line ->
                        Text(line, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SmartAppPickerView(
    apps: List<SmartAppEntry>,
    loading: Boolean,
    initialSelected: Set<String>,
    onBack: () -> Unit,
    onSave: (Set<String>) -> Unit
) {
    var selected by remember { mutableStateOf(initialSelected) }
    var query by remember { mutableStateOf("") }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter {
            it.label.lowercase().contains(q) ||
                it.packageName.lowercase().contains(q) ||
                (it.profileBadge?.lowercase()?.contains(q) == true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Select Applications", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                Text("${selected.size} selected", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps or clones...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${filtered.size} apps", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row {
                TextButton(onClick = { selected = selected + filtered.map { it.selectionKey } }) {
                    Text("Select All", fontSize = 12.sp)
                }
                TextButton(onClick = { selected = selected - filtered.map { it.selectionKey }.toSet() }) {
                    Text("Deselect All", fontSize = 12.sp)
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (loading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(filtered, key = { it.selectionKey }) { app ->
                        val isChecked = app.selectionKey in selected
                        PickerAppRow(
                            app = app,
                            checked = isChecked,
                            onToggle = {
                                selected = if (isChecked) selected - app.selectionKey else selected + app.selectionKey
                            }
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                Text("Cancel")
            }
            Button(onClick = { onSave(selected) }, modifier = Modifier.weight(1f)) {
                Text("Save (${selected.size})")
            }
        }
    }
}

@Composable
private fun SelectedAppRow(app: SmartAppEntry, onRemove: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = smartAppIconCache.get(app.selectionKey), app.selectionKey) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            val d: Drawable? = SmartAppConnectManager.loadAppIcon(context, app)
            d?.let {
                runCatching { it.toBitmap(84, 84).also { bmp -> smartAppIconCache.put(app.selectionKey, bmp) } }.getOrNull()
            }
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = app.label,
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp))
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(34.dp)
                ) {}
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        app.label,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!app.profileBadge.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                app.profileBadge,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    app.packageName,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PickerAppRow(app: SmartAppEntry, checked: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = smartAppIconCache.get(app.selectionKey), app.selectionKey) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            val d: Drawable? = SmartAppConnectManager.loadAppIcon(context, app)
            d?.let {
                runCatching { it.toBitmap(84, 84).also { bmp -> smartAppIconCache.put(app.selectionKey, bmp) } }.getOrNull()
            }
        }
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface,
        tonalElevation = if (checked) 0.dp else 1.dp,
        modifier = Modifier.fillMaxWidth().clickable { onToggle() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = app.label,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp))
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(36.dp)
                ) {}
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        app.label,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!app.profileBadge.isNullOrBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                app.profileBadge,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Text(
                    app.packageName,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
        }
    }
}
