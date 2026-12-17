package com.rayclient.v2ray.netintel

import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.vpn.VpnState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class NetIntelTab(val label: String) {
    PRIVACY("Privacy & IP"),
    SERVICES("Service Tester"),
    APPS("App Tester"),
    COMPARE("Config Comparison")
}

@Composable
fun NetworkIntelligenceScreen(
    vpnState: VpnState,
    useLocalProxy: Boolean,
    configs: List<V2RayConfig>,
    activeConfig: V2RayConfig?,
    customCategories: List<String>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val history = remember { CompatibilityHistoryManager(context) }

    var activeTab by remember { mutableStateOf(NetIntelTab.PRIVACY) }
    val isConnected = vpnState == VpnState.CONNECTED

    // Privacy & IP state
    var isRunningPrivacy by remember { mutableStateOf(false) }
    var ipReport by remember { mutableStateOf<IpIntelReport?>(null) }
    var privacyChecks by remember { mutableStateOf<List<PrivacyCheckItem>>(emptyList()) }
    var selectedCheckDetail by remember { mutableStateOf<PrivacyCheckItem?>(null) }
    var showWebRtcDialog by remember { mutableStateOf(false) }
    var webRtcStatus by remember { mutableStateOf(TestStatus.NOT_TESTED) }
    var webRtcDetail by remember { mutableStateOf("Tap Run WebRTC Check to probe ICE candidates in an embedded WebView.") }

    // Service Tester state
    var customServices by remember { mutableStateOf(history.loadCustomServices()) }
    val allServices = remember(customServices) { ServicePreset.defaults() + customServices }
    var customUrlInput by remember { mutableStateOf("https://gemini.google.com") }
    var geminiApiKeyInput by remember { mutableStateOf("") }
    var isRunningService by remember { mutableStateOf(false) }
    var serviceReport by remember { mutableStateOf<ServiceTestReport?>(null) }
    var showAddServiceDialog by remember { mutableStateOf(false) }

    // App Tester state
    var appRecords by remember { mutableStateOf(history.loadAppRecords()) }
    var appSearch by remember { mutableStateOf("") }
    var selectedAppToVerify by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Comparison state
    var selectedCompService by remember { mutableStateOf(allServices.first()) }
    var compRows by remember { mutableStateOf(history.loadComparisons()) }
    var compJob by remember { mutableStateOf<Job?>(null) }
    var isComparing by remember { mutableStateOf(false) }
    var compSelectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun statusColor(st: TestStatus): Color = when (st) {
        TestStatus.PASS -> Color(0xFF10B981)
        TestStatus.WARNING -> Color(0xFFF59E0B)
        TestStatus.FAIL -> Color(0xFFEF4444)
        TestStatus.UNKNOWN -> Color(0xFF64748B)
        TestStatus.NOT_TESTED -> Color(0xFF94A3B8)
    }

    fun rankColor(r: CompatibilityRank): Color = when (r) {
        CompatibilityRank.FUNCTIONAL -> Color(0xFF10B981)
        CompatibilityRank.ACCESSIBLE -> Color(0xFF0EA5E9)
        CompatibilityRank.LIMITED -> Color(0xFFF59E0B)
        CompatibilityRank.BLOCKED -> Color(0xFFEF4444)
        CompatibilityRank.FAILED -> Color(0xFFDC2626)
        CompatibilityRank.UNKNOWN -> Color(0xFF64748B)
    }

    fun runPrivacyScan() {
        if (isRunningPrivacy) return
        isRunningPrivacy = true
        scope.launch {
            val (ipRes, checks) = withContext(Dispatchers.IO) {
                val ip = IpInformationManager.fetchReport(useLocalProxy)
                val pr = PrivacyTestManager.runChecks(
                    isVpnConnected = isConnected,
                    useLocalProxy = useLocalProxy,
                    webRtcStatus = webRtcStatus,
                    webRtcDetail = webRtcDetail
                )
                ip to pr
            }
            ipReport = ipRes
            privacyChecks = checks
            isRunningPrivacy = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Route Banner
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Network Intelligence", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isConnected) Color(0xFF10B981).copy(alpha = 0.14f) else Color(0xFF94A3B8).copy(alpha = 0.16f)
            ) {
                Text(
                    text = if (isConnected) {
                        if (useLocalProxy) "Tunnel Proxy Active" else "VPN TUN Active"
                    } else "Direct Network",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isConnected) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        // Internal 4-Section Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NetIntelTab.entries.forEach { tab ->
                FilterChip(
                    selected = activeTab == tab,
                    onClick = { activeTab = tab },
                    label = { Text(tab.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                )
            }
        }

        when (activeTab) {
            NetIntelTab.PRIVACY -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { runPrivacyScan() },
                        enabled = !isRunningPrivacy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isRunningPrivacy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Analyzing...")
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run Privacy & IP")
                        }
                    }
                    OutlinedButton(
                        onClick = { showWebRtcDialog = true },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("WebRTC", fontSize = 12.sp)
                    }
                }

                ipReport?.let { rep ->
                    val timeFmt = remember(rep.checkedAtMs) {
                        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(rep.checkedAtMs))
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("IP & Network Profile", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(timeFmt, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                            }
                            IntelRow("Public IPv4", rep.ipv4)
                            IntelRow("Public IPv6", rep.ipv6)
                            IntelRow("Location", "${rep.country} • ${rep.city}")
                            IntelRow("ISP", rep.isp)
                            IntelRow("ASN", rep.asn)
                            IntelRow("Network Type", rep.networkType)
                            IntelRow("VPN Heuristic", rep.vpnHeuristic)
                            if (rep.hasGeoMismatch) {
                                Text(rep.note, fontSize = 11.sp, color = Color(0xFFF59E0B), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                if (privacyChecks.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Independent Security Checks", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            privacyChecks.forEach { item ->
                                val c = statusColor(item.status)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedCheckDetail = item }
                                        .padding(vertical = 6.dp, horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        Text(item.summary, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = c.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = item.status.name.replace("_", " "),
                                            color = c,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        "Tap \"Run Privacy & IP\" to inspect exit IP, ASN, ISP, DNS leak, IPv6 leak, and TLS validity over the active route.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    )
                }
            }

            NetIntelTab.SERVICES -> {
                OutlinedTextField(
                    value = customUrlInput,
                    onValueChange = { customUrlInput = it },
                    label = { Text("Custom URL to Test") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = geminiApiKeyInput,
                    onValueChange = { geminiApiKeyInput = it },
                    label = { Text("Optional Gemini API Key (memory only, never saved)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !isRunningService,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            isRunningService = true
                            scope.launch {
                                val rep = withContext(Dispatchers.IO) {
                                    ServiceCompatibilityManager.runUrlTest("Custom URL", customUrlInput, useLocalProxy)
                                }
                                serviceReport = rep
                                isRunningService = false
                            }
                        }
                    ) {
                        Text(if (isRunningService) "Testing..." else "Test URL")
                    }
                    OutlinedButton(
                        enabled = !isRunningService && geminiApiKeyInput.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        onClick = {
                            isRunningService = true
                            val keyCopy = geminiApiKeyInput
                            scope.launch {
                                val rep = withContext(Dispatchers.IO) {
                                    ServiceCompatibilityManager.testGeminiApiKey(keyCopy, useLocalProxy)
                                }
                                serviceReport = rep
                                isRunningService = false
                            }
                        }
                    ) {
                        Text("Test Gemini API", fontSize = 12.sp)
                    }
                }

                // Preset services list + Add custom
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Preset Services", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    TextButton(onClick = { showAddServiceDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", fontSize = 12.sp)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allServices.forEach { preset ->
                        AssistChip(
                            onClick = {
                                customUrlInput = preset.url
                                isRunningService = true
                                scope.launch {
                                    val rep = withContext(Dispatchers.IO) {
                                        ServiceCompatibilityManager.runUrlTest(preset.name, preset.url, useLocalProxy)
                                    }
                                    serviceReport = rep
                                    isRunningService = false
                                }
                            },
                            trailingIcon = if (preset.isCustom) {
                                {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Delete",
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable {
                                                val next = customServices.filterNot { it.id == preset.id }
                                                customServices = next
                                                history.saveCustomServices(next)
                                            }
                                    )
                                }
                            } else null,
                            label = { Text(preset.name, fontSize = 12.sp) }
                        )
                    }
                }

                serviceReport?.let { rep ->
                    val rc = rankColor(rep.rank)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(rep.serviceName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Surface(shape = RoundedCornerShape(8.dp), color = rc.copy(alpha = 0.14f)) {
                                    Text(rep.rank.label, color = rc, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                            Text(rep.summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
                            IntelRow("Failure Cause", rep.failureCause.label)
                            IntelRow("Total Latency", "${rep.totalLatencyMs} ms")
                            IntelRow("Auth Status", rep.authStatus)
                            IntelRow("Functionality", rep.functionalityStatus)
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            rep.stages.forEach { st ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(st.stageName, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "${st.status.name} • ${st.detail}${if (st.latencyMs != null) " (${st.latencyMs}ms)" else ""}",
                                        fontSize = 11.sp,
                                        color = statusColor(st.status),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            NetIntelTab.APPS -> {
                val installedApps = remember {
                    runCatching {
                        val pm = context.packageManager
                        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        pm.queryIntentActivities(mainIntent, 0)
                            .mapNotNull { ri ->
                                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                                if (pkg == context.packageName) return@mapNotNull null
                                val label = ri.loadLabel(pm)?.toString() ?: pkg
                                pkg to label
                            }
                            .distinctBy { it.first }
                            .sortedBy { it.second.lowercase() }
                    }.getOrDefault(emptyList())
                }
                val filteredApps = remember(installedApps, appSearch) {
                    if (appSearch.isBlank()) installedApps.take(40)
                    else installedApps.filter {
                        it.second.contains(appSearch, ignoreCase = true) ||
                            it.first.contains(appSearch, ignoreCase = true)
                    }.take(40)
                }

                OutlinedTextField(
                    value = appSearch,
                    onValueChange = { appSearch = it },
                    placeholder = { Text("Search installed apps (Gemini, YouTube...)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Launch an app while the VPN tunnel stays active, then record a User Verified result.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
                filteredApps.forEach { (pkg, name) ->
                    val rec = appRecords.find { it.packageName == pkg }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = rec?.let { "User Verified: ${it.rank.label}" } ?: pkg,
                                    fontSize = 11.sp,
                                    color = if (rec != null) rankColor(rec.rank) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { selectedAppToVerify = pkg to name }) {
                                    Text("Record", fontSize = 12.sp)
                                }
                                Button(
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    onClick = {
                                        val li = context.packageManager.getLaunchIntentForPackage(pkg)
                                        if (li != null) {
                                            context.startActivity(li)
                                        } else {
                                            Toast.makeText(context, "Cannot launch $name", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Text("Open", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            NetIntelTab.COMPARE -> {
                Text(
                    "Queued comparison logs the active route result without silently disconnecting your current VPN.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allServices.forEach { preset ->
                        FilterChip(
                            selected = selectedCompService.id == preset.id,
                            onClick = { selectedCompService = preset },
                            label = { Text(preset.name, fontSize = 12.sp) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        enabled = !isComparing && activeConfig != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val cfg = activeConfig ?: return@Button
                            isComparing = true
                            compJob = scope.launch {
                                val row = withContext(Dispatchers.IO) {
                                    val ip = IpInformationManager.fetchReport(useLocalProxy)
                                    val svc = ServiceCompatibilityManager.runUrlTest(selectedCompService.name, selectedCompService.url, useLocalProxy)
                                    ConfigComparisonRow(
                                        configId = cfg.id,
                                        configName = cfg.remark,
                                        protocol = cfg.protocol,
                                        ipCountry = ip.country.ifBlank { "-" },
                                        dnsStatus = if (ip.ipv4 != "-") TestStatus.PASS else TestStatus.UNKNOWN,
                                        httpsStatus = if (svc.httpCode != null && svc.httpCode in 200..399) TestStatus.PASS else TestStatus.FAIL,
                                        serviceRank = svc.rank,
                                        latencyMs = svc.totalLatencyMs,
                                        failureCause = svc.failureCause
                                    )
                                }
                                val updated = (listOf(row) + compRows.filterNot { it.configId == row.configId }).take(50)
                                compRows = updated
                                history.saveComparisons(updated)
                                isComparing = false
                            }
                        }
                    ) {
                        Text(if (isComparing) "Testing Active..." else "Test Active Config")
                    }
                    if (isComparing) {
                        OutlinedButton(
                            shape = RoundedCornerShape(14.dp),
                            onClick = {
                                compJob?.cancel()
                                isComparing = false
                            }
                        ) {
                            Text("Stop")
                        }
                    } else if (compRows.isNotEmpty()) {
                        OutlinedButton(
                            shape = RoundedCornerShape(14.dp),
                            onClick = {
                                compRows = emptyList()
                                history.saveComparisons(emptyList())
                            }
                        ) {
                            Text("Clear")
                        }
                    }
                }

                if (compRows.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Config", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.4f))
                                Text("Country", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.9f))
                                Text("HTTPS", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.7f))
                                Text("Service", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                            compRows.forEach { row ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(row.configName, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.4f))
                                    Text(row.ipCountry, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(0.9f))
                                    Text(row.httpsStatus.name, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = statusColor(row.httpsStatus), modifier = Modifier.weight(0.7f))
                                    Text(row.serviceRank.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = rankColor(row.serviceRank), modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Check detail dialog
    selectedCheckDetail?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedCheckDetail = null },
            title = { Text(item.title, fontWeight = FontWeight.Bold) },
            text = { Text("${item.status.name.replace("_", " ")}\n\n${item.details}") },
            confirmButton = {
                TextButton(onClick = { selectedCheckDetail = null }) { Text("Close") }
            }
        )
    }

    // Add custom service dialog
    if (showAddServiceDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { showAddServiceDialog = false },
            title = { Text("Add Custom Service", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service Name") }, singleLine = true)
                    OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("URL") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        val next = customServices + ServicePreset(name = name.trim(), category = "Custom", url = url.trim(), isCustom = true)
                        customServices = next
                        history.saveCustomServices(next)
                        showAddServiceDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddServiceDialog = false }) { Text("Cancel") }
            }
        )
    }

    // App User-Verified dialog
    selectedAppToVerify?.let { (pkg, name) ->
        var chosenRank by remember { mutableStateOf(CompatibilityRank.FUNCTIONAL) }
        AlertDialog(
            onDismissRequest = { selectedAppToVerify = null },
            title = { Text("Record Test: $name", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        CompatibilityRank.FUNCTIONAL,
                        CompatibilityRank.LIMITED,
                        CompatibilityRank.BLOCKED,
                        CompatibilityRank.FAILED,
                        CompatibilityRank.UNKNOWN
                    ).forEach { r ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { chosenRank = r }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = chosenRank == r, onClick = { chosenRank = r })
                            Spacer(Modifier.width(6.dp))
                            Text(r.label, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val rec = AppTestRecord(pkg, name, chosenRank, "User Verified", System.currentTimeMillis())
                    val next = listOf(rec) + appRecords.filterNot { it.packageName == pkg }
                    appRecords = next
                    history.saveAppRecords(next)
                    selectedAppToVerify = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { selectedAppToVerify = null }) { Text("Cancel") }
            }
        )
    }

    // Real WebView WebRTC ICE Probe Dialog
    if (showWebRtcDialog) {
        WebRtcProbeDialog(
            onDismiss = { showWebRtcDialog = false },
            onResult = { st, detail ->
                webRtcStatus = st
                webRtcDetail = detail
                privacyChecks = privacyChecks.map {
                    if (it.id == "webrtc") it.copy(status = st, summary = st.name, details = detail) else it
                }
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebRtcProbeDialog(
    onDismiss: () -> Unit,
    onResult: (TestStatus, String) -> Unit
) {
    var resultText by remember { mutableStateOf("Probing RTCPeerConnection ICE candidates...") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("WebRTC Leak Probe (WebView)", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(resultText, fontSize = 12.sp)
                AndroidView(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            webViewClient = WebViewClient()
                            addJavascriptInterface(object {
                                @android.webkit.JavascriptInterface
                                fun report(csv: String) {
                                    post {
                                        val ips = csv.split(",").map { it.trim() }.filter { it.isNotBlank() }.distinct()
                                        if (ips.isEmpty()) {
                                            resultText = "No ICE candidates leaked."
                                            onResult(TestStatus.PASS, "No WebRTC ICE IP candidates exposed.")
                                        } else {
                                            resultText = "Candidates: ${ips.joinToString(", ")}"
                                            onResult(TestStatus.WARNING, "Observed WebRTC ICE candidates: ${ips.joinToString(", ")}")
                                        }
                                    }
                                }
                            }, "NuvixRtc")
                            val html = """
                                <html><body><script>
                                try {
                                  var ips = [];
                                  var pc = new RTCPeerConnection({iceServers:[{urls:'stun:stun.l.google.com:19302'}]});
                                  pc.createDataChannel('t');
                                  pc.onicecandidate = function(e){
                                    if (!e || !e.candidate) { NuvixRtc.report(ips.join(',')); return; }
                                    var m = e.candidate.candidate.match(/([0-9]{1,3}(\.[0-9]{1,3}){3})/);
                                    if (m && ips.indexOf(m[1]) === -1) ips.push(m[1]);
                                  };
                                  pc.createOffer().then(function(o){ pc.setLocalDescription(o); });
                                  setTimeout(function(){ NuvixRtc.report(ips.join(',')); }, 3500);
                                } catch(err) { NuvixRtc.report(''); }
                                </script></body></html>
                            """.trimIndent()
                            loadDataWithBaseURL("https://localhost", html, "text/html", "UTF-8", null)
                        }
                    }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun IntelRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
