package com.rayclient.v2ray.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rayclient.v2ray.model.V2RayConfig
import java.io.File

@Composable
fun SingleConfigExportDialog(
    config: V2RayConfig,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val formats = remember(config) { ConfigExportManager.supportedFormats(config) }
    var selectedFormat by remember(config) { mutableStateOf(formats.firstOrNull() ?: ExportFormat.V2RAY_URI) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(selectedFormat.mimeType)
    ) { uri ->
        if (uri != null) {
            val content = ConfigExportManager.exportContent(config, selectedFormat).getOrElse {
                Toast.makeText(context, it.message ?: "Export failed", Toast.LENGTH_SHORT).show()
                return@rememberLauncherForActivityResult
            }
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(context, "Saved ${selectedFormat.label}", Toast.LENGTH_SHORT).show()
                onDismiss()
            }.onFailure {
                Toast.makeText(context, it.message ?: "Could not save file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export Configuration", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(config.remark, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(
                    "Choose a compatible format for ${config.protocol.uppercase()}:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                formats.forEach { fmt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedFormat = fmt }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selectedFormat == fmt, onClick = { selectedFormat = fmt })
                        Text(fmt.label, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            ConfigExportManager.exportContent(config, selectedFormat).onSuccess { content ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText(config.remark, content))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(context, it.message ?: "Export error", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) { Text("Copy", fontSize = 12.sp) }
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        onClick = {
                            ConfigExportManager.exportContent(config, selectedFormat).onSuccess { content ->
                                val f = File(
                                    File(context.cacheDir, "exports").apply { mkdirs() },
                                    "${ConfigExportManager.sanitizeFileName(config.remark)}.${selectedFormat.extension}"
                                )
                                f.writeText(content)
                                ConfigExportManager.shareFile(context, f, selectedFormat.mimeType, "Export ${config.remark}")
                            }.onFailure {
                                Toast.makeText(context, it.message ?: "Export error", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) { Text("Share", fontSize = 12.sp) }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val fileName = "${ConfigExportManager.sanitizeFileName(config.remark)}.${selectedFormat.extension}"
                    saveFileLauncher.launch(fileName)
                }
            ) { Text("Save File") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun BulkExportDialog(
    configs: List<V2RayConfig>,
    customCategories: List<String>,
    preselectedIds: Set<String> = emptySet(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(if (preselectedIds.isNotEmpty()) "SELECTED" else "ALL") }
    var selectedFolder by remember { mutableStateOf(customCategories.firstOrNull() ?: "") }
    val protocols = remember(configs) { configs.map { it.protocol.uppercase() }.distinct().sorted() }
    var selectedProtocol by remember { mutableStateOf(protocols.firstOrNull() ?: "") }
    var manualIds by remember { mutableStateOf(preselectedIds.ifEmpty { configs.map { it.id }.toSet() }) }
    var organizeByFolder by remember { mutableStateOf(true) }
    var lastZipFile by remember { mutableStateOf<File?>(null) }

    val targetConfigs = remember(mode, selectedFolder, selectedProtocol, manualIds, configs) {
        when (mode) {
            "ALL" -> configs
            "FOLDER" -> configs.filter { it.categories.contains(selectedFolder) }
            "PROTOCOL" -> configs.filter { it.protocol.equals(selectedProtocol, ignoreCase = true) }
            else -> configs.filter { manualIds.contains(it.id) }
        }
    }

    val saveZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        val src = lastZipFile ?: return@rememberLauncherForActivityResult
        if (uri != null && src.exists()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    src.inputStream().use { inp -> inp.copyTo(out) }
                }
                Toast.makeText(context, "ZIP saved successfully", Toast.LENGTH_SHORT).show()
                onDismiss()
            }.onFailure {
                Toast.makeText(context, it.message ?: "Save failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bulk Export (ZIP)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("ALL" to "All", "FOLDER" to "Folder", "PROTOCOL" to "Protocol", "SELECTED" to "Manual").forEach { (k, label) ->
                        FilterChip(
                            selected = mode == k,
                            onClick = { mode = k },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                when (mode) {
                    "FOLDER" -> {
                        if (customCategories.isEmpty()) {
                            Text("No custom folders created.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            customCategories.forEach { cat ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedFolder = cat },
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = selectedFolder == cat, onClick = { selectedFolder = cat })
                                    Text(cat, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                    "PROTOCOL" -> {
                        protocols.forEach { p ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedProtocol = p },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = selectedProtocol == p, onClick = { selectedProtocol = p })
                                Text(p, fontSize = 12.sp)
                            }
                        }
                    }
                    "SELECTED" -> {
                        configs.take(30).forEach { cfg ->
                            val checked = manualIds.contains(cfg.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        manualIds = if (checked) manualIds - cfg.id else manualIds + cfg.id
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = {
                                    manualIds = if (it) manualIds + cfg.id else manualIds - cfg.id
                                })
                                Text(cfg.remark, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Keep folder/protocol structure in ZIP", fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = organizeByFolder, onCheckedChange = { organizeByFolder = it })
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "${targetConfigs.size} configuration(s) ready to export with original protocol extensions.",
                        fontSize = 11.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        modifier = Modifier.weight(1f),
                        enabled = targetConfigs.isNotEmpty(),
                        onClick = {
                            val res = ConfigExportManager.createBulkZip(context, targetConfigs, organizeByFolder)
                            val z = res.zipFile
                            if (z != null) {
                                lastZipFile = z
                                Toast.makeText(
                                    context,
                                    "Exported ${res.succeeded} OK, ${res.failed} failed",
                                    Toast.LENGTH_SHORT
                                ).show()
                                ConfigExportManager.shareFile(context, z, "application/zip", "Share Nuvix Configs ZIP")
                            } else {
                                Toast.makeText(context, "Export failed for all selected items", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) { Text("Share ZIP", fontSize = 12.sp) }
                    Spacer(Modifier.width(2.dp))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = targetConfigs.isNotEmpty(),
                onClick = {
                    val res = ConfigExportManager.createBulkZip(context, targetConfigs, organizeByFolder)
                    val z = res.zipFile
                    if (z != null) {
                        lastZipFile = z
                        Toast.makeText(
                            context,
                            "Prepared ${res.succeeded} OK, ${res.failed} failed",
                            Toast.LENGTH_SHORT
                        ).show()
                        saveZipLauncher.launch("Nuvix_Configs_${System.currentTimeMillis()}.zip")
                    } else {
                        Toast.makeText(context, "Export failed for all selected items", Toast.LENGTH_SHORT).show()
                    }
                }
            ) { Text("Save ZIP") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
