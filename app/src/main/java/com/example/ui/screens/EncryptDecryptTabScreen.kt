package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.crypto.CipherMode
import com.example.crypto.ExpirationTtl
import com.example.crypto.KdfType
import com.example.ui.CipherSubTab
import com.example.ui.DecryptUiState
import com.example.ui.EncryptUiState

@Composable
fun EncryptDecryptTabScreen(
    cipherSubTab: CipherSubTab,
    onSwitchSubTab: (CipherSubTab) -> Unit,
    encryptState: EncryptUiState,
    decryptState: DecryptUiState,
    onPlaintextChanged: (String) -> Unit,
    onEncryptPassphraseChanged: (String) -> Unit,
    onConfirmPassphraseChanged: (String) -> Unit,
    onToggleConfirmPassphrase: (Boolean) -> Unit,
    onToggleEncryptPassphraseVisibility: () -> Unit,
    onCipherModeSelected: (CipherMode) -> Unit,
    onKdfSelected: (KdfType) -> Unit,
    onExpirationSelected: (ExpirationTtl) -> Unit,
    onKeyHintChanged: (String) -> Unit,
    onEncryptTitleChanged: (String) -> Unit,
    onEncryptTagsChanged: (String) -> Unit,
    onBurnAfterReadingChanged: (Boolean) -> Unit,
    onAttachEncryptKeyfile: (Uri) -> Unit,
    onClearEncryptKeyfile: () -> Unit,
    onCopySecret: (String, String) -> Unit,
    onHideInStego: () -> Unit,
    onShowStatus: (String) -> Unit,
    onPerformEncrypt: () -> Unit,
    onSaveEncryptedToVault: () -> Unit,
    onClearEncrypt: () -> Unit,
    onPayloadInputChanged: (String) -> Unit,
    onDecryptPassphraseChanged: (String) -> Unit,
    onToggleDecryptPassphraseVisibility: () -> Unit,
    onAttachDecryptKeyfile: (Uri) -> Unit,
    onClearDecryptKeyfile: () -> Unit,
    onPerformDecrypt: () -> Unit,
    onClearDecrypt: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize()
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = cipherSubTab == CipherSubTab.ENCRYPT,
                    onClick = { onSwitchSubTab(CipherSubTab.ENCRYPT) },
                    label = { Text("🔒 Encrypt Message") },
                    modifier = Modifier.weight(1f).testTag("cipher_subtab_encrypt")
                )
                FilterChip(
                    selected = cipherSubTab == CipherSubTab.DECRYPT,
                    onClick = { onSwitchSubTab(CipherSubTab.DECRYPT) },
                    label = { Text("🔓 Decrypt Message") },
                    modifier = Modifier.weight(1f).testTag("cipher_subtab_decrypt")
                )
            }
        }

        when (cipherSubTab) {
            CipherSubTab.ENCRYPT -> {
                EncryptScreen(
                    state = encryptState,
                    onPlaintextChanged = onPlaintextChanged,
                    onPassphraseChanged = onEncryptPassphraseChanged,
                    onConfirmPassphraseChanged = onConfirmPassphraseChanged,
                    onToggleConfirmPassphrase = onToggleConfirmPassphrase,
                    onTogglePassphraseVisibility = onToggleEncryptPassphraseVisibility,
                    onCipherModeSelected = onCipherModeSelected,
                    onKdfSelected = onKdfSelected,
                    onExpirationSelected = onExpirationSelected,
                    onKeyHintChanged = onKeyHintChanged,
                    onTitleChanged = onEncryptTitleChanged,
                    onTagsChanged = onEncryptTagsChanged,
                    onBurnAfterReadingChanged = onBurnAfterReadingChanged,
                    onAttachKeyfile = onAttachEncryptKeyfile,
                    onClearKeyfile = onClearEncryptKeyfile,
                    onCopySecret = onCopySecret,
                    onHideInStego = onHideInStego,
                    onShowStatus = onShowStatus,
                    onEncrypt = onPerformEncrypt,
                    onSaveToVault = onSaveEncryptedToVault,
                    onClear = onClearEncrypt,
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            }
            CipherSubTab.DECRYPT -> {
                DecryptScreen(
                    state = decryptState,
                    onPayloadChanged = onPayloadInputChanged,
                    onPassphraseChanged = onDecryptPassphraseChanged,
                    onTogglePassphraseVisibility = onToggleDecryptPassphraseVisibility,
                    onAttachKeyfile = onAttachDecryptKeyfile,
                    onClearKeyfile = onClearDecryptKeyfile,
                    onCopySecret = onCopySecret,
                    onDecrypt = onPerformDecrypt,
                    onClear = onClearDecrypt,
                    modifier = Modifier.fillMaxWidth().weight(1f)
                )
            }
        }
    }
}
