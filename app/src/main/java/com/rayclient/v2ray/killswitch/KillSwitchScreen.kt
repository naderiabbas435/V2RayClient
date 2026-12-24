package com.rayclient.v2ray.killswitch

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
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun KillSwitchScreen(
    isVpnConnected: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { KillSwitchManager.init(context) }
    val state by KillSwitchManager.state.collectAsState()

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
            Text("Kill Switch", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        // Status Overview Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = when {
                state.protectionActive -> MaterialTheme.colorScheme.errorContainer
                state.enabled -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (state.protectionActive) Icons.Rounded.WarningAmber else Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (state.protectionActive) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        KillSwitchManager.summaryLabel(state),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }
                Text(
                    "VPN Status: ${if (isVpnConnected) "Connected" else "Disconnected"}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    state.lastEvent,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Main Toggle Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                KsToggleRow(
                    title = "Enable Kill Switch",
                    subtitle = "Guard against accidental traffic leaks on unexpected VPN drops",
                    checked = state.enabled,
                    onCheckedChange = { enabled ->
                        KillSwitchManager.update {
                            it.copy(
                                enabled = enabled,
                                protectionActive = if (!enabled) false else it.protectionActive,
                                lastEvent = if (enabled) "Kill Switch enabled and armed" else "Kill Switch disabled"
                            )
                        }
                    }
                )
                KsToggleRow(
                    title = "Strict Kill Switch",
                    subtitle = "Keep protection alert active until VPN reconnects or you disable it",
                    checked = state.strictMode,
                    enabled = state.enabled,
                    onCheckedChange = { v -> KillSwitchManager.update { it.copy(strictMode = v) } }
                )
                KsToggleRow(
                    title = "Auto Reconnect",
                    subtitle = "Attempt controlled reconnection when VPN drops unexpectedly",
                    checked = state.autoReconnect,
                    enabled = state.enabled,
                    onCheckedChange = { v -> KillSwitchManager.update { it.copy(autoReconnect = v) } }
                )
                KsToggleRow(
                    title = "Block Internet Without VPN",
                    subtitle = "Track intent to block traffic whenever tunnel is inactive",
                    checked = state.blockWithoutVpn,
                    enabled = state.enabled,
                    onCheckedChange = { v -> KillSwitchManager.update { it.copy(blockWithoutVpn = v) } }
                )
                KsToggleRow(
                    title = "Allow Local Network (LAN)",
                    subtitle = "Allow local router & printer addresses while protected",
                    checked = state.allowLocalNetwork,
                    enabled = state.enabled,
                    onCheckedChange = { v -> KillSwitchManager.update { it.copy(allowLocalNetwork = v) } }
                )
                KsToggleRow(
                    title = "Status Notification",
                    subtitle = "Notify when Kill Switch arms or engages on disconnect",
                    checked = state.statusNotification,
                    enabled = state.enabled,
                    onCheckedChange = { v -> KillSwitchManager.update { it.copy(statusNotification = v) } }
                )
            }
        }

        // Android Always-on VPN / Lockdown System Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Spacer(Modifier.width(8.dp))
                    Text("Android System Lockdown", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
                Text(
                    "In-app Kill Switch reacts to tunnel drops inside Nuvix VPN. If Android stops the VPN service entirely, only system-level Always-on VPN + \"Block connections without VPN\" can guarantee zero leaks.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Button(
                    onClick = { KillSwitchManager.openAndroidVpnSettings(context) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Android VPN Settings")
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun KsToggleRow(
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
