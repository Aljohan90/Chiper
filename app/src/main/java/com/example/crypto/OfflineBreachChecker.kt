package com.example.crypto

import android.content.Context
import com.example.R
import java.nio.ByteBuffer
import java.security.MessageDigest

data class BreachCheckResult(
    val isCompromised: Boolean,
    val bloomLoaded: Boolean,
    val reasons: List<String>,
    val summary: String
)

/**
 * 100% offline compromised-password checker powered by a precomputed SHA-256 Bloom Filter
 * bundled in res/raw/breach_bloom.bin plus instant structural dictionary checks.
 * Never transmits plaintext or partial hashes over any network.
 */
object OfflineBreachChecker {

    @Volatile
    private var bloomBytes: ByteArray? = null

    private val highRiskSubstrings = listOf(
        "password", "qwerty", "letmein", "123456", "admin123", "p@ssw0rd",
        "iloveyou", "trustno1", "sunshine", "dragon", "master", "welcome"
    )

    fun initialize(context: Context) {
        if (bloomBytes != null) return
        synchronized(this) {
            if (bloomBytes == null) {
                runCatching {
                    context.resources.openRawResource(R.raw.breach_bloom).use { it.readBytes() }
                }.onSuccess { bytes ->
                    if (bytes.isNotEmpty()) {
                        bloomBytes = bytes
                    }
                }
            }
        }
    }

    fun check(password: CharArray, context: Context? = null): BreachCheckResult {
        if (context != null) initialize(context)
        if (password.isEmpty()) {
            return BreachCheckResult(
                isCompromised = false,
                bloomLoaded = bloomBytes != null,
                reasons = emptyList(),
                summary = "Enter a passphrase to test against the offline breach Bloom filter."
            )
        }

        val text = String(password)
        val lower = text.lowercase()
        val reasons = mutableListOf<String>()

        var bloomMatch = false
        val filter = bloomBytes
        if (filter != null && filter.isNotEmpty()) {
            bloomMatch = matchesBloom(text.toByteArray(Charsets.UTF_8), filter) ||
                matchesBloom(lower.toByteArray(Charsets.UTF_8), filter)
            if (bloomMatch) {
                reasons += "Matched known leaked password in offline Bloom filter corpus."
            }
        }

        if (highRiskSubstrings.any { lower.contains(it) }) {
            reasons += "Contains high-frequency breached baseword."
        }

        if (text.length in 1..7 && text.all { it.isDigit() }) {
            reasons += "Short numeric PIN matches brute-force dictionary lists."
        }

        val isCompromised = bloomMatch || reasons.isNotEmpty()
        val summary = if (isCompromised) {
            "EXPOSED / UNSAFE: Do not use for sensitive encryption."
        } else {
            "CLEAR: No matches in local breach Bloom filter corpus."
        }

        return BreachCheckResult(
            isCompromised = isCompromised,
            bloomLoaded = filter != null,
            reasons = reasons.distinct(),
            summary = summary
        )
    }

    fun checkString(password: String, context: Context? = null): BreachCheckResult {
        val chars = password.toCharArray()
        return try {
            check(chars, context)
        } finally {
            SecureMemory.zeroizeChars(chars)
        }
    }

    private fun matchesBloom(inputBytes: ByteArray, filter: ByteArray): Boolean {
        val digest = MessageDigest.getInstance("SHA-256").digest(inputBytes)
        val totalBits = filter.size.toLong() * 8L
        val buf = ByteBuffer.wrap(digest)
        for (k in 0 until 4) {
            val unsignedInt = buf.int.toLong() and 0xFFFFFFFFL
            val bitIndex = (unsignedInt % totalBits).toInt()
            val byteIdx = bitIndex ushr 3
            val bitMask = 1 shl (bitIndex and 7)
            if ((filter[byteIdx].toInt() and bitMask) == 0) {
                return false
            }
        }
        return true
    }
}
