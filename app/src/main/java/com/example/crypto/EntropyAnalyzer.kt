package com.example.crypto

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate600
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

enum class CrackKdfMode(val label: String, val subtitle: String) {
    ARGON2ID("Argon2id (48 MiB)", "CipherVault default memory-hard KDF"),
    FAST_HASH("Fast Hash / SHA-256", "Unsalted high-speed GPU/ASIC baseline")
}

enum class NsaClassification(
    val label: String,
    val badge: String,
    val color: Color,
    val summary: String,
    val progress: Float
) {
    EMPTY(
        label = "Awaiting Input",
        badge = "IDLE",
        color = Slate600,
        summary = "Enter or generate a secret passphrase for live cryptanalysis.",
        progress = 0.0f
    ),
    CRITICAL(
        label = "Trivial / Compromised",
        badge = "F-TIER",
        color = Rose500,
        summary = "Fails immediately against automated dictionaries and commodity GPUs.",
        progress = 0.14f
    ),
    VULNERABLE(
        label = "Weak / GPU-Crackable",
        badge = "D-TIER",
        color = Rose500,
        summary = "Insufficient entropy against multi-GPU cloud cracking rigs.",
        progress = 0.32f
    ),
    MODERATE(
        label = "Fair / Short-Term",
        badge = "C-TIER",
        color = Amber400,
        summary = "Resists casual guessing under Argon2id, but exposed to sustained clusters.",
        progress = 0.54f
    ),
    ROBUST(
        label = "Robust / Offline-Safe",
        badge = "B-TIER",
        color = Cyan400,
        summary = "Strong protection against commercial multi-GPU cracking rigs.",
        progress = 0.74f
    ),
    NSA_PROOF(
        label = "NSA / Snowden-Proof",
        badge = "A-TIER",
        color = Emerald400,
        summary = "Exceeds 80-bit Argon2id threshold against nation-state adversaries.",
        progress = 0.90f
    ),
    QUANTUM_HARDENED(
        label = "Post-Quantum Hardened",
        badge = "S-TIER",
        color = Emerald500,
        summary = "Exceeds 128 effective bits; remains infeasible even with Grover speedup.",
        progress = 1.0f
    )
}

enum class CharSpectrumClass(val label: String, val color: Color) {
    LOWERCASE("Lower", Cyan400),
    UPPERCASE("Upper", Emerald400),
    DIGIT("Digit", Amber400),
    SYMBOL("Symbol", Emerald500),
    WEAKENED("Pattern/Repeat", Rose500)
}

data class AdversaryCrackEstimate(
    val tierName: String,
    val hardwareSpec: String,
    val rateLabel: String,
    val timeToCrack: String,
    val log10Seconds: Double,
    val defenseRatio: Float
)

data class EntropyReport(
    val length: Int,
    val uniqueChars: Int,
    val effectiveEntropyBits: Double,
    val shannonEntropyBits: Double,
    val rawKeyspaceBits: Double,
    val penaltyBits: Double,
    val quantumGroverBits: Double,
    val classification: NsaClassification,
    val isDicewareDetected: Boolean,
    val dicewareWordCount: Int,
    val charClassesUsed: Int,
    val poolSize: Int,
    val keyspaceSciNotation: String,
    val warnings: List<String>,
    val spectrumTokens: List<Pair<Char, CharSpectrumClass>>,
    val argon2Estimates: List<AdversaryCrackEstimate>,
    val fastHashEstimates: List<AdversaryCrackEstimate>
)

object EntropyAnalyzer {

    private const val LOG10_2 = 0.3010299956639812
    private const val LOG10_SECONDS_PER_YEAR = 7.4991038 // 31,557,600 sec/year

    private val COMMON_BASEWORDS = setOf(
        "password", "passphrase", "admin", "administrator", "secret", "cipher", "vault",
        "letmein", "qwerty", "welcome", "monkey", "dragon", "baseball", "football",
        "iloveyou", "trustno1", "sunshine", "princess", "master", "shadow", "freedom",
        "passw0rd", "123456", "12345678", "123456789", "000000", "abcdef", "login",
        "access", "charlie", "jordan", "michael", "batman", "superman", "hunter2"
    )

    private val KEYBOARD_WALKS = listOf(
        "qwertyuiop", "asdfghjkl", "zxcvbnm", "1234567890", "0987654321",
        "qazwsxedc", "rfvtgbyhn", "poiuytrewq", "lkjhgfdsa", "mnbvcxz",
        "abcdefghijklmnopqrstuvwxyz", "zyxwvutsrqponmlkjihgfedcba"
    )

    private data class ThreatActor(
        val tierName: String,
        val hardwareSpec: String,
        val ratePerSec: Double,
        val rateLabel: String
    )

    private val argon2Actors = listOf(
        ThreatActor("Consumer Laptop", "16-Core CPU (48 MiB KDF)", 120.0, "120 g/s"),
        ThreatActor("RTX 4090 Rig", "Single GPU (Bandwidth Capped)", 650.0, "650 g/s"),
        ThreatActor("Cloud Rig (8x GPU)", "8x RTX 4090 / A100 Node", 5_200.0, "5.2K g/s"),
        ThreatActor("Nation-State Cluster", "Distributed Memory Array", 1_000_000.0, "1.0M g/s")
    )

    private val fastHashActors = listOf(
        ThreatActor("Consumer Laptop", "16-Core AVX2 Threading", 1.5e8, "150M g/s"),
        ThreatActor("RTX 4090 Rig", "CUDA Hashcat Baseline", 2.0e10, "20B g/s"),
        ThreatActor("Cloud Rig (8x GPU)", "8x RTX 4090 Cluster", 1.6e11, "160B g/s"),
        ThreatActor("NSA / Custom ASICs", "Exascale ASIC Supercluster", 1.0e14, "100T g/s")
    )

    fun analyze(input: CharArray): EntropyReport {
        if (input.isEmpty()) {
            return EntropyReport(
                length = 0,
                uniqueChars = 0,
                effectiveEntropyBits = 0.0,
                shannonEntropyBits = 0.0,
                rawKeyspaceBits = 0.0,
                penaltyBits = 0.0,
                quantumGroverBits = 0.0,
                classification = NsaClassification.EMPTY,
                isDicewareDetected = false,
                dicewareWordCount = 0,
                charClassesUsed = 0,
                poolSize = 0,
                keyspaceSciNotation = "0",
                warnings = emptyList(),
                spectrumTokens = emptyList(),
                argon2Estimates = buildEstimates(0.0, argon2Actors),
                fastHashEstimates = buildEstimates(0.0, fastHashActors)
            )
        }

        val text = String(input)
        val length = input.size
        val freq = HashMap<Char, Int>()
        var hasLower = false
        var hasUpper = false
        var hasDigit = false
        var hasSymbol = false
        var hasUnicode = false

        for (ch in input) {
            freq[ch] = (freq[ch] ?: 0) + 1
            when {
                ch in 'a'..'z' -> hasLower = true
                ch in 'A'..'Z' -> hasUpper = true
                ch in '0'..'9' -> hasDigit = true
                ch.code > 127 -> hasUnicode = true
                else -> hasSymbol = true
            }
        }

        val classCount = listOf(hasLower, hasUpper, hasDigit, hasSymbol || hasUnicode).count { it }
        var poolSize = 0
        if (hasLower) poolSize += 26
        if (hasUpper) poolSize += 26
        if (hasDigit) poolSize += 10
        if (hasSymbol) poolSize += 33
        if (hasUnicode) poolSize += 64
        if (poolSize == 0) poolSize = 1

        // Shannon entropy H = -sum(p_i * log2(p_i)) * length
        var shannonPerChar = 0.0
        for (count in freq.values) {
            val p = count.toDouble() / length.toDouble()
            shannonPerChar -= p * (ln(p) / ln(2.0))
        }
        val shannonBits = shannonPerChar * length

        // Diceware recognition
        val words = text.split(Regex("[-_\\s./]+")).filter { it.length >= 3 }
        val distinctWords = words.map { it.lowercase() }.distinct()
        val isDiceware = words.size >= 4 && words.all { token -> token.all { it.isLetter() } }
        val effSize = PassphraseGenerator.getWordlistSize().coerceAtLeast(64).toDouble()
        val bitsPerWord = ln(effSize) / ln(2.0)

        val rawKeyspaceBits = if (isDiceware) {
            words.size * bitsPerWord
        } else {
            length * (ln(poolSize.toDouble()) / ln(2.0))
        }

        // Flaw & pattern detection
        val warnings = mutableListOf<String>()
        val weakenedIndices = BooleanArray(length)
        var penalty = 0.0

        // 1. Repeated character runs (e.g., "aaaa", "1111")
        var runStart = 0
        while (runStart < length) {
            var runEnd = runStart + 1
            while (runEnd < length && input[runEnd] == input[runStart]) {
                runEnd++
            }
            val runLen = runEnd - runStart
            if (runLen >= 3) {
                for (i in runStart until runEnd) weakenedIndices[i] = true
                penalty += (runLen - 2) * 5.2
            }
            runStart = runEnd
        }
        if (weakenedIndices.any { it }) {
            warnings += "Repeated character run detected (reduces effective randomness)"
        }

        // 2. Sequential ASCII steps (e.g., "1234", "abcd", "9876")
        var seqCount = 1
        var seqFound = false
        var lastDelta = 0
        for (i in 1 until length) {
            val delta = input[i].code - input[i - 1].code
            if (abs(delta) == 1 && (seqCount == 1 || delta == lastDelta)) {
                seqCount++
                lastDelta = delta
                if (seqCount >= 3) {
                    seqFound = true
                    weakenedIndices[i] = true
                    weakenedIndices[i - 1] = true
                    weakenedIndices[i - 2] = true
                }
            } else {
                if (seqCount >= 3) {
                    penalty += (seqCount - 2) * 4.5
                }
                seqCount = 1
                lastDelta = 0
            }
        }
        if (seqCount >= 3) {
            penalty += (seqCount - 2) * 4.5
        }
        if (seqFound) {
            warnings += "Sequential character pattern detected (e.g. 1234 or abcd)"
        }

        // 3. Keyboard walks
        val lowerText = text.lowercase()
        var walkFound = false
        for (walk in KEYBOARD_WALKS) {
            for (start in 0..(walk.length - 4)) {
                val slice = walk.substring(start, start + 4)
                val matchIdx = lowerText.indexOf(slice)
                if (matchIdx >= 0) {
                    walkFound = true
                    for (k in matchIdx until min(length, matchIdx + 4)) {
                        weakenedIndices[k] = true
                    }
                    penalty += 11.0
                }
            }
        }
        if (walkFound) {
            warnings += "Keyboard spatial walk detected (easily targeted by Markov rules)"
        }

        // 4. Common dictionary basewords & l33t normalization
        val deLeet = lowerText
            .replace('@', 'a')
            .replace('4', 'a')
            .replace('3', 'e')
            .replace('1', 'i')
            .replace('!', 'i')
            .replace('0', 'o')
            .replace('$', 's')
            .replace('5', 's')
            .replace('7', 't')
        var dictPenalty = 0.0
        for (base in COMMON_BASEWORDS) {
            if (lowerText.contains(base) || deLeet.contains(base)) {
                dictPenalty = max(dictPenalty, 18.0 + (base.length * 1.4))
                val idx = lowerText.indexOf(base)
                if (idx >= 0) {
                    for (k in idx until min(length, idx + base.length)) weakenedIndices[k] = true
                }
            }
        }
        if (dictPenalty > 0.0) {
            penalty += dictPenalty
            warnings += "Contains common dictionary password or predictable l33t substitution"
        }

        // 5. Year / date pattern (1950..2039)
        if (Regex("(19[5-9]\\d|20[0-3]\\d)").containsMatchIn(lowerText)) {
            penalty += 7.5
            warnings += "Calendar year pattern detected (low entropy numeric segment)"
        }

        // 6. Duplicate words in Diceware
        if (isDiceware && distinctWords.size < words.size) {
            val dupes = words.size - distinctWords.size
            penalty += dupes * bitsPerWord
            warnings += "Repeated Diceware word reduces combinatorial word entropy"
        }

        // 7. Length / Diversity advisories
        if (!isDiceware && length < 12) {
            warnings += "Length under 12 characters increases vulnerability to GPU search"
        }
        if (!isDiceware && classCount <= 1 && length < 20) {
            warnings += "Single character class limits pool size ($poolSize symbols)"
        }

        // Blend Shannon bounds & combinatorial space minus pattern penalties
        val structuralFloor = if (isDiceware) {
            rawKeyspaceBits
        } else {
            // Shannon reflects character diversity skew (e.g. aaaaaaaaaa has 0 Shannon bits!)
            val blended = (rawKeyspaceBits * 0.65) + (shannonBits * 0.50)
            min(rawKeyspaceBits, blended)
        }

        val effectiveBits = if (isDiceware) {
            val duplicatePenalty = if (distinctWords.size < words.size) {
                (words.size - distinctWords.size) * bitsPerWord
            } else 0.0
            max(0.0, rawKeyspaceBits - duplicatePenalty)
        } else {
            max(0.0, structuralFloor - penalty).let { bits ->
                // Very repetitive strings like "aaaaaaa" shouldn't stay high
                if (freq.size == 1 && length > 1) min(bits, 4.0) else bits
            }
        }

        val classification = when {
            effectiveBits < 28.0 -> NsaClassification.CRITICAL
            effectiveBits < 45.0 -> NsaClassification.VULNERABLE
            effectiveBits < 64.0 -> NsaClassification.MODERATE
            effectiveBits < 80.0 -> NsaClassification.ROBUST
            effectiveBits < 128.0 -> NsaClassification.NSA_PROOF
            else -> NsaClassification.QUANTUM_HARDENED
        }

        val spectrumTokens = input.mapIndexed { idx, ch ->
            val cls = if (weakenedIndices[idx]) {
                CharSpectrumClass.WEAKENED
            } else {
                when {
                    ch in 'a'..'z' -> CharSpectrumClass.LOWERCASE
                    ch in 'A'..'Z' -> CharSpectrumClass.UPPERCASE
                    ch in '0'..'9' -> CharSpectrumClass.DIGIT
                    else -> CharSpectrumClass.SYMBOL
                }
            }
            ch to cls
        }

        return EntropyReport(
            length = length,
            uniqueChars = freq.size,
            effectiveEntropyBits = effectiveBits,
            shannonEntropyBits = shannonBits,
            rawKeyspaceBits = rawKeyspaceBits,
            penaltyBits = penalty,
            quantumGroverBits = effectiveBits / 2.0,
            classification = classification,
            isDicewareDetected = isDiceware,
            dicewareWordCount = words.size,
            charClassesUsed = classCount,
            poolSize = poolSize,
            keyspaceSciNotation = formatKeyspaceSci(effectiveBits),
            warnings = warnings.distinct(),
            spectrumTokens = spectrumTokens,
            argon2Estimates = buildEstimates(effectiveBits, argon2Actors),
            fastHashEstimates = buildEstimates(effectiveBits, fastHashActors)
        )
    }

    fun analyzeString(password: String): EntropyReport {
        val chars = password.toCharArray()
        return try {
            analyze(chars)
        } finally {
            SecureMemory.zeroizeChars(chars)
        }
    }

    private fun buildEstimates(effectiveBits: Double, actors: List<ThreatActor>): List<AdversaryCrackEstimate> {
        val log10MedianGuesses = max(0.0, effectiveBits - 1.0) * LOG10_2
        return actors.map { actor ->
            val log10Sec = if (effectiveBits <= 1.0) {
                -4.0
            } else {
                log10MedianGuesses - log10(actor.ratePerSec)
            }
            // Scale log10Sec roughly onto [0..1] where 100 years (~9.5 log10 s) = 0.85, 1e6 yrs = 1.0
            val defenseRatio = ((log10Sec + 2.0) / 14.0).toFloat().coerceIn(0.03f, 1.0f)
            AdversaryCrackEstimate(
                tierName = actor.tierName,
                hardwareSpec = actor.hardwareSpec,
                rateLabel = actor.rateLabel,
                timeToCrack = formatDurationFromLog10Seconds(log10Sec),
                log10Seconds = log10Sec,
                defenseRatio = defenseRatio
            )
        }
    }

    private fun formatKeyspaceSci(bits: Double): String {
        if (bits <= 0.5) return "1"
        val log10N = bits * LOG10_2
        if (log10N < 6.0) {
            return String.format("%,d", 10.0.pow(log10N).toLong())
        }
        val exponent = kotlin.math.floor(log10N).toInt()
        val mantissa = 10.0.pow(log10N - exponent)
        return String.format("%.2f × 10^%d", mantissa, exponent)
    }

    internal fun formatDurationFromLog10Seconds(log10Seconds: Double): String {
        if (log10Seconds < -3.0) return "Instant (<1 ms)"
        if (log10Seconds < 0.0) {
            val ms = max(1L, (10.0.pow(log10Seconds) * 1000.0).toLong())
            return "$ms ms"
        }
        if (log10Seconds < log10(60.0)) {
            return String.format("%.1f sec", 10.0.pow(log10Seconds))
        }
        if (log10Seconds < log10(3600.0)) {
            return String.format("%.1f min", 10.0.pow(log10Seconds) / 60.0)
        }
        if (log10Seconds < log10(86400.0)) {
            return String.format("%.1f hrs", 10.0.pow(log10Seconds) / 3600.0)
        }
        if (log10Seconds < LOG10_SECONDS_PER_YEAR) {
            return String.format("%.1f days", 10.0.pow(log10Seconds) / 86400.0)
        }

        val log10Years = log10Seconds - LOG10_SECONDS_PER_YEAR
        return when {
            log10Years < 3.0 -> String.format("%.1f years", 10.0.pow(log10Years))
            log10Years < 6.0 -> String.format("%.1fK years", 10.0.pow(log10Years - 3.0))
            log10Years < 9.0 -> String.format("%.1fM years", 10.0.pow(log10Years - 6.0))
            log10Years < 12.0 -> String.format("%.1fB years", 10.0.pow(log10Years - 9.0))
            log10Years < 15.0 -> String.format("%.1fT years", 10.0.pow(log10Years - 12.0))
            log10Years < 100.0 -> String.format("10^%.0f yrs (> Universe)", log10Years)
            else -> String.format("10^%.0f yrs (Astronomical)", log10Years)
        }
    }
}
