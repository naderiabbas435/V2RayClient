package com.rayclient.v2ray.dns

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rayclient.v2ray.model.EngineMode

@Composable
fun DnsSettingsScreen(
    engineMode: EngineMode,
    isVpnConnected: Boolean,
    onBack: () -> Unit,
    onApplyReconnect: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { DnsSettingsManager.init(context) }

    val saved by DnsSettingsManager.settings.collectAsState()
    val customPresets by DnsSettingsManager.customPresets.collectAsState()

    var enabled by remember(saved) { mutableStateOf(saved.enabled) }
    var mode by remember(saved) { mutableStateOf(saved.mode) }
    var primary by remember(saved) { mutableStateOf(saved.primary) }
    var secondary by remember(saved) { mutableStateOf(saved.secondary) }
    var dohUrl by remember(saved) { mutableStateOf(saved.dohUrl) }
    var dotHost by remember(saved) { mutableStateOf(saved.dotHost) }
    var dotPortText by remember(saved) { mutableStateOf(saved.dotPort.toString()) }
    var selectedPresetId by remember(saved) { mutableStateOf(saved.selectedPresetId) }

    var validationError by remember { mutableStateOf<String?>(null) }
    var showReconnectDialog by remember { mutableStateOf(false) }
    var showPresetDialog by remember { mutableStateOf(false) }
    var editingPreset by remember { mutableStateOf<DnsPreset?>(null) }

    val draft = DnsSettings(
        enabled = enabled,
        mode = mode,
        primary = primary,
        secondary = secondary,
        dohUrl = dohUrl,
        dotHost = dotHost,
        dotPort = dotPortText.toIntOrNull() ?: 853,
        selectedPresetId = selectedPresetId
    )
    val supportStatus = DnsSettingsManager.getSupport(engineMode, if (enabled) mode else DnsMode.SYSTEM)
    val allPresets = remember(customPresets) { DnsSettingsManager.builtInPresets + customPresets }

    fun saveDraft(reconnectIfNeeded: Boolean) {
        val err = DnsSettingsManager.validate(draft)
        if (err != null) {
            validationError = err
            return
        }
        validationError = null
        DnsSettingsManager.saveSettings(context, draft)
        if (reconnectIfNeeded && isVpnConnected) {
            onApplyReconnect()
        } else {
            Toast.makeText(context, "DNS settings saved", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                Text("DNS Settings", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text(
                    DnsSettingsManager.summaryLabel(saved),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = {
                    DnsSettingsManager.resetToDefault(context)
                    validationError = null
                    Toast.makeText(context, "DNS reset to System Default", Toast.LENGTH_SHORT).show()
                }
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Reset DNS")
            }
        }

        // Engine compatibility banner
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (supportStatus.supported) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (supportStatus.supported) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = if (supportStatus.supported) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    supportStatus.note,
                    fontSize = 12.sp,
                    color = if (supportStatus.supported) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    }
                )
            }
        }

        // Master Enable Switch
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Custom DNS", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            if (enabled) "Overriding device DNS for VPN traffic" else "Using System DNS default",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        if (!it) {
                            mode = DnsMode.SYSTEM
                            validationError = null
                        } else if (mode == DnsMode.SYSTEM) {
                            mode = DnsMode.CUSTOM
                        }
                    }
                )
            }
        }

        AnimatedVisibility(
            visible = enabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // DNS Mode selector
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
                        Text("DNS Mode", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        DnsMode.entries.forEach { m ->
                            val isSelected = mode == m
                            val mSupport = DnsSettingsManager.getSupport(engineMode, m)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                border = if (isSelected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        mode = m
                                        validationError = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                m.label,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.sp
                                            )
                                            if (!mSupport.supported) {
                                                Spacer(Modifier.width(8.dp))
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.errorContainer
                                                ) {
                                                    Text(
                                                        "Unsupported",
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            m.description,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Active mode inputs
                if (mode != DnsMode.SYSTEM) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Server Configuration", fontWeight = FontWeight.Bold, fontSize = 15.sp)

                            when (mode) {
                                DnsMode.CUSTOM -> {
                                    OutlinedTextField(
                                        value = primary,
                                        onValueChange = { primary = it; selectedPresetId = null; validationError = null },
                                        label = { Text("Primary DNS (IPv4 / IPv6)") },
                                        placeholder = { Text("1.1.1.1") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = secondary,
                                        onValueChange = { secondary = it; selectedPresetId = null; validationError = null },
                                        label = { Text("Secondary DNS (optional)") },
                                        placeholder = { Text("8.8.8.8") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                DnsMode.DOH -> {
                                    OutlinedTextField(
                                        value = dohUrl,
                                        onValueChange = { dohUrl = it; selectedPresetId = null; validationError = null },
                                        label = { Text("DoH Server URL") },
                                        placeholder = { Text("https://cloudflare-dns.com/dns-query") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                DnsMode.DOT -> {
                                    OutlinedTextField(
                                        value = dotHost,
                                        onValueChange = { dotHost = it; selectedPresetId = null; validationError = null },
                                        label = { Text("DoT Hostname or IP") },
                                        placeholder = { Text("dns.google") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = dotPortText,
                                        onValueChange = {
                                            dotPortText = it.filter { ch -> ch.isDigit() }.take(5)
                                            validationError = null
                                        },
                                        label = { Text("Port (default 853)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                DnsMode.SYSTEM -> Unit
                            }

                            if (!validationError.isNullOrBlank()) {
                                Text(
                                    validationError!!,
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Saved DNS Presets
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Saved DNS Presets", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            TextButton(onClick = { editingPreset = null; showPresetDialog = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add")
                            }
                        }
                        allPresets.forEach { preset ->
                            val isSelected = selectedPresetId == preset.id
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedPresetId = preset.id
                                        mode = preset.mode
                                        when (preset.mode) {
                                            DnsMode.CUSTOM -> {
                                                primary = preset.primary
                                                secondary = preset.secondary
                                            }
                                            DnsMode.DOH -> dohUrl = preset.primary
                                            DnsMode.DOT -> {
                                                dotHost = preset.primary
                                                dotPortText = preset.dotPort.toString()
                                            }
                                            DnsMode.SYSTEM -> Unit
                                        }
                                        validationError = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(preset.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text(
                                            "${preset.mode.shortLabel} • ${preset.primary}" +
                                                if (preset.secondary.isNotBlank()) ", ${preset.secondary}" else "",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!preset.isBuiltIn) {
                                        IconButton(
                                            onClick = { editingPreset = preset; showPresetDialog = true },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(
                                            onClick = { DnsSettingsManager.deleteCustomPreset(context, preset.id) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Delete",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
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

        // Apply / Save Button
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
                    val err = DnsSettingsManager.validate(draft)
                    if (err != null) {
                        validationError = err
                        return@Button
                    }
                    if (isVpnConnected) {
                        showReconnectDialog = true
                    } else {
                        saveDraft(reconnectIfNeeded = false)
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isVpnConnected) "Apply & Reconnect" else "Save DNS")
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showReconnectDialog) {
        AlertDialog(
            onDismissRequest = { showReconnectDialog = false },
            title = { Text("Reconnect VPN?", fontWeight = FontWeight.Bold) },
            text = {
                Text("To apply your updated DNS settings to active traffic, Nuvix VPN will briefly disconnect and reconnect.")
            },
            confirmButton = {
                Button(onClick = {
                    showReconnectDialog = false
                    saveDraft(reconnectIfNeeded = true)
                }) {
                    Text("Reconnect")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showReconnectDialog = false
                    saveDraft(reconnectIfNeeded = false)
                }) {
                    Text("Save for Next Connect")
                }
            }
        )
    }

    if (showPresetDialog) {
        DnsPresetDialog(
            existing = editingPreset,
            onDismiss = { showPresetDialog = false },
            onSave = { name, pMode, p1, p2, port ->
                DnsSettingsManager.addOrUpdateCustomPreset(
                    context = context,
                    name = name,
                    mode = pMode,
                    primary = p1,
                    secondary = p2,
                    dotPort = port,
                    existingId = editingPreset?.id
                )
                showPresetDialog = false
            }
        )
    }
}

@Composable
private fun DnsPresetDialog(
    existing: DnsPreset?,
    onDismiss: () -> Unit,
    onSave: (String, DnsMode, String, String, Int) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var pMode by remember { mutableStateOf(existing?.mode ?: DnsMode.CUSTOM) }
    var p1 by remember { mutableStateOf(existing?.primary ?: "") }
    var p2 by remember { mutableStateOf(existing?.secondary ?: "") }
    var portText by remember { mutableStateOf((existing?.dotPort ?: 853).toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Custom DNS" else "Edit Custom DNS", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(DnsMode.CUSTOM, DnsMode.DOH, DnsMode.DOT).forEach { m ->
                        FilterChip(
                            selected = pMode == m,
                            onClick = { pMode = m; error = null },
                            label = { Text(m.shortLabel, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = p1,
                    onValueChange = { p1 = it; error = null },
                    label = {
                        Text(
                            when (pMode) {
                                DnsMode.DOH -> "DoH URL (https://...)"
                                DnsMode.DOT -> "DoT Hostname / IP"
                                else -> "Primary DNS IP"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (pMode == DnsMode.CUSTOM) {
                    OutlinedTextField(
                        value = p2,
                        onValueChange = { p2 = it; error = null },
                        label = { Text("Secondary DNS IP (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (pMode == DnsMode.DOT) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                        label = { Text("Port") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!error.isNullOrBlank()) {
                    Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val port = portText.toIntOrNull() ?: 853
                val temp = DnsSettings(
                    enabled = true,
                    mode = pMode,
                    primary = p1,
                    secondary = p2,
                    dohUrl = p1,
                    dotHost = p1,
                    dotPort = port
                )
                val err = DnsSettingsManager.validate(temp)
                if (err != null) {
                    error = err
                } else {
                    onSave(name, pMode, p1, p2, port)
                }
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
