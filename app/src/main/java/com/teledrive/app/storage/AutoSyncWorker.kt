package com.teledrive.app.storage

import android.util.Log
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.teledrive.app.R
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import java.io.File

object AutoSyncEngine {
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var isRunning = false
    private const val CHANNEL_ID = "teledrive_autosync_channel"
    private const val NOTIF_ID = 7001
    private var debounceJob: Job? = null
    private var wasUploading = false

    fun startAutoSync(context: Context) {
        if (isRunning) return
        isRunning = true

        val appContext = context.applicationContext
        createNotificationChannel(appContext)
        registerMediaObservers(appContext)
        observeUploadNotifications(appContext)

        scope.launch {
            while (isActive) {
                runSyncPass(appContext)
                delay(30000)
            }
        }
    }

    fun triggerImmediateSync(context: Context) {
        val appContext = context.applicationContext
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(2000)
            runSyncPass(appContext)
        }
    }

    private fun registerMediaObservers(context: Context) {
        try {
            val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    super.onChange(selfChange)
                    triggerImmediateSync(context)
                }
            }
            val cr = context.contentResolver
            cr.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
            cr.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
            cr.registerContentObserver(MediaStore.Files.getContentUri("external"), true, observer)
        } catch (e: Exception) { Log.w("AutoSyncWorker", "Ignored exception: ${e.message}", e) }
    }

    private fun observeUploadNotifications(context: Context) {
        scope.launch {
            TransferManager.activeUploads.collectLatest { uploads ->
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return@collectLatest
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    return@collectLatest
                }

                if (uploads.isNotEmpty()) {
                    wasUploading = true
                    val avgPct = (uploads.values.average() * 100).toInt().coerceIn(1, 99)
                    val firstFile = uploads.keys.firstOrNull()?.substringAfterLast('/') ?: "ফাইল"
                    val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_sys_upload)
                        .setContentTitle("☁️ TeleDrive Auto Backup (${uploads.size}টি ফাইল)")
                        .setContentText("$firstFile • $avgPct%")
                        .setProgress(100, avgPct, false)
                        .setOngoing(true)
                        .setOnlyAlertOnce(true)
                        .build()
                    nm.notify(NOTIF_ID, notif)
                } else if (wasUploading) {
                    wasUploading = false
                    val hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
                    val isQuietHours = hr in 0..6
                    val doneNotif = NotificationCompat.Builder(context, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                        .setContentTitle("✅ TeleDrive ব্যাকআপ সম্পন্ন")
                        .setContentText("সব নতুন ফাইল টেলিগ্রাম ক্লাউডে নিরাপদে সেভ হয়েছে।")
                        .setSilent(isQuietHours)
                        .setAutoCancel(true)
                        .build()
                    nm.notify(NOTIF_ID, doneNotif)
                }
            }
        }
    }

    private fun runSyncPass(context: Context) {
        try {
            RecycleBinManager.purgeExpiredTrash(context)
            if (DeviceStorageManager.isAutoCleanScreenshots7dEnabled(context)) {
                val cutoffMs = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
                val backedUp = DeviceStorageManager.getBackedUpPaths(context)
                val ssDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "Screenshots")
                if (ssDir.exists() && ssDir.isDirectory) {
                    ssDir.listFiles()?.forEach { f ->
                        if (f.isFile && f.lastModified() < cutoffMs && backedUp.contains(f.absolutePath)) {
                            try { f.delete() } catch (e: Exception) { Log.w("AutoSyncWorker", "Ignored exception: ${e.message}", e) }
                        }
                    }
                }
            }
            val prefs = context.getSharedPreferences("teledrive_sync_prefs", Context.MODE_PRIVATE)
            val autoSyncPhotos = prefs.getBoolean("auto_sync_photos", true)
            val autoSyncVideos = prefs.getBoolean("auto_sync_videos", true)
            val autoSyncAudio = prefs.getBoolean("auto_sync_audio", true)
            val autoSyncAllDevice = prefs.getBoolean("auto_sync_all_device", true)

            // Respect Wi-Fi Only / Charging Only + Night Owl Scheduler settings
            val canNetworkBackup = TransferManager.canPerformBackup(context)
            val canRunSync = canNetworkBackup && NightOwlScheduler.shouldRunBackupNow(context)

            val recBackupPrefs = context.getSharedPreferences("teledrive_recursive_backup_paths", Context.MODE_PRIVATE)
            val recDeletePrefs = context.getSharedPreferences("teledrive_recursive_delete_paths", Context.MODE_PRIVATE)
            val enabledRecursivePaths = (recBackupPrefs.all.filterValues { it == true }.keys +
                recDeletePrefs.all.filterValues { it == true }.keys).toSet()
            val hasPerFolderBackup = enabledRecursivePaths.isNotEmpty() ||
                DeviceStorageManager.getAutoBackupFolders(context).any { it.value }

            if (canRunSync && (autoSyncPhotos || autoSyncVideos || autoSyncAudio || autoSyncAllDevice || hasPerFolderBackup)) {
                        val backedUpPaths = DeviceStorageManager.getBackedUpPaths(context)
                        val queuedSet = mutableSetOf<String>()
                        val newBatchRequests = mutableListOf<Pair<FileItem, String>>()

                        // 0. Per-folder Recursive Auto-Backup (Parent + Subfolders)
                        for (rootPath in enabledRecursivePaths) {
                            try {
                                val rootDir = File(rootPath)
                                val (_, pendingPairs) = DeviceStorageManager.collectFilesRecursively(rootDir, backedUpPaths)
                                for ((fi, targetFolder) in pendingPairs) {
                                    if (queuedSet.add(fi.path)) {
                                        newBatchRequests.add(fi to targetFolder)
                                    }
                                }
                            } catch (e: Exception) { Log.w("AutoSyncWorker", "Ignored exception: ${e.message}", e) }
                        }

                        // 0.5 Per-folder Media Album Auto-Backup
                        try {
                            val albums = DeviceStorageManager.getPhotoAlbums(context)
                            for (album in albums) {
                                if (DeviceStorageManager.isAutoBackupFolderEnabled(context, album.name)) {
                                    for (m in album.items) {
                                        val p = m.path
                                        if (!backedUpPaths.contains(p) && !backedUpPaths.contains(m.uriString) && queuedSet.add(p)) {
                                            val f = File(p)
                                            if (f.exists() && f.length() > 0L) {
                                                newBatchRequests.add(
                                                    FileItem(
                                                        id = m.id,
                                                        name = m.name,
                                                        path = p,
                                                        sizeBytes = if (m.sizeBytes > 0L) m.sizeBytes else f.length(),
                                                        lastModified = m.dateTakenMs,
                                                        isDirectory = false,
                                                        type = if (m.isVideo) FileType.VIDEO else FileType.IMAGE
                                                    ) to album.name
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (e: Exception) { Log.w("AutoSyncWorker", "Ignored exception: ${e.message}", e) }

                        if (autoSyncPhotos) {
                            val timelinePhotos = DeviceStorageManager.getTimelinePhotos(context)
                            val allPhotos = timelinePhotos.values.flatten()

                            for (item in allPhotos) {
                                if (!autoSyncAllDevice && !DeviceStorageManager.isAutoBackupFolderEnabled(context, item.albumName)) continue
                                if (!backedUpPaths.contains(item.path) && !backedUpPaths.contains(item.uriString) && queuedSet.add(item.path)) {
                                    val file = File(item.path)
                                    if (file.exists()) {
                                        val fileItem = FileItem(
                                            id = item.id,
                                            name = item.name,
                                            path = item.path,
                                            sizeBytes = if (item.sizeBytes > 0L) item.sizeBytes else file.length(),
                                            lastModified = item.dateTakenMs,
                                            isDirectory = false,
                                            type = FileType.IMAGE
                                        )
                                        val targetFolder = when {
                                            item.albumName.contains("Screenshot", ignoreCase = true) -> "Screenshots"
                                            item.albumName.isNotBlank() -> item.albumName
                                            else -> "Camera"
                                        }
                                        newBatchRequests.add(fileItem to targetFolder)
                                    }
                                }
                            }
                        }

                        if (autoSyncVideos) {
                            val videos = DeviceStorageManager.getVideos(context)

                            for (item in videos) {
                                if (!backedUpPaths.contains(item.path) && !backedUpPaths.contains(item.uriString)) {
                                    val file = File(item.path)
                                    if (file.exists()) {
                                        val fileItem = FileItem(
                                            id = item.id,
                                            name = item.name,
                                            path = item.path,
                                            sizeBytes = if (item.sizeBytes > 0L) item.sizeBytes else file.length(),
                                            lastModified = item.dateTakenMs,
                                            isDirectory = false,
                                            type = FileType.VIDEO
                                        )
                                        newBatchRequests.add(fileItem to "Videos")
                                    }
                                }
                            }
                        }

                        if (autoSyncAudio) {
                            try {
                                val audioProj = arrayOf(
                                    android.provider.MediaStore.Audio.Media._ID,
                                    android.provider.MediaStore.Audio.Media.DISPLAY_NAME,
                                    android.provider.MediaStore.Audio.Media.DATA,
                                    android.provider.MediaStore.Audio.Media.SIZE,
                                    android.provider.MediaStore.Audio.Media.DATE_ADDED
                                )
                                context.contentResolver.query(
                                    android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                                    audioProj,
                                    null,
                                    null,
                                    "${android.provider.MediaStore.Audio.Media.DATE_ADDED} DESC"
                                )?.use { c ->
                                    val idCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media._ID)
                                    val nameCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.DISPLAY_NAME)
                                    val dataCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.DATA)
                                    val sizeCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.SIZE)
                                    val dateCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.DATE_ADDED)
                                    while (c.moveToNext()) {
                                        val p = c.getString(dataCol) ?: continue
                                        if (!backedUpPaths.contains(p)) {
                                            val f = File(p)
                                            if (f.exists() && f.length() > 0L) {
                                                val fileItem = FileItem(
                                                    id = c.getLong(idCol).toString(),
                                                    name = c.getString(nameCol) ?: f.name,
                                                    path = p,
                                                    sizeBytes = c.getLong(sizeCol).let { if (it > 0L) it else f.length() },
                                                    lastModified = c.getLong(dateCol) * 1000L,
                                                    isDirectory = false,
                                                    type = FileType.AUDIO
                                                )
                                                newBatchRequests.add(fileItem to "Audio")
                                            }
                                        }
                                    }
                                }
                            } catch (e: Exception) { Log.w("AutoSyncWorker", "Ignored exception: ${e.message}", e) }
                        }

                        // Auto-Sync Scanned Documents Vault
                        try {
                            val docRoot = CamScannerEngine.getScannerRootDir(context)
                            val scannedDocs = docRoot.walkTopDown().filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }.toList()
                            for (doc in scannedDocs) {
                                if (!backedUpPaths.contains(doc.absolutePath)) {
                                    val fileItem = FileItem(
                                        id = doc.absolutePath,
                                        name = doc.name,
                                        path = doc.absolutePath,
                                        sizeBytes = doc.length(),
                                        lastModified = doc.lastModified(),
                                        isDirectory = false,
                                        type = FileType.DOCUMENT
                                    )
                                    newBatchRequests.add(fileItem to "Documents")
                                }
                            }
                        } catch (e: Exception) { Log.w("AutoSyncWorker", "Ignored exception: ${e.message}", e) }

                        // Full-Device Automatic Folder-by-Folder Scan (Videos, Photos, Audio, PDFs, Excel, APK, ZIP, Docs)
                        if (autoSyncAllDevice) {
                            try {
                                val extRoot = android.os.Environment.getExternalStorageDirectory()
                                if (extRoot != null && extRoot.exists()) {
                                    extRoot.walkTopDown()
                                        .maxDepth(5)
                                        .onEnter { dir ->
                                            !dir.name.startsWith(".") &&
                                                dir.name != "Android" &&
                                                dir.name != "TeleDrive_Backups" &&
                                                dir.name != "TeleDrive_Downloads" &&
                                                !DeviceStorageManager.isFolderExcluded(context, dir.absolutePath)
                                        }
                                        .forEach { f ->
                                            if (f.isFile && !f.name.startsWith(".") && f.length() > 0L) {
                                                val abs = f.absolutePath
                                                if (!backedUpPaths.contains(abs) && queuedSet.add(abs)) {
                                                    val fType = DeviceStorageManager.detectFileType(f.name)
                                                    val folderHint = f.parentFile?.name?.takeIf { it.isNotBlank() } ?: "Documents"
                                                    newBatchRequests.add(
                                                        FileItem(
                                                            id = abs,
                                                            name = f.name,
                                                            path = abs,
                                                            sizeBytes = f.length(),
                                                            lastModified = f.lastModified(),
                                                            isDirectory = false,
                                                            type = fType
                                                        ) to folderHint
                                                    )
                                                }
                                            }
                                        }
                                }
                            } catch (e: Exception) { Log.w("AutoSyncWorker", "Ignored exception: ${e.message}", e) }
                        }

                        if (newBatchRequests.isNotEmpty()) {
                            TransferManager.enqueueBatchUploadRequests(context, newBatchRequests)
                        }
                    }
                } catch (e: Exception) { Log.w("AutoSyncWorker", "Ignored exception: ${e.message}", e) }
    }

    private fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "TeleDrive Auto Sync"
            val descriptionText = "Monitors and backs up newly captured photos and videos"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
            }
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
}
