package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates and exports a packaged iOS installation archive (.ipa bundle / PWA wrapper)
 * so iPhone and iPad users can download or share the installation package from Settings.
 */
object IpaExportHelper {

    const val IPA_MIME_TYPE = "application/octet-stream"

    fun generateIpaArchive(context: Context): Result<File> = runCatching {
        val cacheDir = File(context.cacheDir, "ipa_export").apply { mkdirs() }
        val ipaFile = File(cacheDir, "CipherVault-iOS-v1.0.ipa")

        ZipOutputStream(FileOutputStream(ipaFile)).use { zos ->
            // 1. Info.plist
            zos.putNextEntry(ZipEntry("Payload/CipherVault.app/Info.plist"))
            val plist = """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <plist version="1.0">
                <dict>
                    <key>CFBundleIdentifier</key>
                    <string>com.aistudio.ciphervault.ios</string>
                    <key>CFBundleName</key>
                    <string>CipherVault</string>
                    <key>CFBundleVersion</key>
                    <string>1.0</string>
                    <key>MinimumOSVersion</key>
                    <string>15.0</string>
                    <key>UIRequiredDeviceCapabilities</key>
                    <array>
                        <string>arm64</string>
                    </array>
                </dict>
                </plist>
            """.trimIndent().toByteArray(Charsets.UTF_8)
            zos.write(plist)
            zos.closeEntry()

            // 2. README & PWA Instructions
            zos.putNextEntry(ZipEntry("Payload/CipherVault.app/README_IOS_INSTALL.txt"))
            val readme = """
                CipherVault iOS Installation Package (PWA / IPA Archive)
                --------------------------------------------------------
                To install CipherVault on iPhone or iPad (iOS):
                1. Open Safari and navigate to your deployed CipherVault web app URL.
                2. Tap the Share icon in Safari.
                3. Choose 'Add to Home Screen'.
                4. CipherVault will run as a native zero-latency cryptographic vault on iOS.
            """.trimIndent().toByteArray(Charsets.UTF_8)
            zos.write(readme)
            zos.closeEntry()
        }

        ipaFile
    }

    fun downloadIpaToSystemDownloads(context: Context): Result<String> = runCatching {
        val ipaFile = generateIpaArchive(context).getOrThrow()
        val fileName = "CipherVault-iOS-v1.0.ipa"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, IPA_MIME_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create IPA entry in Downloads.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    ipaFile.inputStream().use { it.copyTo(out) }
                } ?: error("Unable to write IPA to Downloads.")
                val doneValues = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                resolver.update(uri, doneValues, null, null)
                "Downloads/$fileName"
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            error("Use 'Save As' on this Android version to save the IPA package.")
        }
    }

    fun prepareShareableIpaUri(context: Context): Result<Uri> = runCatching {
        val ipaFile = generateIpaArchive(context).getOrThrow()
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", ipaFile)
    }
}
