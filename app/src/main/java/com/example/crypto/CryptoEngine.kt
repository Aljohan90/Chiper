package com.example.crypto

import android.util.Base64
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

sealed class CryptoException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InvalidPassphrase(message: String = "Authentication failed: Invalid passphrase, missing keyfile, or corrupted ciphertext.") : CryptoException(message)
    class CorruptedPayload(message: String = "Payload structure is malformed or signature check failed.") : CryptoException(message)
    class EmptyInput(message: String = "Plaintext and passphrase cannot be empty.") : CryptoException(message)
    class ExpiredPayload(message: String = "Self-destruct timer expired: This payload is permanently locked.") : CryptoException(message)
    class KeyfileRequired(message: String = "This payload requires the 2FA Keyfile used during encryption.") : CryptoException(message)
}

enum class ExpirationTtl(val label: String, val durationMs: Long?) {
    NONE("No Expiry", null),
    MIN_5("5 Minutes", 5 * 60 * 1000L),
    HOUR_1("1 Hour", 60 * 60 * 1000L),
    HOURS_24("24 Hours", 24 * 60 * 60 * 1000L),
    DAYS_7("7 Days", 7 * 24 * 60 * 60 * 1000L)
}

data class DecryptResult(
    val plaintext: String,
    val mode: CipherMode,
    val kdfType: KdfType,
    val expiresAtMs: Long?
)

object CryptoEngine {
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val AAD_SNOWDEN_IDENTIFIER = "SNOWDEN-SPEC-NSA-AES256"

    private val secureRandom = SecureRandom()

    fun generateRandomBytes(size: Int): ByteArray {
        val bytes = ByteArray(size)
        secureRandom.nextBytes(bytes)
        return bytes
    }

    /**
     * Encrypts plaintext using the selected mode, KDF (Argon2id default or PBKDF2),
     * optional 2FA keyfile SHA-512 hash, and optional authenticated expiration timestamp.
     */
    fun encrypt(
        plaintext: String,
        passphrase: CharArray,
        mode: CipherMode,
        kdfType: KdfType = KdfType.ARGON2ID,
        keyfileHash: ByteArray? = null,
        expiresAtMs: Long? = null
    ): String {
        if (plaintext.isEmpty() || passphrase.isEmpty()) {
            throw CryptoException.EmptyInput()
        }

        val plainChars = plaintext.toCharArray()
        val plainBytes = SecureMemory.charArrayToUtf8Bytes(plainChars)
        SecureMemory.zeroizeChars(plainChars)

        return try {
            when (mode) {
                CipherMode.AES_256_GCM -> encryptStandard(
                    plainBytes = plainBytes,
                    passphrase = passphrase,
                    kdfType = kdfType,
                    keyfileHash = keyfileHash,
                    expiresAtMs = expiresAtMs
                )
                CipherMode.SNOWDEN_PROTOCOL -> encryptSnowden(
                    plainBytes = plainBytes,
                    passphrase = passphrase,
                    kdfType = kdfType,
                    keyfileHash = keyfileHash,
                    expiresAtMs = expiresAtMs
                )
            }
        } finally {
            SecureMemory.zeroize(plainBytes)
        }
    }

    /**
     * Backward-compatible decrypt returning (plaintext, mode).
     */
    fun decrypt(payload: String, passphrase: CharArray): Pair<String, CipherMode> {
        val res = decryptDetailed(payload, passphrase, keyfileHash = null)
        return Pair(res.plaintext, res.mode)
    }

    /**
     * Full authenticated decryption supporting Argon2id/PBKDF2, 2FA keyfile verification,
     * and tamper-proof AAD expiration enforcement.
     */
    fun decryptDetailed(
        payload: String,
        passphrase: CharArray,
        keyfileHash: ByteArray? = null,
        nowMs: Long = System.currentTimeMillis()
    ): DecryptResult {
        val trimmed = payload.trim()
        if (trimmed.isEmpty() || passphrase.isEmpty()) {
            throw CryptoException.EmptyInput()
        }

        val mode = CipherMode.detectMode(trimmed)
        return when (mode) {
            CipherMode.AES_256_GCM -> decryptStandard(trimmed, passphrase, keyfileHash, nowMs)
            CipherMode.SNOWDEN_PROTOCOL -> decryptSnowden(trimmed, passphrase, keyfileHash, nowMs)
        }
    }

    // --- STANDARD AES-256-GCM (CV2 with Argon2id/Keyfile/Expiry + CV1 legacy) ---

    private fun encryptStandard(
        plainBytes: ByteArray,
        passphrase: CharArray,
        kdfType: KdfType,
        keyfileHash: ByteArray?,
        expiresAtMs: Long?
    ): String {
        val salt = generateRandomBytes(16)
        val iv = generateRandomBytes(GCM_IV_LENGTH_BYTES)
        val hasKeyfile = keyfileHash != null && keyfileHash.isNotEmpty()
        val kfFlag = if (hasKeyfile) "KF1" else "KF0"
        val expValue = expiresAtMs ?: 0L

        val keyMaterial = SecureMemory.combinePassphraseAndKeyfile(passphrase, keyfileHash)
        var secretKeyBytes: ByteArray? = null
        return try {
            secretKeyBytes = when (kdfType) {
                KdfType.ARGON2ID -> KdfProvider.deriveArgon2id(
                    keyMaterial = keyMaterial,
                    salt = salt,
                    memoryKb = KdfProvider.STANDARD_ARGON2_MEMORY_KB,
                    iterations = KdfProvider.STANDARD_ARGON2_ITERATIONS,
                    parallelism = KdfProvider.STANDARD_ARGON2_PARALLELISM
                )
                KdfType.PBKDF2 -> KdfProvider.derivePbkdf2FromBytes(
                    keyMaterial = keyMaterial,
                    salt = salt,
                    iterations = KdfProvider.PBKDF2_STANDARD_ROUNDS,
                    algorithm = "PBKDF2WithHmacSHA256"
                )
            }
            val secretKey = SecretKeySpec(secretKeyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))

            val aad = "CV2:GCM:${kdfType.id}:$kfFlag:$expValue".toByteArray(Charsets.UTF_8)
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(plainBytes)

            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)

            "CV2:GCM:${kdfType.id}:$kfFlag:$expValue:$saltB64:$ivB64:$cipherB64"
        } finally {
            SecureMemory.zeroize(keyMaterial, secretKeyBytes)
        }
    }

    private fun decryptStandard(
        payload: String,
        passphrase: CharArray,
        keyfileHash: ByteArray?,
        nowMs: Long
    ): DecryptResult {
        val parts = payload.split(":")
        if (payload.startsWith("CV2:GCM:") && parts.size == 8) {
            val kdfType = KdfType.fromId(parts[2])
            val kfFlag = parts[3]
            val expValue = parts[4].toLongOrNull()
                ?: throw CryptoException.CorruptedPayload("Invalid expiration metadata.")
            val requiresKf = kfFlag == "KF1"
            if (requiresKf && (keyfileHash == null || keyfileHash.isEmpty())) {
                throw CryptoException.KeyfileRequired()
            }

            val salt = decodeB64(parts[5], "Invalid salt encoding.")
            val iv = decodeB64(parts[6], "Invalid IV encoding.")
            val ciphertext = decodeB64(parts[7], "Invalid ciphertext encoding.")
            validateSaltIvCiphertext(salt, iv, ciphertext)

            val keyMaterial = SecureMemory.combinePassphraseAndKeyfile(passphrase, if (requiresKf) keyfileHash else null)
            var secretKeyBytes: ByteArray? = null
            var plainBytes: ByteArray? = null

            return try {
                secretKeyBytes = when (kdfType) {
                    KdfType.ARGON2ID -> KdfProvider.deriveArgon2id(
                        keyMaterial = keyMaterial,
                        salt = salt,
                        memoryKb = KdfProvider.STANDARD_ARGON2_MEMORY_KB,
                        iterations = KdfProvider.STANDARD_ARGON2_ITERATIONS,
                        parallelism = KdfProvider.STANDARD_ARGON2_PARALLELISM
                    )
                    KdfType.PBKDF2 -> KdfProvider.derivePbkdf2FromBytes(
                        keyMaterial = keyMaterial,
                        salt = salt,
                        iterations = KdfProvider.PBKDF2_STANDARD_ROUNDS,
                        algorithm = "PBKDF2WithHmacSHA256"
                    )
                }

                val secretKey = SecretKeySpec(secretKeyBytes, "AES")
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
                val aad = "CV2:GCM:${kdfType.id}:$kfFlag:$expValue".toByteArray(Charsets.UTF_8)
                cipher.updateAAD(aad)
                plainBytes = cipher.doFinal(ciphertext)

                // Check authenticated expiration ONLY after GCM authentication passes
                if (expValue > 0L && nowMs > expValue) {
                    throw CryptoException.ExpiredPayload()
                }

                DecryptResult(
                    plaintext = String(plainBytes, Charsets.UTF_8),
                    mode = CipherMode.AES_256_GCM,
                    kdfType = kdfType,
                    expiresAtMs = if (expValue > 0L) expValue else null
                )
            } catch (e: CryptoException) {
                throw e
            } catch (_: AEADBadTagException) {
                throw CryptoException.InvalidPassphrase()
            } catch (e: GeneralSecurityException) {
                throw CryptoException.InvalidPassphrase(e.message ?: "Decryption authentication failed.")
            } finally {
                SecureMemory.zeroize(keyMaterial, secretKeyBytes, plainBytes)
            }
        }

        // Legacy CV1 / raw 3-part compatibility
        val (saltB64, ivB64, cipherB64) = when {
            payload.startsWith("CV1:GCM:") && parts.size == 5 -> Triple(parts[2], parts[3], parts[4])
            parts.size == 3 -> Triple(parts[0], parts[1], parts[2])
            else -> throw CryptoException.CorruptedPayload("Invalid standard payload format.")
        }

        val salt = decodeB64(saltB64, "Invalid salt encoding.")
        val iv = decodeB64(ivB64, "Invalid IV encoding.")
        val ciphertext = decodeB64(cipherB64, "Invalid ciphertext encoding.")
        validateSaltIvCiphertext(salt, iv, ciphertext)

        var secretKeyBytes: ByteArray? = null
        var plainBytes: ByteArray? = null
        return try {
            secretKeyBytes = KdfProvider.derivePbkdf2(
                passphrase = passphrase,
                salt = salt,
                iterations = KdfProvider.PBKDF2_STANDARD_ROUNDS,
                algorithm = "PBKDF2WithHmacSHA256"
            )
            val secretKey = SecretKeySpec(secretKeyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            plainBytes = cipher.doFinal(ciphertext)
            DecryptResult(
                plaintext = String(plainBytes, Charsets.UTF_8),
                mode = CipherMode.AES_256_GCM,
                kdfType = KdfType.PBKDF2,
                expiresAtMs = null
            )
        } catch (_: AEADBadTagException) {
            throw CryptoException.InvalidPassphrase()
        } catch (e: GeneralSecurityException) {
            throw CryptoException.InvalidPassphrase(e.message ?: "Decryption authentication failed.")
        } finally {
            SecureMemory.zeroize(secretKeyBytes, plainBytes)
        }
    }

    // --- SNOWDEN PROTOCOL (NSA-GRADE GPG ARMOR SPEC) ---

    private fun encryptSnowden(
        plainBytes: ByteArray,
        passphrase: CharArray,
        kdfType: KdfType,
        keyfileHash: ByteArray?,
        expiresAtMs: Long?
    ): String {
        val salt = generateRandomBytes(32)
        val iv = generateRandomBytes(GCM_IV_LENGTH_BYTES)
        val hasKeyfile = keyfileHash != null && keyfileHash.isNotEmpty()
        val expValue = expiresAtMs ?: 0L

        val keyMaterial = SecureMemory.combinePassphraseAndKeyfile(passphrase, keyfileHash)
        var secretKeyBytes: ByteArray? = null
        var hmacKeyBytes: ByteArray? = null

        return try {
            val kdfHeader: String
            val paramsHeader: String
            when (kdfType) {
                KdfType.ARGON2ID -> {
                    secretKeyBytes = KdfProvider.deriveArgon2id(
                        keyMaterial = keyMaterial,
                        salt = salt,
                        memoryKb = KdfProvider.SNOWDEN_ARGON2_MEMORY_KB,
                        iterations = KdfProvider.SNOWDEN_ARGON2_ITERATIONS,
                        parallelism = KdfProvider.SNOWDEN_ARGON2_PARALLELISM
                    )
                    kdfHeader = "KDF: ARGON2ID"
                    paramsHeader = "Params: m=${KdfProvider.SNOWDEN_ARGON2_MEMORY_KB},t=${KdfProvider.SNOWDEN_ARGON2_ITERATIONS},p=${KdfProvider.SNOWDEN_ARGON2_PARALLELISM}"
                }
                KdfType.PBKDF2 -> {
                    secretKeyBytes = KdfProvider.derivePbkdf2FromBytes(
                        keyMaterial = keyMaterial,
                        salt = salt,
                        iterations = KdfProvider.PBKDF2_SNOWDEN_ROUNDS,
                        algorithm = "PBKDF2WithHmacSHA512"
                    )
                    kdfHeader = "KDF: PBKDF2-HMAC-SHA512"
                    paramsHeader = "Rounds: ${KdfProvider.PBKDF2_SNOWDEN_ROUNDS}"
                }
            }

            val aad = buildSnowdenAad(expValue, hasKeyfile)
            val secretKey = SecretKeySpec(secretKeyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(plainBytes)

            // Secondary HMAC-SHA256 seal
            hmacKeyBytes = KdfProvider.derivePbkdf2FromBytes(
                keyMaterial = keyMaterial,
                salt = salt,
                iterations = 5_000,
                algorithm = "PBKDF2WithHmacSHA512"
            )
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(hmacKeyBytes, "HmacSHA256"))
            mac.update(salt)
            mac.update(iv)
            mac.update(aad)
            val hmacBytes = mac.doFinal(ciphertext)

            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val hmacB64 = Base64.encodeToString(hmacBytes, Base64.NO_WRAP)
            val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
            val wrappedCipher = cipherB64.chunked(64).joinToString("\n")

            buildString {
                appendLine("-----BEGIN PRIVACY VAULT SECURE PAYLOAD-----")
                appendLine("Version: Snowden-Spec-GPG/AES-256")
                appendLine(kdfHeader)
                appendLine(paramsHeader)
                if (hasKeyfile) appendLine("Keyfile: Required")
                if (expValue > 0L) appendLine("Expires: $expValue")
                appendLine("Salt: $saltB64")
                appendLine("IV: $ivB64")
                appendLine("HMAC: $hmacB64")
                appendLine()
                appendLine(wrappedCipher)
                append("-----END PRIVACY VAULT SECURE PAYLOAD-----")
            }
        } finally {
            SecureMemory.zeroize(keyMaterial, secretKeyBytes, hmacKeyBytes)
        }
    }

    private fun decryptSnowden(
        payload: String,
        passphrase: CharArray,
        keyfileHash: ByteArray?,
        nowMs: Long
    ): DecryptResult {
        val lines = payload.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var saltB64: String? = null
        var ivB64: String? = null
        var hmacB64: String? = null
        var kdfLine = "PBKDF2-HMAC-SHA512"
        var rounds = KdfProvider.PBKDF2_SNOWDEN_ROUNDS
        var memKb = KdfProvider.SNOWDEN_ARGON2_MEMORY_KB
        var iter = KdfProvider.SNOWDEN_ARGON2_ITERATIONS
        var parallel = KdfProvider.SNOWDEN_ARGON2_PARALLELISM
        var requiresKeyfile = false
        var expValue = 0L
        var hasModernMetadata = false

        val cipherBuffer = StringBuilder()

        for (line in lines) {
            when {
                line.startsWith("-----BEGIN") -> continue
                line.startsWith("-----END") -> break
                line.startsWith("Version:") -> continue
                line.startsWith("KDF:") -> kdfLine = line.substringAfter("KDF:").trim()
                line.startsWith("Params:") -> {
                    hasModernMetadata = true
                    val raw = line.substringAfter("Params:").trim()
                    raw.split(",").forEach { kv ->
                        val p = kv.split("=")
                        if (p.size == 2) {
                            when (p[0].trim()) {
                                "m" -> memKb = p[1].trim().toIntOrNull() ?: memKb
                                "t" -> iter = p[1].trim().toIntOrNull() ?: iter
                                "p" -> parallel = p[1].trim().toIntOrNull() ?: parallel
                            }
                        }
                    }
                }
                line.startsWith("Rounds:") -> {
                    rounds = line.substringAfter("Rounds:").trim().toIntOrNull() ?: KdfProvider.PBKDF2_SNOWDEN_ROUNDS
                }
                line.startsWith("Keyfile:") -> {
                    hasModernMetadata = true
                    requiresKeyfile = line.substringAfter("Keyfile:").trim().equals("Required", ignoreCase = true)
                }
                line.startsWith("Expires:") -> {
                    hasModernMetadata = true
                    expValue = line.substringAfter("Expires:").trim().toLongOrNull() ?: 0L
                }
                line.startsWith("Salt:") -> saltB64 = line.substringAfter("Salt:").trim()
                line.startsWith("IV:") -> ivB64 = line.substringAfter("IV:").trim()
                line.startsWith("HMAC:") -> hmacB64 = line.substringAfter("HMAC:").trim()
                else -> cipherBuffer.append(line)
            }
        }

        if (saltB64 == null || ivB64 == null || cipherBuffer.isEmpty()) {
            throw CryptoException.CorruptedPayload("Missing required cryptographic headers in Snowden armor.")
        }
        if (requiresKeyfile && (keyfileHash == null || keyfileHash.isEmpty())) {
            throw CryptoException.KeyfileRequired()
        }

        val salt = decodeB64(saltB64, "Invalid armor salt encoding.")
        val iv = decodeB64(ivB64, "Invalid armor IV encoding.")
        val ciphertext = decodeB64(cipherBuffer.toString(), "Invalid armor ciphertext encoding.")
        validateSaltIvCiphertext(salt, iv, ciphertext)

        val isArgon2 = kdfLine.contains("ARGON2", ignoreCase = true)
        if (isArgon2) {
            if (memKb !in MIN_ARGON2_MEM_KB..MAX_ARGON2_MEM_KB ||
                iter !in MIN_ARGON2_ITER..MAX_ARGON2_ITER ||
                parallel !in MIN_ARGON2_PARALLEL..MAX_ARGON2_PARALLEL
            ) {
                throw CryptoException.CorruptedPayload("Argon2id parameters in armor header are out of safe bounds.")
            }
        } else {
            if (rounds !in MIN_PBKDF2_ROUNDS..MAX_PBKDF2_ROUNDS) {
                throw CryptoException.CorruptedPayload("PBKDF2 iteration count in armor header is out of safe bounds.")
            }
        }

        val kdfType = if (isArgon2) KdfType.ARGON2ID else KdfType.PBKDF2
        val effectiveKeyfile = if (requiresKeyfile) keyfileHash else null
        val isLegacyV1Snowden = !isArgon2 && !hasModernMetadata && expValue == 0L && !requiresKeyfile

        val keyMaterial = if (isLegacyV1Snowden) {
            null
        } else {
            SecureMemory.combinePassphraseAndKeyfile(passphrase, effectiveKeyfile)
        }
        var secretKeyBytes: ByteArray? = null
        var hmacKeyBytes: ByteArray? = null
        var plainBytes: ByteArray? = null

        return try {
            val aad = if (isLegacyV1Snowden) {
                AAD_SNOWDEN_IDENTIFIER.toByteArray(Charsets.UTF_8)
            } else {
                buildSnowdenAad(expValue, requiresKeyfile)
            }

            if (hmacB64 != null) {
                val expectedHmac = decodeB64(hmacB64, "Invalid armor HMAC encoding.")
                if (expectedHmac.size != 32) {
                    throw CryptoException.CorruptedPayload("Invalid armor HMAC length.")
                }
                hmacKeyBytes = if (isLegacyV1Snowden) {
                    KdfProvider.derivePbkdf2(passphrase, salt, 5_000, "PBKDF2WithHmacSHA512")
                } else {
                    KdfProvider.derivePbkdf2FromBytes(keyMaterial!!, salt, 5_000, "PBKDF2WithHmacSHA512")
                }
                val mac = Mac.getInstance("HmacSHA256")
                mac.init(SecretKeySpec(hmacKeyBytes, "HmacSHA256"))
                mac.update(salt)
                mac.update(iv)
                if (!isLegacyV1Snowden) {
                    mac.update(aad)
                }
                val actualHmac = mac.doFinal(ciphertext)
                if (!MessageDigest.isEqual(expectedHmac, actualHmac)) {
                    throw CryptoException.InvalidPassphrase("Passphrase mismatch or armor payload has been tampered with.")
                }
            }

            secretKeyBytes = when {
                isLegacyV1Snowden -> KdfProvider.derivePbkdf2(
                    passphrase = passphrase,
                    salt = salt,
                    iterations = rounds,
                    algorithm = "PBKDF2WithHmacSHA512"
                )
                isArgon2 -> KdfProvider.deriveArgon2id(
                    keyMaterial = keyMaterial!!,
                    salt = salt,
                    memoryKb = memKb,
                    iterations = iter,
                    parallelism = parallel
                )
                else -> KdfProvider.derivePbkdf2FromBytes(
                    keyMaterial = keyMaterial!!,
                    salt = salt,
                    iterations = rounds,
                    algorithm = "PBKDF2WithHmacSHA512"
                )
            }

            val secretKey = SecretKeySpec(secretKeyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.updateAAD(aad)
            plainBytes = cipher.doFinal(ciphertext)

            if (expValue > 0L && nowMs > expValue) {
                throw CryptoException.ExpiredPayload()
            }

            DecryptResult(
                plaintext = String(plainBytes, Charsets.UTF_8),
                mode = CipherMode.SNOWDEN_PROTOCOL,
                kdfType = kdfType,
                expiresAtMs = if (expValue > 0L) expValue else null
            )
        } catch (e: CryptoException) {
            throw e
        } catch (_: AEADBadTagException) {
            throw CryptoException.InvalidPassphrase("Passphrase authentication failed.")
        } catch (e: GeneralSecurityException) {
            throw CryptoException.InvalidPassphrase(e.message ?: "Decryption failed.")
        } finally {
            SecureMemory.zeroize(keyMaterial, secretKeyBytes, hmacKeyBytes, plainBytes)
        }
    }

    private const val MIN_ARGON2_MEM_KB = 1_024
    private const val MAX_ARGON2_MEM_KB = 131_072
    private const val MIN_ARGON2_ITER = 1
    private const val MAX_ARGON2_ITER = 20
    private const val MIN_ARGON2_PARALLEL = 1
    private const val MAX_ARGON2_PARALLEL = 8
    private const val MIN_PBKDF2_ROUNDS = 1_000
    private const val MAX_PBKDF2_ROUNDS = 1_000_000

    private fun validateSaltIvCiphertext(salt: ByteArray, iv: ByteArray, ciphertext: ByteArray) {
        if (salt.size !in 8..64) {
            throw CryptoException.CorruptedPayload("Invalid cryptographic salt length (${salt.size} bytes).")
        }
        if (iv.size != GCM_IV_LENGTH_BYTES) {
            throw CryptoException.CorruptedPayload("Invalid GCM nonce/IV length (expected $GCM_IV_LENGTH_BYTES bytes).")
        }
        if (ciphertext.size < GCM_TAG_LENGTH_BITS / 8) {
            throw CryptoException.CorruptedPayload("Ciphertext is too short to contain an authentication tag.")
        }
    }

    private fun buildSnowdenAad(expiresAtMs: Long, hasKeyfile: Boolean): ByteArray =
        "$AAD_SNOWDEN_IDENTIFIER|EXP=$expiresAtMs|KF=${if (hasKeyfile) 1 else 0}".toByteArray(Charsets.UTF_8)

    private fun decodeB64(input: String, errorMsg: String): ByteArray = try {
        Base64.decode(input, Base64.NO_WRAP)
    } catch (_: Exception) {
        throw CryptoException.CorruptedPayload(errorMsg)
    }
}
