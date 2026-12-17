package com.example.crypto

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class DecryptedFileInfo(
    val originalFileName: String,
    val totalBytesWritten: Long,
    val kdfType: KdfType
)

/**
 * Streaming chunked AES-256-GCM file and photo encryptor (.cvfile format).
 * Each 64 KB chunk uses a distinct deterministic nonce derived from a random 8-byte prefix + 4-byte chunk counter,
 * and binds chunk index + final-chunk flag in GCM AAD to prevent reordering or truncation attacks.
 */
object FileCryptoEngine {
    private const val MAGIC = 0x43564631 // "CVF1"
    private const val VERSION = 1
    private const val CHUNK_SIZE = 64 * 1024
    private const val SALT_LEN = 16
    private const val NONCE_PREFIX_LEN = 8
    private const val GCM_TAG_BITS = 128

    fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "file" } ?: "file"
    }

    fun encryptUri(
        context: Context,
        sourceUri: Uri,
        destUri: Uri,
        passphrase: CharArray,
        kdfType: KdfType = KdfType.ARGON2ID,
        keyfileHash: ByteArray? = null,
        scrubMetadataBeforeEncrypt: Boolean = false
    ): Result<String> = runCatching {
        val originalName = resolveDisplayName(context, sourceUri)
        val output = context.contentResolver.openOutputStream(destUri)
            ?: error("Unable to open destination file for writing.")

        if (scrubMetadataBeforeEncrypt) {
            val scrubResult = MetadataEngine.scrubUri(context, sourceUri).getOrThrow()
            try {
                output.use { dst ->
                    encryptStream(
                        input = ByteArrayInputStream(scrubResult.cleanBytes),
                        output = dst,
                        originalFileName = originalName,
                        passphrase = passphrase,
                        kdfType = kdfType,
                        keyfileHash = keyfileHash
                    )
                }
            } finally {
                SecureMemory.zeroize(scrubResult.cleanBytes)
            }
            return@runCatching if (scrubResult.removedCount > 0) {
                "$originalName (${scrubResult.removedCount} metadata tag(s) scrubbed)"
            } else {
                "$originalName (metadata verified clean)"
            }
        }

        val input = context.contentResolver.openInputStream(sourceUri)
            ?: error("Unable to open selected source file.")

        input.use { src ->
            output.use { dst ->
                encryptStream(
                    input = src,
                    output = dst,
                    originalFileName = originalName,
                    passphrase = passphrase,
                    kdfType = kdfType,
                    keyfileHash = keyfileHash
                )
            }
        }
        originalName
    }

    fun decryptUri(
        context: Context,
        sourceUri: Uri,
        destUri: Uri,
        passphrase: CharArray,
        keyfileHash: ByteArray? = null
    ): Result<DecryptedFileInfo> = runCatching {
        val input = context.contentResolver.openInputStream(sourceUri)
            ?: error("Unable to open encrypted .cvfile.")
        val output = context.contentResolver.openOutputStream(destUri)
            ?: error("Unable to open destination file for writing.")

        input.use { src ->
            output.use { dst ->
                decryptStream(
                    input = src,
                    output = dst,
                    passphrase = passphrase,
                    keyfileHash = keyfileHash
                )
            }
        }
    }

    fun encryptStream(
        input: InputStream,
        output: OutputStream,
        originalFileName: String,
        passphrase: CharArray,
        kdfType: KdfType = KdfType.ARGON2ID,
        keyfileHash: ByteArray? = null
    ) {
        if (passphrase.isEmpty()) throw CryptoException.EmptyInput()

        val salt = CryptoEngine.generateRandomBytes(SALT_LEN)
        val noncePrefix = CryptoEngine.generateRandomBytes(NONCE_PREFIX_LEN)
        val requiresKeyfile = keyfileHash != null && keyfileHash.isNotEmpty()
        val keyMaterial = SecureMemory.combinePassphraseAndKeyfile(passphrase, keyfileHash)

        var derivedKey: ByteArray? = null
        val chunkBuffer = ByteArray(CHUNK_SIZE)
        try {
            derivedKey = deriveFileKey(kdfType, keyMaterial, salt)
            val secretKey = SecretKeySpec(derivedKey, "AES")

            val dos = DataOutputStream(output)
            dos.writeInt(MAGIC)
            dos.writeByte(VERSION)
            dos.writeByte(if (kdfType == KdfType.ARGON2ID) 1 else 2)
            dos.writeByte(if (requiresKeyfile) 1 else 0)
            dos.write(salt)
            dos.write(noncePrefix)

            // Encrypt original filename as chunk 0 metadata so filename stays private
            val metaPlain = originalFileName.toByteArray(Charsets.UTF_8)
            val metaCipher = encryptChunk(secretKey, noncePrefix, 0, isFinal = false, metaPlain)
            dos.writeInt(metaCipher.size)
            dos.write(metaCipher)

            var chunkIndex = 1
            var pendingLen = readFullChunk(input, chunkBuffer)
            if (pendingLen == 0) {
                // Empty file -> single empty final chunk
                val emptyCipher = encryptChunk(secretKey, noncePrefix, chunkIndex, isFinal = true, ByteArray(0))
                dos.writeInt(emptyCipher.size)
                dos.write(emptyCipher)
            } else {
                val nextBuffer = ByteArray(CHUNK_SIZE)
                try {
                    while (pendingLen > 0) {
                        val nextLen = readFullChunk(input, nextBuffer)
                        val isFinal = nextLen == 0
                        val encryptedChunk = encryptChunk(
                            key = secretKey,
                            noncePrefix = noncePrefix,
                            chunkIndex = chunkIndex,
                            isFinal = isFinal,
                            plain = chunkBuffer,
                            plainLen = pendingLen
                        )
                        dos.writeInt(encryptedChunk.size)
                        dos.write(encryptedChunk)

                        if (isFinal) break
                        System.arraycopy(nextBuffer, 0, chunkBuffer, 0, nextLen)
                        pendingLen = nextLen
                        chunkIndex++
                    }
                } finally {
                    SecureMemory.zeroize(nextBuffer)
                }
            }
            dos.flush()
        } finally {
            SecureMemory.zeroize(chunkBuffer, keyMaterial, derivedKey)
        }
    }

    fun decryptStream(
        input: InputStream,
        output: OutputStream,
        passphrase: CharArray,
        keyfileHash: ByteArray? = null
    ): DecryptedFileInfo {
        if (passphrase.isEmpty()) throw CryptoException.EmptyInput()
        val dis = DataInputStream(input)
        val magic = dis.readInt()
        if (magic != MAGIC) {
            throw CryptoException.CorruptedPayload("Not a valid CipherVault encrypted file (.cvfile).")
        }
        val version = dis.readUnsignedByte()
        if (version != VERSION) {
            throw CryptoException.CorruptedPayload("Unsupported .cvfile format version: $version")
        }
        val kdfByte = dis.readUnsignedByte()
        val kdfType = if (kdfByte == 1) KdfType.ARGON2ID else KdfType.PBKDF2
        val requiresKeyfile = dis.readUnsignedByte() == 1
        if (requiresKeyfile && (keyfileHash == null || keyfileHash.isEmpty())) {
            throw CryptoException.KeyfileRequired()
        }

        val salt = ByteArray(SALT_LEN)
        dis.readFully(salt)
        val noncePrefix = ByteArray(NONCE_PREFIX_LEN)
        dis.readFully(noncePrefix)

        val keyMaterial = SecureMemory.combinePassphraseAndKeyfile(
            passphrase,
            if (requiresKeyfile) keyfileHash else null
        )
        var derivedKey: ByteArray? = null

        try {
            derivedKey = deriveFileKey(kdfType, keyMaterial, salt)
            val secretKey = SecretKeySpec(derivedKey, "AES")

            // Chunk 0: encrypted filename
            val metaLen = dis.readInt()
            if (metaLen <= 0 || metaLen > 16 * 1024) {
                throw CryptoException.CorruptedPayload("Corrupted encrypted file header.")
            }
            val metaCipher = ByteArray(metaLen)
            dis.readFully(metaCipher)
            val metaPlain = decryptChunk(secretKey, noncePrefix, 0, isFinal = false, metaCipher)
            val originalName = String(metaPlain, Charsets.UTF_8)
            SecureMemory.zeroize(metaPlain)

            var chunkIndex = 1
            var totalBytes = 0L
            while (true) {
                val len = dis.readInt()
                if (len <= 0 || len > CHUNK_SIZE + 1024) {
                    throw CryptoException.CorruptedPayload("Invalid encrypted chunk size.")
                }
                val cipherChunk = ByteArray(len)
                dis.readFully(cipherChunk)

                // Try non-final first; if tag fails, check final flag
                val (plain, isFinal) = try {
                    Pair(decryptChunk(secretKey, noncePrefix, chunkIndex, isFinal = false, cipherChunk), false)
                } catch (_: AEADBadTagException) {
                    Pair(decryptChunk(secretKey, noncePrefix, chunkIndex, isFinal = true, cipherChunk), true)
                }

                try {
                    if (plain.isNotEmpty()) {
                        output.write(plain)
                        totalBytes += plain.size
                    }
                } finally {
                    SecureMemory.zeroize(plain)
                }

                if (isFinal) break
                chunkIndex++
            }
            output.flush()
            return DecryptedFileInfo(
                originalFileName = originalName,
                totalBytesWritten = totalBytes,
                kdfType = kdfType
            )
        } catch (e: CryptoException) {
            throw e
        } catch (_: AEADBadTagException) {
            throw CryptoException.InvalidPassphrase("Authentication failed: invalid passphrase, missing keyfile, or tampered file.")
        } finally {
            SecureMemory.zeroize(keyMaterial, derivedKey)
        }
    }

    /**
     * Convenience helper for in-memory ByteArray round trips and unit tests.
     */
    fun encryptBytes(
        data: ByteArray,
        originalFileName: String,
        passphrase: CharArray,
        kdfType: KdfType = KdfType.ARGON2ID,
        keyfileHash: ByteArray? = null
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        encryptStream(
            input = ByteArrayInputStream(data),
            output = baos,
            originalFileName = originalFileName,
            passphrase = passphrase,
            kdfType = kdfType,
            keyfileHash = keyfileHash
        )
        return baos.toByteArray()
    }

    fun decryptBytes(
        encryptedBytes: ByteArray,
        passphrase: CharArray,
        keyfileHash: ByteArray? = null
    ): Pair<DecryptedFileInfo, ByteArray> {
        val baos = ByteArrayOutputStream()
        val info = decryptStream(
            input = ByteArrayInputStream(encryptedBytes),
            output = baos,
            passphrase = passphrase,
            keyfileHash = keyfileHash
        )
        return Pair(info, baos.toByteArray())
    }

    private fun deriveFileKey(kdfType: KdfType, keyMaterial: ByteArray, salt: ByteArray): ByteArray =
        when (kdfType) {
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

    private fun readFullChunk(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read == -1) break
            total += read
        }
        return total
    }

    private fun encryptChunk(
        key: SecretKeySpec,
        noncePrefix: ByteArray,
        chunkIndex: Int,
        isFinal: Boolean,
        plain: ByteArray,
        plainLen: Int = plain.size
    ): ByteArray {
        val iv = buildChunkIv(noncePrefix, chunkIndex)
        val aad = buildChunkAad(chunkIndex, isFinal)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(plain, 0, plainLen)
    }

    private fun decryptChunk(
        key: SecretKeySpec,
        noncePrefix: ByteArray,
        chunkIndex: Int,
        isFinal: Boolean,
        cipherBytes: ByteArray
    ): ByteArray {
        val iv = buildChunkIv(noncePrefix, chunkIndex)
        val aad = buildChunkAad(chunkIndex, isFinal)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(cipherBytes)
    }

    private fun buildChunkIv(noncePrefix: ByteArray, chunkIndex: Int): ByteArray =
        ByteBuffer.allocate(NONCE_PREFIX_LEN + 4)
            .put(noncePrefix)
            .putInt(chunkIndex)
            .array()

    private fun buildChunkAad(chunkIndex: Int, isFinal: Boolean): ByteArray =
        ByteBuffer.allocate(9)
            .putInt(MAGIC)
            .putInt(chunkIndex)
            .put(if (isFinal) 1.toByte() else 0.toByte())
            .array()
}
