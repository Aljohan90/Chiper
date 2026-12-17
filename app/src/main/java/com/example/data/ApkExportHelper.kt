package com.example.data

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.security.MessageDigest

data class ApkPackageInfo(
    val fileName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sizeBytes: Long,
    val sha256: String,
    val sourceAvailable: Boolean
)

/**
 * Inspects and exports the currently installed signed application .apk package
 * to Downloads, SAF document locations, mounted storage, or the Android share sheet.
 */
object ApkExportHelper {

    const val APK_MIME_TYPE = "application/vnd.android.package-archive"
    private const val BUFFER_BYTES = 64 * 1024

    fun inspectInstalledApk(context: Context): ApkPackageInfo {
        val pkgName = context.packageName
        var versionName = "1.0"
        var versionCode = 1L

        runCatching {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(pkgName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(pkgName, 0)
            }
            versionName = pkgInfo.versionName ?: "1.0"
            versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode.toLong()
            }
        }

        val apkFile = resolveSourceApkFile(context)
        val available = apkFile != null && apkFile.exists() && apkFile.canRead() && apkFile.length() > 0L
        val sizeBytes = if (available) apkFile!!.length() else 0L
        val sha256 = if (available) computeFileSha256(apkFile!!) else ""

        return ApkPackageInfo(
            fileName = "CipherVault-v${versionName}.apk",
            packageName = pkgName,
            versionName = versionName,
            versionCode = versionCode,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            sourceAvailable = available
        )
    }

    fun resolveSourceApkFile(context: Context): File? {
        val path = context.applicationInfo?.publicSourceDir
            ?.takeIf { it.isNotBlank() }
            ?: context.applicationInfo?.sourceDir?.takeIf { it.isNotBlank() }
            ?: return null
        val file = File(path)
        return if (file.exists() && file.isFile && file.canRead()) file else null
    }

    fun exportApkToUri(context: Context, destUri: Uri): Result<Long> = runCatching {
        val src = resolveSourceApkFile(context)
            ?: error("Installed APK file is not directly readable in this environment.")
        val out = context.contentResolver.openOutputStream(destUri)
            ?: error("Unable to open destination file for APK export.")
        out.use { dst ->
            copyFileToStream(src, dst)
        }
    }

    fun downloadApkToSystemDownloads(context: Context): Result<String> = runCatching {
        val info = inspectInstalledApk(context)
        val src = resolveSourceApkFile(context)
            ?: error("Installed APK source not available in this runtime.")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, info.fileName)
                put(MediaStore.Downloads.MIME_TYPE, APK_MIME_TYPE)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create APK entry in system Downloads.")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    copyFileToStream(src, out)
                } ?: error("Unable to write APK to system Downloads.")
                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                "Downloads/${info.fileName}"
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            error("Use 'Save APK As' on Android 8/9 to pick the Downloads folder.")
        }
    }

    fun prepareShareableApkUri(context: Context): Result<Uri> = runCatching {
        val info = inspectInstalledApk(context)
        val src = resolveSourceApkFile(context)
            ?: error("Installed APK source not available in this runtime.")
        val exportDir = File(context.cacheDir, "apk_export").apply { mkdirs() }
        val outFile = File(exportDir, info.fileName)
        outFile.outputStream().use { dst ->
            copyFileToStream(src, dst)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
    }

    fun copyFileToStream(sourceFile: File, output: OutputStream): Long {
        var total = 0L
        val buf = ByteArray(BUFFER_BYTES)
        FileInputStream(sourceFile).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                output.write(buf, 0, n)
                total += n
            }
        }
        output.flush()
        return total
    }

    fun computeFileSha256(file: File): String = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(BUFFER_BYTES)
        FileInputStream(file).use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrDefault("")
}
