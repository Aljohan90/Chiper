package com.example.crypto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.CRC32
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Lossless PNG Least-Significant-Bit (LSB) Steganography engine.
 *
 * Supports two formats:
 * - V2 (default): Stores a 16-byte random salt across pixels 0..42 (looks indistinguishable from noise),
 *   then scatters an AES-256-GCM authenticated ciphertext across the remaining pixels via a keyed
 *   HMAC-SHA256 Fisher-Yates permutation so there are zero predictable headers at pixel 0 and no
 *   clustered LSB band in the top rows. Supports optional stego carrier passphrase (Argon2id-hardened)
 *   for an extra encryption & permutation secrecy layer.
 * - V1 (legacy read fallback): Sequential RGB LSB decoding for backward compatibility.
 */
object SteganographyEngine {
    private const val MAGIC_V1 = 0x43565347 // "CVSG"
    private const val HEADER_BYTES_V1 = 12

    private const val MAGIC_V2 = 0x43565332 // "CVS2"
    private const val SALT_BYTES_V2 = 16
    private const val SALT_PIXELS_V2 = 43 // 43 * 3 bits = 129 bits >= 128 bits
    private const val IV_BYTES_V2 = 12
    private const val GCM_TAG_BYTES_V2 = 16
    private const val INNER_HEADER_BYTES_V2 = 8 // 4B magic + 4B payloadLen
    private const val OVERHEAD_BYTES_V2 = SALT_BYTES_V2 + IV_BYTES_V2 + INNER_HEADER_BYTES_V2 + GCM_TAG_BYTES_V2 // 52B

    private const val MAX_CARRIER_SIDE_PX = 2048
    private const val MAX_DECODE_PIXELS = 20_000_000L

    fun maxCapacityBytes(bitmap: Bitmap): Int {
        val totalPixels = bitmap.width.toLong() * bitmap.height.toLong()
        if (totalPixels <= SALT_PIXELS_V2) return 0
        val scatterPixels = totalPixels - SALT_PIXELS_V2
        val scatterBytes = (scatterPixels * 3L) / 8L
        val usable = scatterBytes - (IV_BYTES_V2 + INNER_HEADER_BYTES_V2 + GCM_TAG_BYTES_V2)
        return usable.coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    fun loadMutableBitmap(
        context: Context,
        imageUri: Uri,
        allowDownscale: Boolean = false
    ): Result<Bitmap> = runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(imageUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        } ?: error("Unable to open selected image.")

        val outW = boundsOpts.outWidth
        val outH = boundsOpts.outHeight
        require(outW > 0 && outH > 0) { "Selected file is not a supported image format." }

        var sampleSize = 1
        if (allowDownscale) {
            val maxSide = maxOf(outW, outH)
            while (maxSide / (sampleSize * 2) >= MAX_CARRIER_SIDE_PX) {
                sampleSize *= 2
            }
            if (maxSide / sampleSize > MAX_CARRIER_SIDE_PX) {
                sampleSize *= 2
            }
        } else {
            require(outW.toLong() * outH.toLong() <= MAX_DECODE_PIXELS) {
                "Image resolution (${outW}x${outH}) exceeds safe 20MP in-memory steganography decoding limit."
            }
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val decoded = context.contentResolver.openInputStream(imageUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: error("Unable to decode selected image.")

        if (decoded.config == Bitmap.Config.ARGB_8888 && decoded.isMutable) {
            decoded
        } else {
            val mutable = decoded.copy(Bitmap.Config.ARGB_8888, true)
                ?: error("Could not convert image to mutable ARGB_8888 format.")
            if (mutable !== decoded) decoded.recycle()
            mutable
        }
    }

    /**
     * Securely embeds [encryptedPayload] inside [carrier] pixels using V2 keyed/whitened LSB scatter
     * + AES-256-GCM authenticated encryption.
     *
     * When [stegoPassphrase] is non-empty, Argon2id derives both the pixel scatter seed and the
     * AES-256-GCM key, providing both confidentiality and plausible deniability.
     */
    fun encodePayload(
        carrier: Bitmap,
        encryptedPayload: String,
        stegoPassphrase: CharArray? = null
    ): Result<Bitmap> = runCatching {
        val payloadBytes = encryptedPayload.toByteArray(Charsets.UTF_8)
        require(payloadBytes.isNotEmpty()) { "Payload to embed cannot be empty." }
        val capacity = maxCapacityBytes(carrier)
        require(payloadBytes.size <= capacity) {
            "Payload (${payloadBytes.size} B) exceeds carrier capacity ($capacity B). Pick a higher-resolution image."
        }

        val width = carrier.width
        val height = carrier.height
        val totalPixels = width * height
        require(totalPixels > SALT_PIXELS_V2) { "Carrier image is too small for secure steganography." }

        val pixels = IntArray(totalPixels)
        carrier.getPixels(pixels, 0, width, 0, 0, width, height)

        val salt = CryptoEngine.generateRandomBytes(SALT_BYTES_V2)
        val iv = CryptoEngine.generateRandomBytes(IV_BYTES_V2)
        val hasPass = stegoPassphrase != null && stegoPassphrase.isNotEmpty()
        val (aesKeyBytes, permSeed) = deriveV2Keys(salt, stegoPassphrase, width, height)

        val packet: ByteArray
        try {
            val plaintextBlock = ByteBuffer.allocate(INNER_HEADER_BYTES_V2 + payloadBytes.size)
                .putInt(MAGIC_V2)
                .putInt(payloadBytes.size)
                .put(payloadBytes)
                .array()

            val cipherBytes = try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKeyBytes, "AES"), GCMParameterSpec(128, iv))
                cipher.updateAAD(buildV2Aad(salt, width, height, hasPass))
                cipher.doFinal(plaintextBlock)
            } finally {
                SecureMemory.zeroize(plaintextBlock)
            }

            // Packet written to scattered pixels: [12B IV] [4B cipherLen] [cipherBytes]
            packet = ByteBuffer.allocate(IV_BYTES_V2 + 4 + cipherBytes.size)
                .put(iv)
                .putInt(cipherBytes.size)
                .put(cipherBytes)
                .array()
        } finally {
            SecureMemory.zeroize(aesKeyBytes)
        }

        // 1. Write 16-byte random salt into pixels 0..42
        writeSequentialBytesToPixels(pixels, 0, SALT_PIXELS_V2, salt)

        // 2. Scatter remaining packet bits uniformly across pixels 43..totalPixels-1
        val scatterOrder = generateScatteredOrder(
            startPixel = SALT_PIXELS_V2,
            endPixelExclusive = totalPixels,
            seed = permSeed
        )
        SecureMemory.zeroize(permSeed)

        writeScatteredBytesToPixels(pixels, scatterOrder, packet)
        SecureMemory.zeroize(packet)

        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    /**
     * Extracts and authenticates a hidden payload from [stegoBitmap].
     * Tries V2 keyed/whitened scatter format first (using [stegoPassphrase] if provided),
     * then falls back to legacy V1 sequential format when no passphrase is supplied.
     */
    fun decodePayload(
        stegoBitmap: Bitmap,
        stegoPassphrase: CharArray? = null
    ): Result<String> = runCatching {
        val width = stegoBitmap.width
        val height = stegoBitmap.height
        val totalPixels = width * height
        val pixels = IntArray(totalPixels)
        stegoBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val v2Result = decodeV2Internal(pixels, width, height, stegoPassphrase)
        if (v2Result != null) return@runCatching v2Result

        // Fallback to V1 only if no stego passphrase was entered
        if (stegoPassphrase == null || stegoPassphrase.isEmpty()) {
            val v1Result = decodeV1Legacy(pixels)
            if (v1Result != null) return@runCatching v1Result
        }

        error(
            if (stegoPassphrase != null && stegoPassphrase.isNotEmpty()) {
                "No hidden payload found, wrong stego passphrase, or image was lossy-recompressed."
            } else {
                "No hidden payload detected (if protected with a Stego Password, enter it above, or verify image is an unmodified lossless PNG)."
            }
        )
    }

    fun writePngToStream(bitmap: Bitmap, output: OutputStream) {
        val ok = bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
        require(ok) { "Failed to encode lossless steganography PNG." }
        output.flush()
    }

    private fun decodeV2Internal(
        pixels: IntArray,
        width: Int,
        height: Int,
        stegoPassphrase: CharArray?
    ): String? {
        if (pixels.size <= SALT_PIXELS_V2 + 12) return null
        val salt = readSequentialBytesFromPixels(pixels, 0, SALT_BYTES_V2)
        val hasPass = stegoPassphrase != null && stegoPassphrase.isNotEmpty()
        val (aesKeyBytes, permSeed) = deriveV2Keys(salt, stegoPassphrase, width, height)

        return try {
            val scatterOrder = generateScatteredOrder(
                startPixel = SALT_PIXELS_V2,
                endPixelExclusive = pixels.size,
                seed = permSeed
            )
            val maxScatterBytes = ((scatterOrder.size.toLong() * 3L) / 8L).toInt()
            if (maxScatterBytes < IV_BYTES_V2 + 4 + GCM_TAG_BYTES_V2) return null

            val headerBytes = readScatteredBytesFromPixels(pixels, scatterOrder, IV_BYTES_V2 + 4)
            val headerBuf = ByteBuffer.wrap(headerBytes)
            val iv = ByteArray(IV_BYTES_V2)
            headerBuf.get(iv)
            val cipherLen = headerBuf.int

            if (cipherLen <= INNER_HEADER_BYTES_V2 + GCM_TAG_BYTES_V2 ||
                cipherLen.toLong() > maxScatterBytes - (IV_BYTES_V2 + 4)
            ) {
                return null
            }

            val fullPacket = readScatteredBytesFromPixels(pixels, scatterOrder, IV_BYTES_V2 + 4 + cipherLen)
            val cipherBytes = fullPacket.copyOfRange(IV_BYTES_V2 + 4, IV_BYTES_V2 + 4 + cipherLen)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKeyBytes, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(buildV2Aad(salt, width, height, hasPass))
            val plainBlock = cipher.doFinal(cipherBytes)

            try {
                if (plainBlock.size < INNER_HEADER_BYTES_V2) return null
                val pBuf = ByteBuffer.wrap(plainBlock)
                val magic = pBuf.int
                val payloadLen = pBuf.int
                if (magic != MAGIC_V2 || payloadLen <= 0 || payloadLen != plainBlock.size - INNER_HEADER_BYTES_V2) {
                    return null
                }
                val out = ByteArray(payloadLen)
                pBuf.get(out)
                String(out, Charsets.UTF_8)
            } finally {
                SecureMemory.zeroize(plainBlock)
            }
        } catch (_: Exception) {
            null
        } finally {
            SecureMemory.zeroize(aesKeyBytes, permSeed)
        }
    }

    private fun decodeV1Legacy(pixels: IntArray): String? {
        val maxPossibleBytes = (pixels.size.toLong() * 3L) / 8L
        if (maxPossibleBytes < HEADER_BYTES_V1) return null

        val headerBytes = readSequentialBytesFromPixels(pixels, 0, HEADER_BYTES_V1)
        val headerBuf = ByteBuffer.wrap(headerBytes)
        val magic = headerBuf.int
        if (magic != MAGIC_V1) return null

        val payloadLen = headerBuf.int
        val expectedCrc = headerBuf.int
        require(payloadLen > 0 && payloadLen.toLong() <= maxPossibleBytes - HEADER_BYTES_V1) {
            "Hidden payload length header is invalid or image was recompressed (JPEG/lossy)."
        }

        val fullPacket = readSequentialBytesFromPixels(pixels, 0, HEADER_BYTES_V1 + payloadLen)
        val payloadBytes = fullPacket.copyOfRange(HEADER_BYTES_V1, HEADER_BYTES_V1 + payloadLen)
        val actualCrc = CRC32().apply { update(payloadBytes) }.value.toInt()
        require(actualCrc == expectedCrc) {
            "Steganography integrity check (CRC32) failed: image was modified or lossy-compressed."
        }
        return String(payloadBytes, Charsets.UTF_8)
    }

    private fun deriveV2Keys(
        salt: ByteArray,
        stegoPassphrase: CharArray?,
        width: Int,
        height: Int
    ): Pair<ByteArray, ByteArray> {
        val hasPass = stegoPassphrase != null && stegoPassphrase.isNotEmpty()
        val masterSeed = if (hasPass) {
            val passBytes = SecureMemory.charArrayToUtf8Bytes(stegoPassphrase!!)
            try {
                KdfProvider.deriveArgon2id(
                    keyMaterial = passBytes,
                    salt = salt,
                    memoryKb = 16_384,
                    iterations = 2,
                    parallelism = 1,
                    outputLengthBytes = 32
                )
            } finally {
                SecureMemory.zeroize(passBytes)
            }
        } else {
            MessageDigest.getInstance("SHA-256").run {
                update("CV-STEGO-V2-UNKEYED".toByteArray(Charsets.UTF_8))
                update(salt)
                digest()
            }
        }

        return try {
            val aesKey = hmacSha256(masterSeed, "AES_GCM_KEY|$width|$height".toByteArray(Charsets.UTF_8))
            val permSeed = hmacSha256(masterSeed, "PIXEL_SCATTER|$width|$height".toByteArray(Charsets.UTF_8))
            Pair(aesKey, permSeed)
        } finally {
            SecureMemory.zeroize(masterSeed)
        }
    }

    private fun buildV2Aad(salt: ByteArray, width: Int, height: Int, hasPass: Boolean): ByteArray =
        ByteBuffer.allocate(salt.size + 9)
            .put(salt)
            .putInt(width)
            .putInt(height)
            .put(if (hasPass) 1.toByte() else 0.toByte())
            .array()

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal(data)
        }

    /**
     * Generates a deterministic Fisher-Yates permutation of pixel indices [startPixel, endPixelExclusive)
     * backed by HMAC-SHA256 counter blocks so pixel placement cannot be predicted without [seed].
     */
    private fun generateScatteredOrder(
        startPixel: Int,
        endPixelExclusive: Int,
        seed: ByteArray
    ): IntArray {
        val count = endPixelExclusive - startPixel
        val indices = IntArray(count) { startPixel + it }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(seed, "HmacSHA256"))

        var counter = 0
        var block = ByteArray(0)
        var blockOffset = 32
        val ctrBytes = ByteArray(4)

        fun nextInt31(): Int {
            if (blockOffset + 4 > block.size) {
                ctrBytes[0] = (counter ushr 24).toByte()
                ctrBytes[1] = (counter ushr 16).toByte()
                ctrBytes[2] = (counter ushr 8).toByte()
                ctrBytes[3] = counter.toByte()
                counter++
                block = mac.doFinal(ctrBytes)
                blockOffset = 0
            }
            val v = ((block[blockOffset].toInt() and 0x7F) shl 24) or
                ((block[blockOffset + 1].toInt() and 0xFF) shl 16) or
                ((block[blockOffset + 2].toInt() and 0xFF) shl 8) or
                (block[blockOffset + 3].toInt() and 0xFF)
            blockOffset += 4
            return v
        }

        for (i in count - 1 downTo 1) {
            val j = nextInt31() % (i + 1)
            val tmp = indices[i]
            indices[i] = indices[j]
            indices[j] = tmp
        }
        return indices
    }

    private fun readBit(data: ByteArray, bitIndex: Int): Int {
        val bytePos = bitIndex ushr 3
        val bitPos = 7 - (bitIndex and 7)
        return (data[bytePos].toInt() ushr bitPos) and 1
    }

    private fun writeSequentialBytesToPixels(
        pixels: IntArray,
        startPixel: Int,
        maxPixels: Int,
        data: ByteArray
    ) {
        val totalBits = data.size * 8
        var bitIdx = 0
        val limit = minOf(pixels.size, startPixel + maxPixels)
        for (p in startPixel until limit) {
            if (bitIdx >= totalBits) break
            pixels[p] = embedBitsIntoPixel(pixels[p], data, bitIdx, totalBits)
            bitIdx += 3
        }
    }

    private fun writeScatteredBytesToPixels(
        pixels: IntArray,
        scatterOrder: IntArray,
        data: ByteArray
    ) {
        val totalBits = data.size * 8
        var bitIdx = 0
        for (pixelIdx in scatterOrder) {
            if (bitIdx >= totalBits) break
            pixels[pixelIdx] = embedBitsIntoPixel(pixels[pixelIdx], data, bitIdx, totalBits)
            bitIdx += 3
        }
    }

    private fun embedBitsIntoPixel(argb: Int, data: ByteArray, bitOffset: Int, totalBits: Int): Int {
        val a = (argb ushr 24) and 0xFF
        var r = (argb ushr 16) and 0xFF
        var g = (argb ushr 8) and 0xFF
        var b = argb and 0xFF

        if (bitOffset < totalBits) r = (r and 0xFE) or readBit(data, bitOffset)
        if (bitOffset + 1 < totalBits) g = (g and 0xFE) or readBit(data, bitOffset + 1)
        if (bitOffset + 2 < totalBits) b = (b and 0xFE) or readBit(data, bitOffset + 2)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun readSequentialBytesFromPixels(pixels: IntArray, startPixel: Int, byteCount: Int): ByteArray {
        val out = ByteArray(byteCount)
        val totalBits = byteCount * 8
        var bitIdx = 0
        for (p in startPixel until pixels.size) {
            if (bitIdx >= totalBits) break
            bitIdx = extractPixelBits(pixels[p], out, bitIdx, totalBits)
        }
        return out
    }

    private fun readScatteredBytesFromPixels(pixels: IntArray, scatterOrder: IntArray, byteCount: Int): ByteArray {
        val out = ByteArray(byteCount)
        val totalBits = byteCount * 8
        var bitIdx = 0
        for (pixelIdx in scatterOrder) {
            if (bitIdx >= totalBits) break
            bitIdx = extractPixelBits(pixels[pixelIdx], out, bitIdx, totalBits)
        }
        return out
    }

    private fun extractPixelBits(argb: Int, out: ByteArray, currentBitIdx: Int, totalBits: Int): Int {
        var bitIdx = currentBitIdx
        val c0 = (argb ushr 16) and 1
        val c1 = (argb ushr 8) and 1
        val c2 = argb and 1
        val channels = intArrayOf(c0, c1, c2)
        for (bit in channels) {
            if (bitIdx >= totalBits) break
            val bytePos = bitIdx ushr 3
            val bitPos = 7 - (bitIdx and 7)
            out[bytePos] = (out[bytePos].toInt() or (bit shl bitPos)).toByte()
            bitIdx++
        }
        return bitIdx
    }
}
