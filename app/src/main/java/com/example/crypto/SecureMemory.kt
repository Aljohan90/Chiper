package com.example.crypto

import android.content.Context
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.MessageDigest
import java.util.Arrays

/**
 * Utilities for true in-memory zeroization of mutable ByteArray/CharArray buffers,
 * keyfile mixing, and non-reversible visual passphrase fingerprinting.
 */
object SecureMemory {

    private val fingerprintEmojis = listOf(
        "🛡️", "🔑", "⚡", "🌲", "🌊", "🔥", "❄️", "🦅",
        "🧭", "⚓", "💎", "🛰️", "🔐", "🦊", "🦉", "🏔️",
        "🌙", "☀️", "⭐", "🌀", "🧪", "📡", "🪨", "🌿",
        "🐉", "🦁", "🐬", "🦋", "🌋", "🪐", "🔭", "⚖️"
    )

    private const val FINGERPRINT_DOMAIN_SALT = "CIPHERVAULT-VISUAL-CHECKSUM-V1"

    fun zeroize(vararg arrays: ByteArray?) {
        for (arr in arrays) {
            if (arr != null) {
                Arrays.fill(arr, 0.toByte())
            }
        }
    }

    fun zeroizeChars(vararg arrays: CharArray?) {
        for (arr in arrays) {
            if (arr != null) {
                Arrays.fill(arr, '\u0000')
            }
        }
    }

    /**
     * Converts a CharArray directly to UTF-8 ByteArray without creating an immutable String.
     */
    fun charArrayToUtf8Bytes(chars: CharArray): ByteArray {
        val charBuffer = CharBuffer.wrap(chars)
        val byteBuffer: ByteBuffer = Charsets.UTF_8.encode(charBuffer)
        val bytes = ByteArray(byteBuffer.remaining())
        byteBuffer.get(bytes)
        if (byteBuffer.hasArray()) {
            Arrays.fill(byteBuffer.array(), 0.toByte())
        }
        return bytes
    }

    /**
     * Combines passphrase bytes and optional SHA-512 keyfile digest into a unified
     * key material buffer using SHA-512 domain separation, zeroizing temporary arrays.
     */
    fun combinePassphraseAndKeyfile(
        passphrase: CharArray,
        keyfileHash: ByteArray?
    ): ByteArray {
        val passBytes = charArrayToUtf8Bytes(passphrase)
        if (keyfileHash == null || keyfileHash.isEmpty()) {
            return passBytes
        }
        return try {
            val md = MessageDigest.getInstance("SHA-512")
            md.update("CV-2FA-KEYFILE-MIX-V1:".toByteArray(Charsets.UTF_8))
            md.update(passBytes)
            md.update(0.toByte())
            md.update(keyfileHash)
            md.digest()
        } finally {
            zeroize(passBytes)
        }
    }

    /**
     * Computes a streaming SHA-512 digest of a user-selected keyfile URI via ContentResolver.
     */
    fun hashKeyfileUri(context: Context, uri: Uri): Result<ByteArray> = runCatching {
        val md = MessageDigest.getInstance("SHA-512")
        val buffer = ByteArray(8192)
        context.contentResolver.openInputStream(uri)?.use { input ->
            var read = input.read(buffer)
            var total = 0L
            while (read != -1) {
                md.update(buffer, 0, read)
                total += read
                read = input.read(buffer)
            }
            require(total > 0L) { "Selected keyfile is empty." }
        } ?: error("Unable to open selected keyfile.")
        zeroize(buffer)
        md.digest()
    }

    /**
     * Derives a non-reversible visual checksum (4 emojis + 4-char hex tag) from the passphrase
     * so sender & recipient can confirm zero typos without exposing the passphrase.
     */
    fun computePassphraseFingerprint(passphrase: CharArray): Pair<String, String> {
        if (passphrase.isEmpty()) return Pair("", "")
        val passBytes = charArrayToUtf8Bytes(passphrase)
        var digest: ByteArray? = null
        return try {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(FINGERPRINT_DOMAIN_SALT.toByteArray(Charsets.UTF_8))
            md.update(passBytes)
            digest = md.digest()

            val emojis = buildString {
                for (i in 0 until 4) {
                    val idx = (digest[i].toInt() and 0xFF) % fingerprintEmojis.size
                    append(fingerprintEmojis[idx])
                }
            }
            val hex = String.format(
                "%02X%02X",
                digest[4].toInt() and 0xFF,
                digest[5].toInt() and 0xFF
            )
            Pair(emojis, hex)
        } finally {
            zeroize(passBytes, digest)
        }
    }
}
