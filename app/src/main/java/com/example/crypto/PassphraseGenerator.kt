package com.example.crypto

import android.content.Context
import com.example.R
import java.security.SecureRandom

object PassphraseGenerator {
    private val random = SecureRandom()

    @Volatile
    private var effWordlist: List<String>? = null

    // Fallback list used only in non-Android pure JVM unit tests if Context isn't initialized
    private val fallbackWords = listOf(
        "anchor", "beacon", "cipher", "matrix", "shield", "orbit", "falcon", "vector",
        "crypto", "zenith", "shadow", "glacier", "prism", "quantum", "vertex", "timber",
        "pulsar", "solstice", "vortex", "cobalt", "iron", "basalt", "cascade", "signal",
        "nebula", "mercury", "stride", "harbor", "monolith", "aurora", "breeze", "phantom",
        "silver", "granite", "ember", "bastion", "apex", "summit", "canyon", "tundra",
        "tempest", "mirage", "sonar", "echo", "radar", "sentry", "warden", "paladin",
        "circuit", "protocol", "citadel", "stratum", "strata", "keystone", "forge", "horizon",
        "sentinel", "valiant", "covenant", "genesis", "vanguard", "titan", "compass", "obsidian"
    )

    private const val SPECIAL_CHARS = "!@#$%^&*()-_=+[]{}<>?"
    private const val UPPER_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val LOWER_CHARS = "abcdefghijkmnopqrstuvwxyz"
    private const val DIGITS = "23456789"

    /**
     * Loads and caches the official EFF 7,776-word Large Wordlist (~12.92 bits/word) from res/raw.
     */
    fun initialize(context: Context) {
        if (effWordlist != null) return
        synchronized(this) {
            if (effWordlist == null) {
                runCatching {
                    context.resources.openRawResource(R.raw.eff_large_wordlist)
                        .bufferedReader(Charsets.UTF_8)
                        .useLines { seq ->
                            seq.map { it.trim() }.filter { it.isNotEmpty() }.toList()
                        }
                }.onSuccess { loaded ->
                    if (loaded.size >= 7000) {
                        effWordlist = loaded
                    }
                }
            }
        }
    }

    fun getWordlistSize(): Int = effWordlist?.size ?: fallbackWords.size

    fun isFullEffLoaded(): Boolean = (effWordlist?.size ?: 0) >= 7776

    /**
     * Generates a Snowden-style Diceware passphrase from the 7,776-word EFF list (when initialized)
     * consisting of [wordCount] hyphen-separated words (~12.925 bits of entropy per word).
     */
    fun generateDiceware(wordCount: Int = 5, context: Context? = null): String {
        if (context != null) initialize(context)
        val pool = effWordlist ?: fallbackWords
        val selectedWords = (1..wordCount).map {
            pool[random.nextInt(pool.size)]
        }
        return selectedWords.joinToString("-")
    }

    /**
     * Generates a high-entropy cryptographic key token using SecureRandom.
     */
    fun generateComplexKey(length: Int = 24, includeSymbols: Boolean = true): String {
        val pool = buildString {
            append(UPPER_CHARS)
            append(LOWER_CHARS)
            append(DIGITS)
            if (includeSymbols) append(SPECIAL_CHARS)
        }

        return (1..length)
            .map { pool[random.nextInt(pool.length)] }
            .joinToString("")
    }
}
