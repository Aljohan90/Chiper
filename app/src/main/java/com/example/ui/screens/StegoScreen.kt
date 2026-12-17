package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.PassphraseGenerator
import com.example.data.StorageLocationEntity
import com.example.ui.StegoUiState
import com.example.ui.components.QuickSendActionsGrid
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate950

@Composable
fun StegoScreen(
    state: StegoUiState,
    storageLocations: List<StorageLocationEntity>,
    onSelectCarrier: (Uri) -> Unit,
    onPayloadChanged: (String) -> Unit,
    onPassphraseChanged: (String) -> Unit,
    onUseLastEncrypted: () -> Unit,
    onEncodeStego: () -> Unit,
    onSaveStegoPng: (Uri) -> Unit,
    onSaveToMountedStorage: (StorageLocationEntity) -> Unit,
    onExtractStego: () -> Unit,
    onClear: () -> Unit,
    onLoadIntoDecrypt: (String) -> Unit,
    onCopySecret: (String, String) -> Unit,
    onShowStatus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var showStegoPass by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onSelectCarrier(uri)
    }
    val imageFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onSelectCarrier(uri)
    }
    val savePngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) onSaveStegoPng(uri)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Image Steganography",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Hide encrypted text payloads inside lossless PNG carrier images using Argon2id scattered LSB embedding, or extract hidden payloads.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "CARRIER IMAGE & HIDDEN PAYLOAD",
                        style = MaterialTheme.typography.labelSmall,
                        color = Cyan400
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("pick_stego_image_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Photo")
                        }
                        OutlinedButton(
                            onClick = { imageFilePicker.launch(arrayOf("image/*")) },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("pick_stego_file_button")
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pick Image File")
                        }
                    }

                    if (state.carrierName != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Slate950,
                            border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = "Carrier: ${state.carrierName} (~${state.carrierCapacityBytes} B V2 scatter capacity)",
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                color = Cyan400,
                                modifier = Modifier.fillMaxWidth().padding(12.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.stegoPassphrase,
                        onValueChange = onPassphraseChanged,
                        label = { Text("Stego Carrier Password (Optional Argon2id)") },
                        placeholder = { Text("Locks pixel scatter & inner AES-256-GCM layer") },
                        visualTransformation = if (showStegoPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        onPassphraseChanged(PassphraseGenerator.generateComplexKey(18, true))
                                        showStegoPass = true
                                    },
                                    modifier = Modifier.testTag("stego_generate_pass_button")
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = "Generate stego carrier password", tint = Emerald400)
                                }
                                IconButton(onClick = { showStegoPass = !showStegoPass }) {
                                    Icon(
                                        imageVector = if (showStegoPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showStegoPass) "Hide password" else "Show password"
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("stego_passphrase_input")
                    )

                    OutlinedTextField(
                        value = state.hiddenPayloadInput,
                        onValueChange = onPayloadChanged,
                        label = { Text("Encrypted Text Payload or Secret to Hide") },
                        placeholder = { Text("Paste CV2/PGP encrypted payload or tap 'Load Last Cipher'...") },
                        trailingIcon = {
                            IconButton(onClick = { clipboard.getText()?.text?.let(onPayloadChanged) }) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste payload", tint = Emerald400)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(120.dp).testTag("stego_payload_input")
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onUseLastEncrypted,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("stego_load_last_encrypted_button")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Load Last Cipher")
                        }
                        OutlinedButton(
                            onClick = onClear,
                            modifier = Modifier.height(48.dp).testTag("stego_clear_button")
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = "Clear stego fields", tint = Rose500)
                        }
                    }

                    if (state.isProcessing) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Cyan400)
                            Text("Processing lossless LSB pixels...", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onEncodeStego,
                            enabled = state.carrierUri != null && state.hiddenPayloadInput.isNotBlank() && !state.isProcessing,
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("embed_stego_button")
                        ) {
                            Icon(Icons.Default.HideImage, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Hide in Image", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onExtractStego,
                            enabled = state.carrierUri != null && !state.isProcessing,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("extract_stego_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Extract Hidden")
                        }
                    }

                    state.encodedPreview?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Encoded steganography PNG preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Button(
                            onClick = { savePngLauncher.launch("covert_image_${System.currentTimeMillis()}.png") },
                            colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_stego_png_button")
                        ) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save Lossless Stego PNG", fontWeight = FontWeight.Bold)
                        }

                        if (storageLocations.isNotEmpty()) {
                            Text("Or save stego PNG directly to Mounted Storage:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                storageLocations.forEach { loc ->
                                    OutlinedButton(
                                        onClick = { onSaveToMountedStorage(loc) },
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

                    state.extractedPayload?.let { extracted ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Slate950,
                            border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Extracted Payload:", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                                Text(extracted, fontFamily = JetBrainsMono, fontSize = 11.sp, color = Cyan400, maxLines = 5)
                                QuickSendActionsGrid(
                                    payload = extracted,
                                    onStatus = onShowStatus
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onCopySecret(extracted, "Extracted payload copied") },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text("Copy")
                                    }
                                    Button(
                                        onClick = { onLoadIntoDecrypt(extracted) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Text("Open in Decrypt")
                                    }
                                }
                            }
                        }
                    }

                    state.statusMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Emerald400) }
                    state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold) }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
