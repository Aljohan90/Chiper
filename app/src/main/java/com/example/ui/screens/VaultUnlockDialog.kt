package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.CipherMode
import com.example.crypto.FileCryptoEngine
import com.example.crypto.SecureMemory
import com.example.data.VaultMessageEntity
import com.example.ui.components.QrDisplayDialog
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate950
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VaultUnlockDialog(
    message: VaultMessageEntity,
    decryptedPlaintext: String?,
    errorMessage: String?,
    isDecrypting: Boolean,
    onCopySecret: (String, String) -> Unit,
    onShowStatus: (String) -> Unit,
    onDecrypt: (String, ByteArray?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(message.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isSnowden = message.cipherMode.contains("SNOWDEN")
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isSnowden) Cyan400.copy(alpha = 0.15f) else Emerald400.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = if (isSnowden) "Snowden" else "AES-256",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = if (isSnowden) Cyan400 else Emerald400,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (message.burnAfterReading) {
                        Surface(shape = RoundedCornerShape(6.dp), color = Amber400.copy(alpha = 0.15f)) {
                            Text("Burn-on-Open", style = MaterialTheme.typography.labelSmall, color = Amber400, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
            }
        },
        text = {
            VaultDetailUnlockContent(
                message = message,
                decryptedPlaintext = decryptedPlaintext,
                errorMessage = errorMessage,
                isDecrypting = isDecrypting,
                onCopySecret = onCopySecret,
                onShowStatus = onShowStatus,
                onDecrypt = onDecrypt
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (decryptedPlaintext == null) "Cancel" else "Close & Lock")
            }
        }
    )
}

@Composable
fun VaultDetailUnlockContent(
    message: VaultMessageEntity,
    decryptedPlaintext: String?,
    errorMessage: String?,
    isDecrypting: Boolean,
    onCopySecret: (String, String) -> Unit,
    onShowStatus: (String) -> Unit,
    onDecrypt: (String, ByteArray?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var passphrase by remember(message.id) { mutableStateOf("") }
    var isPassphraseVisible by remember(message.id) { mutableStateOf(false) }
    var keyfileName by remember(message.id) { mutableStateOf<String?>(null) }
    var keyfileHash by remember(message.id) { mutableStateOf<ByteArray?>(null) }
    var copiedToClipboard by remember { mutableStateOf(false) }
    var showQrCipher by remember { mutableStateOf(false) }

    val needsKeyfile = remember(message.encryptedPayload) { CipherMode.requiresKeyfile(message.encryptedPayload) }

    val keyfilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val pair = withContext(Dispatchers.IO) {
                    Pair(
                        FileCryptoEngine.resolveDisplayName(context, uri),
                        SecureMemory.hashKeyfileUri(context, uri).getOrNull()
                    )
                }
                SecureMemory.zeroize(keyfileHash)
                keyfileName = pair.first
                keyfileHash = pair.second
            }
        }
    }

    LaunchedEffect(copiedToClipboard) {
        if (copiedToClipboard) {
            delay(2000)
            copiedToClipboard = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!message.keyHint.isNullOrBlank()) {
            Text("Hint: ${message.keyHint}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (decryptedPlaintext == null) {
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                placeholder = { Text("Secret Passphrase...") },
                visualTransformation = if (isPassphraseVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { isPassphraseVisible = !isPassphraseVisible }) {
                        Icon(
                            imageVector = if (isPassphraseVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle visibility"
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("vault_unlock_passphrase_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Emerald400)
            )

            if (needsKeyfile) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { keyfilePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(keyfileName ?: "Attach Required 2FA Keyfile", maxLines = 1)
                    }
                    if (keyfileName != null) {
                        IconButton(onClick = {
                            SecureMemory.zeroize(keyfileHash)
                            keyfileHash = null
                            keyfileName = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear keyfile", tint = Rose500)
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(errorMessage, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { showQrCipher = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = "Show ciphertext QR", modifier = Modifier.size(18.dp))
                }
                Button(
                    onClick = { onDecrypt(passphrase, keyfileHash) },
                    enabled = !isDecrypting && passphrase.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("vault_unlock_submit_button")
                ) {
                    if (isDecrypting) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Unlock Secret", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            Text("DECRYPTED SECRET PLAINTEXT:", style = MaterialTheme.typography.labelSmall, color = Emerald400, fontWeight = FontWeight.Bold)

            Card(
                colors = CardDefaults.cardColors(containerColor = Slate950),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f))
            ) {
                Text(
                    text = decryptedPlaintext,
                    fontFamily = JetBrainsMono,
                    fontSize = 13.5.sp,
                    lineHeight = 20.sp,
                    color = Slate50,
                    modifier = Modifier.fillMaxWidth().padding(14.dp).testTag("vault_decrypted_text_display")
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onCopySecret(decryptedPlaintext, "Vault secret copied")
                        copiedToClipboard = true
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("copy_vault_unlocked_button")
                ) {
                    Icon(if (copiedToClipboard) Icons.Default.Check else Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (copiedToClipboard) "Copied" else "Copy")
                }
                Button(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            putExtra(Intent.EXTRA_TEXT, decryptedPlaintext)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Decrypted Text"))
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("share_vault_unlocked_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }
        }
    }

    if (showQrCipher) {
        QrDisplayDialog(
            title = "Encrypted Vault QR",
            payload = message.encryptedPayload,
            onSavePngSuccess = onShowStatus,
            onDismiss = { showQrCipher = false }
        )
    }
}
