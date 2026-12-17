package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class StorageConnectionStatus(val label: String) {
    CONNECTED("Connected"),
    USB_UNPLUGGED("USB Unplugged"),
    RECONNECT_REQUIRED("Reconnect Required")
}

data class SafFileItem(
    val documentId: String,
    val displayName: String,
    val uri: Uri,
    val sizeBytes: Long,
    val lastModified: Long
)

object SafStorageManager {

    private val supportedExtensions = setOf(".cvault", ".cvfile", ".asc", ".pgp", ".txt", ".enc")

    /**
     * Takes persistable read/write (or read-only fallback) URI permissions for a SAF tree URI.
     */
    fun takePersistablePermissions(context: Context, treeUri: Uri) {
        val resolver = context.contentResolver
        val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(treeUri, rwFlags)
        } catch (_: SecurityException) {
            try {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // Provider may not support persistable permissions; still accessible during session.
            }
        }
    }

    /**
     * Releases any persisted URI permissions when a drive is removed from the Vault.
     */
    fun releasePersistablePermissions(context: Context, treeUriString: String) {
        try {
            val uri = Uri.parse(treeUriString)
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(uri, flags)
        } catch (_: Exception) {
            // Safe to ignore if permission was already revoked or never persisted
        }
    }

    /**
     * Checks whether the app currently holds a persisted read permission for the given tree URI.
     */
    fun hasActivePermission(context: Context, treeUriString: String): Boolean {
        val target = Uri.parse(treeUriString)
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == target && it.isReadPermission
        }
    }

    /**
     * Verifies both persisted URI permission AND live volume/folder reachability.
     */
    fun checkConnectionStatus(
        context: Context,
        treeUriString: String,
        storageType: StorageType
    ): StorageConnectionStatus {
        val hasPerm = hasActivePermission(context, treeUriString)
        if (!hasPerm) {
            return StorageConnectionStatus.RECONNECT_REQUIRED
        }
        return try {
            val treeUri = Uri.parse(treeUriString)
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val reachable = context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID),
                null,
                null,
                null
            )?.use { cursor -> cursor.moveToFirst() } ?: false

            when {
                reachable -> StorageConnectionStatus.CONNECTED
                storageType == StorageType.USB -> StorageConnectionStatus.USB_UNPLUGGED
                else -> StorageConnectionStatus.RECONNECT_REQUIRED
            }
        } catch (_: Exception) {
            if (storageType == StorageType.USB) {
                StorageConnectionStatus.USB_UNPLUGGED
            } else {
                StorageConnectionStatus.RECONNECT_REQUIRED
            }
        }
    }

    /**
     * Creates a new file inside a connected SAF tree URI and returns its writable document Uri.
     */
    fun createFileInTree(
        context: Context,
        treeUriString: String,
        mimeType: String,
        fileName: String
    ): Result<Uri> = runCatching {
        val treeUri = Uri.parse(treeUriString)
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
        DocumentsContract.createDocument(
            context.contentResolver,
            parentDocUri,
            mimeType,
            fileName
        ) ?: error("Unable to create $fileName in mounted storage.")
    }

    fun writeBytesToDirectory(
        context: Context,
        treeUri: Uri,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<Uri> = runCatching {
        val docUri = createFileInTree(
            context = context,
            treeUriString = treeUri.toString(),
            mimeType = mimeType,
            fileName = fileName
        ).getOrThrow()
        context.contentResolver.openOutputStream(docUri)?.use { os ->
            os.write(bytes)
            os.flush()
        } ?: error("Unable to open output stream for $fileName")
        docUri
    }

    /**
     * Extracts a clean human-readable folder path and default label from a SAF tree URI.
     */
    fun parseDisplayInfo(treeUri: Uri, storageType: StorageType): Pair<String, String> {
        val docId = try {
            DocumentsContract.getTreeDocumentId(treeUri)
        } catch (_: Exception) {
            treeUri.lastPathSegment ?: storageType.displayName
        }

        val cleanPath = when {
            docId.startsWith("primary:") -> {
                val sub = docId.removePrefix("primary:").ifBlank { "Root" }
                "Internal/$sub"
            }
            docId.contains(":") -> {
                val volume = docId.substringBefore(":")
                val sub = docId.substringAfter(":").ifBlank { "Root" }
                "$volume/$sub"
            }
            else -> docId.ifBlank { storageType.displayName }
        }

        val folderName = cleanPath.substringAfterLast("/").ifBlank { storageType.displayName }
        val defaultLabel = "${storageType.displayName} • $folderName"
        return Pair(defaultLabel, cleanPath)
    }

    /**
     * Exports encrypted vault messages (ciphertext only — never plaintext) as a .cvault file
     * into the chosen SAF DocumentTree directory.
     */
    fun exportEncryptedVault(
        context: Context,
        treeUriString: String,
        messages: List<VaultMessageEntity>
    ): Result<String> {
        return runCatching {
            require(messages.isNotEmpty()) { "No encrypted messages in vault to export." }
            val treeUri = Uri.parse(treeUriString)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)

            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val fileName = "ciphervault_backup_$stamp.cvault"

            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                "text/plain",
                fileName
            ) ?: error("Unable to create file in selected storage location. Verify write access.")

            val serialized = buildString {
                appendLine("# CIPHERVAULT ENCRYPTED EXPORT v1")
                appendLine("# ZERO-KNOWLEDGE: CIPHERTEXT ONLY")
                appendLine("# ITEMS: ${messages.size}")
                appendLine()
                messages.forEachIndexed { index, msg ->
                    appendLine("=== ITEM ${index + 1} ===")
                    appendLine("TITLE: ${msg.title}")
                    appendLine("MODE: ${msg.cipherMode}")
                    if (!msg.keyHint.isNullOrBlank()) {
                        appendLine("HINT: ${msg.keyHint}")
                    }
                    if (msg.tags.isNotBlank()) {
                        appendLine("TAGS: ${msg.tags}")
                    }
                    if (msg.expiresAt != null) {
                        appendLine("EXPIRES: ${msg.expiresAt}")
                    }
                    if (msg.burnAfterReading) {
                        appendLine("BURN: true")
                    }
                    appendLine("PAYLOAD_START")
                    appendLine(msg.encryptedPayload)
                    appendLine("PAYLOAD_END")
                    appendLine()
                }
            }

            context.contentResolver.openOutputStream(createdUri)?.use { stream ->
                stream.write(serialized.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Failed to open output stream for destination drive.")

            fileName
        }
    }

    /**
     * Lists encrypted files (.cvault, .cvfile, .asc, .pgp, .txt, .enc) inside a connected SAF directory.
     */
    fun listEncryptedFiles(context: Context, treeUriString: String): Result<List<SafFileItem>> {
        return runCatching {
            val treeUri = Uri.parse(treeUriString)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            )

            val items = mutableListOf<SafFileItem>()
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue

                    val docId = if (idIdx >= 0) cursor.getString(idIdx) ?: continue else continue
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Untitled" else "Untitled"
                    val lower = name.lowercase(Locale.US)
                    val isSupported = supportedExtensions.any { lower.endsWith(it) } ||
                        mime.startsWith("text/")
                    if (!isSupported) continue

                    val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                    val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

                    items.add(
                        SafFileItem(
                            documentId = docId,
                            displayName = name,
                            uri = docUri,
                            sizeBytes = size,
                            lastModified = modified
                        )
                    )
                }
            }
            items.sortedByDescending { it.lastModified }
        }
    }

    /**
     * Lists images, PDFs, Office docs, and ZIP archives inside a connected SAF directory
     * for offline batch metadata scraping (capped to maxFiles for responsiveness).
     */
    fun listInspectableFiles(
        context: Context,
        treeUriString: String,
        maxFiles: Int = 40
    ): Result<List<SafFileItem>> = runCatching {
        val inspectableExts = setOf(".jpg", ".jpeg", ".png", ".webp", ".pdf", ".docx", ".xlsx", ".pptx", ".odt", ".zip")
        val treeUri = Uri.parse(treeUriString)
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        val items = mutableListOf<SafFileItem>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext() && items.size < maxFiles) {
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val docId = if (idIdx >= 0) cursor.getString(idIdx) ?: continue else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Untitled" else "Untitled"
                val lower = name.lowercase(Locale.US)
                val match = inspectableExts.any { lower.endsWith(it) } ||
                    mime.startsWith("image/") ||
                    mime == "application/pdf"
                if (!match) continue

                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                items.add(
                    SafFileItem(
                        documentId = docId,
                        displayName = name,
                        uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                        sizeBytes = size,
                        lastModified = modified
                    )
                )
            }
        }
        items.sortedByDescending { it.lastModified }
    }

    /**
     * Lists all non-directory files inside a connected SAF directory for direct tools like File Shredder.
     */
    fun listAllFiles(
        context: Context,
        treeUriString: String,
        maxFiles: Int = 60
    ): Result<List<SafFileItem>> = runCatching {
        val treeUri = Uri.parse(treeUriString)
        val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        val items = mutableListOf<SafFileItem>()
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext() && items.size < maxFiles) {
                val mime = if (mimeIdx >= 0) cursor.getString(mimeIdx) ?: "" else ""
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val docId = if (idIdx >= 0) cursor.getString(idIdx) ?: continue else continue
                val name = if (nameIdx >= 0) cursor.getString(nameIdx) ?: "Untitled" else "Untitled"
                val size = if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) cursor.getLong(sizeIdx) else 0L
                val modified = if (modIdx >= 0 && !cursor.isNull(modIdx)) cursor.getLong(modIdx) else 0L
                items.add(
                    SafFileItem(
                        documentId = docId,
                        displayName = name,
                        uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                        sizeBytes = size,
                        lastModified = modified
                    )
                )
            }
        }
        items.sortedByDescending { it.lastModified }
    }

    /**
     * Reads UTF-8 text content of an encrypted file (capped at 512 KB for safety).
     */
    fun readFileText(context: Context, fileUri: Uri): Result<String> {
        return runCatching {
            context.contentResolver.openInputStream(fileUri)?.use { stream ->
                val bytes = stream.readBytes()
                require(bytes.size <= 512 * 1024) { "File exceeds 512 KB text payload limit." }
                String(bytes, Charsets.UTF_8)
            } ?: error("Unable to open selected file.")
        }
    }

    /**
     * Parses a CipherVault multi-item .cvault export into encrypted vault entries.
     * Returns an empty list if the file is not a .cvault bundle (e.g. single raw ciphertext).
     */
    fun parseCvaultBackup(content: String): List<ImportedVaultItem> {
        if (!content.trimStart().startsWith("# CIPHERVAULT ENCRYPTED EXPORT")) {
            return emptyList()
        }
        val items = mutableListOf<ImportedVaultItem>()
        var title = "Imported Item"
        var mode = "AES_256_GCM"
        var hint: String? = null
        var tags = ""
        var expiresAt: Long? = null
        var burnAfterReading = false
        var inPayload = false
        val payloadBuilder = StringBuilder()

        for (rawLine in content.lines()) {
            val line = rawLine.trimEnd('\r')
            when {
                line.startsWith("=== ITEM ") -> {
                    title = "Imported Item"
                    mode = "AES_256_GCM"
                    hint = null
                    tags = ""
                    expiresAt = null
                    burnAfterReading = false
                    inPayload = false
                    payloadBuilder.clear()
                }
                !inPayload && line.startsWith("TITLE:") -> {
                    title = line.removePrefix("TITLE:").trim().ifBlank { "Imported Item" }
                }
                !inPayload && line.startsWith("MODE:") -> {
                    mode = line.removePrefix("MODE:").trim().ifBlank { "AES_256_GCM" }
                }
                !inPayload && line.startsWith("HINT:") -> {
                    hint = line.removePrefix("HINT:").trim().takeIf { it.isNotBlank() }
                }
                !inPayload && line.startsWith("TAGS:") -> {
                    tags = line.removePrefix("TAGS:").trim()
                }
                !inPayload && line.startsWith("EXPIRES:") -> {
                    expiresAt = line.removePrefix("EXPIRES:").trim().toLongOrNull()
                }
                !inPayload && line.startsWith("BURN:") -> {
                    burnAfterReading = line.removePrefix("BURN:").trim().equals("true", ignoreCase = true)
                }
                line == "PAYLOAD_START" -> {
                    inPayload = true
                    payloadBuilder.clear()
                }
                line == "PAYLOAD_END" -> {
                    inPayload = false
                    val payload = payloadBuilder.toString().trim()
                    if (payload.isNotEmpty()) {
                        items.add(
                            ImportedVaultItem(
                                title = title,
                                cipherMode = mode,
                                encryptedPayload = payload,
                                keyHint = hint,
                                tags = tags,
                                expiresAt = expiresAt,
                                burnAfterReading = burnAfterReading
                            )
                        )
                    }
                }
                inPayload -> {
                    if (payloadBuilder.isNotEmpty()) payloadBuilder.append('\n')
                    payloadBuilder.append(line)
                }
            }
        }
        return items
    }
}

data class ImportedVaultItem(
    val title: String,
    val cipherMode: String,
    val encryptedPayload: String,
    val keyHint: String?,
    val tags: String = "",
    val expiresAt: Long? = null,
    val burnAfterReading: Boolean = false
)
