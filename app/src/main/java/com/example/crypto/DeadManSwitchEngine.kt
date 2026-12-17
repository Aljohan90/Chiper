package com.example.crypto

import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class DeadManConfig(
    val isEnabled: Boolean = false,
    val inactivityDays: Int = 30,
    val lastCheckInMs: Long = 0L,
    val recipientLabel: String = "",
    val sealedPackage: String = ""
)

data class DeadManStatus(
    val isConfigured: Boolean,
    val isTriggered: Boolean,
    val remainingMillis: Long,
    val deadlineUtc: String
)

/**
 * Dead Man's Switch / Timed Recovery Release Engine.
 * Seals a secret recovery payload or Shamir shard under Argon2id inside a self-contained JSON envelope
 * paired with a configurable inactivity deadline.
 */
object DeadManSwitchEngine {

    fun createSealedBundle(
        recoverySecret: String,
        releasePassphrase: CharArray,
        recipientLabel: String,
        inactivityDays: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Result<DeadManConfig> = runCatching {
        require(recoverySecret.isNotBlank()) { "Recovery secret or Shamir share cannot be empty." }
        require(releasePassphrase.isNotEmpty()) { "Release passphrase is required." }

        val days = inactivityDays.coerceIn(1, 365)
        val innerCipher = CryptoEngine.encrypt(
            plaintext = recoverySecret,
            passphrase = releasePassphrase,
            mode = CipherMode.SNOWDEN_PROTOCOL,
            kdfType = KdfType.ARGON2ID
        )

        val deadlineMs = nowMs + days * 86_400_000L
        val bundleJson = JSONObject().apply {
            put("format", "ciphervault-deadman-v1")
            put("recipient", recipientLabel.ifBlank { "Trusted Emergency Contact" })
            put("inactivityDays", days)
            put("armedAtUtc", formatUtc(nowMs))
            put("releaseEligibleAfterUtc", formatUtc(deadlineMs))
            put("releaseEligibleAfterMs", deadlineMs)
            put("encryptedPayload", innerCipher)
        }.toString(2)

        DeadManConfig(
            isEnabled = true,
            inactivityDays = days,
            lastCheckInMs = nowMs,
            recipientLabel = recipientLabel.ifBlank { "Trusted Emergency Contact" },
            sealedPackage = bundleJson
        )
    }

    fun evaluateStatus(config: DeadManConfig, nowMs: Long = System.currentTimeMillis()): DeadManStatus {
        if (!config.isEnabled || config.lastCheckInMs <= 0L) {
            return DeadManStatus(
                isConfigured = false,
                isTriggered = false,
                remainingMillis = 0L,
                deadlineUtc = "Not armed"
            )
        }
        val deadlineMs = config.lastCheckInMs + (config.inactivityDays.coerceAtLeast(1) * 86_400_000L)
        val remaining = (deadlineMs - nowMs).coerceAtLeast(0L)
        return DeadManStatus(
            isConfigured = true,
            isTriggered = nowMs >= deadlineMs,
            remainingMillis = remaining,
            deadlineUtc = formatUtc(deadlineMs)
        )
    }

    fun formatRemainingDuration(remainingMs: Long): String {
        if (remainingMs <= 0L) return "EXPIRED — RELEASE ELIGIBLE"
        val totalMin = remainingMs / 60_000L
        val days = totalMin / (60 * 24)
        val hours = (totalMin / 60) % 24
        val mins = totalMin % 60
        return "${days}d ${hours}h ${mins}m remaining"
    }

    private fun formatUtc(ms: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(ms))
    }
}
