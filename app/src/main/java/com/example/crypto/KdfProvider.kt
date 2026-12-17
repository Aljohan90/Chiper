package com.example.crypto

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class KdfType(
    val id: String,
    val displayName: String,
    val subtitle: String
) {
    ARGON2ID(
        id = "ARGON2ID",
        displayName = "Argon2id",
        subtitle = "Memory-hard RFC 9106 (GPU/ASIC resistant)"
    ),
    PBKDF2(
        id = "PBKDF2",
        displayName = "PBKDF2-HMAC",
        subtitle = "Legacy NIST compatibility mode"
    );

    companion object {
        fun fromId(id: String): KdfType =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ARGON2ID
    }
}

object KdfProvider {
    // OWASP-exceeding Argon2id defaults tuned for mobile responsiveness
    const val STANDARD_ARGON2_MEMORY_KB = 32_768 // 32 MiB
    const val STANDARD_ARGON2_ITERATIONS = 3
    const val STANDARD_ARGON2_PARALLELISM = 2

    const val SNOWDEN_ARGON2_MEMORY_KB = 49_152 // 48 MiB
    const val SNOWDEN_ARGON2_ITERATIONS = 4
    const val SNOWDEN_ARGON2_PARALLELISM = 2

    const val PBKDF2_STANDARD_ROUNDS = 100_000
    const val PBKDF2_SNOWDEN_ROUNDS = 250_000

    @Volatile
    var calibratedMemoryKb: Int? = null
        private set

    @Volatile
    var calibratedIterations: Int? = null
        private set

    @Volatile
    var calibratedParallelism: Int? = null
        private set

    fun applyCalibratedProfile(memoryKb: Int?, iterations: Int?, parallelism: Int?) {
        calibratedMemoryKb = memoryKb?.takeIf { it >= 16_384 }
        calibratedIterations = iterations?.takeIf { it >= 2 }
        calibratedParallelism = parallelism?.takeIf { it >= 1 }
    }

    fun effectiveStandardMemoryKb(): Int = calibratedMemoryKb ?: STANDARD_ARGON2_MEMORY_KB
    fun effectiveStandardIterations(): Int = calibratedIterations ?: STANDARD_ARGON2_ITERATIONS
    fun effectiveStandardParallelism(): Int = calibratedParallelism ?: STANDARD_ARGON2_PARALLELISM

    fun deriveArgon2id(
        keyMaterial: ByteArray,
        salt: ByteArray,
        memoryKb: Int = effectiveStandardMemoryKb(),
        iterations: Int = effectiveStandardIterations(),
        parallelism: Int = effectiveStandardParallelism(),
        outputLengthBytes: Int = 32
    ): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withSalt(salt)
            .withMemoryAsKB(memoryKb)
            .withIterations(iterations)
            .withParallelism(parallelism)
            .build()

        val generator = Argon2BytesGenerator()
        generator.init(params)
        val out = ByteArray(outputLengthBytes)
        generator.generateBytes(keyMaterial, out, 0, out.size)
        return out
    }

    fun derivePbkdf2(
        passphrase: CharArray,
        salt: ByteArray,
        iterations: Int,
        algorithm: String,
        outputLengthBits: Int = 256
    ): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, outputLengthBits)
        return try {
            SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun derivePbkdf2FromBytes(
        keyMaterial: ByteArray,
        salt: ByteArray,
        iterations: Int,
        algorithm: String,
        outputLengthBits: Int = 256
    ): ByteArray {
        // Convert byte key material safely via hex chars to avoid UTF-8 lossy decoding
        val hexChars = CharArray(keyMaterial.size * 2)
        val hexAlphabet = "0123456789abcdef".toCharArray()
        for (i in keyMaterial.indices) {
            val v = keyMaterial[i].toInt() and 0xFF
            hexChars[i * 2] = hexAlphabet[v ushr 4]
            hexChars[i * 2 + 1] = hexAlphabet[v and 0x0F]
        }
        return try {
            derivePbkdf2(hexChars, salt, iterations, algorithm, outputLengthBits)
        } finally {
            SecureMemory.zeroizeChars(hexChars)
        }
    }
}
