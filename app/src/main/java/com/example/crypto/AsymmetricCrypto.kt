package com.example.crypto

import android.util.Base64
import org.bouncycastle.crypto.AsymmetricCipherKeyPair
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMExtractor
import org.bouncycastle.pqc.crypto.mlkem.MLKEMGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyGenerationParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyPairGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPrivateKeyParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPublicKeyParameters
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class X25519Identity(
    val publicKeyArmored: String,
    val privateKeyBase64: String,
    val fingerprint: String,
    val isHybridPqc: Boolean = false
)

/**
 * Asymmetric key exchange engine supporting:
 * 1) Classic Curve25519 (X25519 + HKDF-SHA256 + AES-256-GCM)
 * 2) Post-Quantum Hybrid (X25519 + NIST FIPS 203 ML-KEM-768 + HKDF-SHA256 + AES-256-GCM)
 *
 * The hybrid key combiner binds both the classical ECDH shared secret and ML-KEM shared secret
 * via HKDF-SHA256 so breaking either primitive alone cannot recover the session key.
 */
object AsymmetricCrypto {
    private const val PUB_BEGIN = "-----BEGIN CIPHERVAULT X25519 PUBLIC KEY-----"
    private const val PUB_END = "-----END CIPHERVAULT X25519 PUBLIC KEY-----"
    private const val MSG_BEGIN = "-----BEGIN CIPHERVAULT X25519 MESSAGE-----"
    private const val MSG_END = "-----END CIPHERVAULT X25519 MESSAGE-----"

    private const val PQC_PUB_BEGIN = "-----BEGIN CIPHERVAULT PQC HYBRID PUBLIC KEY-----"
    private const val PQC_PUB_END = "-----END CIPHERVAULT PQC HYBRID PUBLIC KEY-----"
    private const val PQC_MSG_BEGIN = "-----BEGIN CIPHERVAULT PQC HYBRID MESSAGE-----"
    private const val PQC_MSG_END = "-----END CIPHERVAULT PQC HYBRID MESSAGE-----"

    private const val GCM_TAG_BITS = 128
    private const val HKDF_INFO_X25519 = "CIPHERVAULT-X25519-AES256GCM-V1"
    private const val HKDF_INFO_HYBRID = "CIPHERVAULT-X25519-MLKEM768-AES256GCM-V2"

    private val random = SecureRandom()

    fun isHybridPublicKey(armored: String): Boolean =
        armored.contains("CIPHERVAULT PQC HYBRID PUBLIC KEY")

    fun isHybridMessage(armored: String): Boolean =
        armored.contains("CIPHERVAULT PQC HYBRID MESSAGE") ||
            armored.contains("X25519+MLKEM768")

    fun generateKeyPair(): X25519Identity {
        val gen = X25519KeyPairGenerator()
        gen.init(X25519KeyGenerationParameters(random))
        val pair: AsymmetricCipherKeyPair = gen.generateKeyPair()
        val pubBytes = (pair.public as X25519PublicKeyParameters).encoded
        val privBytes = (pair.private as X25519PrivateKeyParameters).encoded

        return try {
            val pubArmored = formatPublicKeyArmor(pubBytes)
            val privB64 = Base64.encodeToString(privBytes, Base64.NO_WRAP)
            val fp = computeFingerprint(pubBytes)
            X25519Identity(
                publicKeyArmored = pubArmored,
                privateKeyBase64 = privB64,
                fingerprint = fp,
                isHybridPqc = false
            )
        } finally {
            SecureMemory.zeroize(privBytes)
        }
    }

    /**
     * Generates a Post-Quantum Hybrid identity combining X25519 (32 B) + NIST ML-KEM-768 (1184 B pub, 2400 B priv).
     */
    fun generateHybridPqcKeyPair(): X25519Identity {
        val xGen = X25519KeyPairGenerator().apply { init(X25519KeyGenerationParameters(random)) }
        val xPair = xGen.generateKeyPair()
        val xPub = (xPair.public as X25519PublicKeyParameters).encoded
        val xPriv = (xPair.private as X25519PrivateKeyParameters).encoded

        val mlGen = MLKEMKeyPairGenerator().apply {
            init(MLKEMKeyGenerationParameters(random, MLKEMParameters.ml_kem_768))
        }
        val mlPair = mlGen.generateKeyPair()
        val mlPub = (mlPair.public as MLKEMPublicKeyParameters).encoded
        val mlPriv = (mlPair.private as MLKEMPrivateKeyParameters).encoded

        return try {
            val compositePub = packLengthPrefixed(xPub, mlPub)
            val compositePriv = packLengthPrefixed(xPriv, mlPriv)
            val pubB64 = Base64.encodeToString(compositePub, Base64.NO_WRAP).chunked(64).joinToString("\n")
            val pubArmored = buildString {
                appendLine(PQC_PUB_BEGIN)
                appendLine("Suite: X25519+ML-KEM-768")
                appendLine(pubB64)
                append(PQC_PUB_END)
            }
            val privB64 = Base64.encodeToString(compositePriv, Base64.NO_WRAP)
            val fp = "PQ-" + computeFingerprint(compositePub)
            SecureMemory.zeroize(compositePriv)
            X25519Identity(
                publicKeyArmored = pubArmored,
                privateKeyBase64 = privB64,
                fingerprint = fp,
                isHybridPqc = true
            )
        } finally {
            SecureMemory.zeroize(xPriv, mlPriv)
        }
    }

    fun computeFingerprintFromArmor(publicKeyArmored: String): Result<String> = runCatching {
        if (isHybridPublicKey(publicKeyArmored)) {
            val raw = parseHybridPublicKeyArmorRaw(publicKeyArmored)
            "PQ-" + computeFingerprint(raw)
        } else {
            val pubBytes = parsePublicKeyArmor(publicKeyArmored)
            computeFingerprint(pubBytes)
        }
    }

    fun normalizePublicKeyArmor(input: String): Result<String> = runCatching {
        if (isHybridPublicKey(input)) {
            val raw = parseHybridPublicKeyArmorRaw(input)
            unpackHybridPublicKey(raw) // validates structure
            val b64 = Base64.encodeToString(raw, Base64.NO_WRAP).chunked(64).joinToString("\n")
            "$PQC_PUB_BEGIN\nSuite: X25519+ML-KEM-768\n$b64\n$PQC_PUB_END"
        } else {
            val bytes = parsePublicKeyArmor(input)
            formatPublicKeyArmor(bytes)
        }
    }

    fun encryptForRecipient(
        plaintext: String,
        recipientPublicKeyArmored: String
    ): Result<String> = if (isHybridPublicKey(recipientPublicKeyArmored)) {
        encryptHybridPqc(plaintext, recipientPublicKeyArmored)
    } else {
        encryptClassicX25519(plaintext, recipientPublicKeyArmored)
    }

    fun decryptWithPrivateKey(
        armoredMessage: String,
        privateKeyBase64: String,
        ownPublicKeyArmored: String
    ): Result<String> = if (isHybridMessage(armoredMessage) || isHybridPublicKey(ownPublicKeyArmored)) {
        decryptHybridPqc(armoredMessage, privateKeyBase64, ownPublicKeyArmored)
    } else {
        decryptClassicX25519(armoredMessage, privateKeyBase64, ownPublicKeyArmored)
    }

    fun encryptHybridPqc(
        plaintext: String,
        recipientPublicKeyArmored: String
    ): Result<String> = runCatching {
        if (plaintext.isEmpty()) throw CryptoException.EmptyInput("Plaintext cannot be empty.")
        val rawPub = parseHybridPublicKeyArmorRaw(recipientPublicKeyArmored)
        val (recipXPubBytes, recipMlPubBytes) = unpackHybridPublicKey(rawPub)
        val recipXPub = X25519PublicKeyParameters(recipXPubBytes, 0)
        val recipMlPub = MLKEMPublicKeyParameters(MLKEMParameters.ml_kem_768, recipMlPubBytes)

        // 1) Ephemeral X25519 ECDH
        val xGen = X25519KeyPairGenerator().apply { init(X25519KeyGenerationParameters(random)) }
        val ephPair = xGen.generateKeyPair()
        val ephPriv = ephPair.private as X25519PrivateKeyParameters
        val ephPubBytes = (ephPair.public as X25519PublicKeyParameters).encoded

        // 2) ML-KEM-768 Encapsulation
        val mlGen = MLKEMGenerator(random)
        val encap = mlGen.generateEncapsulated(recipMlPub)
        val kemCiphertext = encap.encapsulation
        val kemSecret = encap.secret

        val xShared = ByteArray(32)
        val iv = CryptoEngine.generateRandomBytes(12)
        val plainBytes = plaintext.toByteArray(Charsets.UTF_8)
        var hybridIkm: ByteArray? = null
        var symmetricKey: ByteArray? = null

        try {
            val agreement = X25519Agreement()
            agreement.init(ephPriv)
            agreement.calculateAgreement(recipXPub, xShared, 0)
            if (isAllZeros(xShared)) {
                throw CryptoException.CorruptedPayload("Rejected low-order X25519 recipient public key.")
            }

            hybridIkm = ByteArray(xShared.size + kemSecret.size).apply {
                System.arraycopy(xShared, 0, this, 0, xShared.size)
                System.arraycopy(kemSecret, 0, this, xShared.size, kemSecret.size)
            }
            val salt = ByteArray(ephPubBytes.size + rawPub.size).apply {
                System.arraycopy(ephPubBytes, 0, this, 0, ephPubBytes.size)
                System.arraycopy(rawPub, 0, this, ephPubBytes.size, rawPub.size)
            }
            val hkdf = HKDFBytesGenerator(SHA256Digest())
            hkdf.init(HKDFParameters(hybridIkm, salt, HKDF_INFO_HYBRID.toByteArray(Charsets.UTF_8)))
            symmetricKey = ByteArray(32).also { hkdf.generateBytes(it, 0, it.size) }

            val aad = ByteArray(ephPubBytes.size + kemCiphertext.size).apply {
                System.arraycopy(ephPubBytes, 0, this, 0, ephPubBytes.size)
                System.arraycopy(kemCiphertext, 0, this, ephPubBytes.size, kemCiphertext.size)
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(symmetricKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            val ciphertext = cipher.doFinal(plainBytes)

            val toFp = "PQ-" + computeFingerprint(rawPub)
            val ephB64 = Base64.encodeToString(ephPubBytes, Base64.NO_WRAP)
            val kemCtB64 = Base64.encodeToString(kemCiphertext, Base64.NO_WRAP)
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP).chunked(64).joinToString("\n")

            buildString {
                appendLine(PQC_MSG_BEGIN)
                appendLine("Cipher: X25519+MLKEM768-HKDF-SHA256-AES256GCM")
                appendLine("Recipient-FP: $toFp")
                appendLine("Eph-Pub: $ephB64")
                appendLine("KEM-CT: $kemCtB64")
                appendLine("IV: $ivB64")
                appendLine()
                appendLine(cipherB64)
                append(PQC_MSG_END)
            }
        } finally {
            SecureMemory.zeroize(xShared, kemSecret, hybridIkm, symmetricKey, plainBytes)
        }
    }

    fun decryptHybridPqc(
        armoredMessage: String,
        privateKeyBase64: String,
        ownPublicKeyArmored: String
    ): Result<String> = runCatching {
        val rawPriv = decodeB64Safe(privateKeyBase64.trim(), "Invalid Hybrid PQC private key encoding.")
        var xPrivBytes: ByteArray? = null
        var mlPrivBytes: ByteArray? = null
        val xShared = ByteArray(32)
        var kemSecret: ByteArray? = null
        var hybridIkm: ByteArray? = null
        var symmetricKey: ByteArray? = null
        var plainBytes: ByteArray? = null

        try {
            val unpacked = unpackHybridPrivateKey(rawPriv)
            xPrivBytes = unpacked.first
            mlPrivBytes = unpacked.second
            val ownPubRaw = parseHybridPublicKeyArmorRaw(ownPublicKeyArmored)

            var ephB64: String? = null
            var kemCtB64: String? = null
            var ivB64: String? = null
            val cipherBuf = StringBuilder()

            for (rawLine in armoredMessage.lines()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                when {
                    line.startsWith("-----BEGIN") -> continue
                    line.startsWith("-----END") -> break
                    line.startsWith("Cipher:") || line.startsWith("Recipient-FP:") -> continue
                    line.startsWith("Eph-Pub:") -> ephB64 = line.substringAfter("Eph-Pub:").trim()
                    line.startsWith("KEM-CT:") -> kemCtB64 = line.substringAfter("KEM-CT:").trim()
                    line.startsWith("IV:") -> ivB64 = line.substringAfter("IV:").trim()
                    else -> cipherBuf.append(line)
                }
            }

            if (ephB64 == null || kemCtB64 == null || ivB64 == null || cipherBuf.isEmpty()) {
                throw CryptoException.CorruptedPayload("Malformed Post-Quantum Hybrid encrypted message.")
            }

            val ephPubBytes = decodeB64Safe(ephB64, "Invalid ephemeral X25519 key.")
            val kemCiphertext = decodeB64Safe(kemCtB64, "Invalid ML-KEM ciphertext.")
            val iv = decodeB64Safe(ivB64, "Invalid GCM IV.")
            val ciphertext = decodeB64Safe(cipherBuf.toString(), "Invalid ciphertext body.")

            if (ephPubBytes.size != 32 || iv.size != 12 || ciphertext.size < 16) {
                throw CryptoException.CorruptedPayload("Invalid hybrid header or truncated ciphertext.")
            }

            // 1) X25519 ECDH
            val xPrivParams = X25519PrivateKeyParameters(xPrivBytes, 0)
            val ephPubParams = X25519PublicKeyParameters(ephPubBytes, 0)
            val agreement = X25519Agreement()
            agreement.init(xPrivParams)
            agreement.calculateAgreement(ephPubParams, xShared, 0)
            if (isAllZeros(xShared)) {
                throw CryptoException.CorruptedPayload("Rejected low-order ephemeral X25519 public key.")
            }

            // 2) ML-KEM-768 Decapsulation
            val mlPrivParams = MLKEMPrivateKeyParameters(MLKEMParameters.ml_kem_768, mlPrivBytes)
            val extractor = MLKEMExtractor(mlPrivParams)
            kemSecret = extractor.extractSecret(kemCiphertext)

            hybridIkm = ByteArray(xShared.size + kemSecret.size).apply {
                System.arraycopy(xShared, 0, this, 0, xShared.size)
                System.arraycopy(kemSecret, 0, this, xShared.size, kemSecret.size)
            }
            val salt = ByteArray(ephPubBytes.size + ownPubRaw.size).apply {
                System.arraycopy(ephPubBytes, 0, this, 0, ephPubBytes.size)
                System.arraycopy(ownPubRaw, 0, this, ephPubBytes.size, ownPubRaw.size)
            }
            val hkdf = HKDFBytesGenerator(SHA256Digest())
            hkdf.init(HKDFParameters(hybridIkm, salt, HKDF_INFO_HYBRID.toByteArray(Charsets.UTF_8)))
            symmetricKey = ByteArray(32).also { hkdf.generateBytes(it, 0, it.size) }

            val aad = ByteArray(ephPubBytes.size + kemCiphertext.size).apply {
                System.arraycopy(ephPubBytes, 0, this, 0, ephPubBytes.size)
                System.arraycopy(kemCiphertext, 0, this, ephPubBytes.size, kemCiphertext.size)
            }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(symmetricKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            plainBytes = cipher.doFinal(ciphertext)
            String(plainBytes, Charsets.UTF_8)
        } catch (e: CryptoException) {
            throw e
        } catch (_: AEADBadTagException) {
            throw CryptoException.InvalidPassphrase("PQC Hybrid decryption failed: wrong private key or tampered payload.")
        } catch (e: GeneralSecurityException) {
            throw CryptoException.InvalidPassphrase(e.message ?: "PQC Hybrid decryption failed.")
        } finally {
            SecureMemory.zeroize(rawPriv, xPrivBytes, mlPrivBytes, xShared, kemSecret, hybridIkm, symmetricKey, plainBytes)
        }
    }

    private fun encryptClassicX25519(
        plaintext: String,
        recipientPublicKeyArmored: String
    ): Result<String> = runCatching {
        if (plaintext.isEmpty()) throw CryptoException.EmptyInput("Plaintext cannot be empty.")
        val recipientPubBytes = parsePublicKeyArmor(recipientPublicKeyArmored)
        val recipientPub = X25519PublicKeyParameters(recipientPubBytes, 0)

        val gen = X25519KeyPairGenerator()
        gen.init(X25519KeyGenerationParameters(random))
        val ephPair = gen.generateKeyPair()
        val ephPriv = ephPair.private as X25519PrivateKeyParameters
        val ephPubBytes = (ephPair.public as X25519PublicKeyParameters).encoded

        val iv = CryptoEngine.generateRandomBytes(12)
        val sharedSecret = ByteArray(32)
        var symmetricKey: ByteArray? = null
        val plainBytes = plaintext.toByteArray(Charsets.UTF_8)

        try {
            val agreement = X25519Agreement()
            agreement.init(ephPriv)
            agreement.calculateAgreement(recipientPub, sharedSecret, 0)
            if (isAllZeros(sharedSecret)) {
                throw CryptoException.CorruptedPayload("Rejected low-order X25519 recipient public key.")
            }

            symmetricKey = deriveAesKeyHkdf(sharedSecret, ephPubBytes, recipientPubBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(symmetricKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(ephPubBytes)
            val ciphertext = cipher.doFinal(plainBytes)

            val ephB64 = Base64.encodeToString(ephPubBytes, Base64.NO_WRAP)
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val cipherB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP).chunked(64).joinToString("\n")
            val toFp = computeFingerprint(recipientPubBytes)

            buildString {
                appendLine(MSG_BEGIN)
                appendLine("Cipher: X25519-HKDF-SHA256-AES256GCM")
                appendLine("Recipient-FP: $toFp")
                appendLine("Eph-Pub: $ephB64")
                appendLine("IV: $ivB64")
                appendLine()
                appendLine(cipherB64)
                append(MSG_END)
            }
        } finally {
            SecureMemory.zeroize(sharedSecret, symmetricKey, plainBytes)
        }
    }

    private fun decryptClassicX25519(
        armoredMessage: String,
        privateKeyBase64: String,
        ownPublicKeyArmored: String
    ): Result<String> = runCatching {
        val ownPrivBytes = decodeB64Safe(privateKeyBase64.trim(), "Invalid X25519 private key encoding.")
        if (ownPrivBytes.size != 32) {
            SecureMemory.zeroize(ownPrivBytes)
            throw CryptoException.CorruptedPayload("Invalid X25519 private key length (expected 32 bytes).")
        }

        val sharedSecret = ByteArray(32)
        var symmetricKey: ByteArray? = null
        var plainBytes: ByteArray? = null

        try {
            val ownPubBytes = parsePublicKeyArmor(ownPublicKeyArmored)

            var ephB64: String? = null
            var ivB64: String? = null
            val cipherBuf = StringBuilder()

            for (rawLine in armoredMessage.lines()) {
                val line = rawLine.trim()
                if (line.isEmpty()) continue
                when {
                    line.startsWith("-----BEGIN") -> continue
                    line.startsWith("-----END") -> break
                    line.startsWith("Cipher:") || line.startsWith("Recipient-FP:") -> continue
                    line.startsWith("Eph-Pub:") -> ephB64 = line.substringAfter("Eph-Pub:").trim()
                    line.startsWith("IV:") -> ivB64 = line.substringAfter("IV:").trim()
                    else -> cipherBuf.append(line)
                }
            }

            if (ephB64 == null || ivB64 == null || cipherBuf.isEmpty()) {
                throw CryptoException.CorruptedPayload("Malformed X25519 encrypted message.")
            }

            val ephPubBytes = decodeB64Safe(ephB64, "Invalid ephemeral public key encoding.")
            val iv = decodeB64Safe(ivB64, "Invalid IV encoding.")
            val ciphertext = decodeB64Safe(cipherBuf.toString(), "Invalid ciphertext encoding.")

            if (ephPubBytes.size != 32) {
                throw CryptoException.CorruptedPayload("Invalid ephemeral X25519 public key length.")
            }
            if (iv.size != 12) {
                throw CryptoException.CorruptedPayload("Invalid GCM nonce/IV length.")
            }
            if (ciphertext.size < GCM_TAG_BITS / 8) {
                throw CryptoException.CorruptedPayload("Ciphertext is truncated or missing authentication tag.")
            }

            val privParams = X25519PrivateKeyParameters(ownPrivBytes, 0)
            val ephPubParams = X25519PublicKeyParameters(ephPubBytes, 0)
            val agreement = X25519Agreement()
            agreement.init(privParams)
            agreement.calculateAgreement(ephPubParams, sharedSecret, 0)
            if (isAllZeros(sharedSecret)) {
                throw CryptoException.CorruptedPayload("Rejected low-order ephemeral X25519 public key.")
            }

            symmetricKey = deriveAesKeyHkdf(sharedSecret, ephPubBytes, ownPubBytes)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(symmetricKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(ephPubBytes)
            plainBytes = cipher.doFinal(ciphertext)
            String(plainBytes, Charsets.UTF_8)
        } catch (e: CryptoException) {
            throw e
        } catch (_: AEADBadTagException) {
            throw CryptoException.InvalidPassphrase("X25519 decryption failed: wrong private key or tampered ciphertext.")
        } catch (e: GeneralSecurityException) {
            throw CryptoException.InvalidPassphrase(e.message ?: "X25519 decryption failed.")
        } finally {
            SecureMemory.zeroize(ownPrivBytes, sharedSecret, symmetricKey, plainBytes)
        }
    }

    private fun packLengthPrefixed(first: ByteArray, second: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(8 + first.size + second.size)
        buf.putInt(first.size)
        buf.put(first)
        buf.putInt(second.size)
        buf.put(second)
        return buf.array()
    }

    private fun unpackHybridPublicKey(raw: ByteArray): Pair<ByteArray, ByteArray> {
        val (xBytes, mlBytes) = unpackPair(raw, "Invalid Hybrid PQC public key framing.")
        if (xBytes.size != 32 || mlBytes.size < 1000) {
            throw CryptoException.CorruptedPayload("Unexpected Hybrid PQC public key component sizes.")
        }
        return xBytes to mlBytes
    }

    private fun unpackHybridPrivateKey(raw: ByteArray): Pair<ByteArray, ByteArray> {
        val (xBytes, mlBytes) = unpackPair(raw, "Invalid Hybrid PQC private key framing.")
        if (xBytes.size != 32 || mlBytes.size < 2000) {
            throw CryptoException.CorruptedPayload("Unexpected Hybrid PQC private key component sizes.")
        }
        return xBytes to mlBytes
    }

    private fun unpackPair(raw: ByteArray, errMsg: String): Pair<ByteArray, ByteArray> {
        if (raw.size < 8) throw CryptoException.CorruptedPayload(errMsg)
        val buf = ByteBuffer.wrap(raw)
        val len1 = buf.int
        if (len1 <= 0 || len1 > raw.size - 8) throw CryptoException.CorruptedPayload(errMsg)
        val part1 = ByteArray(len1).also { buf.get(it) }
        val len2 = buf.int
        if (len2 <= 0 || len2 > buf.remaining()) throw CryptoException.CorruptedPayload(errMsg)
        val part2 = ByteArray(len2).also { buf.get(it) }
        return part1 to part2
    }

    private fun parseHybridPublicKeyArmorRaw(armored: String): ByteArray {
        val body = armored.trim().lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("-----") && !it.contains(":") }
            .joinToString("")
        return decodeB64Safe(body, "Invalid Hybrid PQC public key Base64.")
    }

    private fun isAllZeros(bytes: ByteArray): Boolean {
        var acc = 0
        for (b in bytes) {
            acc = acc or (b.toInt() and 0xFF)
        }
        return acc == 0
    }

    private fun decodeB64Safe(input: String, errorMsg: String): ByteArray = try {
        Base64.decode(input, Base64.NO_WRAP)
    } catch (_: Exception) {
        throw CryptoException.CorruptedPayload(errorMsg)
    }

    private fun deriveAesKeyHkdf(
        sharedSecret: ByteArray,
        ephPubBytes: ByteArray,
        recipientPubBytes: ByteArray
    ): ByteArray {
        val salt = ByteArray(ephPubBytes.size + recipientPubBytes.size)
        System.arraycopy(ephPubBytes, 0, salt, 0, ephPubBytes.size)
        System.arraycopy(recipientPubBytes, 0, salt, ephPubBytes.size, recipientPubBytes.size)

        val hkdf = HKDFBytesGenerator(SHA256Digest())
        hkdf.init(HKDFParameters(sharedSecret, salt, HKDF_INFO_X25519.toByteArray(Charsets.UTF_8)))
        val out = ByteArray(32)
        hkdf.generateBytes(out, 0, out.size)
        return out
    }

    private fun formatPublicKeyArmor(pubBytes: ByteArray): String {
        val b64 = Base64.encodeToString(pubBytes, Base64.NO_WRAP)
        return "$PUB_BEGIN\n$b64\n$PUB_END"
    }

    private fun parsePublicKeyArmor(armored: String): ByteArray {
        val trimmed = armored.trim()
        val body = if (trimmed.contains("-----BEGIN")) {
            trimmed.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("-----") && !it.contains(":") }
                .joinToString("")
        } else {
            trimmed.replace("\\s+".toRegex(), "")
        }
        val decoded = decodeB64Safe(body, "Invalid X25519 public key encoding.")
        if (decoded.size != 32) {
            throw CryptoException.CorruptedPayload("Invalid X25519 public key length (expected 32 bytes).")
        }
        return decoded
    }

    private fun computeFingerprint(pubBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pubBytes)
        return (0 until 8).joinToString(":") { idx ->
            String.format("%02X", digest[idx].toInt() and 0xFF)
        }
    }
}
