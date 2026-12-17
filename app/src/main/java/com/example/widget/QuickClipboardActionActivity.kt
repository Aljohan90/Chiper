package com.example.widget

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.widget.Toast
import com.example.QuickCipherActivity
import com.example.crypto.CipherMode
import com.example.crypto.CryptoEngine
import com.example.crypto.KdfType
import com.example.crypto.SecureMemory
import com.example.ui.components.QuickSendHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Invisible, zero-latency Activity that executes instant text encryption, decryption,
 * and zeroization directly from the Android Home Screen Widget without ever opening the full app.
 */
class QuickClipboardActionActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)

        val action = intent.action ?: ACTION_ENCRYPT_CLIPBOARD
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = clipboard?.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""

        when (action) {
            ACTION_ENCRYPT_CLIPBOARD -> {
                if (clipText.isBlank()) {
                    Toast.makeText(this, "📋 Clipboard is empty. Copy text first, then tap Encrypt.", Toast.LENGTH_SHORT).show()
                    QuickCryptoWidgetProvider.updateAllWidgets(this, "Empty clipboard • Copy text first")
                } else if (clipText.startsWith("CV2:") || clipText.contains("CIPHERVAULT")) {
                    Toast.makeText(this, "Text is already encrypted! Opening Decrypt window...", Toast.LENGTH_SHORT).show()
                    launchFloatingCipher(QuickCryptoWidgetProvider.ACTION_DECRYPT, clipText)
                } else {
                    try {
                        val defaultKey = getWidgetDefaultPassphrase(this)
                        val keyChars = defaultKey.toCharArray()
                        val cipher = try {
                            CryptoEngine.encrypt(
                                plaintext = clipText,
                                passphrase = keyChars,
                                mode = CipherMode.AES_256_GCM,
                                kdfType = KdfType.ARGON2ID
                            )
                        } finally {
                            SecureMemory.zeroizeChars(keyChars)
                        }

                        clipboard?.setPrimaryClip(ClipData.newPlainText("CipherVault", cipher))
                        saveLastOutput(this, "Encrypted", cipher)
                        saveLastInput(this, clipText)
                        QuickCryptoWidgetProvider.updateAllWidgets(this, "🔐 Encrypted ${clipText.length} chars (${getTimestamp()})")
                        Toast.makeText(this, "🔐 Encrypted & copied to clipboard! (AES-256)", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(this, "Encryption error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            ACTION_DECRYPT_CLIPBOARD -> {
                if (clipText.isBlank()) {
                    Toast.makeText(this, "📋 Clipboard is empty. Copy ciphertext first to decrypt.", Toast.LENGTH_SHORT).show()
                    QuickCryptoWidgetProvider.updateAllWidgets(this, "Empty clipboard • Copy cipher first")
                } else {
                    var decrypted: String? = null
                    try {
                        val defaultKey = getWidgetDefaultPassphrase(this)
                        val keyChars = defaultKey.toCharArray()
                        decrypted = try {
                            CryptoEngine.decryptDetailed(
                                payload = clipText,
                                passphrase = keyChars
                            ).plaintext
                        } finally {
                            SecureMemory.zeroizeChars(keyChars)
                        }
                    } catch (_: Exception) {
                        // Passphrase may be custom: open floating mini-window directly for user to type key
                        decrypted = null
                    }

                    if (decrypted != null) {
                        clipboard?.setPrimaryClip(ClipData.newPlainText("Decrypted", decrypted))
                        saveLastOutput(this, "Decrypted", decrypted)
                        saveLastInput(this, clipText)
                        QuickCryptoWidgetProvider.updateAllWidgets(this, "🔓 Decrypted: ${decrypted.take(25)}... (${getTimestamp()})")
                        Toast.makeText(this, "🔓 Decrypted & copied to clipboard!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Enter passphrase to decrypt...", Toast.LENGTH_SHORT).show()
                        launchFloatingCipher(QuickCryptoWidgetProvider.ACTION_DECRYPT, clipText)
                    }
                }
            }

            ACTION_WIPE_CLIPBOARD -> {
                clipboard?.setPrimaryClip(ClipData.newPlainText("", ""))
                saveLastOutput(this, "Zeroized", "")
                QuickCryptoWidgetProvider.updateAllWidgets(this, "🗑️ Clipboard securely wiped (${getTimestamp()})")
                Toast.makeText(this, "🗑️ Clipboard securely wiped!", Toast.LENGTH_SHORT).show()
            }

            ACTION_COPY_LAST_OUTPUT -> {
                val prefs = getPrefs(this)
                val lastOutput = prefs.getString(KEY_LAST_OUTPUT, "") ?: ""
                val textToCopy = if (lastOutput.isNotBlank()) lastOutput else clipText
                if (textToCopy.isNotBlank()) {
                    clipboard?.setPrimaryClip(ClipData.newPlainText("CipherVault Output", textToCopy))
                    Toast.makeText(this, "Copied encrypted text to clipboard!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "No output to copy yet.", Toast.LENGTH_SHORT).show()
                }
            }

            ACTION_SEND_VIA_APP -> {
                val target = intent.getStringExtra(EXTRA_TARGET_APP) ?: "copy"
                val prefs = getPrefs(this)
                val lastOutput = prefs.getString(KEY_LAST_OUTPUT, "") ?: ""
                val payload = if (lastOutput.isNotBlank()) lastOutput else clipText
                if (payload.isBlank()) {
                    Toast.makeText(this, "No cipher payload to send yet.", Toast.LENGTH_SHORT).show()
                } else {
                    when (target) {
                        "copy" -> QuickSendHelper.copyText(this, payload)
                        "sms" -> QuickSendHelper.sendSms(this, payload)
                        "email" -> QuickSendHelper.sendEmail(this, payload)
                        "whatsapp" -> QuickSendHelper.sendViaApp(this, payload, "com.whatsapp", "WhatsApp")
                        "telegram" -> QuickSendHelper.sendViaApp(this, payload, "org.telegram.messenger", "Telegram")
                        "signal" -> QuickSendHelper.sendViaApp(this, payload, "org.thoughtcrime.securesms", "Signal")
                        "messenger" -> QuickSendHelper.sendViaApp(this, payload, "com.facebook.orca", "Messenger")
                        "snapchat" -> QuickSendHelper.sendViaApp(this, payload, "com.snapchat.android", "Snapchat")
                        else -> QuickSendHelper.copyText(this, payload)
                    }
                }
            }

            ACTION_LOAD_INPUT -> {
                val prefs = getPrefs(this)
                val lastOutput = prefs.getString(KEY_LAST_OUTPUT, "") ?: ""
                if (lastOutput.isNotBlank()) {
                    clipboard?.setPrimaryClip(ClipData.newPlainText("CipherVault", lastOutput))
                    saveLastInput(this, lastOutput)
                    QuickCryptoWidgetProvider.updateAllWidgets(this, "Loaded into input (${lastOutput.length} chars)")
                    Toast.makeText(this, "Cipher loaded into input!", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "No output to load.", Toast.LENGTH_SHORT).show()
                }
            }
        }

        finish()
        overridePendingTransition(0, 0)
    }

    private fun launchFloatingCipher(action: String, initialText: String) {
        val intent = Intent(this, QuickCipherActivity::class.java).apply {
            this.action = action
            putExtra("initial_text", initialText)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    private fun getTimestamp(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    }

    companion object {
        const val ACTION_ENCRYPT_CLIPBOARD = "com.example.ciphervault.action.ACTION_ENCRYPT_CLIPBOARD"
        const val ACTION_DECRYPT_CLIPBOARD = "com.example.ciphervault.action.ACTION_DECRYPT_CLIPBOARD"
        const val ACTION_WIPE_CLIPBOARD = "com.example.ciphervault.action.ACTION_WIPE_CLIPBOARD"
        const val ACTION_COPY_LAST_OUTPUT = "com.example.ciphervault.action.ACTION_COPY_LAST_OUTPUT"
        const val ACTION_SEND_VIA_APP = "com.example.ciphervault.action.ACTION_SEND_VIA_APP"
        const val ACTION_LOAD_INPUT = "com.example.ciphervault.action.ACTION_LOAD_INPUT"
        const val EXTRA_TARGET_APP = "extra_target_app"

        private const val PREFS_NAME = "ciphervault_widget_prefs"
        const val KEY_LAST_INPUT = "key_last_input"
        const val KEY_LAST_OUTPUT = "key_last_output"
        const val KEY_LAST_MODE = "key_last_mode"
        const val KEY_WIDGET_PASS = "key_widget_passphrase"

        fun getPrefs(context: Context): SharedPreferences {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }

        fun saveLastOutput(context: Context, mode: String, output: String) {
            getPrefs(context).edit()
                .putString(KEY_LAST_MODE, mode)
                .putString(KEY_LAST_OUTPUT, output)
                .apply()
        }

        fun saveLastInput(context: Context, input: String) {
            getPrefs(context).edit()
                .putString(KEY_LAST_INPUT, input)
                .apply()
        }

        fun getWidgetDefaultPassphrase(context: Context): String {
            val pass = getPrefs(context).getString(KEY_WIDGET_PASS, "")
            return if (!pass.isNullOrBlank()) pass else "CipherVaultDefaultKey#2026"
        }
    }
}
