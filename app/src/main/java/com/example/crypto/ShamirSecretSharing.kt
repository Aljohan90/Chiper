package com.example.crypto

import android.util.Base64
import java.security.SecureRandom

/**
 * Shamir's Secret Sharing over GF(2^8) using AES/Rijndael irreducible polynomial 0x11B.
 * Splits a sensitive passphrase into N shares where any K shares reconstruct the exact passphrase,
 * while K-1 shares reveal zero mathematical information.
 *
 * Share wire format: CV-SSS1:<k>:<x_index>:<base64_y_bytes>:<checksum_hex>
 */
object ShamirSecretSharing {
    private const val SHARE_PREFIX = "CV-SSS1"
    private const val GF_POLY = 0x11B
    private val random = SecureRandom()

    private val expTable = IntArray(512)
    private val logTable = IntArray(256)

    init {
        // Generator 0x03 is primitive for Rijndael polynomial x^8 + x^4 + x^3 + x + 1 (0x11B)
        var x = 1
        for (i in 0 until 255) {
            expTable[i] = x
            expTable[i + 255] = x
            logTable[x] = i
            x = gfMulSlow(x, 3)
        }
    }

    fun splitSecret(
        secret: String,
        totalShares: Int,
        threshold: Int
    ): Result<List<String>> = runCatching {
        val secretBytes = secret.toByteArray(Charsets.UTF_8)
        try {
            splitBytes(secretBytes, totalShares, threshold)
        } finally {
            SecureMemory.zeroize(secretBytes)
        }
    }

    fun splitBytes(
        secret: ByteArray,
        totalShares: Int,
        threshold: Int
    ): List<String> {
        require(secret.isNotEmpty()) { "Secret passphrase cannot be empty." }
        require(threshold in 2..totalShares) { "Threshold K must be between 2 and N ($totalShares)." }
        require(totalShares <= 16) { "Maximum supported shares is 16." }

        val sharePayloads = Array(totalShares) { ByteArray(secret.size) }
        val coeffs = IntArray(threshold)

        try {
            for (byteIdx in secret.indices) {
                coeffs[0] = secret[byteIdx].toInt() and 0xFF
                for (c in 1 until threshold) {
                    coeffs[c] = random.nextInt(256)
                }

                for (shareIdx in 0 until totalShares) {
                    val x = shareIdx + 1 // 1-indexed non-zero evaluation points
                    var y = 0
                    // Horner's method: P(x) = a_{k-1} x^{k-1} + ... + a_0
                    for (c in threshold - 1 downTo 0) {
                        y = gfMul(y, x) xor coeffs[c]
                    }
                    sharePayloads[shareIdx][byteIdx] = y.toByte()
                }
            }

            return (0 until totalShares).map { idx ->
                val x = idx + 1
                val b64 = Base64.encodeToString(sharePayloads[idx], Base64.NO_WRAP)
                val body = "$SHARE_PREFIX:$threshold:$x:$b64"
                val crc8 = computeCrc8(body)
                "$body:$crc8"
            }
        } finally {
            coeffs.fill(0)
            sharePayloads.forEach { SecureMemory.zeroize(it) }
        }
    }

    fun combineShares(rawShares: List<String>): Result<String> = runCatching {
        val parsed = rawShares
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { parseShare(it) }

        require(parsed.isNotEmpty()) { "Paste at least two valid CipherVault shares." }
        val threshold = parsed.first().threshold
        val length = parsed.first().bytes.size

        require(parsed.all { it.threshold == threshold }) {
            "Shares belong to mismatched threshold schemes."
        }
        require(parsed.all { it.bytes.size == length }) {
            "Shares have mismatched payload lengths (from different secrets)."
        }

        val distinctShares = parsed.distinctBy { it.xIndex }.take(threshold)
        require(distinctShares.size >= threshold) {
            "Need at least $threshold distinct shares (currently have ${distinctShares.size})."
        }

        val result = ByteArray(length)
        try {
            // Precompute Lagrange basis coefficients evaluated at x = 0:
            // L_i(0) = prod_{j != i} (0 - x_j) / (x_i - x_j) = prod_{j != i} x_j / (x_i xor x_j)
            val lagrangeAtZero = IntArray(distinctShares.size)
            for (i in distinctShares.indices) {
                var num = 1
                var den = 1
                val xi = distinctShares[i].xIndex
                for (j in distinctShares.indices) {
                    if (i == j) continue
                    val xj = distinctShares[j].xIndex
                    num = gfMul(num, xj)
                    den = gfMul(den, xi xor xj)
                }
                lagrangeAtZero[i] = gfDiv(num, den)
            }

            for (byteIdx in 0 until length) {
                var acc = 0
                for (i in distinctShares.indices) {
                    val yi = distinctShares[i].bytes[byteIdx].toInt() and 0xFF
                    acc = acc xor gfMul(yi, lagrangeAtZero[i])
                }
                result[byteIdx] = acc.toByte()
            }
            String(result, Charsets.UTF_8)
        } finally {
            SecureMemory.zeroize(result)
            parsed.forEach { SecureMemory.zeroize(it.bytes) }
        }
    }

    private data class ParsedShare(
        val threshold: Int,
        val xIndex: Int,
        val bytes: ByteArray
    )

    private fun parseShare(raw: String): ParsedShare {
        val parts = raw.split(":")
        require(parts.size == 5 && parts[0] == SHARE_PREFIX) {
            "Invalid share format. Expected $SHARE_PREFIX:<k>:<x>:<data>:<crc>."
        }
        val body = "${parts[0]}:${parts[1]}:${parts[2]}:${parts[3]}"
        val expectedCrc = computeCrc8(body)
        require(parts[4].equals(expectedCrc, ignoreCase = true)) {
            "Share #${parts[2]} failed integrity checksum (possible typo)."
        }
        val k = parts[1].toIntOrNull() ?: error("Invalid threshold in share.")
        val x = parts[2].toIntOrNull() ?: error("Invalid index in share.")
        require(x in 1..255 && k in 2..16) { "Share parameters out of range." }
        val bytes = try {
            Base64.decode(parts[3], Base64.NO_WRAP)
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid Base64 data in share #$x.")
        }
        require(bytes.isNotEmpty()) { "Share #$x payload cannot be empty." }
        return ParsedShare(k, x, bytes)
    }

    private fun computeCrc8(text: String): String {
        var crc = 0xA5
        for (b in text.toByteArray(Charsets.UTF_8)) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return String.format("%02X", crc)
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return expTable[(logTable[a] + logTable[b]) % 255]
    }

    private fun gfDiv(a: Int, b: Int): Int {
        require(b != 0) { "Duplicate share index detected." }
        if (a == 0) return 0
        val diff = (logTable[a] - logTable[b] + 255) % 255
        return expTable[diff]
    }

    private fun gfMulSlow(aVal: Int, bVal: Int): Int {
        var a = aVal
        var b = bVal
        var res = 0
        while (b > 0) {
            if ((b and 1) != 0) res = res xor a
            a = a shl 1
            if ((a and 0x100) != 0) a = a xor GF_POLY
            b = b ushr 1
        }
        return res and 0xFF
    }
}
