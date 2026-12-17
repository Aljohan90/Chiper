package com.example.crypto

import android.content.Context
import android.net.Uri
import android.util.Base64
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.json.JSONObject
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class Ed25519SigningIdentity(
    val publicKeyArmored: String,
    val privateKeyBase64: String,
    val fingerprint: String
)

data class CustodyManifest(
    val fileName: String,
    val fileSizeBytes: Long,
    val sha256Hex: String,
    val sha512Hex: String,
    val signedAtUtc: String,
    val signerFingerprint: String,
    val signerPublicKeyArmored: String,
    val signatureBase64: String,
    val note: String,
    val manifestJson: String
)

data class SignatureVerificationReport(
    val isValid: Boolean,
    val fileHashMatches: Boolean,
    val signatureMatches: Boolean,
    val fileName: String,
    val expectedSha256: String,
    val actualSha256: String,
    val expectedSha512: String,
    val actualSha512: String,
    val signerFingerprint: String,
    val signedAtUtc: String,
    val note: String,
    val summary: String
)

/**
 * Ed25519 digital signature and cryptographic chain-of-custody manifest engine.
 * Signs arbitrary files/documents offline with SHA-256 + SHA-512 checksums and Ed25519 signatures.
 */
object Ed25519SignerEngine {
    private const val PUB_BEGIN = "-----BEGIN CIPHERVAULT ED25519 PUBLIC KEY-----"
    private const val PUB_END = "-----END CIPHERVAULT ED25519 PUBLIC KEY-----"
    private const val SIG_DOMAIN = "CIPHERVAULT-CUSTODY-V1:"
    private val random = SecureRandom()

    fun generateSigningKeyPair(): Ed25519SigningIdentity {
        val gen = Ed25519KeyPairGenerator()
        gen.init(Ed25519KeyGenerationParameters(random))
        val pair = gen.generateKeyPair()
        val pubBytes = (pair.public as Ed25519PublicKeyParameters).encoded
        val privBytes = (pair.private as Ed25519PrivateKeyParameters).encoded

        return try {
            val pubArmor = "$PUB_BEGIN\n${Base64.encodeToString(pubBytes, Base64.NO_WRAP)}\n$PUB_END"
            val privB64 = Base64.encodeToString(privBytes, Base64.NO_WRAP)
            val fp = "ED-" + computeFingerprint(pubBytes)
            Ed25519SigningIdentity(
                publicKeyArmored = pubArmor,
                privateKeyBase64 = privB64,
                fingerprint = fp
            )
        } finally {
            SecureMemory.zeroize(privBytes)
        }
    }

    fun signFileStream(
        context: Context,
        fileUri: Uri,
        fileName: String,
        identity: Ed25519SigningIdentity,
        note: String = ""
    ): Result<CustodyManifest> = runCatching {
        val hashes = context.contentResolver.openInputStream(fileUri)?.use { input ->
            computeHashes(input)
        } ?: error("Unable to open selected file for hashing.")

        signDigests(
            fileName = fileName,
            fileSize = hashes.sizeBytes,
            sha256Hex = hashes.sha256Hex,
            sha512Hex = hashes.sha512Hex,
            identity = identity,
            note = note
        )
    }

    fun signBytes(
        data: ByteArray,
        fileName: String,
        identity: Ed25519SigningIdentity,
        note: String = ""
    ): Result<CustodyManifest> = runCatching {
        val sha256Hex = MessageDigest.getInstance("SHA-256").digest(data).toHexString()
        val sha512Hex = MessageDigest.getInstance("SHA-512").digest(data).toHexString()
        signDigests(
            fileName = fileName,
            fileSize = data.size.toLong(),
            sha256Hex = sha256Hex,
            sha512Hex = sha512Hex,
            identity = identity,
            note = note
        )
    }

    private fun signDigests(
        fileName: String,
        fileSize: Long,
        sha256Hex: String,
        sha512Hex: String,
        identity: Ed25519SigningIdentity,
        note: String
    ): CustodyManifest {
        val privBytes = Base64.decode(identity.privateKeyBase64.trim(), Base64.NO_WRAP)
        require(privBytes.size == 32) { "Invalid Ed25519 private key length." }

        val timestamp = utcIsoNow()
        val canonical = buildCanonicalPayload(fileName, fileSize, sha256Hex, sha512Hex, timestamp, note)

        val sigBytes = try {
            val privParams = Ed25519PrivateKeyParameters(privBytes, 0)
            val signer = Ed25519Signer()
            signer.init(true, privParams)
            val msgBytes = canonical.toByteArray(Charsets.UTF_8)
            signer.update(msgBytes, 0, msgBytes.size)
            signer.generateSignature()
        } finally {
            SecureMemory.zeroize(privBytes)
        }

        val sigB64 = Base64.encodeToString(sigBytes, Base64.NO_WRAP)
        val json = JSONObject().apply {
            put("format", "ciphervault-custody-v1")
            put("algorithm", "Ed25519+SHA256+SHA512")
            put("fileName", fileName)
            put("fileSizeBytes", fileSize)
            put("sha256", sha256Hex)
            put("sha512", sha512Hex)
            put("signedAtUtc", timestamp)
            put("note", note)
            put("signerFingerprint", identity.fingerprint)
            put("signerPublicKey", identity.publicKeyArmored)
            put("signature", sigB64)
        }.toString(2)

        return CustodyManifest(
            fileName = fileName,
            fileSizeBytes = fileSize,
            sha256Hex = sha256Hex,
            sha512Hex = sha512Hex,
            signedAtUtc = timestamp,
            signerFingerprint = identity.fingerprint,
            signerPublicKeyArmored = identity.publicKeyArmored,
            signatureBase64 = sigB64,
            note = note,
            manifestJson = json
        )
    }

    fun verifyFileAgainstManifest(
        context: Context,
        fileUri: Uri,
        manifestJson: String
    ): Result<SignatureVerificationReport> = runCatching {
        val hashes = context.contentResolver.openInputStream(fileUri)?.use { input ->
            computeHashes(input)
        } ?: error("Unable to open target file for verification.")

        verifyHashesAgainstManifest(hashes.sizeBytes, hashes.sha256Hex, hashes.sha512Hex, manifestJson)
    }

    fun verifyBytesAgainstManifest(
        data: ByteArray,
        manifestJson: String
    ): Result<SignatureVerificationReport> = runCatching {
        val sha256Hex = MessageDigest.getInstance("SHA-256").digest(data).toHexString()
        val sha512Hex = MessageDigest.getInstance("SHA-512").digest(data).toHexString()
        verifyHashesAgainstManifest(data.size.toLong(), sha256Hex, sha512Hex, manifestJson)
    }

    private fun verifyHashesAgainstManifest(
        actualSize: Long,
        actualSha256: String,
        actualSha512: String,
        manifestJson: String
    ): SignatureVerificationReport {
        val obj = JSONObject(manifestJson.trim())
        val fileName = obj.getString("fileName")
        val fileSize = obj.getLong("fileSizeBytes")
        val expectedSha256 = obj.getString("sha256")
        val expectedSha512 = obj.getString("sha512")
        val signedAtUtc = obj.getString("signedAtUtc")
        val note = obj.optString("note", "")
        val signerArmor = obj.getString("signerPublicKey")
        val sigB64 = obj.getString("signature")

        val pubBytes = parsePublicKeyArmor(signerArmor)
        val fp = "ED-" + computeFingerprint(pubBytes)
        val sigBytes = Base64.decode(sigB64, Base64.NO_WRAP)

        val canonical = buildCanonicalPayload(fileName, fileSize, expectedSha256, expectedSha512, signedAtUtc, note)
        val verifier = Ed25519Signer()
        verifier.init(false, Ed25519PublicKeyParameters(pubBytes, 0))
        val msgBytes = canonical.toByteArray(Charsets.UTF_8)
        verifier.update(msgBytes, 0, msgBytes.size)
        val signatureMatches = verifier.verifySignature(sigBytes)

        val fileHashMatches = actualSize == fileSize &&
            expectedSha256.equals(actualSha256, ignoreCase = true) &&
            expectedSha512.equals(actualSha512, ignoreCase = true)

        val isValid = signatureMatches && fileHashMatches
        val summary = when {
            isValid -> "VERIFIED: Cryptographic Ed25519 signature and SHA-256/512 file integrity confirmed."
            !signatureMatches -> "INVALID SIGNATURE: Manifest signature was tampered or corrupted."
            else -> "HASH MISMATCH: File contents differ from the signed original ($fileName)."
        }

        return SignatureVerificationReport(
            isValid = isValid,
            fileHashMatches = fileHashMatches,
            signatureMatches = signatureMatches,
            fileName = fileName,
            expectedSha256 = expectedSha256,
            actualSha256 = actualSha256,
            expectedSha512 = expectedSha512,
            actualSha512 = actualSha512,
            signerFingerprint = fp,
            signedAtUtc = signedAtUtc,
            note = note,
            summary = summary
        )
    }

    private fun buildCanonicalPayload(
        fileName: String,
        fileSize: Long,
        sha256Hex: String,
        sha512Hex: String,
        timestampUtc: String,
        note: String
    ): String = "$SIG_DOMAIN$fileName|$fileSize|$sha256Hex|$sha512Hex|$timestampUtc|$note"

    private data class StreamHashes(val sizeBytes: Long, val sha256Hex: String, val sha512Hex: String)

    private fun computeHashes(input: InputStream): StreamHashes {
        val md256 = MessageDigest.getInstance("SHA-256")
        val md512 = MessageDigest.getInstance("SHA-512")
        val buffer = ByteArray(16_384)
        var total = 0L
        var read = input.read(buffer)
        while (read != -1) {
            md256.update(buffer, 0, read)
            md512.update(buffer, 0, read)
            total += read
            read = input.read(buffer)
        }
        return StreamHashes(
            sizeBytes = total,
            sha256Hex = md256.digest().toHexString(),
            sha512Hex = md512.digest().toHexString()
        )
    }

    private fun parsePublicKeyArmor(armored: String): ByteArray {
        val body = armored.trim().lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("-----") && !it.contains(":") }
            .joinToString("")
        val decoded = Base64.decode(body, Base64.NO_WRAP)
        require(decoded.size == 32) { "Invalid Ed25519 public key length." }
        return decoded
    }

    private fun computeFingerprint(pubBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pubBytes)
        return (0 until 8).joinToString(":") { String.format("%02X", digest[it].toInt() and 0xFF) }
    }

    private fun ByteArray.toHexString(): String =
        joinToString("") { String.format("%02x", it.toInt() and 0xFF) }

    private fun utcIsoNow(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }
}
