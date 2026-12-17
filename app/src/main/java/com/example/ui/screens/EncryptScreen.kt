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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.crypto.ExpirationTtl
import com.example.crypto.KdfType
import com.example.crypto.OfflineBreachChecker
import com.example.crypto.PassphraseGenerator
import com.example.crypto.SecureMemory
import com.example.ui.EncryptUiState
import com.example.ui.components.IncognitoCharArrayField
import com.example.ui.components.QrDisplayDialog
import com.example.ui.components.QuickSendActionsGrid
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate850
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EncryptScreen(
    state: EncryptUiState,
    onPlaintextChanged: (String) -> Unit,
    onPassphraseChanged: (String) -> Unit,
    onConfirmPassphraseChanged: (String) -> Unit,
    onToggleConfirmPassphrase: (Boolean) -> Unit,
    onTogglePassphraseVisibility: () -> Unit,
    onCipherModeSelected: (CipherMode) -> Unit,
    onKdfSelected: (KdfType) -> Unit,
    onExpirationSelected: (ExpirationTtl) -> Unit,
    onKeyHintChanged: (String) -> Unit,
    onTitleChanged: (String) -> Unit,
    onTagsChanged: (String) -> Unit,
    onBurnAfterReadingChanged: (Boolean) -> Unit,
    onAttachKeyfile: (Uri) -> Unit,
    onClearKeyfile: () -> Unit,
    onCopySecret: (String, String) -> Unit,
    onHideInStego: () -> Unit,
    onShowStatus: (String) -> Unit,
    onEncrypt: () -> Unit,
    onSaveToVault: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scrollState = rememberScrollState()

    var copiedToClipboard by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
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
                    text = "Encrypt Text",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Zero-knowledge encryption with Argon2id, optional 2FA keyfile, and self-destruct timer.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Standard & KDF Selection
            Text(
                text = "ENCRYPTION STANDARD & KDF",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ModeCard(
                    mode = CipherMode.AES_256_GCM,
                    isSelected = state.mode == CipherMode.AES_256_GCM,
                    onClick = { onCipherModeSelected(CipherMode.AES_256_GCM) },
                    modifier = Modifier.weight(1f).testTag("mode_aes_256_button")
                )
                ModeCard(
                    mode = CipherMode.SNOWDEN_PROTOCOL,
                    isSelected = state.mode == CipherMode.SNOWDEN_PROTOCOL,
                    onClick = { onCipherModeSelected(CipherMode.SNOWDEN_PROTOCOL) },
                    modifier = Modifier.weight(1f).testTag("mode_snowden_button")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                KdfType.entries.forEach { kdf ->
                    FilterChip(
                        selected = state.kdfType == kdf,
                        onClick = { onKdfSelected(kdf) },
                        label = { Text(kdf.displayName) },
                        modifier = Modifier.testTag("kdf_${kdf.id.lowercase()}")
                    )
                }
            }

            AnimatedVisibility(visible = state.mode == CipherMode.SNOWDEN_PROTOCOL) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Cyan400.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.35f))
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = Cyan400, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Snowden Protocol: Memory-hard Argon2id (48 MiB) or 250k PBKDF2-SHA512, AES-256-GCM AAD, HMAC seal, and PGP ASCII Armor.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Cyan400,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            // Plaintext Input Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "SECRET MESSAGE / PLAINTEXT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${state.plaintext.length} chars",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    val clip = clipboardManager.getText()?.text
                                    if (!clip.isNullOrBlank()) onPlaintextChanged(clip)
                                },
                                modifier = Modifier.testTag("paste_plaintext_button")
                            ) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste message", tint = Emerald400, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    OutlinedTextField(
                        value = state.plaintext,
                        onValueChange = onPlaintextChanged,
                        placeholder = {
                            Text(
                                "Enter confidential text, notes, passwords, or coordinates to encrypt...",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(132.dp).testTag("plaintext_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Emerald400,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )

                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onEncrypt,
                        enabled = !state.isProcessing && state.plaintext.isNotBlank() && state.passphrase.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("encrypt_button_under_input"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (state.mode == CipherMode.SNOWDEN_PROTOCOL) "Encrypt Now (Snowden)" else "Encrypt Now (AES-256)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Passphrase + Fingerprint + Confirmation + 2FA Keyfile + Self-Destruct Card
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
                        Text("PASSPHRASE & 2FA KEYFILE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (state.visualHexFingerprint.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Slate950,
                                border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("passphrase_visual_fingerprint")
                            ) {
                                Text(
                                    text = "${state.visualEmojiFingerprint} #${state.visualHexFingerprint}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = Cyan400,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = useIncognitoIme,
                            onClick = { useIncognitoIme = !useIncognitoIme },
                            label = { Text(if (useIncognitoIme) "Incognito IME Active" else "Incognito IME / CharArray") },
                            modifier = Modifier.testTag("encrypt_incognito_ime_toggle")
                        )
                    }

                    if (useIncognitoIme) {
                        IncognitoCharArrayField(
                            label = "Passphrase",
                            externalResetKey = incognitoResetKey,
                            onBufferCommitted = { chars ->
                                try {
                                    onPassphraseChanged(String(chars))
                                } finally {
                                    SecureMemory.zeroizeChars(chars)
                                }
                            },
                            testTagPrefix = "encrypt_incognito_passphrase"
                        )
                    } else {
                        OutlinedTextField(
                            value = state.passphrase,
                            onValueChange = onPassphraseChanged,
                            placeholder = { Text("Enter strong password or passphrase...") },
                            visualTransformation = if (state.isPassphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onPassphraseChanged(PassphraseGenerator.generateComplexKey(24, true)) },
                                        modifier = Modifier.testTag("generate_random_password_inline_button")
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = "Generate random password", tint = Emerald400, modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = onTogglePassphraseVisibility) {
                                        Icon(
                                            imageVector = if (state.isPassphraseVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = "Toggle passphrase visibility",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().testTag("passphrase_input"),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = state.confirmEnabled,
                                onCheckedChange = onToggleConfirmPassphrase,
                                modifier = Modifier.testTag("confirm_passphrase_checkbox")
                            )
                            Text("Confirm passphrase (typo check)", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(
                            onClick = { onPassphraseChanged(PassphraseGenerator.generateComplexKey(24, true)) },
                            modifier = Modifier.testTag("generate_random_password_button")
                        ) {
                            Text("Random 24-char", color = Emerald400, fontWeight = FontWeight.Bold)
                        }
                    }

                    AnimatedVisibility(visible = state.confirmEnabled) {
                        val matches = state.confirmPassphrase == state.passphrase
                        OutlinedTextField(
                            value = state.confirmPassphrase,
                            onValueChange = onConfirmPassphraseChanged,
                            label = { Text("Re-enter passphrase") },
                            visualTransformation = if (state.isPassphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            isError = state.confirmPassphrase.isNotEmpty() && !matches,
                            supportingText = if (state.confirmPassphrase.isNotEmpty()) {
                                {
                                    Text(
                                        text = if (matches) "Passphrases match" else "Does not match",
                                        color = if (matches) Emerald400 else Rose500
                                    )
                                }
                            } else null,
                            modifier = Modifier.fillMaxWidth().testTag("confirm_passphrase_input"),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )
                    }

                    // Strength meter + offline breach Bloom check
                    val breachCheck = remember(state.passphrase) {
                        if (state.passphrase.isEmpty()) null else OfflineBreachChecker.checkString(state.passphrase, context)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(state.passwordStrength.level.label, style = MaterialTheme.typography.labelSmall, color = state.passwordStrength.level.color, fontWeight = FontWeight.Bold)
                            Text("${state.passwordStrength.entropyBits} bits entropy", style = MaterialTheme.typography.labelSmall, fontFamily = JetBrainsMono)
                        }
                        LinearProgressIndicator(
                            progress = { state.passwordStrength.level.progress },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                            color = state.passwordStrength.level.color,
                            trackColor = Slate800
                        )
                        if (breachCheck != null && breachCheck.isCompromised) {
                            Text(
                                text = "Breach Filter Alert: ${breachCheck.reasons.firstOrNull() ?: breachCheck.summary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Rose500,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Optional 2FA Keyfile
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { keyfilePickerLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("attach_encrypt_keyfile_button")
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(state.keyfileName ?: "Add 2FA Keyfile (USB/SD)", maxLines = 1)
                        }
                        if (state.keyfileName != null) {
                            IconButton(onClick = onClearKeyfile, modifier = Modifier.testTag("clear_encrypt_keyfile_button")) {
                                Icon(Icons.Default.Close, contentDescription = "Remove keyfile", tint = Rose500)
                            }
                        }
                    }

                    // Self-destruct Expiration TTL
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = Amber400, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("SELF-DESTRUCT TIMER", style = MaterialTheme.typography.labelSmall, color = Amber400)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExpirationTtl.entries.forEach { ttl ->
                            FilterChip(
                                selected = state.expirationTtl == ttl,
                                onClick = { onExpirationSelected(ttl) },
                                label = { Text(ttl.label) },
                                modifier = Modifier.testTag("ttl_${ttl.name.lowercase()}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = state.keyHint,
                        onValueChange = onKeyHintChanged,
                        placeholder = { Text("Optional key hint (never the password)", fontSize = 12.sp) },
                        modifier = Modifier.fillMaxWidth().testTag("key_hint_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true
                    )
                }
            }

            AnimatedVisibility(visible = state.error != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Rose500.copy(alpha = 0.15f),
                    border = BorderStroke(1.dp, Rose500.copy(alpha = 0.4f))
                ) {
                    Text(text = state.error ?: "", style = MaterialTheme.typography.bodySmall, color = Rose500, modifier = Modifier.padding(12.dp))
                }
            }

            // Clear + Encrypt Actions
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        incognitoResetKey++
                        onClear()
                    },
                    enabled = state.plaintext.isNotEmpty() || state.passphrase.isNotEmpty() || state.encryptedPayload != null,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Rose500),
                    border = BorderStroke(1.dp, Rose500.copy(alpha = 0.5f)),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("secure_clear_encrypt_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Secure clear inputs", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Secure Clear", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                Button(
                    onClick = onEncrypt,
                    enabled = !state.isProcessing && state.plaintext.isNotBlank() && state.passphrase.isNotBlank(),
                    modifier = Modifier.weight(1.5f).height(52.dp).testTag("encrypt_submit_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black)
                ) {
                    if (state.isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.Black, strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Encrypting...")
                    } else {
                        Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.mode == CipherMode.SNOWDEN_PROTOCOL) "Encrypt (Snowden)" else "Encrypt (AES-256)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Encrypted Result Card
            AnimatedVisibility(visible = state.encryptedPayload != null) {
                val payload = state.encryptedPayload ?: ""
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ENCRYPTED CIPHER OUTPUT (${payload.length} chars)", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                        Surface(
                            onClick = {
                                onCopySecret(payload, "Encrypted payload copied")
                                copiedToClipboard = true
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = Emerald400.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("copy_cipher_header_button")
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
                        border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f))
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = payload,
                                fontFamily = JetBrainsMono,
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp,
                                color = Emerald400,
                                modifier = Modifier.fillMaxWidth().padding(16.dp).padding(end = 42.dp).testTag("encrypted_payload_display")
                            )
                            IconButton(
                                onClick = {
                                    onCopySecret(payload, "Encrypted payload copied")
                                    copiedToClipboard = true
                                },
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).background(Slate850.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                            ) {
                                Icon(if (copiedToClipboard) Icons.Default.Check else Icons.Default.ContentCopy, contentDescription = "Copy output", tint = Emerald400, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                onCopySecret(payload, "Encrypted payload copied")
                                copiedToClipboard = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("copy_payload_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (copiedToClipboard) "Copied" else "Copy")
                        }
                        Button(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    putExtra(Intent.EXTRA_TEXT, payload)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Encrypted Cipher"))
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("share_payload_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                        Button(
                            onClick = onSaveToVault,
                            enabled = !state.saveSuccess,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("save_vault_button")
                        ) {
                            Icon(if (state.saveSuccess) Icons.Default.Check else Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (state.saveSuccess) "Saved" else "Save")
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showQrDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("export_qr_button")
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("QR Export")
                        }
                        OutlinedButton(
                            onClick = onHideInStego,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("hide_in_image_button")
                        ) {
                            Icon(Icons.Default.HideImage, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Hide in PNG")
                        }
                    }

                    Text(
                        text = "QUICK SEND ENCRYPTED PAYLOAD",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    QuickSendActionsGrid(
                        payload = payload,
                        onStatus = onShowStatus
                    )

                    if (!state.saveSuccess) {
                        OutlinedTextField(
                            value = state.title,
                            onValueChange = onTitleChanged,
                            placeholder = { Text("Vault title (e.g. 'Server Keys 2026')") },
                            modifier = Modifier.fillMaxWidth().testTag("vault_title_input"),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = state.tags,
                            onValueChange = onTagsChanged,
                            placeholder = { Text("Tags (comma-separated, e.g. work,finance)") },
                            modifier = Modifier.fillMaxWidth().testTag("vault_tags_input"),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = state.burnAfterReading,
                                onCheckedChange = onBurnAfterReadingChanged,
                                modifier = Modifier.testTag("burn_after_reading_checkbox")
                            )
                            Text("Burn after reading (auto-delete when unlocked in Vault)", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    OutlinedButton(
                        onClick = onClear,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("clear_encrypt_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear & Encrypt Another")
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showQrDialog && state.encryptedPayload != null) {
        QrDisplayDialog(
            title = "Encrypted Payload QR",
            payload = state.encryptedPayload,
            onSavePngSuccess = onShowStatus,
            onDismiss = { showQrDialog = false }
        )
    }
}

@Composable
fun ModeCard(
    mode: CipherMode,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (mode == CipherMode.SNOWDEN_PROTOCOL) Cyan400 else Emerald400
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(mode.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface)
                if (isSelected) Icon(Icons.Default.Check, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(mode.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
