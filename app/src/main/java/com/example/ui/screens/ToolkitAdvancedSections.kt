package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AsymmetricKeyEntity
import com.example.data.StorageLocationEntity
import com.example.ui.AsymmetricUiState
import com.example.ui.ShamirUiState
import com.example.ui.components.QrDisplayDialog
import com.example.ui.components.QrScannerDialog
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate950

@Composable
fun AsymmetricSection(
    state: AsymmetricUiState,
    keys: List<AsymmetricKeyEntity>,
    onNewKeyNameChanged: (String) -> Unit,
    onGenerateOwnKey: (String) -> Unit,
    onGenerateHybridPqcKey: (String) -> Unit = {},
    onImportContactKey: (String, String) -> Unit,
    onDeleteKey: (Long) -> Unit,
    onSelectRecipient: (Long) -> Unit,
    onSelectOwnKey: (Long) -> Unit,
    onPlaintextChanged: (String) -> Unit,
    onDecryptInputChanged: (String) -> Unit,
    onEncrypt: () -> Unit,
    onDecrypt: () -> Unit,
    onCopySecret: (String, String) -> Unit,
    onShowStatus: (String) -> Unit
) {
    var showImportDialog by remember { mutableStateOf(false) }
    var qrContentToShow by remember { mutableStateOf<Pair<String, String>?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("POST-QUANTUM HYBRID (ML-KEM-768 + X25519)", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                Text(
                    "Combine Curve25519 with NIST ML-KEM-768 (Kyber) for harvest-now-decrypt-later resistance, or use classic X25519 ECDH.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = state.newKeyName,
                    onValueChange = onNewKeyNameChanged,
                    placeholder = { Text("Identity name (e.g. Pixel-Main)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("x25519_name_input")
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onGenerateHybridPqcKey(state.newKeyName) },
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                        modifier = Modifier.weight(1.25f).heightIn(min = 48.dp).testTag("generate_pqc_hybrid_button")
                    ) {
                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Gen PQC+X25519", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Button(
                        onClick = { onGenerateOwnKey(state.newKeyName) },
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("generate_x25519_button")
                    ) {
                        Text("Gen X25519", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }

                OutlinedButton(
                    onClick = { showImportDialog = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("import_contact_key_button")
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Contact Public Key")
                }

                if (keys.isNotEmpty()) {
                    HorizontalDivider()
                    keys.forEach { k ->
                        val isPqc = k.fingerprint.startsWith("PQ-") || k.publicKeyArmored.contains("HYBRID PQC")
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Slate950,
                            border = BorderStroke(1.dp, if (isPqc) Cyan400.copy(alpha = 0.65f) else if (k.isOwnIdentity) Emerald400.copy(alpha = 0.4f) else Cyan400.copy(alpha = 0.4f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${k.name} (${if (isPqc) "ML-KEM+X25519" else if (k.isOwnIdentity) "X25519 Own" else "Contact"})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isPqc) Cyan400 else if (k.isOwnIdentity) Emerald400 else Cyan400,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text("FP: ${k.fingerprint}", fontFamily = JetBrainsMono, fontSize = 10.sp, color = Slate400)
                                }
                                IconButton(onClick = { qrContentToShow = "Public Key: ${k.name}" to k.publicKeyArmored }) {
                                    Icon(Icons.Default.QrCode2, contentDescription = "Show public key QR", tint = Cyan400)
                                }
                                IconButton(onClick = { onCopySecret(k.publicKeyArmored, "Public key copied") }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy public key", tint = Emerald400)
                                }
                                IconButton(onClick = { onDeleteKey(k.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete key", tint = Rose500)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Encrypt for recipient
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ENCRYPT FOR RECIPIENT PUBLIC KEY", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    keys.forEach { k ->
                        FilterChip(
                            selected = state.selectedRecipientKeyId == k.id,
                            onClick = { onSelectRecipient(k.id) },
                            label = { Text(k.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = state.plaintextInput,
                    onValueChange = onPlaintextChanged,
                    label = { Text("Secret message for recipient") },
                    modifier = Modifier.fillMaxWidth().testTag("asym_plaintext_input")
                )
                Button(
                    onClick = onEncrypt,
                    enabled = state.plaintextInput.isNotBlank() && state.selectedRecipientKeyId != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("asym_encrypt_button")
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Encrypt with X25519", fontWeight = FontWeight.Bold)
                }
                state.ciphertextOutput?.let { out ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Slate950) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(out, fontFamily = JetBrainsMono, fontSize = 10.sp, color = Emerald400, maxLines = 6)
                            OutlinedButton(
                                onClick = { onCopySecret(out, "X25519 message copied") },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Copy X25519 Block")
                            }
                        }
                    }
                }
            }
        }

        // Decrypt with own private key
        val ownKeys = keys.filter { it.isOwnIdentity && !it.privateKeyBase64.isNullOrBlank() }
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("DECRYPT WITH YOUR PRIVATE KEY", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ownKeys.forEach { k ->
                        FilterChip(
                            selected = state.selectedOwnKeyId == k.id,
                            onClick = { onSelectOwnKey(k.id) },
                            label = { Text(k.name) }
                        )
                    }
                }
                OutlinedTextField(
                    value = state.decryptInput,
                    onValueChange = onDecryptInputChanged,
                    label = { Text("Paste CIPHERVAULT X25519 MESSAGE") },
                    modifier = Modifier.fillMaxWidth().testTag("asym_decrypt_input")
                )
                Button(
                    onClick = onDecrypt,
                    enabled = state.decryptInput.isNotBlank() && state.selectedOwnKeyId != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("asym_decrypt_button")
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Decrypt with Private Key", fontWeight = FontWeight.Bold)
                }
                state.decryptedOutput?.let { plain ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f))) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(plain, fontFamily = JetBrainsMono, fontSize = 13.sp, color = Slate50)
                            OutlinedButton(
                                onClick = { onCopySecret(plain, "Decrypted X25519 message copied") },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("asym_copy_decrypted_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Decrypted Text")
                            }
                        }
                    }
                }
                state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Rose500) }
            }
        }
    }

    if (showImportDialog) {
        ImportContactKeyDialog(
            onImport = { name, key ->
                showImportDialog = false
                onImportContactKey(name, key)
            },
            onDismiss = { showImportDialog = false }
        )
    }

    qrContentToShow?.let { (title, payload) ->
        QrDisplayDialog(
            title = title,
            payload = payload,
            onSavePngSuccess = onShowStatus,
            onDismiss = { qrContentToShow = null }
        )
    }
}

@Composable
private fun ImportContactKeyDialog(
    onImport: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var keyText by remember { mutableStateOf("") }
    var showQrScan by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Import Contact X25519 Key", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Contact Name") }, singleLine = true)
                OutlinedTextField(
                    value = keyText,
                    onValueChange = { keyText = it },
                    label = { Text("Public Key Armor or Base64") },
                    trailingIcon = {
                        IconButton(onClick = { showQrScan = true }) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan key QR", tint = Cyan400)
                        }
                    },
                    modifier = Modifier.height(120.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onImport(name, keyText) }, enabled = keyText.isNotBlank()) { Text("Import") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )

    if (showQrScan) {
        QrScannerDialog(
            onQrScanned = {
                keyText = it
                showQrScan = false
            },
            onDismiss = { showQrScan = false }
        )
    }
}

@Composable
fun ShamirSection(
    state: ShamirUiState,
    storageLocations: List<StorageLocationEntity>,
    onSecretChanged: (String) -> Unit,
    onParamsChanged: (Int, Int) -> Unit,
    onSplit: () -> Unit,
    onUpdateCombineInput: (Int, String) -> Unit,
    onAddCombineSlot: () -> Unit,
    onCombine: () -> Unit,
    onSaveShareToStorage: (StorageLocationEntity, Int, String) -> Unit,
    onApplyToEncrypt: (String) -> Unit,
    onCopySecret: (String, String) -> Unit,
    onShowStatus: (String) -> Unit
) {
    var shareQr by remember { mutableStateOf<Pair<String, String>?>(null) }
    var scanSlotIdx by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("SHAMIR'S SECRET SHARING (SPLIT KEY)", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                Text(
                    "Split a master passphrase across N shares over GF(2^8) where any K shares reconstruct the key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = state.secretInput,
                    onValueChange = onSecretChanged,
                    label = { Text("Secret Passphrase to Split") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("shamir_secret_input")
                )

                Text("Total Shares (N): ${state.totalShares} • Threshold Required (K): ${state.threshold}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = state.totalShares.toFloat(),
                    onValueChange = { onParamsChanged(it.toInt(), state.threshold.coerceAtMost(it.toInt())) },
                    valueRange = 2f..6f,
                    steps = 3
                )
                Slider(
                    value = state.threshold.toFloat(),
                    onValueChange = { onParamsChanged(state.totalShares, it.toInt()) },
                    valueRange = 2f..state.totalShares.toFloat().coerceAtLeast(2f),
                    steps = (state.totalShares - 2).coerceAtLeast(0)
                )

                Button(
                    onClick = onSplit,
                    enabled = state.secretInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("shamir_split_button")
                ) {
                    Text("Split into ${state.threshold}-of-${state.totalShares} Shares", fontWeight = FontWeight.Bold)
                }

                state.generatedShares.forEachIndexed { idx, share ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.3f))) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Share #${idx + 1}", style = MaterialTheme.typography.labelSmall, color = Cyan400, fontWeight = FontWeight.Bold)
                                    Text(share, fontFamily = JetBrainsMono, fontSize = 10.sp, color = Slate50, maxLines = 2)
                                }
                                IconButton(onClick = { shareQr = "Shamir Share #${idx + 1}" to share }) {
                                    Icon(Icons.Default.QrCode2, contentDescription = "Share QR", tint = Cyan400)
                                }
                                IconButton(onClick = { onCopySecret(share, "Share #${idx + 1} copied") }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy share", tint = Emerald400)
                                }
                            }
                            if (storageLocations.isNotEmpty()) {
                                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    storageLocations.forEach { loc ->
                                        OutlinedButton(
                                            onClick = { onSaveShareToStorage(loc, idx, share) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(loc.label, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("RECONSTRUCT KEY FROM K SHARES", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                    TextButton(onClick = onAddCombineSlot) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Add Slot")
                    }
                }
                state.combineInputs.forEachIndexed { idx, value ->
                    OutlinedTextField(
                        value = value,
                        onValueChange = { onUpdateCombineInput(idx, it) },
                        label = { Text("Share #${idx + 1} (CV-SSS1:...)") },
                        trailingIcon = {
                            IconButton(onClick = { scanSlotIdx = idx }) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = "Scan share QR", tint = Cyan400)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("shamir_combine_input_$idx")
                    )
                }

                Button(
                    onClick = onCombine,
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("shamir_combine_button")
                ) {
                    Text("Reconstruct Passphrase", fontWeight = FontWeight.Bold)
                }

                state.reconstructedSecret?.let { recovered ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Reconstructed Secret:", style = MaterialTheme.typography.labelSmall, color = Emerald400)
                            Text(recovered, fontFamily = JetBrainsMono, fontSize = 13.sp, color = Emerald400, modifier = Modifier.testTag("shamir_reconstructed_text"))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { onCopySecret(recovered, "Recovered secret copied") },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Copy")
                                }
                                Button(
                                    onClick = { onApplyToEncrypt(recovered) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Use in Encrypt")
                                }
                            }
                        }
                    }
                }
                state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Rose500) }
            }
        }
    }

    shareQr?.let { (title, payload) ->
        QrDisplayDialog(title = title, payload = payload, onSavePngSuccess = onShowStatus, onDismiss = { shareQr = null })
    }

    scanSlotIdx?.let { slot ->
        QrScannerDialog(
            onQrScanned = { scanned ->
                onUpdateCombineInput(slot, scanned)
                scanSlotIdx = null
            },
            onDismiss = { scanSlotIdx = null }
        )
    }
}
