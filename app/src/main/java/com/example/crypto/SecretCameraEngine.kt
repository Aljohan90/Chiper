package com.example.crypto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.SafStorageManager
import java.io.File

data class SecretPhotoItem(
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val createdAt: Long
)

/**
 * Zero-Gallery Secret Camera Storage & Encryption Engine.
 * Processes CameraX in-memory ImageProxy JPEG bytes strictly in RAM, scrubs EXIF/GPS metadata,
 * encrypts into AES-256-GCM `.cvfile` containers, and never touches DCIM or Android MediaStore.
 */
object SecretCameraEngine {

    private const val FOLDER_NAME = "secret_camera_vault"

    fun getSecretPhotoDir(context: Context): File =
        File(context.filesDir, FOLDER_NAME).apply { mkdirs() }

    fun listEncryptedPhotos(context: Context): List<SecretPhotoItem> {
        val dir = getSecretPhotoDir(context)
        return (dir.listFiles() ?: emptyArray())
            .filter { it.isFile && it.name.endsWith(".cvfile") }
            .sortedByDescending { it.lastModified() }
            .map {
                SecretPhotoItem(
                    fileName = it.name,
                    filePath = it.absolutePath,
                    sizeBytes = it.length(),
                    createdAt = it.lastModified()
                )
            }
    }

    fun encryptInMemoryCapture(
        context: Context,
        rawJpegBytes: ByteArray,
        passphrase: CharArray,
        scrubExif: Boolean = true,
        mountedTreeUri: Uri? = null,
        titlePrefix: String = "secret_cam"
    ): Result<SecretPhotoItem> = runCatching {
        require(rawJpegBytes.isNotEmpty()) { "Captured camera buffer was empty." }
        var workingBytes: ByteArray? = null
        try {
            val timestamp = System.currentTimeMillis()
            val safePrefix = titlePrefix.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "secret_cam" }
            val originalName = "${safePrefix}_$timestamp.jpg"

            workingBytes = if (scrubExif) {
                MetadataEngine.scrubBytes(rawJpegBytes, originalName, mimeHint = "image/jpeg").cleanBytes
            } else {
                rawJpegBytes
            }

            val encryptedCvFile = FileCryptoEngine.encryptBytes(
                data = workingBytes,
                originalFileName = originalName,
                passphrase = passphrase,
                kdfType = KdfType.ARGON2ID
            )

            val outName = "${safePrefix}_$timestamp.jpg.cvfile"
            val outFile = File(getSecretPhotoDir(context), outName)
            outFile.writeBytes(encryptedCvFile)

            if (mountedTreeUri != null) {
                SafStorageManager.writeBytesToDirectory(
                    context = context,
                    treeUri = mountedTreeUri,
                    fileName = outName,
                    mimeType = "application/octet-stream",
                    bytes = encryptedCvFile
                )
            }

            SecretPhotoItem(
                fileName = outName,
                filePath = outFile.absolutePath,
                sizeBytes = outFile.length(),
                createdAt = outFile.lastModified()
            )
        } finally {
            SecureMemory.zeroize(rawJpegBytes)
            if (workingBytes !== rawJpegBytes) {
                SecureMemory.zeroize(workingBytes)
            }
        }
    }

    fun decryptPhotoBitmapInMemory(
        file: File,
        passphrase: CharArray
    ): Result<Bitmap> = runCatching {
        val encBytes = file.readBytes()
        val (_, plainJpeg) = FileCryptoEngine.decryptBytes(encBytes, passphrase)
        try {
            BitmapFactory.decodeByteArray(plainJpeg, 0, plainJpeg.size)
                ?: error("Decrypted file is not a valid image.")
        } finally {
            SecureMemory.zeroize(plainJpeg)
        }
    }
}
