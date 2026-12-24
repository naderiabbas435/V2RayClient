package com.rayclient.v2ray.boot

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rayclient.v2ray.model.V2RayConfig

@Composable
fun AutoBootScreen(
    configs: List<V2RayConfig>,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { AutoBootManager.init(context) }
    val state by AutoBootManager.state.collectAsState()
    val hasPerm = AutoBootManager.hasVpnPermission(context)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(4.dp))
            Text("Auto Connect on Boot", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        // Status Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = if (hasPerm) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (hasPerm) Icons.Rounded.PowerSettingsNew else Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        AutoBootManager.summaryLabel(state),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Text(
                    if (hasPerm) "VPN permission granted • Ready for boot launch"
                    else "VPN permission missing — connect once manually to grant permission.",
                    fontSize = 12.sp
                )
                Text(
                    "Last status: ${state.lastBootStatus}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Main Settings Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BootToggleRow(
                    title = "Enable Auto Connect on Boot",
                    subtitle = "Automatically start VPN after device restarts",
                    checked = state.enabled,
                    onCheckedChange = { v -> AutoBootManager.update { it.copy(enabled = v) } }
                )
                BootToggleRow(
                    title = "Wait for Network",
                    subtitle = "Delay connection until internet is reachable after boot",
                    checked = state.waitForNetwork,
                    enabled = state.enabled,
                    onCheckedChange = { v -> AutoBootManager.update { it.copy(waitForNetwork = v) } }
                )
                BootToggleRow(
                    title = "Retry on Connection Failure",
                    subtitle = "Retry up to 3 bounded attempts (battery-friendly)",
                    checked = state.retryOnFailure,
                    enabled = state.enabled,
                    onCheckedChange = { v -> AutoBootManager.update { it.copy(retryOnFailure = v) } }
                )

                Text("Retry Interval", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60, 120).forEach { sec ->
                        FilterChip(
                            selected = state.retryIntervalSec == sec,
                            enabled = state.enabled && state.retryOnFailure,
                            onClick = { AutoBootManager.update { it.copy(retryIntervalSec = sec) } },
                            label = { Text("${sec}s") }
                        )
                    }
                }
            }
        }

        // Config Selection Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Target Configuration", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = state.enabled) {
                            AutoBootManager.update { it.copy(useLastConfig = true) }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = state.useLastConfig,
                        enabled = state.enabled,
                        onClick = { AutoBootManager.update { it.copy(useLastConfig = true) } }
                    )
                    Text("Use Last Selected Configuration", fontSize = 13.sp)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = state.enabled) {
                            AutoBootManager.update { it.copy(useLastConfig = false) }
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = !state.useLastConfig,
                        enabled = state.enabled,
                        onClick = { AutoBootManager.update { it.copy(useLastConfig = false) } }
                    )
                    Text("Choose Specific Configuration", fontSize = 13.sp)
                }

                if (!state.useLastConfig) {
                    if (configs.isEmpty()) {
                        Text(
                            "No configurations available yet.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        configs.take(25).forEach { cfg ->
                            val isChosen = state.selectedConfigId == cfg.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = state.enabled) {
                                        AutoBootManager.update { it.copy(selectedConfigId = cfg.id) }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cfg.remark, fontSize = 13.sp, fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(cfg.protocol.uppercase(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (isChosen) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Note: On some Android skins (MIUI / HyperOS / One UI / ColorOS), enable Autostart and disable Battery Optimization so boot broadcasts are not delayed by the OS.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(14.dp)
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun BootToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            )
            Text(
                subtitle,
                fontSize = 11.sp,
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            )
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}
