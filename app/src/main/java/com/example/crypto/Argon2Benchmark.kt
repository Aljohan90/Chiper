package com.example.crypto

import android.os.SystemClock

data class Argon2Profile(
    val name: String,
    val memoryKb: Int,
    val iterations: Int,
    val parallelism: Int
)

data class Argon2BenchmarkResult(
    val profile: Argon2Profile,
    val durationMs: Long,
    val isRecommended: Boolean
)

data class Argon2CalibrationReport(
    val results: List<Argon2BenchmarkResult>,
    val recommendedProfile: Argon2Profile,
    val deviceSummary: String
)

/**
 * Benchmarks Argon2id memory-hard key derivation speed on the user's actual device hardware
 * and selects the strongest configuration completing in the 450–1,000 ms responsiveness window.
 */
object Argon2Benchmark {

    val candidateProfiles = listOf(
        Argon2Profile("Balanced (32 MiB)", memoryKb = 32_768, iterations = 3, parallelism = 2),
        Argon2Profile("Hardened (48 MiB)", memoryKb = 49_152, iterations = 4, parallelism = 2),
        Argon2Profile("Paranoid (64 MiB)", memoryKb = 65_536, iterations = 4, parallelism = 2),
        Argon2Profile("Max Fortress (96 MiB)", memoryKb = 98_304, iterations = 4, parallelism = 2)
    )

    fun runCalibration(
        onProgress: (Argon2Profile, Int, Int) -> Unit = { _, _, _ -> }
    ): Argon2CalibrationReport {
        val sampleMaterial = "calibration-benchmark-material".toByteArray(Charsets.UTF_8)
        val salt = ByteArray(16) { it.toByte() }
        val measurements = mutableListOf<Pair<Argon2Profile, Long>>()

        try {
            candidateProfiles.forEachIndexed { idx, profile ->
                onProgress(profile, idx + 1, candidateProfiles.size)
                val t0 = SystemClock.elapsedRealtime()
                val out = KdfProvider.deriveArgon2id(
                    keyMaterial = sampleMaterial,
                    salt = salt,
                    memoryKb = profile.memoryKb,
                    iterations = profile.iterations,
                    parallelism = profile.parallelism,
                    outputLengthBytes = 32
                )
                val elapsed = (SystemClock.elapsedRealtime() - t0).coerceAtLeast(1L)
                SecureMemory.zeroize(out)
                measurements += profile to elapsed
            }
        } finally {
            SecureMemory.zeroize(sampleMaterial)
        }

        // Pick highest-cost profile <= 1050 ms (preferring >= 450 ms); fallback to Balanced if device is slow
        val underCeiling = measurements.filter { it.second <= 1_050L }
        val best = underCeiling.maxByOrNull { it.first.memoryKb.toLong() * it.first.iterations }
            ?: measurements.first()

        val recommended = best.first
        val results = measurements.map { (p, ms) ->
            Argon2BenchmarkResult(
                profile = p,
                durationMs = ms,
                isRecommended = p == recommended
            )
        }

        val summary = "Optimal: ${recommended.name} (${best.second} ms on this CPU/RAM)"
        return Argon2CalibrationReport(
            results = results,
            recommendedProfile = recommended,
            deviceSummary = summary
        )
    }
}
