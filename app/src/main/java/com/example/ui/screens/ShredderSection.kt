package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.MetadataEngine
import com.example.crypto.ShredLogLevel
import com.example.crypto.ShredStandard
import com.example.data.SafFileItem
import com.example.data.StorageLocationEntity
import com.example.ui.ShredderUiState
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate950

@Composable
fun ShredderSection(
    state: ShredderUiState,
    storageLocations: List<StorageLocationEntity>,
    onAddTargets: (List<Uri>) -> Unit,
    onRemoveTarget: (Uri) -> Unit,
    onClearQueue: () -> Unit,
    onSelectStandard: (ShredStandard) -> Unit,
    onToggleScrambleName: (Boolean) -> Unit,
    onToggleVerifyFinalPass: (Boolean) -> Unit,
    onLoadMountedFiles: (StorageLocationEntity) -> Unit,
    onCloseMountedBrowser: () -> Unit,
    onAddMountedFile: (SafFileItem) -> Unit,
    onExecuteShred: () -> Unit
) {
    var showConfirmDialog by remember { mutableStateOf(false) }

    val filesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) onAddTargets(uris)
    }
    val photosPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { uris ->
        if (uris.isNotEmpty()) onAddTargets(uris)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Rose500.copy(alpha = 0.45f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Rose500, modifier = Modifier.size(20.dp))
                    Text("MILITARY-GRADE SECURE FILE SHREDDER", style = MaterialTheme.typography.labelSmall, color = Rose500)
                }

                Text(
                    "Overwrites target file sectors across multiple aligned passes with fsync() flushing, verifies the final wipe, scrambles filename metadata, and permanently unlinks the file.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Slate950,
                    border = BorderStroke(1.dp, Amber400.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = Amber400, modifier = Modifier.size(18.dp))
                        Text(
                            "Shredding is permanent and bypasses Trash. On flash/FBE storage with controller wear-leveling, combine encryption before creation with multi-pass overwrite on deletion.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate200
                        )
                    }
                }

                // File & Photo Queue Pickers
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { filesPicker.launch(arrayOf("*/*")) },
                        enabled = !state.isShredding,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("shred_pick_files_button")
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Files")
                    }
                    OutlinedButton(
                        onClick = { photosPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                        enabled = !state.isShredding,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("shred_pick_photos_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Media")
                    }
                }

                // Mounted Storage Quick Browse
                if (storageLocations.isNotEmpty()) {
                    Text(
                        "Or select files from Mounted Vault Storage (Drive / USB / Folder):",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        storageLocations.forEach { loc ->
                            OutlinedButton(
                                onClick = { onLoadMountedFiles(loc) },
                                enabled = !state.isShredding,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(loc.label, maxLines = 1)
                            }
                        }
                    }
                }

                // Inline Mounted Folder Picker
                state.mountedLocation?.let { loc ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Slate950,
                        border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.45f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Files in ${loc.label}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Cyan400,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(onClick = onCloseMountedBrowser) {
                                    Icon(Icons.Default.Close, contentDescription = "Close folder list", tint = Slate400)
                                }
                            }
                            if (state.isLoadingMountedFiles) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Cyan400)
                                    Text("Listing files...", style = MaterialTheme.typography.bodySmall, color = Slate200)
                                }
                            } else {
                                state.mountedFiles.take(15).forEach { item ->
                                    val alreadyQueued = state.targets.any { it.uri == item.uri }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                item.displayName,
                                                fontFamily = JetBrainsMono,
                                                fontSize = 12.sp,
                                                color = Slate200,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                MetadataEngine.formatBytes(item.sizeBytes),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Slate400
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onAddMountedFile(item) },
                                            enabled = !alreadyQueued && !state.isShredding,
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                if (alreadyQueued) Icons.Default.CheckCircle else Icons.Default.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (alreadyQueued) "Queued" else "Queue")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Queued Targets
                if (state.targets.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val totalBytes = state.targets.sumOf { it.sizeBytes }
                        Text(
                            "SHRED QUEUE (${state.targets.size} file(s) • ${MetadataEngine.formatBytes(totalBytes)})",
                            style = MaterialTheme.typography.labelSmall,
                            color = Cyan400
                        )
                        IconButton(
                            onClick = onClearQueue,
                            enabled = !state.isShredding,
                            modifier = Modifier.testTag("shred_clear_queue_button")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear shred queue", tint = Rose500)
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.targets.forEach { target ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Slate950,
                                border = BorderStroke(1.dp, Rose500.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            target.displayName,
                                            fontFamily = JetBrainsMono,
                                            fontSize = 12.sp,
                                            color = Slate200,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            MetadataEngine.formatBytes(target.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Slate400
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRemoveTarget(target.uri) },
                                        enabled = !state.isShredding
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove ${target.displayName}", tint = Slate400)
                                    }
                                }
                            }
                        }
                    }
                }

                // Sanitization Standard Selector
                Text("SANITIZATION STANDARD", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShredStandard.entries.forEach { std ->
                        FilterChip(
                            selected = state.standard == std,
                            onClick = { onSelectStandard(std) },
                            enabled = !state.isShredding,
                            label = { Text(std.shortLabel) },
                            modifier = Modifier.testTag("shred_standard_${std.name.lowercase()}")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Slate950,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${state.standard.title} (${state.standard.passes}x overwrite)",
                            style = MaterialTheme.typography.labelMedium,
                            color = Emerald400,
                            fontWeight = FontWeight.Bold
                        )
                        Text(state.standard.description, style = MaterialTheme.typography.bodySmall, color = Slate200)
                    }
                }

                // Hardening Options
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Scramble Filename Before Delete", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Renames document to random hex before unlinking when provider supports rename.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = state.scrambleFileName,
                        onCheckedChange = onToggleScrambleName,
                        enabled = !state.isShredding
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("SHA-256 Verify Final Pass", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("Reads back overwritten sectors to confirm changes persisted before deleting.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = state.verifyFinalPass,
                        onCheckedChange = onToggleVerifyFinalPass,
                        enabled = !state.isShredding
                    )
                }

                // Animated Progress Indicator + Secure Overwrite Status Logs
                AnimatedVisibility(visible = state.isShredding || state.progress != null || state.statusLogs.isNotEmpty()) {
                    val pulseTransition = rememberInfiniteTransition(label = "shred_pulse")
                    val pulseAlpha by pulseTransition.animateFloat(
                        initialValue = 0.35f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 650, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "shred_pulse_alpha"
                    )
                    val targetFraction = state.progress?.fraction?.coerceIn(0f, 1f) ?: if (state.statusLogs.isNotEmpty() && !state.isShredding) 1f else 0f
                    val animatedFraction by animateFloatAsState(
                        targetValue = targetFraction,
                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                        label = "shred_progress_fraction"
                    )
                    val logScrollState = rememberScrollState()
                    LaunchedEffect(state.statusLogs.size) {
                        logScrollState.animateScrollTo(logScrollState.maxValue)
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Slate950,
                        border = BorderStroke(
                            1.dp,
                            if (state.isShredding) Rose500.copy(alpha = 0.45f + (pulseAlpha * 0.45f))
                            else Emerald400.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.testTag("shred_progress_card")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (state.isShredding) Rose500.copy(alpha = pulseAlpha)
                                                else Emerald400
                                            )
                                    )
                                    Text(
                                        text = if (state.isShredding) "SECURE OVERWRITE IN PROGRESS" else "OVERWRITE STATUS LOG",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (state.isShredding) Rose500 else Emerald400,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "${(animatedFraction * 100).toInt()}%",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (state.isShredding) Rose500 else Emerald400
                                )
                            }

                            state.progress?.let { prog ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        "File ${prog.currentFileIndex}/${prog.totalFiles}: ${prog.currentFileName}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "Pass ${prog.currentPass}/${prog.totalPasses} • ${prog.passLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Cyan400
                                    )
                                }
                            }

                            LinearProgressIndicator(
                                progress = { animatedFraction },
                                color = if (state.isShredding) Rose500 else Emerald400,
                                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )

                            if (state.isShredding) {
                                LinearProgressIndicator(
                                    color = Cyan400.copy(alpha = 0.7f),
                                    trackColor = Color.Transparent,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                )
                            }

                            if (state.statusLogs.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF060A12),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 72.dp, max = 180.dp)
                                            .verticalScroll(logScrollState)
                                            .padding(10.dp)
                                            .testTag("shred_status_logs"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        state.statusLogs.forEach { entry ->
                                            val logColor = when (entry.level) {
                                                ShredLogLevel.INFO -> Cyan400
                                                ShredLogLevel.PASS -> Rose500
                                                ShredLogLevel.VERIFY -> Amber400
                                                ShredLogLevel.SUCCESS -> Emerald400
                                                ShredLogLevel.WARNING -> Amber400
                                            }
                                            Text(
                                                text = "[${entry.timestamp}] ${entry.message}",
                                                fontFamily = JetBrainsMono,
                                                fontSize = 11.sp,
                                                lineHeight = 15.sp,
                                                color = logColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Destructive Action Button
                Button(
                    onClick = { showConfirmDialog = true },
                    enabled = state.targets.isNotEmpty() && !state.isShredding,
                    colors = ButtonDefaults.buttonColors(containerColor = Rose500, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("shred_execute_button")
                ) {
                    if (state.isShredding) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Shredding Sectors...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (state.targets.isEmpty()) "Queue Files to Shred"
                            else "Shred ${state.targets.size} File(s) (${state.standard.passes}-Pass)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Audit Result Card
                state.lastBatchResult?.let { batch ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Slate950,
                        border = BorderStroke(1.dp, if (batch.allDeleted) Emerald400.copy(alpha = 0.55f) else Amber400.copy(alpha = 0.55f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(
                                    Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (batch.allDeleted) Emerald400 else Amber400,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "SANITIZATION REPORT • ${batch.standard.shortLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (batch.allDeleted) Emerald400 else Amber400,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            batch.results.forEach { r ->
                                val flags = buildList {
                                    add("${r.passesCompleted}x pass")
                                    if (r.verified) add("SHA-256 verified")
                                    if (r.renamedBeforeDelete) add("name scrambled")
                                    add(if (r.deleted) "deleted" else "unlink blocked")
                                }.joinToString(" • ")
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        "${r.originalName} (${MetadataEngine.formatBytes(r.sizeBytes)})",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = Slate200
                                    )
                                    Text(
                                        flags,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (r.deleted) Emerald400 else Amber400
                                    )
                                    r.note?.let { n ->
                                        Text(n, style = MaterialTheme.typography.labelSmall, color = Slate400)
                                    }
                                }
                            }
                        }
                    }
                }

                state.error?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showConfirmDialog) {
        val totalSize = MetadataEngine.formatBytes(state.targets.sumOf { it.sizeBytes })
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = Rose500)
                    Text("Confirm Permanent Shred", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    "This will overwrite ${state.targets.size} file(s) ($totalSize) ${state.standard.passes} time(s) using ${state.standard.title} and permanently delete them.\n\nThis action cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onExecuteShred()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Rose500, contentColor = Color.White),
                    modifier = Modifier.testTag("shred_confirm_dialog_button")
                ) {
                    Text("Shred Permanently", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
