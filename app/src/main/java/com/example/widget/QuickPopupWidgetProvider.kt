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
 * 1x1 Home Screen Widget Provider that displays a compact 1x1 icon button.
 * Clicking this button immediately launches the floating Quick Cipher dialog
 * showing the unified military encrypt/decrypt workspace.
 */
class QuickPopupWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val ACTION_POPUP_CLICK = "com.example.ciphervault.widget.ACTION_POPUP_CLICK"

        fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val views = RemoteViews(context.packageName, R.layout.widget_1x1_popup)

            // Intent to launch the QuickCipherActivity floating dialog
            val popupIntent = Intent(context, QuickCipherActivity::class.java).apply {
                action = QuickCryptoWidgetProvider.ACTION_QUICK_DIALOG
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                101,
                popupIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            views.setOnClickPendingIntent(R.id.btn_1x1_popup_root, pendingIntent)
            views.setOnClickPendingIntent(R.id.img_1x1_icon, pendingIntent)
            views.setOnClickPendingIntent(R.id.txt_1x1_label, pendingIntent)
            views.setOnClickPendingIntent(R.id.layout_1x1_label_row, pendingIntent)
            views.setOnClickPendingIntent(R.id.img_1x1_chevron, pendingIntent)

            try {
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (_: Exception) {
                // Ignore transient test binder issues
            }
        }

        fun updateAllWidgets(context: Context) {
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return
            val thisWidget = ComponentName(context, QuickPopupWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget) ?: return
            for (appWidgetId in appWidgetIds) {
                updateAppWidget(context, appWidgetManager, appWidgetId)
            }
        }
    }
}
