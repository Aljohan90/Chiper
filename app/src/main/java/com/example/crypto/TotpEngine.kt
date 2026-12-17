package com.example.crypto

import android.net.Uri
import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.pow

data class ParsedOtpAuth(
    val issuer: String,
    val accountName: String,
    val secretBase32: String,
    val algorithm: String,
    val digits: Int,
    val periodSeconds: Int,
    val isHotp: Boolean,
    val initialCounter: Long
)

/**
 * Pure RFC 4226 (HOTP) and RFC 6238 (TOTP) 2FA Authenticator engine.
 * Supports SHA1, SHA256, SHA512 HMAC, 6-to-8 digit codes, and otpauth:// QR URI parsing.
 */
object TotpEngine {

    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun generateTotpCode(
        secretBase32: String,
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Int = 30,
        digits: Int = 6,
        algorithm: String = "SHA1"
    ): Result<String> = runCatching {
        val safePeriod = periodSeconds.coerceIn(10, 120)
        val counter = (timeMillis / 1000L) / safePeriod.toLong()
        generateHotpCode(secretBase32, counter, digits, algorithm).getOrThrow()
    }

    fun generateHotpCode(
        secretBase32: String,
        counter: Long,
        digits: Int = 6,
        algorithm: String = "SHA1"
    ): Result<String> = runCatching {
        val keyBytes = decodeBase32(secretBase32)
        require(keyBytes.isNotEmpty()) { "Base32 secret key cannot be empty." }

        val jcaAlgo = when (algorithm.uppercase()) {
            "SHA256", "HMACSHA256" -> "HmacSHA256"
            "SHA512", "HMACSHA512" -> "HmacSHA512"
            else -> "HmacSHA1"
        }

        try {
            val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()
            val mac = Mac.getInstance(jcaAlgo)
            mac.init(SecretKeySpec(keyBytes, jcaAlgo))
            val hmac = mac.doFinal(counterBytes)

            val offset = hmac[hmac.size - 1].toInt() and 0x0F
            val binary =
                ((hmac[offset].toInt() and 0x7F) shl 24) or
                    ((hmac[offset + 1].toInt() and 0xFF) shl 16) or
                    ((hmac[offset + 2].toInt() and 0xFF) shl 8) or
                    (hmac[offset + 3].toInt() and 0xFF)

            val safeDigits = digits.coerceIn(6, 8)
            val modulo = 10.0.pow(safeDigits.toDouble()).toInt()
            val code = binary % modulo
            code.toString().padStart(safeDigits, '0')
        } finally {
            SecureMemory.zeroize(keyBytes)
        }
    }

    fun remainingSeconds(
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Int = 30
    ): Int {
        val safePeriod = periodSeconds.coerceIn(10, 120)
        val elapsedInWindow = ((timeMillis / 1000L) % safePeriod).toInt()
        return safePeriod - elapsedInWindow
    }

    fun progressFraction(
        timeMillis: Long = System.currentTimeMillis(),
        periodSeconds: Int = 30
    ): Float {
        val safePeriod = periodSeconds.coerceIn(10, 120)
        val rem = remainingSeconds(timeMillis, safePeriod)
        return (rem.toFloat() / safePeriod.toFloat()).coerceIn(0f, 1f)
    }

    fun normalizeBase32(raw: String): String {
        val cleaned = raw.trim().uppercase().replace("=", "").replace(Regex("[\\s-]+"), "")
        require(cleaned.isNotEmpty() && cleaned.all { it in BASE32_ALPHABET }) {
            "Secret must be valid Base32 characters (A-Z, 2-7)."
        }
        return cleaned
    }

    fun decodeBase32(base32: String): ByteArray {
        val clean = normalizeBase32(base32)
        val out = ByteArray((clean.length * 5) / 8)
        var buffer = 0
        var bitsLeft = 0
        var outIndex = 0
        for (ch in clean) {
            val value = BASE32_ALPHABET.indexOf(ch)
            if (value < 0) continue
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIndex < out.size) {
                    out[outIndex++] = ((buffer ushr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        return if (outIndex == out.size) out else out.copyOf(outIndex)
    }

    fun parseOtpAuthUri(uriString: String): Result<ParsedOtpAuth> = runCatching {
        val trimmed = uriString.trim()
        require(trimmed.startsWith("otpauth://", ignoreCase = true)) {
            "Not a valid otpauth:// URI."
        }
        val uri = Uri.parse(trimmed)
        val type = uri.host?.lowercase() ?: "totp"
        require(type == "totp" || type == "hotp") { "Unsupported OTP type: $type" }

        val rawLabel = uri.path?.removePrefix("/")?.trim().orEmpty()
        val labelParts = rawLabel.split(":", limit = 2)
        val labelIssuer = if (labelParts.size == 2) labelParts[0].trim() else ""
        val accountName = if (labelParts.size == 2) labelParts[1].trim() else rawLabel.ifBlank { "Account" }

        val paramIssuer = uri.getQueryParameter("issuer")?.trim().orEmpty()
        val issuer = paramIssuer.ifBlank { labelIssuer }.ifBlank { "Service" }
        val secretRaw = uri.getQueryParameter("secret")
            ?: error("Missing 'secret' parameter in otpauth URI.")
        val secretClean = normalizeBase32(secretRaw)

        val algo = uri.getQueryParameter("algorithm")?.uppercase()?.takeIf {
            it == "SHA1" || it == "SHA256" || it == "SHA512"
        } ?: "SHA1"
        val digits = uri.getQueryParameter("digits")?.toIntOrNull()?.coerceIn(6, 8) ?: 6
        val period = uri.getQueryParameter("period")?.toIntOrNull()?.coerceIn(10, 120) ?: 30
        val counter = uri.getQueryParameter("counter")?.toLongOrNull() ?: 0L

        ParsedOtpAuth(
            issuer = issuer,
            accountName = accountName,
            secretBase32 = secretClean,
            algorithm = algo,
            digits = digits,
            periodSeconds = period,
            isHotp = type == "hotp",
            initialCounter = counter
        )
    }
}
