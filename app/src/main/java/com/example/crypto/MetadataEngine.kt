package com.example.crypto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class MetadataSeverity(val label: String, val weight: Int) {
    HIGH("HIGH RISK", 22),
    MEDIUM("MODERATE", 10),
    INFO("INFO", 2)
}

enum class MetadataCategory(val label: String) {
    LOCATION("Location & GPS"),
    DEVICE("Device & Camera"),
    IDENTITY("Author & Identity"),
    TIMESTAMPS("Timestamps"),
    SOFTWARE("Software & App"),
    CONTAINER("Container & File")
}

data class MetadataEntry(
    val key: String,
    val value: String,
    val category: MetadataCategory,
    val severity: MetadataSeverity,
    val source: String
)

data class MetadataScanResult(
    val fileName: String,
    val fileFormat: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val riskScore: Int,
    val entries: List<MetadataEntry>,
    val canScrubLosslessly: Boolean,
    val scrubSummary: String
)

data class MetadataScrubResult(
    val originalFileName: String,
    val cleanFileName: String,
    val mimeType: String,
    val originalSizeBytes: Long,
    val cleanSizeBytes: Long,
    val removedCount: Int,
    val scrubMethod: String,
    val cleanBytes: ByteArray
)

/**
 * 100% offline forensic metadata scanner, lossless metadata scrubber, and structured metadata scraper.
 * Supports JPEG (EXIF/XMP/IPTC/COM), PNG (tEXt/iTXt/zTXt/eXIf/tIME/pHYs),
 * PDF (/Info dictionary + XMP length-preserving redaction), and Office/ZIP archives (DOCX/XLSX/PPTX/ODT/ZIP).
 */
object MetadataEngine {

    private const val MAX_IN_MEMORY_BYTES = 32 * 1024 * 1024 // 32 MB cap for in-memory inspection
    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )
    private val PNG_SAFE_CHUNKS = setOf("IHDR", "PLTE", "IDAT", "IEND", "tRNS", "gAMA", "sRGB", "cHRM")
    private val PDF_INFO_KEYS = listOf(
        "Author" to Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH),
        "Creator" to Pair(MetadataCategory.SOFTWARE, MetadataSeverity.MEDIUM),
        "Producer" to Pair(MetadataCategory.SOFTWARE, MetadataSeverity.MEDIUM),
        "Title" to Pair(MetadataCategory.IDENTITY, MetadataSeverity.MEDIUM),
        "Subject" to Pair(MetadataCategory.IDENTITY, MetadataSeverity.MEDIUM),
        "Keywords" to Pair(MetadataCategory.IDENTITY, MetadataSeverity.MEDIUM),
        "CreationDate" to Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM),
        "ModDate" to Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)
    )

    fun scanUri(context: Context, uri: Uri): Result<MetadataScanResult> = runCatching {
        val fileName = FileCryptoEngine.resolveDisplayName(context, uri)
        val mimeHint = context.contentResolver.getType(uri)
        val bytes = readBoundedBytes(context, uri)
        try {
            scanBytes(bytes, fileName, mimeHint)
        } finally {
            SecureMemory.zeroize(bytes)
        }
    }

    fun scrubUri(context: Context, uri: Uri): Result<MetadataScrubResult> = runCatching {
        val fileName = FileCryptoEngine.resolveDisplayName(context, uri)
        val mimeHint = context.contentResolver.getType(uri)
        val bytes = readBoundedBytes(context, uri)
        try {
            scrubBytes(bytes, fileName, mimeHint)
        } finally {
            SecureMemory.zeroize(bytes)
        }
    }

    fun scanBytes(bytes: ByteArray, fileName: String, mimeHint: String? = null): MetadataScanResult {
        val format = detectFormat(bytes, fileName, mimeHint)
        val mime = mimeHint?.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: resolveMimeType(fileName, format)
        val entries = mutableListOf<MetadataEntry>()

        when (format) {
            "JPEG" -> {
                scanJpegSegments(bytes, entries)
                scanExifSafely(bytes, entries)
            }
            "PNG" -> {
                scanPngChunks(bytes, entries)
                scanImageDimensions(bytes, entries, "PNG")
            }
            "PDF" -> scanPdfMetadata(bytes, entries)
            "OFFICE_ZIP", "ZIP" -> scanZipOfficeMetadata(bytes, entries)
            else -> {
                scanExifSafely(bytes, entries)
                scanImageDimensions(bytes, entries, format)
            }
        }

        val deduped = entries
            .distinctBy { "${it.source}:${it.key}:${it.value}" }
            .sortedWith(compareByDescending<MetadataEntry> { it.severity.weight }.thenBy { it.category.ordinal })

        val risk = computeRiskScore(deduped)
        val lossless = format in setOf("JPEG", "PNG", "PDF", "OFFICE_ZIP", "ZIP")
        val summary = when (format) {
            "JPEG" -> "Lossless segment strip (removes APP1-APP15 EXIF/GPS/XMP/IPTC & COM without re-encoding)"
            "PNG" -> "Lossless chunk strip (removes tEXt, iTXt, zTXt, eXIf, tIME & ancillary metadata)"
            "PDF" -> "Length-preserving /Info & XMP redaction (preserves PDF cross-reference offsets)"
            "OFFICE_ZIP", "ZIP" -> "Sanitizes docProps/core.xml, app.xml, entry timestamps & archive comments"
            else -> "Clean image re-encode fallback (when decodable as raster image)"
        }

        return MetadataScanResult(
            fileName = fileName,
            fileFormat = format,
            mimeType = mime,
            fileSizeBytes = bytes.size.toLong(),
            riskScore = risk,
            entries = deduped,
            canScrubLosslessly = lossless,
            scrubSummary = summary
        )
    }

    fun scrubBytes(bytes: ByteArray, fileName: String, mimeHint: String? = null): MetadataScrubResult {
        val preScan = scanBytes(bytes, fileName, mimeHint)
        val format = preScan.fileFormat
        val mime = preScan.mimeType

        val (cleanBytes, method) = when (format) {
            "JPEG" -> Pair(scrubJpegLossless(bytes), "Lossless JPEG APP/COM segment strip")
            "PNG" -> Pair(scrubPngLossless(bytes), "Lossless PNG ancillary chunk strip")
            "PDF" -> Pair(scrubPdfLengthPreserving(bytes), "Length-preserving PDF /Info & XMP redaction")
            "OFFICE_ZIP", "ZIP" -> Pair(scrubZipOfficeArchive(bytes), "Office/ZIP docProps & archive sanitizer")
            else -> {
                val reencoded = tryCleanImageReencode(bytes, format)
                if (reencoded != null) {
                    Pair(reencoded, "Clean raster pixel re-encode (metadata dropped)")
                } else {
                    Pair(bytes.copyOf(), "No removable metadata container detected (bytes preserved)")
                }
            }
        }

        val postScan = scanBytes(cleanBytes, fileName, mime)
        val sensitivePre = preScan.entries.count { it.severity != MetadataSeverity.INFO }
        val sensitivePost = postScan.entries.count { it.severity != MetadataSeverity.INFO }
        val removed = (preScan.entries.size - postScan.entries.size).coerceAtLeast(
            (sensitivePre - sensitivePost).coerceAtLeast(0)
        )

        return MetadataScrubResult(
            originalFileName = fileName,
            cleanFileName = buildCleanFileName(fileName, format, mime),
            mimeType = mime,
            originalSizeBytes = bytes.size.toLong(),
            cleanSizeBytes = cleanBytes.size.toLong(),
            removedCount = removed,
            scrubMethod = method,
            cleanBytes = cleanBytes
        )
    }

    fun exportScanReportJson(results: List<MetadataScanResult>): String = buildString {
        appendLine("{")
        appendLine("  \"tool\": \"CipherVault Offline Metadata Scraper\",")
        appendLine("  \"fileCount\": ${results.size},")
        appendLine("  \"totalTags\": ${results.sumOf { it.entries.size }},")
        appendLine("  \"files\": [")
        results.forEachIndexed { idx, res ->
            appendLine("    {")
            appendLine("      \"fileName\": ${jsonEscape(res.fileName)},")
            appendLine("      \"format\": ${jsonEscape(res.fileFormat)},")
            appendLine("      \"mimeType\": ${jsonEscape(res.mimeType)},")
            appendLine("      \"sizeBytes\": ${res.fileSizeBytes},")
            appendLine("      \"riskScore\": ${res.riskScore},")
            appendLine("      \"metadataCount\": ${res.entries.size},")
            appendLine("      \"entries\": [")
            res.entries.forEachIndexed { eIdx, e ->
                val comma = if (eIdx < res.entries.lastIndex) "," else ""
                appendLine(
                    "        {\"key\": ${jsonEscape(e.key)}, \"value\": ${jsonEscape(e.value)}, " +
                        "\"category\": ${jsonEscape(e.category.name)}, \"severity\": ${jsonEscape(e.severity.name)}, " +
                        "\"source\": ${jsonEscape(e.source)}}$comma"
                )
            }
            appendLine("      ]")
            val fileComma = if (idx < results.lastIndex) "," else ""
            appendLine("    }$fileComma")
        }
        appendLine("  ]")
        append("}")
    }

    fun exportScanReportText(results: List<MetadataScanResult>): String = buildString {
        appendLine("=== CIPHERVAULT METADATA SCRAPER REPORT ===")
        appendLine("Files Inspected : ${results.size}")
        appendLine("Total Metadata  : ${results.sumOf { it.entries.size }} tag(s)")
        appendLine()
        results.forEachIndexed { idx, res ->
            appendLine("[${idx + 1}] ${res.fileName} (${res.fileFormat}, ${formatBytes(res.fileSizeBytes)})")
            appendLine("    Privacy Exposure Score: ${res.riskScore}/100")
            if (res.entries.isEmpty()) {
                appendLine("    No hidden metadata detected.")
            } else {
                res.entries.forEach { e ->
                    appendLine("    - [${e.severity.label}] (${e.category.label} / ${e.source}) ${e.key}: ${e.value}")
                }
            }
            appendLine()
        }
    }.trimEnd()

    fun resolveMimeType(fileName: String, format: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            format == "JPEG" || ext == "jpg" || ext == "jpeg" -> "image/jpeg"
            format == "PNG" || ext == "png" -> "image/png"
            format == "PDF" || ext == "pdf" -> "application/pdf"
            ext == "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            ext == "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            ext == "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            ext == "odt" -> "application/vnd.oasis.opendocument.text"
            format == "ZIP" || format == "OFFICE_ZIP" || ext == "zip" -> "application/zip"
            format == "WEBP" || ext == "webp" -> "image/webp"
            format == "HEIF" || ext == "heic" || ext == "heif" -> "image/heif"
            else -> "application/octet-stream"
        }
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
    }

    private fun readBoundedBytes(context: Context, uri: Uri): ByteArray {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Unable to open selected file for metadata inspection.")
        return input.use { stream ->
            val baos = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = stream.read(buf)
                if (read == -1) break
                total += read
                if (total > MAX_IN_MEMORY_BYTES) {
                    error("File exceeds 32 MB in-memory metadata inspection limit.")
                }
                baos.write(buf, 0, read)
            }
            baos.toByteArray()
        }
    }

    private fun detectFormat(bytes: ByteArray, fileName: String, mimeHint: String? = null): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) return "JPEG"

        if (bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(PNG_SIGNATURE)) return "PNG"

        if (bytes.size >= 5 && String(bytes, 0, 5, Charsets.US_ASCII) == "%PDF-") return "PDF"

        if (bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte())
        ) {
            val lower = fileName.lowercase(Locale.US)
            val mimeLower = mimeHint.orEmpty().lowercase(Locale.US)
            return if (lower.endsWith(".docx") || lower.endsWith(".xlsx") || lower.endsWith(".pptx") || lower.endsWith(".odt") ||
                mimeLower.contains("openxmlformats") || mimeLower.contains("opendocument")
            ) {
                "OFFICE_ZIP"
            } else {
                "ZIP"
            }
        }

        if (bytes.size >= 12 &&
            String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP"
        ) return "WEBP"

        if (bytes.size >= 12 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp") {
            val brand = String(bytes, 8, 4, Charsets.US_ASCII).lowercase(Locale.US)
            if (brand.startsWith("heic") || brand.startsWith("heix") || brand.startsWith("mif1") || brand.startsWith("hevc")) {
                return "HEIF"
            }
        }

        val ext = fileName.substringAfterLast('.', "").uppercase(Locale.US)
        if (ext.isNotBlank() && ext.length <= 8 && fileName.contains('.')) {
            return ext
        }
        return when (mimeHint?.lowercase(Locale.US)) {
            "image/jpeg", "image/jpg" -> "JPEG"
            "image/png" -> "PNG"
            "image/webp" -> "WEBP"
            "image/heic", "image/heif" -> "HEIF"
            "application/pdf" -> "PDF"
            else -> "BINARY"
        }
    }

    private fun computeRiskScore(entries: List<MetadataEntry>): Int {
        if (entries.isEmpty()) return 0
        val raw = entries.sumOf { it.severity.weight }
        return raw.coerceIn(0, 100)
    }

    fun buildCleanFileName(original: String, format: String = "", mimeType: String = ""): String {
        val dot = original.lastIndexOf('.')
        if (dot > 0 && dot < original.lastIndex) {
            return "${original.substring(0, dot)}_clean${original.substring(dot)}"
        }
        val inferredExt = when {
            format == "JPEG" || mimeType == "image/jpeg" -> ".jpg"
            format == "PNG" || mimeType == "image/png" -> ".png"
            format == "WEBP" || mimeType == "image/webp" -> ".webp"
            format == "HEIF" || mimeType == "image/heic" || mimeType == "image/heif" -> ".png"
            format == "PDF" || mimeType == "application/pdf" -> ".pdf"
            mimeType.contains("wordprocessingml") -> ".docx"
            mimeType.contains("spreadsheetml") -> ".xlsx"
            mimeType.contains("presentationml") -> ".pptx"
            mimeType.contains("opendocument.text") -> ".odt"
            format == "ZIP" || format == "OFFICE_ZIP" || mimeType == "application/zip" -> ".zip"
            else -> ""
        }
        return "${original}_clean$inferredExt"
    }

    // --- JPEG SCAN & LOSSLESS SCRUB ---

    private fun scanJpegSegments(bytes: ByteArray, out: MutableList<MetadataEntry>) {
        var offset = 2 // Skip SOI (FF D8)
        while (offset + 4 <= bytes.size) {
            if (bytes[offset] != 0xFF.toByte()) break
            while (offset < bytes.size && bytes[offset] == 0xFF.toByte()) offset++
            if (offset >= bytes.size) break
            val marker = bytes[offset].toInt() and 0xFF
            offset++
            if (marker == 0xD9 || marker == 0xDA) break // EOI or SOS (start of compressed scan)
            if (marker in 0xD0..0xD7 || marker == 0x01) continue // Standalone markers

            if (offset + 2 > bytes.size) break
            val segLen = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
            if (segLen < 2 || offset + segLen > bytes.size) break
            val payloadStart = offset + 2
            val payloadLen = segLen - 2

            when (marker) {
                0xFE -> { // COM comment
                    val comment = String(bytes, payloadStart, payloadLen, Charsets.UTF_8).trim()
                    if (comment.isNotEmpty()) {
                        out.add(
                            MetadataEntry(
                                key = "JPEG Comment (COM)",
                                value = comment.take(240),
                                category = MetadataCategory.IDENTITY,
                                severity = MetadataSeverity.MEDIUM,
                                source = "JPEG-COM"
                            )
                        )
                    }
                }
                0xE1 -> { // APP1 (EXIF or XMP)
                    val headerText = String(bytes, payloadStart, minOf(payloadLen, 32), Charsets.ISO_8859_1)
                    if (headerText.startsWith("http://ns.adobe.com/xap/")) {
                        val xml = String(bytes, payloadStart, payloadLen, Charsets.UTF_8)
                        extractXmpEntries(xml, out, "JPEG-XMP")
                    } else if (headerText.startsWith("Exif\u0000\u0000")) {
                        out.add(
                            MetadataEntry(
                                key = "EXIF Segment (APP1)",
                                value = "$payloadLen bytes present",
                                category = MetadataCategory.DEVICE,
                                severity = MetadataSeverity.MEDIUM,
                                source = "JPEG-APP1"
                            )
                        )
                    }
                }
                0xED -> { // APP13 IPTC / Photoshop
                    out.add(
                        MetadataEntry(
                            key = "IPTC / Photoshop Block (APP13)",
                            value = "$payloadLen bytes embedded",
                            category = MetadataCategory.SOFTWARE,
                            severity = MetadataSeverity.MEDIUM,
                            source = "JPEG-APP13"
                        )
                    )
                }
                0xE2 -> { // APP2 ICC Profile
                    out.add(
                        MetadataEntry(
                            key = "Color Profile (APP2/ICC)",
                            value = "$payloadLen bytes",
                            category = MetadataCategory.CONTAINER,
                            severity = MetadataSeverity.INFO,
                            source = "JPEG-APP2"
                        )
                    )
                }
            }
            offset += segLen
        }
    }

    private fun scrubJpegLossless(bytes: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream(bytes.size)
        baos.write(0xFF)
        baos.write(0xD8) // SOI

        var offset = 2
        while (offset + 2 <= bytes.size) {
            if (bytes[offset] != 0xFF.toByte()) {
                baos.write(bytes, offset, bytes.size - offset)
                break
            }
            val markerStart = offset
            while (offset < bytes.size && bytes[offset] == 0xFF.toByte()) offset++
            if (offset >= bytes.size) break
            val marker = bytes[offset].toInt() and 0xFF
            offset++

            if (marker == 0xDA) {
                // Start of Scan: copy marker + entire remaining entropy-coded image + EOI untouched
                baos.write(bytes, markerStart, bytes.size - markerStart)
                break
            }
            if (marker == 0xD9) {
                baos.write(0xFF)
                baos.write(0xD9)
                break
            }
            if (marker in 0xD0..0xD7 || marker == 0x01) {
                baos.write(0xFF)
                baos.write(marker)
                continue
            }
            if (offset + 2 > bytes.size) break
            val segLen = ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)
            if (segLen < 2 || offset + segLen > bytes.size) break

            val isMetadataSegment = (marker in 0xE1..0xEF) || marker == 0xFE
            if (!isMetadataSegment) {
                baos.write(0xFF)
                baos.write(marker)
                baos.write(bytes, offset, segLen)
            }
            offset += segLen
        }
        return baos.toByteArray()
    }

    // --- ANDROID EXIF SCANNER ---

    private fun scanExifSafely(bytes: ByteArray, out: MutableList<MetadataEntry>) {
        runCatching {
            val exif = ExifInterface(ByteArrayInputStream(bytes))
            val latLong = FloatArray(2)
            if (exif.getLatLong(latLong)) {
                out.add(
                    MetadataEntry(
                        key = "GPS Coordinates",
                        value = String.format(Locale.US, "%.6f, %.6f", latLong[0], latLong[1]),
                        category = MetadataCategory.LOCATION,
                        severity = MetadataSeverity.HIGH,
                        source = "EXIF"
                    )
                )
            }
            val exifTags = listOf(
                Triple(ExifInterface.TAG_GPS_ALTITUDE, "GPS Altitude", Pair(MetadataCategory.LOCATION, MetadataSeverity.HIGH)),
                Triple(ExifInterface.TAG_MAKE, "Camera Make", Pair(MetadataCategory.DEVICE, MetadataSeverity.HIGH)),
                Triple(ExifInterface.TAG_MODEL, "Camera Model", Pair(MetadataCategory.DEVICE, MetadataSeverity.HIGH)),
                Triple(ExifInterface.TAG_ARTIST, "Artist / Owner", Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)),
                Triple(ExifInterface.TAG_COPYRIGHT, "Copyright", Pair(MetadataCategory.IDENTITY, MetadataSeverity.MEDIUM)),
                Triple(ExifInterface.TAG_USER_COMMENT, "User Comment", Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)),
                Triple(ExifInterface.TAG_IMAGE_DESCRIPTION, "Description", Pair(MetadataCategory.IDENTITY, MetadataSeverity.MEDIUM)),
                Triple(ExifInterface.TAG_SOFTWARE, "Software / OS", Pair(MetadataCategory.SOFTWARE, MetadataSeverity.MEDIUM)),
                Triple(ExifInterface.TAG_DATETIME_ORIGINAL, "Date Taken", Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)),
                Triple(ExifInterface.TAG_DATETIME, "Modified Timestamp", Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)),
                Triple(ExifInterface.TAG_DATETIME_DIGITIZED, "Digitized Timestamp", Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)),
                Triple(ExifInterface.TAG_IMAGE_UNIQUE_ID, "Unique Image ID", Pair(MetadataCategory.DEVICE, MetadataSeverity.HIGH))
            )
            for ((tag, label, meta) in exifTags) {
                val value = exif.getAttribute(tag)?.trim()
                if (!value.isNullOrBlank()) {
                    out.add(
                        MetadataEntry(
                            key = label,
                            value = value.take(200),
                            category = meta.first,
                            severity = meta.second,
                            source = "EXIF"
                        )
                    )
                }
            }
        }
    }

    // --- PNG SCAN & LOSSLESS SCRUB ---

    private fun scanPngChunks(bytes: ByteArray, out: MutableList<MetadataEntry>) {
        var offset = 8 // skip PNG signature
        while (offset + 12 <= bytes.size) {
            val length = ByteBuffer.wrap(bytes, offset, 4).int
            if (length < 0 || offset + 12L + length > bytes.size) break
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            val dataStart = offset + 8

            when (type) {
                "tEXt", "iTXt" -> {
                    val raw = String(bytes, dataStart, length, Charsets.ISO_8859_1)
                    val nul = raw.indexOf('\u0000')
                    val key = if (nul > 0) raw.substring(0, nul) else type
                    val value = if (nul >= 0) raw.substring(nul + 1).replace("\u0000", " ").trim() else raw.trim()
                    if (value.isNotEmpty()) {
                        val lowerKey = key.lowercase(Locale.US)
                        val (cat, sev) = when {
                            lowerKey.contains("author") || lowerKey.contains("copyright") || lowerKey.contains("comment") ->
                                Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)
                            lowerKey.contains("gps") || lowerKey.contains("location") ->
                                Pair(MetadataCategory.LOCATION, MetadataSeverity.HIGH)
                            lowerKey.contains("software") || lowerKey.contains("xml") || lowerKey.contains("source") ->
                                Pair(MetadataCategory.SOFTWARE, MetadataSeverity.MEDIUM)
                            lowerKey.contains("time") || lowerKey.contains("date") ->
                                Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)
                            else -> Pair(MetadataCategory.CONTAINER, MetadataSeverity.MEDIUM)
                        }
                        out.add(MetadataEntry(key, value.take(240), cat, sev, "PNG-$type"))
                    }
                }
                "zTXt" -> {
                    val nul = (dataStart until dataStart + length).firstOrNull { bytes[it] == 0.toByte() }
                    val key = if (nul != null && nul > dataStart) {
                        String(bytes, dataStart, nul - dataStart, Charsets.ISO_8859_1)
                    } else "Compressed Text"
                    out.add(
                        MetadataEntry(
                            key = key,
                            value = "Compressed metadata block ($length bytes)",
                            category = MetadataCategory.SOFTWARE,
                            severity = MetadataSeverity.MEDIUM,
                            source = "PNG-zTXt"
                        )
                    )
                }
                "eXIf" -> {
                    out.add(
                        MetadataEntry(
                            key = "Embedded EXIF Chunk",
                            value = "$length bytes inside PNG",
                            category = MetadataCategory.DEVICE,
                            severity = MetadataSeverity.HIGH,
                            source = "PNG-eXIf"
                        )
                    )
                }
                "tIME" -> {
                    if (length == 7) {
                        val year = ((bytes[dataStart].toInt() and 0xFF) shl 8) or (bytes[dataStart + 1].toInt() and 0xFF)
                        val month = bytes[dataStart + 2].toInt() and 0xFF
                        val day = bytes[dataStart + 3].toInt() and 0xFF
                        val hour = bytes[dataStart + 4].toInt() and 0xFF
                        val min = bytes[dataStart + 5].toInt() and 0xFF
                        val sec = bytes[dataStart + 6].toInt() and 0xFF
                        val ts = String.format(Locale.US, "%04d-%02d-%02d %02d:%02d:%02d UTC", year, month, day, hour, min, sec)
                        out.add(MetadataEntry("PNG Last Modified (tIME)", ts, MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM, "PNG-tIME"))
                    }
                }
                "pHYs" -> {
                    out.add(
                        MetadataEntry(
                            key = "Physical Pixel Dimensions (pHYs)",
                            value = "$length bytes",
                            category = MetadataCategory.CONTAINER,
                            severity = MetadataSeverity.INFO,
                            source = "PNG-pHYs"
                        )
                    )
                }
            }
            if (type == "IEND") break
            offset += 12 + length
        }
    }

    private fun scrubPngLossless(bytes: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream(bytes.size)
        baos.write(PNG_SIGNATURE)
        var offset = 8
        while (offset + 12 <= bytes.size) {
            val length = ByteBuffer.wrap(bytes, offset, 4).int
            if (length < 0 || offset + 12L + length > bytes.size) break
            val type = String(bytes, offset + 4, 4, Charsets.US_ASCII)
            val totalChunkBytes = 12 + length
            if (type in PNG_SAFE_CHUNKS) {
                baos.write(bytes, offset, totalChunkBytes)
            }
            offset += totalChunkBytes
            if (type == "IEND") break
        }
        return baos.toByteArray()
    }

    // --- PDF SCAN & LENGTH-PRESERVING SCRUB ---

    private fun scanPdfMetadata(bytes: ByteArray, out: MutableList<MetadataEntry>) {
        val text = String(bytes, Charsets.ISO_8859_1)
        for ((key, meta) in PDF_INFO_KEYS) {
            val regex = Regex("/$key\\s*\\(((?:\\\\.|[^)\\\\]){1,240})\\)")
            val match = regex.find(text)
            val value = match?.groupValues?.getOrNull(1)
                ?.replace("\\(", "(")
                ?.replace("\\)", ")")
                ?.replace("\\\\", "\\")
                ?.trim()
            if (!value.isNullOrBlank()) {
                out.add(MetadataEntry("PDF /$key", value, meta.first, meta.second, "PDF-Info"))
            }
        }
        val xmpRegex = Regex("<x:xmpmeta[\\s\\S]*?</x:xmpmeta>")
        val xmpMatch = xmpRegex.find(text)
        if (xmpMatch != null) {
            extractXmpEntries(xmpMatch.value, out, "PDF-XMP")
        }
    }

    private fun scrubPdfLengthPreserving(bytes: ByteArray): ByteArray {
        val chars = String(bytes, Charsets.ISO_8859_1).toCharArray()
        val text = String(chars)

        // Overwrite parenthesized values of /Author, /Creator, /Producer, etc. with spaces of identical byte length
        for ((key, _) in PDF_INFO_KEYS) {
            val regex = Regex("/$key\\s*\\(((?:\\\\.|[^)\\\\])*)\\)")
            for (match in regex.findAll(text)) {
                val valGroup = match.groups[1] ?: continue
                for (i in valGroup.range) {
                    chars[i] = ' '
                }
            }
        }

        // Overwrite embedded XMP metadata packet with spaces of identical byte length so PDF xref offsets remain intact
        val xmpRegex = Regex("<x:xmpmeta[\\s\\S]*?</x:xmpmeta>")
        for (match in xmpRegex.findAll(text)) {
            for (i in match.range) {
                chars[i] = ' '
            }
        }

        return String(chars).toByteArray(Charsets.ISO_8859_1)
    }

    // --- OFFICE / ZIP SCAN & SCRUB ---

    private fun scanZipOfficeMetadata(bytes: ByteArray, out: MutableList<MetadataEntry>) {
        runCatching {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.comment.isNullOrBlank()) {
                        out.add(
                            MetadataEntry(
                                key = "ZIP Entry Comment ($name)",
                                value = entry.comment.take(200),
                                category = MetadataCategory.IDENTITY,
                                severity = MetadataSeverity.MEDIUM,
                                source = "ZIP"
                            )
                        )
                    }
                    if (name == "docProps/core.xml" || name == "docProps/app.xml" || name == "docProps/custom.xml" || name == "meta.xml") {
                        val xml = String(zis.readBytes(), Charsets.UTF_8)
                        if (name == "docProps/custom.xml") {
                            val propRegex = Regex("<property\\b[^>]*name=\"([^\"]+)\"[^>]*>[\\s\\S]*?</property>")
                            for (match in propRegex.findAll(xml)) {
                                val propName = match.groupValues.getOrNull(1)?.trim().orEmpty()
                                val innerVal = match.value.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                                if (propName.isNotEmpty() && innerVal.isNotEmpty()) {
                                    out.add(
                                        MetadataEntry(
                                            key = "Custom Property: $propName",
                                            value = innerVal.take(200),
                                            category = MetadataCategory.IDENTITY,
                                            severity = MetadataSeverity.HIGH,
                                            source = name
                                        )
                                    )
                                }
                            }
                        } else {
                            extractOfficeXmlEntries(xml, name, out)
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
    }

    private fun extractOfficeXmlEntries(xml: String, sourceFile: String, out: MutableList<MetadataEntry>) {
        val tagSpecs = listOf(
            Triple("dc:creator", "Document Author", Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)),
            Triple("cp:lastModifiedBy", "Last Modified By", Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)),
            Triple("Company", "Company / Org", Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)),
            Triple("Manager", "Manager", Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)),
            Triple("dc:title", "Document Title", Pair(MetadataCategory.IDENTITY, MetadataSeverity.MEDIUM)),
            Triple("dc:subject", "Subject", Pair(MetadataCategory.IDENTITY, MetadataSeverity.MEDIUM)),
            Triple("Application", "Authoring Software", Pair(MetadataCategory.SOFTWARE, MetadataSeverity.MEDIUM)),
            Triple("AppVersion", "Software Version", Pair(MetadataCategory.SOFTWARE, MetadataSeverity.INFO)),
            Triple("dcterms:created", "Created Timestamp", Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)),
            Triple("dcterms:modified", "Modified Timestamp", Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)),
            Triple("meta:initial-creator", "Initial Creator", Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)),
            Triple("meta:generator", "Generator Software", Pair(MetadataCategory.SOFTWARE, MetadataSeverity.MEDIUM))
        )
        for ((tag, label, meta) in tagSpecs) {
            val regex = Regex("<$tag(?:\\s[^>]*)?>([^<]+)</$tag>")
            val value = regex.find(xml)?.groupValues?.getOrNull(1)?.trim()
            if (!value.isNullOrBlank()) {
                out.add(MetadataEntry(label, value.take(200), meta.first, meta.second, sourceFile))
            }
        }
    }

    private fun scrubZipOfficeArchive(bytes: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream(bytes.size)
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            ZipOutputStream(baos).use { zos ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val data = zis.readBytes()
                    val cleanedData = when (entry.name) {
                        "docProps/core.xml" -> (
                            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                                "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
                                "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" " +
                                "xmlns:dcterms=\"http://purl.org/dc/terms/\"/>"
                            ).toByteArray(Charsets.UTF_8)
                        "docProps/app.xml" -> (
                            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                                "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\"/>"
                            ).toByteArray(Charsets.UTF_8)
                        "docProps/custom.xml" -> (
                            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                                "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/custom-properties\"/>"
                            ).toByteArray(Charsets.UTF_8)
                        "meta.xml" -> (
                            "<?xml version=\"1.0\" encoding=\"UTF-8\"?>" +
                                "<office:document-meta xmlns:office=\"urn:oasis:names:tc:opendocument:xmlns:office:1.0\"/>"
                            ).toByteArray(Charsets.UTF_8)
                        else -> data
                    }
                    val cleanEntry = ZipEntry(entry.name).apply {
                        time = 0L
                        comment = null
                    }
                    zos.putNextEntry(cleanEntry)
                    zos.write(cleanedData)
                    zos.closeEntry()
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }
        return baos.toByteArray()
    }

    // --- XMP & IMAGE HELPERS ---

    private fun extractXmpEntries(xml: String, out: MutableList<MetadataEntry>, source: String) {
        val xmpTags = listOf(
            Triple("xmp:CreatorTool", "XMP Creator Tool", Pair(MetadataCategory.SOFTWARE, MetadataSeverity.MEDIUM)),
            Triple("pdf:Producer", "XMP Producer", Pair(MetadataCategory.SOFTWARE, MetadataSeverity.MEDIUM)),
            Triple("dc:creator", "XMP Author", Pair(MetadataCategory.IDENTITY, MetadataSeverity.HIGH)),
            Triple("xmp:CreateDate", "XMP Create Date", Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)),
            Triple("xmp:ModifyDate", "XMP Modify Date", Pair(MetadataCategory.TIMESTAMPS, MetadataSeverity.MEDIUM)),
            Triple("exif:GPSLatitude", "XMP GPS Latitude", Pair(MetadataCategory.LOCATION, MetadataSeverity.HIGH)),
            Triple("exif:GPSLongitude", "XMP GPS Longitude", Pair(MetadataCategory.LOCATION, MetadataSeverity.HIGH))
        )
        for ((tag, label, meta) in xmpTags) {
            val regex = Regex("<$tag(?:\\s[^>]*)?>([\\s\\S]*?)</$tag>")
            val raw = regex.find(xml)?.groupValues?.getOrNull(1)
                ?.replace(Regex("<[^>]+>"), " ")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
            if (!raw.isNullOrBlank()) {
                out.add(MetadataEntry(label, raw.take(200), meta.first, meta.second, source))
            }
        }
    }

    private fun scanImageDimensions(bytes: ByteArray, out: MutableList<MetadataEntry>, format: String) {
        runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            if (opts.outWidth > 0 && opts.outHeight > 0) {
                out.add(
                    MetadataEntry(
                        key = "Image Dimensions",
                        value = "${opts.outWidth} x ${opts.outHeight} px",
                        category = MetadataCategory.CONTAINER,
                        severity = MetadataSeverity.INFO,
                        source = format
                    )
                )
            }
        }
    }

    private fun tryCleanImageReencode(bytes: ByteArray, format: String): ByteArray? = runCatching {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        try {
            val baos = ByteArrayOutputStream()
            val fmt = if (format == "WEBP") {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSLESS
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
            } else {
                Bitmap.CompressFormat.PNG
            }
            bmp.compress(fmt, 100, baos)
            baos.toByteArray()
        } finally {
            bmp.recycle()
        }
    }.getOrNull()

    private fun jsonEscape(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) append(String.format(Locale.US, "\\u%04x", ch.code)) else append(ch)
            }
        }
        append('"')
    }

    /**
     * Helper used in unit tests to synthesize a valid minimal PNG chunk with CRC32.
     */
    internal fun buildPngChunk(type: String, data: ByteArray): ByteArray {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }.value.toInt()
        val baos = ByteArrayOutputStream(12 + data.size)
        DataOutputStream(baos).use { dos ->
            dos.writeInt(data.size)
            dos.write(typeBytes)
            dos.write(data)
            dos.writeInt(crc)
        }
        return baos.toByteArray()
    }
}
