package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import com.example.crypto.Argon2Benchmark
import com.example.crypto.Argon2CalibrationReport
import com.example.crypto.BreachCheckResult
import com.example.crypto.CipherMode
import com.example.crypto.CryptoEngine
import com.example.crypto.CustodyManifest
import com.example.crypto.DeadManSwitchEngine
import com.example.crypto.DiscoveredP2pPeer
import com.example.crypto.Ed25519SignerEngine
import com.example.crypto.Ed25519SigningIdentity
import com.example.crypto.EncryptedVoiceMemo
import com.example.crypto.FileCryptoEngine
import com.example.crypto.KdfType
import com.example.crypto.OfflineBreachChecker
import com.example.crypto.P2pReceivedPacket
import com.example.crypto.P2pTransferEngine
import com.example.crypto.SecretCameraEngine
import com.example.crypto.SecretPhotoItem
import com.example.crypto.SecureMemory
import com.example.crypto.SignatureVerificationReport
import com.example.crypto.TotpEngine
import com.example.crypto.VoiceMemoEngine
import com.example.data.SafStorageManager
import com.example.data.StorageLocationEntity
import com.example.data.TotpAccountEntity
import com.example.data.VaultRepository
import com.example.security.NotepadCryptoHelper
import com.example.security.VaultSecurityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

data class DecryptedTotpView(
    val entity: TotpAccountEntity,
    val secretBase32: String
)

data class Ed25519UiState(
    val identity: Ed25519SigningIdentity? = null,
    val signFileUri: Uri? = null,
    val signFileName: String? = null,
    val signNote: String = "",
    val lastManifest: CustodyManifest? = null,
    val verifyFileUri: Uri? = null,
    val verifyFileName: String? = null,
    val verifyManifestInput: String = "",
    val verificationReport: SignatureVerificationReport? = null,
    val isBusy: Boolean = false,
    val error: String? = null
)

data class SecretMediaUiState(
    val photos: List<SecretPhotoItem> = emptyList(),
    val decryptedPhotoPreview: Bitmap? = null,
    val previewTitle: String? = null,
    val voiceMemos: List<EncryptedVoiceMemo> = emptyList(),
    val isRecordingAudio: Boolean = false,
    val playingMemoPath: String? = null,
    val mediaPassphrase: String = "",
    val error: String? = null
)

data class P2pUiState(
    val deviceAlias: String = "CipherNode",
    val listeningPort: Int? = null,
    val peers: List<DiscoveredP2pPeer> = emptyList(),
    val targetHost: String = "",
    val targetPort: String = "",
    val packetLabel: String = "CipherPayload",
    val packetPayload: String = "",
    val receivedPackets: List<P2pReceivedPacket> = emptyList(),
    val statusLine: String = "Offline P2P idle.",
    val isSending: Boolean = false
)

class AdvancedToolkitDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: VaultRepository,
    private val securityManager: VaultSecurityManager,
    private val onStatus: (String) -> Unit
) {
    private val p2pEngine = P2pTransferEngine(application)
    private var activeAudioSession: VoiceMemoEngine.ActiveRecordingSession? = null
    private var audioPlayStopFlag: AtomicBoolean? = null

    val totpAccounts: StateFlow<List<DecryptedTotpView>> = repository.allTotpAccounts
        .map { list ->
            list.map { acc ->
                val secret = runCatching {
                    NotepadCryptoHelper.decryptText(application, acc.encryptedSecretBase32)
                }.getOrDefault("")
                DecryptedTotpView(acc, secret)
            }
        }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _ed25519State = MutableStateFlow(Ed25519UiState())
    val ed25519State: StateFlow<Ed25519UiState> = _ed25519State.asStateFlow()

    private val _mediaState = MutableStateFlow(SecretMediaUiState())
    val mediaState: StateFlow<SecretMediaUiState> = _mediaState.asStateFlow()

    private val _p2pState = MutableStateFlow(P2pUiState())
    val p2pState: StateFlow<P2pUiState> = _p2pState.asStateFlow()

    private val _benchmarkReport = MutableStateFlow<Argon2CalibrationReport?>(null)
    val benchmarkReport: StateFlow<Argon2CalibrationReport?> = _benchmarkReport.asStateFlow()

    private val _isBenchmarking = MutableStateFlow(false)
    val isBenchmarking: StateFlow<Boolean> = _isBenchmarking.asStateFlow()

    private val _breachResult = MutableStateFlow<BreachCheckResult?>(null)
    val breachResult: StateFlow<BreachCheckResult?> = _breachResult.asStateFlow()

    init {
        refreshSecretMediaLists()
        scope.launch(Dispatchers.IO) {
            OfflineBreachChecker.initialize(application)
        }
    }

    // --- OFFLINE BREACH CHECKER ---

    fun checkOfflineBreach(password: String) {
        _breachResult.value = OfflineBreachChecker.checkString(password, application)
    }

    // --- ADAPTIVE ARGON2ID BENCHMARK ---

    fun runArgon2Calibration() {
        if (_isBenchmarking.value) return
        _isBenchmarking.value = true
        scope.launch {
            val report = withContext(Dispatchers.Default) {
                Argon2Benchmark.runCalibration()
            }
            securityManager.saveArgon2Profile(report.recommendedProfile)
            _benchmarkReport.value = report
            _isBenchmarking.value = false
            onStatus("Argon2id calibrated: ${report.recommendedProfile.name}")
        }
    }

    // --- 2FA TOTP / HOTP AUTHENTICATOR ---

    fun addTotpManual(
        issuer: String,
        accountName: String,
        secretBase32: String,
        digits: Int = 6,
        periodSeconds: Int = 30,
        algorithm: String = "SHA1",
        isHotp: Boolean = false
    ) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val normSecret = TotpEngine.normalizeBase32(secretBase32)
                    val encryptedSecret = NotepadCryptoHelper.encryptText(application, normSecret)
                    repository.upsertTotpAccount(
                        TotpAccountEntity(
                            issuer = issuer.trim().ifBlank { "Service" },
                            accountName = accountName.trim().ifBlank { "Account" },
                            encryptedSecretBase32 = encryptedSecret,
                            algorithm = algorithm,
                            digits = digits.coerceIn(6, 8),
                            periodSeconds = periodSeconds.coerceIn(10, 120),
                            isHotp = isHotp,
                            counter = 0L
                        )
                    )
                }
            }
            res.onSuccess { onStatus("2FA Authenticator token added.") }
                .onFailure { onStatus("Invalid 2FA secret: ${it.message}") }
        }
    }

    fun addTotpFromQrUri(otpUri: String) {
        scope.launch {
            val parsed = TotpEngine.parseOtpAuthUri(otpUri)
            parsed.onSuccess { p ->
                val encryptedSecret = withContext(Dispatchers.IO) {
                    NotepadCryptoHelper.encryptText(application, p.secretBase32)
                }
                repository.upsertTotpAccount(
                    TotpAccountEntity(
                        issuer = p.issuer,
                        accountName = p.accountName,
                        encryptedSecretBase32 = encryptedSecret,
                        algorithm = p.algorithm,
                        digits = p.digits,
                        periodSeconds = p.periodSeconds,
                        isHotp = p.isHotp,
                        counter = p.initialCounter
                    )
                )
                onStatus("Scanned 2FA account: ${p.issuer} (${p.accountName})")
            }.onFailure { err ->
                onStatus("QR is not a valid otpauth:// token (${err.message})")
            }
        }
    }

    fun advanceHotpCounter(account: TotpAccountEntity) {
        scope.launch(Dispatchers.IO) {
            repository.updateHotpCounter(account.id, account.counter + 1)
        }
    }

    fun deleteTotpAccount(id: Long) {
        scope.launch(Dispatchers.IO) {
            repository.deleteTotpAccount(id)
        }
        onStatus("2FA account removed.")
    }

    fun exportTotpBackup(passphrase: String, onPayloadReady: (String) -> Unit) {
        val current = totpAccounts.value
        if (current.isEmpty()) {
            onStatus("No 2FA accounts to back up.")
            return
        }
        if (passphrase.length < 4) {
            onStatus("Enter at least 4 characters to protect the 2FA backup.")
            return
        }
        scope.launch {
            val encrypted = withContext(Dispatchers.Default) {
                val arr = JSONArray()
                current.forEach { item ->
                    arr.put(JSONObject().apply {
                        put("issuer", item.entity.issuer)
                        put("account", item.entity.accountName)
                        put("secret", item.secretBase32)
                        put("algo", item.entity.algorithm)
                        put("digits", item.entity.digits)
                        put("period", item.entity.periodSeconds)
                        put("isHotp", item.entity.isHotp)
                        put("counter", item.entity.counter)
                    })
                }
                val chars = passphrase.toCharArray()
                try {
                    CryptoEngine.encrypt(arr.toString(), chars, CipherMode.SNOWDEN_PROTOCOL, KdfType.ARGON2ID)
                } finally {
                    SecureMemory.zeroizeChars(chars)
                }
            }
            onPayloadReady(encrypted)
            onStatus("Argon2id-encrypted 2FA backup ready.")
        }
    }

    fun importTotpBackup(encryptedArmor: String, passphrase: String) {
        scope.launch {
            val res = withContext(Dispatchers.Default) {
                val chars = passphrase.toCharArray()
                runCatching {
                    val plain = CryptoEngine.decryptDetailed(encryptedArmor, chars).plaintext
                    val arr = JSONArray(plain)
                    var count = 0
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val sec = TotpEngine.normalizeBase32(o.getString("secret"))
                        val encSec = NotepadCryptoHelper.encryptText(application, sec)
                        repository.upsertTotpAccount(
                            TotpAccountEntity(
                                issuer = o.optString("issuer", "Imported"),
                                accountName = o.optString("account", "Account"),
                                encryptedSecretBase32 = encSec,
                                algorithm = o.optString("algo", "SHA1"),
                                digits = o.optInt("digits", 6),
                                periodSeconds = o.optInt("period", 30),
                                isHotp = o.optBoolean("isHotp", false),
                                counter = o.optLong("counter", 0L)
                            )
                        )
                        count++
                    }
                    count
                }.also { SecureMemory.zeroizeChars(chars) }
            }
            res.onSuccess { count -> onStatus("Restored $count encrypted 2FA accounts.") }
                .onFailure { onStatus("Backup restore failed: ${it.message}") }
        }
    }

    // --- DEAD MAN'S SWITCH ---

    fun armDeadManSwitch(secret: String, passphrase: String, recipient: String, days: Int) {
        scope.launch {
            val res = withContext(Dispatchers.Default) {
                val chars = passphrase.toCharArray()
                try {
                    DeadManSwitchEngine.createSealedBundle(secret, chars, recipient, days)
                } finally {
                    SecureMemory.zeroizeChars(chars)
                }
            }
            res.onSuccess { cfg ->
                securityManager.saveDeadManConfig(cfg)
                onStatus("Dead Man's Switch armed for ${cfg.inactivityDays} days.")
            }.onFailure { err ->
                onStatus(err.message ?: "Failed to arm Dead Man's Switch.")
            }
        }
    }

    fun checkInDeadManSwitch() {
        scope.launch {
            securityManager.checkInDeadManSwitch()
            onStatus("Dead Man's Switch timer reset (Checked In).")
        }
    }

    fun disarmDeadManSwitch() {
        scope.launch {
            securityManager.disableDeadManSwitch()
            onStatus("Dead Man's Switch disarmed & wiped.")
        }
    }

    // --- ED25519 FILE SIGNER & CHAIN OF CUSTODY ---

    fun generateEd25519Identity() {
        val id = Ed25519SignerEngine.generateSigningKeyPair()
        _ed25519State.update { it.copy(identity = id, error = null) }
        onStatus("Generated Ed25519 identity: ${id.fingerprint}")
    }

    fun selectSignTargetUri(uri: Uri) {
        val name = FileCryptoEngine.resolveDisplayName(application, uri)
        _ed25519State.update { it.copy(signFileUri = uri, signFileName = name, lastManifest = null, error = null) }
    }

    fun setSignNote(note: String) {
        _ed25519State.update { it.copy(signNote = note) }
    }

    fun signSelectedFile() {
        val st = _ed25519State.value
        val uri = st.signFileUri ?: return
        val identity = st.identity ?: Ed25519SignerEngine.generateSigningKeyPair().also { newId ->
            _ed25519State.update { it.copy(identity = newId) }
        }
        _ed25519State.update { it.copy(isBusy = true, error = null) }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                Ed25519SignerEngine.signFileStream(
                    context = application,
                    fileUri = uri,
                    fileName = st.signFileName ?: "document",
                    identity = identity,
                    note = st.signNote.trim()
                )
            }
            res.onSuccess { manifest ->
                _ed25519State.update { it.copy(isBusy = false, lastManifest = manifest) }
                onStatus("Signed ${manifest.fileName} with Ed25519 custody manifest.")
            }.onFailure { err ->
                _ed25519State.update { it.copy(isBusy = false, error = err.message ?: "Signing failed.") }
            }
        }
    }

    fun selectVerifyTargetUri(uri: Uri) {
        val name = FileCryptoEngine.resolveDisplayName(application, uri)
        _ed25519State.update { it.copy(verifyFileUri = uri, verifyFileName = name, verificationReport = null, error = null) }
    }

    fun setVerifyManifestInput(json: String) {
        _ed25519State.update { it.copy(verifyManifestInput = json, error = null) }
    }

    fun loadManifestFromUri(uri: Uri) {
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    application.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (!text.isNullOrBlank()) {
                _ed25519State.update { it.copy(verifyManifestInput = text, error = null) }
            } else {
                onStatus("Could not read manifest file.")
            }
        }
    }

    fun verifyFileSignature() {
        val st = _ed25519State.value
        val uri = st.verifyFileUri ?: return
        if (st.verifyManifestInput.isBlank()) {
            _ed25519State.update { it.copy(error = "Paste or import a .cvsig JSON manifest first.") }
            return
        }
        _ed25519State.update { it.copy(isBusy = true, error = null) }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                Ed25519SignerEngine.verifyFileAgainstManifest(application, uri, st.verifyManifestInput)
            }
            res.onSuccess { report ->
                _ed25519State.update { it.copy(isBusy = false, verificationReport = report) }
            }.onFailure { err ->
                _ed25519State.update { it.copy(isBusy = false, error = err.message ?: "Verification error.") }
            }
        }
    }

    // --- ZERO-GALLERY CAMERA & VOICE MEMOS ---

    fun setMediaPassphrase(pass: String) {
        _mediaState.update { it.copy(mediaPassphrase = pass, error = null) }
    }

    fun refreshSecretMediaLists() {
        _mediaState.update {
            it.copy(
                photos = SecretCameraEngine.listEncryptedPhotos(application),
                voiceMemos = VoiceMemoEngine.listEncryptedMemos(application)
            )
        }
    }

    fun saveSecretCameraCapture(rawJpegBytes: ByteArray, mountedLoc: StorageLocationEntity? = null) {
        val pass = _mediaState.value.mediaPassphrase
        if (pass.isEmpty()) {
            SecureMemory.zeroize(rawJpegBytes)
            _mediaState.update { it.copy(error = "Set a Secret Media Passphrase first.") }
            return
        }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val chars = pass.toCharArray()
                try {
                    SecretCameraEngine.encryptInMemoryCapture(
                        context = application,
                        rawJpegBytes = rawJpegBytes,
                        passphrase = chars,
                        scrubExif = true,
                        mountedTreeUri = mountedLoc?.let { Uri.parse(it.treeUri) }
                    )
                } finally {
                    SecureMemory.zeroizeChars(chars)
                }
            }
            res.onSuccess { item ->
                refreshSecretMediaLists()
                onStatus("Zero-Gallery photo encrypted: ${item.fileName}")
            }.onFailure { err ->
                _mediaState.update { it.copy(error = err.message ?: "Secret camera encryption failed.") }
            }
        }
    }

    fun previewEncryptedPhoto(item: SecretPhotoItem) {
        val pass = _mediaState.value.mediaPassphrase
        if (pass.isEmpty()) {
            _mediaState.update { it.copy(error = "Enter Secret Media Passphrase to view.") }
            return
        }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val chars = pass.toCharArray()
                try {
                    SecretCameraEngine.decryptPhotoBitmapInMemory(File(item.filePath), chars)
                } finally {
                    SecureMemory.zeroizeChars(chars)
                }
            }
            res.onSuccess { bmp ->
                _mediaState.update { it.copy(decryptedPhotoPreview = bmp, previewTitle = item.fileName, error = null) }
            }.onFailure { err ->
                _mediaState.update { it.copy(error = err.message ?: "Wrong passphrase for photo.") }
            }
        }
    }

    fun closePhotoPreview() {
        _mediaState.value.decryptedPhotoPreview?.let { runCatching { if (!it.isRecycled) it.recycle() } }
        _mediaState.update { it.copy(decryptedPhotoPreview = null, previewTitle = null) }
    }

    fun deleteSecretPhoto(item: SecretPhotoItem) {
        runCatching { File(item.filePath).delete() }
        refreshSecretMediaLists()
        onStatus("Encrypted photo deleted.")
    }

    fun startVoiceRecording() {
        val pass = _mediaState.value.mediaPassphrase
        if (pass.isEmpty()) {
            _mediaState.update { it.copy(error = "Enter a Secret Media Passphrase before recording.") }
            return
        }
        VoiceMemoEngine.startRecording().onSuccess { session ->
            activeAudioSession = session
            _mediaState.update { it.copy(isRecordingAudio = true, error = null) }
        }.onFailure { err ->
            _mediaState.update { it.copy(error = err.message ?: "Mic start failed.") }
        }
    }

    fun stopAndEncryptVoiceRecording(title: String = "voice_note") {
        val session = activeAudioSession ?: return
        activeAudioSession = null
        val pass = _mediaState.value.mediaPassphrase
        _mediaState.update { it.copy(isRecordingAudio = false) }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                val chars = pass.toCharArray()
                try {
                    VoiceMemoEngine.stopAndEncryptMemo(application, session, chars, title)
                } finally {
                    SecureMemory.zeroizeChars(chars)
                }
            }
            res.onSuccess { memo ->
                refreshSecretMediaLists()
                onStatus("Encrypted voice memo saved (${memo.durationMs / 1000}s).")
            }.onFailure { err ->
                _mediaState.update { it.copy(error = err.message ?: "Voice encryption failed.") }
            }
        }
    }

    fun playEncryptedMemo(memo: EncryptedVoiceMemo) {
        val pass = _mediaState.value.mediaPassphrase
        if (pass.isEmpty()) {
            _mediaState.update { it.copy(error = "Enter Secret Media Passphrase to play voice memo.") }
            return
        }
        stopVoicePlayback()
        val stopFlag = AtomicBoolean(false)
        audioPlayStopFlag = stopFlag
        _mediaState.update { it.copy(playingMemoPath = memo.filePath, error = null) }

        val chars = pass.toCharArray()
        VoiceMemoEngine.playEncryptedMemoInMemory(
            memoFile = File(memo.filePath),
            passphrase = chars,
            stopFlag = stopFlag,
            onFinished = {
                SecureMemory.zeroizeChars(chars)
                _mediaState.update { it.copy(playingMemoPath = null) }
            },
            onError = { err ->
                SecureMemory.zeroizeChars(chars)
                _mediaState.update { it.copy(playingMemoPath = null, error = err) }
            }
        )
    }

    fun stopVoicePlayback() {
        audioPlayStopFlag?.set(true)
        audioPlayStopFlag = null
        _mediaState.update { it.copy(playingMemoPath = null) }
    }

    fun deleteVoiceMemo(memo: EncryptedVoiceMemo) {
        if (_mediaState.value.playingMemoPath == memo.filePath) stopVoicePlayback()
        runCatching { File(memo.filePath).delete() }
        refreshSecretMediaLists()
        onStatus("Encrypted voice memo deleted.")
    }

    // --- OFFLINE P2P TRANSFER ---

    fun updateP2pFields(
        alias: String? = null,
        host: String? = null,
        port: String? = null,
        label: String? = null,
        payload: String? = null
    ) {
        _p2pState.update {
            it.copy(
                deviceAlias = alias ?: it.deviceAlias,
                targetHost = host ?: it.targetHost,
                targetPort = port ?: it.targetPort,
                packetLabel = label ?: it.packetLabel,
                packetPayload = payload ?: it.packetPayload
            )
        }
    }

    fun startP2pListeningAndScan() {
        scope.launch(Dispatchers.IO) {
            val res = p2pEngine.startServerAndAdvertise(
                deviceAlias = _p2pState.value.deviceAlias,
                onPacketReceived = { packet ->
                    _p2pState.update { st ->
                        st.copy(
                            receivedPackets = listOf(packet) + st.receivedPackets,
                            statusLine = "Received encrypted P2P packet from ${packet.senderPeer}"
                        )
                    }
                    onStatus("Received P2P payload: ${packet.label}")
                },
                onStatus = { line ->
                    _p2pState.update { it.copy(statusLine = line) }
                }
            )
            res.onSuccess { port ->
                _p2pState.update { it.copy(listeningPort = port) }
                withContext(Dispatchers.Main) {
                    p2pEngine.scanNearbyPeers(
                        onPeersUpdated = { peers -> _p2pState.update { it.copy(peers = peers) } },
                        onStatus = { line -> _p2pState.update { it.copy(statusLine = line) } }
                    )
                }
            }.onFailure { err ->
                _p2pState.update { it.copy(statusLine = "P2P listener error: ${err.message}") }
            }
        }
    }

    fun selectP2pPeer(peer: DiscoveredP2pPeer) {
        _p2pState.update {
            it.copy(
                targetHost = peer.host ?: it.targetHost,
                targetPort = if (peer.port > 0) peer.port.toString() else it.targetPort,
                statusLine = if (peer.host != null) "Target set to ${peer.name} (${peer.host}:${peer.port})"
                else "Wi-Fi Direct peer ${peer.name} discovered. Connect Wi-Fi Direct group or enter IP:Port."
            )
        }
    }

    fun sendP2pPacket() {
        val st = _p2pState.value
        val portNum = st.targetPort.toIntOrNull()
        if (st.targetHost.isBlank() || portNum == null || st.packetPayload.isBlank()) {
            _p2pState.update { it.copy(statusLine = "Enter peer IP, port, and payload to send.") }
            return
        }
        _p2pState.update { it.copy(isSending = true) }
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                p2pEngine.sendToPeerHost(st.targetHost, portNum, st.packetLabel.ifBlank { "Secret" }, st.packetPayload)
            }
            res.onSuccess { summary ->
                _p2pState.update { it.copy(isSending = false, statusLine = summary) }
                onStatus(summary)
            }.onFailure { err ->
                _p2pState.update { it.copy(isSending = false, statusLine = "Send failed: ${err.message}") }
            }
        }
    }

    fun stopP2p() {
        p2pEngine.stopAll()
        _p2pState.update { it.copy(listeningPort = null, statusLine = "Offline P2P stopped.") }
    }

    fun saveManifestToMountedStorage(location: StorageLocationEntity, manifest: CustodyManifest) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                SafStorageManager.writeBytesToDirectory(
                    context = application,
                    treeUri = Uri.parse(location.treeUri),
                    fileName = "${manifest.fileName}.cvsig",
                    mimeType = "application/json",
                    bytes = manifest.manifestJson.toByteArray(Charsets.UTF_8)
                ).isSuccess
            }
            onStatus(if (ok) "Saved ${manifest.fileName}.cvsig to ${location.label}" else "Failed to write manifest.")
        }
    }

    fun zeroizeActiveMediaSessions() {
        closePhotoPreview()
        stopVoicePlayback()
        _mediaState.update { it.copy(mediaPassphrase = "") }
    }
}
