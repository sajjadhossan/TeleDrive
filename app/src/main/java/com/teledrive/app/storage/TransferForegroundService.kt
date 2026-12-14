package com.teledrive.app.storage

import android.util.Log
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Foreground Service keeping large uploads and 10GB-50GB bundle downloads alive
 * even when the app is minimized or the screen is turned off.
 */
class TransferForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "teledrive_transfer_fg_channel"
        private const val NOTIF_ID = 7002

        @Volatile
        private var isStarted = false

        fun ensureRunning(context: Context) {
            if (isStarted) return
            try {
                val intent = Intent(context.applicationContext, TransferForegroundService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.applicationContext.startForegroundService(intent)
                } else {
                    context.applicationContext.startService(intent)
                }
            } catch (e: Exception) { Log.w("TransferForegroundService", "Ignored exception: ${e.message}", e) }
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isStarted = true
        createChannel()
        val initialNotif = buildNotification("☁️ TeleDrive Turbo Sync", "ব্যাকগ্রাউন্ড ট্রান্সফার সক্রিয়...", 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, initialNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, initialNotif)
        }
        startMonitoring()
    }

    private fun startMonitoring() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            while (true) {
                val uploads = TransferManager.activeUploads.value
                val downloads = TransferManager.activeDownloads.value
                val bundle = TransferManager.bundleDownloadState.value

                val hasWork = uploads.isNotEmpty() || downloads.isNotEmpty() || bundle.isRunning
                if (!hasWork) {
                    // Grace period so back-to-back tasks don't flap the service
                    delay(2000)
                    val stillEmpty = TransferManager.activeUploads.value.isEmpty() &&
                        TransferManager.activeDownloads.value.isEmpty() &&
                        !TransferManager.bundleDownloadState.value.isRunning
                    if (stillEmpty) {
                        stopSelf()
                        break
                    }
                } else {
                    val (title, text, pct) = when {
                        bundle.isRunning -> Triple(
                            "📦 TeleDrive Bundle (${bundle.completedFiles}/${bundle.totalFiles})",
                            "${bundle.speedText} • ${bundle.statusMessage}",
                            (bundle.progress * 100).toInt().coerceIn(0, 99)
                        )
                        uploads.isNotEmpty() -> {
                            val avg = (uploads.values.average() * 100).toInt().coerceIn(1, 99)
                            val first = uploads.keys.firstOrNull()?.substringAfterLast('/') ?: "ফাইল"
                            Triple("☁️ TeleDrive Turbo Upload (${uploads.size}টি একসাথে)", "$first • $avg%", avg)
                        }
                        else -> {
                            val avg = (downloads.values.average() * 100).toInt().coerceIn(1, 99)
                            Triple("⬇️ TeleDrive Download (${downloads.size}টি)", "ডাউনলোড চলছে • $avg%", avg)
                        }
                    }
                    nm?.notify(NOTIF_ID, buildNotification(title, text, pct))
                }
                delay(1000)
            }
        }
    }

    private fun buildNotification(title: String, text: String, progressPct: Int): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, progressPct, progressPct == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TeleDrive Background Transfers",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        isStarted = false
        monitorJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }
}
