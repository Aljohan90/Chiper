package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.crypto.PassphraseGenerator
import com.example.data.StorageLocationEntity
import com.example.ui.AdvancedToolkitDelegate
import com.example.ui.components.SecretCameraCaptureDialog
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate950

@Composable
fun ToolkitCameraAudioSection(
    delegate: AdvancedToolkitDelegate,
    storageLocations: List<StorageLocationEntity>
) {
    val context = LocalContext.current
    val mediaState by delegate.mediaState.collectAsStateWithLifecycle()

    var showPass by remember { mutableStateOf(false) }
    var showCameraDialog by remember { mutableStateOf(false) }
    var selectedMount by remember { mutableStateOf<StorageLocationEntity?>(null) }
    var voiceTitle by remember { mutableStateOf("") }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            delegate.startVoiceRecording()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Shared Media Passphrase Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ZERO-DISK SECRET MEDIA KEY", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                Text(
                    "Protects captured Zero-Gallery camera photos (.cvfile) and in-RAM voice memos (.cvaudio) with Argon2id + AES-256-GCM.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = mediaState.mediaPassphrase,
                    onValueChange = delegate::setMediaPassphrase,
                    label = { Text("Secret Media Passphrase") },
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    delegate.setMediaPassphrase(PassphraseGenerator.generateComplexKey(18, true))
                                    showPass = true
                                }
                            ) {
                                Icon(Icons.Default.Key, contentDescription = "Generate media passphrase", tint = Emerald400)
                            }
                            IconButton(onClick = { showPass = !showPass }) {
                                Text(if (showPass) "Hide" else "Show", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("secret_media_passphrase_input")
                )

                mediaState.error?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Zero-Gallery Camera Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ZERO-GALLERY SECRET CAMERA", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                Text(
                    "Captures sensitive documents directly in memory via CameraX -> strips EXIF/GPS -> writes AES-256-GCM .cvfile.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (storageLocations.isNotEmpty()) {
                    Text("Mirror capture to Mounted Storage:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedMount == null,
                            onClick = { selectedMount = null },
                            label = { Text("App Vault Only") }
                        )
                        storageLocations.forEach { loc ->
                            FilterChip(
                                selected = selectedMount?.id == loc.id,
                                onClick = { selectedMount = loc },
                                label = { Text(loc.label) }
                            )
                        }
                    }
                }

                Button(
                    onClick = { showCameraDialog = true },
                    enabled = mediaState.mediaPassphrase.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("launch_secret_camera_button")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Zero-Gallery Camera", fontWeight = FontWeight.Bold)
                }

                if (mediaState.photos.isNotEmpty()) {
                    Text("Encrypted Captures (${mediaState.photos.size})", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                    mediaState.photos.forEach { photo ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Slate950,
                            border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(photo.fileName, fontFamily = JetBrainsMono, fontSize = 11.sp, color = Slate50)
                                    Text("${photo.sizeBytes / 1024} KB • AES-256-GCM", fontSize = 10.sp, color = Slate400)
                                }
                                IconButton(onClick = { delegate.previewEncryptedPhoto(photo) }) {
                                    Icon(Icons.Default.Visibility, contentDescription = "Decrypt preview in RAM", tint = Cyan400)
                                }
                                IconButton(onClick = { delegate.deleteSecretPhoto(photo) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete photo", tint = Rose500)
                                }
                            }
                        }
                    }
                }
            }
        }

        // In-Memory Voice Memo Card
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ENCRYPTED IN-MEMORY VOICE MEMOS", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                Text(
                    "Records 16 kHz PCM audio strictly in RAM and encrypts into .cvaudio chunks. Plaintext audio never touches storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = voiceTitle,
                    onValueChange = { voiceTitle = it },
                    label = { Text("Memo Label (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("voice_memo_title_input")
                )

                if (!mediaState.isRecordingAudio) {
                    Button(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                delegate.startVoiceRecording()
                            } else {
                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = mediaState.mediaPassphrase.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("start_voice_record_button")
                    ) {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Record Encrypted Voice Memo", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        onClick = {
                            delegate.stopAndEncryptVoiceRecording(voiceTitle.ifBlank { "voice_note_${System.currentTimeMillis()}" })
                            voiceTitle = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Rose500, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("stop_voice_record_button")
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Stop & Encrypt RAM Audio", fontWeight = FontWeight.Bold)
                    }
                }

                if (mediaState.voiceMemos.isNotEmpty()) {
                    Text("Encrypted Voice Memos (${mediaState.voiceMemos.size})", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                    mediaState.voiceMemos.forEach { memo ->
                        val isPlaying = mediaState.playingMemoPath == memo.filePath
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Slate950,
                            border = BorderStroke(1.dp, if (isPlaying) Emerald400 else MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(memo.fileName, fontFamily = JetBrainsMono, fontSize = 11.sp, color = Slate50)
                                    Text("~${(memo.durationMs / 1000).coerceAtLeast(1)}s • ${memo.sizeBytes / 1024} KB", fontSize = 10.sp, color = Slate400)
                                }
                                IconButton(
                                    onClick = {
                                        if (isPlaying) delegate.stopVoicePlayback()
                                        else delegate.playEncryptedMemo(memo)
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlaying) "Stop playback" else "Play encrypted memo in RAM",
                                        tint = if (isPlaying) Rose500 else Emerald400
                                    )
                                }
                                IconButton(onClick = { delegate.deleteVoiceMemo(memo) }) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete voice memo", tint = Rose500)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCameraDialog) {
        SecretCameraCaptureDialog(
            onCapturedBytes = { jpegBytes ->
                showCameraDialog = false
                delegate.saveSecretCameraCapture(jpegBytes, selectedMount)
            },
            onDismiss = { showCameraDialog = false }
        )
    }

    mediaState.decryptedPhotoPreview?.let { bmp ->
        AlertDialog(
            onDismissRequest = delegate::closePhotoPreview,
            title = { Text(mediaState.previewTitle ?: "RAM Preview", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Decrypted secret camera photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(10.dp))
                    )
                    Text(
                        "Rendered exclusively in RAM and wiped immediately when closed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate200
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = delegate::closePhotoPreview) {
                    Text("Wipe RAM & Close", color = Rose500)
                }
            }
        )
    }
}
