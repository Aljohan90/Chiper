package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.QuickCipherActivity
import com.example.R

/**
 * Dedicated Home Screen Widget Provider that allows users to encrypt and decrypt text
 * directly from the Android homepage without opening the full app.
 */
class QuickCryptoWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_UPDATE_STATUS) {
            val status = intent.getStringExtra(EXTRA_STATUS_MESSAGE)
            updateAllWidgets(context, status)
        }
    }

    companion object {
        const val ACTION_ENCRYPT = "com.example.ciphervault.widget.ACTION_ENCRYPT"
        const val ACTION_DECRYPT = "com.example.ciphervault.widget.ACTION_DECRYPT"
        const val ACTION_QUICK_DIALOG = "com.example.ciphervault.widget.ACTION_QUICK_DIALOG"
        const val ACTION_ENCRYPT_CLIPBOARD = "com.example.ciphervault.widget.ACTION_ENCRYPT_CLIPBOARD"
        const val ACTION_DECRYPT_CLIPBOARD = "com.example.ciphervault.widget.ACTION_DECRYPT_CLIPBOARD"
        const val ACTION_WIPE_CLIPBOARD = "com.example.ciphervault.widget.ACTION_WIPE_CLIPBOARD"
        const val ACTION_UPDATE_STATUS = "com.example.ciphervault.widget.ACTION_UPDATE_STATUS"
        const val EXTRA_STATUS_MESSAGE = "extra_status_message"

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            statusMessage: String? = null
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_crypto)

            // 1. Direct Zero-Window Actions from Android Homepage (via QuickClipboardActionActivity)

            // One-Tap Encrypt Clipboard -> Encrypts in background and updates widget immediately without opening any app
            val bgEncryptIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
                action = QuickClipboardActionActivity.ACTION_ENCRYPT_CLIPBOARD
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val bgEncryptPending = PendingIntent.getActivity(
                context,
                201,
                bgEncryptIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_clip_encrypt, bgEncryptPending)
            views.setOnClickPendingIntent(R.id.btn_widget_paste_encrypt, bgEncryptPending)

            // One-Tap Decrypt Clipboard -> Decrypts in background and updates widget immediately without opening any app
            val bgDecryptIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
                action = QuickClipboardActionActivity.ACTION_DECRYPT_CLIPBOARD
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val bgDecryptPending = PendingIntent.getActivity(
                context,
                202,
                bgDecryptIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_clip_decrypt, bgDecryptPending)
            views.setOnClickPendingIntent(R.id.btn_widget_paste_decrypt, bgDecryptPending)

            // One-Tap Wipe Clipboard -> Zeroizes clipboard and updates widget without opening any app
            val bgWipeIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
                action = QuickClipboardActionActivity.ACTION_WIPE_CLIPBOARD
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val bgWipePending = PendingIntent.getActivity(
                context,
                203,
                bgWipeIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_clip_wipe, bgWipePending)
            views.setOnClickPendingIntent(R.id.btn_widget_close_or_vault, bgWipePending)

            // 2. Floating Mini-Window Actions (Overlays desktop without opening full app)

            // Encrypt Mode Floating Dialog
            val floatingEncryptIntent = Intent(context, QuickCipherActivity::class.java).apply {
                action = ACTION_ENCRYPT
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val floatingEncryptPending = PendingIntent.getActivity(
                context,
                204,
                floatingEncryptIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_encrypt, floatingEncryptPending)
            views.setOnClickPendingIntent(R.id.btn_tab_encrypt, floatingEncryptPending)
            views.setOnClickPendingIntent(R.id.btn_widget_dice, floatingEncryptPending)

            // Decrypt Mode Floating Dialog
            val floatingDecryptIntent = Intent(context, QuickCipherActivity::class.java).apply {
                action = ACTION_DECRYPT
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val floatingDecryptPending = PendingIntent.getActivity(
                context,
                205,
                floatingDecryptIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_decrypt, floatingDecryptPending)
            views.setOnClickPendingIntent(R.id.btn_tab_decrypt, floatingDecryptPending)

            // Floating Mini Window / Tab Dialog
            val quickDialogIntent = Intent(context, QuickCipherActivity::class.java).apply {
                action = ACTION_QUICK_DIALOG
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val quickDialogPending = PendingIntent.getActivity(
                context,
                206,
                quickDialogIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_quick_dialog, quickDialogPending)
            views.setOnClickPendingIntent(R.id.widget_header, quickDialogPending)
            views.setOnClickPendingIntent(R.id.btn_tab_clipboard, quickDialogPending)

            // 3. Update Widget Display Text from Shared Preferences or Status
            val prefs = QuickClipboardActionActivity.getPrefs(context)
            val lastOutput = prefs.getString(QuickClipboardActionActivity.KEY_LAST_OUTPUT, "") ?: ""
            val lastMode = prefs.getString(QuickClipboardActionActivity.KEY_LAST_MODE, "") ?: ""

            val displayStatus = when {
                !statusMessage.isNullOrBlank() -> statusMessage
                lastOutput.isNotBlank() -> "$lastMode: ${lastOutput.take(35)}..."
                else -> context.getString(R.string.widget_prompt_ready)
            }

            views.setTextViewText(R.id.widget_status_text, displayStatus)

            try {
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (_: Exception) {
                // Ignore transient test binder issues
            }
        }

        fun updateAllWidgets(context: Context, statusMessage: String? = null) {
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val thisWidget = ComponentName(context, QuickCryptoWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget) ?: return
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(context, appWidgetManager, appWidgetId, statusMessage)
            }
        }
    }
}
