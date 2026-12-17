package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.CipherMode
import com.example.crypto.PassphraseGenerator
import com.example.ui.DecryptUiState
import com.example.ui.EncryptUiState
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.QuickSendActionsGrid
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate950

@Composable
fun EncryptDecryptUnifiedScreen(
    encryptState: EncryptUiState,
    decryptState: DecryptUiState,
    onPlaintextChanged: (String) -> Unit,
    onEncryptPassphraseChanged: (String) -> Unit,
    onToggleEncryptPassphraseVisibility: () -> Unit,
    onCipherModeSelected: (CipherMode) -> Unit,
    onAttachEncryptKeyfile: (Uri) -> Unit,
    onClearEncryptKeyfile: () -> Unit,
    onCopySecret: (String, String) -> Unit,
    onShowStatus: (String) -> Unit,
    onPerformEncrypt: () -> Unit,
    onSaveEncryptedToVault: () -> Unit,
    onPayloadInputChanged: (String) -> Unit,
    onDecryptPassphraseChanged: (String) -> Unit,
    onToggleDecryptPassphraseVisibility: () -> Unit,
    onAttachDecryptKeyfile: (Uri) -> Unit,
    onClearDecryptKeyfile: () -> Unit,
    onPerformDecrypt: () -> Unit,
    onClearDecrypt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scrollState = rememberScrollState()

    var copiedEncryptClipboard by remember { mutableStateOf(false) }
    var copiedDecryptClipboard by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }

    // Shared input uses encryptState.plaintext as the primary text content
    val sharedText = encryptState.plaintext.ifEmpty { decryptState.payloadInput }

    fun updateSharedText(newText: String) {
        onPlaintextChanged(newText)
        onPayloadInputChanged(newText)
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
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header
            Column {
                Text(
                    text = "Unified Cipher Workspace",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Type text or ciphertext, enter passphrase above, then tap Encrypt Now or Decrypt Now.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // ==================== SHARED INPUT CARD ====================
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = Emerald400, modifier = Modifier.size(14.dp))
                            Text(
                                "SHARED INPUT FIELD (PLAINTEXT OR CIPHERTEXT)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Emerald400,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { showQrScanner = true }, modifier = Modifier.testTag("scan_qr_cipher_button")) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan QR", tint = Cyan400)
                            }
                            IconButton(
                                onClick = {
                                    val clip = clipboardManager.getText()?.text
                                    if (!clip.isNullOrBlank()) updateSharedText(clip)
                                },
                                modifier = Modifier.testTag("paste_shared_input_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste text", tint = Emerald400, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Mode Selection for Encryption (moved to top of text input field)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ENCRYPTION MODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = encryptState.mode == CipherMode.AES_256_GCM,
                                onClick = { onCipherModeSelected(CipherMode.AES_256_GCM) },
                                label = { Text("AES-256") }
                            )
                            FilterChip(
                                selected = encryptState.mode == CipherMode.SNOWDEN_PROTOCOL,
                                onClick = { onCipherModeSelected(CipherMode.SNOWDEN_PROTOCOL) },
                                label = { Text("Snowden PGP") }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = sharedText,
                        onValueChange = { updateSharedText(it) },
                        placeholder = { Text("Type secret plaintext to encrypt, or paste ciphertext to decrypt...") },
                        modifier = Modifier.fillMaxWidth().height(91.dp).testTag("shared_text_input"),
                        shape = RoundedCornerShape(12.dp)
                    )

                    // Passphrase Input placed above the encrypt/decrypt buttons
                    OutlinedTextField(
                        value = encryptState.passphrase,
                        onValueChange = {
                            onEncryptPassphraseChanged(it)
                            onDecryptPassphraseChanged(it)
                        },
                        placeholder = { Text("Enter secret master passphrase...") },
                        visualTransformation = if (encryptState.isPassphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val gen = PassphraseGenerator.generateComplexKey(24, true)
                                        onEncryptPassphraseChanged(gen)
                                        onDecryptPassphraseChanged(gen)
                                    }
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = "Generate key", tint = Emerald400, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = onToggleEncryptPassphraseVisibility) {
                                    Icon(
                                        imageVector = if (encryptState.isPassphraseVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("shared_passphrase_input"),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )

                    // Buttons directly under the passphrase & input fields: Encrypt Now and Decrypt Now side-by-side (40% smaller: 29.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPerformEncrypt,
                            enabled = !encryptState.isProcessing && sharedText.isNotBlank() && encryptState.passphrase.isNotBlank(),
                            modifier = Modifier.weight(1f).height(29.dp).testTag("encrypt_button_under_input"),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black)
                        ) {
                            if (encryptState.isProcessing) {
                                CircularProgressIndicator(modifier = Modifier.size(13.dp), color = Color.Black, strokeWidth = 1.5.dp)
                                Spacer(Modifier.width(4.dp))
                                Text("Encrypting...", fontSize = 11.sp)
                            } else {
                                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Encrypt Now", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }

                        Button(
                            onClick = onPerformDecrypt,
                            enabled = !decryptState.isProcessing && sharedText.isNotBlank() && decryptState.passphrase.isNotBlank(),
                            modifier = Modifier.weight(1f).height(29.dp).testTag("decrypt_button_under_input"),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black)
                        ) {
                            if (decryptState.isProcessing) {
                                CircularProgressIndicator(modifier = Modifier.size(13.dp), color = Color.Black, strokeWidth = 1.5.dp)
                                Spacer(Modifier.width(4.dp))
                                Text("Decrypting...", fontSize = 11.sp)
                            } else {
                                Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Decrypt Now", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // ==================== ENCRYPTED OUTPUT CARD (UNDER ENCRYPT DECRYPT BUTTONS) ====================
            AnimatedVisibility(visible = encryptState.encryptedPayload != null) {
                val payload = encryptState.encryptedPayload ?: ""
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "ENCRYPTED CIPHER OUTPUT (${payload.length} chars)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Emerald400,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { updateSharedText(payload) }) {
                                Text("Load into Input", color = Emerald400, fontSize = 11.sp)
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = Slate950),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = payload,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = Emerald400,
                                modifier = Modifier.fillMaxWidth().padding(12.dp).testTag("encrypted_payload_display")
                            )
                        }

                        QuickSendActionsGrid(
                            payload = payload,
                            onStatus = onShowStatus
                        )

                        Button(
                            onClick = {
                                onCopySecret(payload, "Encrypted payload copied")
                                copiedEncryptClipboard = true
                            },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.fillMaxWidth().height(29.dp)
                        ) {
                            Icon(
                                if (copiedEncryptClipboard) Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (copiedEncryptClipboard) "Copied" else "Copy Encrypted Text",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // ==================== DECRYPTED OUTPUT CARD ====================
            AnimatedVisibility(visible = decryptState.decryptedPlaintext != null) {
                val plaintext = decryptState.decryptedPlaintext ?: ""
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Check, contentDescription = null, tint = Cyan400, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("DECRYPTED PLAINTEXT OUTPUT", style = MaterialTheme.typography.labelSmall, color = Cyan400, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { updateSharedText(plaintext) }) {
                                Text("Load into Input", color = Cyan400, fontSize = 11.sp)
                            }
                        }

                        Card(
                            colors = CardDefaults.cardColors(containerColor = Slate950),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f))
                        ) {
                            Text(
                                text = plaintext,
                                fontFamily = JetBrainsMono,
                                fontSize = 13.sp,
                                color = Slate50,
                                modifier = Modifier.fillMaxWidth().padding(14.dp).testTag("decrypted_plaintext_display")
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onCopySecret(plaintext, "Decrypted secret copied")
                                    copiedDecryptClipboard = true
                                },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(29.dp)
                            ) {
                                Icon(if (copiedDecryptClipboard) Icons.Default.Check else Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (copiedDecryptClipboard) "Copied" else "Copy", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onClearDecrypt,
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(29.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = Rose500, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Burn", color = Rose500, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }



    if (showQrScanner) {
        QrScannerDialog(
            onQrScanned = { scanned ->
                showQrScanner = false
                updateSharedText(scanned)
            },
            onDismiss = { showQrScanner = false }
        )
    }
}
