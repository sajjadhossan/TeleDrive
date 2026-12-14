package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.content.IntentFilter
import android.os.Build
import android.os.Environment
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.telegram.TelegramManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume

enum class TransferState {
    PENDING,
    UPLOADING,
    COMPLETED,
    FAILED
}

data class TransferTask(
    val fileItem: FileItem,
    val targetFolderName: String,
    val progress: Float = 0f,
    val state: TransferState = TransferState.PENDING,
    val bytesTransferred: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBps: Long = 0L,
    val formattedSpeed: String = "",
    val error: String? = null,
    val retryCount: Int = 0,
    /** Keep the local file even when auto-offload / delete-after-backup is enabled. */
    val keepLocalCopy: Boolean = false
)

data class BundleDownloadState(
    val isRunning: Boolean = false,
    val bundleName: String = "",
    val totalFiles: Int = 0,
    val completedFiles: Int = 0,
    val totalBytes: Long = 0L,
    val processedBytes: Long = 0L,
    val progress: Float = 0f,
    val speedText: String = "",
    val outputPath: String? = null,
    val partPaths: List<String> = emptyList(),
    val statusMessage: String = "",
    val error: String? = null,
    val isCompleted: Boolean = false
)

object TransferManager {
    private const val MAX_CONCURRENT_UPLOADS = 4
    private const val MAX_CONCURRENT_DOWNLOADS = 4

    /** No upload progress for this long means the TDLib callback is lost - free the worker. */
    private const val UPLOAD_STALL_TIMEOUT_MS = 8 * 60_000L

    private val _activeUploads = MutableStateFlow<Map<String, Float>>(emptyMap())
    val activeUploads: StateFlow<Map<String, Float>> = _activeUploads.asStateFlow()

    private val _activeDownloads = MutableStateFlow<Map<String, Float>>(emptyMap())
    val activeDownloads: StateFlow<Map<String, Float>> = _activeDownloads.asStateFlow()

    private val _backedUpSet = MutableStateFlow<Set<String>>(emptySet())
    val backedUpSet: StateFlow<Set<String>> = _backedUpSet.asStateFlow()

    private val _liveSpeedEtaText = MutableStateFlow("")
    val liveSpeedEtaText: StateFlow<String> = _liveSpeedEtaText.asStateFlow()

    private val _needsAllFilesPermissionForDelete = MutableStateFlow(false)
    val needsAllFilesPermissionForDelete: StateFlow<Boolean> = _needsAllFilesPermissionForDelete.asStateFlow()

    fun clearDeletePermissionAlert() {
        _needsAllFilesPermissionForDelete.value = false
    }

    private val _taskQueue = MutableStateFlow<List<TransferTask>>(emptyList())
    val taskQueue: StateFlow<List<TransferTask>> = _taskQueue.asStateFlow()

    private val _bundleDownloadState = MutableStateFlow(BundleDownloadState())
    val bundleDownloadState: StateFlow<BundleDownloadState> = _bundleDownloadState.asStateFlow()

    private val _bundledFileKeys = MutableStateFlow<Set<String>>(emptySet())
    val bundledFileKeys: StateFlow<Set<String>> = _bundledFileKeys.asStateFlow()

    private val pendingQueue = ConcurrentLinkedQueue<TransferTask>()
    private val activeUploadWorkers = AtomicInteger(0)
    private val queueLock = Any()
    private val stateLock = Any()
    private val bundleCancelled = AtomicBoolean(false)
    private var bundleJob: Job? = null

    private var networkCallbackRegistered = false
    private val backedUpReconcileStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    fun init(context: Context) {
        val appCtx = context.applicationContext
        _backedUpSet.value = DeviceStorageManager.getBackedUpPaths(appCtx)
        // Merge the persistent SQLite cloud index back into the backed-up set once per process,
        // so a wiped/moved-records database does not make every file look pending.
        if (backedUpReconcileStarted.compareAndSet(false, true)) {
            CoroutineScope(Dispatchers.IO).launch {
                val merged = DeviceStorageManager.reconcileBackedUpRecords(appCtx)
                if (merged != null) _backedUpSet.value = merged
            }
        }
        val bundlePrefs = appCtx.getSharedPreferences("teledrive_bundle_history", Context.MODE_PRIVATE)
        _bundledFileKeys.value = bundlePrefs.getStringSet("bundled_keys", emptySet()) ?: emptySet()
        registerNetworkRecoveryCallback(appCtx)
    }

    private fun registerNetworkRecoveryCallback(context: Context) {
        if (networkCallbackRegistered) return
        networkCallbackRegistered = true
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    retryFailedTasks(context)
                    if (pendingQueue.isNotEmpty()) {
                        processNextInQueue(context)
                    }
                }
            })
        } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
    }

    fun retryFailedTasks(context: Context) {
        val failed = synchronized(stateLock) {
            _taskQueue.value.filter { it.state == TransferState.FAILED }
        }
        if (failed.isEmpty()) return
        failed.forEach { task ->
            val path = task.fileItem.path.ifBlank { task.fileItem.id }
            updateTaskInList(path) { it.copy(state = TransferState.PENDING, error = null, retryCount = 0) }
            pendingQueue.offer(task.copy(state = TransferState.PENDING, error = null, retryCount = 0))
        }
        processNextInQueue(context)
    }

    fun retrySingleTask(context: Context, pathOrId: String) {
        val target = synchronized(stateLock) {
            _taskQueue.value.firstOrNull { it.fileItem.path == pathOrId || it.fileItem.id == pathOrId }
        } ?: return
        val path = target.fileItem.path.ifBlank { target.fileItem.id }
        updateTaskInList(path) { it.copy(state = TransferState.PENDING, error = null, retryCount = 0) }
        pendingQueue.offer(target.copy(state = TransferState.PENDING, error = null, retryCount = 0))
        processNextInQueue(context)
    }

    fun clearCompletedTasks() {
        synchronized(stateLock) {
            _taskQueue.value = _taskQueue.value.filterNot { it.state == TransferState.COMPLETED }
        }
    }

    private val _isQueuePaused = MutableStateFlow(false)
    val isQueuePaused: StateFlow<Boolean> = _isQueuePaused.asStateFlow()

    fun pauseAllQueue() {
        _isQueuePaused.value = true
    }

    fun resumeAllQueue(context: Context) {
        _isQueuePaused.value = false
        processNextInQueue(context)
    }

    /**
     * Adaptive Thread Scaling:
     * - Fast Wi-Fi / 5G / >= 30 Mbps -> 6 concurrent workers
     * - Standard 4G -> 4 concurrent workers
     * - Slow / < 5 Mbps -> 2 concurrent workers (avoids timeouts)
     */
    fun getAdaptiveWorkerLimit(context: Context): Int {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            if (caps == null) return 3
            val downKbps = caps.linkDownstreamBandwidthKbps
            val isUnmetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            when {
                isUnmetered && downKbps >= 25_000 -> 6
                downKbps in 1..5_000 -> 2
                else -> MAX_CONCURRENT_UPLOADS
            }
        } catch (_: Exception) {
            MAX_CONCURRENT_UPLOADS
        }
    }

    fun bundleKeyFor(item: FileItem): String {
        return "${item.name.lowercase().trim()}|${item.sizeBytes}"
    }

    fun clearBundledHistory(context: Context) {
        context.getSharedPreferences("teledrive_bundle_history", Context.MODE_PRIVATE)
            .edit().remove("bundled_keys").apply()
        _bundledFileKeys.value = emptySet()
    }

    private fun markFileBundled(context: Context, item: FileItem) {
        synchronized(stateLock) {
            val key = bundleKeyFor(item)
            val updated = _bundledFileKeys.value.toMutableSet().apply { add(key) }
            _bundledFileKeys.value = updated
            context.getSharedPreferences("teledrive_bundle_history", Context.MODE_PRIVATE)
                .edit().putStringSet("bundled_keys", updated).apply()
        }
    }

    fun selectFilesForBatch(
        context: Context,
        files: List<FileItem>,
        skipAlreadyBundled: Boolean,
        maxBatchBytes: Long
    ): List<FileItem> {
        val bundled = if (skipAlreadyBundled) {
            if (_bundledFileKeys.value.isEmpty()) {
                context.getSharedPreferences("teledrive_bundle_history", Context.MODE_PRIVATE)
                    .getStringSet("bundled_keys", emptySet()) ?: emptySet()
            } else {
                _bundledFileKeys.value
            }
        } else {
            emptySet()
        }

        val candidates = if (skipAlreadyBundled) {
            files.filter { !bundled.contains(bundleKeyFor(it)) }
        } else {
            files
        }

        if (maxBatchBytes <= 0L || candidates.isEmpty()) return candidates

        val selected = mutableListOf<FileItem>()
        var accumulated = 0L
        for (item in candidates) {
            val sz = item.sizeBytes.coerceAtLeast(0L)
            if (selected.isNotEmpty() && accumulated + sz > maxBatchBytes) {
                break
            }
            selected.add(item)
            accumulated += sz
        }
        return selected
    }

    fun isFileBackedUp(pathOrUri: String): Boolean {
        return _backedUpSet.value.contains(pathOrUri)
    }

    fun isUploading(path: String): Boolean {
        return _activeUploads.value.containsKey(path) || _taskQueue.value.any { it.fileItem.path == path && it.state == TransferState.UPLOADING }
    }

    fun getUploadProgress(path: String): Float {
        return _activeUploads.value[path] ?: _taskQueue.value.firstOrNull { it.fileItem.path == path }?.progress ?: 0f
    }

    fun cancelUpload(path: String) {
        val progressMap = _activeUploads.value.toMutableMap()
        progressMap.remove(path)
        _activeUploads.value = progressMap

        val list = _taskQueue.value.toMutableList()
        list.removeAll { it.fileItem.path == path }
        _taskQueue.value = list
    }

    fun triggerSuccessHaptic(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
    }

    /**
     * Enqueue multiple files with custom target folders in sequence with Pending state and live % updates.
     * When [forceReupload] is true the backed-up / duplicate checks are skipped, so files that are
     * already in the vault are uploaded again (used by "Force re-backup").
     */
    fun enqueueBatchUploadRequests(context: Context, requests: List<Pair<FileItem, String>>, forceReupload: Boolean = false) {
        CoroutineScope(Dispatchers.IO).launch {
            val backedUp = _backedUpSet.value
            val dedupEnabled = DeviceStorageManager.isDuplicatePreventionEnabled(context)
            val excludedTerms = DeviceStorageManager.getExcludedFoldersCsv(context)
                .split(",").map { it.trim() }.filter { it.isNotBlank() }
            val existingInQueue = _taskQueue.value
                .filter { it.state == TransferState.PENDING || it.state == TransferState.UPLOADING }
                .map { it.fileItem.path.ifBlank { it.fileItem.id } }
                .toSet()
            var skippedDupCount = 0
            val newTasks = requests.filter { (item, folder) ->
                val p = item.path.ifBlank { item.id }
                val isExcluded = excludedTerms.any { term -> p.contains(term, ignoreCase = true) }
                if (isExcluded || (!forceReupload && backedUp.contains(p)) || existingInQueue.contains(p) || isUploading(p)) {
                    false
                } else if (!forceReupload && dedupEnabled && DeviceStorageManager.isDuplicateAlreadyBackedUp(context, p)) {
                    DeviceStorageManager.markFileBackedUp(context, p)
                    if (DeviceStorageManager.isDeleteAfterBackupFolderEnabled(context, folder, p)) {
                        val delOk = DeviceStorageManager.deleteLocalMediaFile(context, p)
                        if (!delOk && !DeviceStorageManager.hasAllFilesDeletePermission()) {
                            _needsAllFilesPermissionForDelete.value = true
                        }
                    }
                    skippedDupCount++
                    false
                } else {
                    true
                }
            }.map { (item, folder) ->
                TransferTask(
                    fileItem = item,
                    targetFolderName = folder,
                    totalBytes = item.sizeBytes,
                    state = TransferState.PENDING,
                    keepLocalCopy = forceReupload
                )
            }
            if (skippedDupCount > 0) {
                _backedUpSet.value = DeviceStorageManager.getBackedUpPaths(context)
            }
            if (newTasks.isEmpty()) return@launch

            val current = _taskQueue.value.toMutableList()
            current.addAll(newTasks)
            _taskQueue.value = current

            newTasks.forEach { pendingQueue.offer(it) }
            processNextInQueue(context)
        }
    }

    /**
     * Enqueue multiple files for backup in sequence with Pending state and live % updates
     */
    fun enqueueBatchUpload(context: Context, items: List<FileItem>, targetFolderName: String = "Documents") {
        enqueueBatchUploadRequests(context, items.map { it to targetFolderName })
    }

    /**
     * Re-uploads every file that is already marked as backed up, ignoring the backed-up dedup
     * check. Local files are never deleted by this pass. Returns how many files were queued.
     */
    suspend fun rebackupAllBackedUpFiles(context: Context): Int = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val known = _backedUpSet.value.ifEmpty { DeviceStorageManager.getBackedUpPaths(context) }
        val requests = known.asSequence()
            .filter { !it.startsWith("content://") }
            .distinct()
            .mapNotNull { path ->
                val file = File(path)
                if (!file.isFile) return@mapNotNull null
                val item = FileItem(
                    id = path,
                    name = file.name,
                    path = path,
                    sizeBytes = file.length(),
                    lastModified = file.lastModified(),
                    isDirectory = false,
                    type = UniversalBackupAuditor.detectType(file.name)
                )
                item to (file.parentFile?.name ?: "Documents")
            }
            .toList()
        if (requests.isNotEmpty()) enqueueBatchUploadRequests(context, requests, forceReupload = true)
        requests.size
    }

    private fun processNextInQueue(context: Context) {
        if (_isQueuePaused.value) return
        val workerLimit = getAdaptiveWorkerLimit(context)
        var launchedAny = false
        synchronized(queueLock) {
            while (activeUploadWorkers.get() < workerLimit) {
                val nextTask = pendingQueue.poll() ?: break
                activeUploadWorkers.incrementAndGet()
                launchedAny = true
                launchUploadWorker(context, nextTask)
            }
        }
        if (launchedAny) {
            TransferForegroundService.ensureRunning(context)
        }
    }

    fun prioritizeTask(filePath: String) {
        synchronized(queueLock) {
            val remaining = pendingQueue.toList()
            val target = remaining.firstOrNull { it.fileItem.path == filePath } ?: return
            pendingQueue.clear()
            pendingQueue.offer(target)
            remaining.filter { it.fileItem.path != filePath }.forEach { pendingQueue.offer(it) }

            val list = _taskQueue.value.toMutableList()
            val idx = list.indexOfFirst { it.fileItem.path == filePath }
            if (idx > 0) {
                val item = list.removeAt(idx)
                val firstPendingIdx = list.indexOfFirst { it.state == TransferState.PENDING }.coerceAtLeast(0)
                list.add(firstPendingIdx, item)
                _taskQueue.value = list
            }
        }
    }

    fun enqueueEncryptedUpload(
        context: Context,
        item: FileItem,
        passphrase: String,
        targetFolderName: String = "TeleDrive_E2E_Vault"
    ): Boolean {
        val srcFile = File(item.path)
        if (!srcFile.exists() || passphrase.isBlank()) return false
        val stagingDir = File(context.cacheDir, "e2e_staging").apply { mkdirs() }
        val encFile = File(stagingDir, "${srcFile.name}${com.teledrive.app.security.CloudCryptoManager.E2E_EXTENSION}")
        val ok = com.teledrive.app.security.CloudCryptoManager.encryptFileE2E(srcFile, encFile, passphrase)
        if (!ok) return false
        val encItem = item.copy(
            id = encFile.absolutePath,
            name = encFile.name,
            path = encFile.absolutePath,
            sizeBytes = encFile.length()
        )
        enqueueBatchUpload(context, listOf(encItem), targetFolderName)
        return true
    }

    private fun launchUploadWorker(context: Context, nextTask: TransferTask) {
        val path = nextTask.fileItem.path.ifBlank { nextTask.fileItem.id }
        var stagingEncryptedFile: File? = null
        val uploadPath = if (
            com.teledrive.app.security.CloudCryptoManager.isE2EEncryptionEnabled(context) &&
            com.teledrive.app.security.CloudCryptoManager.hasE2EPassphrase(context) &&
            !com.teledrive.app.security.CloudCryptoManager.isEncryptedE2EFile(path)
        ) {
            val src = File(path)
            if (src.exists()) {
                val stagingDir = File(context.cacheDir, "e2e_staging").apply { mkdirs() }
                val dest = File(stagingDir, "${src.name}${com.teledrive.app.security.CloudCryptoManager.E2E_EXTENSION}")
                val pass = com.teledrive.app.security.CloudCryptoManager.getDefaultE2EPassphrase(context)
                if (com.teledrive.app.security.CloudCryptoManager.encryptFileE2E(src, dest, pass)) {
                    stagingEncryptedFile = dest
                    dest.absolutePath
                } else path
            } else path
        } else path

        // Update task state to UPLOADING
        updateTaskInList(path) { it.copy(state = TransferState.UPLOADING, progress = 0.01f) }

        synchronized(stateLock) {
            val progressMap = _activeUploads.value.toMutableMap()
            progressMap[path] = 0.01f
            _activeUploads.value = progressMap
        }

        val telegramManager = TelegramManager.getInstance(context)
        val startTime = System.currentTimeMillis()

        // Watchdog: TDLib can silently drop a request callback (connection loss, flood wait,
        // crashed send). Without this the worker slot leaks and the whole queue freezes forever.
        val uploadFinished = java.util.concurrent.atomic.AtomicBoolean(false)
        val lastProgressAt = java.util.concurrent.atomic.AtomicLong(System.currentTimeMillis())
        fun completeOnce(success: Boolean, channelName: String) {
            if (!uploadFinished.compareAndSet(false, true)) return
            finishUpload(context, nextTask, path, success, channelName) {
                activeUploadWorkers.decrementAndGet()
                processNextInQueue(context)
            }
        }
        CoroutineScope(Dispatchers.IO).launch {
            while (!uploadFinished.get()) {
                delay(30_000)
                if (!uploadFinished.get() && System.currentTimeMillis() - lastProgressAt.get() > UPLOAD_STALL_TIMEOUT_MS) {
                    android.util.Log.w("TransferManager", "Upload stalled: ${nextTask.fileItem.name} - freeing worker slot")
                    completeOnce(false, "আপলোড স্টল হয়েছে (timeout)")
                }
            }
        }

        try {
        telegramManager.uploadFileToFolder(
            filePath = uploadPath,
            folderName = nextTask.targetFolderName,
            onProgress = { progress ->
                lastProgressAt.set(System.currentTimeMillis())
                val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.1)
                val currentBytes = (progress * nextTask.totalBytes).toLong()
                val speed = (currentBytes / elapsedSec).toLong()
                val formattedSpeed = formatSpeed(speed)
                val remainingBytes = (nextTask.totalBytes - currentBytes).coerceAtLeast(0L)
                val etaSec = if (speed > 0L) (remainingBytes / speed).coerceAtLeast(1L) else 0L
                val etaLabel = when {
                    etaSec <= 0L -> ""
                    etaSec < 60L -> " • ${etaSec}s বাকি"
                    else -> " • ${etaSec / 60}m ${etaSec % 60}s বাকি"
                }
                _liveSpeedEtaText.value = "$formattedSpeed$etaLabel"

                val safeProgress = progress.coerceIn(0.01f, 0.99f)
                synchronized(stateLock) {
                    val pMap = _activeUploads.value.toMutableMap()
                    pMap[path] = safeProgress
                    _activeUploads.value = pMap
                }

                updateTaskInList(path) {
                    it.copy(
                        progress = safeProgress,
                        bytesTransferred = currentBytes,
                        speedBps = speed,
                        formattedSpeed = formattedSpeed
                    )
                }
            },
            onComplete = { success, channelName ->
                stagingEncryptedFile?.delete()
                if (path.contains("${File.separator}e2e_staging${File.separator}")) {
                    File(path).delete()
                }
                completeOnce(success, channelName)
            }
        )
        } catch (e: Exception) {
            completeOnce(false, e.message ?: "upload error")
        }
    }

    private fun formatSpeed(bytesPerSec: Long): String {
        return if (bytesPerSec >= 1024L * 1024L) {
            "${String.format("%.1f", bytesPerSec / (1024.0 * 1024.0))} MB/s"
        } else {
            "${(bytesPerSec / 1024L).coerceAtLeast(1L)} KB/s"
        }
    }

    fun startUpload(
        context: Context,
        fileItem: FileItem,
        targetFolderName: String = "Documents",
        onCompleted: ((Boolean) -> Unit)? = null
    ) {
        val path = fileItem.path.ifBlank { fileItem.id }
        if (isUploading(path)) return

        val task = TransferTask(
            fileItem = fileItem,
            targetFolderName = targetFolderName,
            totalBytes = fileItem.sizeBytes,
            state = TransferState.PENDING
        )
        val current = _taskQueue.value.toMutableList()
        current.removeAll { it.fileItem.path == path }
        current.add(0, task)
        _taskQueue.value = current

        pendingQueue.offer(task)
        processNextInQueue(context)
    }

    private fun updateTaskInList(path: String, update: (TransferTask) -> TransferTask) {
        synchronized(stateLock) {
            val list = _taskQueue.value.toMutableList()
            val idx = list.indexOfFirst { it.fileItem.path == path || it.fileItem.id == path }
            if (idx != -1) {
                list[idx] = update(list[idx])
                _taskQueue.value = list
            }
        }
    }

    private fun finishUpload(
        context: Context,
        task: TransferTask,
        path: String,
        success: Boolean,
        channelName: String,
        onCompleted: ((Boolean) -> Unit)?
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            synchronized(stateLock) {
                val progressMap = _activeUploads.value.toMutableMap()
                progressMap.remove(path)
                _activeUploads.value = progressMap
                if (progressMap.isEmpty()) _liveSpeedEtaText.value = ""
            }

            if (success) {
                DeviceStorageManager.markFileBackedUp(context, path)
                DeviceStorageManager.setLastBackupTimestampMs(context)
                DeviceProfileManager.recordProfileBackup(context)
                val limitKbps = DeviceStorageManager.getUploadSpeedLimitKbps(context)
                if (limitKbps > 0 && task.totalBytes > 0) {
                    val targetMs = (task.totalBytes / (limitKbps * 1024.0) * 1000.0).toLong().coerceAtMost(4000L)
                    if (targetMs > 100L) {
                        try { Thread.sleep(targetMs) } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
                    }
                }
                DeviceProfileManager.recordDailyBackup(context, task.totalBytes)
                _backedUpSet.value = DeviceStorageManager.getBackedUpPaths(context)
                try {
                    val profileName = DeviceProfileManager.getProfileName(context)
                    CloudIndexDatabase.getInstance(context).upsertFile(
                        item = task.fileItem.copy(isCloud = true),
                        folderName = "$profileName/${task.targetFolderName}",
                        isBackedUp = true
                    )
                    CloudFolderManager.assignFileToSmartHierarchy(
                        context = context,
                        fileItem = task.fileItem.copy(isCloud = true),
                        sourceFolderHint = if (DeviceProfileManager.isStrictIsolationEnabled(context)) {
                            "$profileName • ${task.targetFolderName}"
                        } else {
                            task.targetFolderName
                        }
                    )
                } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
                triggerSuccessHaptic(context)
                if (DeviceStorageManager.isUploadChimeEnabled(context) && pendingQueue.isEmpty()) {
                    try {
                        val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 55)
                        tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 120)
                    } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
                }

                updateTaskInList(path) {
                    it.copy(state = TransferState.COMPLETED, progress = 1.0f)
                }

                val folderPolicy = DeviceProfileManager.getFolderPolicy(context, java.io.File(path).parent ?: "")
                val deleteForThisFolder = DeviceStorageManager.isDeleteAfterBackupFolderEnabled(context, task.targetFolderName, path)
                val shouldDelete = deleteForThisFolder ||
                    folderPolicy == DeviceProfileManager.FolderBackupPolicy.BACKUP_AND_FREE ||
                    (folderPolicy == DeviceProfileManager.FolderBackupPolicy.KEEP_BOTH &&
                        (DeviceProfileManager.isAutoOffloadEnabled(context) || DeviceStorageManager.isDeleteAfterBackupEnabled(context)))
                if (shouldDelete && !task.keepLocalCopy) {
                    val graceHours = DeviceProfileManager.getOffloadGraceHours(context)
                    val fileAgeMs = System.currentTimeMillis() - java.io.File(path).lastModified()
                    val graceOk = deleteForThisFolder || folderPolicy == DeviceProfileManager.FolderBackupPolicy.BACKUP_AND_FREE || graceHours == 0 || fileAgeMs >= graceHours * 3600_000L
                    if (graceOk) {
                        val deleted = DeviceProfileManager.verifyAndSafeOffload(context, path, task.totalBytes) ||
                            DeviceStorageManager.deleteLocalMediaFile(context, path)
                        if (deleted) {
                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                Toast.makeText(
                                    context,
                                    "☁️ $channelName-এ ব্যাকআপ ও ফোন থেকে মুছে ফেলা হয়েছে! 🗑️",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else if (!DeviceStorageManager.hasAllFilesDeletePermission()) {
                            _needsAllFilesPermissionForDelete.value = true
                        }
                    }
                }
            } else {
                val nextRetry = task.retryCount + 1
                if (nextRetry <= 3) {
                    val backoffMs = when (nextRetry) {
                        1 -> 3000L
                        2 -> 8000L
                        else -> 15000L
                    }
                    updateTaskInList(path) {
                        it.copy(state = TransferState.PENDING, retryCount = nextRetry, error = "পুনরায় চেষ্টা ($nextRetry/3)...")
                    }
                    CoroutineScope(Dispatchers.IO).launch {
                        delay(backoffMs)
                        pendingQueue.offer(task.copy(state = TransferState.PENDING, retryCount = nextRetry))
                        processNextInQueue(context)
                    }
                } else {
                    updateTaskInList(path) {
                        it.copy(state = TransferState.FAILED, error = "আপলোড ব্যর্থ হয়েছে (নেটওয়ার্ক এলে আবার চেষ্টা হবে)")
                    }
                }
            }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onCompleted?.invoke(success)
            }
        }
    }

    private fun getDownloadsOutputDir(context: Context, subFolder: String): File {
        val publicDownloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val dir = if (publicDownloads != null) {
            File(publicDownloads, subFolder)
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, subFolder)
        }
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun startDownload(
        context: Context,
        fileItem: FileItem,
        customDestDir: File? = null,
        onCompleted: ((Boolean) -> Unit)? = null
    ) {
        val key = fileItem.id.ifBlank { fileItem.name }
        synchronized(stateLock) {
            if (_activeDownloads.value.containsKey(key)) return
            val current = _activeDownloads.value.toMutableMap()
            current[key] = 0.05f
            _activeDownloads.value = current
        }

        TransferForegroundService.ensureRunning(context)
        val destDir = customDestDir?.apply { mkdirs() } ?: getDownloadsOutputDir(context, "TeleDrive_Downloads")
        val telegramManager = TelegramManager.getInstance(context)

        telegramManager.downloadCloudFile(
            fileName = fileItem.name,
            fallbackLocalPath = fileItem.path,
            destDir = destDir,
            onProgress = { p ->
                synchronized(stateLock) {
                    val progressMap = _activeDownloads.value.toMutableMap()
                    progressMap[key] = p.coerceIn(0.01f, 0.99f)
                    _activeDownloads.value = progressMap
                }
            },
            onComplete = { success, outFile, err ->
                CoroutineScope(Dispatchers.Main).launch {
                    synchronized(stateLock) {
                        val progressMap = _activeDownloads.value.toMutableMap()
                        progressMap.remove(key)
                        _activeDownloads.value = progressMap
                    }
                    if (success && outFile != null) {
                        triggerSuccessHaptic(context)
                if (DeviceStorageManager.isUploadChimeEnabled(context) && pendingQueue.isEmpty()) {
                    try {
                        val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 55)
                        tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 120)
                    } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
                }
                        // #7 Auto-Merge if downloaded part is from a split >1.9GB file (.tdpart001 / .part001)
                        val basePartMatch = Regex("^(.+)\\.(?:tdpart|part)(\\d+)$").find(outFile.name)
                        if (basePartMatch != null) {
                            val baseName = basePartMatch.groupValues[1]
                            val matchingParts = outFile.parentFile
                                ?.listFiles { f -> f.isFile && f.name.startsWith("$baseName.") && (f.name.contains(".tdpart") || f.name.contains(".part")) }
                                ?.sortedBy { it.name }
                                ?: emptyList()
                            if (matchingParts.size >= 2) {
                                val mergedOut = File(outFile.parentFile, baseName)
                                ChunkedFileManager.mergeChunks(matchingParts, mergedOut)
                            }
                        }
                        if (
                            com.teledrive.app.security.CloudCryptoManager.isEncryptedE2EFile(outFile.name) &&
                            com.teledrive.app.security.CloudCryptoManager.hasE2EPassphrase(context)
                        ) {
                            val decFile = File(outFile.parentFile, com.teledrive.app.security.CloudCryptoManager.originalNameFromE2E(outFile.name))
                            val pass = com.teledrive.app.security.CloudCryptoManager.getDefaultE2EPassphrase(context)
                            if (com.teledrive.app.security.CloudCryptoManager.decryptFileE2E(outFile, decFile, pass)) {
                                Toast.makeText(
                                    context,
                                    "Decrypted '${decFile.name}' → Downloads/TeleDrive_Downloads 🔓",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Downloaded '${outFile.name}' (Encrypted 🔒)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            Toast.makeText(
                                context,
                                "Downloaded '${outFile.name}' → Downloads/TeleDrive_Downloads ⬇️",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        Toast.makeText(
                            context,
                            err ?: "ডাউনলোড ব্যর্থ হয়েছে: ${fileItem.name}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    onCompleted?.invoke(success)
                }
            }
        )
    }

    fun resetBundleState() {
        if (!_bundleDownloadState.value.isRunning) {
            _bundleDownloadState.value = BundleDownloadState()
        }
    }

    fun cancelBundleDownload() {
        bundleCancelled.set(true)
        bundleJob?.cancel()
        _bundleDownloadState.value = _bundleDownloadState.value.copy(
            isRunning = false,
            statusMessage = "বান্ডিল ডাউনলোড বাতিল করা হয়েছে",
            error = "বাতিল করা হয়েছে"
        )
    }

    /**
     * Download multiple backed-up cloud files in parallel (4 concurrent TDLib streams)
     * and pack them into a single 10GB / 20GB / 50GB+ ZIP archive (or split 3.9GB parts)
     * inside Downloads/TeleDrive_Backups/.
     */
    fun startBundleDownload(
        context: Context,
        files: List<FileItem>,
        bundleName: String = "TeleDrive_Backup_${System.currentTimeMillis() / 1000}",
        maxPartSizeBytes: Long = 0L, // 0L = single large bundle (10GB/20GB/50GB+)
        skipAlreadyBundled: Boolean = false,
        maxBatchBytes: Long = 0L // 0L = all selected files; >0L = cap this batch (e.g. 20GB)
    ) {
        val batchFiles = selectFilesForBatch(context, files, skipAlreadyBundled, maxBatchBytes)
        if (_bundleDownloadState.value.isRunning) return
        if (batchFiles.isEmpty()) {
            _bundleDownloadState.value = BundleDownloadState(
                isRunning = false,
                bundleName = bundleName,
                error = "সব ফাইল আগেই বান্ডিল ডাউনলোড করা হয়ে গেছে! (নতুন করে নিতে Reset History চাপুন)"
            )
            return
        }

        bundleCancelled.set(false)
        val totalBytes = batchFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) }.coerceAtLeast(1L)
        val availableBytes = DeviceStorageManager.getAvailableStorageBytes()
        if (availableBytes in 1 until totalBytes) {
            val needGb = String.format("%.1f", totalBytes / (1024.0 * 1024.0 * 1024.0))
            val freeGb = String.format("%.1f", availableBytes / (1024.0 * 1024.0 * 1024.0))
            _bundleDownloadState.value = BundleDownloadState(
                isRunning = false,
                bundleName = bundleName,
                totalFiles = batchFiles.size,
                totalBytes = totalBytes,
                error = "ফোনে পর্যাপ্ত খালি জায়গা নেই! প্রয়োজন: $needGb GB, খালি আছে: $freeGb GB"
            )
            return
        }

        _bundleDownloadState.value = BundleDownloadState(
            isRunning = true,
            bundleName = bundleName,
            totalFiles = batchFiles.size,
            totalBytes = totalBytes,
            statusMessage = "টেলিগ্রাম ক্লাউড থেকে প্যারালাল ডাউনলোড শুরু হচ্ছে..."
        )

        TransferForegroundService.ensureRunning(context)
        bundleJob = CoroutineScope(Dispatchers.IO).launch {
            val stagingDir = File(context.cacheDir, "bundle_staging_${System.currentTimeMillis()}").apply { mkdirs() }
            val outDir = getDownloadsOutputDir(context, "TeleDrive_Backups")
            val telegramManager = TelegramManager.getInstance(context)
            val semaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)

            val completedCount = AtomicInteger(0)
            val downloadedBytesTotal = AtomicLong(0L)
            val startTime = System.currentTimeMillis()
            val partPaths = mutableListOf<String>()
            val usedEntryNames = mutableSetOf<String>()

            var partIndex = 1
            var currentPartBytes = 0L
            fun openPartStream(idx: Int): Pair<File, ZipOutputStream> {
                val fileName = if (maxPartSizeBytes > 0L) "${bundleName}_part$idx.zip" else "$bundleName.zip"
                val outFile = File(outDir, fileName)
                if (outFile.exists()) outFile.delete()
                partPaths.add(outFile.absolutePath)
                return outFile to ZipOutputStream(BufferedOutputStream(FileOutputStream(outFile), 262144))
            }

            var (currentOutFile, currentZos) = openPartStream(partIndex)
            val zipLock = Any()

            try {
                // Process in chunks of 12 files so staging cache stays small even for 20GB-50GB bundles
                batchFiles.chunked(12).forEach { chunk ->
                    if (bundleCancelled.get()) return@forEach

                    val deferredFiles = chunk.mapIndexed { idx, item ->
                        async {
                            semaphore.withPermit {
                                if (bundleCancelled.get()) return@withPermit null
                                val itemStaging = File(stagingDir, "item_${System.nanoTime()}_$idx").apply { mkdirs() }
                                val downloaded: File? = suspendCancellableCoroutine { cont ->
                                    telegramManager.downloadCloudFile(
                                        fileName = item.name,
                                        fallbackLocalPath = item.path,
                                        destDir = itemStaging,
                                        onProgress = { },
                                        onComplete = { ok, file, _ ->
                                            if (cont.isActive) cont.resume(if (ok) file else null)
                                        }
                                    )
                                }
                                Triple(item, downloaded, itemStaging)
                            }
                        }
                    }

                    val results = deferredFiles.awaitAll()
                    for (triple in results) {
                        if (bundleCancelled.get()) break
                        val sourceItem = triple?.first
                        val downloadedFile = triple?.second
                        val itemStagingDir = triple?.third
                        if (sourceItem != null && downloadedFile != null && downloadedFile.exists()) {
                            synchronized(zipLock) {
                                val fileLen = downloadedFile.length()
                                if (maxPartSizeBytes > 0L && currentPartBytes > 0L && (currentPartBytes + fileLen) > maxPartSizeBytes) {
                                    currentZos.close()
                                    partIndex++
                                    currentPartBytes = 0L
                                    usedEntryNames.clear()
                                    val next = openPartStream(partIndex)
                                    currentOutFile = next.first
                                    currentZos = next.second
                                }

                                DeviceStorageManager.appendFileToZipStream(
                                    zos = currentZos,
                                    file = downloadedFile,
                                    usedNames = usedEntryNames,
                                    useZeroCompressionForMedia = true
                                ) { written ->
                                    val doneBytes = downloadedBytesTotal.addAndGet(written)
                                    val elapsedSec = ((System.currentTimeMillis() - startTime) / 1000.0).coerceAtLeast(0.2)
                                    val bps = (doneBytes / elapsedSec).toLong()
                                    val prog = (doneBytes.toFloat() / totalBytes.toFloat()).coerceIn(0.01f, 0.99f)
                                    _bundleDownloadState.value = _bundleDownloadState.value.copy(
                                        processedBytes = doneBytes,
                                        progress = prog,
                                        speedText = formatSpeed(bps),
                                        statusMessage = "বান্ডিল প্যাকিং চলছে: ${downloadedFile.name}"
                                    )
                                }
                                currentPartBytes += fileLen
                                markFileBundled(context, sourceItem)
                            }
                        }
                        itemStagingDir?.deleteRecursively()
                        val doneCount = completedCount.incrementAndGet()
                        _bundleDownloadState.value = _bundleDownloadState.value.copy(
                            completedFiles = doneCount
                        )
                    }
                }

                currentZos.close()
                stagingDir.deleteRecursively()

                if (!bundleCancelled.get()) {
                    _bundleDownloadState.value = _bundleDownloadState.value.copy(
                        isRunning = false,
                        isCompleted = true,
                        progress = 1.0f,
                        outputPath = currentOutFile.absolutePath,
                        partPaths = partPaths.toList(),
                        statusMessage = "সম্পন্ন! সেভ হয়েছে: Downloads/TeleDrive_Backups/${currentOutFile.name}"
                    )
                    CoroutineScope(Dispatchers.Main).launch {
                        triggerSuccessHaptic(context)
                if (DeviceStorageManager.isUploadChimeEnabled(context) && pendingQueue.isEmpty()) {
                    try {
                        val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 55)
                        tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 120)
                    } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
                }
                        Toast.makeText(
                            context,
                            "📦 বান্ডিল ডাউনলোড সম্পন্ন! Downloads/TeleDrive_Backups/",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } catch (e: Exception) {
                try { currentZos.close() } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
                stagingDir.deleteRecursively()
                _bundleDownloadState.value = _bundleDownloadState.value.copy(
                    isRunning = false,
                    error = "বান্ডিল তৈরিতে ত্রুটি: ${e.message ?: "Unknown error"}"
                )
            }
        }
    }

    fun canPerformBackup(context: Context): Boolean {
        if (DeviceStorageManager.isWifiOnlyBackup(context)) {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork
            val capabilities = cm?.getNetworkCapabilities(network)
            val isWifi = capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
            if (!isWifi) return false
        }

        val allowedSsid = DeviceStorageManager.getAllowedWifiSsid(context)
        if (allowedSsid.isNotBlank()) {
            try {
                val wifiMgr = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
                @Suppress("DEPRECATION")
                val rawSsid = wifiMgr?.connectionInfo?.ssid ?: ""
                val currentSsid = rawSsid.trim().removeSurrounding("\"")
                val allowedList = allowedSsid.split(",").map { it.trim() }.filter { it.isNotBlank() }
                if (allowedList.isNotEmpty() && (currentSsid.isBlank() || currentSsid == "<unknown ssid>" || allowedList.none { it.equals(currentSsid, ignoreCase = true) })) {
                    return false
                }
            } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }
        }

        if (DeviceStorageManager.isChargingOnlyBackup(context)) {
            val batteryStatus: android.content.Intent? = context.registerReceiver(
                null,
                IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)
            )
            val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            if (!isCharging) return false
        }

        // #9 Battery Saver Backup Pause (< 15% and not charging)
        try {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100
            val isChargingNow = bm?.isCharging == true
            if (level in 1..14 && !isChargingNow) return false
        } catch (e: Exception) { Log.w("TransferManager", "Ignored exception: ${e.message}", e) }

        // #10 Scheduled Daily Backup Window (1=Night 0..6, 2=Morning 6..12)
        val winPreset = DeviceStorageManager.getBackupWindowPreset(context)
        if (winPreset == 1 || winPreset == 2) {
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            if (winPreset == 1 && hour !in 0..5) return false
            if (winPreset == 2 && hour !in 6..11) return false
        }

        return true
    }

    fun backupAllPendingFiles(context: Context): Int {
        var queuedCount = 0
        try {
            val timelinePhotos = DeviceStorageManager.getTimelinePhotos(context)
            val allPhotos = timelinePhotos.values.flatten()
            val backedUp = DeviceStorageManager.getBackedUpPaths(context)
            val existingInQueue = _taskQueue.value.map { it.fileItem.path.ifBlank { it.fileItem.id } }.toSet()

            val unbackedPhotos = allPhotos.filter {
                !backedUp.contains(it.path) && !backedUp.contains(it.uriString) && !existingInQueue.contains(it.path)
            }

            val itemsToQueue = unbackedPhotos.map { photo ->
                val f = File(photo.path)
                val targetFolder = when {
                    photo.albumName.contains("Screenshot", ignoreCase = true) -> "Screenshots"
                    photo.isVideo -> "Videos"
                    photo.albumName.isNotBlank() -> photo.albumName
                    else -> "Camera"
                }
                FileItem(
                    id = photo.id,
                    name = photo.name,
                    path = photo.path,
                    sizeBytes = if (photo.sizeBytes > 0L) photo.sizeBytes else f.length(),
                    lastModified = photo.dateTakenMs,
                    isDirectory = false,
                    type = if (photo.isVideo) FileType.VIDEO else FileType.IMAGE
                ) to targetFolder
            }

            if (itemsToQueue.isNotEmpty()) {
                enqueueBatchUploadRequests(context, itemsToQueue)
                queuedCount = itemsToQueue.size
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return queuedCount
    }
}
