package com.example.crypto

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate600
import kotlin.math.ln
import kotlin.math.roundToInt

enum class StrengthLevel(
    val label: String,
    val color: Color,
    val progress: Float
) {
    EMPTY("No Passphrase", Slate600, 0.0f),
    WEAK("Vulnerable", Rose500, 0.25f),
    MODERATE("Fair", Amber400, 0.50f),
    STRONG("Robust", Cyan400, 0.75f),
    SNOWDEN_GRADE("NSA / Snowden-Proof", Emerald500, 1.0f)
}

data class PasswordStrength(
    val entropyBits: Int,
    val level: StrengthLevel,
    val advice: String
) {
    companion object {
        fun evaluate(password: String): PasswordStrength {
            if (password.isEmpty()) {
                return PasswordStrength(0, StrengthLevel.EMPTY, "Enter a strong password or generate one.")
            }

            var poolSize = 0
            if (password.any { it.isLowerCase() }) poolSize += 26
            if (password.any { it.isUpperCase() }) poolSize += 26
            if (password.any { it.isDigit() }) poolSize += 10
            if (password.any { !it.isLetterOrDigit() }) poolSize += 33

            val words = password.split(Regex("[-_\\s]+")).filter { it.length >= 3 }
            val isDiceware = words.size >= 4
            val bitsPerWord = ln(PassphraseGenerator.getWordlistSize().coerceAtLeast(64).toDouble()) / ln(2.0)

            val entropy: Double = if (isDiceware) {
                words.size * bitsPerWord
            } else {
                if (poolSize == 0) 1.0 else password.length * (ln(poolSize.toDouble()) / ln(2.0))
            }

            val bits = entropy.roundToInt()

            val level = when {
                bits < 35 -> StrengthLevel.WEAK
                bits < 60 -> StrengthLevel.MODERATE
                bits < 80 -> StrengthLevel.STRONG
                else -> StrengthLevel.SNOWDEN_GRADE
            }

            val advice = when (level) {
                StrengthLevel.EMPTY -> "Passphrase required."
                StrengthLevel.WEAK -> "Too short or predictable. Vulnerable to fast dictionary attacks."
                StrengthLevel.MODERATE -> "Acceptable for low-risk notes. Add special characters or more words."
                StrengthLevel.STRONG -> "High entropy. Resistant to offline brute-force attempts."
                StrengthLevel.SNOWDEN_GRADE -> "Optimal cryptographic defense with memory-hard Argon2id resistance."
            }

            return PasswordStrength(bits, level, advice)
        }
    }
}
