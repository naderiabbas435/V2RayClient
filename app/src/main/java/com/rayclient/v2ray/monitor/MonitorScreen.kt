package com.rayclient.v2ray.monitor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun MonitorRootScreen(
    activeSection: MonitorSection,
    onSectionChange: (MonitorSection) -> Unit,
    onBack: () -> Unit,
    vpnConnected: Boolean,
    activeEngineName: String
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { MonitorRepository.init(context) }

    val snapshot by MonitorRepository.liveSnapshot.collectAsState()
    val config by MonitorRepository.config.collectAsState()
    val historyVersion by MonitorRepository.historyVersion.collectAsState()

    var selectedRange by remember { mutableStateOf(MonitorTimeRange.H1) }
    val samples = remember(activeSection, selectedRange, historyVersion, config.liveChartsEnabled) {
        if (activeSection == MonitorSection.DASHBOARD || activeSection == MonitorSection.SETTINGS || activeSection == MonitorSection.DEVICE_INFO) {
            emptyList()
        } else {
            MonitorRepository.getSamplesForRange(selectedRange)
        }
    }
    val sessions = remember(activeSection, historyVersion) {
        if (activeSection == MonitorSection.NETWORK) MonitorRepository.getSessions(50) else emptyList()
    }
    val engineRows = remember(activeSection, selectedRange, historyVersion) {
        if (activeSection == MonitorSection.APP_USAGE) MonitorRepository.getEngineComparison(selectedRange) else emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (activeSection != MonitorSection.DASHBOARD) {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    activeSection.title,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (activeSection == MonitorSection.DASHBOARD) {
                    Text(
                        if (vpnConnected) "VPN Connected • $activeEngineName" else "VPN Disconnected • Device Telemetry",
                        fontSize = 12.sp,
                        color = if (vpnConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (activeSection == MonitorSection.DASHBOARD) {
                IconButton(onClick = { onSectionChange(MonitorSection.SETTINGS) }) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Monitor Settings")
                }
            }
        }

        when (activeSection) {
            MonitorSection.DASHBOARD -> MonitorDashboardContent(
                snapshot = snapshot,
                vpnConnected = vpnConnected,
                activeEngineName = activeEngineName,
                onSelect = onSectionChange
            )
            MonitorSection.RAM -> RamMonitorDetail(snapshot, samples, selectedRange) { selectedRange = it }
            MonitorSection.BATTERY -> BatteryMonitorDetail(snapshot, samples, selectedRange) { selectedRange = it }
            MonitorSection.CPU -> CpuMonitorDetail(snapshot, samples, selectedRange) { selectedRange = it }
            MonitorSection.NETWORK -> NetworkMonitorDetail(snapshot, samples, sessions, selectedRange) { selectedRange = it }
            MonitorSection.STORAGE -> StorageMonitorDetail(snapshot, samples, selectedRange) { selectedRange = it }
            MonitorSection.APP_USAGE -> AppUsageMonitorDetail(snapshot, samples, engineRows, selectedRange) { selectedRange = it }
            MonitorSection.THERMAL -> ThermalMonitorDetail(snapshot, samples, selectedRange) { selectedRange = it }
            MonitorSection.DEVICE_INFO -> DeviceInfoDetail()
            MonitorSection.SETTINGS -> MonitorSettingsContent(
                config = config,
                dbSizeBytes = snapshot.dbSizeBytes,
                sampleCount = snapshot.sampleCount,
                onUpdate = { MonitorRepository.updateConfig(it) },
                onClear = { MonitorRepository.clearHistory() }
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun MonitorDashboardContent(
    snapshot: MonitorLiveSnapshot,
    vpnConnected: Boolean,
    activeEngineName: String,
    onSelect: (MonitorSection) -> Unit
) {
    val s = snapshot.latest

    // Active alert banner (only shown when threshold exceeded)
    snapshot.activeAlertSummary?.let { alert ->
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                Spacer(Modifier.width(10.dp))
                Text(
                    alert,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }

    // Overview Hero Card
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("System Overview", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                MonitorBadge(
                    text = if (vpnConnected) activeEngineName else "Standby",
                    container = if (vpnConnected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                    content = if (vpnConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                HeroStat("RAM", "${"%.0f".format(s.ramUsedPct)}%")
                HeroStat("Battery", "${s.batteryPct}%")
                HeroStat("Nuvix CPU", "${"%.1f".format(s.cpuAppPct)}%")
                HeroStat("Temp", "${"%.1f".format(s.batteryTempC)}°C")
            }
        }
    }

    // 7 Summary Cards (2-column pairs)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SummaryCard(
            title = "RAM",
            value = "${"%.0f".format(s.ramUsedPct)}%",
            subtitle = "${formatMb(s.ramUsedMb)} / ${formatMb(s.ramTotalMb)}",
            icon = Icons.Rounded.Memory,
            progress = (s.ramUsedPct / 100.0).toFloat(),
            modifier = Modifier.weight(1f),
            onClick = { onSelect(MonitorSection.RAM) }
        )
        SummaryCard(
            title = "Battery",
            value = "${s.batteryPct}%",
            subtitle = "${if (s.batteryCharging) "Charging" else "Discharging"} • ${"%.1f".format(s.batteryTempC)}°C",
            icon = Icons.Rounded.BatteryChargingFull,
            progress = s.batteryPct / 100f,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(MonitorSection.BATTERY) }
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SummaryCard(
            title = "CPU",
            value = s.cpuSystemPct?.let { "${"%.1f".format(it)}%" } ?: "${"%.1f".format(s.cpuAppPct)}%",
            subtitle = if (s.cpuSystemPct != null) "System • App ${"%.1f".format(s.cpuAppPct)}%" else "App CPU (Sys restricted)",
            icon = Icons.Rounded.Speed,
            progress = ((s.cpuSystemPct ?: s.cpuAppPct) / 100.0).toFloat().coerceIn(0f, 1f),
            modifier = Modifier.weight(1f),
            onClick = { onSelect(MonitorSection.CPU) }
        )
        SummaryCard(
            title = "Thermal",
            value = "${"%.1f".format(s.batteryTempC)}°C",
            subtitle = snapshot.thermalLabel,
            icon = Icons.Rounded.Thermostat,
            progress = ((s.batteryTempC - 20f) / 35f).coerceIn(0f, 1f),
            modifier = Modifier.weight(1f),
            onClick = { onSelect(MonitorSection.THERMAL) }
        )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SummaryCard(
            title = "Network",
            value = formatSpeed(s.rxBytesPerSec),
            subtitle = "↑ ${formatSpeed(s.txBytesPerSec)} • ${s.pingMs?.let { "${it} ms" } ?: "—"}",
            icon = Icons.Rounded.NetworkCheck,
            progress = null,
            modifier = Modifier.weight(1f),
            onClick = { onSelect(MonitorSection.NETWORK) }
        )
        SummaryCard(
            title = "Storage",
            value = "${"%.0f".format(s.storageUsedPct)}%",
            subtitle = "${"%.1f".format(s.storageFreeGb)} GB free",
            icon = Icons.Rounded.Storage,
            progress = (s.storageUsedPct / 100.0).toFloat(),
            modifier = Modifier.weight(1f),
            onClick = { onSelect(MonitorSection.STORAGE) }
        )
    }

    // App Resource Usage full-width card
    NavigationRowCard(
        title = "App Resource Usage",
        subtitle = "Nuvix PSS: ${formatMb(s.appPssMb)} • App CPU: ${"%.2f".format(s.cpuAppPct)}% • Engine comparison",
        icon = Icons.Rounded.DataUsage,
        onClick = { onSelect(MonitorSection.APP_USAGE) }
    )

    // Device Information full-width card
    NavigationRowCard(
        title = "Device Information",
        subtitle = "Hardware, OS, Kernel, ABI, Display & Memory specs",
        icon = Icons.Rounded.Devices,
        onClick = { onSelect(MonitorSection.DEVICE_INFO) }
    )

    // Monitor Settings shortcut
    NavigationRowCard(
        title = "Monitor Settings",
        subtitle = "${snapshot.sampleCount} samples • DB ${formatBytes(snapshot.dbSizeBytes)}",
        icon = Icons.Rounded.Settings,
        onClick = { onSelect(MonitorSection.SETTINGS) }
    )
}

@Composable
private fun RamMonitorDetail(
    snapshot: MonitorLiveSnapshot,
    samples: List<MonitorSample>,
    range: MonitorTimeRange,
    onRangeChange: (MonitorTimeRange) -> Unit
) {
    val s = snapshot.latest
    val usedSeries = samples.map { it.ts to it.ramUsedPct }
    val stats = MonitorRepository.computeStats(usedSeries.map { it.second })

    TimeRangeBar(range, onRangeChange)
    KpiGrid(
        listOf(
            "Total RAM" to formatMb(s.ramTotalMb),
            "Used RAM" to formatMb(s.ramUsedMb),
            "Available" to formatMb(s.ramAvailMb),
            "Usage %" to "${"%.1f".format(s.ramUsedPct)}%",
            "Nuvix PSS" to formatMb(s.appPssMb),
            "System Free" to formatMb(s.ramAvailMb)
        )
    )
    InteractiveLineChartCard(
        title = "System RAM Usage (%)",
        points = usedSeries,
        unit = "%",
        color = MaterialTheme.colorScheme.primary,
        stats = stats,
        fixedMax = 100.0
    )
    val appSeries = samples.map { it.ts to it.appPssMb }
    InteractiveLineChartCard(
        title = "Nuvix VPN Memory (PSS MB)",
        points = appSeries,
        unit = " MB",
        color = Color(0xFF00897B),
        stats = MonitorRepository.computeStats(appSeries.map { it.second })
    )
}

@Composable
private fun BatteryMonitorDetail(
    snapshot: MonitorLiveSnapshot,
    samples: List<MonitorSample>,
    range: MonitorTimeRange,
    onRangeChange: (MonitorTimeRange) -> Unit
) {
    val s = snapshot.latest
    val series = samples.map { it.ts to it.batteryPct.toDouble() }
    val comp = snapshot.comparison

    TimeRangeBar(range, onRangeChange)
    KpiGrid(
        listOf(
            "Level" to "${s.batteryPct}%",
            "State" to if (s.batteryCharging) "Charging" else "Discharging",
            "Temperature" to "${"%.1f".format(s.batteryTempC)}°C",
            "Voltage" to "${s.batteryVoltageMv} mV",
            "Health" to s.batteryHealth,
            "Source" to "${s.batteryPlugged} (${s.batteryTech})"
        )
    )
    InteractiveLineChartCard(
        title = "Battery Level History (%)",
        points = series,
        unit = "%",
        color = Color(0xFF2E7D32),
        stats = MonitorRepository.computeStats(series.map { it.second }),
        fixedMax = 100.0
    )
    // Honest Nuvix Battery Impact card
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Nuvix Battery Impact", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                MonitorBadge("Estimated", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
            }
            Text(
                "Android restricts direct per-app battery mAh accounting. Values below estimate drain rate (% per hour) from battery samples while discharging.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ComparisonRow("Connected drain", comp.connectedBatteryDropPerHr?.let { "${"%.1f".format(it)} %/hr" } ?: "Collecting data…")
            ComparisonRow("Disconnected drain", comp.disconnectedBatteryDropPerHr?.let { "${"%.1f".format(it)} %/hr" } ?: "Collecting data…")
        }
    }
}

@Composable
private fun CpuMonitorDetail(
    snapshot: MonitorLiveSnapshot,
    samples: List<MonitorSample>,
    range: MonitorTimeRange,
    onRangeChange: (MonitorTimeRange) -> Unit
) {
    val s = snapshot.latest
    val cores = Runtime.getRuntime().availableProcessors()
    val abi = android.os.Build.SUPPORTED_ABIS.joinToString(", ")

    TimeRangeBar(range, onRangeChange)
    snapshot.cpuRestrictedReason?.let { reason ->
        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Text(reason, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.padding(12.dp))
        }
    }
    KpiGrid(
        listOf(
            "System CPU" to (s.cpuSystemPct?.let { "${"%.1f".format(it)}%" } ?: "Restricted"),
            "Nuvix CPU" to "${"%.2f".format(s.cpuAppPct)}%",
            "CPU Cores" to "$cores",
            "Avg Freq" to (s.cpuFreqAvgMhz?.let { "$it MHz" } ?: "Restricted"),
            "ABI" to abi.substringBefore(","),
            "All ABIs" to abi
        )
    )
    val appSeries = samples.map { it.ts to it.cpuAppPct }
    InteractiveLineChartCard(
        title = "Nuvix VPN CPU Usage (%)",
        points = appSeries,
        unit = "%",
        color = Color(0xFFEF6C00),
        stats = MonitorRepository.computeStats(appSeries.map { it.second })
    )
    val sysSeries = samples.mapNotNull { sm -> sm.cpuSystemPct?.let { sm.ts to it } }
    if (sysSeries.isNotEmpty()) {
        InteractiveLineChartCard(
            title = "System CPU Usage (%)",
            points = sysSeries,
            unit = "%",
            color = MaterialTheme.colorScheme.primary,
            stats = MonitorRepository.computeStats(sysSeries.map { it.second }),
            fixedMax = 100.0
        )
    }
    if (snapshot.cpuCoreFreqsMhz.any { it != null }) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Per-Core Frequencies", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                snapshot.cpuCoreFreqsMhz.forEachIndexed { idx, freq ->
                    ComparisonRow("Core $idx", freq?.let { "$it MHz" } ?: "Restricted")
                }
            }
        }
    }
}

@Composable
private fun NetworkMonitorDetail(
    snapshot: MonitorLiveSnapshot,
    samples: List<MonitorSample>,
    sessions: List<VpnSessionRecord>,
    range: MonitorTimeRange,
    onRangeChange: (MonitorTimeRange) -> Unit
) {
    val s = snapshot.latest
    TimeRangeBar(range, onRangeChange)
    KpiGrid(
        listOf(
            "Download Speed" to formatSpeed(s.rxBytesPerSec),
            "Upload Speed" to formatSpeed(s.txBytesPerSec),
            "Today DL / UL" to "${formatBytes(snapshot.dailyRxBytes)} / ${formatBytes(snapshot.dailyTxBytes)}",
            "Hour DL / UL" to "${formatBytes(snapshot.hourlyRxBytes)} / ${formatBytes(snapshot.hourlyTxBytes)}",
            "VPN Duration" to formatDuration(snapshot.totalVpnDurationSec),
            "Connect / Disc" to "${snapshot.todayConnectCount} / ${snapshot.todayDisconnectCount}",
            "Ping / Jitter" to "${s.pingMs?.let { "${it}ms" } ?: "—"} / ${s.jitterMs?.let { "${"%.1f".format(it)}ms" } ?: "—"}",
            "Packet Loss" to (s.packetLossPct?.let { "${"%.1f".format(it)}%" } ?: "—")
        )
    )
    val dlSeries = samples.map { it.ts to (it.rxBytesPerSec / 1024.0) }
    val ulSeries = samples.map { it.ts to (it.txBytesPerSec / 1024.0) }
    InteractiveLineChartCard(
        title = "Download Speed (KB/s)",
        points = dlSeries,
        unit = " KB/s",
        color = Color(0xFF00897B),
        stats = MonitorRepository.computeStats(dlSeries.map { it.second })
    )
    InteractiveLineChartCard(
        title = "Upload Speed (KB/s)",
        points = ulSeries,
        unit = " KB/s",
        color = Color(0xFF3949AB),
        stats = MonitorRepository.computeStats(ulSeries.map { it.second })
    )

    // Connection History
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Connection History", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            if (sessions.isEmpty()) {
                Text(
                    "No completed VPN sessions recorded yet. Connect and disconnect once to populate history.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val fmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
                sessions.forEach { rec ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rec.configName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                MonitorBadge(rec.engineName, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                            Text(
                                "${fmt.format(Date(rec.startTimeMs))} → ${fmt.format(Date(rec.endTimeMs))} • ${formatDuration(rec.durationSec)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "↓ ${formatBytes(rec.rxBytes)}  ↑ ${formatBytes(rec.txBytes)}  •  ${rec.finalStatus}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorageMonitorDetail(
    snapshot: MonitorLiveSnapshot,
    samples: List<MonitorSample>,
    range: MonitorTimeRange,
    onRangeChange: (MonitorTimeRange) -> Unit
) {
    val s = snapshot.latest
    val series = samples.map { it.ts to it.storageUsedPct }
    TimeRangeBar(range, onRangeChange)
    KpiGrid(
        listOf(
            "Total Storage" to "${"%.1f".format(s.storageTotalGb)} GB",
            "Used Storage" to "${"%.1f".format(s.storageUsedGb)} GB",
            "Free Storage" to "${"%.1f".format(s.storageFreeGb)} GB",
            "Used %" to "${"%.1f".format(s.storageUsedPct)}%",
            "Nuvix Data" to "${"%.2f".format(s.appInternalMb)} MB",
            "Monitor DB" to formatBytes(snapshot.dbSizeBytes)
        )
    )
    InteractiveLineChartCard(
        title = "Storage Usage (%)",
        points = series,
        unit = "%",
        color = Color(0xFF5E35B1),
        stats = MonitorRepository.computeStats(series.map { it.second }),
        fixedMax = 100.0
    )
}

@Composable
private fun AppUsageMonitorDetail(
    snapshot: MonitorLiveSnapshot,
    samples: List<MonitorSample>,
    engineRows: List<EngineComparisonRow>,
    range: MonitorTimeRange,
    onRangeChange: (MonitorTimeRange) -> Unit
) {
    val s = snapshot.latest
    val comp = snapshot.comparison
    TimeRangeBar(range, onRangeChange)

    KpiGrid(
        listOf(
            "Nuvix RAM (PSS)" to formatMb(s.appPssMb),
            "Nuvix CPU" to "${"%.2f".format(s.cpuAppPct)}%",
            "Connected Samples" to "${comp.connectedCount}",
            "Disconnected Samples" to "${comp.disconnectedCount}"
        )
    )

    // Connected vs Disconnected comparison
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Connected vs Disconnected", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                MonitorBadge("7D avg", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ComparisonRow("RAM (Connected / Idle)", "${comp.connectedAvgPssMb?.let { formatMb(it) } ?: "—"} / ${comp.disconnectedAvgPssMb?.let { formatMb(it) } ?: "—"}")
            ComparisonRow("CPU (Connected / Idle)", "${comp.connectedAvgAppCpuPct?.let { "${"%.2f".format(it)}%" } ?: "—"} / ${comp.disconnectedAvgAppCpuPct?.let { "${"%.2f".format(it)}%" } ?: "—"}")
            ComparisonRow("Temp (Connected / Idle)", "${comp.connectedAvgTempC?.let { "${"%.1f".format(it)}°C" } ?: "—"} / ${comp.disconnectedAvgTempC?.let { "${"%.1f".format(it)}°C" } ?: "—"}")
        }
    }

    // Per-Engine comparison
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Per-Engine Comparison", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                MonitorBadge("Shared Process", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
            }
            Text(
                "Engines running inside the same Nuvix VPN process share process-level PSS & CPU counters.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (engineRows.isEmpty()) {
                Text("No connected engine samples in this time range yet.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                engineRows.forEach { row ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(row.engineName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "Avg RAM: ${formatMb(row.avgAppPssMb)}  •  Avg CPU: ${"%.2f".format(row.avgAppCpuPct)}%  •  Temp: ${"%.1f".format(row.avgBatteryTempC)}°C",
                                fontSize = 11.sp
                            )
                            Text(
                                "Sessions: ${row.sessionCount}  •  Duration: ${formatDuration(row.totalDurationSec)}  •  Samples: ${row.sampleCount}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    val pssSeries = samples.map { it.ts to it.appPssMb }
    InteractiveLineChartCard(
        title = "Nuvix PSS Over Time (MB)",
        points = pssSeries,
        unit = " MB",
        color = Color(0xFF00897B),
        stats = MonitorRepository.computeStats(pssSeries.map { it.second })
    )
}

@Composable
private fun ThermalMonitorDetail(
    snapshot: MonitorLiveSnapshot,
    samples: List<MonitorSample>,
    range: MonitorTimeRange,
    onRangeChange: (MonitorTimeRange) -> Unit
) {
    val s = snapshot.latest
    val comp = snapshot.comparison
    val series = samples.map { it.ts to it.batteryTempC.toDouble() }
    TimeRangeBar(range, onRangeChange)

    KpiGrid(
        listOf(
            "Battery Sensor" to "${"%.1f".format(s.batteryTempC)}°C",
            "Thermal Status" to snapshot.thermalLabel,
            "Throttling" to if (snapshot.isThrottling) "Yes (Severe+)" else "Normal",
            "CPU Die Temp" to "Restricted by OS"
        )
    )
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f), modifier = Modifier.fillMaxWidth()) {
        Text(
            "Note: Android reports battery sensor temperature separately from CPU die temperature. CPU thermal zones are restricted on non-root devices.",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(12.dp)
        )
    }
    InteractiveLineChartCard(
        title = "Battery Temperature History (°C)",
        points = series,
        unit = "°C",
        color = Color(0xFFD84315),
        stats = MonitorRepository.computeStats(series.map { it.second })
    )
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Thermal Comparison (Connected vs Idle)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            ComparisonRow("Connected avg", comp.connectedAvgTempC?.let { "${"%.1f".format(it)}°C" } ?: "—")
            ComparisonRow("Disconnected avg", comp.disconnectedAvgTempC?.let { "${"%.1f".format(it)}°C" } ?: "—")
        }
    }
}

@Composable
private fun DeviceInfoDetail() {
    val info = remember { MonitorRepository.getDeviceInfo() }
    val rows = listOf(
        "Manufacturer" to info.manufacturer,
        "Model" to info.model,
        "Brand" to info.brand,
        "Android Version" to "${info.androidVersion} (API ${info.sdkInt})",
        "Security Patch" to info.securityPatch,
        "Kernel" to info.kernelVersion,
        "CPU Cores" to "${info.cpuCores}",
        "Max CPU Freq" to (info.maxCpuFreqMhz?.let { "$it MHz" } ?: "Restricted"),
        "ABIs" to info.abiList,
        "Total RAM" to formatMb(info.totalRamMb),
        "Total Storage" to "${"%.1f".format(info.totalStorageGb)} GB",
        "Display" to "${info.screenResolution} (${info.densityDpi} dpi)",
        "Battery" to info.batterySummary,
        "Network" to info.networkSummary
    )
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("${info.manufacturer} ${info.model}", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            rows.forEach { (label, value) ->
                ComparisonRow(label, value)
            }
        }
    }
}

@Composable
private fun MonitorSettingsContent(
    config: MonitorConfig,
    dbSizeBytes: Long,
    sampleCount: Int,
    onUpdate: (MonitorConfig) -> Unit,
    onClear: () -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }

    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Collection & Charts", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            ToggleRow("Enable history logging", "Store periodic samples in local SQLite DB", config.historyEnabled) {
                onUpdate(config.copy(historyEnabled = it))
            }
            ToggleRow("Live chart updates", "Refresh charts while Monitor tab is open", config.liveChartsEnabled) {
                onUpdate(config.copy(liveChartsEnabled = it))
            }

            Text("Sampling Interval", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 30, 60).forEach { sec ->
                    FilterChip(
                        selected = config.sampleIntervalSec == sec,
                        onClick = { onUpdate(config.copy(sampleIntervalSec = sec)) },
                        label = { Text("${sec}s") }
                    )
                }
            }

            Text("Retention Period", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 14, 30).forEach { days ->
                    FilterChip(
                        selected = config.retentionDays == days,
                        onClick = { onUpdate(config.copy(retentionDays = days)) },
                        label = { Text("${days}d") }
                    )
                }
            }
        }
    }

    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Performance Alerts", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            ToggleRow("Enable alert notifications", "Cooldown-guarded (15m) notifications", config.alertsEnabled) {
                onUpdate(config.copy(alertsEnabled = it))
            }
            Text("RAM Threshold: ${config.ramAlertThresholdPct}%", fontSize = 12.sp)
            Slider(
                value = config.ramAlertThresholdPct.toFloat(),
                onValueChange = { onUpdate(config.copy(ramAlertThresholdPct = it.roundToInt())) },
                valueRange = 60f..98f
            )
            Text("CPU Threshold: ${config.cpuAlertThresholdPct}%", fontSize = 12.sp)
            Slider(
                value = config.cpuAlertThresholdPct.toFloat(),
                onValueChange = { onUpdate(config.copy(cpuAlertThresholdPct = it.roundToInt())) },
                valueRange = 55f..98f
            )
            Text("Battery Temp Threshold: ${"%.1f".format(config.batteryTempAlertC)}°C", fontSize = 12.sp)
            Slider(
                value = config.batteryTempAlertC,
                onValueChange = { onUpdate(config.copy(batteryTempAlertC = it)) },
                valueRange = 38f..52f
            )
        }
    }

    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Stored History", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("$sampleCount samples • ${formatBytes(dbSizeBytes)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(
                onClick = { showClearDialog = true },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clear")
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear Monitor History?") },
            text = { Text("This will delete all stored metric samples and VPN connection history records.") },
            confirmButton = {
                TextButton(onClick = {
                    onClear()
                    showClearDialog = false
                }) { Text("Clear", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}

// Reusable UI components

@Composable
private fun TimeRangeBar(selected: MonitorTimeRange, onSelect: (MonitorTimeRange) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MonitorTimeRange.entries.forEach { r ->
            FilterChip(
                selected = selected == r,
                onClick = { onSelect(r) },
                label = { Text(r.label, fontSize = 12.sp) }
            )
        }
    }
}

@Composable
private fun InteractiveLineChartCard(
    title: String,
    points: List<Pair<Long, Double>>,
    unit: String,
    color: Color,
    stats: MetricStats?,
    fixedMax: Double? = null
) {
    var selectedIndex by remember(points) { mutableStateOf<Int?>(null) }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                selectedIndex?.let { idx ->
                    val p = points.getOrNull(idx)
                    if (p != null) {
                        Text(
                            "${timeFmt.format(Date(p.first))}  •  ${"%.1f".format(p.second)}$unit",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = color
                        )
                    }
                }
            }

            if (points.size < 2) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Collecting live samples…",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val minV = if (fixedMax != null) 0.0 else (points.minOf { it.second } * 0.92)
                val maxRaw = fixedMax ?: points.maxOf { it.second }
                val maxV = if (maxRaw <= minV) minV + 1.0 else maxRaw
                val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                selectedIndex = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                            }
                        }
                ) {
                    val w = size.width
                    val h = size.height
                    val stepX = w / (points.size - 1).coerceAtLeast(1)

                    // Horizontal grid lines
                    for (g in 0..3) {
                        val y = h * (g / 3f)
                        drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    }

                    val linePath = Path()
                    val fillPath = Path()
                    points.forEachIndexed { idx, (_, value) ->
                        val x = idx * stepX
                        val norm = ((value - minV) / (maxV - minV)).coerceIn(0.0, 1.0).toFloat()
                        val y = h - (norm * (h - 12f)) - 6f
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, h)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(
                        fillPath,
                        brush = Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f)))
                    )
                    drawPath(
                        linePath,
                        color = color,
                        style = Stroke(width = 4f, cap = StrokeCap.Round)
                    )

                    selectedIndex?.let { idx ->
                        val (_, value) = points[idx]
                        val x = idx * stepX
                        val norm = ((value - minV) / (maxV - minV)).coerceIn(0.0, 1.0).toFloat()
                        val y = h - (norm * (h - 12f)) - 6f
                        drawLine(color.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, h), strokeWidth = 2f)
                        drawCircle(Color.White, radius = 8f, center = Offset(x, y))
                        drawCircle(color, radius = 5f, center = Offset(x, y))
                    }
                }
            }

            stats?.let { st ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Min ${"%.1f".format(st.min)}$unit", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Avg ${"%.1f".format(st.avg)}$unit", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Max ${"%.1f".format(st.max)}$unit", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    progress: Float?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
            .height(158.dp)
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Icon(
                    Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    value,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            // Reserved fixed-height progress slot so every 2-column card has identical height
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            } else {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                )
            }
        }
    }
}

@Composable
private fun NavigationRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun KpiGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (k, v) ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(k, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(v, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ComparisonRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.45f))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(0.55f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MonitorBadge(text: String, container: Color, content: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(container)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(text, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = content)
    }
}

private fun formatMb(mb: Double): String = if (mb >= 1024.0) "${"%.2f".format(mb / 1024.0)} GB" else "${"%.0f".format(mb)} MB"

private fun formatBytes(bytes: Long): String {
    val b = bytes.coerceAtLeast(0L).toDouble()
    return when {
        b >= 1024.0 * 1024.0 * 1024.0 -> "${"%.2f".format(b / (1024.0 * 1024.0 * 1024.0))} GB"
        b >= 1024.0 * 1024.0 -> "${"%.2f".format(b / (1024.0 * 1024.0))} MB"
        b >= 1024.0 -> "${"%.1f".format(b / 1024.0)} KB"
        else -> "${b.toLong()} B"
    }
}

private fun formatSpeed(bps: Long): String = "${formatBytes(bps)}/s"

private fun formatDuration(sec: Long): String {
    val s = sec.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val r = s % 60
    return when {
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m ${r}s"
        else -> "${r}s"
    }
}
