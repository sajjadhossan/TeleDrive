package com.teledrive.app.storage

import android.util.Log
import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CategoryBackupStat(
    val type: FileType,
    val label: String,
    val emoji: String,
    val targetFolder: String,
    val totalCount: Int,
    val backedUpCount: Int,
    val pendingFiles: List<FileItem>,
    val totalBytes: Long
) {
    val pendingCount: Int get() = (totalCount - backedUpCount).coerceAtLeast(0)
    val progress: Float get() = if (totalCount > 0) (backedUpCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 1f
}

data class FullDeviceBackupAudit(
    val totalFiles: Int,
    val backedUpFiles: Int,
    val pendingFiles: Int,
    val totalBytes: Long,
    val backedUpBytes: Long,
    val categories: List<CategoryBackupStat>,
    val allPendingItems: List<Pair<FileItem, String>>
) {
    val overallProgress: Float get() = if (totalFiles > 0) (backedUpFiles.toFloat() / totalFiles.toFloat()).coerceIn(0f, 1f) else 1f
    val isAllBackedUp: Boolean get() = totalFiles > 0 && pendingFiles == 0
}

/**
 * UniversalBackupAuditor — Audits EVERY file type on the user's phone
 * (Photos, Videos, Documents, Audio, ZIP/Archives, APKs, Others)
 * and reports exact backed-up vs pending counts.
 */
object UniversalBackupAuditor {

    /** Last completed audit, shared by every screen so backup status has a single source. */
    val lastAudit = kotlinx.coroutines.flow.MutableStateFlow<FullDeviceBackupAudit?>(null)

    suspend fun auditIfNeeded(context: Context): FullDeviceBackupAudit {
        lastAudit.value?.let { return it }
        return auditAllDeviceFiles(context)
    }

    suspend fun auditAllDeviceFiles(context: Context): FullDeviceBackupAudit = withContext(Dispatchers.IO) {
        val backedUpSet = DeviceStorageManager.getBackedUpPaths(context)
        val seenPaths = mutableSetOf<String>()

        // Backup scope: only watched folders / enabled auto-backup folders / recursive roots.
        // Counting every APK, zip or random download as "pending" forever makes the audit
        // meaningless, so files outside the scope are skipped unless they are backed up.
        val scopeRoots = mutableListOf<String>()
        val scopeFolderNames = mutableSetOf<String>()
        try {
            fun addRoot(dir: File?) {
                if (dir != null && dir.exists()) scopeRoots.add(dir.absolutePath)
            }
            addRoot(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera"))
            addRoot(File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Screenshots"))
            addRoot(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS))
            DeviceStorageManager.getAutoBackupFolders(context)
                .filterValues { it }
                .keys
                .forEach { scopeFolderNames.add(it) }
            for (prefsName in listOf("teledrive_recursive_backup_paths", "teledrive_recursive_delete_paths")) {
                context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).all
                    .filterValues { it == true }
                    .keys
                    .forEach { addRoot(File(it)) }
            }
        } catch (e: Exception) { Log.w("UniversalBackupAuditor", "Ignored exception: ${e.message}", e) }
        fun inBackupScope(path: String?): Boolean {
            if (path.isNullOrBlank()) return false
            if (scopeRoots.any { path == it || path.startsWith("$it/") }) return true
            return scopeFolderNames.any { name -> path.contains("/$name/", ignoreCase = true) }
        }

        val buckets = linkedMapOf<FileType, MutableList<Pair<FileItem, Boolean>>>(
            FileType.IMAGE to mutableListOf(),
            FileType.VIDEO to mutableListOf(),
            FileType.DOCUMENT to mutableListOf(),
            FileType.AUDIO to mutableListOf(),
            FileType.ARCHIVE to mutableListOf(),
            FileType.APK to mutableListOf(),
            FileType.OTHER to mutableListOf()
        )

        fun isItemBackedUp(path: String, uriString: String? = null): Boolean {
            if (path.isNotBlank() && backedUpSet.contains(path)) return true
            if (!uriString.isNullOrBlank() && backedUpSet.contains(uriString)) return true
            return false
        }

        // 1. Photos & Videos (via MediaStore Images/Video for accurate URIs & album info)
        try {
            val photos = DeviceStorageManager.getTimelinePhotos(context).values.flatten()
            for (p in photos) {
                if (p.path.isNotBlank() && !seenPaths.add(p.path)) continue
                val backed = isItemBackedUp(p.path, p.uriString)
                if (!backed && !inBackupScope(p.path.ifBlank { p.uriString })) continue
                val item = FileItem(
                    id = p.id,
                    name = p.name,
                    path = p.path.ifBlank { p.uriString },
                    sizeBytes = p.sizeBytes,
                    lastModified = p.dateTakenMs,
                    isDirectory = false,
                    type = FileType.IMAGE,
                    isCloud = backed
                )
                buckets[FileType.IMAGE]?.add(item to backed)
            }
        } catch (e: Exception) { Log.w("UniversalBackupAuditor", "Ignored exception: ${e.message}", e) }

        try {
            val videos = DeviceStorageManager.getVideos(context)
            for (v in videos) {
                if (v.path.isNotBlank() && !seenPaths.add(v.path)) continue
                val backed = isItemBackedUp(v.path, v.uriString)
                if (!backed && !inBackupScope(v.path.ifBlank { v.uriString })) continue
                val item = FileItem(
                    id = v.id,
                    name = v.name,
                    path = v.path.ifBlank { v.uriString },
                    sizeBytes = v.sizeBytes,
                    lastModified = v.dateTakenMs,
                    isDirectory = false,
                    type = FileType.VIDEO,
                    isCloud = backed
                )
                buckets[FileType.VIDEO]?.add(item to backed)
            }
        } catch (e: Exception) { Log.w("UniversalBackupAuditor", "Ignored exception: ${e.message}", e) }

        // 2. Scanned Documents in TeleScan Vault
        try {
            val docRoot = CamScannerEngine.getScannerRootDir(context)
            docRoot.walkTopDown()
                .filter { it.isFile && !it.name.startsWith(".") }
                .forEach { doc ->
                    if (seenPaths.add(doc.absolutePath)) {
                        val backed = isItemBackedUp(doc.absolutePath)
                        if (!backed && !inBackupScope(doc.absolutePath)) return@forEach
                        val item = FileItem(
                            id = doc.absolutePath,
                            name = doc.name,
                            path = doc.absolutePath,
                            sizeBytes = doc.length(),
                            lastModified = doc.lastModified(),
                            isDirectory = false,
                            type = FileType.DOCUMENT,
                            isCloud = backed
                        )
                        buckets[FileType.DOCUMENT]?.add(item to backed)
                    }
                }
        } catch (e: Exception) { Log.w("UniversalBackupAuditor", "Ignored exception: ${e.message}", e) }

        // 3. All Other Device Files (Documents, Audio, Archives, APKs, Downloads, etc.) via MediaStore.Files
        try {
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_MODIFIED
            )
            val sortOrder = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                projection,
                "${MediaStore.Files.FileColumns.SIZE} > 0",
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val path = cursor.getString(dataCol) ?: continue
                    if (path.isBlank() || path.contains("/Android/data/") || path.contains("/.")) continue
                    if (!seenPaths.add(path)) continue

                    val name = cursor.getString(nameCol) ?: File(path).name
                    val size = cursor.getLong(sizeCol)
                    val dateMs = cursor.getLong(dateCol) * 1000L
                    val detectedType = detectType(name)
                    // Skip images/videos if they were already missed or thumbnails; allow docs, audio, archives, apks, others
                    val uriStr = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), id).toString()
                    val backed = isItemBackedUp(path, uriStr)
                    if (!backed && !inBackupScope(path)) continue

                    val item = FileItem(
                        id = path,
                        name = name,
                        path = path,
                        sizeBytes = size,
                        lastModified = dateMs,
                        isDirectory = false,
                        type = detectedType,
                        isCloud = backed
                    )
                    buckets[detectedType]?.add(item to backed)
                }
            }
        } catch (e: Exception) { Log.w("UniversalBackupAuditor", "Ignored exception: ${e.message}", e) }

        val categoryMeta = mapOf(
            FileType.IMAGE to Triple("Photos", "🖼️", "Camera"),
            FileType.VIDEO to Triple("Videos", "🎬", "Videos"),
            FileType.DOCUMENT to Triple("Documents & PDF", "📄", "Documents"),
            FileType.AUDIO to Triple("Audio & Music", "🎵", "Audio"),
            FileType.ARCHIVE to Triple("ZIP & Archives", "🗜️", "Archives"),
            FileType.APK to Triple("App Installers (APK)", "📦", "Apps"),
            FileType.OTHER to Triple("Other Files", "📁", "General")
        )

        var grandTotal = 0
        var grandBackedUp = 0
        var grandTotalBytes = 0L
        var grandBackedUpBytes = 0L
        val allPending = mutableListOf<Pair<FileItem, String>>()

        val categoryStats = buckets.mapNotNull { (type, list) ->
            if (list.isEmpty()) return@mapNotNull null
            val (label, emoji, folder) = categoryMeta[type] ?: Triple("Files", "📁", "General")
            val total = list.size
            val backedCount = list.count { it.second }
            val pending = list.filter { !it.second }.map { it.first }
            val bytes = list.sumOf { it.first.sizeBytes }
            val backedBytes = list.filter { it.second }.sumOf { it.first.sizeBytes }

            grandTotal += total
            grandBackedUp += backedCount
            grandTotalBytes += bytes
            grandBackedUpBytes += backedBytes
            pending.forEach { allPending.add(it to folder) }

            CategoryBackupStat(
                type = type,
                label = label,
                emoji = emoji,
                targetFolder = folder,
                totalCount = total,
                backedUpCount = backedCount,
                pendingFiles = pending,
                totalBytes = bytes
            )
        }

        val audit = FullDeviceBackupAudit(
            totalFiles = grandTotal,
            backedUpFiles = grandBackedUp,
            pendingFiles = (grandTotal - grandBackedUp).coerceAtLeast(0),
            totalBytes = grandTotalBytes,
            backedUpBytes = grandBackedUpBytes,
            categories = categoryStats,
            allPendingItems = allPending
        )
        lastAudit.value = audit
        audit
    }

    fun detectType(name: String): FileType {
        val ext = name.substringAfterLast(".", "").lowercase()
        return when (ext) {
            "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic" -> FileType.IMAGE
            "mp4", "mkv", "avi", "mov", "webm", "flv", "3gp" -> FileType.VIDEO
            "mp3", "m4a", "flac", "wav", "ogg", "aac", "opus" -> FileType.AUDIO
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv" -> FileType.DOCUMENT
            "zip", "rar", "7z", "tar", "gz" -> FileType.ARCHIVE
            "apk", "apks", "xapk" -> FileType.APK
            else -> FileType.OTHER
        }
    }
}
