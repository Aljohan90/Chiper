package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.example.data.StorageLocationEntity
import com.example.security.NfcHardwareKeyManager
import com.example.security.NfcTokenReadResult
import com.example.security.SecuritySettings
import com.example.security.VaultSecurityManager
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Rose500
import kotlinx.coroutines.launch

@Composable
fun VaultLockOverlay(
    isBiometricEnabled: Boolean,
    isNfcKeyEnabled: Boolean = false,
    nfcPairingSaltB64: String = "",
    errorMessage: String?,
    securityManager: VaultSecurityManager,
    onUnlockWithPassphrase: (String) -> Unit,
    onBiometricSuccess: () -> Unit,
    onNfcTokenDetected: (NfcTokenReadResult) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricAvailable = remember(securityManager) { securityManager.isBiometricAvailable() }
    val nfcSupported = remember(context) { NfcHardwareKeyManager.isNfcSupported(context) }
    var passphrase by remember { mutableStateOf("") }
    var showPass by remember { mutableStateOf(false) }
    var showNfcDialog by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f)),
            modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Emerald400.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = "Vault Locked",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Enter your Master Vault Passphrase or verify with hardware biometrics / NFC token.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                OutlinedTextField(
                    value = passphrase,
                    onValueChange = {
                        passphrase = it
                        localError = null
                    },
                    label = { Text("Master Passphrase or PIN") },
                    visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                imageVector = if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle visibility"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("vault_master_unlock_input"),
                    shape = RoundedCornerShape(12.dp)
                )

                val displayError = localError ?: errorMessage
                if (!displayError.isNullOrBlank()) {
                    Text(
                        text = displayError,
                        style = MaterialTheme.typography.bodySmall,
                        color = Rose500,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = { onUnlockWithPassphrase(passphrase) },
                    enabled = passphrase.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vault_master_unlock_submit")
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock Vault", fontWeight = FontWeight.Bold)
                }

                if (isBiometricEnabled && biometricAvailable && activity != null) {
                    OutlinedButton(
                        onClick = {
                            securityManager.launchBiometricUnlock(
                                activity = activity,
                                onSuccess = onBiometricSuccess,
                                onError = { msg -> localError = msg }
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vault_biometric_unlock_button")
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, tint = Cyan400, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock with Biometrics", color = Cyan400, fontWeight = FontWeight.Bold)
                    }
                }

                if (isNfcKeyEnabled && nfcSupported && activity != null) {
                    OutlinedButton(
                        onClick = { showNfcDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("vault_nfc_unlock_button")
                    ) {
                        Icon(Icons.Default.Nfc, contentDescription = null, tint = Emerald400, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Unlock with FIDO2 / NFC Key", color = Emerald400, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showNfcDialog) {
        NfcHardwareKeyDialog(
            title = "Tap Security Key",
            subtitle = "Hold your paired YubiKey, FIDO2, or NFC hardware key against the back of your device.",
            pairingSaltB64 = nfcPairingSaltB64,
            onTokenDetected = { result ->
                showNfcDialog = false
                onNfcTokenDetected(result)
            },
            onDismiss = { showNfcDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecuritySettingsDialog(
    settings: SecuritySettings,
    biometricAvailable: Boolean,
    securityManager: VaultSecurityManager? = null,
    isBenchmarkingArgon2: Boolean = false,
    storageLocations: List<StorageLocationEntity> = emptyList(),
    onUpdatePrivacy: (Boolean, Boolean, Int, Int) -> Unit,
    onEnableMasterLock: (String, Boolean) -> Unit,
    onDisableMasterLock: () -> Unit,
    onEnableDuressPin: (String, Boolean) -> Unit,
    onClearDuressPin: () -> Unit,
    onUpdateCalculatorCover: (Boolean, Boolean, String) -> Unit = { _, _, _ -> },
    onEnrollNfcKey: (NfcTokenReadResult, String) -> Unit = { _, _ -> },
    onClearNfcKey: () -> Unit = {},
    onRunArgon2Benchmark: () -> Unit = {},
    onExportApkToMountedStorage: (StorageLocationEntity) -> Unit = {},
    onCopySecret: (String, String) -> Unit = { _, _ -> },
    onShowStatus: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nfcSupported = remember(context) { NfcHardwareKeyManager.isNfcSupported(context) }

    var flagSecure by remember(settings) { mutableStateOf(settings.flagSecureEnabled) }
    var lockOnBg by remember(settings) { mutableStateOf(settings.lockOnBackground) }
    var autoLockSec by remember(settings) { mutableIntStateOf(settings.autoLockSeconds) }
    var clipClearSec by remember(settings) { mutableIntStateOf(settings.clipboardClearSeconds) }

    var newMasterPass by remember { mutableStateOf("") }
    var useBiometrics by remember(settings) { mutableStateOf(settings.isBiometricEnabled || biometricAvailable) }
    var newDuressPin by remember { mutableStateOf("") }
    var wipeOnDuress by remember(settings) { mutableStateOf(settings.duressWipeRealVault) }

    var calcCoverEnabled by remember(settings) { mutableStateOf(settings.calculatorCoverEnabled) }
    var calcIconEnabled by remember(settings) { mutableStateOf(settings.calculatorIconEnabled) }
    var calcPin by remember(settings) { mutableStateOf(settings.calculatorSecretPin) }

    var nfcEnrollSalt by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, tint = Emerald400)
                Spacer(Modifier.width(8.dp))
                Text("Security & Privacy", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingToggleRow(
                    title = "Screenshot & Recents Shield",
                    subtitle = "Enable FLAG_SECURE to block screenshots, screen recording, and task-switcher previews.",
                    checked = flagSecure,
                    onCheckedChange = { flagSecure = it },
                    tag = "toggle_flag_secure"
                )

                SettingToggleRow(
                    title = "Lock & Clear on Background",
                    subtitle = "Automatically lock Vault and clear decrypted views when switching apps.",
                    checked = lockOnBg,
                    onCheckedChange = { lockOnBg = it },
                    tag = "toggle_lock_background"
                )

                Text("Inactivity Auto-Lock", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to "Off", 30 to "30s", 60 to "1m", 180 to "3m").forEach { (sec, label) ->
                        FilterChip(
                            selected = autoLockSec == sec,
                            onClick = { autoLockSec = sec },
                            label = { Text(label) }
                        )
                    }
                }

                Text("Auto-Expiring Clipboard TTL", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(30 to "30s", 45 to "45s", 60 to "60s", 0 to "Off").forEach { (sec, label) ->
                        FilterChip(
                            selected = clipClearSec == sec,
                            onClick = { clipClearSec = sec },
                            label = { Text(label) }
                        )
                    }
                }

                Button(
                    onClick = { onUpdatePrivacy(flagSecure, lockOnBg, autoLockSec, clipClearSec) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().testTag("save_privacy_settings_button")
                ) {
                    Text("Apply Shield Preferences", fontWeight = FontWeight.Bold)
                }

                HorizontalDivider()

                // Calculator Cover & Camouflaged Launcher Icon
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Calculate, contentDescription = null, tint = Cyan400, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Camouflage & Calculator Cover", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Cyan400)
                }
                SettingToggleRow(
                    title = "Require Calculator Cover at Launch",
                    subtitle = "Disguises app startup as a working calculator until you enter secret digits + '='.",
                    checked = calcCoverEnabled,
                    onCheckedChange = { calcCoverEnabled = it },
                    tag = "toggle_calculator_cover"
                )
                SettingToggleRow(
                    title = "Camouflaged Calculator Launcher Icon",
                    subtitle = "Enables alternate Calculator shortcut icon on Android launcher.",
                    checked = calcIconEnabled,
                    onCheckedChange = { calcIconEnabled = it },
                    tag = "toggle_calculator_icon"
                )
                OutlinedTextField(
                    value = calcPin,
                    onValueChange = { calcPin = it.filter { ch -> ch.isDigit() }.take(10) },
                    label = { Text("Secret Numeric Code (e.g. 1337)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("calculator_secret_pin_input")
                )
                OutlinedButton(
                    onClick = { onUpdateCalculatorCover(calcCoverEnabled, calcIconEnabled, calcPin) },
                    modifier = Modifier.fillMaxWidth().testTag("save_calculator_cover_button")
                ) {
                    Text("Save Camouflage Settings")
                }

                HorizontalDivider()

                // Hardware FIDO2 / NFC Key Pairing
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Nfc, contentDescription = null, tint = Emerald400, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (settings.nfcKeyEnabled) "Hardware NFC / FIDO2 Key (PAIRED)" else "Hardware NFC / FIDO2 Key Unlock",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (settings.nfcKeyEnabled) Emerald400 else MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = if (settings.nfcKeyEnabled) {
                        "Paired: ${settings.nfcKeyFingerprint}"
                    } else if (nfcSupported) {
                        "Tap an external YubiKey or FIDO2 NFC tag to bind it as a Vault unlock token."
                    } else {
                        "NFC hardware adapter is not present on this device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            if (securityManager != null) {
                                scope.launch {
                                    nfcEnrollSalt = securityManager.createPendingNfcSalt()
                                }
                            } else {
                                onShowStatus("NFC enrollment context unavailable.")
                            }
                        },
                        enabled = nfcSupported,
                        modifier = Modifier.weight(1f).testTag("pair_nfc_key_button")
                    ) {
                        Text(if (settings.nfcKeyEnabled) "Re-pair NFC Key" else "Pair NFC / FIDO2")
                    }
                    if (settings.nfcKeyEnabled) {
                        OutlinedButton(
                            onClick = onClearNfcKey,
                            modifier = Modifier.weight(0.7f).testTag("clear_nfc_key_button")
                        ) {
                            Text("Unpair", color = Rose500)
                        }
                    }
                }

                HorizontalDivider()

                // Adaptive Argon2id Calibration
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Speed, contentDescription = null, tint = Cyan400, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Adaptive Argon2id Calibration", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = "Active Profile: ${settings.argon2ProfileName} (${settings.argon2MemoryKb / 1024} MiB, ${settings.argon2Iterations}x)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
                OutlinedButton(
                    onClick = onRunArgon2Benchmark,
                    enabled = !isBenchmarkingArgon2,
                    modifier = Modifier.fillMaxWidth().testTag("settings_calibrate_argon2_button")
                ) {
                    if (isBenchmarkingArgon2) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Calibrating...")
                    } else {
                        Text("Benchmark & Optimize Argon2id (~0.5–1.0s)")
                    }
                }

                HorizontalDivider()

                Text(
                    text = if (settings.isVaultLockEnabled) "Master Vault Lock (ACTIVE)" else "Master Vault & Biometric Lock",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (settings.isVaultLockEnabled) Emerald400 else MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = newMasterPass,
                    onValueChange = { newMasterPass = it },
                    label = { Text(if (settings.isVaultLockEnabled) "Update Master Passphrase" else "Set Master Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_master_pass_input")
                )

                if (biometricAvailable) {
                    SettingToggleRow(
                        title = "Biometric Unlock (Keystore)",
                        subtitle = "Allow fingerprint or face unlock alongside Master Passphrase.",
                        checked = useBiometrics,
                        onCheckedChange = { useBiometrics = it },
                        tag = "toggle_biometric_lock"
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onEnableMasterLock(newMasterPass, useBiometrics && biometricAvailable)
                            newMasterPass = ""
                        },
                        enabled = newMasterPass.length >= 4,
                        modifier = Modifier.weight(1f).testTag("enable_master_lock_button")
                    ) {
                        Text(if (settings.isVaultLockEnabled) "Update" else "Enable Lock")
                    }
                    if (settings.isVaultLockEnabled) {
                        OutlinedButton(
                            onClick = onDisableMasterLock,
                            modifier = Modifier.weight(1f).testTag("disable_master_lock_button")
                        ) {
                            Text("Disable", color = Rose500)
                        }
                    }
                }

                HorizontalDivider()

                Text(
                    text = if (settings.hasDuressPin) "Duress / Decoy Vault PIN (CONFIGURED)" else "Duress / Decoy Vault PIN",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (settings.hasDuressPin) Amber400 else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Entering this alternate PIN opens a plausible decoy vault instead of real secrets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )

                OutlinedTextField(
                    value = newDuressPin,
                    onValueChange = { newDuressPin = it },
                    label = { Text("Duress PIN (min 4 chars)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("settings_duress_pin_input")
                )

                SettingToggleRow(
                    title = "Panic Wipe Real Vault on Duress",
                    subtitle = "Silently erase real vault records if the Duress PIN is entered.",
                    checked = wipeOnDuress,
                    onCheckedChange = { wipeOnDuress = it },
                    tag = "toggle_duress_wipe"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            onEnableDuressPin(newDuressPin, wipeOnDuress)
                            newDuressPin = ""
                        },
                        enabled = newDuressPin.length >= 4,
                        colors = ButtonDefaults.buttonColors(containerColor = Amber400, contentColor = Color.Black),
                        modifier = Modifier.weight(1f).testTag("enable_duress_pin_button")
                    ) {
                        Text(if (settings.hasDuressPin) "Update PIN" else "Set Duress PIN")
                    }
                    if (settings.hasDuressPin) {
                        OutlinedButton(
                            onClick = onClearDuressPin,
                            modifier = Modifier.weight(1f).testTag("clear_duress_pin_button")
                        ) {
                            Text("Clear", color = Rose500)
                        }
                    }
                }

                HorizontalDivider()

                HomeScreenWidgetSection(
                    onShowStatus = onShowStatus
                )

                HorizontalDivider()

                ApkDownloadSection(
                    storageLocations = storageLocations,
                    onExportToMountedStorage = onExportApkToMountedStorage,
                    onCopyChecksum = onCopySecret,
                    onShowStatus = onShowStatus
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )

    nfcEnrollSalt?.let { saltB64 ->
        NfcHardwareKeyDialog(
            title = "Pair FIDO2 / NFC Key",
            subtitle = "Hold your YubiKey or FIDO2 / NFC token against the NFC antenna now.",
            pairingSaltB64 = saltB64,
            onTokenDetected = { token ->
                nfcEnrollSalt = null
                onEnrollNfcKey(token, saltB64)
            },
            onDismiss = { nfcEnrollSalt = null }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Emerald400,
                checkedTrackColor = Emerald400.copy(alpha = 0.3f)
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}
