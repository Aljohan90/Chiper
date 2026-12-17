package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.StorageConnectionStatus
import com.example.data.StorageLocationEntity
import com.example.data.StorageType
import com.example.data.VaultMessageEntity
import com.example.security.NfcTokenReadResult
import com.example.security.SecuritySettings
import com.example.security.VaultSecurityManager
import com.example.ui.AdvancedToolkitDelegate
import com.example.ui.VaultFilter
import com.example.ui.components.AddStorageLocationSheet
import com.example.ui.components.EntropyVisualizerCard
import com.example.ui.components.VaultLockOverlay
import com.example.ui.theme.Amber400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Rose500

private enum class VaultSubSection(val label: String) {
    MESSAGES("Vault & Entropy"),
    AUTHENTICATOR("2FA Authenticator"),
    DEAD_MAN("Dead Man's Switch")
}

@Composable
fun VaultScreen(
    messages: List<VaultMessageEntity>,
    totalMessageCount: Int,
    storageLocations: List<StorageLocationEntity>,
    storageStatuses: Map<Long, StorageConnectionStatus>,
    searchQuery: String,
    selectedFilter: VaultFilter,
    selectedMessage: VaultMessageEntity?,
    vaultDecryptPlaintext: String?,
    vaultDecryptError: String?,
    isVaultDecrypting: Boolean,
    securitySettings: SecuritySettings,
    isVaultUnlocked: Boolean,
    isDecoyMode: Boolean,
    vaultLockError: String?,
    securityManager: VaultSecurityManager,
    advancedToolkit: AdvancedToolkitDelegate,
    onUnlockVaultPassphrase: (String) -> Unit,
    onBiometricUnlockSuccess: () -> Unit,
    onNfcUnlockDetected: (NfcTokenReadResult) -> Unit,
    onSearchChanged: (String) -> Unit,
    onFilterSelected: (VaultFilter) -> Unit,
    onSelectMessage: (VaultMessageEntity?) -> Unit,
    onDecryptVaultMessage: (String, ByteArray?) -> Unit,
    onDeleteMessage: (Long) -> Unit,
    onClearEntireVault: () -> Unit,
    onAddStorageLocation: (Uri, StorageType, String) -> Unit,
    onReconnectStorageLocation: (StorageLocationEntity, Uri) -> Unit,
    onRemoveStorageLocation: (StorageLocationEntity) -> Unit,
    onExportVaultToLocation: (StorageLocationEntity) -> Unit,
    onBrowseStorageLocation: (StorageLocationEntity) -> Unit,
    onCopySecret: (String, String) -> Unit,
    onShowStatus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (securitySettings.isVaultLockEnabled && !isVaultUnlocked) {
        VaultLockOverlay(
            isBiometricEnabled = securitySettings.isBiometricEnabled,
            isNfcKeyEnabled = securitySettings.nfcKeyEnabled,
            nfcPairingSaltB64 = securitySettings.nfcPairingSaltB64,
            errorMessage = vaultLockError,
            securityManager = securityManager,
            onUnlockWithPassphrase = onUnlockVaultPassphrase,
            onBiometricSuccess = onBiometricUnlockSuccess,
            onNfcTokenDetected = onNfcUnlockDetected,
            modifier = modifier
        )
        return
    }

    var activeSection by remember { mutableStateOf(VaultSubSection.MESSAGES) }
    val totpAccounts by advancedToolkit.totpAccounts.collectAsStateWithLifecycle()

    var showClearConfirm by remember { mutableStateOf(false) }
    var showAddStorageSheet by remember { mutableStateOf(false) }
    var pendingStorageType by remember { mutableStateOf<StorageType?>(null) }
    var pendingStorageLabel by remember { mutableStateOf("") }
    var pendingReconnectTarget by remember { mutableStateOf<StorageLocationEntity?>(null) }

    val directoryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val reconnectTarget = pendingReconnectTarget
        val selectedType = pendingStorageType
        if (treeUri != null) {
            if (reconnectTarget != null) {
                onReconnectStorageLocation(reconnectTarget, treeUri)
            } else if (selectedType != null) {
                onAddStorageLocation(treeUri, selectedType, pendingStorageLabel)
            }
        }
        pendingStorageType = null
        pendingStorageLabel = ""
        pendingReconnectTarget = null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isTabletDetail = maxWidth >= 720.dp

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left / Main Vault Pane
            Column(
                modifier = Modifier
                    .then(if (isTabletDetail) Modifier.weight(1f) else Modifier.widthIn(max = 680.dp).fillMaxSize())
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.title_vault),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Encrypted at rest. Plaintext is never saved to disk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (totalMessageCount > 0) {
                            IconButton(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier.testTag("clear_vault_button")
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear all messages", tint = Rose500)
                            }
                        }
                        FilledTonalIconButton(
                            onClick = { showAddStorageSheet = true },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Emerald400.copy(alpha = 0.16f),
                                contentColor = Emerald400
                            ),
                            modifier = Modifier.testTag("add_storage_location_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.vault_add_storage_cd), modifier = Modifier.size(24.dp))
                        }
                    }
                }

                if (isDecoyMode) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Amber400.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Amber400.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shield, contentDescription = null, tint = Amber400, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Decoy Vault Active", style = MaterialTheme.typography.labelSmall, color = Amber400, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VaultSubSection.entries.forEach { section ->
                        FilterChip(
                            selected = activeSection == section,
                            onClick = { activeSection = section },
                            label = { Text(section.label) },
                            modifier = Modifier.testTag("vault_subsection_${section.name.lowercase()}")
                        )
                    }
                }

                when (activeSection) {
                    VaultSubSection.AUTHENTICATOR -> {
                        VaultAuthenticatorSection(
                            accounts = totpAccounts,
                            delegate = advancedToolkit,
                            onCopySecret = onCopySecret,
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        )
                    }
                    VaultSubSection.DEAD_MAN -> {
                        VaultDeadManSection(
                            config = securitySettings.deadManConfig,
                            delegate = advancedToolkit,
                            onCopySecret = onCopySecret,
                            modifier = Modifier.fillMaxWidth().weight(1f)
                        )
                    }
                    VaultSubSection.MESSAGES -> {
                // Search & Filters
                if (totalMessageCount > 0 || searchQuery.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChanged,
                        placeholder = { Text("Search title, hint, or #tags...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChanged("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("vault_search_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VaultFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { onFilterSelected(filter) },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("vault_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }

                if (totalMessageCount == 0 && storageLocations.isEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item(key = "entropy_visualizer_empty") {
                            EntropyVisualizerCard(initiallyExpanded = true)
                        }
                        item(key = "empty_vault_state") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Security, contentDescription = null, tint = Emerald400, modifier = Modifier.size(32.dp))
                                    }
                                    Text("Vault is Empty", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = "Encrypt a message and tap 'Save' to store it here, or tap '+' above to connect a Drive, USB, Phone, or Cloud folder.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.widthIn(max = 340.dp)
                                    )
                                    OutlinedButton(
                                        onClick = { showAddStorageSheet = true },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("empty_vault_add_storage_button")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Connect Drive / USB / Folder")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "entropy_visualizer_active") {
                            EntropyVisualizerCard(initiallyExpanded = false)
                        }
                        if (storageLocations.isNotEmpty()) {
                            item(key = "storage_header") {
                                Text(stringResource(R.string.vault_connected_storage_header), style = MaterialTheme.typography.labelSmall, color = Emerald400, letterSpacing = 1.sp)
                            }
                            items(items = storageLocations, key = { "storage_${it.id}" }) { location ->
                                StorageLocationCard(
                                    location = location,
                                    status = storageStatuses[location.id] ?: StorageConnectionStatus.CONNECTED,
                                    hasMessagesToExport = messages.isNotEmpty(),
                                    onExport = { onExportVaultToLocation(location) },
                                    onBrowse = { onBrowseStorageLocation(location) },
                                    onReconnect = {
                                        pendingReconnectTarget = location
                                        directoryPickerLauncher.launch(null)
                                    },
                                    onRemove = { onRemoveStorageLocation(location) }
                                )
                            }
                            item(key = "messages_spacer") { Spacer(Modifier.height(4.dp)) }
                        }

                        item(key = "messages_header") {
                            Text(stringResource(R.string.vault_saved_messages_header), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                        }

                        if (messages.isEmpty()) {
                            item(key = "messages_empty_hint") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = if (totalMessageCount == 0)
                                            "No saved encrypted messages yet. Save an item from Encrypt or import a .cvault backup above."
                                        else "No messages match your active search or filter.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        } else {
                            items(items = messages, key = { "msg_${it.id}" }) { item ->
                                VaultItemCard(
                                    item = item,
                                    isSelected = isTabletDetail && selectedMessage?.id == item.id,
                                    onOpen = { onSelectMessage(item) },
                                    onDelete = { onDeleteMessage(item.id) },
                                    onCopyCipher = { onCopySecret(item.encryptedPayload, "Ciphertext copied") }
                                )
                            }
                        }
                    }
                }
                }
                }
            }

            // Right Detail Pane (Adaptive List-Detail for Tablets & Foldables)
            if (isTabletDetail) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.weight(0.95f).fillMaxHeight().testTag("vault_tablet_detail_pane")
                ) {
                    if (selectedMessage == null) {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = Emerald400, modifier = Modifier.size(40.dp))
                                Text("Select an Encrypted Item", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Choose any saved message on the left to authenticate and decrypt side-by-side.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(selectedMessage.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { onSelectMessage(null) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close detail pane")
                                }
                            }
                            VaultDetailUnlockContent(
                                message = selectedMessage,
                                decryptedPlaintext = vaultDecryptPlaintext,
                                errorMessage = vaultDecryptError,
                                isDecrypting = isVaultDecrypting,
                                onCopySecret = onCopySecret,
                                onShowStatus = onShowStatus,
                                onDecrypt = onDecryptVaultMessage
                            )
                        }
                    }
                }
            }
        }

        // Modal Dialog for compact screens
        if (!isTabletDetail && selectedMessage != null) {
            VaultUnlockDialog(
                message = selectedMessage,
                decryptedPlaintext = vaultDecryptPlaintext,
                errorMessage = vaultDecryptError,
                isDecrypting = isVaultDecrypting,
                onCopySecret = onCopySecret,
                onShowStatus = onShowStatus,
                onDecrypt = onDecryptVaultMessage,
                onDismiss = { onSelectMessage(null) }
            )
        }
    }

    if (showAddStorageSheet) {
        AddStorageLocationSheet(
            onSelectStorageType = { type, label ->
                pendingReconnectTarget = null
                pendingStorageType = type
                pendingStorageLabel = label
                showAddStorageSheet = false
                directoryPickerLauncher.launch(null)
            },
            onDismiss = { showAddStorageSheet = false }
        )
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Wipe Entire Encrypted Vault?", fontWeight = FontWeight.Bold) },
            text = { Text("This permanently deletes all encrypted messages from local storage. This action cannot be reversed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearEntireVault()
                    },
                    modifier = Modifier.testTag("confirm_wipe_vault_button")
                ) { Text("Wipe All", color = Rose500, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") } }
        )
    }
}
