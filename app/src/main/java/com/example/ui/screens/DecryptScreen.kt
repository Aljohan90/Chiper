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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.crypto.SecureMemory
import com.example.ui.DecryptUiState
import com.example.ui.components.IncognitoCharArrayField
import com.example.ui.components.QrScannerDialog
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate850
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DecryptScreen(
    state: DecryptUiState,
    onPayloadChanged: (String) -> Unit,
    onPassphraseChanged: (String) -> Unit,
    onTogglePassphraseVisibility: () -> Unit,
    onAttachKeyfile: (Uri) -> Unit,
    onClearKeyfile: () -> Unit,
    onCopySecret: (String, String) -> Unit,
    onDecrypt: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scrollState = rememberScrollState()

    var copiedToClipboard by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var useIncognitoIme by remember { mutableStateOf(false) }
    var incognitoResetKey by remember { mutableIntStateOf(0) }

    val keyfilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onAttachKeyfile(uri)
    }

    LaunchedEffect(copiedToClipboard) {
        if (copiedToClipboard) {
            delay(2000)
            copiedToClipboard = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Decrypt Text",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Paste ciphertext, scan an encrypted QR, or attach a 2FA keyfile to authenticate and reveal.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ENCRYPTED CIPHERTEXT / ARMOR",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { showQrScanner = true },
                                modifier = Modifier.testTag("scan_qr_cipher_button")
                            ) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan encrypted QR", tint = Cyan400)
                            }
                            IconButton(
                                onClick = {
                                    val clip = clipboardManager.getText()?.text
                                    if (!clip.isNullOrBlank()) onPayloadChanged(clip)
                                },
                                modifier = Modifier.testTag("paste_cipher_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste encrypted text", tint = Emerald400)
                            }
                        }
                    }

                    if (state.detectedMode != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val isSnowden = state.detectedMode == CipherMode.SNOWDEN_PROTOCOL
                            MetadataBadge(
                                text = state.detectedMode.title,
                                color = if (isSnowden) Cyan400 else Emerald400
                            )
                            state.detectedKdf?.let { kdf ->
                                MetadataBadge(text = kdf.displayName, color = Emerald400)
                            }
                            if (state.requiresKeyfile) {
                                MetadataBadge(text = "2FA Keyfile Required", color = Amber400)
                            }
                            state.detectedExpiresAtMs?.let { exp ->
                                val expired = System.currentTimeMillis() > exp
                                val fmt = remember { SimpleDateFormat("MMM d HH:mm", Locale.getDefault()) }
                                MetadataBadge(
                                    text = if (expired) "EXPIRED" else "Expires ${fmt.format(Date(exp))}",
                                    color = if (expired) Rose500 else Amber400
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.payloadInput,
                        onValueChange = onPayloadChanged,
                        placeholder = {
                            Text(
                                "Paste CV2 payload or -----BEGIN PRIVACY VAULT SECURE PAYLOAD-----",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(136.dp).testTag("ciphertext_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Emerald400,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onDecrypt,
                        enabled = !state.isProcessing && state.payloadInput.isNotBlank() && state.passphrase.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("decrypt_button_under_input"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black)
                    ) {
                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Decrypt Now", fontWeight = FontWeight.Bold)
                    }
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "DECRYPTION PASSPHRASE & KEYFILE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FilterChip(
                            selected = useIncognitoIme,
                            onClick = { useIncognitoIme = !useIncognitoIme },
                            label = { Text(if (useIncognitoIme) "Incognito IME" else "CharArray IME") },
                            modifier = Modifier.testTag("decrypt_incognito_ime_toggle")
                        )
                    }

                    if (useIncognitoIme) {
                        IncognitoCharArrayField(
                            label = "Decrypt Key",
                            externalResetKey = incognitoResetKey,
                            onBufferCommitted = { chars ->
                                try {
                                    onPassphraseChanged(String(chars))
                                } finally {
                                    SecureMemory.zeroizeChars(chars)
                                }
                            },
                            testTagPrefix = "decrypt_incognito_passphrase"
                        )
                    } else {
                        OutlinedTextField(
                            value = state.passphrase,
                            onValueChange = onPassphraseChanged,
                            placeholder = { Text("Enter the secret password or passphrase...") },
                            visualTransformation = if (state.isPassphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = onTogglePassphraseVisibility) {
                                    Icon(
                                        imageVector = if (state.isPassphraseVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle passphrase visibility"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("decrypt_passphrase_input"),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { keyfilePickerLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(10.dp),
                            border = if (state.requiresKeyfile && state.keyfileHash == null) {
                                BorderStroke(1.dp, Amber400)
                            } else null,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("attach_decrypt_keyfile_button")
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(state.keyfileName ?: if (state.requiresKeyfile) "Select Required 2FA Keyfile" else "Attach 2FA Keyfile (Optional)", maxLines = 1)
                        }
                        if (state.keyfileName != null) {
                            IconButton(onClick = onClearKeyfile, modifier = Modifier.testTag("clear_decrypt_keyfile_button")) {
                                Icon(Icons.Default.Close, contentDescription = "Remove keyfile", tint = Rose500)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = state.error != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Rose500.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, Rose500.copy(alpha = 0.5f))
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = Rose500, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(text = state.error ?: "", style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        incognitoResetKey++
                        onClear()
                    },
                    enabled = state.payloadInput.isNotEmpty() || state.passphrase.isNotEmpty() || state.decryptedPlaintext != null,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Rose500),
                    border = BorderStroke(1.dp, Rose500.copy(alpha = 0.5f)),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("secure_clear_decrypt_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Secure clear inputs", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Secure Clear", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                Button(
                    onClick = onDecrypt,
                    enabled = !state.isProcessing && state.payloadInput.isNotBlank() && state.passphrase.isNotBlank(),
                    modifier = Modifier.weight(1.5f).height(52.dp).testTag("decrypt_submit_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black)
                ) {
                    if (state.isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Decrypting...")
                    } else {
                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Decrypt", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }

            AnimatedVisibility(visible = state.decryptedPlaintext != null) {
                val plaintext = state.decryptedPlaintext ?: ""
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = Emerald400, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("AUTHENTICATED & DECRYPTED", style = MaterialTheme.typography.labelSmall, color = Emerald400, fontWeight = FontWeight.Bold)
                        }

                        Surface(
                            onClick = {
                                onCopySecret(plaintext, "Decrypted secret copied")
                                copiedToClipboard = true
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Emerald400.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("copy_decrypted_header_button")
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(if (copiedToClipboard) Icons.Default.Check else Icons.Default.ContentCopy, contentDescription = "Copy", tint = Emerald400, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (copiedToClipboard) "Copied!" else "Copy", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Emerald400)
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Slate950),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f))
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = plaintext,
                                fontFamily = JetBrainsMono,
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                color = Slate50,
                                modifier = Modifier.fillMaxWidth().padding(18.dp).padding(end = 42.dp).testTag("decrypted_plaintext_display")
                            )
                            IconButton(
                                onClick = {
                                    onCopySecret(plaintext, "Decrypted secret copied")
                                    copiedToClipboard = true
                                },
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(Slate850.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                            ) {
                                Icon(if (copiedToClipboard) Icons.Default.Check else Icons.Default.ContentCopy, contentDescription = "Copy output", tint = Emerald400, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                onCopySecret(plaintext, "Decrypted secret copied")
                                copiedToClipboard = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_decrypted_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedToClipboard) "Copied" else "Copy")
                        }
                        Button(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, plaintext)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Decrypted Text"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("share_decrypted_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = onClear,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("clear_decrypted_button")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = Rose500, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Burn", color = Rose500)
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
                onPayloadChanged(scanned)
            },
            onDismiss = { showQrScanner = false }
        )
    }
}

@Composable
private fun MetadataBadge(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = JetBrainsMono,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
