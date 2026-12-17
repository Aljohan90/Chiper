package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.MetadataCategory
import com.example.crypto.MetadataEngine
import com.example.crypto.MetadataEntry
import com.example.crypto.MetadataSeverity
import com.example.data.StorageLocationEntity
import com.example.ui.MetadataScannerUiState
import com.example.ui.MetadataScraperUiState
import com.example.ui.MetadataToolkitDelegate
import com.example.ui.ReportExportFormat
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate950

@Composable
fun MetadataScannerSection(
    state: MetadataScannerUiState,
    delegate: MetadataToolkitDelegate,
    onCopySecret: (String, String) -> Unit
) {
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) delegate.scanSingleFile(uri)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) delegate.scanSingleFile(uri)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("FORENSIC METADATA SCANNER", style = MaterialTheme.typography.labelSmall, color = Cyan400)
            Text(
                "Inspects photos, PDFs, Office docs (DOCX/XLSX/PPTX), and ZIPs offline for hidden GPS coordinates, camera serials, author names, and timestamps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("meta_scan_pick_file_button")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan File")
                }
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("meta_scan_pick_photo_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Photo")
                }
            }

            if (state.isScanning) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Cyan400)
                    Text("Analyzing binary containers & headers...", style = MaterialTheme.typography.bodySmall)
                }
            }

            state.error?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold)
            }

            state.scanResult?.let { scan ->
                val riskColor = when {
                    scan.riskScore >= 50 -> Rose500
                    scan.riskScore >= 20 -> Amber400
                    else -> Emerald400
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Slate950,
                    border = BorderStroke(1.dp, riskColor.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    scan.fileName,
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Text(
                                    "${scan.fileFormat} • ${MetadataEngine.formatBytes(scan.fileSizeBytes)} • ${scan.entries.size} tag(s)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Slate400
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = riskColor.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, riskColor)
                            ) {
                                Text(
                                    text = "RISK ${scan.riskScore}/100",
                                    color = riskColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { (scan.riskScore / 100f).coerceIn(0f, 1f) },
                            color = riskColor,
                            trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )

                        Text(
                            scan.scrubSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate200
                        )
                    }
                }

                if (scan.entries.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.selectedCategory == null,
                            onClick = { delegate.selectCategoryFilter(null) },
                            label = { Text("All (${scan.entries.size})") }
                        )
                        MetadataCategory.entries.forEach { cat ->
                            val count = scan.entries.count { it.category == cat }
                            if (count > 0) {
                                FilterChip(
                                    selected = state.selectedCategory == cat,
                                    onClick = { delegate.selectCategoryFilter(cat) },
                                    label = { Text("${cat.label} ($count)") }
                                )
                            }
                        }
                    }

                    val filtered = state.selectedCategory?.let { cat ->
                        scan.entries.filter { it.category == cat }
                    } ?: scan.entries

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        filtered.forEach { entry ->
                            MetadataEntryCard(entry = entry, onCopySecret = onCopySecret)
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Emerald500.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = Emerald400)
                            Text(
                                "No hidden identifying metadata tags detected in this file.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Emerald400
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = delegate::sendScannedToScraper,
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("meta_scan_send_to_scraper_button")
                    ) {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scrub Tags", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = delegate::sendScannedToFileEncrypt,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("meta_scan_send_to_encrypt_button")
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scrub & Encrypt")
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val json = MetadataEngine.exportScanReportJson(listOf(scan))
                            onCopySecret(json, "JSON metadata report copied")
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("meta_scan_copy_json_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy JSON")
                    }
                    OutlinedButton(
                        onClick = delegate::clearScanner,
                        modifier = Modifier.height(48.dp).testTag("meta_scan_clear_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear scan", tint = Rose500)
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataEntryCard(
    entry: MetadataEntry,
    onCopySecret: (String, String) -> Unit
) {
    val badgeColor = when (entry.severity) {
        MetadataSeverity.HIGH -> Rose500
        MetadataSeverity.MEDIUM -> Amber400
        MetadataSeverity.INFO -> Cyan400
    }
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Slate950,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        entry.severity.label,
                        color = badgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${entry.category.label} • ${entry.source}",
                        color = Slate400,
                        fontSize = 10.sp
                    )
                }
                Text(entry.key, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = Color.White)
                Text(entry.value, fontFamily = JetBrainsMono, fontSize = 11.sp, color = Cyan400)
            }
            IconButton(onClick = { onCopySecret("${entry.key}: ${entry.value}", "Metadata tag copied") }) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copy metadata tag", tint = Emerald400, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun MetadataScraperSection(
    state: MetadataScraperUiState,
    storageLocations: List<StorageLocationEntity>,
    delegate: MetadataToolkitDelegate,
    onCopySecret: (String, String) -> Unit
) {
    val scrubFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) delegate.selectFileForScrubbing(uri)
    }
    val scrubPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) delegate.selectFileForScrubbing(uri)
    }
    val saveCleanFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(state.selectedScrubScan?.mimeType ?: "application/octet-stream")
    ) { destUri ->
        if (destUri != null) delegate.scrubSelectedFileToUri(destUri)
    }

    val batchFilesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) delegate.scrapeBatchFiles(uris)
    }
    val batchPhotosPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) delegate.scrapeBatchFiles(uris)
    }
    val saveReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(state.reportFormat.mimeType)
    ) { destUri ->
        if (destUri != null) delegate.saveReportToUri(destUri)
    }

    // Card 1: Lossless Metadata Scrubber (Scrape off identifying tags)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("METADATA SCRUBBER (STRIP IDENTIFYING TAGS)", style = MaterialTheme.typography.labelSmall, color = Emerald400)
            Text(
                "Losslessly scrapes off EXIF GPS, camera IDs, PNG text chunks, PDF author/XMP headers, and Office docProps without degrading image quality.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { scrubFilePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("meta_scrub_pick_file_button")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick File")
                }
                OutlinedButton(
                    onClick = { scrubPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("meta_scrub_pick_photo_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Photo")
                }
            }

            if (state.isScrubbing && state.selectedScrubScan == null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Emerald400)
                    Text("Inspecting file containers before scrubbing...", style = MaterialTheme.typography.bodySmall)
                }
            }

            state.selectedScrubScan?.let { scan ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Slate950,
                    border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(scan.fileName, fontFamily = JetBrainsMono, fontSize = 12.sp, color = Emerald400, fontWeight = FontWeight.Bold)
                        Text(
                            "${scan.fileFormat} • ${MetadataEngine.formatBytes(scan.fileSizeBytes)} • ${scan.entries.size} tag(s) detected (Risk ${scan.riskScore}/100)",
                            style = MaterialTheme.typography.labelSmall,
                            color = Slate400
                        )
                    }
                }

                Button(
                    onClick = {
                        val defaultName = MetadataEngine.buildCleanFileName(scan.fileName, scan.fileFormat, scan.mimeType)
                        saveCleanFileLauncher.launch(defaultName)
                    },
                    enabled = !state.isScrubbing,
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("meta_scrub_save_clean_button")
                ) {
                    if (state.isScrubbing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Scrape Off & Save Clean Copy", fontWeight = FontWeight.Bold)
                    }
                }

                if (storageLocations.isNotEmpty() && !state.isScrubbing) {
                    Text("Or save scrubbed copy directly to Mounted Storage:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        storageLocations.forEach { loc ->
                            OutlinedButton(
                                onClick = { delegate.scrubSelectedFileToMountedStorage(loc) },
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

            state.lastScrubResult?.let { done ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Emerald500.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Scrubbed: ${done.cleanFileName}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Emerald400)
                        Text(
                            "${MetadataEngine.formatBytes(done.originalSizeBytes)} -> ${MetadataEngine.formatBytes(done.cleanSizeBytes)} • ${done.removedCount} tag(s) removed",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(done.scrubMethod, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            state.scrubStatus?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Emerald400) }
            state.scrubError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold) }
        }
    }

    // Card 2: Batch Metadata Scraper (Harvest & Export JSON/TXT Audit Reports)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("BATCH METADATA SCRAPER (AUDIT & EXPORT)", style = MaterialTheme.typography.labelSmall, color = Cyan400)
            Text(
                "Harvest hidden metadata across multiple files, photos, or an entire mounted Drive/USB folder into an offline JSON or plaintext forensic report.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { batchFilesPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("meta_batch_pick_files_button")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scrape Files")
                }
                OutlinedButton(
                    onClick = { batchPhotosPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("meta_batch_pick_photos_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scrape Photos")
                }
            }

            if (storageLocations.isNotEmpty()) {
                Text("Or scrape an entire Mounted Vault folder:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    storageLocations.forEach { loc ->
                        OutlinedButton(
                            onClick = { delegate.scrapeMountedFolder(loc) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(loc.label, maxLines = 1)
                        }
                    }
                }
            }

            if (state.isScrapingBatch) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Cyan400)
                    Text("Scraping metadata from selected files...", style = MaterialTheme.typography.bodySmall)
                }
            }

            state.batchError?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold)
            }

            if (state.batchItems.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.batchItems.forEach { item ->
                        val riskColor = when {
                            item.result.riskScore >= 50 -> Rose500
                            item.result.riskScore >= 20 -> Amber400
                            else -> Emerald400
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Slate950,
                            border = BorderStroke(1.dp, riskColor.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = "${item.result.fileName} (${item.result.entries.size} • R${item.result.riskScore})",
                                fontSize = 11.sp,
                                color = riskColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = state.reportFormat == fmt,
                            onClick = { delegate.setReportFormat(fmt) },
                            label = { Text(fmt.label) },
                            modifier = Modifier.testTag("meta_report_format_${fmt.name.lowercase()}")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Slate950,
                    border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 240.dp)
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                        Text(
                            text = state.generatedReport,
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = Cyan400
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onCopySecret(state.generatedReport, "Metadata scraper report copied") },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("meta_batch_copy_report_button")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    Button(
                        onClick = {
                            saveReportLauncher.launch(
                                "ciphervault_metadata_report_${System.currentTimeMillis()}.${state.reportFormat.extension}"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("meta_batch_export_report_button")
                    ) {
                        Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = delegate::clearScraper,
                        modifier = Modifier.height(48.dp).testTag("meta_batch_clear_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear scraper", tint = Rose500)
                    }
                }
            }
        }
    }
}

enum class MetadataViewMode(val label: String) {
    INSPECT("Forensic Scanner"),
    SCRUB("Lossless Scrubber & Batch")
}

@Composable
fun UnifiedMetadataSection(
    scannerState: MetadataScannerUiState,
    scraperState: MetadataScraperUiState,
    storageLocations: List<StorageLocationEntity>,
    delegate: MetadataToolkitDelegate,
    onCopySecret: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var mode by remember { mutableStateOf(MetadataViewMode.INSPECT) }

    LaunchedEffect(scraperState.selectedScrubUri) {
        if (scraperState.selectedScrubUri != null && mode == MetadataViewMode.INSPECT) {
            mode = MetadataViewMode.SCRUB
        }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetadataViewMode.entries.forEach { item ->
                FilterChip(
                    selected = mode == item,
                    onClick = { mode = item },
                    label = { Text(item.label) },
                    modifier = Modifier.testTag("meta_mode_${item.name.lowercase()}")
                )
            }
        }

        when (mode) {
            MetadataViewMode.INSPECT -> {
                MetadataScannerSection(
                    state = scannerState,
                    delegate = delegate,
                    onCopySecret = onCopySecret
                )
            }
            MetadataViewMode.SCRUB -> {
                MetadataScraperSection(
                    state = scraperState,
                    storageLocations = storageLocations,
                    delegate = delegate,
                    onCopySecret = onCopySecret
                )
            }
        }
    }
}

