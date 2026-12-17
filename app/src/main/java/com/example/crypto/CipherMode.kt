package com.example.crypto

enum class CipherMode(
    val title: String,
    val subtitle: String,
    val kdfRounds: Int,
    val kdfAlgorithm: String,
    val saltLength: Int,
    val description: String
) {
    AES_256_GCM(
        title = "AES-256-GCM",
        subtitle = "Standard Military Grade",
        kdfRounds = 100_000,
        kdfAlgorithm = "PBKDF2WithHmacSHA256",
        saltLength = 16,
        description = "Hardware-accelerated authenticated Galois/Counter Mode with Argon2id or PBKDF2 key derivation. Compact format."
    ),
    SNOWDEN_PROTOCOL(
        title = "Snowden Protocol",
        subtitle = "NSA Leaks / GPG Armor Spec",
        kdfRounds = 250_000,
        kdfAlgorithm = "PBKDF2WithHmacSHA512",
        saltLength = 32,
        description = "Edward Snowden defense standard: Memory-hard Argon2id (48 MiB) or 250k PBKDF2-SHA512, AES-256-GCM authenticated data, HMAC seal, and ASCII Armor."
    );

    companion object {
        fun detectMode(payload: String): CipherMode {
            val trimmed = payload.trim()
            return when {
                trimmed.contains("BEGIN PRIVACY VAULT SECURE PAYLOAD") ||
                    trimmed.contains("Snowden-Spec") ||
                    trimmed.contains("-----BEGIN PGP") -> SNOWDEN_PROTOCOL
                else -> AES_256_GCM
            }
        }

        fun detectKdf(payload: String): KdfType {
            val trimmed = payload.trim()
            return when {
                trimmed.startsWith("CV2:GCM:ARGON2ID:") -> KdfType.ARGON2ID
                trimmed.contains("KDF: ARGON2ID") -> KdfType.ARGON2ID
                trimmed.startsWith("CV1:GCM:") || trimmed.contains("PBKDF2") -> KdfType.PBKDF2
                else -> KdfType.ARGON2ID
            }
        }

        fun requiresKeyfile(payload: String): Boolean {
            val trimmed = payload.trim()
            if (trimmed.startsWith("CV2:GCM:")) {
                val parts = trimmed.split(":")
                if (parts.size >= 5 && parts[3] == "KF1") return true
            }
            if (trimmed.contains("Keyfile: Required")) return true
            return false
        }

        fun detectExpirationMs(payload: String): Long? {
            val trimmed = payload.trim()
            if (trimmed.startsWith("CV2:GCM:")) {
                val parts = trimmed.split(":")
                if (parts.size >= 6) {
                    val exp = parts[4].toLongOrNull() ?: 0L
                    return if (exp > 0L) exp else null
                }
            }
            for (line in trimmed.lines()) {
                val t = line.trim()
                if (t.startsWith("Expires:")) {
                    val exp = t.substringAfter("Expires:").trim().toLongOrNull() ?: 0L
                    return if (exp > 0L) exp else null
                }
            }
            return null
        }
    }
}
