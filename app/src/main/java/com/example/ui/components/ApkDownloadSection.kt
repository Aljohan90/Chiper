package com.example.ui.components

import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.MetadataEngine
import com.example.data.ApkExportHelper
import com.example.data.ApkPackageInfo
import com.example.data.StorageLocationEntity
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ApkDownloadSection(
    storageLocations: List<StorageLocationEntity>,
    onExportToMountedStorage: (StorageLocationEntity) -> Unit,
    onCopyChecksum: (String, String) -> Unit,
    onShowStatus: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apkInfo by remember { mutableStateOf<ApkPackageInfo?>(null) }
    var isWorking by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        apkInfo = withContext(Dispatchers.IO) { ApkExportHelper.inspectInstalledApk(context) }
    }

    val saveApkLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ApkExportHelper.APK_MIME_TYPE)
    ) { destUri ->
        if (destUri != null) {
            isWorking = true
            errorMsg = null
            statusMsg = null
            scope.launch {
                val res = withContext(Dispatchers.IO) { ApkExportHelper.exportApkToUri(context, destUri) }
                isWorking = false
                res.onSuccess { bytes ->
                    val name = apkInfo?.fileName ?: "CipherVault.apk"
                    statusMsg = "Saved $name (${MetadataEngine.formatBytes(bytes)})."
                    onShowStatus("APK installer saved.")
                }.onFailure { err ->
                    errorMsg = err.localizedMessage ?: "Failed to save .apk file."
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.Android, contentDescription = null, tint = Emerald400, modifier = Modifier.size(18.dp))
            Text(
                text = "App Installer (.apk)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Emerald400
            )
        }
        Text(
            text = "Download or share this app's signed .apk install package for offline backup or sideloading onto another Android device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp
        )

        val info = apkInfo
        if (info == null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Cyan400)
                Text("Inspecting installed .apk package...", style = MaterialTheme.typography.bodySmall)
            }
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Slate950,
                border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = info.fileName,
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Slate200
                    )
                    Text(
                        text = if (info.sourceAvailable) {
                            "v${info.versionName} (Build ${info.versionCode}) • ${MetadataEngine.formatBytes(info.sizeBytes)}"
                        } else {
                            "v${info.versionName} (Build ${info.versionCode}) • Runtime APK path unavailable"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Slate400
                    )
                    if (info.sha256.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "SHA-256: ${info.sha256.take(24)}...",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = Cyan400,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onCopyChecksum(info.sha256, "APK SHA-256 checksum copied") },
                                modifier = Modifier.testTag("copy_apk_sha256_button")
                            ) {
                                Icon(
                                    Icons.Default.ContentCopy,
                                    contentDescription = "Copy APK SHA-256 checksum",
                                    tint = Emerald400,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            val canExport = info.sourceAvailable && !isWorking
            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        isWorking = true
                        errorMsg = null
                        statusMsg = null
                        scope.launch {
                            val res = withContext(Dispatchers.IO) { ApkExportHelper.downloadApkToSystemDownloads(context) }
                            isWorking = false
                            res.onSuccess { path ->
                                statusMsg = "Downloaded to $path"
                                onShowStatus("Downloaded ${info.fileName} to Downloads.")
                            }.onFailure { err ->
                                errorMsg = err.localizedMessage ?: "Download failed."
                            }
                        }
                    } else {
                        saveApkLauncher.launch(info.fileName)
                    }
                },
                enabled = canExport,
                colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("settings_download_apk_button")
            ) {
                if (isWorking) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Download ${info.fileName}", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { saveApkLauncher.launch(info.fileName) },
                    enabled = canExport,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("settings_save_apk_as_button")
                ) {
                    Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save As...", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        isWorking = true
                        errorMsg = null
                        scope.launch {
                            val res = withContext(Dispatchers.IO) { ApkExportHelper.prepareShareableApkUri(context) }
                            isWorking = false
                            res.onSuccess { shareUri ->
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = ApkExportHelper.APK_MIME_TYPE
                                    putExtra(Intent.EXTRA_STREAM, shareUri)
                                    putExtra(Intent.EXTRA_SUBJECT, info.fileName)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share ${info.fileName}"))
                            }.onFailure { err ->
                                errorMsg = err.localizedMessage ?: "Unable to share .apk."
                            }
                        }
                    },
                    enabled = canExport,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("settings_share_apk_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share .apk", maxLines = 1)
                }
            }

            if (storageLocations.isNotEmpty() && info.sourceAvailable) {
                Text(
                    "Or save .apk directly to Mounted Storage:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    storageLocations.forEach { loc ->
                        OutlinedButton(
                            onClick = { onExportToMountedStorage(loc) },
                            enabled = !isWorking,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(loc.label, maxLines = 1)
                        }
                    }
                }
            }
        }

        statusMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Emerald400, fontWeight = FontWeight.SemiBold) }
        errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold) }

        Spacer(Modifier.height(8.dp))

        // iOS Installation & PWA Section
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Slate950,
            border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Default.Devices,
                        contentDescription = null,
                        tint = Cyan400,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "iPhone / iPad (iOS) Installation",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Cyan400
                    )
                }
                Text(
                    text = "iOS requires cryptographic apps to be installed via Progressive Web App (PWA) profile or web runtime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate400,
                    fontSize = 11.sp
                )
                Text(
                    text = "1. Open Safari on your iPhone or iPad.\n2. Navigate to the CipherVault web deployment URL.\n3. Tap the Share button in Safari toolbar.\n4. Select 'Add to Home Screen' to install CipherVault as a native standalone app icon.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Slate200,
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMono
                )

                Spacer(Modifier.height(4.dp))

                val ipaLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/octet-stream")
                ) { destUri ->
                    if (destUri != null) {
                        isWorking = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                runCatching {
                                    val ipaFile = com.example.data.IpaExportHelper.generateIpaArchive(context).getOrThrow()
                                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                                        ipaFile.inputStream().use { it.copyTo(out) }
                                    } ?: error("Unable to write IPA.")
                                }
                            }
                            isWorking = false
                            res.onSuccess {
                                statusMsg = "Saved CipherVault-iOS-v1.0.ipa successfully."
                                onShowStatus("iOS .ipa archive saved.")
                            }.onFailure { err ->
                                errorMsg = err.localizedMessage ?: "Failed to save IPA."
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            isWorking = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { com.example.data.IpaExportHelper.downloadIpaToSystemDownloads(context) }
                                isWorking = false
                                res.onSuccess { path ->
                                    statusMsg = "Downloaded to $path"
                                    onShowStatus("Downloaded iOS .ipa package to Downloads.")
                                }.onFailure { err ->
                                    errorMsg = err.localizedMessage ?: "Download failed."
                                }
                            }
                        },
                        enabled = !isWorking,
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).height(44.dp).testTag("download_ipa_button")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Download .ipa", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            isWorking = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) { com.example.data.IpaExportHelper.prepareShareableIpaUri(context) }
                                isWorking = false
                                res.onSuccess { uri ->
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/octet-stream"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "CipherVault-iOS-v1.0.ipa")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Share .ipa package"))
                                }.onFailure { err ->
                                    errorMsg = err.localizedMessage ?: "Unable to share .ipa."
                                }
                            }
                        },
                        enabled = !isWorking,
                        modifier = Modifier.weight(1f).height(44.dp).testTag("share_ipa_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share .ipa", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
