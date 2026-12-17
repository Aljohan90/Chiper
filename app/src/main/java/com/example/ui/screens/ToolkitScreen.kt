package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.KdfType
import com.example.crypto.PassphraseGenerator
import com.example.crypto.ShredStandard
import com.example.data.SafFileItem
import com.example.data.StorageLocationEntity
import com.example.ui.FileCryptoUiState
import com.example.ui.MetadataToolkitDelegate
import com.example.ui.NotepadDelegate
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
    metadataToolkit: MetadataToolkitDelegate,
    notepadDelegate: NotepadDelegate,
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
    onCopySecret: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var isViewingAppMenu by remember(state.activeSubTab) {
        mutableStateOf(state.activeSubTab != ToolkitSubTab.NOTEPAD)
    }

    if (!isViewingAppMenu) {
        BackHandler { isViewingAppMenu = true }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isViewingAppMenu) {
                // ==============================================================
                // TOOLKIT APPS LIST MENU (APPS LISTED DOWN)
                // ==============================================================
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Cyan400.copy(alpha = 0.15f),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Apps, contentDescription = null, tint = Cyan400, modifier = Modifier.size(20.dp))
                                }
                            }
                            Text("Crypto Toolkit Apps", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Specialized military-grade security utilities. Tap any app below to explore its features and launch its workspace:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // 1. File & Folder Encryption App Card
                    ToolkitAppMenuItemCard(
                        title = "File & Folder Encryption",
                        badge = "SECURITY • AES-256 & ARGON2ID",
                        tagline = "Enterprise-grade authenticated encryption for whole files, documents, and folders.",
                        icon = Icons.Default.Lock,
                        accentColor = Cyan400,
                        testTag = "toolkit_tab_files",
                        features = listOf(
                            "AES-256-GCM authenticated cipher preventing data tampering",
                            "Argon2id (48 MiB) & PBKDF2-SHA512 key derivation resistance",
                            "Hardware 2FA USB keyfile authentication support",
                            "Automatic EXIF metadata scrubbing before encryption",
                            "Direct backup export to mounted USB, phone, or cloud storage"
                        ),
                        onLaunch = {
                            onSwitchSubTab(ToolkitSubTab.FILES)
                            isViewingAppMenu = false
                        }
                    )

                    // 2. Military File Shredder App Card
                    ToolkitAppMenuItemCard(
                        title = "Military File Shredder",
                        badge = "DATA DESTRUCTION • DOD 5220.22-M",
                        tagline = "Permanent zeroization & multi-pass cryptographic overwrite beyond hardware recovery.",
                        icon = Icons.Default.DeleteSweep,
                        accentColor = Rose500,
                        testTag = "toolkit_tab_shredder",
                        features = listOf(
                            "DoD 5220.22-M (3-Pass & 7-Pass ECE) compliant wiping",
                            "Gutmann 35-Pass magnetic media cryptographic destruction",
                            "Random filename & timestamp scrambling to eradicate index traces",
                            "Live animated status indicator with real-time overwrite pass logs",
                            "Connected storage browser to shred mounted USB & local files"
                        ),
                        onLaunch = {
                            onSwitchSubTab(ToolkitSubTab.SHREDDER)
                            isViewingAppMenu = false
                        }
                    )

                    // 3. Metadata Scanner & Scraper App Card
                    ToolkitAppMenuItemCard(
                        title = "Metadata Scanner & Scraper",
                        badge = "FORENSICS • ZERO-TRACE SANITIZER",
                        tagline = "Deep forensic inspection of camera/GPS telemetry and zero-trace metadata stripping.",
                        icon = Icons.Default.PhotoLibrary,
                        accentColor = Color(0xFFFBBF24),
                        testTag = "toolkit_tab_metadata",
                        features = listOf(
                            "Deep EXIF, GPS location, device serial & timestamp auditing",
                            "Zero-trace metadata stripper removing surveillance headers",
                            "Merged unified scanner & scraper in a single streamlined tool",
                            "Side-by-side clean vs original telemetry audit preview",
                            "Instant clean export and safe sharing to external apps"
                        ),
                        onLaunch = {
                            onSwitchSubTab(ToolkitSubTab.METADATA)
                            isViewingAppMenu = false
                        }
                    )

                    // 4. Secure Encrypted Notepad App Card
                    ToolkitAppMenuItemCard(
                        title = "Secure Encrypted Notepad",
                        badge = "VAULT SCRATCHPAD • ZERO-KNOWLEDGE RAM",
                        tagline = "Confidential in-memory drafting with instant zeroization and encrypted vault export.",
                        icon = Icons.Default.Description,
                        accentColor = Emerald400,
                        testTag = "toolkit_tab_notepad",
                        features = listOf(
                            "Ephemeral in-memory draft security never written in plain disk",
                            "Master passphrase encryption before exporting payloads",
                            "One-tap secure RAM buffer zeroization and memory scrubbing",
                            "Direct synchronization with encrypted connected vault storage",
                            "Built-in quick send sharing to Signal, Telegram, SMS, or email"
                        ),
                        onLaunch = {
                            onSwitchSubTab(ToolkitSubTab.NOTEPAD)
                            isViewingAppMenu = false
                        }
                    )

                    Spacer(Modifier.height(24.dp))
                }
            } else {
                // ==============================================================
                // ACTIVE TOOL DETAIL VIEW (WITH FEATURES SHOWCASE & INTERACTIVE UI)
                // ==============================================================
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Top Bar: Back to All Apps + Quick Navigation Switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { isViewingAppMenu = true },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back to Apps", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("All Apps Menu", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ToolkitSubTab.entries.forEach { tab ->
                                FilterChip(
                                    selected = state.activeSubTab == tab,
                                    onClick = { onSwitchSubTab(tab) },
                                    label = { Text(tab.title, fontSize = 11.sp) },
                                    modifier = Modifier.testTag("toolkit_tab_${tab.name.lowercase()}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                        selectedLabelColor = MaterialTheme.colorScheme.primary
                                    )
                                )
                            }
                        }
                    }

                    // Scrollable content area for Features Showcase & Tool UI
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Features and Capabilities Showcase Card for Active Tool
                        ToolFeaturesShowcaseCard(tool = state.activeSubTab)

                        // Interactive Tool Content
                        when (state.activeSubTab) {
                            ToolkitSubTab.FILES -> {
                                FileCryptoSection(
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
                            }
                            ToolkitSubTab.SHREDDER -> {
                                ShredderSection(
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
                            }
                            ToolkitSubTab.METADATA -> {
                                UnifiedMetadataSection(
                                    scannerState = state.metadataScanner,
                                    scraperState = state.metadataScraper,
                                    storageLocations = storageLocations,
                                    delegate = metadataToolkit,
                                    onCopySecret = onCopySecret
                                )
                            }
                            ToolkitSubTab.NOTEPAD -> {
                                NotepadScreen(
                                    delegate = notepadDelegate,
                                    onCopySecret = onCopySecret
                                )
                            }
                        }

                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

/**
 * Clean, app-like card used in the Toolkit Apps Listed Down menu.
 */
@Composable
private fun ToolkitAppMenuItemCard(
    title: String,
    badge: String,
    tagline: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    testTag: String,
    features: List<String>,
    onLaunch: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onLaunch)
            .testTag(testTag),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // App Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accentColor.copy(alpha = 0.18f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(24.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Surface(
                        color = accentColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = badge,
                            color = accentColor,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = "Open $title",
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            Text(
                text = tagline,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )

            // Features Checklist / Highlights
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "FEATURES & CAPABILITIES",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    )
                    features.take(4).forEach { feat ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = accentColor, modifier = Modifier.size(12.dp))
                            Text(feat, style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            // Launch Action Button
            Button(
                onClick = onLaunch,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
            ) {
                Icon(Icons.Default.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Launch Tool & Features", fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

/**
 * Prominent Feature Showcase Card displayed at the top of the active tool view.
 */
@Composable
private fun ToolFeaturesShowcaseCard(tool: ToolkitSubTab) {
    val (title, badge, color, summary, featureDetails) = when (tool) {
        ToolkitSubTab.FILES -> Quintuple(
            "File & Folder Encryption Features",
            "AES-256-GCM • ARGON2ID (48 MiB) • 2FA KEYFILE",
            Cyan400,
            "Authenticated symmetric encryption safeguarding whole files, folders, and archives against state-level surveillance and physical theft.",
            listOf(
                "Authenticated AES-256-GCM" to "Provides simultaneous confidentiality and integrity verification. Any unauthorized byte tampering triggers instant decryption failure.",
                "Argon2id Memory-Hard KDF" to "Configured with 48 MiB memory cost and 3 passes to nullify GPU and ASIC parallel password-cracking farms. PBKDF2-SHA512 fallback available.",
                "Hardware 2FA Keyfile Binding" to "Cryptographically salts and keys passwords with external physical files (e.g., from USB drives or security tokens).",
                "EXIF Pre-Scrubbing" to "Strips device, camera, and GPS metadata headers from files prior to encryption to ensure zero forensic trace leakage.",
                "Direct Connected Storage Export" to "Directly writes encrypted payloads (.cvfile) to mounted USB flash drives, phone storage, and secure cloud directories."
            )
        )
        ToolkitSubTab.SHREDDER -> Quintuple(
            "Military File Shredder Features",
            "DOD 5220.22-M • GUTMANN 35-PASS • NIST 800-88",
            Rose500,
            "Cryptographically sanitizes and permanently destroys files and directories beyond the reach of forensic hardware recovery equipment.",
            listOf(
                "DoD 5220.22-M (ECE 7-Pass)" to "National Industrial Security Program Operating Manual standard using alternating patterns, complements, and pseudo-random verification passes.",
                "Peter Gutmann 35-Pass Wipe" to "Original 35-pass algorithm designed to neutralize Magnetic Force Microscopy (MFM) and PRML head recovery on magnetic storage.",
                "Random Filename Scrambling" to "Renames targets with randomized high-entropy alphanumeric strings before unlinking to eliminate directory entry forensic traces.",
                "Real-Time Overwrite Status Logs" to "Animated sector-by-sector overwrite progress indicator with live verification and secure status telemetry.",
                "Mounted Storage Direct Shredding" to "Browse mounted external USB drives and device folders to queue batches of files for instant permanent destruction."
            )
        )
        ToolkitSubTab.METADATA -> Quintuple(
            "Metadata Scanner & Scraper Features",
            "FORENSIC AUDITING • EXIF / GPS / XMP PURGE",
            Color(0xFFFBBF24),
            "Dual-purpose forensic utility to inspect hidden camera, GPS, and device telemetry, and strip tracking headers before sharing.",
            listOf(
                "Comprehensive Telemetry Audit" to "Extracts hidden camera make, lens model, aperture, ISO, exposure, exact timestamp, software, and device identifiers.",
                "GPS Coordinate Detection" to "Pinpoints embedded latitude, longitude, and altitude coordinates that inadvertently reveal physical home or work locations.",
                "Zero-Trace Metadata Sanitization" to "Losslessly decodes and re-encodes images without EXIF, XMP, IPTC, or camera markers, outputting clean privacy-safe photos.",
                "Side-by-Side Verification" to "Unified workspace compares original dirty headers against sanitized images to verify zero remaining metadata leakage.",
                "Safe Share & Export" to "Instantly exports sanitized pictures to device storage or shares clean media directly to communication channels."
            )
        )
        ToolkitSubTab.NOTEPAD -> Quintuple(
            "Secure Encrypted Notepad Features",
            "ZERO-KNOWLEDGE RAM • MILITARY CIPHER EXPORT",
            Emerald400,
            "Confidential in-memory drafting scratchpad with instant RAM zeroization and direct encrypted vault integration.",
            listOf(
                "Ephemeral In-Memory Security" to "Notes live strictly in active encrypted memory without generating temporary unencrypted cache files on device flash storage.",
                "Master Passphrase Encryption" to "Protects notes with user-chosen passphrases and generates standard CV2 authenticated ciphertext payloads.",
                "One-Tap RAM Zeroization" to "Zeroizes character buffers in memory immediately upon request, wiping all remnants from active device memory.",
                "CipherVault Storage Integration" to "Save encrypted notes directly into connected USB drives, cloud folders, or the built-in encrypted message vault.",
                "Quick Send Integrations" to "Directly dispatch encrypted note payloads to Signal, WhatsApp, Telegram, SMS, or email without copy-paste friction."
            )
        )
    }

    var isExpanded by remember { mutableStateOf(true) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isExpanded = !isExpanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = color
                        )
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 9.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = if (isExpanded) "Hide Specs ▲" else "View Specs ▼",
                    style = MaterialTheme.typography.labelSmall,
                    color = color,
                    fontWeight = FontWeight.Bold
                )
            }

            if (isExpanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp
                )

                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        featureDetails.forEach { (name, desc) ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
                                    Text(name, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = color)
                                }
                                Text(
                                    text = desc,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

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
            Text("STREAMING FILE, FOLDER & PHOTO CRYPTO", style = MaterialTheme.typography.labelSmall, color = Emerald400)
            Text(
                "Encrypts files, folders, PDFs, ZIPs, photos, and documents in 64 KB AES-256-GCM chunks with encrypted original filenames and optional automatic metadata scrubbing.",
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
