package com.rayclient.v2ray.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.rayclient.v2ray.model.V2RayConfig
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    V2RAY_URI("V2Ray / Xray URI", "txt", "text/plain"),
    JSON("JSON Configuration", "json", "application/json"),
    OPENVPN("OpenVPN Profile (.ovpn)", "ovpn", "application/x-openvpn-profile"),
    WIREGUARD("WireGuard (.conf)", "conf", "text/plain"),
    AMNEZIAWG("AmneziaWG / AWG (.conf)", "conf", "text/plain"),
    SOCKS5("SOCKS5 URI / Info", "txt", "text/plain"),
    MTPROTO("MTProto Link", "txt", "text/plain"),
    NPVT("NPVT (NapsternetV)", "npvt", "text/plain"),
    NPVS("NPVS (NapsternetV)", "npvs", "text/plain")
}

data class BulkExportResult(
    val zipFile: File?,
    val succeeded: Int,
    val failed: Int,
    val errors: List<String>
)

object ConfigExportManager {

    fun supportedFormats(config: V2RayConfig): List<ExportFormat> {
        val proto = config.protocol.trim().uppercase()
        val rawLower = config.rawUri.trim().lowercase()
        val container = config.containerType.trim().uppercase()
        val formats = mutableListOf<ExportFormat>()

        when {
            container == "NPVT" || rawLower.startsWith("npvt://") || proto == "NPVT" -> {
                formats.add(ExportFormat.NPVT)
                if (config.xrayJson.isNotBlank()) formats.add(ExportFormat.JSON)
            }
            container == "NPVS" || rawLower.startsWith("npvs://") || proto == "NPVS" -> {
                formats.add(ExportFormat.NPVS)
                if (config.xrayJson.isNotBlank()) formats.add(ExportFormat.JSON)
            }
            proto == "OPENVPN" || proto == "OVPN" -> {
                formats.add(ExportFormat.OPENVPN)
                if (config.xrayJson.isNotBlank() && config.xrayJson.trim().startsWith("{")) formats.add(ExportFormat.JSON)
            }
            proto == "AMNEZIAWG" || proto == "AWG" -> {
                formats.add(ExportFormat.AMNEZIAWG)
                formats.add(ExportFormat.WIREGUARD)
            }
            proto == "WIREGUARD" || proto == "WG" -> {
                formats.add(ExportFormat.WIREGUARD)
            }
            proto == "MTPROTO" || rawLower.startsWith("tg://proxy") -> {
                formats.add(ExportFormat.MTPROTO)
                if (config.rawUri.isNotBlank()) formats.add(ExportFormat.V2RAY_URI)
            }
            proto == "SOCKS" || proto == "SOCKS5" || rawLower.startsWith("socks://") || rawLower.startsWith("socks5://") -> {
                formats.add(ExportFormat.SOCKS5)
                if (config.rawUri.isNotBlank()) formats.add(ExportFormat.V2RAY_URI)
                if (config.xrayJson.isNotBlank()) formats.add(ExportFormat.JSON)
            }
            else -> {
                // VLESS, VMESS, TROJAN, SHADOWSOCKS, HYSTERIA2, TUIC, etc.
                if (config.rawUri.isNotBlank()) formats.add(ExportFormat.V2RAY_URI)
                if (config.xrayJson.isNotBlank()) formats.add(ExportFormat.JSON)
            }
        }
        return formats.distinct()
    }

    fun defaultFormat(config: V2RayConfig): ExportFormat {
        return supportedFormats(config).firstOrNull() ?: ExportFormat.V2RAY_URI
    }

    fun exportContent(config: V2RayConfig, format: ExportFormat): Result<String> = runCatching {
        val allowed = supportedFormats(config)
        require(allowed.contains(format)) {
            "Format ${format.label} is not compatible with protocol ${config.protocol}"
        }
        when (format) {
            ExportFormat.V2RAY_URI,
            ExportFormat.MTPROTO,
            ExportFormat.NPVT,
            ExportFormat.NPVS -> {
                config.rawUri.ifBlank { config.xrayJson }
            }
            ExportFormat.SOCKS5 -> {
                if (config.rawUri.trim().startsWith("socks", ignoreCase = true)) {
                    config.rawUri
                } else {
                    buildString {
                        appendLine("socks5://${config.address}:${config.port}#${config.remark}")
                        appendLine("Host: ${config.address}")
                        appendLine("Port: ${config.port}")
                        appendLine("Name: ${config.remark}")
                    }.trim()
                }
            }
            ExportFormat.OPENVPN,
            ExportFormat.WIREGUARD,
            ExportFormat.AMNEZIAWG -> {
                val payload = config.xrayJson.ifBlank { config.rawUri }
                require(payload.isNotBlank()) { "Empty configuration content" }
                payload
            }
            ExportFormat.JSON -> {
                val trimmed = config.xrayJson.trim()
                if (trimmed.startsWith("{")) {
                    JSONObject(trimmed).toString(2)
                } else {
                    JSONObject().apply {
                        put("remark", config.remark)
                        put("protocol", config.protocol)
                        put("address", config.address)
                        put("port", config.port)
                        put("rawUri", config.rawUri)
                    }.toString(2)
                }
            }
        }
    }

    fun sanitizeFileName(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
        return cleaned.ifBlank { "config" }.take(60)
    }

    fun createBulkZip(
        context: Context,
        configs: List<V2RayConfig>,
        organizeByFolder: Boolean = true,
        preferredFormat: ExportFormat? = null
    ): BulkExportResult {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val zipFile = File(exportDir, "Nuvix_Configs_${System.currentTimeMillis()}.zip")
        val usedPaths = mutableSetOf<String>()
        var succeeded = 0
        var failed = 0
        val errors = mutableListOf<String>()

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            configs.forEachIndexed { idx, cfg ->
                runCatching {
                    val format = if (preferredFormat != null && supportedFormats(cfg).contains(preferredFormat)) {
                        preferredFormat
                    } else {
                        defaultFormat(cfg)
                    }
                    val content = exportContent(cfg, format).getOrThrow()
                    val folder = if (organizeByFolder) {
                        val firstCat = cfg.categories.firstOrNull()?.takeIf { it.isNotBlank() }
                        sanitizeFileName(firstCat ?: cfg.protocol.ifBlank { "General" })
                    } else {
                        ""
                    }
                    val baseName = sanitizeFileName(cfg.remark.ifBlank { "config_${idx + 1}" })
                    var entryPath = if (folder.isNotEmpty()) "$folder/$baseName.${format.extension}" else "$baseName.${format.extension}"
                    var dup = 1
                    while (usedPaths.contains(entryPath.lowercase())) {
                        dup++
                        entryPath = if (folder.isNotEmpty()) "$folder/${baseName}_$dup.${format.extension}" else "${baseName}_$dup.${format.extension}"
                    }
                    usedPaths.add(entryPath.lowercase())
                    zos.putNextEntry(ZipEntry(entryPath))
                    zos.write(content.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                    succeeded++
                }.onFailure { err ->
                    failed++
                    errors.add("${cfg.remark}: ${err.message ?: "Export error"}")
                }
            }
        }

        return BulkExportResult(
            zipFile = if (succeeded > 0) zipFile else null,
            succeeded = succeeded,
            failed = failed,
            errors = errors
        )
    }

    fun shareFile(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun shareText(context: Context, content: String, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, content)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
