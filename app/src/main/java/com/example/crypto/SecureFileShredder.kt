package com.example.crypto

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Multi-pass file sector sanitization algorithms.
 */
enum class ShredStandard(
    val shortLabel: String,
    val title: String,
    val passes: Int,
    val description: String
) {
    CSPRNG_1(
        shortLabel = "1-Pass Random",
        title = "Single CSPRNG Overwrite (1 Pass)",
        passes = 1,
        description = "Overwrites every sector with cryptographically secure random bytes + fsync. Fastest option for flash/SSD storage."
    ),
    DOD_3(
        shortLabel = "DoD 3-Pass",
        title = "US DoD 5220.22-M (3 Passes)",
        passes = 3,
        description = "Pass 1: 0x00 zeros • Pass 2: 0xFF ones • Pass 3: CSPRNG random + final verification."
    ),
    DOD_7(
        shortLabel = "DoD ECE 7-Pass",
        title = "US DoD 5220.22-M ECE (7 Passes)",
        passes = 7,
        description = "DoD Extended 7-pass wipe: 0x00, 0xFF, CSPRNG, 0x96 pattern, 0x00, 0xFF, CSPRNG + verification."
    ),
    SCHNEIER_7(
        shortLabel = "Schneier 7-Pass",
        title = "Bruce Schneier Algorithm (7 Passes)",
        passes = 7,
        description = "1x 0xFF ones, 1x 0x00 zeros, followed by 5 sequential CSPRNG cryptographic random passes."
    ),
    GUTMANN_35(
        shortLabel = "Gutmann 35-Pass",
        title = "Peter Gutmann Method (35 Passes)",
        passes = 35,
        description = "4 initial CSPRNG passes, 27 alternating RLL/MFM bit-pattern passes, and 4 final CSPRNG passes."
    )
}

sealed interface ShredPassPattern {
    data class Fixed(val byte: Byte, val label: String) : ShredPassPattern
    data class Repeating3(val b0: Byte, val b1: Byte, val b2: Byte, val label: String) : ShredPassPattern
    data class Csprng(val label: String = "CSPRNG Random") : ShredPassPattern
}

data class ShredTarget(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long
)

data class ShredProgress(
    val currentFileIndex: Int,
    val totalFiles: Int,
    val currentFileName: String,
    val currentPass: Int,
    val totalPasses: Int,
    val passLabel: String,
    val fraction: Float
)

enum class ShredLogLevel {
    INFO,
    PASS,
    VERIFY,
    SUCCESS,
    WARNING
}

data class ShredLogEntry(
    val timestamp: String,
    val message: String,
    val level: ShredLogLevel = ShredLogLevel.INFO
)

data class ShredFileResult(
    val originalName: String,
    val sizeBytes: Long,
    val passesCompleted: Int,
    val verified: Boolean,
    val renamedBeforeDelete: Boolean,
    val deleted: Boolean,
    val note: String? = null
)

data class ShredBatchResult(
    val standard: ShredStandard,
    val results: List<ShredFileResult>,
    val totalBytesShredded: Long,
    val allDeleted: Boolean
)

/**
 * Military-grade multi-pass file sector wiper for both SAF document URIs and local files.
 * Overwrites full byte extents across multiple aligned passes, flushes to storage with fsync(),
 * optionally verifies the final overwrite pass, scrambles filename metadata, and unlinks permanently.
 */
object SecureFileShredder {

    private const val SECTOR_BUFFER_SIZE = 64 * 1024 // 64 KB sector-aligned chunk buffer
    private const val MIN_OVERWRITE_BYTES = 4096L // Ensures zero-byte / tiny inode files overwrite at least 1 logical 4KB block
    private val secureRandom = SecureRandom()

    fun getPassSchedule(standard: ShredStandard): List<ShredPassPattern> = when (standard) {
        ShredStandard.CSPRNG_1 -> listOf(
            ShredPassPattern.Csprng("CSPRNG Random")
        )
        ShredStandard.DOD_3 -> listOf(
            ShredPassPattern.Fixed(0x00.toByte(), "0x00 (All Zeros)"),
            ShredPassPattern.Fixed(0xFF.toByte(), "0xFF (All Ones)"),
            ShredPassPattern.Csprng("CSPRNG Random + Verify")
        )
        ShredStandard.DOD_7 -> listOf(
            ShredPassPattern.Fixed(0x00.toByte(), "0x00 (All Zeros)"),
            ShredPassPattern.Fixed(0xFF.toByte(), "0xFF (Complement)"),
            ShredPassPattern.Csprng("CSPRNG Random"),
            ShredPassPattern.Fixed(0x96.toByte(), "0x96 (10010110)"),
            ShredPassPattern.Fixed(0x00.toByte(), "0x00 (All Zeros)"),
            ShredPassPattern.Fixed(0xFF.toByte(), "0xFF (All Ones)"),
            ShredPassPattern.Csprng("CSPRNG Final + Verify")
        )
        ShredStandard.SCHNEIER_7 -> listOf(
            ShredPassPattern.Fixed(0xFF.toByte(), "0xFF (All Ones)"),
            ShredPassPattern.Fixed(0x00.toByte(), "0x00 (All Zeros)"),
            ShredPassPattern.Csprng("CSPRNG Pass 1/5"),
            ShredPassPattern.Csprng("CSPRNG Pass 2/5"),
            ShredPassPattern.Csprng("CSPRNG Pass 3/5"),
            ShredPassPattern.Csprng("CSPRNG Pass 4/5"),
            ShredPassPattern.Csprng("CSPRNG Pass 5/5 + Verify")
        )
        ShredStandard.GUTMANN_35 -> buildList {
            repeat(4) { i -> add(ShredPassPattern.Csprng("Gutmann Pre-CSPRNG #${i + 1}")) }
            // Passes 5-31 canonical Gutmann patterns
            add(ShredPassPattern.Fixed(0x55.toByte(), "Gutmann 0x55"))
            add(ShredPassPattern.Fixed(0xAA.toByte(), "Gutmann 0xAA"))
            add(ShredPassPattern.Repeating3(0x92.toByte(), 0x49.toByte(), 0x24.toByte(), "Gutmann 0x924924"))
            add(ShredPassPattern.Repeating3(0x49.toByte(), 0x24.toByte(), 0x92.toByte(), "Gutmann 0x492492"))
            add(ShredPassPattern.Repeating3(0x24.toByte(), 0x92.toByte(), 0x49.toByte(), "Gutmann 0x249249"))
            val fixedVals = intArrayOf(
                0x00, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77,
                0x88, 0x99, 0xAA, 0xBB, 0xCC, 0xDD, 0xEE, 0xFF
            )
            fixedVals.forEach { v ->
                add(ShredPassPattern.Fixed(v.toByte(), "Gutmann 0x${v.toString(16).uppercase().padStart(2, '0')}"))
            }
            add(ShredPassPattern.Repeating3(0x92.toByte(), 0x49.toByte(), 0x24.toByte(), "Gutmann 0x924924"))
            add(ShredPassPattern.Repeating3(0x49.toByte(), 0x24.toByte(), 0x92.toByte(), "Gutmann 0x492492"))
            add(ShredPassPattern.Repeating3(0x24.toByte(), 0x92.toByte(), 0x49.toByte(), "Gutmann 0x249249"))
            add(ShredPassPattern.Repeating3(0x6D.toByte(), 0xB6.toByte(), 0xDB.toByte(), "Gutmann 0x6DB6DB"))
            add(ShredPassPattern.Repeating3(0xB6.toByte(), 0xDB.toByte(), 0x6D.toByte(), "Gutmann 0xB6DB6D"))
            add(ShredPassPattern.Repeating3(0xDB.toByte(), 0x6D.toByte(), 0xB6.toByte(), "Gutmann 0xDB6DB6"))
            repeat(4) { i -> add(ShredPassPattern.Csprng("Gutmann Post-CSPRNG #${i + 1}")) }
        }
    }

    fun inspectUri(context: Context, uri: Uri): Result<ShredTarget> = runCatching {
        var displayName: String? = null
        var sizeBytes = -1L

        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        if (sizeBytes < 0L) {
            runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    if (pfd.statSize >= 0L) sizeBytes = pfd.statSize
                }
            }
        }

        val resolvedName = displayName?.takeIf { it.isNotBlank() }
            ?: FileCryptoEngine.resolveDisplayName(context, uri)

        ShredTarget(
            uri = uri,
            displayName = resolvedName,
            sizeBytes = sizeBytes.coerceAtLeast(0L)
        )
    }

    fun createLogEntry(message: String, level: ShredLogLevel = ShredLogLevel.INFO): ShredLogEntry {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        return ShredLogEntry(timestamp = ts, message = message, level = level)
    }

    /**
     * Multi-pass overwrite + verification + filename scramble + deletion for a SAF or media URI.
     */
    fun shredUri(
        context: Context,
        target: ShredTarget,
        standard: ShredStandard,
        scrambleFileName: Boolean = true,
        verifyFinalPass: Boolean = true,
        onStatusLog: (ShredLogEntry) -> Unit = {},
        onPassProgress: (currentPass: Int, totalPasses: Int, passLabel: String) -> Unit = { _, _, _ -> }
    ): Result<ShredFileResult> = runCatching {
        if (target.uri.scheme == "file" && !target.uri.path.isNullOrBlank()) {
            return@runCatching shredFile(
                file = File(target.uri.path!!),
                standard = standard,
                scrambleFileName = scrambleFileName,
                verifyFinalPass = verifyFinalPass,
                deleteAfter = true,
                onStatusLog = onStatusLog,
                onPassProgress = onPassProgress
            ).getOrThrow()
        }

        val schedule = getPassSchedule(standard)
        val totalPasses = schedule.size
        val resolver = context.contentResolver
        val buffer = ByteArray(SECTOR_BUFFER_SIZE)
        var verified = false
        var actualSize = target.sizeBytes
        var activeUri = target.uri
        var note: String? = null

        try {
            // Try opening read-write ParcelFileDescriptor so we can overwrite in-place at offset 0 and verify
            val rwPfd = runCatching { resolver.openFileDescriptor(activeUri, "rw") }.getOrNull()
            if (rwPfd != null) {
                rwPfd.use { pfd ->
                    if (pfd.statSize > actualSize) actualSize = pfd.statSize
                    val wipeLen = maxOf(actualSize, MIN_OVERWRITE_BYTES)
                    var finalSampleDigest: ByteArray? = null

                    onStatusLog(
                        createLogEntry(
                            "Target ${target.displayName}: ${MetadataEngine.formatBytes(wipeLen)} aligned for $totalPasses passes (r/w fd)",
                            ShredLogLevel.INFO
                        )
                    )

                    val channel = FileOutputStream(pfd.fileDescriptor).channel
                    schedule.forEachIndexed { idx, pattern ->
                        onPassProgress(idx + 1, totalPasses, pattern.passLabel())
                        onStatusLog(
                            createLogEntry(
                                "Pass ${idx + 1}/$totalPasses: Writing ${pattern.passLabel()}...",
                                ShredLogLevel.PASS
                            )
                        )
                        val isLast = idx == totalPasses - 1
                        val md = if (isLast && verifyFinalPass) java.security.MessageDigest.getInstance("SHA-256") else null

                        channel.position(0L)
                        writePatternToChannel(channel, wipeLen, pattern, buffer, md)
                        pfd.fileDescriptor.sync()
                        onStatusLog(
                            createLogEntry(
                                "Pass ${idx + 1}/$totalPasses flushed via fsync()",
                                ShredLogLevel.INFO
                            )
                        )

                        if (md != null) {
                            finalSampleDigest = md.digest()
                        }
                    }

                    if (verifyFinalPass && finalSampleDigest != null) {
                        onStatusLog(createLogEntry("Verifying final pass with SHA-256 read-back...", ShredLogLevel.VERIFY))
                        verified = verifyFinalPassBytes(resolver, activeUri, wipeLen, finalSampleDigest!!)
                        onStatusLog(
                            createLogEntry(
                                if (verified) "SHA-256 sector verification PASSED" else "SHA-256 read-back did not match",
                                if (verified) ShredLogLevel.SUCCESS else ShredLogLevel.WARNING
                            )
                        )
                    }
                    runCatching {
                        channel.truncate(0L)
                        channel.force(true)
                        onStatusLog(createLogEntry("Truncated file extent to 0 bytes", ShredLogLevel.INFO))
                    }
                }
            } else {
                // Fallback for providers that only support write streams ("wt" / "w")
                val wipeLen = maxOf(actualSize, MIN_OVERWRITE_BYTES)
                var finalSampleDigest: ByteArray? = null
                onStatusLog(
                    createLogEntry(
                        "Target ${target.displayName}: ${MetadataEngine.formatBytes(wipeLen)} via provider write stream ($totalPasses passes)",
                        ShredLogLevel.INFO
                    )
                )
                schedule.forEachIndexed { idx, pattern ->
                    onPassProgress(idx + 1, totalPasses, pattern.passLabel())
                    onStatusLog(
                        createLogEntry(
                            "Pass ${idx + 1}/$totalPasses: Writing ${pattern.passLabel()}...",
                            ShredLogLevel.PASS
                        )
                    )
                    val isLast = idx == totalPasses - 1
                    val md = if (isLast && verifyFinalPass) java.security.MessageDigest.getInstance("SHA-256") else null

                    val outStream = (runCatching { resolver.openOutputStream(activeUri, "wt") }.getOrNull()
                        ?: resolver.openOutputStream(activeUri, "w"))
                        ?: error("Selected file is read-only or provider denied write access.")

                    outStream.use { os ->
                        var remaining = wipeLen
                        while (remaining > 0L) {
                            val toWrite = minOf(remaining, buffer.size.toLong()).toInt()
                            fillPattern(buffer, toWrite, pattern)
                            os.write(buffer, 0, toWrite)
                            md?.update(buffer, 0, toWrite)
                            remaining -= toWrite
                        }
                        os.flush()
                        if (os is FileOutputStream) {
                            runCatching { os.fd.sync() }
                        }
                    }
                    if (md != null) finalSampleDigest = md.digest()
                }
                if (verifyFinalPass && finalSampleDigest != null) {
                    onStatusLog(createLogEntry("Verifying final pass with SHA-256 read-back...", ShredLogLevel.VERIFY))
                    verified = verifyFinalPassBytes(resolver, activeUri, wipeLen, finalSampleDigest!!)
                    onStatusLog(
                        createLogEntry(
                            if (verified) "SHA-256 sector verification PASSED" else "SHA-256 read-back did not match",
                            if (verified) ShredLogLevel.SUCCESS else ShredLogLevel.WARNING
                        )
                    )
                }
                note = "Overwritten via provider write stream"
            }

            // Scramble directory entry filename before unlinking when supported by provider
            var renamed = false
            if (scrambleFileName && DocumentsContract.isDocumentUri(context, activeUri)) {
                val randomName = generateObfuscatedName()
                val renamedUri = runCatching {
                    DocumentsContract.renameDocument(resolver, activeUri, randomName)
                }.getOrNull()
                if (renamedUri != null) {
                    activeUri = renamedUri
                    renamed = true
                    onStatusLog(createLogEntry("Scrambled directory name -> $randomName", ShredLogLevel.VERIFY))
                }
            }

            // Permanently delete the document
            onStatusLog(createLogEntry("Unlinking ${target.displayName} permanently...", ShredLogLevel.INFO))
            val deleted = deleteUriSafely(context, activeUri)
            if (!deleted && note == null) {
                note = "Sectors wiped, but storage provider prevented automatic unlink."
            }
            onStatusLog(
                createLogEntry(
                    if (deleted) "Unlinked ${target.displayName} permanently" else "Sectors wiped; storage provider blocked unlink",
                    if (deleted) ShredLogLevel.SUCCESS else ShredLogLevel.WARNING
                )
            )

            ShredFileResult(
                originalName = target.displayName,
                sizeBytes = actualSize,
                passesCompleted = totalPasses,
                verified = verified,
                renamedBeforeDelete = renamed,
                deleted = deleted,
                note = note
            )
        } finally {
            SecureMemory.zeroize(buffer)
        }
    }

    /**
     * Direct java.io.File multi-pass sector shredder (used for app-local files and deterministic JVM/Robolectric tests).
     */
    fun shredFile(
        file: File,
        standard: ShredStandard,
        scrambleFileName: Boolean = true,
        verifyFinalPass: Boolean = true,
        deleteAfter: Boolean = true,
        onStatusLog: (ShredLogEntry) -> Unit = {},
        onPassProgress: (currentPass: Int, totalPasses: Int, passLabel: String) -> Unit = { _, _, _ -> }
    ): Result<ShredFileResult> = runCatching {
        require(file.exists() && file.isFile) { "Target file does not exist: ${file.name}" }
        val originalName = file.name
        val originalSize = file.length()
        val wipeLen = maxOf(originalSize, MIN_OVERWRITE_BYTES)
        val schedule = getPassSchedule(standard)
        val totalPasses = schedule.size
        val buffer = ByteArray(SECTOR_BUFFER_SIZE)
        var verified = false
        var renamed = false
        var activeFile = file

        try {
            var expectedFinalDigest: ByteArray? = null
            onStatusLog(
                createLogEntry(
                    "Target $originalName: ${MetadataEngine.formatBytes(wipeLen)} aligned for $totalPasses passes",
                    ShredLogLevel.INFO
                )
            )

            RandomAccessFile(activeFile, "rws").use { raf ->
                val channel = raf.channel
                schedule.forEachIndexed { idx, pattern ->
                    onPassProgress(idx + 1, totalPasses, pattern.passLabel())
                    onStatusLog(
                        createLogEntry(
                            "Pass ${idx + 1}/$totalPasses: Writing ${pattern.passLabel()}...",
                            ShredLogLevel.PASS
                        )
                    )
                    val isLast = idx == totalPasses - 1
                    val md = if (isLast && verifyFinalPass) java.security.MessageDigest.getInstance("SHA-256") else null

                    channel.position(0L)
                    writePatternToChannel(channel, wipeLen, pattern, buffer, md)
                    channel.force(true)
                    raf.fd.sync()
                    onStatusLog(
                        createLogEntry(
                            "Pass ${idx + 1}/$totalPasses synced to disk (fsync)",
                            ShredLogLevel.INFO
                        )
                    )

                    if (md != null) expectedFinalDigest = md.digest()
                }
            }

            if (verifyFinalPass && expectedFinalDigest != null) {
                onStatusLog(createLogEntry("Verifying final pass with SHA-256 read-back...", ShredLogLevel.VERIFY))
                val readDigest = java.security.MessageDigest.getInstance("SHA-256")
                activeFile.inputStream().use { input ->
                    val verifyBuf = ByteArray(SECTOR_BUFFER_SIZE)
                    var left = wipeLen
                    while (left > 0L) {
                        val n = input.read(verifyBuf, 0, minOf(left, verifyBuf.size.toLong()).toInt())
                        if (n <= 0) break
                        readDigest.update(verifyBuf, 0, n)
                        left -= n
                    }
                    SecureMemory.zeroize(verifyBuf)
                    verified = left == 0L && readDigest.digest().contentEquals(expectedFinalDigest)
                }
                onStatusLog(
                    createLogEntry(
                        if (verified) "SHA-256 sector verification PASSED" else "SHA-256 verification FAILED",
                        if (verified) ShredLogLevel.SUCCESS else ShredLogLevel.WARNING
                    )
                )
            }

            if (scrambleFileName && deleteAfter) {
                runCatching {
                    RandomAccessFile(activeFile, "rws").use { raf ->
                        raf.setLength(0L)
                        raf.fd.sync()
                    }
                }
                val parent = activeFile.parentFile
                if (parent != null) {
                    val obfuscated = generateObfuscatedName()
                    val renamedFile = File(parent, obfuscated)
                    if (activeFile.renameTo(renamedFile)) {
                        activeFile = renamedFile
                        renamed = true
                        onStatusLog(createLogEntry("Scrambled filename -> $obfuscated", ShredLogLevel.VERIFY))
                    }
                }
            } else if (deleteAfter) {
                runCatching {
                    RandomAccessFile(activeFile, "rws").use { raf ->
                        raf.setLength(0L)
                        raf.fd.sync()
                    }
                }
            }

            val deleted = if (deleteAfter) activeFile.delete() else false
            if (deleteAfter) {
                onStatusLog(
                    createLogEntry(
                        if (deleted) "Unlinked $originalName permanently" else "Failed to unlink $originalName",
                        if (deleted) ShredLogLevel.SUCCESS else ShredLogLevel.WARNING
                    )
                )
            }

            ShredFileResult(
                originalName = originalName,
                sizeBytes = originalSize,
                passesCompleted = totalPasses,
                verified = verified,
                renamedBeforeDelete = renamed,
                deleted = deleted
            )
        } finally {
            SecureMemory.zeroize(buffer)
        }
    }

    private fun writePatternToChannel(
        channel: java.nio.channels.FileChannel,
        totalBytes: Long,
        pattern: ShredPassPattern,
        buffer: ByteArray,
        digest: java.security.MessageDigest?
    ) {
        var remaining = totalBytes
        while (remaining > 0L) {
            val chunkLen = minOf(remaining, buffer.size.toLong()).toInt()
            fillPattern(buffer, chunkLen, pattern)
            val byteBuf = java.nio.ByteBuffer.wrap(buffer, 0, chunkLen)
            while (byteBuf.hasRemaining()) {
                channel.write(byteBuf)
            }
            digest?.update(buffer, 0, chunkLen)
            remaining -= chunkLen
        }
    }

    private fun fillPattern(buffer: ByteArray, length: Int, pattern: ShredPassPattern) {
        when (pattern) {
            is ShredPassPattern.Fixed -> buffer.fill(pattern.byte, 0, length)
            is ShredPassPattern.Repeating3 -> {
                for (i in 0 until length) {
                    buffer[i] = when (i % 3) {
                        0 -> pattern.b0
                        1 -> pattern.b1
                        else -> pattern.b2
                    }
                }
            }
            is ShredPassPattern.Csprng -> {
                if (length == buffer.size) {
                    secureRandom.nextBytes(buffer)
                } else {
                    val temp = ByteArray(length)
                    secureRandom.nextBytes(temp)
                    System.arraycopy(temp, 0, buffer, 0, length)
                    SecureMemory.zeroize(temp)
                }
            }
        }
    }

    private fun verifyFinalPassBytes(
        resolver: android.content.ContentResolver,
        uri: Uri,
        expectedBytes: Long,
        expectedDigest: ByteArray
    ): Boolean = runCatching {
        val verifyDigest = java.security.MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(SECTOR_BUFFER_SIZE)
        try {
            resolver.openInputStream(uri)?.use { input ->
                var remaining = expectedBytes
                while (remaining > 0L) {
                    val read = input.read(buf, 0, minOf(remaining, buf.size.toLong()).toInt())
                    if (read <= 0) break
                    verifyDigest.update(buf, 0, read)
                    remaining -= read
                }
                remaining == 0L && verifyDigest.digest().contentEquals(expectedDigest)
            } ?: false
        } finally {
            SecureMemory.zeroize(buf)
        }
    }.getOrDefault(false)

    private fun deleteUriSafely(context: Context, uri: Uri): Boolean {
        val docDeleted = runCatching {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } else false
        }.getOrDefault(false)
        if (docDeleted) return true

        val resolverDeleted = runCatching {
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
        if (resolverDeleted) return true

        if (uri.scheme == "file") {
            val path = uri.path
            if (!path.isNullOrBlank()) {
                return runCatching { File(path).delete() }.getOrDefault(false)
            }
        }
        return false
    }

    private fun generateObfuscatedName(): String {
        val bytes = ByteArray(10)
        secureRandom.nextBytes(bytes)
        val hex = bytes.joinToString("") { "%02x".format(it) }
        return "$hex.tmp"
    }

    private fun ShredPassPattern.passLabel(): String = when (this) {
        is ShredPassPattern.Fixed -> label
        is ShredPassPattern.Repeating3 -> label
        is ShredPassPattern.Csprng -> label
    }
}
