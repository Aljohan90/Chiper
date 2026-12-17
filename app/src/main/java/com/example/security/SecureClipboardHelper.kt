package com.example.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.MessageDigest

/**
 * Copies sensitive text with Android 13+ EXTRA_IS_SENSITIVE masking and
 * automatically wipes the clipboard after a configurable TTL.
 */
class SecureClipboardHelper(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager

    private val _remainingSeconds = MutableStateFlow<Int?>(null)
    val remainingSeconds: StateFlow<Int?> = _remainingSeconds.asStateFlow()

    private var timerJob: Job? = null
    private var lastCopiedHash: ByteArray? = null

    fun copySecret(secret: String, autoClearSeconds: Int = 45) {
        val clip = ClipData.newPlainText("CipherVault Secret", secret)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        clipboard.setPrimaryClip(clip)
        lastCopiedHash = sha256(secret)

        timerJob?.cancel()
        if (autoClearSeconds <= 0) {
            _remainingSeconds.value = null
            return
        }

        timerJob = scope.launch {
            for (sec in autoClearSeconds downTo 1) {
                _remainingSeconds.value = sec
                delay(1000L)
            }
            clearClipboardIfOwned()
        }
    }

    fun clearNow() {
        timerJob?.cancel()
        clearClipboardInternal()
        _remainingSeconds.value = null
    }

    private fun clearClipboardIfOwned() {
        val currentText = try {
            clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        } catch (_: Exception) {
            null
        }
        val expected = lastCopiedHash
        if (currentText == null || expected == null || MessageDigest.isEqual(sha256(currentText), expected)) {
            clearClipboardInternal()
        }
        lastCopiedHash = null
        _remainingSeconds.value = null
    }

    private fun clearClipboardInternal() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                clipboard.clearPrimaryClip()
            } else {
                clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        } catch (_: Exception) {
            // Fallback for headless/test environments
            runCatching { clipboard.setPrimaryClip(ClipData.newPlainText("", "")) }
        }
    }

    private fun sha256(value: String): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
}
