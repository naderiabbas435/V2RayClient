package com.rayclient.v2ray.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rayclient.v2ray.model.V2RayConfig
import com.rayclient.v2ray.parser.EditableConfigFields
import com.rayclient.v2ray.parser.OpenVpnParser
import com.rayclient.v2ray.parser.V2RayConfigParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigEditorScreen(
    config: V2RayConfig,
    onSave: (V2RayConfig) -> Unit,
    onDelete: ((V2RayConfig) -> Unit)? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var fields by remember(config.id) { mutableStateOf(V2RayConfigParser.extractEditableFields(config)) }
    var showSecret by remember { mutableStateOf(false) }

    val protoUpper = fields.protocol.uppercase()
    val isNpvContainer = protoUpper == "NPVT" || protoUpper == "NPVS"
    val isOvpn = protoUpper == "OVPN"
    val isWg = protoUpper == "WG"

    val portInt = fields.port.toIntOrNull()
    val isPortValid = isNpvContainer || (portInt != null && portInt in 1..65535)
    val isAddressValid = isNpvContainer || fields.address.isNotBlank()
    val canCopy = when {
        isNpvContainer -> !config.isPasswordProtected && config.rawUri.isNotBlank()
        isOvpn -> fields.ovpnRawConfig.isNotBlank() || config.rawUri.isNotBlank()
        else -> true
    }

    fun buildUpdatedConfig(): V2RayConfig? {
        if (isNpvContainer) {
            return config.copy(
                remark = fields.remark.trim().ifBlank { config.remark }
            )
        }
        if (!isPortValid || !isAddressValid) return null

        if (isOvpn) {
            val baseOvpn = fields.ovpnRawConfig.ifBlank { config.ovpnConfig.ifBlank { config.rawUri } }
            val updatedOvpn = OpenVpnParser.applyEdits(
                originalOvpn = baseOvpn,
                host = fields.address,
                port = portInt!!,
                proto = fields.ovpnProto,
                cipher = fields.ovpnCipher,
                auth = fields.ovpnAuth
            )
            return config.copy(
                remark = fields.remark.trim().ifBlank { config.remark },
                address = fields.address.trim(),
                port = portInt,
                transport = fields.ovpnProto.uppercase(),
                security = fields.ovpnCipher.ifBlank { "TLS" },
                rawUri = updatedOvpn,
                ovpnConfig = updatedOvpn,
                ovpnUsername = fields.ovpnUsername.trim(),
                ovpnPassword = fields.ovpnPassword
            )
        }

        val rebuiltUri = V2RayConfigParser.buildUriFromFields(fields)
        if (rebuiltUri.isBlank()) {
            return config.copy(
                remark = fields.remark.ifBlank { config.remark },
                address = fields.address.trim(),
                port = portInt!!
            )
        }
        val parsed = V2RayConfigParser.parseSingleUri(rebuiltUri) ?: return null
        return config.copy(
            remark = fields.remark.ifBlank { parsed.remark },
            address = parsed.address,
            port = parsed.port,
            transport = parsed.transport,
            security = parsed.security,
            rawUri = rebuiltUri,
            xrayJson = parsed.xrayJson
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Edit ${fields.protocol} Config", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (canCopy) {
                        IconButton(onClick = {
                            val updated = buildUpdatedConfig()
                            val textToCopy = when {
                                isOvpn -> updated?.ovpnConfig ?: config.ovpnConfig.ifBlank { config.rawUri }
                                else -> updated?.rawUri ?: config.rawUri
                            }
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Nuvix Config", textToCopy))
                            Toast.makeText(context, "Config copied", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy")
                        }
                    }
                    if (onDelete != null) {
                        IconButton(onClick = { onDelete(config) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444))
                        }
                    }
                    IconButton(
                        enabled = isPortValid && isAddressValid,
                        onClick = {
                            val updated = buildUpdatedConfig()
                            if (updated != null) {
                                onSave(updated)
                            } else {
                                Toast.makeText(context, "Invalid config parameters", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("General", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)

            EditorField("Name / Remark", fields.remark) { fields = fields.copy(remark = it) }

            if (!isNpvContainer) {
                EditorField(
                    label = if (isWg) "Endpoint Host (IP or Domain)" else "Address (IP or Domain)",
                    value = fields.address,
                    isError = !isAddressValid
                ) { fields = fields.copy(address = it) }
                EditorField(
                    label = "Port (1 - 65535)",
                    value = fields.port,
                    isError = !isPortValid,
                    keyboardType = KeyboardType.Number
                ) { fields = fields.copy(port = it) }
            }

            Spacer(Modifier.height(4.dp))
            Text("${fields.protocol} Settings", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)

            when (protoUpper) {
                "VLESS" -> {
                    SecretEditorField("UUID", fields.uuidOrPassword, showSecret, { showSecret = !showSecret }) {
                        fields = fields.copy(uuidOrPassword = it)
                    }
                    EditorField("Encryption", fields.encryption) { fields = fields.copy(encryption = it) }
                    EditorField("Flow (e.g. xtls-rprx-vision)", fields.flow) { fields = fields.copy(flow = it) }
                    EditorField("Network (tcp, ws, grpc, xhttp, httpupgrade)", fields.network) { fields = fields.copy(network = it) }
                    EditorField("Path / ServiceName", fields.path) { fields = fields.copy(path = it) }
                    EditorField("Host", fields.hostHeader) { fields = fields.copy(hostHeader = it) }
                    EditorField("Security (none, tls, reality)", fields.security) { fields = fields.copy(security = it) }
                    EditorField("SNI", fields.sni) { fields = fields.copy(sni = it) }
                    EditorField("Fingerprint", fields.fingerprint) { fields = fields.copy(fingerprint = it) }
                    if (fields.security.equals("reality", ignoreCase = true)) {
                        EditorField("Public Key (pbk)", fields.publicKey) { fields = fields.copy(publicKey = it) }
                        EditorField("Short ID (sid)", fields.shortId) { fields = fields.copy(shortId = it) }
                        EditorField("SpiderX (spx)", fields.spiderX) { fields = fields.copy(spiderX = it) }
                    }
                }
                "VMESS" -> {
                    SecretEditorField("UUID", fields.uuidOrPassword, showSecret, { showSecret = !showSecret }) {
                        fields = fields.copy(uuidOrPassword = it)
                    }
                    EditorField("AlterId", fields.alterId, keyboardType = KeyboardType.Number) { fields = fields.copy(alterId = it) }
                    EditorField("Security / Cipher (auto, aes-128-gcm, none)", fields.encryption) { fields = fields.copy(encryption = it) }
                    EditorField("Network (tcp, ws, grpc, xhttp)", fields.network) { fields = fields.copy(network = it) }
                    EditorField("Path / ServiceName", fields.path) { fields = fields.copy(path = it) }
                    EditorField("Host", fields.hostHeader) { fields = fields.copy(hostHeader = it) }
                    EditorField("TLS (none, tls)", fields.security) { fields = fields.copy(security = it) }
                    EditorField("SNI", fields.sni) { fields = fields.copy(sni = it) }
                    EditorField("Fingerprint", fields.fingerprint) { fields = fields.copy(fingerprint = it) }
                    EditorField("ALPN", fields.alpn) { fields = fields.copy(alpn = it) }
                }
                "TROJAN" -> {
                    SecretEditorField("Password", fields.uuidOrPassword, showSecret, { showSecret = !showSecret }) {
                        fields = fields.copy(uuidOrPassword = it)
                    }
                    EditorField("Network (tcp, ws, grpc, xhttp)", fields.network) { fields = fields.copy(network = it) }
                    EditorField("Path / ServiceName", fields.path) { fields = fields.copy(path = it) }
                    EditorField("Host", fields.hostHeader) { fields = fields.copy(hostHeader = it) }
                    EditorField("Security (tls, reality, none)", fields.security) { fields = fields.copy(security = it) }
                    EditorField("SNI", fields.sni) { fields = fields.copy(sni = it) }
                    EditorField("Fingerprint", fields.fingerprint) { fields = fields.copy(fingerprint = it) }
                    EditorField("ALPN", fields.alpn) { fields = fields.copy(alpn = it) }
                    if (fields.security.equals("reality", ignoreCase = true)) {
                        EditorField("Public Key (pbk)", fields.publicKey) { fields = fields.copy(publicKey = it) }
                        EditorField("Short ID (sid)", fields.shortId) { fields = fields.copy(shortId = it) }
                        EditorField("SpiderX (spx)", fields.spiderX) { fields = fields.copy(spiderX = it) }
                    }
                }
                "SS" -> {
                    EditorField("Method / Cipher", fields.ssMethod) { fields = fields.copy(ssMethod = it) }
                    SecretEditorField("Password", fields.uuidOrPassword, showSecret, { showSecret = !showSecret }) {
                        fields = fields.copy(uuidOrPassword = it)
                    }
                    EditorField("Plugin (optional)", fields.ssPlugin) { fields = fields.copy(ssPlugin = it) }
                    EditorField("Plugin Options (optional)", fields.ssPluginOpts) { fields = fields.copy(ssPluginOpts = it) }
                }
                "SOCKS5" -> {
                    EditorField("Username (optional)", fields.socksUser) { fields = fields.copy(socksUser = it) }
                    SecretEditorField("Password (optional)", fields.uuidOrPassword, showSecret, { showSecret = !showSecret }) {
                        fields = fields.copy(uuidOrPassword = it)
                    }
                }
                "WG" -> {
                    SecretEditorField("Interface Private Key", fields.uuidOrPassword, showSecret, { showSecret = !showSecret }) {
                        fields = fields.copy(uuidOrPassword = it)
                    }
                    EditorField("Peer Public Key", fields.wgPublicKey) { fields = fields.copy(wgPublicKey = it) }
                    EditorField("Interface Address (e.g. 10.0.0.2/32)", fields.wgAddress) { fields = fields.copy(wgAddress = it) }
                    EditorField("MTU", fields.wgMtu, keyboardType = KeyboardType.Number) { fields = fields.copy(wgMtu = it) }
                    EditorField("Allowed IPs", fields.wgAllowedIps) { fields = fields.copy(wgAllowedIps = it) }
                    EditorField("DNS (optional)", fields.wgDns) { fields = fields.copy(wgDns = it) }
                    SecretEditorField("Preshared Key (optional)", fields.wgPresharedKey, showSecret, { showSecret = !showSecret }) {
                        fields = fields.copy(wgPresharedKey = it)
                    }
                    EditorField("Reserved (optional, e.g. 1,2,3)", fields.wgReserved) { fields = fields.copy(wgReserved = it) }
                }
                "OVPN" -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("udp", "tcp").forEach { protoOption ->
                            FilterChip(
                                selected = fields.ovpnProto.equals(protoOption, ignoreCase = true),
                                onClick = { fields = fields.copy(ovpnProto = protoOption) },
                                label = { Text("Proto: ${protoOption.uppercase()}") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    EditorField("Cipher (e.g. AES-256-GCM)", fields.ovpnCipher) { fields = fields.copy(ovpnCipher = it) }
                    EditorField("Auth Digest (e.g. SHA256)", fields.ovpnAuth) { fields = fields.copy(ovpnAuth = it) }
                    EditorField("Username (optional)", fields.ovpnUsername) { fields = fields.copy(ovpnUsername = it) }
                    SecretEditorField("Password (optional)", fields.ovpnPassword, showSecret, { showSecret = !showSecret }) {
                        fields = fields.copy(ovpnPassword = it)
                    }
                    OutlinedTextField(
                        value = fields.ovpnRawConfig,
                        onValueChange = { fields = fields.copy(ovpnRawConfig = it) },
                        label = { Text("Raw .ovpn Profile") },
                        minLines = 6,
                        maxLines = 12,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                "NPVT", "NPVS" -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "$protoUpper Container Details",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            ReadOnlyMetaRow("File Type", ".$protoUpper".lowercase())
                            if (fields.sourceFileName.isNotBlank()) {
                                ReadOnlyMetaRow("Source File", fields.sourceFileName)
                            }
                            ReadOnlyMetaRow(
                                "Protection",
                                if (fields.isPasswordProtected) "Password Unlocked (Protected)" else "Standard Container"
                            )
                            if (!fields.isPasswordProtected && fields.address.isNotBlank()) {
                                ReadOnlyMetaRow("Endpoint", "${fields.address}:${fields.port}")
                            }
                            if (fields.network.isNotBlank() || fields.security.isNotBlank()) {
                                ReadOnlyMetaRow(
                                    "Transport / Security",
                                    listOf(fields.network, fields.security).filter { it.isNotBlank() }.joinToString(" • ")
                                )
                            }
                            Text(
                                text = "This container's internal tunnel settings are locked. You can rename or remove it here without re-entering the file password.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canCopy) {
                    OutlinedButton(
                        onClick = {
                            val updated = buildUpdatedConfig()
                            val textToCopy = when {
                                isOvpn -> updated?.ovpnConfig ?: config.ovpnConfig.ifBlank { config.rawUri }
                                else -> updated?.rawUri ?: config.rawUri
                            }
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Nuvix Config", textToCopy))
                            Toast.makeText(context, "Config copied", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isOvpn || isWg) "Copy Config" else "Copy Link")
                    }
                } else if (onDelete != null) {
                    OutlinedButton(
                        onClick = { onDelete(config) },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete")
                    }
                }
                Button(
                    enabled = isPortValid && isAddressValid,
                    onClick = {
                        val updated = buildUpdatedConfig()
                        if (updated != null) onSave(updated)
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Changes", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ReadOnlyMetaRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun EditorField(
    label: String,
    value: String,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = isError,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun SecretEditorField(
    label: String,
    value: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = onToggleVisible) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = "Toggle Visibility"
                )
            }
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    )
}
