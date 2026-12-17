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
 * Dedicated Home Screen Full Widget Provider that allows users to encrypt and decrypt text,
 * inspect ciphertext output, and trigger instant app quick sends directly from the Android homepage.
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
        } else if (intent.action == ACTION_TOGGLE_COLLAPSE) {
            val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val prefs = QuickClipboardActionActivity.getPrefs(context)
                val key = "$PREF_KEY_COLLAPSED_PREFIX$widgetId"
                val current = prefs.getBoolean(key, false)
                prefs.edit().putBoolean(key, !current).apply()

                val appWidgetManager = AppWidgetManager.getInstance(context)
                if (appWidgetManager != null) {
                    updateAppWidget(context, appWidgetManager, widgetId)
                }
            }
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
        const val ACTION_TOGGLE_COLLAPSE = "com.example.ciphervault.widget.ACTION_TOGGLE_COLLAPSE"
        const val EXTRA_STATUS_MESSAGE = "extra_status_message"
        const val PREF_KEY_COLLAPSED_PREFIX = "pref_widget_collapsed_"

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            statusMessage: String? = null
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_crypto)

            val prefs = QuickClipboardActionActivity.getPrefs(context)
            val isCollapsed = prefs.getBoolean("$PREF_KEY_COLLAPSED_PREFIX$appWidgetId", false)

            if (isCollapsed) {
                views.setViewVisibility(R.id.layout_widget_collapsed, android.view.View.VISIBLE)
                views.setViewVisibility(R.id.layout_widget_expanded, android.view.View.GONE)
            } else {
                views.setViewVisibility(R.id.layout_widget_collapsed, android.view.View.GONE)
                views.setViewVisibility(R.id.layout_widget_expanded, android.view.View.VISIBLE)
            }

            // Drop down / collapse toggle broadcast intent
            val toggleIntent = Intent(context, QuickCryptoWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_COLLAPSE
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val togglePending = PendingIntent.getBroadcast(
                context,
                300 + appWidgetId,
                toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_dropdown_toggle, togglePending)
            views.setOnClickPendingIntent(R.id.btn_widget_collapsed_1x1, togglePending)
            views.setOnClickPendingIntent(R.id.btn_widget_expand_from_1x1, togglePending)

            // 1. One-Tap Encrypt Now button -> Encrypts in background and updates widget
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
            views.setOnClickPendingIntent(R.id.btn_widget_encrypt, bgEncryptPending)
            views.setOnClickPendingIntent(R.id.btn_widget_paste_encrypt, bgEncryptPending)

            // 2. One-Tap Decrypt Now button -> Decrypts in background and updates widget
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
            views.setOnClickPendingIntent(R.id.btn_widget_decrypt, bgDecryptPending)
            views.setOnClickPendingIntent(R.id.btn_widget_paste_decrypt, bgDecryptPending)

            // 3. One-Tap Wipe Clipboard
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

            // 4. One-Tap Copy Encrypted Text button
            val copyOutputIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
                action = QuickClipboardActionActivity.ACTION_COPY_LAST_OUTPUT
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val copyOutputPending = PendingIntent.getActivity(
                context,
                204,
                copyOutputIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_copy_encrypted, copyOutputPending)
            views.setOnClickPendingIntent(R.id.btn_widget_send_copy, copyOutputPending)

            // 5. One-Tap Load into Input
            val loadInputIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
                action = QuickClipboardActionActivity.ACTION_LOAD_INPUT
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val loadInputPending = PendingIntent.getActivity(
                context,
                205,
                loadInputIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_load_into_input, loadInputPending)

            // 6. Quick Send App Intents
            val apps = listOf(
                R.id.btn_widget_send_sms to "sms",
                R.id.btn_widget_send_whatsapp to "whatsapp",
                R.id.btn_widget_send_telegram to "telegram",
                R.id.btn_widget_send_signal to "signal",
                R.id.btn_widget_send_messenger to "messenger",
                R.id.btn_widget_send_email to "email",
                R.id.btn_widget_send_snapchat to "snapchat"
            )
            apps.forEachIndexed { index, (viewId, appKey) ->
                val sendIntent = Intent(context, QuickClipboardActionActivity::class.java).apply {
                    action = QuickClipboardActionActivity.ACTION_SEND_VIA_APP
                    putExtra(QuickClipboardActionActivity.EXTRA_TARGET_APP, appKey)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                val pending = PendingIntent.getActivity(
                    context,
                    220 + index,
                    sendIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(viewId, pending)
            }

            // 7. Interactive Dialog Popups (Opens full two-card layout dialog)
            val popupDialogIntent = Intent(context, QuickCipherActivity::class.java).apply {
                action = ACTION_QUICK_DIALOG
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val popupDialogPending = PendingIntent.getActivity(
                context,
                210,
                popupDialogIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_widget_quick_dialog, popupDialogPending)
            views.setOnClickPendingIntent(R.id.widget_header, popupDialogPending)
            views.setOnClickPendingIntent(R.id.btn_widget_scan_qr, popupDialogPending)
            views.setOnClickPendingIntent(R.id.widget_input_box, popupDialogPending)
            views.setOnClickPendingIntent(R.id.widget_passphrase_box, popupDialogPending)
            views.setOnClickPendingIntent(R.id.btn_widget_mode_aes, popupDialogPending)
            views.setOnClickPendingIntent(R.id.btn_widget_mode_snowden, popupDialogPending)
            views.setOnClickPendingIntent(R.id.btn_widget_dice, popupDialogPending)
            views.setOnClickPendingIntent(R.id.btn_widget_eye, popupDialogPending)
            views.setOnClickPendingIntent(R.id.widget_output_box, popupDialogPending)
            views.setOnClickPendingIntent(R.id.btn_tab_encrypt, popupDialogPending)
            views.setOnClickPendingIntent(R.id.btn_tab_decrypt, popupDialogPending)
            views.setOnClickPendingIntent(R.id.btn_tab_clipboard, popupDialogPending)

            // 8. Update Widget Display Text from Shared Preferences or Status
            val lastOutput = prefs.getString(QuickClipboardActionActivity.KEY_LAST_OUTPUT, "") ?: ""
            val lastInput = prefs.getString(QuickClipboardActionActivity.KEY_LAST_INPUT, "") ?: ""
            val lastMode = prefs.getString(QuickClipboardActionActivity.KEY_LAST_MODE, "") ?: ""

            val displayInput = if (lastInput.isNotBlank()) lastInput else "awd"
            views.setTextViewText(R.id.widget_shared_input_text, displayInput)

            val displayOutput = if (lastOutput.isNotBlank()) {
                lastOutput
            } else {
                "CV2:GCM:ARGON2ID:KF0:0:$2ot5hAnrewA/\nbd8bBH4sA==:mcsKl4vV+68dDoKQ:gCQ0g94f9n90T2EnXvu\nv1jGj/A=="
            }
            views.setTextViewText(R.id.widget_cipher_output_text, displayOutput)

            val charCount = if (lastOutput.isNotBlank()) lastOutput.length else 93
            views.setTextViewText(R.id.widget_cipher_title, "ENCRYPTED CIPHER OUTPUT ($charCount chars)")

            val displayStatus = when {
                !statusMessage.isNullOrBlank() -> statusMessage
                lastOutput.isNotBlank() -> "$lastMode: ${lastOutput.take(30)}..."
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
