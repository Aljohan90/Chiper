package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.TotpEngine
import com.example.ui.AdvancedToolkitDelegate
import com.example.ui.DecryptedTotpView
import com.example.ui.components.QrScannerDialog
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay

@Composable
fun VaultAuthenticatorSection(
    accounts: List<DecryptedTotpView>,
    delegate: AdvancedToolkitDelegate,
    onCopySecret: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(500L)
        }
    }

    var showAddDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var exportedBackupPayload by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Slate950,
            border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Emerald400, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("OFFLINE 2FA AUTHENTICATOR", style = MaterialTheme.typography.labelSmall, color = Emerald400, fontWeight = FontWeight.Bold)
                            Text("RFC 6238 TOTP & RFC 4226 HOTP • Keystore Encrypted", style = MaterialTheme.typography.bodySmall, color = Slate400, fontSize = 11.sp)
                        }
                    }
                    Surface(shape = RoundedCornerShape(8.dp), color = Emerald400.copy(alpha = 0.14f)) {
                        Text(
                            text = "${accounts.size} tokens",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = Emerald400,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showQrScanner = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("totp_scan_qr_button")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan QR", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { showAddDialog = true },
                        border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("totp_add_manual_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, tint = Cyan400, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Manual Key", color = Cyan400)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showBackupDialog = true },
                        enabled = accounts.isNotEmpty(),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("totp_backup_button")
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null, tint = Emerald400, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Backup (.cvault)", color = Slate200)
                    }
                    OutlinedButton(
                        onClick = { showRestoreDialog = true },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("totp_restore_button")
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, tint = Cyan400, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Restore", color = Slate200)
                    }
                }
            }
        }

        if (accounts.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Cyan400, modifier = Modifier.size(34.dp))
                    Text("No 2FA Accounts Configured", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Scan any otpauth:// QR code or enter a Base32 setup key above. Secrets are hardware-encrypted offline and exportable as Argon2id-armored .cvault backups.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(items = accounts, key = { it.entity.id }) { item ->
                    val entity = item.entity
                    val code = remember(item.secretBase32, nowMillis / 1000L, entity.counter) {
                        if (entity.isHotp) {
                            TotpEngine.generateHotpCode(
                                secretBase32 = item.secretBase32,
                                counter = entity.counter,
                                digits = entity.digits,
                                algorithm = entity.algorithm
                            ).getOrDefault("------")
                        } else {
                            TotpEngine.generateTotpCode(
                                secretBase32 = item.secretBase32,
                                timeMillis = nowMillis,
                                periodSeconds = entity.periodSeconds,
                                digits = entity.digits,
                                algorithm = entity.algorithm
                            ).getOrDefault("------")
                        }
                    }
                    val formattedCode = if (code.length == 6) "${code.substring(0, 3)} ${code.substring(3)}" else code
                    val remSec = if (!entity.isHotp) TotpEngine.remainingSeconds(nowMillis, entity.periodSeconds) else 0
                    val frac = if (!entity.isHotp) TotpEngine.progressFraction(nowMillis, entity.periodSeconds) else 1f
                    val urgent = !entity.isHotp && remSec <= 5

                    Card(
                        colors = CardDefaults.cardColors(containerColor = Slate950),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, if (urgent) Amber400.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entity.issuer,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Slate50
                                    )
                                    Text(
                                        text = "${entity.accountName} • ${if (entity.isHotp) "HOTP #${entity.counter}" else "TOTP ${entity.periodSeconds}s"} (${entity.algorithm})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Slate400,
                                        fontSize = 11.sp
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (entity.isHotp) {
                                        IconButton(onClick = { delegate.advanceHotpCounter(entity) }) {
                                            Icon(Icons.Default.Refresh, contentDescription = "Next HOTP counter", tint = Cyan400)
                                        }
                                    }
                                    IconButton(onClick = { onCopySecret(code, "${entity.issuer} 2FA code copied") }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy 2FA code", tint = Emerald400)
                                    }
                                    IconButton(onClick = { delegate.deleteTotpAccount(entity.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove 2FA account", tint = Rose500)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    text = formattedCode,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (urgent) Amber400 else Emerald400
                                )
                                if (!entity.isHotp) {
                                    Text(
                                        text = "${remSec}s",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (urgent) Amber400 else Cyan400
                                    )
                                }
                            }

                            if (!entity.isHotp) {
                                LinearProgressIndicator(
                                    progress = { frac },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                    color = if (urgent) Amber400 else Emerald400,
                                    trackColor = Slate800
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrScanned = { scanned ->
                showQrScanner = false
                delegate.addTotpFromQrUri(scanned)
            },
            onDismiss = { showQrScanner = false }
        )
    }

    if (showAddDialog) {
        AddTotpManualDialog(
            onSave = { issuer, acct, secret, digits, period, algo, isHotp ->
                showAddDialog = false
                delegate.addTotpManual(issuer, acct, secret, digits, period, algo, isHotp)
            },
            onDismiss = { showAddDialog = false }
        )
    }

    if (showBackupDialog) {
        var backupPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = {
                showBackupDialog = false
                exportedBackupPayload = null
            },
            title = { Text("Encrypted .cvault 2FA Backup", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Locks all ${accounts.size} 2FA tokens inside an Argon2id Snowden Armor envelope for safe offline device migration.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = backupPass,
                        onValueChange = { backupPass = it },
                        label = { Text("Backup Passphrase (min 4 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            delegate.exportTotpBackup(backupPass) { armored ->
                                exportedBackupPayload = armored
                            }
                        },
                        enabled = backupPass.length >= 4,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("Generate Encrypted Backup")
                    }
                    exportedBackupPayload?.let { payload ->
                        Surface(shape = RoundedCornerShape(10.dp), color = Slate950) {
                            Text(payload, fontFamily = JetBrainsMono, fontSize = 10.sp, color = Emerald400, maxLines = 6, modifier = Modifier.padding(10.dp))
                        }
                        OutlinedButton(
                            onClick = { onCopySecret(payload, "Encrypted 2FA backup copied") },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Copy .cvault Armor Backup")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showBackupDialog = false
                    exportedBackupPayload = null
                }) { Text("Done") }
            }
        )
    }

    if (showRestoreDialog) {
        var armorInput by remember { mutableStateOf("") }
        var restorePass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text("Restore Encrypted 2FA Backup", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = armorInput,
                        onValueChange = { armorInput = it },
                        label = { Text("Paste Argon2id 2FA Backup Payload") },
                        modifier = Modifier.fillMaxWidth().height(110.dp)
                    )
                    OutlinedTextField(
                        value = restorePass,
                        onValueChange = { restorePass = it },
                        label = { Text("Backup Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreDialog = false
                        delegate.importTotpBackup(armorInput, restorePass)
                    },
                    enabled = armorInput.isNotBlank() && restorePass.isNotBlank()
                ) { Text("Restore Tokens") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AddTotpManualDialog(
    onSave: (String, String, String, Int, Int, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var issuer by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var algorithm by remember { mutableStateOf("SHA1") }
    var isHotp by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add 2FA Secret Key", fontWeight = FontWeight.Bold) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = issuer, onValueChange = { issuer = it }, label = { Text("Service / Issuer (e.g. GitHub)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = account, onValueChange = { account = it }, label = { Text("Account / Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = secret, onValueChange = { secret = it }, label = { Text("Base32 Secret Key (A-Z, 2-7)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("SHA1", "SHA256", "SHA512").forEach { alg ->
                        FilterChip(
                            selected = algorithm == alg,
                            onClick = { algorithm = alg },
                            label = { Text(alg) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Counter-based (HOTP)", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = isHotp, onCheckedChange = { isHotp = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(issuer, account, secret, 6, 30, algorithm, isHotp) },
                enabled = secret.isNotBlank()
            ) { Text("Save Token") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
