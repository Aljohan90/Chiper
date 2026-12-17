package com.example.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.fragment.app.FragmentActivity
import com.example.crypto.Argon2Profile
import com.example.crypto.CryptoEngine
import com.example.crypto.DeadManConfig
import com.example.crypto.KdfProvider
import com.example.crypto.SecureMemory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private val Context.securityDataStore by preferencesDataStore(name = "ciphervault_security")

enum class UnlockOutcome {
    REAL_VAULT,
    DECOY_VAULT,
    INVALID
}

data class SecuritySettings(
    val isVaultLockEnabled: Boolean = false,
    val isBiometricEnabled: Boolean = false,
    val hasDuressPin: Boolean = false,
    val duressWipeRealVault: Boolean = false,
    val flagSecureEnabled: Boolean = false,
    val lockOnBackground: Boolean = true,
    val autoLockSeconds: Int = 60,
    val clipboardClearSeconds: Int = 45,
    // NFC / FIDO2 Hardware Key Unlock
    val nfcKeyEnabled: Boolean = false,
    val nfcKeyFingerprint: String = "",
    val nfcPairingSaltB64: String = "",
    // Calculator Cover & Camouflaged Launcher
    val calculatorCoverEnabled: Boolean = false,
    val calculatorIconEnabled: Boolean = false,
    val calculatorSecretPin: String = "1337",
    // Adaptive Argon2id Profile
    val argon2ProfileName: String = "Default (32 MiB)",
    val argon2MemoryKb: Int = KdfProvider.STANDARD_ARGON2_MEMORY_KB,
    val argon2Iterations: Int = KdfProvider.STANDARD_ARGON2_ITERATIONS,
    val argon2Parallelism: Int = KdfProvider.STANDARD_ARGON2_PARALLELISM,
    // Dead Man's Switch
    val deadManConfig: DeadManConfig = DeadManConfig()
)

class VaultSecurityManager(private val context: Context) {

    private object Keys {
        val VAULT_LOCK_ENABLED = booleanPreferencesKey("vault_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val MASTER_SALT = stringPreferencesKey("master_salt")
        val MASTER_HASH = stringPreferencesKey("master_hash")
        val DURESS_SALT = stringPreferencesKey("duress_salt")
        val DURESS_HASH = stringPreferencesKey("duress_hash")
        val DURESS_WIPE = booleanPreferencesKey("duress_wipe")
        val FLAG_SECURE = booleanPreferencesKey("flag_secure")
        val LOCK_ON_BACKGROUND = booleanPreferencesKey("lock_on_background")
        val AUTO_LOCK_SECONDS = intPreferencesKey("auto_lock_seconds")
        val CLIPBOARD_CLEAR_SECONDS = intPreferencesKey("clipboard_clear_seconds")

        val NFC_KEY_ENABLED = booleanPreferencesKey("nfc_key_enabled")
        val NFC_KEY_FP = stringPreferencesKey("nfc_key_fp")
        val NFC_PAIRING_SALT = stringPreferencesKey("nfc_pairing_salt")
        val NFC_TOKEN_HASH = stringPreferencesKey("nfc_token_hash")

        val CALC_COVER_ENABLED = booleanPreferencesKey("calc_cover_enabled")
        val CALC_ICON_ENABLED = booleanPreferencesKey("calc_icon_enabled")
        val CALC_SECRET_PIN = stringPreferencesKey("calc_secret_pin")

        val ARGON2_NAME = stringPreferencesKey("argon2_profile_name")
        val ARGON2_MEMORY_KB = intPreferencesKey("argon2_memory_kb")
        val ARGON2_ITERATIONS = intPreferencesKey("argon2_iterations")
        val ARGON2_PARALLELISM = intPreferencesKey("argon2_parallelism")

        val DEADMAN_ENABLED = booleanPreferencesKey("deadman_enabled")
        val DEADMAN_DAYS = intPreferencesKey("deadman_days")
        val DEADMAN_LAST_CHECKIN = longPreferencesKey("deadman_last_checkin")
        val DEADMAN_RECIPIENT = stringPreferencesKey("deadman_recipient")
        val DEADMAN_PACKAGE = stringPreferencesKey("deadman_package")
    }

    companion object {
        private const val KEYSTORE_ALIAS = "ciphervault_biometric_gate_v1"
        private const val AUTH_HASH_MEMORY_KB = 16_384
        private const val AUTH_HASH_ITERATIONS = 2
    }

    val settingsFlow: Flow<SecuritySettings> = context.securityDataStore.data.map { prefs ->
        val memKb = prefs[Keys.ARGON2_MEMORY_KB] ?: KdfProvider.STANDARD_ARGON2_MEMORY_KB
        val iters = prefs[Keys.ARGON2_ITERATIONS] ?: KdfProvider.STANDARD_ARGON2_ITERATIONS
        val par = prefs[Keys.ARGON2_PARALLELISM] ?: KdfProvider.STANDARD_ARGON2_PARALLELISM
        KdfProvider.applyCalibratedProfile(memKb, iters, par)

        SecuritySettings(
            isVaultLockEnabled = prefs[Keys.VAULT_LOCK_ENABLED] ?: false,
            isBiometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            hasDuressPin = !prefs[Keys.DURESS_HASH].isNullOrBlank(),
            duressWipeRealVault = prefs[Keys.DURESS_WIPE] ?: false,
            flagSecureEnabled = prefs[Keys.FLAG_SECURE] ?: false,
            lockOnBackground = prefs[Keys.LOCK_ON_BACKGROUND] ?: true,
            autoLockSeconds = prefs[Keys.AUTO_LOCK_SECONDS] ?: 60,
            clipboardClearSeconds = prefs[Keys.CLIPBOARD_CLEAR_SECONDS] ?: 45,
            nfcKeyEnabled = prefs[Keys.NFC_KEY_ENABLED] ?: false,
            nfcKeyFingerprint = prefs[Keys.NFC_KEY_FP] ?: "",
            nfcPairingSaltB64 = prefs[Keys.NFC_PAIRING_SALT] ?: "",
            calculatorCoverEnabled = prefs[Keys.CALC_COVER_ENABLED] ?: false,
            calculatorIconEnabled = prefs[Keys.CALC_ICON_ENABLED] ?: false,
            calculatorSecretPin = prefs[Keys.CALC_SECRET_PIN] ?: "1337",
            argon2ProfileName = prefs[Keys.ARGON2_NAME] ?: "Default (32 MiB)",
            argon2MemoryKb = memKb,
            argon2Iterations = iters,
            argon2Parallelism = par,
            deadManConfig = DeadManConfig(
                isEnabled = prefs[Keys.DEADMAN_ENABLED] ?: false,
                inactivityDays = prefs[Keys.DEADMAN_DAYS] ?: 30,
                lastCheckInMs = prefs[Keys.DEADMAN_LAST_CHECKIN] ?: 0L,
                recipientLabel = prefs[Keys.DEADMAN_RECIPIENT] ?: "",
                sealedPackage = prefs[Keys.DEADMAN_PACKAGE] ?: ""
            )
        )
    }

    suspend fun updatePrivacyPreferences(
        flagSecure: Boolean,
        lockOnBackground: Boolean,
        autoLockSeconds: Int,
        clipboardClearSeconds: Int
    ) {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.FLAG_SECURE] = flagSecure
            prefs[Keys.LOCK_ON_BACKGROUND] = lockOnBackground
            prefs[Keys.AUTO_LOCK_SECONDS] = autoLockSeconds
            prefs[Keys.CLIPBOARD_CLEAR_SECONDS] = clipboardClearSeconds
        }
    }

    suspend fun updateCalculatorCover(
        coverEnabled: Boolean,
        iconCamouflageEnabled: Boolean,
        secretPin: String
    ) {
        val cleanPin = secretPin.filter { it.isDigit() }.ifBlank { "1337" }
        context.securityDataStore.edit { prefs ->
            prefs[Keys.CALC_COVER_ENABLED] = coverEnabled
            prefs[Keys.CALC_ICON_ENABLED] = iconCamouflageEnabled
            prefs[Keys.CALC_SECRET_PIN] = cleanPin
        }
        LauncherCamouflageManager.setCalculatorIconEnabled(context, iconCamouflageEnabled)
    }

    suspend fun saveArgon2Profile(profile: Argon2Profile) {
        KdfProvider.applyCalibratedProfile(profile.memoryKb, profile.iterations, profile.parallelism)
        context.securityDataStore.edit { prefs ->
            prefs[Keys.ARGON2_NAME] = profile.name
            prefs[Keys.ARGON2_MEMORY_KB] = profile.memoryKb
            prefs[Keys.ARGON2_ITERATIONS] = profile.iterations
            prefs[Keys.ARGON2_PARALLELISM] = profile.parallelism
        }
    }

    suspend fun createPendingNfcSalt(): String {
        val saltB64 = Base64.encodeToString(CryptoEngine.generateRandomBytes(16), Base64.NO_WRAP)
        context.securityDataStore.edit { prefs ->
            prefs[Keys.NFC_PAIRING_SALT] = saltB64
        }
        return saltB64
    }

    suspend fun enrollNfcHardwareKey(result: NfcTokenReadResult, saltB64: String) {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(result.wrappedSecretToken.toByteArray(Charsets.UTF_8))
        val hashB64 = Base64.encodeToString(digest, Base64.NO_WRAP)
        context.securityDataStore.edit { prefs ->
            prefs[Keys.NFC_KEY_ENABLED] = true
            prefs[Keys.NFC_KEY_FP] = "${result.protocolLabel} (${result.tokenFingerprint})"
            prefs[Keys.NFC_PAIRING_SALT] = saltB64
            prefs[Keys.NFC_TOKEN_HASH] = hashB64
        }
    }

    suspend fun verifyNfcHardwareKey(result: NfcTokenReadResult): Boolean {
        val prefs = context.securityDataStore.data.first()
        val expectedB64 = prefs[Keys.NFC_TOKEN_HASH] ?: return false
        val actualDigest = MessageDigest.getInstance("SHA-256")
            .digest(result.wrappedSecretToken.toByteArray(Charsets.UTF_8))
        val expectedDigest = Base64.decode(expectedB64, Base64.NO_WRAP)
        return MessageDigest.isEqual(actualDigest, expectedDigest)
    }

    suspend fun clearNfcHardwareKey() {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.NFC_KEY_ENABLED] = false
            prefs.remove(Keys.NFC_KEY_FP)
            prefs.remove(Keys.NFC_PAIRING_SALT)
            prefs.remove(Keys.NFC_TOKEN_HASH)
        }
    }

    suspend fun saveDeadManConfig(config: DeadManConfig) {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.DEADMAN_ENABLED] = config.isEnabled
            prefs[Keys.DEADMAN_DAYS] = config.inactivityDays
            prefs[Keys.DEADMAN_LAST_CHECKIN] = config.lastCheckInMs
            prefs[Keys.DEADMAN_RECIPIENT] = config.recipientLabel
            prefs[Keys.DEADMAN_PACKAGE] = config.sealedPackage
        }
    }

    suspend fun checkInDeadManSwitch(nowMs: Long = System.currentTimeMillis()) {
        context.securityDataStore.edit { prefs ->
            if (prefs[Keys.DEADMAN_ENABLED] == true) {
                prefs[Keys.DEADMAN_LAST_CHECKIN] = nowMs
            }
        }
    }

    suspend fun disableDeadManSwitch() {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.DEADMAN_ENABLED] = false
            prefs.remove(Keys.DEADMAN_PACKAGE)
            prefs.remove(Keys.DEADMAN_LAST_CHECKIN)
        }
    }

    suspend fun configureMasterLock(passphrase: CharArray, enableBiometric: Boolean) {
        val salt = CryptoEngine.generateRandomBytes(16)
        val passBytes = SecureMemory.charArrayToUtf8Bytes(passphrase)
        var hash: ByteArray? = null
        try {
            hash = KdfProvider.deriveArgon2id(
                keyMaterial = passBytes,
                salt = salt,
                memoryKb = AUTH_HASH_MEMORY_KB,
                iterations = AUTH_HASH_ITERATIONS,
                parallelism = 1,
                outputLengthBytes = 32
            )
            if (enableBiometric) {
                ensureKeystoreKey()
            }
            context.securityDataStore.edit { prefs ->
                prefs[Keys.VAULT_LOCK_ENABLED] = true
                prefs[Keys.BIOMETRIC_ENABLED] = enableBiometric
                prefs[Keys.MASTER_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
                prefs[Keys.MASTER_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
            }
        } finally {
            SecureMemory.zeroize(passBytes, hash)
        }
    }

    suspend fun disableMasterLock() {
        context.securityDataStore.edit { prefs ->
            prefs[Keys.VAULT_LOCK_ENABLED] = false
            prefs[Keys.BIOMETRIC_ENABLED] = false
            prefs.remove(Keys.MASTER_SALT)
            prefs.remove(Keys.MASTER_HASH)
        }
    }

    suspend fun configureDuressPin(pin: CharArray, wipeRealVault: Boolean) {
        val salt = CryptoEngine.generateRandomBytes(16)
        val pinBytes = SecureMemory.charArrayToUtf8Bytes(pin)
        var hash: ByteArray? = null
        try {
            hash = KdfProvider.deriveArgon2id(
                keyMaterial = pinBytes,
                salt = salt,
                memoryKb = AUTH_HASH_MEMORY_KB,
                iterations = AUTH_HASH_ITERATIONS,
                parallelism = 1,
                outputLengthBytes = 32
            )
            context.securityDataStore.edit { prefs ->
                prefs[Keys.DURESS_SALT] = Base64.encodeToString(salt, Base64.NO_WRAP)
                prefs[Keys.DURESS_HASH] = Base64.encodeToString(hash, Base64.NO_WRAP)
                prefs[Keys.DURESS_WIPE] = wipeRealVault
            }
        } finally {
            SecureMemory.zeroize(pinBytes, hash)
        }
    }

    suspend fun clearDuressPin() {
        context.securityDataStore.edit { prefs ->
            prefs.remove(Keys.DURESS_SALT)
            prefs.remove(Keys.DURESS_HASH)
            prefs[Keys.DURESS_WIPE] = false
        }
    }

    suspend fun verifyUnlock(passphrase: CharArray): UnlockOutcome {
        val prefs = context.securityDataStore.data.first()
        val masterSaltB64 = prefs[Keys.MASTER_SALT]
        val masterHashB64 = prefs[Keys.MASTER_HASH]
        val duressSaltB64 = prefs[Keys.DURESS_SALT]
        val duressHashB64 = prefs[Keys.DURESS_HASH]

        val passBytes = SecureMemory.charArrayToUtf8Bytes(passphrase)
        try {
            if (!duressSaltB64.isNullOrBlank() && !duressHashB64.isNullOrBlank()) {
                if (matchesArgon2Hash(passBytes, duressSaltB64, duressHashB64)) {
                    return UnlockOutcome.DECOY_VAULT
                }
            }
            if (!masterSaltB64.isNullOrBlank() && !masterHashB64.isNullOrBlank()) {
                if (matchesArgon2Hash(passBytes, masterSaltB64, masterHashB64)) {
                    return UnlockOutcome.REAL_VAULT
                }
            }
            return UnlockOutcome.INVALID
        } finally {
            SecureMemory.zeroize(passBytes)
        }
    }

    private fun matchesArgon2Hash(
        inputBytes: ByteArray,
        saltB64: String,
        expectedHashB64: String
    ): Boolean {
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(expectedHashB64, Base64.NO_WRAP)
        var actual: ByteArray? = null
        return try {
            actual = KdfProvider.deriveArgon2id(
                keyMaterial = inputBytes,
                salt = salt,
                memoryKb = AUTH_HASH_MEMORY_KB,
                iterations = AUTH_HASH_ITERATIONS,
                parallelism = 1,
                outputLengthBytes = expected.size
            )
            MessageDigest.isEqual(actual, expected)
        } finally {
            SecureMemory.zeroize(actual)
        }
    }

    fun isBiometricAvailable(): Boolean {
        val bm = BiometricManager.from(context)
        val status = bm.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        return status == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun launchBiometricUnlock(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                ) {
                    onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onError("Biometric credential not recognized.")
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val strongAvailable = BiometricManager.from(activity)
            .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock CipherVault")
            .setSubtitle("Verify identity via hardware biometric")
            .setNegativeButtonText("Use Master Passphrase")
            .setAllowedAuthenticators(
                if (strongAvailable) BiometricManager.Authenticators.BIOMETRIC_STRONG
                else BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()

        if (strongAvailable) {
            val cryptoObject = runCatching {
                ensureKeystoreKey()
                val cipher = getInitializedBiometricCipher()
                BiometricPrompt.CryptoObject(cipher)
            }.getOrNull()

            if (cryptoObject != null) {
                prompt.authenticate(promptInfo, cryptoObject)
                return
            }
        }
        prompt.authenticate(promptInfo)
    }

    private fun ensureKeystoreKey() {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(KEYSTORE_ALIAS)) return

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val builder = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
        }
        keyGenerator.init(builder.build())
        keyGenerator.generateKey()
    }

    private fun getInitializedBiometricCipher(): Cipher {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val secretKey = keyStore.getKey(KEYSTORE_ALIAS, null) as SecretKey
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, secretKey)
        }
    }
}
