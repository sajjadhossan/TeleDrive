package com.teledrive.app.storage

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DocumentExpiryInfo(
    val docPath: String,
    val expiryTimestampMs: Long,
    val docType: String, // "Passport", "Driving License", "NID", "Visa", "Insurance", "Other"
    val daysRemaining: Long,
    val statusText: String,
    val isExpired: Boolean
)

object DocumentExpiryManager {
    private const val PREFS_NAME = "teledrive_doc_expiry_prefs"
    private const val CHANNEL_ID = "teledrive_expiry_reminder_channel"

    fun setDocumentExpiry(context: Context, docPath: String, expiryMs: Long, docType: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong("expiry_$docPath", expiryMs)
            .putString("type_$docPath", docType)
            .apply()

        // Check if expiring soon and trigger local notification check
        checkAndNotifyExpiry(context, docPath, expiryMs, docType)
    }

    fun getDocumentExpiry(context: Context, docPath: String): DocumentExpiryInfo? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expiryMs = prefs.getLong("expiry_$docPath", -1L)
        if (expiryMs == -1L) return null
        val docType = prefs.getString("type_$docPath", "Document") ?: "Document"

        val now = System.currentTimeMillis()
        val diffMs = expiryMs - now
        val daysRemaining = diffMs / (1000 * 60 * 60 * 24)

        val isExpired = daysRemaining < 0
        val statusText = when {
            isExpired -> "EXPIRED (${-daysRemaining} days ago) ⚠️"
            daysRemaining <= 30 -> "Expires in $daysRemaining days! ⏳"
            else -> "Valid ($daysRemaining days left) ✓"
        }

        return DocumentExpiryInfo(
            docPath = docPath,
            expiryTimestampMs = expiryMs,
            docType = docType,
            daysRemaining = daysRemaining,
            statusText = statusText,
            isExpired = isExpired
        )
    }

    fun formatExpiryDate(ms: Long): String {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(ms))
    }

    private fun checkAndNotifyExpiry(context: Context, docPath: String, expiryMs: Long, docType: String) {
        val diffDays = (expiryMs - System.currentTimeMillis()) / (1000 * 60 * 60 * 24)
        if (diffDays in 0..30) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Document Expiry Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                )
                nm.createNotificationChannel(channel)
            }

            val docName = File(docPath).name
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Document Expiring Soon: $docType")
                .setContentText("$docName will expire in $diffDays days. Please plan for renewal.")
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .build()

            nm.notify(docPath.hashCode(), notification)
        }
    }
}
