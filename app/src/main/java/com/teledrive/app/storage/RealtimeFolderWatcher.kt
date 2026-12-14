package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.FileObserver
import com.teledrive.app.model.FileItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * RealtimeFolderWatcher (#10 Real-Time Folder Sync Watcher via FileObserver)
 *
 * Watches Camera, Screenshots, and Downloads in real time and queues newly written
 * files into TransferManager immediately.
 */
object RealtimeFolderWatcher {
    private const val PREFS_NAME = "teledrive_realtime_watcher"
    private const val KEY_ENABLED = "realtime_watch_enabled"

    private val observers = mutableListOf<FileObserver>()

    private val _isWatching = MutableStateFlow(false)
    val isWatching: StateFlow<Boolean> = _isWatching.asStateFlow()

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (enabled) start(context) else stop()
    }

    fun refreshWatchers(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, true).apply()
        stop()
        start(context)
    }

    fun start(context: Context) {
        if (_isWatching.value) return
        val appCtx = context.applicationContext
        val watchDirs = linkedSetOf<File>()
        listOf(
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera"),
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Screenshots"),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        ).filter { it.exists() && it.isDirectory }.forEach { watchDirs.add(it) }

        val recBackupPrefs = appCtx.getSharedPreferences("teledrive_recursive_backup_paths", Context.MODE_PRIVATE)
        val recDeletePrefs = appCtx.getSharedPreferences("teledrive_recursive_delete_paths", Context.MODE_PRIVATE)
        val enabledRoots = (recBackupPrefs.all.filterValues { it == true }.keys +
            recDeletePrefs.all.filterValues { it == true }.keys)
            .map { File(it) }
            .filter { it.exists() && it.isDirectory }

        for (root in enabledRoots) {
            try {
                root.walkTopDown()
                    .maxDepth(4)
                    .onEnter { d -> !d.name.startsWith(".") && d.name != "Android" }
                    .filter { it.isDirectory }
                    .take(80)
                    .forEach { watchDirs.add(it) }
            } catch (e: Exception) { Log.w("RealtimeFolderWatcher", "Ignored exception: ${e.message}", e) }
        }

        val mask = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO
        for (dir in watchDirs) {
            val observer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                object : FileObserver(dir, mask) {
                    override fun onEvent(event: Int, path: String?) {
                        handleNewFile(appCtx, dir, path)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                object : FileObserver(dir.absolutePath, mask) {
                    override fun onEvent(event: Int, path: String?) {
                        handleNewFile(appCtx, dir, path)
                    }
                }
            }
            observer.startWatching()
            observers.add(observer)
        }
        _isWatching.value = observers.isNotEmpty()
    }

    fun stop() {
        observers.forEach {
            try { it.stopWatching() } catch (e: Exception) { Log.w("RealtimeFolderWatcher", "Ignored exception: ${e.message}", e) }
        }
        observers.clear()
        _isWatching.value = false
    }

    private fun handleNewFile(context: Context, dir: File, relativeName: String?) {
        if (relativeName.isNullOrBlank() || relativeName.startsWith(".")) return
        val file = File(dir, relativeName)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return
        if (TransferManager.isFileBackedUp(file.absolutePath)) return
        if (DeviceStorageManager.isFolderExcluded(context, dir.absolutePath)) return
        if (!NightOwlScheduler.shouldRunBackupNow(context)) return
        if (!TransferManager.canPerformBackup(context)) return

        val item = FileItem(
            id = file.absolutePath,
            name = file.name,
            path = file.absolutePath,
            sizeBytes = file.length(),
            lastModified = file.lastModified(),
            isDirectory = false,
            type = DeviceStorageManager.detectFileType(file.name),
            isCloud = false
        )
        CloudIndexDatabase.getInstance(context).upsertFile(item, folderName = dir.name, isBackedUp = false)
        TransferManager.enqueueBatchUpload(context, listOf(item), targetFolderName = dir.name)
    }
}
