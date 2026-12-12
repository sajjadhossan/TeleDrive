package com.teledrive.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.teledrive.app.storage.DeviceProfileManager

/**
 * TeleDriveWidgetProvider (#7 Android Home Screen AppWidget)
 */
class TeleDriveWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val (offCount, offBytes) = DeviceProfileManager.getOffloadedStats(context)
        val profileName = DeviceProfileManager.getProfileName(context)
        val profileEmoji = DeviceProfileManager.getProfiles(context).firstOrNull { it.name == profileName }?.emoji ?: "☁️"
        val freedMb = String.format("%.1f MB freed", offBytes / (1024.0 * 1024.0))

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.teledrive_widget)
            views.setTextViewText(R.id.widget_title, "$profileEmoji TeleDrive • $profileName")
            views.setTextViewText(R.id.widget_subtitle, "$offCount offloaded • $freedMb • Tap to open")

            val intent = Intent(context, MainActivity::class.java)
            val pi = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
