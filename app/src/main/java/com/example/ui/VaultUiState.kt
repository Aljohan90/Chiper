package com.example.ui

import android.graphics.Bitmap
import android.net.Uri
import com.example.crypto.CipherMode
import com.example.crypto.ExpirationTtl
import com.example.crypto.KdfType
import com.example.crypto.MetadataCategory
import com.example.crypto.MetadataScanResult
import com.example.crypto.MetadataScrubResult
import com.example.crypto.PassphraseGenerator
import com.example.crypto.PasswordStrength
import com.example.crypto.ShredBatchResult
import com.example.crypto.ShredProgress
import com.example.crypto.ShredStandard
import com.example.crypto.ShredTarget
import com.example.data.SafFileItem
import com.example.data.StorageLocationEntity

enum class VaultTab {
    ENCRYPT,
    DECRYPT,
    VAULT,
    NOTEPAD,
    KEYGEN,
    TOOLKIT
}

enum class VaultFilter(val label: String) {
    ALL("All"),
    AES_256("AES-256"),
    SNOWDEN("Snowden"),
    ARGON2ID("Argon2id"),
    EXPIRING("Expiring")
}

enum class ToolkitSubTab(val title: String) {
    FILES("File Crypto"),
    SHREDDER("File Shredder"),
    CAMERA_AUDIO("Cam & Voice"),
    METADATA_SCAN("Meta Scanner"),
    METADATA_SCRAPE("Meta Scraper"),
    STEGO("Steganography"),
    ASYMMETRIC("PQC & X25519"),
    SIGNER("Ed25519 Sign"),
    P2P("Offline P2P"),
    SHAMIR("Split Key"),
    BREACH("Breach Lab")
}

data class EncryptUiState(
    val plaintext: String = "",
    val passphrase: String = "",
    val confirmPassphrase: String = "",
    val confirmEnabled: Boolean = false,
    val isPassphraseVisible: Boolean = false,
    val visualEmojiFingerprint: String = "",
    val visualHexFingerprint: String = "",
    val mode: CipherMode = CipherMode.AES_256_GCM,
    val kdfType: KdfType = KdfType.ARGON2ID,
    val keyHint: String = "",
    val title: String = "",
    val tags: String = "",
    val expirationTtl: ExpirationTtl = ExpirationTtl.NONE,
    val burnAfterReading: Boolean = false,
    val keyfileName: String? = null,
    val keyfileHash: ByteArray? = null,
    val encryptedPayload: String? = null,
    val lastExpiresAtMs: Long? = null,
    val isProcessing: Boolean = false,
    val error: String? = null,
    val saveSuccess: Boolean = false,
    val passwordStrength: PasswordStrength = PasswordStrength.evaluate("")
)

data class DecryptUiState(
    val payloadInput: String = "",
    val passphrase: String = "",
    val isPassphraseVisible: Boolean = false,
    val decryptedPlaintext: String? = null,
    val detectedMode: CipherMode? = null,
    val detectedKdf: KdfType? = null,
    val requiresKeyfile: Boolean = false,
    val detectedExpiresAtMs: Long? = null,
    val keyfileName: String? = null,
    val keyfileHash: ByteArray? = null,
    val isProcessing: Boolean = false,
    val error: String? = null
)

data class KeygenUiState(
    val dicewarePassphrase: String = PassphraseGenerator.generateDiceware(5),
    val complexKey: String = PassphraseGenerator.generateComplexKey(24, true),
    val dicewareWords: Int = 5,
    val complexLength: Int = 24,
    val includeSymbols: Boolean = true,
    val wordlistSize: Int = PassphraseGenerator.getWordlistSize()
)

data class StorageBrowserState(
    val location: StorageLocationEntity? = null,
    val files: List<SafFileItem> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

data class FileCryptoUiState(
    val selectedSourceUri: Uri? = null,
    val selectedSourceName: String? = null,
    val isEncryptingMode: Boolean = true,
    val passphrase: String = "",
    val kdfType: KdfType = KdfType.ARGON2ID,
    val scrubMetadataBeforeEncrypt: Boolean = true,
    val keyfileName: String? = null,
    val keyfileHash: ByteArray? = null,
    val isProcessing: Boolean = false,
    val resultMessage: String? = null,
    val error: String? = null
)

data class MetadataScannerUiState(
    val selectedUri: Uri? = null,
    val scanResult: MetadataScanResult? = null,
    val selectedCategory: MetadataCategory? = null,
    val isScanning: Boolean = false,
    val error: String? = null
)

data class BatchMetadataItem(
    val uri: Uri,
    val result: MetadataScanResult
)

enum class ReportExportFormat(val label: String, val extension: String, val mimeType: String) {
    JSON("JSON", "json", "application/json"),
    TEXT("Plaintext", "txt", "text/plain")
}

data class MetadataScraperUiState(
    val selectedScrubUri: Uri? = null,
    val selectedScrubScan: MetadataScanResult? = null,
    val lastScrubResult: MetadataScrubResult? = null,
    val isScrubbing: Boolean = false,
    val scrubStatus: String? = null,
    val scrubError: String? = null,
    val batchItems: List<BatchMetadataItem> = emptyList(),
    val isScrapingBatch: Boolean = false,
    val reportFormat: ReportExportFormat = ReportExportFormat.JSON,
    val generatedReport: String = "",
    val batchError: String? = null
)

data class StegoUiState(
    val carrierUri: Uri? = null,
    val carrierName: String? = null,
    val carrierCapacityBytes: Int = 0,
    val hiddenPayloadInput: String = "",
    val stegoPassphrase: String = "",
    val encodedPreview: Bitmap? = null,
    val extractedPayload: String? = null,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val error: String? = null
)

data class AsymmetricUiState(
    val newKeyName: String = "",
    val selectedRecipientKeyId: Long? = null,
    val selectedOwnKeyId: Long? = null,
    val plaintextInput: String = "",
    val ciphertextOutput: String? = null,
    val decryptInput: String = "",
    val decryptedOutput: String? = null,
    val error: String? = null
)

data class ShamirUiState(
    val secretInput: String = "",
    val totalShares: Int = 3,
    val threshold: Int = 2,
    val generatedShares: List<String> = emptyList(),
    val combineInputs: List<String> = listOf("", ""),
    val reconstructedSecret: String? = null,
    val error: String? = null
)

data class ShredderUiState(
    val targets: List<ShredTarget> = emptyList(),
    val standard: ShredStandard = ShredStandard.DOD_3,
    val scrambleFileName: Boolean = true,
    val verifyFinalPass: Boolean = true,
    val mountedLocation: StorageLocationEntity? = null,
    val mountedFiles: List<SafFileItem> = emptyList(),
    val isLoadingMountedFiles: Boolean = false,
    val isShredding: Boolean = false,
    val progress: ShredProgress? = null,
    val lastBatchResult: ShredBatchResult? = null,
    val error: String? = null
)

data class ToolkitUiState(
    val activeSubTab: ToolkitSubTab = ToolkitSubTab.FILES,
    val fileCrypto: FileCryptoUiState = FileCryptoUiState(),
    val shredder: ShredderUiState = ShredderUiState(),
    val metadataScanner: MetadataScannerUiState = MetadataScannerUiState(),
    val metadataScraper: MetadataScraperUiState = MetadataScraperUiState(),
    val stego: StegoUiState = StegoUiState(),
    val asymmetric: AsymmetricUiState = AsymmetricUiState(),
    val shamir: ShamirUiState = ShamirUiState()
)
