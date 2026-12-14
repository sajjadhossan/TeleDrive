package com.teledrive.app.storage

import android.util.Log
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.app.NotificationCompat

/**
 * LowStorageMonitor (v12.16 — #3 Low-Storage Smart Offload Trigger)
 *
 * Checks device free space on launch. If free storage drops below 2 GB or 10%,
 * notifies the user that TeleDrive can safely free backed-up files.
 */
object LowStorageMonitor {
    private const val PREFS_NAME = "teledrive_low_storage"
    private const val KEY_LAST_NOTIFY_MS = "last_low_storage_notify_ms"
    private const val CHANNEL_ID = "teledrive_low_storage_alerts"
    private const val NOTIF_ID = 4016

    fun checkAndNotifyIfLow(context: Context) {
        try {
            val stat = StatFs(Environment.getExternalStorageDirectory().absolutePath)
            val totalBytes = stat.totalBytes
            val availBytes = stat.availableBytes
            if (totalBytes <= 0L) return

            val freePercent = (availBytes * 100.0) / totalBytes
            val isLow = availBytes < 2L * 1024L * 1024L * 1024L || freePercent < 10.0
            if (!isLow) return

            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastMs = prefs.getLong(KEY_LAST_NOTIFY_MS, 0L)
            if (System.currentTimeMillis() - lastMs < 6L * 3600_000L) return

            prefs.edit().putLong(KEY_LAST_NOTIFY_MS, System.currentTimeMillis()).apply()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        "Low Storage Alerts",
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            }

            val availGb = String.format("%.1f GB", availBytes / (1024.0 * 1024.0 * 1024.0))
            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle("Low Phone Storage ($availGb left)")
                .setContentText("Open TeleDrive → Space Saver to safely free backed-up files!")
                .setAutoCancel(true)
                .build()

            nm.notify(NOTIF_ID, notif)
        } catch (e: Exception) { Log.w("LowStorageMonitor", "Ignored exception: ${e.message}", e) }
    }
}
