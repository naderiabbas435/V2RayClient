package com.rayclient.v2ray.splittunnel

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.util.LruCache
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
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
import com.rayclient.v2ray.model.EngineMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val appIconBitmapCache = LruCache<String, Bitmap>(160)

@Composable
fun SplitTunnelingScreen(
    engineMode: EngineMode,
    isVpnConnected: Boolean,
    onBack: () -> Unit,
    onApplyReconnect: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { SplitTunnelingManager.init(context) }

    val saved by SplitTunnelingManager.settings.collectAsState()
    val support = SplitTunnelingManager.getSupport(engineMode)

    var enabled by remember(saved) { mutableStateOf(saved.enabled) }
    var mode by remember(saved) { mutableStateOf(saved.mode) }
    var selectedPackages by remember(saved) { mutableStateOf(saved.selectedPackages) }
    var searchQuery by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(true) }
    var showReconnectDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        isLoadingApps = true
        val loaded = SplitTunnelingManager.loadInstalledApps(context)
        apps = loaded
        // Prune uninstalled packages from active selection display safely
        val installedSet = loaded.map { it.packageName }.toSet()
        selectedPackages = selectedPackages.intersect(installedSet)
        isLoadingApps = false
    }

    val filteredApps = remember(apps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) apps
        else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    fun persist(reconnect: Boolean) {
        SplitTunnelingManager.saveSettings(
            context,
            SplitTunnelSettings(
                enabled = enabled,
                mode = mode,
                selectedPackages = selectedPackages
            )
        )
        if (reconnect && isVpnConnected) {
            onApplyReconnect()
        } else {
            Toast.makeText(context, "Split Tunneling saved", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Split Tunneling", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(
                    "${selectedPackages.size} selected • ${if (enabled) mode.label else "Disabled"}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Unsupported engine warning
        if (!support.supported) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        support.note,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        // Master Switch Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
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
                    Text("Enable Split Tunneling", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(
                        if (enabled) "Per-app VPN routing active" else "All apps follow default VPN routing",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    enabled = support.supported
                )
            }
        }

        // Mode Selection (Include / Exclude)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SplitMode.entries.forEach { m ->
                val isSelected = mode == m
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = if (isSelected) {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    },
                    tonalElevation = if (isSelected) 0.dp else 1.dp,
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = support.supported) { mode = m }
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (m == SplitMode.INCLUDE) "Include" else "Exclude",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (m == SplitMode.INCLUDE) "Only selected use VPN" else "Selected bypass VPN",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Search + Bulk Actions
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search apps...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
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
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "${filteredApps.size} apps • ${selectedPackages.size} selected",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = {
                        selectedPackages = selectedPackages + filteredApps.map { it.packageName }
                    },
                    enabled = support.supported && filteredApps.isNotEmpty()
                ) {
                    Text("Select All", fontSize = 12.sp)
                }
                TextButton(
                    onClick = {
                        val filteredSet = filteredApps.map { it.packageName }.toSet()
                        selectedPackages = selectedPackages - filteredSet
                    },
                    enabled = support.supported && selectedPackages.isNotEmpty()
                ) {
                    Text("Deselect All", fontSize = 12.sp)
                }
            }
        }

        // App List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (isLoadingApps) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val isChecked = app.packageName in selectedPackages
                        AppSelectionRow(
                            app = app,
                            checked = isChecked,
                            enabled = support.supported,
                            onToggle = {
                                selectedPackages = if (isChecked) {
                                    selectedPackages - app.packageName
                                } else {
                                    selectedPackages + app.packageName
                                }
                            }
                        )
                    }
                }
            }
        }

        // Bottom Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.weight(1f)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = {
                    if (isVpnConnected) {
                        showReconnectDialog = true
                    } else {
                        persist(reconnect = false)
                    }
                },
                enabled = support.supported,
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isVpnConnected) "Apply & Reconnect" else "Save")
            }
        }
    }

    if (showReconnectDialog) {
        AlertDialog(
            onDismissRequest = { showReconnectDialog = false },
            title = { Text("Reconnect VPN?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Android requires rebuilding the VPN interface to apply Split Tunneling changes. Nuvix VPN will briefly disconnect and reconnect.")
            },
            confirmButton = {
                Button(onClick = {
                    showReconnectDialog = false
                    persist(reconnect = true)
                }) {
                    Text("Reconnect")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showReconnectDialog = false
                    persist(reconnect = false)
                }) {
                    Text("Save for Next Connect")
                }
            }
        )
    }
}

@Composable
private fun AppSelectionRow(
    app: AppEntry,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = appIconBitmapCache.get(app.packageName), app.packageName) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            val drawable: Drawable? = SplitTunnelingManager.loadAppIcon(context, app.packageName)
            drawable?.let {
                runCatching {
                    val bmp = it.toBitmap(96, 96)
                    appIconBitmapCache.put(app.packageName, bmp)
                    bmp
                }.getOrNull()
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (checked) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = if (checked) 0.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onToggle() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = app.label,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(38.dp)
                ) {}
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    app.label,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    app.packageName,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Checkbox(
                checked = checked,
                onCheckedChange = { if (enabled) onToggle() },
                enabled = enabled
            )
        }
    }
}
