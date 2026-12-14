package com.teledrive.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.TransferState
import com.teledrive.app.storage.UniversalBackupAuditor

data class BackupStatusSummary(
    val pendingDeviceFiles: Int = 0,
    val pendingUploads: Int = 0,
    val isUploading: Boolean = false,
    val auditReady: Boolean = false
) {
    val pendingTotal: Int get() = pendingDeviceFiles + pendingUploads
    val isComplete: Boolean get() = auditReady && pendingTotal == 0 && !isUploading
}

/** One shared backup status: the latest device audit plus the live transfer queue. */
@Composable
fun rememberBackupStatusSummary(): BackupStatusSummary {
    val audit by UniversalBackupAuditor.lastAudit.collectAsState()
    val queue by TransferManager.taskQueue.collectAsState()
    val activeUploads by TransferManager.activeUploads.collectAsState()
    return remember(audit, queue, activeUploads) {
        val pendingUploads = queue.count {
            it.state == TransferState.PENDING || it.state == TransferState.UPLOADING
        }
        val uploading = activeUploads.isNotEmpty() || queue.any { it.state == TransferState.UPLOADING }
        BackupStatusSummary(
            pendingDeviceFiles = audit?.allPendingItems?.size ?: 0,
            pendingUploads = pendingUploads,
            isUploading = uploading,
            auditReady = audit != null
        )
    }
}

fun backupStatusText(summary: BackupStatusSummary): String = when {
    !summary.auditReady -> "⏳ ব্যাকআপ স্ট্যাটাস যাচাই হচ্ছে…"
    summary.isComplete -> "✅ সব ফাইল ব্যাকআপড"
    summary.isUploading -> "⏳ ${summary.pendingTotal}টি ফাইল বাকি • আপলোড চলছে…"
    else -> "⏳ ${summary.pendingTotal}টি ফাইল বাকি"
}
