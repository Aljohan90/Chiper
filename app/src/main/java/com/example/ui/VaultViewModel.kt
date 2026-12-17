package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.AsymmetricCrypto
import com.example.crypto.CipherMode
import com.example.crypto.CryptoEngine
import com.example.crypto.CryptoException
import com.example.crypto.ExpirationTtl
import com.example.crypto.FileCryptoEngine
import com.example.crypto.KdfType
import com.example.crypto.PassphraseGenerator
import com.example.crypto.PasswordStrength
import com.example.crypto.SecureFileShredder
import com.example.crypto.SecureMemory
import com.example.crypto.ShamirSecretSharing
import com.example.crypto.ShredBatchResult
import com.example.crypto.ShredFileResult
import com.example.crypto.ShredLogEntry
import com.example.crypto.ShredLogLevel
import com.example.crypto.ShredProgress
import com.example.crypto.ShredStandard
import com.example.crypto.ShredTarget
import com.example.crypto.SteganographyEngine
import com.example.data.ApkExportHelper
import com.example.data.AsymmetricKeyEntity
import com.example.data.SafFileItem
import com.example.data.SafStorageManager
import com.example.data.StorageConnectionStatus
import com.example.data.StorageLocationEntity
import com.example.data.StorageType
import com.example.data.VaultDatabase
import com.example.data.VaultMessageEntity
import com.example.data.VaultRepository
import com.example.security.NfcTokenReadResult
import com.example.security.SecuritySettings
import com.example.security.SecureClipboardHelper
import com.example.security.UnlockOutcome
import com.example.security.VaultSecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class VaultViewModel(application: Application) : AndroidViewModel(application) {
    private val db = VaultDatabase.getInstance(application)
    private val repository = VaultRepository(
        dao = db.vaultDao(),
        storageDao = db.storageLocationDao(),
        asymmetricKeyDao = db.asymmetricKeyDao(),
        noteDao = db.noteDao(),
        totpDao = db.totpDao()
    )
    val securityManager = VaultSecurityManager(application)
    val clipboardHelper = SecureClipboardHelper(application, viewModelScope)

    val clipboardCountdown: StateFlow<Int?> = clipboardHelper.remainingSeconds

    val securitySettings: StateFlow<SecuritySettings> = securityManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SecuritySettings())

    private val _isVaultUnlocked = MutableStateFlow(false)
    val isVaultUnlocked: StateFlow<Boolean> = _isVaultUnlocked.asStateFlow()

    private val _isDecoyMode = MutableStateFlow(false)
    val isDecoyMode: StateFlow<Boolean> = _isDecoyMode.asStateFlow()

    private val _vaultLockError = MutableStateFlow<String?>(null)
    val vaultLockError: StateFlow<String?> = _vaultLockError.asStateFlow()

    // Vault search & filters
    private val _vaultSearchQuery = MutableStateFlow("")
    val vaultSearchQuery: StateFlow<String> = _vaultSearchQuery.asStateFlow()

    private val _vaultFilter = MutableStateFlow(VaultFilter.ALL)
    val vaultFilter: StateFlow<VaultFilter> = _vaultFilter.asStateFlow()

    val savedMessages: StateFlow<List<VaultMessageEntity>> = combine(
        repository.realMessages,
        repository.decoyMessages,
        _isDecoyMode
    ) { real, decoy, isDecoy ->
        if (isDecoy) decoy else real
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredMessages: StateFlow<List<VaultMessageEntity>> = combine(
        savedMessages,
        _vaultSearchQuery,
        _vaultFilter
    ) { list, query, filter ->
        val q = query.trim().lowercase()
        list.filter { item ->
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                (item.keyHint?.lowercase()?.contains(q) == true) ||
                item.tags.lowercase().contains(q)
            val matchesFilter = when (filter) {
                VaultFilter.ALL -> true
                VaultFilter.AES_256 -> !item.cipherMode.contains("SNOWDEN")
                VaultFilter.SNOWDEN -> item.cipherMode.contains("SNOWDEN")
                VaultFilter.ARGON2ID -> CipherMode.detectKdf(item.encryptedPayload) == KdfType.ARGON2ID
                VaultFilter.EXPIRING -> item.expiresAt != null || item.burnAfterReading
            }
            matchesQuery && matchesFilter
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val storageLocations: StateFlow<List<StorageLocationEntity>> = repository.allStorageLocations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _storageStatuses = MutableStateFlow<Map<Long, StorageConnectionStatus>>(emptyMap())
    val storageStatuses: StateFlow<Map<Long, StorageConnectionStatus>> = _storageStatuses.asStateFlow()

    val asymmetricKeys: StateFlow<List<AsymmetricKeyEntity>> = repository.allAsymmetricKeys
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _currentTab = MutableStateFlow(VaultTab.ENCRYPT)
    val currentTab: StateFlow<VaultTab> = _currentTab.asStateFlow()

    private val _cipherSubTab = MutableStateFlow(CipherSubTab.ENCRYPT)
    val cipherSubTab: StateFlow<CipherSubTab> = _cipherSubTab.asStateFlow()

    fun switchCipherSubTab(subTab: CipherSubTab) {
        _cipherSubTab.value = subTab
    }

    private val _encryptState = MutableStateFlow(EncryptUiState())
    val encryptState: StateFlow<EncryptUiState> = _encryptState.asStateFlow()

    private val _decryptState = MutableStateFlow(DecryptUiState())
    val decryptState: StateFlow<DecryptUiState> = _decryptState.asStateFlow()

    private val _keygenState = MutableStateFlow(KeygenUiState())
    val keygenState: StateFlow<KeygenUiState> = _keygenState.asStateFlow()

    private val _toolkitState = MutableStateFlow(ToolkitUiState())
    val toolkitState: StateFlow<ToolkitUiState> = _toolkitState.asStateFlow()

    val metadataToolkit = MetadataToolkitDelegate(
        application = application,
        scope = viewModelScope,
        toolkitState = _toolkitState,
        onStatus = { msg -> _vaultStatusMessage.value = msg }
    )

    val notepadDelegate = NotepadDelegate(
        application = application,
        scope = viewModelScope,
        repository = repository,
        onStatus = { msg -> _vaultStatusMessage.value = msg }
    )

    val advancedToolkit = AdvancedToolkitDelegate(
        application = application,
        scope = viewModelScope,
        repository = repository,
        securityManager = securityManager,
        onStatus = { msg -> _vaultStatusMessage.value = msg }
    )

    private val _isCalculatorSessionUnlocked = MutableStateFlow(false)
    val isCalculatorSessionUnlocked: StateFlow<Boolean> = _isCalculatorSessionUnlocked.asStateFlow()

    // Vault decryption state (modal or side-by-side detail pane)
    private val _vaultSelectedMessage = MutableStateFlow<VaultMessageEntity?>(null)
    val vaultSelectedMessage: StateFlow<VaultMessageEntity?> = _vaultSelectedMessage.asStateFlow()

    private val _vaultDecryptPlaintext = MutableStateFlow<String?>(null)
    val vaultDecryptPlaintext: StateFlow<String?> = _vaultDecryptPlaintext.asStateFlow()

    private val _vaultDecryptError = MutableStateFlow<String?>(null)
    val vaultDecryptError: StateFlow<String?> = _vaultDecryptError.asStateFlow()

    private val _isVaultDecrypting = MutableStateFlow(false)
    val isVaultDecrypting: StateFlow<Boolean> = _isVaultDecrypting.asStateFlow()

    private val _storageBrowserState = MutableStateFlow(StorageBrowserState())
    val storageBrowserState: StateFlow<StorageBrowserState> = _storageBrowserState.asStateFlow()

    private val _vaultStatusMessage = MutableStateFlow<String?>(null)
    val vaultStatusMessage: StateFlow<String?> = _vaultStatusMessage.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            PassphraseGenerator.initialize(application)
            _keygenState.update {
                it.copy(
                    dicewarePassphrase = PassphraseGenerator.generateDiceware(it.dicewareWords),
                    wordlistSize = PassphraseGenerator.getWordlistSize()
                )
            }
        }
        viewModelScope.launch {
            storageLocations.collect { refreshStorageStatuses() }
        }
    }

    fun switchTab(tab: VaultTab) {
        _currentTab.value = tab
        if (tab == VaultTab.VAULT) refreshStorageStatuses()
    }

    fun copySecret(secret: String, label: String = "Copied with auto-clear timer") {
        val ttl = securitySettings.value.clipboardClearSeconds
        clipboardHelper.copySecret(secret, ttl)
        _vaultStatusMessage.value = if (ttl > 0) "$label (${ttl}s)" else "Copied to clipboard"
    }

    fun clearClipboardNow() {
        clipboardHelper.clearNow()
        _vaultStatusMessage.value = "Clipboard wiped."
    }

    fun showStatus(message: String) {
        _vaultStatusMessage.value = message
    }

    fun consumeVaultStatusMessage() {
        _vaultStatusMessage.value = null
    }

    // --- SECURITY / VAULT LOCK / DURESS ---

    fun verifyVaultUnlock(passphrase: String) {
        if (passphrase.isBlank()) {
            _vaultLockError.value = "Enter master passphrase or PIN."
            return
        }
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                val chars = passphrase.toCharArray()
                try {
                    securityManager.verifyUnlock(chars)
                } finally {
                    SecureMemory.zeroizeChars(chars)
                }
            }
            when (outcome) {
                UnlockOutcome.REAL_VAULT -> {
                    _isDecoyMode.value = false
                    _isVaultUnlocked.value = true
                    _vaultLockError.value = null
                }
                UnlockOutcome.DECOY_VAULT -> {
                    if (securitySettings.value.duressWipeRealVault) {
                        withContext(Dispatchers.IO) {
                            repository.clearVaultByType(isDecoy = false)
                        }
                    }
                    _isDecoyMode.value = true
                    _isVaultUnlocked.value = true
                    _vaultLockError.value = null
                }
                UnlockOutcome.INVALID -> {
                    _vaultLockError.value = "Incorrect passphrase or PIN."
                }
            }
        }
    }

    fun onBiometricUnlockSuccess() {
        _isDecoyMode.value = false
        _isVaultUnlocked.value = true
        _vaultLockError.value = null
    }

    fun lockVaultNow(zeroizeActiveFields: Boolean = false) {
        _isVaultUnlocked.value = false
        _isDecoyMode.value = false
        _vaultDecryptPlaintext.value = null
        _vaultSelectedMessage.value = null
        if (zeroizeActiveFields) {
            zeroizeAllData()
        }
    }

    fun unlockCalculatorCover() {
        _isCalculatorSessionUnlocked.value = true
    }

    fun lockCalculatorCover() {
        _isCalculatorSessionUnlocked.value = false
    }

    fun updateCalculatorCoverSettings(
        coverEnabled: Boolean,
        iconCamouflageEnabled: Boolean,
        secretPin: String
    ) {
        viewModelScope.launch {
            securityManager.updateCalculatorCover(coverEnabled, iconCamouflageEnabled, secretPin)
            if (coverEnabled) _isCalculatorSessionUnlocked.value = true
            _vaultStatusMessage.value = if (coverEnabled) {
                "Calculator Cover Mode armed (secret unlock code updated)."
            } else {
                "Calculator Cover Mode disabled."
            }
        }
    }

    fun enrollNfcHardwareToken(tokenResult: NfcTokenReadResult, saltB64: String) {
        viewModelScope.launch {
            securityManager.enrollNfcHardwareKey(tokenResult, saltB64)
            _vaultStatusMessage.value = "Hardware Key paired: ${tokenResult.protocolLabel}"
        }
    }

    fun verifyNfcHardwareUnlock(tokenResult: NfcTokenReadResult) {
        viewModelScope.launch {
            val matched = securityManager.verifyNfcHardwareKey(tokenResult)
            if (matched) {
                _isDecoyMode.value = false
                _isVaultUnlocked.value = true
                _vaultLockError.value = null
                _vaultStatusMessage.value = "Hardware Key verified. Vault unlocked."
            } else {
                _vaultLockError.value = "Unrecognized NFC/FIDO2 key."
            }
        }
    }

    fun clearNfcHardwareToken() {
        viewModelScope.launch {
            securityManager.clearNfcHardwareKey()
            _vaultStatusMessage.value = "Paired NFC/FIDO2 security key removed."
        }
    }

    fun onAppBackgrounded() {
        val s = securitySettings.value
        advancedToolkit.zeroizeActiveMediaSessions()
        if (s.lockOnBackground) {
            notepadDelegate.zeroizeLockedOrClearTempSecretsOnly()
            lockVaultNow(zeroizeActiveFields = false)
            if (s.calculatorCoverEnabled) {
                _isCalculatorSessionUnlocked.value = false
            }
            // Always close open decrypted panels & wipe decrypted plaintexts on background
            _vaultSelectedMessage.value = null
            _vaultDecryptPlaintext.value = null
            _decryptState.update { it.copy(decryptedPlaintext = null, passphrase = "") }
            _encryptState.update { it.copy(passphrase = "", confirmPassphrase = "") }
        }
    }

    fun updatePrivacySettings(
        flagSecure: Boolean,
        lockOnBackground: Boolean,
        autoLockSeconds: Int,
        clipboardClearSeconds: Int
    ) {
        viewModelScope.launch {
            securityManager.updatePrivacyPreferences(
                flagSecure = flagSecure,
                lockOnBackground = lockOnBackground,
                autoLockSeconds = autoLockSeconds,
                clipboardClearSeconds = clipboardClearSeconds
            )
            _vaultStatusMessage.value = "Privacy & lock preferences saved."
        }
    }

    fun exportApkToMountedStorage(location: StorageLocationEntity) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val info = ApkExportHelper.inspectInstalledApk(context)
                SafStorageManager.createFileInTree(
                    context = context,
                    treeUriString = location.treeUri,
                    mimeType = ApkExportHelper.APK_MIME_TYPE,
                    fileName = info.fileName
                ).mapCatching { destUri ->
                    val written = ApkExportHelper.exportApkToUri(context, destUri).getOrThrow()
                    Pair(info.fileName, written)
                }
            }
            res.onSuccess { (name, _) ->
                _vaultStatusMessage.value = "Saved installer '$name' to ${location.label}."
            }.onFailure { err ->
                _vaultStatusMessage.value = err.localizedMessage ?: "Failed to save .apk to ${location.label}."
            }
        }
    }

    fun enableMasterLock(passphrase: String, enableBiometric: Boolean) {
        if (passphrase.length < 4) {
            _vaultStatusMessage.value = "Master passphrase must be at least 4 characters."
            return
        }
        viewModelScope.launch {
            val chars = passphrase.toCharArray()
            try {
                withContext(Dispatchers.Default) {
                    securityManager.configureMasterLock(chars, enableBiometric)
                }
                _isVaultUnlocked.value = true
                _isDecoyMode.value = false
                _vaultStatusMessage.value = "Master Vault lock enabled."
            } finally {
                SecureMemory.zeroizeChars(chars)
            }
        }
    }

    fun disableMasterLock() {
        viewModelScope.launch {
            securityManager.disableMasterLock()
            _isVaultUnlocked.value = true
            _isDecoyMode.value = false
            _vaultStatusMessage.value = "Master Vault lock disabled."
        }
    }

    fun enableDuressPin(pin: String, wipeRealVault: Boolean) {
        if (pin.length < 4) {
            _vaultStatusMessage.value = "Duress PIN must be at least 4 characters."
            return
        }
        viewModelScope.launch {
            val chars = pin.toCharArray()
            try {
                withContext(Dispatchers.Default) {
                    securityManager.configureDuressPin(chars, wipeRealVault)
                }
                seedDecoyVaultIfEmpty()
                _vaultStatusMessage.value = "Duress Decoy PIN configured."
            } finally {
                SecureMemory.zeroizeChars(chars)
            }
        }
    }

    fun clearDuressPin() {
        viewModelScope.launch {
            securityManager.clearDuressPin()
            _isDecoyMode.value = false
            _vaultStatusMessage.value = "Duress PIN cleared."
        }
    }

    private suspend fun seedDecoyVaultIfEmpty() {
        withContext(Dispatchers.IO) {
            val dummyCipher = CryptoEngine.encrypt(
                plaintext = "Wifi guest network: StudioGuest-2026 / pass: welcome42",
                passphrase = "decoy-pass-internal".toCharArray(),
                mode = CipherMode.AES_256_GCM
            )
            val existing = repository.decoyMessages.first()
            if (existing.isEmpty()) {
                repository.saveMessage(
                    title = "Office Wi-Fi Notes",
                    cipherMode = CipherMode.AES_256_GCM.name,
                    encryptedPayload = dummyCipher,
                    keyHint = "guest pass",
                    tags = "work,wifi",
                    isDecoy = true
                )
            }
        }
    }

    // --- ENCRYPT ACTIONS ---

    fun onPlaintextChanged(text: String) {
        _encryptState.update { it.copy(plaintext = text, error = null, saveSuccess = false) }
    }

    fun onEncryptPassphraseChanged(pass: String) {
        val chars = pass.toCharArray()
        val (emoji, hex) = try {
            SecureMemory.computePassphraseFingerprint(chars)
        } finally {
            SecureMemory.zeroizeChars(chars)
        }
        val strength = PasswordStrength.evaluate(pass)
        _encryptState.update {
            it.copy(
                passphrase = pass,
                passwordStrength = strength,
                visualEmojiFingerprint = emoji,
                visualHexFingerprint = hex,
                error = null
            )
        }
    }

    fun onConfirmPassphraseChanged(confirm: String) {
        _encryptState.update { it.copy(confirmPassphrase = confirm, error = null) }
    }

    fun onToggleConfirmPassphrase(enabled: Boolean) {
        _encryptState.update { it.copy(confirmEnabled = enabled, confirmPassphrase = "", error = null) }
    }

    fun toggleEncryptPassphraseVisibility() {
        _encryptState.update { it.copy(isPassphraseVisible = !it.isPassphraseVisible) }
    }

    fun onCipherModeSelected(mode: CipherMode) {
        _encryptState.update { it.copy(mode = mode, error = null) }
    }

    fun onKdfSelected(kdfType: KdfType) {
        _encryptState.update { it.copy(kdfType = kdfType, error = null) }
    }

    fun onExpirationSelected(ttl: ExpirationTtl) {
        _encryptState.update { it.copy(expirationTtl = ttl) }
    }

    fun onKeyHintChanged(hint: String) {
        _encryptState.update { it.copy(keyHint = hint) }
    }

    fun onEncryptTitleChanged(title: String) {
        _encryptState.update { it.copy(title = title) }
    }

    fun onEncryptTagsChanged(tags: String) {
        _encryptState.update { it.copy(tags = tags) }
    }

    fun onBurnAfterReadingChanged(burn: Boolean) {
        _encryptState.update { it.copy(burnAfterReading = burn) }
    }

    fun attachEncryptKeyfile(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val name = FileCryptoEngine.resolveDisplayName(context, uri)
                    val hash = SecureMemory.hashKeyfileUri(context, uri).getOrThrow()
                    Pair(name, hash)
                }
            }.onSuccess { res ->
                _encryptState.update {
                    SecureMemory.zeroize(it.keyfileHash)
                    it.copy(keyfileName = res.first, keyfileHash = res.second, error = null)
                }
            }.onFailure { err ->
                _encryptState.update {
                    it.copy(error = err.localizedMessage ?: "Failed to read keyfile.")
                }
            }
        }
    }

    fun clearEncryptKeyfile() {
        _encryptState.update {
            SecureMemory.zeroize(it.keyfileHash)
            it.copy(keyfileName = null, keyfileHash = null)
        }
    }

    fun applyPassphraseToEncrypt(passphrase: String) {
        onEncryptPassphraseChanged(passphrase)
        _currentTab.value = VaultTab.ENCRYPT
    }

    fun performEncrypt() {
        val state = _encryptState.value
        if (state.plaintext.isBlank()) {
            _encryptState.update { it.copy(error = "Please enter text to encrypt.") }
            return
        }
        if (state.passphrase.isBlank()) {
            _encryptState.update { it.copy(error = "Please enter a password or secret combination.") }
            return
        }
        if (state.confirmEnabled && state.passphrase != state.confirmPassphrase) {
            _encryptState.update { it.copy(error = "Passphrase confirmation does not match.") }
            return
        }

        val expiresAtMs = state.expirationTtl.durationMs?.let { System.currentTimeMillis() + it }
        _encryptState.update { it.copy(isProcessing = true, error = null, saveSuccess = false) }

        viewModelScope.launch {
            try {
                val passChars = state.passphrase.toCharArray()
                val payload = try {
                    withContext(Dispatchers.Default) {
                        CryptoEngine.encrypt(
                            plaintext = state.plaintext,
                            passphrase = passChars,
                            mode = state.mode,
                            kdfType = state.kdfType,
                            keyfileHash = state.keyfileHash,
                            expiresAtMs = expiresAtMs
                        )
                    }
                } finally {
                    SecureMemory.zeroizeChars(passChars)
                }
                _encryptState.update {
                    it.copy(
                        encryptedPayload = payload,
                        lastExpiresAtMs = expiresAtMs,
                        isProcessing = false,
                        error = null
                    )
                }
            } catch (e: Exception) {
                _encryptState.update {
                    it.copy(
                        isProcessing = false,
                        error = e.localizedMessage ?: "Encryption failed."
                    )
                }
            }
        }
    }

    fun saveEncryptedToVault() {
        val state = _encryptState.value
        val payload = state.encryptedPayload ?: return
        viewModelScope.launch {
            repository.saveMessage(
                title = state.title.ifBlank { "Encrypted Item (${state.mode.title})" },
                cipherMode = state.mode.name,
                encryptedPayload = payload,
                keyHint = state.keyHint,
                tags = state.tags,
                expiresAt = state.lastExpiresAtMs,
                isDecoy = _isDecoyMode.value,
                burnAfterReading = state.burnAfterReading
            )
            _encryptState.update { it.copy(saveSuccess = true) }
        }
    }

    fun clearEncrypt() {
        SecureMemory.zeroize(_encryptState.value.keyfileHash)
        _encryptState.value = EncryptUiState()
    }

    // --- DECRYPT ACTIONS ---

    fun onPayloadInputChanged(input: String) {
        val trimmed = input.trim()
        val hasText = trimmed.isNotEmpty()
        _decryptState.update {
            it.copy(
                payloadInput = input,
                detectedMode = if (hasText) CipherMode.detectMode(trimmed) else null,
                detectedKdf = if (hasText) CipherMode.detectKdf(trimmed) else null,
                requiresKeyfile = hasText && CipherMode.requiresKeyfile(trimmed),
                detectedExpiresAtMs = if (hasText) CipherMode.detectExpirationMs(trimmed) else null,
                error = null,
                decryptedPlaintext = null
            )
        }
    }

    fun onDecryptPassphraseChanged(pass: String) {
        _decryptState.update { it.copy(passphrase = pass, error = null) }
    }

    fun toggleDecryptPassphraseVisibility() {
        _decryptState.update { it.copy(isPassphraseVisible = !it.isPassphraseVisible) }
    }

    fun attachDecryptKeyfile(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val name = FileCryptoEngine.resolveDisplayName(context, uri)
                    val hash = SecureMemory.hashKeyfileUri(context, uri).getOrThrow()
                    Pair(name, hash)
                }
            }.onSuccess { res ->
                _decryptState.update {
                    SecureMemory.zeroize(it.keyfileHash)
                    it.copy(keyfileName = res.first, keyfileHash = res.second, error = null)
                }
            }.onFailure { err ->
                _decryptState.update { it.copy(error = err.localizedMessage ?: "Failed to read keyfile.") }
            }
        }
    }

    fun clearDecryptKeyfile() {
        _decryptState.update {
            SecureMemory.zeroize(it.keyfileHash)
            it.copy(keyfileName = null, keyfileHash = null)
        }
    }

    fun performDecrypt() {
        val state = _decryptState.value
        if (state.payloadInput.isBlank()) {
            _decryptState.update { it.copy(error = "Please paste or enter encrypted ciphertext.") }
            return
        }
        if (state.passphrase.isBlank()) {
            _decryptState.update { it.copy(error = "Please enter the password or secret combination.") }
            return
        }

        _decryptState.update { it.copy(isProcessing = true, error = null) }

        viewModelScope.launch {
            try {
                val passChars = state.passphrase.toCharArray()
                val res = try {
                    withContext(Dispatchers.Default) {
                        CryptoEngine.decryptDetailed(
                            payload = state.payloadInput,
                            passphrase = passChars,
                            keyfileHash = state.keyfileHash
                        )
                    }
                } finally {
                    SecureMemory.zeroizeChars(passChars)
                }
                _decryptState.update {
                    it.copy(
                        decryptedPlaintext = res.plaintext,
                        detectedMode = res.mode,
                        detectedKdf = res.kdfType,
                        detectedExpiresAtMs = res.expiresAtMs,
                        isProcessing = false,
                        error = null
                    )
                }
            } catch (e: CryptoException) {
                _decryptState.update {
                    it.copy(
                        isProcessing = false,
                        error = e.message ?: "Authentication failed: invalid password or corrupted data."
                    )
                }
            } catch (_: Exception) {
                _decryptState.update {
                    it.copy(
                        isProcessing = false,
                        error = "Decryption failed: ensure payload is intact and password is correct."
                    )
                }
            }
        }
    }

    fun clearDecrypt() {
        SecureMemory.zeroize(_decryptState.value.keyfileHash)
        _decryptState.value = DecryptUiState()
    }

    fun loadPayloadIntoDecrypt(payload: String) {
        onPayloadInputChanged(payload)
        onPlaintextChanged(payload)
        _cipherSubTab.value = CipherSubTab.DECRYPT
        _currentTab.value = VaultTab.ENCRYPT
    }

    // --- SHARE-SHEET / FILE VIEW INTENT HANDLER ---

    fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action ?: return
        val context = getApplication<Application>()

        if (action == com.example.widget.QuickCryptoWidgetProvider.ACTION_ENCRYPT) {
            _currentTab.value = VaultTab.ENCRYPT
            _cipherSubTab.value = CipherSubTab.ENCRYPT
            return
        }
        if (action == com.example.widget.QuickCryptoWidgetProvider.ACTION_DECRYPT) {
            _currentTab.value = VaultTab.ENCRYPT
            _cipherSubTab.value = CipherSubTab.DECRYPT
            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            val clipText = clipboard?.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
            if (!clipText.isNullOrBlank() && (clipText.startsWith("CV2:") || clipText.contains("CIPHERVAULT"))) {
                _decryptState.update { it.copy(payloadInput = clipText) }
                _vaultStatusMessage.value = "Clipboard ciphertext loaded for decryption."
            }
            return
        }

        if (action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim() ?: return
            routeIncomingTextOrFile(sharedText)
        } else if (action == Intent.ACTION_VIEW) {
            val dataUri = intent.data ?: return
            val name = FileCryptoEngine.resolveDisplayName(context, dataUri)
            if (name.lowercase().endsWith(".cvfile")) {
                _toolkitState.update {
                    it.copy(
                        activeSubTab = ToolkitSubTab.FILES,
                        fileCrypto = it.fileCrypto.copy(
                            selectedSourceUri = dataUri,
                            selectedSourceName = name,
                            isEncryptingMode = false
                        )
                    )
                }
                _currentTab.value = VaultTab.TOOLKIT
                _vaultStatusMessage.value = "Loaded $name for file decryption."
            } else {
                viewModelScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        SafStorageManager.readFileText(context, dataUri)
                    }
                    res.onSuccess { content ->
                        val imported = SafStorageManager.parseCvaultBackup(content)
                        if (imported.isNotEmpty()) {
                            withContext(Dispatchers.IO) {
                                imported.forEach { item ->
                                    repository.saveMessage(
                                        title = item.title,
                                        cipherMode = item.cipherMode,
                                        encryptedPayload = item.encryptedPayload,
                                        keyHint = item.keyHint,
                                        tags = item.tags,
                                        expiresAt = item.expiresAt,
                                        burnAfterReading = item.burnAfterReading,
                                        isDecoy = _isDecoyMode.value
                                    )
                                }
                            }
                            _currentTab.value = VaultTab.VAULT
                            _vaultStatusMessage.value = "Imported ${imported.size} item(s) from $name"
                        } else {
                            routeIncomingTextOrFile(content.trim())
                        }
                    }.onFailure { err ->
                        _vaultStatusMessage.value = err.localizedMessage ?: "Unable to read shared file."
                    }
                }
            }
        }
    }

    private fun routeIncomingTextOrFile(text: String) {
        val looksEncrypted = text.startsWith("CV1:") ||
            text.startsWith("CV2:") ||
            text.contains("BEGIN PRIVACY VAULT SECURE PAYLOAD")
        if (looksEncrypted) {
            loadPayloadIntoDecrypt(text)
            _vaultStatusMessage.value = "Detected encrypted payload in Decrypt."
        } else {
            onPlaintextChanged(text)
            _currentTab.value = VaultTab.ENCRYPT
            _vaultStatusMessage.value = "Loaded shared text into Encrypt."
        }
    }

    // --- VAULT SEARCH, FILTER, DECRYPT, STORAGE ACTIONS ---

    fun onVaultSearchChanged(query: String) {
        _vaultSearchQuery.value = query
    }

    fun onVaultFilterSelected(filter: VaultFilter) {
        _vaultFilter.value = filter
    }

    fun selectVaultMessage(message: VaultMessageEntity?) {
        _vaultSelectedMessage.value = message
        _vaultDecryptPlaintext.value = null
        _vaultDecryptError.value = null
    }

    fun decryptVaultMessage(passphrase: String, keyfileHash: ByteArray? = null) {
        val message = _vaultSelectedMessage.value ?: return
        if (passphrase.isBlank()) {
            _vaultDecryptError.value = "Enter passphrase to unlock message."
            return
        }
        _isVaultDecrypting.value = true
        _vaultDecryptError.value = null

        viewModelScope.launch {
            try {
                val chars = passphrase.toCharArray()
                val result = try {
                    withContext(Dispatchers.Default) {
                        CryptoEngine.decryptDetailed(message.encryptedPayload, chars, keyfileHash)
                    }
                } finally {
                    SecureMemory.zeroizeChars(chars)
                }
                _vaultDecryptPlaintext.value = result.plaintext
                _isVaultDecrypting.value = false

                if (message.burnAfterReading) {
                    withContext(Dispatchers.IO) { repository.deleteMessage(message.id) }
                    _vaultStatusMessage.value = "Burn-after-reading record deleted from disk."
                }
            } catch (e: CryptoException) {
                _isVaultDecrypting.value = false
                _vaultDecryptError.value = e.message
            } catch (_: Exception) {
                _isVaultDecrypting.value = false
                _vaultDecryptError.value = "Incorrect password or corrupted vault item."
            }
        }
    }

    fun deleteVaultMessage(id: Long) {
        viewModelScope.launch {
            repository.deleteMessage(id)
            if (_vaultSelectedMessage.value?.id == id) {
                selectVaultMessage(null)
            }
        }
    }

    fun clearEntireVault() {
        viewModelScope.launch {
            repository.clearVaultByType(_isDecoyMode.value)
            selectVaultMessage(null)
        }
    }

    fun refreshStorageStatuses() {
        val context = getApplication<Application>()
        val locs = storageLocations.value
        if (locs.isEmpty()) return
        viewModelScope.launch {
            val map = withContext(Dispatchers.IO) {
                locs.associate { loc ->
                    val type = StorageType.fromName(loc.storageType)
                    loc.id to SafStorageManager.checkConnectionStatus(context, loc.treeUri, type)
                }
            }
            _storageStatuses.value = map
        }
    }

    fun addStorageLocation(treeUri: Uri, storageType: StorageType, customLabel: String) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                SafStorageManager.takePersistablePermissions(context, treeUri)
                val (defaultLabel, displayPath) = SafStorageManager.parseDisplayInfo(treeUri, storageType)
                repository.addStorageLocation(
                    label = customLabel.trim().ifBlank { defaultLabel },
                    storageType = storageType,
                    treeUri = treeUri.toString(),
                    displayPath = displayPath
                )
            }
            refreshStorageStatuses()
            _vaultStatusMessage.value = "Added ${storageType.displayName} to Vault."
        }
    }

    fun reconnectStorageLocation(existing: StorageLocationEntity, newTreeUri: Uri) {
        val context = getApplication<Application>()
        val type = StorageType.fromName(existing.storageType)
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                SafStorageManager.releasePersistablePermissions(context, existing.treeUri)
                SafStorageManager.takePersistablePermissions(context, newTreeUri)
                val (_, path) = SafStorageManager.parseDisplayInfo(newTreeUri, type)
                repository.removeStorageLocation(existing.id)
                repository.addStorageLocation(existing.label, type, newTreeUri.toString(), path)
            }
            refreshStorageStatuses()
            _vaultStatusMessage.value = "Reconnected ${existing.label}."
        }
    }

    fun removeStorageLocation(location: StorageLocationEntity) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                SafStorageManager.releasePersistablePermissions(context, location.treeUri)
                repository.removeStorageLocation(location.id)
            }
            if (_storageBrowserState.value.location?.id == location.id) {
                _storageBrowserState.value = StorageBrowserState()
            }
            _vaultStatusMessage.value = "Disconnected ${location.label}."
        }
    }

    fun exportVaultToLocation(location: StorageLocationEntity) {
        val context = getApplication<Application>()
        val messages = savedMessages.value
        if (messages.isEmpty()) {
            _vaultStatusMessage.value = "Vault has no encrypted messages to export yet."
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SafStorageManager.exportEncryptedVault(context, location.treeUri, messages)
            }
            _vaultStatusMessage.value = result.fold(
                onSuccess = { fileName -> "Exported ${messages.size} encrypted item(s) to $fileName" },
                onFailure = { err -> err.localizedMessage ?: "Export failed." }
            )
        }
    }

    fun openStorageBrowser(location: StorageLocationEntity) {
        val context = getApplication<Application>()
        _storageBrowserState.value = StorageBrowserState(location = location, isLoading = true)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                SafStorageManager.listEncryptedFiles(context, location.treeUri)
            }
            result.fold(
                onSuccess = { files ->
                    _storageBrowserState.update { it.copy(files = files, isLoading = false, error = null) }
                },
                onFailure = { err ->
                    _storageBrowserState.update {
                        it.copy(isLoading = false, error = err.localizedMessage ?: "Unable to read folder.")
                    }
                }
            )
        }
    }

    fun closeStorageBrowser() {
        _storageBrowserState.value = StorageBrowserState()
    }

    fun openSafFile(file: SafFileItem) {
        val context = getApplication<Application>()
        if (file.displayName.lowercase().endsWith(".cvfile")) {
            closeStorageBrowser()
            _toolkitState.update {
                it.copy(
                    activeSubTab = ToolkitSubTab.FILES,
                    fileCrypto = it.fileCrypto.copy(
                        selectedSourceUri = file.uri,
                        selectedSourceName = file.displayName,
                        isEncryptingMode = false
                    )
                )
            }
            _currentTab.value = VaultTab.TOOLKIT
            _vaultStatusMessage.value = "Loaded ${file.displayName} into File Decryption."
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { SafStorageManager.readFileText(context, file.uri) }
            result.fold(
                onSuccess = { content ->
                    val importedItems = SafStorageManager.parseCvaultBackup(content)
                    if (importedItems.isNotEmpty()) {
                        withContext(Dispatchers.IO) {
                            importedItems.forEach { item ->
                                repository.saveMessage(
                                    title = item.title,
                                    cipherMode = item.cipherMode,
                                    encryptedPayload = item.encryptedPayload,
                                    keyHint = item.keyHint,
                                    tags = item.tags,
                                    expiresAt = item.expiresAt,
                                    burnAfterReading = item.burnAfterReading,
                                    isDecoy = _isDecoyMode.value
                                )
                            }
                        }
                        closeStorageBrowser()
                        _vaultStatusMessage.value = "Imported ${importedItems.size} item(s) from ${file.displayName}."
                    } else {
                        closeStorageBrowser()
                        loadPayloadIntoDecrypt(content.trim())
                        _vaultStatusMessage.value = "Loaded ${file.displayName} into Decrypt."
                    }
                },
                onFailure = { err ->
                    _storageBrowserState.update { it.copy(error = err.localizedMessage ?: "Could not read file.") }
                }
            )
        }
    }

    // --- TOOLKIT: SUB-TAB & FILE CRYPTO ---

    fun switchToolkitSubTab(subTab: ToolkitSubTab) {
        _toolkitState.update { it.copy(activeSubTab = subTab) }
    }

    fun setFileCryptoMode(isEncrypting: Boolean) {
        _toolkitState.update {
            it.copy(
                fileCrypto = it.fileCrypto.copy(
                    isEncryptingMode = isEncrypting,
                    resultMessage = null,
                    error = null
                )
            )
        }
    }

    fun onToggleFileScrubBeforeEncrypt(enabled: Boolean) {
        _toolkitState.update {
            it.copy(fileCrypto = it.fileCrypto.copy(scrubMetadataBeforeEncrypt = enabled))
        }
    }

    fun clearFileCrypto() {
        _toolkitState.update { st ->
            SecureMemory.zeroize(st.fileCrypto.keyfileHash)
            st.copy(fileCrypto = FileCryptoUiState(isEncryptingMode = st.fileCrypto.isEncryptingMode))
        }
    }

    fun selectFileForCrypto(uri: Uri, isEncrypting: Boolean) {
        val context = getApplication<Application>()
        val name = FileCryptoEngine.resolveDisplayName(context, uri)
        _toolkitState.update {
            it.copy(
                fileCrypto = it.fileCrypto.copy(
                    selectedSourceUri = uri,
                    selectedSourceName = name,
                    isEncryptingMode = isEncrypting,
                    resultMessage = null,
                    error = null
                )
            )
        }
    }

    fun onFileCryptoPassphraseChanged(pass: String) {
        _toolkitState.update { it.copy(fileCrypto = it.fileCrypto.copy(passphrase = pass, error = null)) }
    }

    fun onFileCryptoKdfChanged(kdfType: KdfType) {
        _toolkitState.update { it.copy(fileCrypto = it.fileCrypto.copy(kdfType = kdfType)) }
    }

    fun attachFileCryptoKeyfile(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val name = FileCryptoEngine.resolveDisplayName(context, uri)
                    val hash = SecureMemory.hashKeyfileUri(context, uri).getOrThrow()
                    Pair(name, hash)
                }
            }.onSuccess { (name, hash) ->
                _toolkitState.update { st ->
                    SecureMemory.zeroize(st.fileCrypto.keyfileHash)
                    st.copy(fileCrypto = st.fileCrypto.copy(keyfileName = name, keyfileHash = hash, error = null))
                }
            }.onFailure { err ->
                _toolkitState.update { st ->
                    st.copy(fileCrypto = st.fileCrypto.copy(error = err.localizedMessage ?: "Failed to read 2FA keyfile."))
                }
            }
        }
    }

    fun clearFileCryptoKeyfile() {
        _toolkitState.update { st ->
            SecureMemory.zeroize(st.fileCrypto.keyfileHash)
            st.copy(fileCrypto = st.fileCrypto.copy(keyfileName = null, keyfileHash = null))
        }
    }

    fun executeFileCryptoToUri(destUri: Uri) {
        val fc = _toolkitState.value.fileCrypto
        val srcUri = fc.selectedSourceUri ?: return
        if (fc.passphrase.isBlank()) {
            _toolkitState.update { it.copy(fileCrypto = it.fileCrypto.copy(error = "Enter a passphrase first.")) }
            return
        }
        val context = getApplication<Application>()
        _toolkitState.update { it.copy(fileCrypto = it.fileCrypto.copy(isProcessing = true, error = null, resultMessage = null)) }

        viewModelScope.launch {
            val chars = fc.passphrase.toCharArray()
            try {
                if (fc.isEncryptingMode) {
                    val res = withContext(Dispatchers.IO) {
                        FileCryptoEngine.encryptUri(
                            context = context,
                            sourceUri = srcUri,
                            destUri = destUri,
                            passphrase = chars,
                            kdfType = fc.kdfType,
                            keyfileHash = fc.keyfileHash,
                            scrubMetadataBeforeEncrypt = fc.scrubMetadataBeforeEncrypt
                        )
                    }
                    res.fold(
                        onSuccess = { orig ->
                            _toolkitState.update {
                                it.copy(fileCrypto = it.fileCrypto.copy(isProcessing = false, resultMessage = "Encrypted '$orig' with ${fc.kdfType.displayName} + AES-256-GCM."))
                            }
                        },
                        onFailure = { e ->
                            _toolkitState.update {
                                it.copy(fileCrypto = it.fileCrypto.copy(isProcessing = false, error = e.localizedMessage ?: "File encryption failed."))
                            }
                        }
                    )
                } else {
                    val res = withContext(Dispatchers.IO) {
                        FileCryptoEngine.decryptUri(context, srcUri, destUri, chars, fc.keyfileHash)
                    }
                    res.fold(
                        onSuccess = { info ->
                            _toolkitState.update {
                                it.copy(fileCrypto = it.fileCrypto.copy(isProcessing = false, resultMessage = "Restored '${info.originalFileName}' (${info.totalBytesWritten} bytes)."))
                            }
                        },
                        onFailure = { e ->
                            _toolkitState.update {
                                it.copy(fileCrypto = it.fileCrypto.copy(isProcessing = false, error = e.localizedMessage ?: "File decryption failed."))
                            }
                        }
                    )
                }
            } finally {
                SecureMemory.zeroizeChars(chars)
            }
        }
    }

    fun encryptFileToMountedStorage(location: StorageLocationEntity) {
        val fc = _toolkitState.value.fileCrypto
        val srcName = fc.selectedSourceName ?: "secret"
        val context = getApplication<Application>()
        viewModelScope.launch {
            val created = withContext(Dispatchers.IO) {
                SafStorageManager.createFileInTree(
                    context = context,
                    treeUriString = location.treeUri,
                    mimeType = "application/octet-stream",
                    fileName = "$srcName.cvfile"
                )
            }
            created.onSuccess { destUri ->
                executeFileCryptoToUri(destUri)
            }.onFailure { err ->
                _toolkitState.update {
                    it.copy(fileCrypto = it.fileCrypto.copy(error = err.localizedMessage ?: "Cannot write to ${location.label}."))
                }
            }
        }
    }

    // --- TOOLKIT: MILITARY-GRADE SECURE FILE SHREDDER ---

    fun addShredTargets(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            val inspected = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri -> SecureFileShredder.inspectUri(context, uri).getOrNull() }
            }
            if (inspected.isEmpty()) {
                _toolkitState.update {
                    it.copy(shredder = it.shredder.copy(error = "Could not inspect selected files."))
                }
                return@launch
            }
            _toolkitState.update { st ->
                val existing = st.shredder.targets.associateBy { it.uri }.toMutableMap()
                inspected.forEach { existing[it.uri] = it }
                st.copy(
                    shredder = st.shredder.copy(
                        targets = existing.values.toList(),
                        error = null,
                        statusLogs = emptyList(),
                        lastBatchResult = null
                    )
                )
            }
        }
    }

    fun removeShredTarget(uri: Uri) {
        _toolkitState.update { st ->
            st.copy(
                shredder = st.shredder.copy(
                    targets = st.shredder.targets.filterNot { it.uri == uri },
                    error = null
                )
            )
        }
    }

    fun clearShredQueue() {
        _toolkitState.update { st ->
            if (st.shredder.isShredding) st else st.copy(
                shredder = st.shredder.copy(targets = emptyList(), statusLogs = emptyList(), lastBatchResult = null, error = null)
            )
        }
    }

    fun setShredStandard(standard: ShredStandard) {
        _toolkitState.update { st ->
            if (st.shredder.isShredding) st else st.copy(shredder = st.shredder.copy(standard = standard, error = null))
        }
    }

    fun setShredScrambleName(enabled: Boolean) {
        _toolkitState.update { st ->
            if (st.shredder.isShredding) st else st.copy(shredder = st.shredder.copy(scrambleFileName = enabled))
        }
    }

    fun setShredVerifyFinalPass(enabled: Boolean) {
        _toolkitState.update { st ->
            if (st.shredder.isShredding) st else st.copy(shredder = st.shredder.copy(verifyFinalPass = enabled))
        }
    }

    fun loadMountedFilesForShredder(location: StorageLocationEntity) {
        val context = getApplication<Application>()
        _toolkitState.update {
            it.copy(
                shredder = it.shredder.copy(
                    mountedLocation = location,
                    isLoadingMountedFiles = true,
                    mountedFiles = emptyList(),
                    error = null
                )
            )
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                SafStorageManager.listAllFiles(context, location.treeUri)
            }
            res.fold(
                onSuccess = { files ->
                    _toolkitState.update {
                        it.copy(
                            shredder = it.shredder.copy(
                                mountedFiles = files,
                                isLoadingMountedFiles = false,
                                error = if (files.isEmpty()) "No files found inside ${location.label}." else null
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _toolkitState.update {
                        it.copy(
                            shredder = it.shredder.copy(
                                isLoadingMountedFiles = false,
                                error = err.localizedMessage ?: "Unable to browse ${location.label}."
                            )
                        )
                    }
                }
            )
        }
    }

    fun closeShredderMountedBrowser() {
        _toolkitState.update {
            it.copy(shredder = it.shredder.copy(mountedLocation = null, mountedFiles = emptyList(), isLoadingMountedFiles = false))
        }
    }

    fun addMountedFileToShredder(item: SafFileItem) {
        val target = ShredTarget(uri = item.uri, displayName = item.displayName, sizeBytes = item.sizeBytes)
        _toolkitState.update { st ->
            val updated = (st.shredder.targets.filterNot { it.uri == item.uri }) + target
            st.copy(
                shredder = st.shredder.copy(
                    targets = updated,
                    lastBatchResult = null,
                    error = null
                )
            )
        }
    }

    fun executeShredQueue() {
        val current = _toolkitState.value.shredder
        if (current.isShredding || current.targets.isEmpty()) return
        val targets = current.targets.toList()
        val standard = current.standard
        val scramble = current.scrambleFileName
        val verify = current.verifyFinalPass
        val context = getApplication<Application>()

        _toolkitState.update {
            it.copy(
                shredder = it.shredder.copy(
                    isShredding = true,
                    lastBatchResult = null,
                    error = null,
                    statusLogs = listOf(
                        SecureFileShredder.createLogEntry(
                            "Initialized ${standard.title} for ${targets.size} queued file(s)",
                            ShredLogLevel.INFO
                        )
                    ),
                    progress = ShredProgress(
                        currentFileIndex = 1,
                        totalFiles = targets.size,
                        currentFileName = targets.first().displayName,
                        currentPass = 1,
                        totalPasses = standard.passes,
                        passLabel = "Initializing sector overwrite...",
                        fraction = 0f
                    )
                )
            )
        }

        fun appendShredLog(entry: ShredLogEntry) {
            _toolkitState.update { st ->
                st.copy(
                    shredder = st.shredder.copy(
                        statusLogs = (st.shredder.statusLogs + entry).takeLast(120)
                    )
                )
            }
        }

        viewModelScope.launch {
            val fileResults = mutableListOf<ShredFileResult>()
            val survivingTargets = mutableListOf<ShredTarget>()
            var lastErr: String? = null

            withContext(Dispatchers.IO) {
                val totalSteps = (targets.size * standard.passes).coerceAtLeast(1)
                targets.forEachIndexed { fileIdx, target ->
                    val res = SecureFileShredder.shredUri(
                        context = context,
                        target = target,
                        standard = standard,
                        scrambleFileName = scramble,
                        verifyFinalPass = verify,
                        onStatusLog = { entry -> appendShredLog(entry) }
                    ) { pass, totalPasses, passLabel ->
                        val completedSteps = (fileIdx * totalPasses) + pass
                        val fraction = completedSteps.toFloat() / totalSteps.toFloat()
                        _toolkitState.update {
                            it.copy(
                                shredder = it.shredder.copy(
                                    progress = ShredProgress(
                                        currentFileIndex = fileIdx + 1,
                                        totalFiles = targets.size,
                                        currentFileName = target.displayName,
                                        currentPass = pass,
                                        totalPasses = totalPasses,
                                        passLabel = passLabel,
                                        fraction = fraction.coerceIn(0f, 1f)
                                    )
                                )
                            )
                        }
                    }

                    res.onSuccess { r ->
                        fileResults.add(r)
                        if (!r.deleted) {
                            survivingTargets.add(target)
                        }
                    }.onFailure { err ->
                        val errMsg = err.localizedMessage ?: "Failed to shred ${target.displayName}."
                        lastErr = errMsg
                        appendShredLog(SecureFileShredder.createLogEntry("Error on ${target.displayName}: $errMsg", ShredLogLevel.WARNING))
                        survivingTargets.add(target)
                    }
                }
            }

            val totalBytes = fileResults.sumOf { it.sizeBytes }
            val allDeleted = fileResults.size == targets.size && fileResults.all { it.deleted }
            val batch = if (fileResults.isNotEmpty()) {
                ShredBatchResult(
                    standard = standard,
                    results = fileResults,
                    totalBytesShredded = totalBytes,
                    allDeleted = allDeleted
                )
            } else null

            val completionLog = if (allDeleted) {
                SecureFileShredder.createLogEntry(
                    "Sanitization complete: ${fileResults.size} file(s) permanently destroyed",
                    ShredLogLevel.SUCCESS
                )
            } else {
                SecureFileShredder.createLogEntry(
                    "Batch finished: ${fileResults.count { it.deleted }}/${targets.size} file(s) unlinked",
                    ShredLogLevel.WARNING
                )
            }

            _toolkitState.update { st ->
                val remainingMounted = st.shredder.mountedFiles.filterNot { mf ->
                    fileResults.any { fr -> fr.deleted && fr.originalName == mf.displayName }
                }
                st.copy(
                    shredder = st.shredder.copy(
                        targets = survivingTargets,
                        mountedFiles = remainingMounted,
                        isShredding = false,
                        progress = null,
                        statusLogs = (st.shredder.statusLogs + completionLog).takeLast(120),
                        lastBatchResult = batch,
                        error = lastErr
                    )
                )
            }

            if (fileResults.isNotEmpty()) {
                val deletedCount = fileResults.count { it.deleted }
                _vaultStatusMessage.value = "Shredded $deletedCount/${targets.size} file(s) with ${standard.shortLabel}."
            }
        }
    }

    // --- TOOLKIT: STEGANOGRAPHY ---

    fun selectStegoCarrier(uri: Uri) {
        val context = getApplication<Application>()
        _toolkitState.update {
            it.copy(stego = it.stego.copy(isProcessing = true, error = null, statusMessage = null))
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val name = FileCryptoEngine.resolveDisplayName(context, uri)
                    val bmp = SteganographyEngine.loadMutableBitmap(context, uri, allowDownscale = true).getOrThrow()
                    try {
                        val cap = SteganographyEngine.maxCapacityBytes(bmp)
                        Pair(name, cap)
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            res.fold(
                onSuccess = { (name, cap) ->
                    _toolkitState.update {
                        it.copy(
                            stego = it.stego.copy(
                                carrierUri = uri,
                                carrierName = name,
                                carrierCapacityBytes = cap,
                                encodedPreview = null,
                                extractedPayload = null,
                                isProcessing = false,
                                error = null,
                                statusMessage = "Carrier loaded (~$cap bytes V2 scatter capacity)."
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _toolkitState.update {
                        it.copy(
                            stego = it.stego.copy(
                                carrierUri = null,
                                carrierName = null,
                                carrierCapacityBytes = 0,
                                encodedPreview = null,
                                extractedPayload = null,
                                isProcessing = false,
                                error = err.localizedMessage ?: "Unable to decode selected image."
                            )
                        )
                    }
                }
            )
        }
    }

    fun onStegoPayloadInputChanged(text: String) {
        _toolkitState.update { it.copy(stego = it.stego.copy(hiddenPayloadInput = text, error = null)) }
    }

    fun onStegoPassphraseChanged(pass: String) {
        _toolkitState.update { it.copy(stego = it.stego.copy(stegoPassphrase = pass, error = null)) }
    }

    fun clearStego() {
        _toolkitState.update { st ->
            st.copy(stego = StegoUiState())
        }
    }

    fun useLastEncryptedInStego() {
        val last = _encryptState.value.encryptedPayload
        if (last.isNullOrBlank()) {
            _vaultStatusMessage.value = "Encrypt a message in the Encrypt tab first."
            return
        }
        _toolkitState.update {
            it.copy(
                stego = it.stego.copy(hiddenPayloadInput = last, error = null, statusMessage = "Loaded encrypted payload from Encrypt tab.")
            )
        }
        _currentTab.value = VaultTab.STEGO
    }

    fun encodeStegoPreview() {
        val stego = _toolkitState.value.stego
        val uri = stego.carrierUri ?: return
        if (stego.hiddenPayloadInput.isBlank()) {
            _toolkitState.update { it.copy(stego = it.stego.copy(error = "Enter or paste an encrypted payload to embed.")) }
            return
        }
        val context = getApplication<Application>()
        _toolkitState.update { it.copy(stego = it.stego.copy(isProcessing = true, error = null, statusMessage = null)) }
        viewModelScope.launch {
            val passChars = stego.stegoPassphrase.takeIf { it.isNotEmpty() }?.toCharArray()
            val res = try {
                withContext(Dispatchers.Default) {
                    runCatching {
                        val carrier = SteganographyEngine.loadMutableBitmap(context, uri, allowDownscale = true).getOrThrow()
                        try {
                            SteganographyEngine.encodePayload(carrier, stego.hiddenPayloadInput, passChars).getOrThrow()
                        } finally {
                            carrier.recycle()
                        }
                    }
                }
            } finally {
                if (passChars != null) SecureMemory.zeroizeChars(passChars)
            }
            res.fold(
                onSuccess = { outBmp ->
                    val protection = if (stego.stegoPassphrase.isNotEmpty()) {
                        "Argon2id + AES-256-GCM scattered across pixels"
                    } else {
                        "AES-256-GCM whitened scatter (no extra carrier password)"
                    }
                    _toolkitState.update {
                        it.copy(
                            stego = it.stego.copy(
                                encodedPreview = outBmp,
                                isProcessing = false,
                                statusMessage = "Embedded ($protection). Save lossless PNG to export."
                            )
                        )
                    }
                },
                onFailure = { e ->
                    _toolkitState.update {
                        it.copy(stego = it.stego.copy(isProcessing = false, error = e.localizedMessage ?: "Steganography encoding failed."))
                    }
                }
            )
        }
    }

    fun saveStegoPngToUri(destUri: Uri) {
        val bmp = _toolkitState.value.stego.encodedPreview ?: return
        val context = getApplication<Application>()
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        SteganographyEngine.writePngToStream(bmp, out)
                    } ?: error("Cannot open output PNG stream.")
                }
            }
            res.onSuccess {
                _vaultStatusMessage.value = "Lossless stego PNG saved."
            }.onFailure { err ->
                _toolkitState.update { it.copy(stego = it.stego.copy(error = err.localizedMessage ?: "Failed to save PNG.")) }
            }
        }
    }

    fun saveStegoPngToMountedStorage(location: StorageLocationEntity) {
        val bmp = _toolkitState.value.stego.encodedPreview ?: return
        val context = getApplication<Application>()
        val baseName = _toolkitState.value.stego.carrierName?.substringBeforeLast('.')?.ifBlank { "covert_image" } ?: "covert_image"
        val fileName = "${baseName}_stego_${System.currentTimeMillis()}.png"
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                SafStorageManager.createFileInTree(
                    context = context,
                    treeUriString = location.treeUri,
                    mimeType = "image/png",
                    fileName = fileName
                ).mapCatching { destUri ->
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        SteganographyEngine.writePngToStream(bmp, out)
                    } ?: error("Cannot write PNG to ${location.label}.")
                    fileName
                }
            }
            res.onSuccess { savedName ->
                _vaultStatusMessage.value = "Saved lossless stego PNG '$savedName' to ${location.label}."
            }.onFailure { err ->
                _toolkitState.update { it.copy(stego = it.stego.copy(error = err.localizedMessage ?: "Cannot save to ${location.label}.")) }
            }
        }
    }

    fun extractStegoFromCarrier() {
        val stego = _toolkitState.value.stego
        val uri = stego.carrierUri ?: return
        val context = getApplication<Application>()
        _toolkitState.update { it.copy(stego = it.stego.copy(isProcessing = true, error = null, extractedPayload = null, statusMessage = null)) }
        viewModelScope.launch {
            val passChars = stego.stegoPassphrase.takeIf { it.isNotEmpty() }?.toCharArray()
            val res = try {
                withContext(Dispatchers.Default) {
                    runCatching {
                        val bmp = SteganographyEngine.loadMutableBitmap(context, uri).getOrThrow()
                        try {
                            SteganographyEngine.decodePayload(bmp, passChars).getOrThrow()
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
            } finally {
                if (passChars != null) SecureMemory.zeroizeChars(passChars)
            }
            res.fold(
                onSuccess = { extracted ->
                    _toolkitState.update {
                        it.copy(
                            stego = it.stego.copy(
                                extractedPayload = extracted,
                                isProcessing = false,
                                statusMessage = "Authenticated & extracted hidden payload!"
                            )
                        )
                    }
                },
                onFailure = { e ->
                    _toolkitState.update {
                        it.copy(stego = it.stego.copy(isProcessing = false, error = e.localizedMessage ?: "Extraction failed."))
                    }
                }
            )
        }
    }

    // --- TOOLKIT: ASYMMETRIC X25519 ---

    fun onNewAsymmetricKeyNameChanged(name: String) {
        _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(newKeyName = name, error = null)) }
    }

    fun generateOwnX25519KeyPair(label: String) {
        val cleanName = label.trim().ifBlank { "My X25519 Identity" }
        viewModelScope.launch {
            val identity = withContext(Dispatchers.Default) { AsymmetricCrypto.generateKeyPair() }
            val entity = AsymmetricKeyEntity(
                name = cleanName,
                publicKeyArmored = identity.publicKeyArmored,
                privateKeyBase64 = identity.privateKeyBase64,
                isOwnIdentity = true,
                fingerprint = identity.fingerprint
            )
            val id = withContext(Dispatchers.IO) { repository.saveAsymmetricKey(entity) }
            _toolkitState.update {
                it.copy(
                    asymmetric = it.asymmetric.copy(
                        newKeyName = "",
                        selectedOwnKeyId = id,
                        selectedRecipientKeyId = it.asymmetric.selectedRecipientKeyId ?: id,
                        error = null
                    )
                )
            }
            _vaultStatusMessage.value = "Generated X25519 keypair '$cleanName'."
        }
    }

    fun generateOwnHybridPqcKeyPair(name: String) {
        val cleanName = name.trim().ifBlank { "My PQC+X25519 Key" }
        viewModelScope.launch {
            val identity = withContext(Dispatchers.Default) {
                AsymmetricCrypto.generateHybridPqcKeyPair()
            }
            val entity = AsymmetricKeyEntity(
                name = cleanName,
                publicKeyArmored = identity.publicKeyArmored,
                privateKeyBase64 = identity.privateKeyBase64,
                isOwnIdentity = true,
                fingerprint = identity.fingerprint
            )
            val id = withContext(Dispatchers.IO) { repository.saveAsymmetricKey(entity) }
            _toolkitState.update {
                it.copy(
                    asymmetric = it.asymmetric.copy(
                        newKeyName = "",
                        selectedOwnKeyId = id,
                        selectedRecipientKeyId = it.asymmetric.selectedRecipientKeyId ?: id,
                        error = null
                    )
                )
            }
            _vaultStatusMessage.value = "Generated Post-Quantum X25519+ML-KEM-768 keypair '$cleanName'."
        }
    }

    fun importContactPublicKey(name: String, armoredPublicKey: String) {
        val cleanName = name.trim().ifBlank { "Contact Key" }
        viewModelScope.launch {
            val normalized = AsymmetricCrypto.normalizePublicKeyArmor(armoredPublicKey)
            val fp = AsymmetricCrypto.computeFingerprintFromArmor(armoredPublicKey)
            if (normalized.isFailure || fp.isFailure) {
                _toolkitState.update {
                    it.copy(asymmetric = it.asymmetric.copy(error = normalized.exceptionOrNull()?.localizedMessage ?: "Invalid public key."))
                }
                return@launch
            }
            val entity = AsymmetricKeyEntity(
                name = cleanName,
                publicKeyArmored = normalized.getOrThrow(),
                privateKeyBase64 = null,
                isOwnIdentity = false,
                fingerprint = fp.getOrThrow()
            )
            val id = withContext(Dispatchers.IO) { repository.saveAsymmetricKey(entity) }
            _toolkitState.update {
                it.copy(asymmetric = it.asymmetric.copy(selectedRecipientKeyId = id, error = null))
            }
            _vaultStatusMessage.value = "Imported contact X25519 public key '$cleanName'."
        }
    }

    fun deleteAsymmetricKey(id: Long) {
        viewModelScope.launch {
            repository.deleteAsymmetricKey(id)
            _toolkitState.update { st ->
                st.copy(
                    asymmetric = st.asymmetric.copy(
                        selectedRecipientKeyId = st.asymmetric.selectedRecipientKeyId.takeIf { it != id },
                        selectedOwnKeyId = st.asymmetric.selectedOwnKeyId.takeIf { it != id }
                    )
                )
            }
        }
    }

    fun selectAsymmetricRecipient(id: Long) {
        _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(selectedRecipientKeyId = id, error = null)) }
    }

    fun selectAsymmetricOwnKey(id: Long) {
        _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(selectedOwnKeyId = id, error = null)) }
    }

    fun onAsymmetricPlaintextChanged(text: String) {
        _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(plaintextInput = text, error = null)) }
    }

    fun onAsymmetricDecryptInputChanged(text: String) {
        _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(decryptInput = text, error = null)) }
    }

    fun performAsymmetricEncrypt() {
        val st = _toolkitState.value.asymmetric
        val recipient = asymmetricKeys.value.firstOrNull { it.id == st.selectedRecipientKeyId }
        if (recipient == null) {
            _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(error = "Select a recipient X25519 public key.")) }
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                AsymmetricCrypto.encryptForRecipient(st.plaintextInput, recipient.publicKeyArmored)
            }
            res.fold(
                onSuccess = { cipher ->
                    _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(ciphertextOutput = cipher, error = null)) }
                },
                onFailure = { e ->
                    _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(error = e.localizedMessage)) }
                }
            )
        }
    }

    fun performAsymmetricDecrypt() {
        val st = _toolkitState.value.asymmetric
        val ownKey = asymmetricKeys.value.firstOrNull { it.id == st.selectedOwnKeyId && it.isOwnIdentity && !it.privateKeyBase64.isNullOrBlank() }
        if (ownKey == null) {
            _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(error = "Select one of your X25519 private keypairs.")) }
            return
        }
        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                AsymmetricCrypto.decryptWithPrivateKey(
                    armoredMessage = st.decryptInput,
                    privateKeyBase64 = ownKey.privateKeyBase64!!,
                    ownPublicKeyArmored = ownKey.publicKeyArmored
                )
            }
            res.fold(
                onSuccess = { plain ->
                    _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(decryptedOutput = plain, error = null)) }
                },
                onFailure = { e ->
                    _toolkitState.update { it.copy(asymmetric = it.asymmetric.copy(error = e.localizedMessage)) }
                }
            )
        }
    }

    // --- TOOLKIT: SHAMIR SECRET SHARING ---

    fun onShamirSecretChanged(secret: String) {
        _toolkitState.update { it.copy(shamir = it.shamir.copy(secretInput = secret, error = null)) }
    }

    fun onShamirParamsChanged(totalN: Int, thresholdK: Int) {
        val clampedN = totalN.coerceIn(2, 10)
        val clampedK = thresholdK.coerceIn(2, clampedN)
        _toolkitState.update {
            it.copy(shamir = it.shamir.copy(totalShares = clampedN, threshold = clampedK, error = null))
        }
    }

    fun splitShamirSecret() {
        val st = _toolkitState.value.shamir
        val res = ShamirSecretSharing.splitSecret(st.secretInput, st.totalShares, st.threshold)
        res.fold(
            onSuccess = { shares ->
                _toolkitState.update { it.copy(shamir = it.shamir.copy(generatedShares = shares, error = null)) }
            },
            onFailure = { e ->
                _toolkitState.update { it.copy(shamir = it.shamir.copy(error = e.localizedMessage)) }
            }
        )
    }

    fun updateShamirCombineInput(index: Int, value: String) {
        _toolkitState.update { st ->
            val list = st.shamir.combineInputs.toMutableList()
            if (index in list.indices) list[index] = value
            st.copy(shamir = st.shamir.copy(combineInputs = list, error = null))
        }
    }

    fun addShamirCombineSlot() {
        _toolkitState.update { st ->
            if (st.shamir.combineInputs.size >= 10) return@update st
            st.copy(shamir = st.shamir.copy(combineInputs = st.shamir.combineInputs + ""))
        }
    }

    fun combineShamirShares() {
        val res = ShamirSecretSharing.combineShares(_toolkitState.value.shamir.combineInputs)
        res.fold(
            onSuccess = { reconstructed ->
                _toolkitState.update {
                    it.copy(shamir = it.shamir.copy(reconstructedSecret = reconstructed, error = null))
                }
            },
            onFailure = { e ->
                _toolkitState.update {
                    it.copy(shamir = it.shamir.copy(error = e.localizedMessage, reconstructedSecret = null))
                }
            }
        )
    }

    fun saveShareToMountedStorage(location: StorageLocationEntity, shareIndex: Int, shareText: String) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                SafStorageManager.createFileInTree(
                    context = context,
                    treeUriString = location.treeUri,
                    mimeType = "text/plain",
                    fileName = "ciphervault_share_${shareIndex + 1}.txt"
                ).mapCatching { uri ->
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(shareText.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("Cannot write share.")
                }
            }
            res.onSuccess {
                _vaultStatusMessage.value = "Saved Share #${shareIndex + 1} to ${location.label}."
            }.onFailure { err ->
                _vaultStatusMessage.value = err.localizedMessage ?: "Failed to save share."
            }
        }
    }

    // --- KEY GENERATOR ACTIONS ---

    fun regenerateDiceware() {
        val words = _keygenState.value.dicewareWords
        _keygenState.update {
            it.copy(
                dicewarePassphrase = PassphraseGenerator.generateDiceware(words),
                wordlistSize = PassphraseGenerator.getWordlistSize()
            )
        }
    }

    fun onDicewareWordsChanged(count: Int) {
        _keygenState.update {
            it.copy(
                dicewareWords = count,
                dicewarePassphrase = PassphraseGenerator.generateDiceware(count),
                wordlistSize = PassphraseGenerator.getWordlistSize()
            )
        }
    }

    fun regenerateComplexKey() {
        val length = _keygenState.value.complexLength
        val symbols = _keygenState.value.includeSymbols
        _keygenState.update {
            it.copy(complexKey = PassphraseGenerator.generateComplexKey(length, symbols))
        }
    }

    fun onComplexLengthChanged(length: Int) {
        val symbols = _keygenState.value.includeSymbols
        _keygenState.update {
            it.copy(
                complexLength = length,
                complexKey = PassphraseGenerator.generateComplexKey(length, symbols)
            )
        }
    }

    fun onIncludeSymbolsToggled(include: Boolean) {
        val length = _keygenState.value.complexLength
        _keygenState.update {
            it.copy(
                includeSymbols = include,
                complexKey = PassphraseGenerator.generateComplexKey(length, include)
            )
        }
    }

    // --- ZEROIZE (EMERGENCY BURN) ---
    fun zeroizeAllData() {
        SecureMemory.zeroize(_encryptState.value.keyfileHash)
        SecureMemory.zeroize(_decryptState.value.keyfileHash)
        SecureMemory.zeroize(_toolkitState.value.fileCrypto.keyfileHash)
        _encryptState.value = EncryptUiState()
        _decryptState.value = DecryptUiState()
        _vaultSelectedMessage.value = null
        _vaultDecryptPlaintext.value = null
        _vaultDecryptError.value = null
        _storageBrowserState.value = StorageBrowserState()
        metadataToolkit.clearScanner()
        metadataToolkit.clearScraper()
        notepadDelegate.zeroizeOpenEditor()
        advancedToolkit.zeroizeActiveMediaSessions()
        _toolkitState.value = ToolkitUiState(activeSubTab = _toolkitState.value.activeSubTab)
        clipboardHelper.clearNow()
    }
}
