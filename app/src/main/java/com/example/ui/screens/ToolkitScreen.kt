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
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.HideImage
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.example.crypto.KdfType
import com.example.crypto.PassphraseGenerator
import com.example.crypto.ShredStandard
import com.example.data.AsymmetricKeyEntity
import com.example.data.SafFileItem
import com.example.data.StorageLocationEntity
import com.example.security.SecuritySettings
import com.example.ui.AdvancedToolkitDelegate
import com.example.ui.FileCryptoUiState
import com.example.ui.MetadataToolkitDelegate
import com.example.ui.StegoUiState
import com.example.ui.ToolkitSubTab
import com.example.ui.ToolkitUiState
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate950

@Composable
fun ToolkitScreen(
    state: ToolkitUiState,
    storageLocations: List<StorageLocationEntity>,
    asymmetricKeys: List<AsymmetricKeyEntity>,
    metadataToolkit: MetadataToolkitDelegate,
    advancedToolkit: AdvancedToolkitDelegate,
    securitySettings: SecuritySettings,
    onSwitchSubTab: (ToolkitSubTab) -> Unit,
    onSetFileCryptoMode: (Boolean) -> Unit,
    onSelectFileForCrypto: (Uri, Boolean) -> Unit,
    onFileCryptoPassphraseChanged: (String) -> Unit,
    onFileCryptoKdfChanged: (KdfType) -> Unit,
    onToggleFileScrubBeforeEncrypt: (Boolean) -> Unit,
    onAttachFileCryptoKeyfile: (Uri) -> Unit,
    onClearFileCryptoKeyfile: () -> Unit,
    onClearFileCrypto: () -> Unit,
    onExecuteFileCryptoToUri: (Uri) -> Unit,
    onEncryptFileToMountedStorage: (StorageLocationEntity) -> Unit,
    onAddShredTargets: (List<Uri>) -> Unit,
    onRemoveShredTarget: (Uri) -> Unit,
    onClearShredQueue: () -> Unit,
    onSelectShredStandard: (ShredStandard) -> Unit,
    onToggleShredScrambleName: (Boolean) -> Unit,
    onToggleShredVerifyFinalPass: (Boolean) -> Unit,
    onLoadMountedFilesForShredder: (StorageLocationEntity) -> Unit,
    onCloseShredderMountedBrowser: () -> Unit,
    onAddMountedFileToShredder: (SafFileItem) -> Unit,
    onExecuteShred: () -> Unit,
    onSelectStegoCarrier: (Uri) -> Unit,
    onStegoPayloadChanged: (String) -> Unit,
    onStegoPassphraseChanged: (String) -> Unit,
    onUseLastEncryptedInStego: () -> Unit,
    onEncodeStego: () -> Unit,
    onSaveStegoPng: (Uri) -> Unit,
    onSaveStegoToMountedStorage: (StorageLocationEntity) -> Unit,
    onExtractStego: () -> Unit,
    onClearStego: () -> Unit,
    onLoadIntoDecrypt: (String) -> Unit,
    onNewAsymKeyNameChanged: (String) -> Unit,
    onGenerateOwnX25519: (String) -> Unit,
    onGenerateOwnHybridPqc: (String) -> Unit,
    onImportContactKey: (String, String) -> Unit,
    onDeleteAsymKey: (Long) -> Unit,
    onSelectAsymRecipient: (Long) -> Unit,
    onSelectAsymOwnKey: (Long) -> Unit,
    onAsymPlaintextChanged: (String) -> Unit,
    onAsymDecryptInputChanged: (String) -> Unit,
    onAsymEncrypt: () -> Unit,
    onAsymDecrypt: () -> Unit,
    onShamirSecretChanged: (String) -> Unit,
    onShamirParamsChanged: (Int, Int) -> Unit,
    onSplitShamir: () -> Unit,
    onUpdateShamirCombineInput: (Int, String) -> Unit,
    onAddShamirCombineSlot: () -> Unit,
    onCombineShamir: () -> Unit,
    onSaveShareToStorage: (StorageLocationEntity, Int, String) -> Unit,
    onApplyPassphraseToEncrypt: (String) -> Unit,
    onCopySecret: (String, String) -> Unit,
    onShowStatus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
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
                Text("Crypto Toolkit", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "File encryption, shredder, secret camera & voice, metadata forensics, PNG steganography, PQC+X25519, Ed25519 signing, offline P2P, and Argon2id benchmark.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolkitSubTab.entries.forEach { tab ->
                    FilterChip(
                        selected = state.activeSubTab == tab,
                        onClick = { onSwitchSubTab(tab) },
                        label = { Text(tab.title) },
                        modifier = Modifier.testTag("toolkit_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (state.activeSubTab) {
                ToolkitSubTab.FILES -> FileCryptoSection(
                    state = state.fileCrypto,
                    storageLocations = storageLocations,
                    onSetMode = onSetFileCryptoMode,
                    onSelectSource = onSelectFileForCrypto,
                    onPassphraseChanged = onFileCryptoPassphraseChanged,
                    onKdfChanged = onFileCryptoKdfChanged,
                    onToggleScrubBeforeEncrypt = onToggleFileScrubBeforeEncrypt,
                    onAttachKeyfile = onAttachFileCryptoKeyfile,
                    onClearKeyfile = onClearFileCryptoKeyfile,
                    onClear = onClearFileCrypto,
                    onExecuteToUri = onExecuteFileCryptoToUri,
                    onSaveToMountedStorage = onEncryptFileToMountedStorage
                )
                ToolkitSubTab.SHREDDER -> ShredderSection(
                    state = state.shredder,
                    storageLocations = storageLocations,
                    onAddTargets = onAddShredTargets,
                    onRemoveTarget = onRemoveShredTarget,
                    onClearQueue = onClearShredQueue,
                    onSelectStandard = onSelectShredStandard,
                    onToggleScrambleName = onToggleShredScrambleName,
                    onToggleVerifyFinalPass = onToggleShredVerifyFinalPass,
                    onLoadMountedFiles = onLoadMountedFilesForShredder,
                    onCloseMountedBrowser = onCloseShredderMountedBrowser,
                    onAddMountedFile = onAddMountedFileToShredder,
                    onExecuteShred = onExecuteShred
                )
                ToolkitSubTab.CAMERA_AUDIO -> ToolkitCameraAudioSection(
                    delegate = advancedToolkit,
                    storageLocations = storageLocations
                )
                ToolkitSubTab.METADATA_SCAN -> MetadataScannerSection(
                    state = state.metadataScanner,
                    delegate = metadataToolkit,
                    onCopySecret = onCopySecret
                )
                ToolkitSubTab.METADATA_SCRAPE -> MetadataScraperSection(
                    state = state.metadataScraper,
                    storageLocations = storageLocations,
                    delegate = metadataToolkit,
                    onCopySecret = onCopySecret
                )
                ToolkitSubTab.STEGO -> StegoSection(
                    state = state.stego,
                    storageLocations = storageLocations,
                    onSelectCarrier = onSelectStegoCarrier,
                    onPayloadChanged = onStegoPayloadChanged,
                    onPassphraseChanged = onStegoPassphraseChanged,
                    onUseLastEncrypted = onUseLastEncryptedInStego,
                    onEncodeStego = onEncodeStego,
                    onSaveStegoPng = onSaveStegoPng,
                    onSaveToMountedStorage = onSaveStegoToMountedStorage,
                    onExtractStego = onExtractStego,
                    onClear = onClearStego,
                    onLoadIntoDecrypt = onLoadIntoDecrypt,
                    onCopySecret = onCopySecret
                )
                ToolkitSubTab.ASYMMETRIC -> AsymmetricSection(
                    state = state.asymmetric,
                    keys = asymmetricKeys,
                    onNewKeyNameChanged = onNewAsymKeyNameChanged,
                    onGenerateOwnKey = onGenerateOwnX25519,
                    onGenerateHybridPqcKey = onGenerateOwnHybridPqc,
                    onImportContactKey = onImportContactKey,
                    onDeleteKey = onDeleteAsymKey,
                    onSelectRecipient = onSelectAsymRecipient,
                    onSelectOwnKey = onSelectAsymOwnKey,
                    onPlaintextChanged = onAsymPlaintextChanged,
                    onDecryptInputChanged = onAsymDecryptInputChanged,
                    onEncrypt = onAsymEncrypt,
                    onDecrypt = onAsymDecrypt,
                    onCopySecret = onCopySecret,
                    onShowStatus = onShowStatus
                )
                ToolkitSubTab.SIGNER -> Ed25519SignerSection(
                    delegate = advancedToolkit,
                    storageLocations = storageLocations,
                    onCopySecret = onCopySecret
                )
                ToolkitSubTab.P2P -> P2pTransferSection(
                    delegate = advancedToolkit,
                    onCopySecret = onCopySecret,
                    onLoadIntoDecrypt = onLoadIntoDecrypt
                )
                ToolkitSubTab.SHAMIR -> ShamirSection(
                    state = state.shamir,
                    storageLocations = storageLocations,
                    onSecretChanged = onShamirSecretChanged,
                    onParamsChanged = onShamirParamsChanged,
                    onSplit = onSplitShamir,
                    onUpdateCombineInput = onUpdateShamirCombineInput,
                    onAddCombineSlot = onAddShamirCombineSlot,
                    onCombine = onCombineShamir,
                    onSaveShareToStorage = onSaveShareToStorage,
                    onApplyToEncrypt = onApplyPassphraseToEncrypt,
                    onCopySecret = onCopySecret,
                    onShowStatus = onShowStatus
                )
                ToolkitSubTab.BREACH -> BreachAndBenchmarkSection(
                    delegate = advancedToolkit,
                    securitySettings = securitySettings
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun FileCryptoSection(
    state: FileCryptoUiState,
    storageLocations: List<StorageLocationEntity>,
    onSetMode: (Boolean) -> Unit,
    onSelectSource: (Uri, Boolean) -> Unit,
    onPassphraseChanged: (String) -> Unit,
    onKdfChanged: (KdfType) -> Unit,
    onToggleScrubBeforeEncrypt: (Boolean) -> Unit,
    onAttachKeyfile: (Uri) -> Unit,
    onClearKeyfile: () -> Unit,
    onClear: () -> Unit,
    onExecuteToUri: (Uri) -> Unit,
    onSaveToMountedStorage: (StorageLocationEntity) -> Unit
) {
    var showPass by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onSelectSource(uri, state.isEncryptingMode)
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onSelectSource(uri, true)
    }
    val keyfilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onAttachKeyfile(uri)
    }
    val saveOutputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        if (destUri != null) onExecuteToUri(destUri)
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("STREAMING FILE & PHOTO CRYPTO", style = MaterialTheme.typography.labelSmall, color = Emerald400)
            Text(
                "Encrypts PDFs, ZIPs, photos, and documents in 64 KB AES-256-GCM chunks with encrypted original filenames and optional automatic metadata scrubbing.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.isEncryptingMode,
                    onClick = { onSetMode(true) },
                    label = { Text("Encrypt File -> .cvfile") },
                    modifier = Modifier.testTag("file_crypto_mode_encrypt")
                )
                FilterChip(
                    selected = !state.isEncryptingMode,
                    onClick = { onSetMode(false) },
                    label = { Text("Decrypt .cvfile") },
                    modifier = Modifier.testTag("file_crypto_mode_decrypt")
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { filePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("pick_file_crypto_button")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick File")
                }
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("pick_photo_crypto_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick Media")
                }
            }

            if (state.selectedSourceName != null && state.selectedSourceUri != Uri.EMPTY) {
                Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f))) {
                    Text(
                        text = "Selected: ${state.selectedSourceName}",
                        fontFamily = JetBrainsMono,
                        fontSize = 12.sp,
                        color = Emerald400,
                        modifier = Modifier.fillMaxWidth().padding(12.dp)
                    )
                }
            }

            if (state.isEncryptingMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text("Auto-Scrub Metadata Before Encrypting", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Strips EXIF/GPS, PNG text, PDF & Office tags in memory before encryption.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.scrubMetadataBeforeEncrypt,
                        onCheckedChange = onToggleScrubBeforeEncrypt,
                        modifier = Modifier.testTag("file_crypto_scrub_switch")
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KdfType.entries.forEach { kdf ->
                    FilterChip(
                        selected = state.kdfType == kdf,
                        onClick = { onKdfChanged(kdf) },
                        label = { Text(kdf.displayName) }
                    )
                }
            }

            OutlinedTextField(
                value = state.passphrase,
                onValueChange = onPassphraseChanged,
                label = { Text("File Encryption Passphrase") },
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.isEncryptingMode) {
                            IconButton(
                                onClick = {
                                    onPassphraseChanged(PassphraseGenerator.generateComplexKey(24, true))
                                    showPass = true
                                },
                                modifier = Modifier.testTag("file_crypto_generate_pass_button")
                            ) {
                                Icon(Icons.Default.Key, contentDescription = "Generate random file password", tint = Emerald400)
                            }
                        }
                        IconButton(onClick = { showPass = !showPass }) {
                            Text(if (showPass) "Hide" else "Show", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("file_crypto_passphrase_input")
            )

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { keyfilePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(state.keyfileName ?: "Optional 2FA Keyfile", maxLines = 1)
                }
                if (state.keyfileName != null) {
                    IconButton(onClick = onClearKeyfile) {
                        Icon(Icons.Default.Close, contentDescription = "Clear keyfile", tint = Rose500)
                    }
                }
            }

            val ready = state.selectedSourceUri != null && state.selectedSourceUri != Uri.EMPTY && state.passphrase.isNotBlank() && !state.isProcessing
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val baseName = state.selectedSourceName ?: "document"
                        val defaultOut = if (state.isEncryptingMode) "$baseName.cvfile" else baseName.removeSuffix(".cvfile").ifBlank { "decrypted_file" }
                        saveOutputLauncher.launch(defaultOut)
                    },
                    enabled = ready,
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("execute_file_crypto_button")
                ) {
                    if (state.isProcessing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Icon(if (state.isEncryptingMode) Icons.Default.Lock else Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.isEncryptingMode) "Encrypt & Save File" else "Decrypt & Save File", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onClear,
                    modifier = Modifier.height(48.dp).testTag("file_crypto_clear_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear file crypto fields", tint = Rose500)
                }
            }

            if (state.isEncryptingMode && storageLocations.isNotEmpty() && ready) {
                Text("Or encrypt directly to Mounted Vault Storage:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

            state.resultMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = Emerald400, fontWeight = FontWeight.SemiBold)
            }
            state.error?.let { err ->
                Text(err, style = MaterialTheme.typography.bodySmall, color = Rose500, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun StegoSection(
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
    onCopySecret: (String, String) -> Unit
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

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("AES-256-GCM SCATTERED LSB STEGANOGRAPHY", style = MaterialTheme.typography.labelSmall, color = Cyan400)
            Text(
                "Encrypts and scatters hidden payloads uniformly across lossless PNG pixels using Argon2id + HMAC-SHA256 permutation with zero header signatures.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            Text(if (showStegoPass) "Hide" else "Show", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("stego_passphrase_input")
            )

            OutlinedTextField(
                value = state.hiddenPayloadInput,
                onValueChange = onPayloadChanged,
                label = { Text("Encrypted Payload or Secret to Hide") },
                trailingIcon = {
                    IconButton(onClick = { clipboard.getText()?.text?.let(onPayloadChanged) }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste payload", tint = Emerald400)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(110.dp).testTag("stego_payload_input")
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
                    Text("Hide in PNG", fontWeight = FontWeight.Bold)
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
                    modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(10.dp))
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
                Surface(shape = RoundedCornerShape(12.dp), color = Slate950, border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f))) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Extracted Payload:", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                        Text(extracted, fontFamily = JetBrainsMono, fontSize = 11.sp, color = Cyan400, maxLines = 5)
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
}
