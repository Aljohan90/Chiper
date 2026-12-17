package com.example.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.crypto.CryptoEngine
import com.example.crypto.SecureMemory
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts and decrypts Notepad notes, checklists, sketches, password records, and private attachments
 * at rest using AES-256-GCM backed by Android Keystore with automatic self-healing app-private fallback
 * so note creation and saving never fail on devices or emulators where Keystore keys become unavailable.
 */
object NotepadCryptoHelper {

    private const val KEY_ALIAS = "ciphervault_notepad_master_v1"
    private const val PREFIX = "CVNOTE1:"
    private const val FALLBACK_PREFIX = "CVNOTE2:"
    private const val GCM_TAG_BITS = 128

    fun encryptText(context: Context, plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val plainBytes = plaintext.toByteArray(Charsets.UTF_8)
        return try {
            // Try hardware AndroidKeyStore first; if cipher init/doFinal fails on device/emulator, use private app-only AES-256 key
            val keystoreResult = runCatching {
                val key = getOrCreateKeystoreKey()
                encryptRawWithKey(key, plainBytes, PREFIX)
            }
            keystoreResult.getOrElse {
                val fallback = getOrCreateFallbackKey(context)
                encryptRawWithKey(fallback, plainBytes, FALLBACK_PREFIX)
            }
        } finally {
            SecureMemory.zeroize(plainBytes)
        }
    }

    fun decryptText(context: Context, stored: String): String {
        if (stored.isEmpty()) return ""
        return when {
            stored.startsWith(PREFIX) -> {
                val parts = stored.removePrefix(PREFIX).split(":", limit = 2)
                if (parts.size != 2) return ""
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val ct = Base64.decode(parts[1], Base64.NO_WRAP)
                val plainBytes = runCatching {
                    decryptRawWithKey(getOrCreateKeystoreKey(), iv, ct)
                }.getOrElse {
                    decryptRawWithKey(getOrCreateFallbackKey(context), iv, ct)
                }
                try {
                    String(plainBytes, Charsets.UTF_8)
                } finally {
                    SecureMemory.zeroize(plainBytes)
                }
            }
            stored.startsWith(FALLBACK_PREFIX) -> {
                val parts = stored.removePrefix(FALLBACK_PREFIX).split(":", limit = 2)
                if (parts.size != 2) return ""
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val ct = Base64.decode(parts[1], Base64.NO_WRAP)
                val plainBytes = decryptRawWithKey(getOrCreateFallbackKey(context), iv, ct)
                try {
                    String(plainBytes, Charsets.UTF_8)
                } finally {
                    SecureMemory.zeroize(plainBytes)
                }
            }
            else -> stored
        }
    }

    fun encryptBytes(context: Context, data: ByteArray): ByteArray {
        return runCatching {
            encryptBytesWithKey(getOrCreateKeystoreKey(), data, 1.toByte())
        }.getOrElse {
            encryptBytesWithKey(getOrCreateFallbackKey(context), data, 2.toByte())
        }
    }

    fun decryptBytes(context: Context, blob: ByteArray): ByteArray {
        require(blob.size > 12 + 16) { "Encrypted note attachment is corrupted." }
        // Support legacy 12B IV + CT format as well as versioned format
        return runCatching {
            if (blob[0] == 2.toByte() && blob.size > 1 + 12 + 16) {
                val iv = blob.copyOfRange(1, 13)
                val ct = blob.copyOfRange(13, blob.size)
                decryptRawWithKey(getOrCreateFallbackKey(context), iv, ct)
            } else if (blob[0] == 1.toByte() && blob.size > 1 + 12 + 16) {
                val iv = blob.copyOfRange(1, 13)
                val ct = blob.copyOfRange(13, blob.size)
                decryptRawWithKey(getOrCreateKeystoreKey(), iv, ct)
            } else {
                error("Try legacy format")
            }
        }.getOrElse {
            val iv = blob.copyOfRange(0, 12)
            val ct = blob.copyOfRange(12, blob.size)
            runCatching {
                decryptRawWithKey(getOrCreateKeystoreKey(), iv, ct)
            }.getOrElse {
                decryptRawWithKey(getOrCreateFallbackKey(context), iv, ct)
            }
        }
    }

    private fun encryptRawWithKey(key: SecretKey, plainBytes: ByteArray, prefix: String): String {
        val iv = CryptoEngine.generateRandomBytes(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plainBytes)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
        return "$prefix$ivB64:$ctB64"
    }

    private fun encryptBytesWithKey(key: SecretKey, data: ByteArray, versionTag: Byte): ByteArray {
        val iv = CryptoEngine.generateRandomBytes(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(data)
        return byteArrayOf(versionTag) + iv + ct
    }

    private fun decryptRawWithKey(key: SecretKey, iv: ByteArray, ct: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ct)
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (ks.containsAlias(KEY_ALIAS)) {
            (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    @Synchronized
    private fun getOrCreateFallbackKey(context: Context): SecretKey {
        val dir = context.noBackupFilesDir ?: context.filesDir
        val keyFile = File(dir, ".notepad_wk.bin")
        val rawKey = if (keyFile.exists() && keyFile.length() == 32L) {
            keyFile.readBytes()
        } else {
            val generated = CryptoEngine.generateRandomBytes(32)
            keyFile.writeBytes(generated)
            generated
        }
        val normalized = MessageDigest.getInstance("SHA-256").digest(rawKey)
        SecureMemory.zeroize(rawKey)
        return SecretKeySpec(normalized, "AES")
    }
}
