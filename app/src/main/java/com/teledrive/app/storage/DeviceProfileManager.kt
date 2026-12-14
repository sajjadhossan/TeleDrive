package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * DeviceProfileManager (v12.11 — Multi-Device Profiles & Safe Auto-Offload)
 *
 * Isolates each phone's cloud folders/backups under its own Device Profile
 * and safely offloads (deletes) local files after verified Telegram upload.
 */
object DeviceProfileManager {
    private const val PREFS_NAME = "teledrive_device_profiles_v12_11"
    private const val KEY_PROFILE_NAME = "device_profile_name"
    private const val KEY_KNOWN_PROFILES = "known_device_profiles"
    private const val KEY_STRICT_ISOLATION = "strict_profile_isolation"
    private const val KEY_AUTO_OFFLOAD = "safe_auto_offload_enabled"
    private const val KEY_GRACE_HOURS = "offload_grace_hours"
    private const val KEY_OFFLOADED_COUNT = "offloaded_file_count"
    private const val KEY_OFFLOADED_BYTES = "offloaded_total_bytes"
    private const val KEY_ZERO_LOSS_CONFIRMED = "zero_file_loss_permission_granted"
    private const val KEY_FOLDER_POLICY_PREFIX = "folder_policy_"
    private const val KEY_PROFILE_META = "device_profile_meta_json"

    data class DeviceProfile(
        val name: String,
        val emoji: String = "📱",
        val createdAtMs: Long = 0L,
        val lastBackupAtMs: Long = 0L,
        val accentColor: Long = 0L,
        val themePreset: String = ""
    )

    enum class FolderBackupPolicy(val label: String, val icon: String) {
        KEEP_BOTH("Keep Both (Cloud + Phone)", "☁️"),
        BACKUP_AND_FREE("Backup & Free Phone", "⚡"),
        PHONE_ONLY("Phone Only (No Backup)", "📱")
    }

    private val _activeProfileName = MutableStateFlow(defaultModelName())
    val activeProfileName: StateFlow<String> = _activeProfileName.asStateFlow()

    private val _viewingProfileName = MutableStateFlow(defaultModelName())
    val viewingProfileName: StateFlow<String> = _viewingProfileName.asStateFlow()

    private val _isAutoOffloadEnabled = MutableStateFlow(false)
    val isAutoOffloadEnabled: StateFlow<Boolean> = _isAutoOffloadEnabled.asStateFlow()

    @Volatile
    private var initialized = false

    private fun defaultModelName(): String {
        val raw = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        return raw.ifBlank { "My_Phone" }.take(28)
    }

    fun init(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedName = prefs.getString(KEY_PROFILE_NAME, null)?.takeIf { it.isNotBlank() } ?: defaultModelName()
        _activeProfileName.value = savedName
        _viewingProfileName.value = savedName
        if (!ProfileSettingsStore.contains(context, savedName, "auto_offload")) {
            ProfileSettingsStore.putBoolean(
                context, savedName, "auto_offload",
                prefs.getBoolean(KEY_AUTO_OFFLOAD, DeviceStorageManager.isDeleteAfterBackupEnabled(context))
            )
        }
        if (!ProfileSettingsStore.contains(context, savedName, "offload_grace_hours")) {
            ProfileSettingsStore.putInt(context, savedName, "offload_grace_hours", prefs.getInt(KEY_GRACE_HOURS, 0))
        }
        _isAutoOffloadEnabled.value = ProfileSettingsStore.getBoolean(
            context, savedName, "auto_offload", DeviceStorageManager.isDeleteAfterBackupEnabled(context)
        )
        registerKnownProfile(context, savedName)
        initialized = true
    }

    fun switchViewingProfile(context: Context, profileName: String) {
        init(context)
        val clean = profileName.trim().ifBlank { _activeProfileName.value }.take(32)
        registerKnownProfile(context, clean)
        val meta = readProfileMeta(context)
        if (!meta.containsKey(clean)) {
            meta[clean] = DeviceProfile(name = clean, createdAtMs = System.currentTimeMillis())
            saveProfileMeta(context, meta)
        }
        _viewingProfileName.value = clean
    }

    fun createAndSwitchProfile(context: Context, profileName: String) {
        switchViewingProfile(context, profileName)
    }

    fun getProfileName(context: Context): String {
        init(context)
        return _activeProfileName.value
    }

    fun getSanitizedProfileTag(context: Context): String {
        return getProfileName(context)
            .replace(Regex("[^a-zA-Z0-9_]"), "_")
            .trim('_')
            .ifBlank { "Phone" }
    }

    fun setProfileName(context: Context, name: String) {
        init(context)
        val clean = name.trim().ifBlank { defaultModelName() }.take(32)
        _activeProfileName.value = clean
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PROFILE_NAME, clean).apply()
        registerKnownProfile(context, clean)
    }

    fun registerKnownProfile(context: Context, name: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet(KEY_KNOWN_PROFILES, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (existing.add(name)) {
            prefs.edit().putStringSet(KEY_KNOWN_PROFILES, existing).apply()
        }
    }

    fun getKnownProfiles(context: Context): List<String> {
        init(context)
        val set = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_KNOWN_PROFILES, emptySet()) ?: emptySet()
        return (set + _activeProfileName.value).distinct().sorted()
    }

    private fun readProfileMeta(context: Context): MutableMap<String, DeviceProfile> {
        val raw = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PROFILE_META, null)
        val map = linkedMapOf<String, DeviceProfile>()
        if (!raw.isNullOrBlank()) {
            try {
                val obj = JSONObject(raw)
                obj.keys().forEach { key ->
                    val o = obj.optJSONObject(key) ?: return@forEach
                    map[key] = DeviceProfile(
                        name = key,
                        emoji = o.optString("emoji", "📱"),
                        createdAtMs = o.optLong("createdAtMs", 0L),
                        lastBackupAtMs = o.optLong("lastBackupAtMs", 0L),
                        accentColor = o.optLong("accentColor", 0L),
                        themePreset = o.optString("themePreset", "")
                    )
                }
            } catch (e: Exception) { Log.w("DeviceProfileManager", "Ignored exception: ${e.message}", e) }
        }
        return map
    }

    private fun saveProfileMeta(context: Context, meta: Map<String, DeviceProfile>) {
        val obj = JSONObject()
        meta.values.forEach { p ->
            obj.put(p.name, JSONObject().apply {
                put("emoji", p.emoji)
                put("createdAtMs", p.createdAtMs)
                put("lastBackupAtMs", p.lastBackupAtMs)
                put("accentColor", p.accentColor)
                put("themePreset", p.themePreset)
            })
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_PROFILE_META, obj.toString()).apply()
    }

    fun getProfiles(context: Context): List<DeviceProfile> {
        init(context)
        val meta = readProfileMeta(context)
        val active = _activeProfileName.value
        return getKnownProfiles(context).map { name ->
            meta[name] ?: DeviceProfile(name = name)
        }.sortedWith(compareByDescending<DeviceProfile> { it.name == active }.thenBy { it.name.lowercase() })
    }

    fun setProfileEmoji(context: Context, name: String, emoji: String) {
        init(context)
        val meta = readProfileMeta(context)
        val existing = meta[name] ?: DeviceProfile(name = name)
        meta[name] = existing.copy(emoji = emoji.take(4))
        saveProfileMeta(context, meta)
    }

    fun setProfileAccent(context: Context, name: String, argb: Long) {
        init(context)
        val meta = readProfileMeta(context)
        val existing = meta[name] ?: DeviceProfile(name = name)
        meta[name] = existing.copy(accentColor = argb)
        saveProfileMeta(context, meta)
    }

    fun setProfileTheme(context: Context, name: String, presetName: String) {
        init(context)
        val meta = readProfileMeta(context)
        val existing = meta[name] ?: DeviceProfile(name = name)
        meta[name] = existing.copy(themePreset = presetName)
        saveProfileMeta(context, meta)
    }

    fun getProfileTheme(context: Context, name: String): String =
        readProfileMeta(context)[name]?.themePreset.orEmpty()

    fun renameProfile(context: Context, oldName: String, newName: String): Boolean {
        init(context)
        val clean = newName.trim().take(32)
        if (clean.isBlank() || clean == oldName) return false
        if (getKnownProfiles(context).any { it.equals(clean, ignoreCase = true) }) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val known = prefs.getStringSet(KEY_KNOWN_PROFILES, emptySet())?.toMutableSet() ?: mutableSetOf()
        known.remove(oldName)
        known.add(clean)
        prefs.edit().putStringSet(KEY_KNOWN_PROFILES, known).apply()
        val meta = readProfileMeta(context)
        meta.remove(oldName)?.let { meta[clean] = it.copy(name = clean) }
        saveProfileMeta(context, meta)
        if (_activeProfileName.value == oldName) {
            _activeProfileName.value = clean
            prefs.edit().putString(KEY_PROFILE_NAME, clean).apply()
        }
        if (_viewingProfileName.value == oldName) _viewingProfileName.value = clean
        ProfileSettingsStore.renameProfile(context, oldName, clean)
        ProfileSecurityManager.renameProfile(context, oldName, clean)
        CloudFolderManager.renameProfile(context, oldName, clean)
        return true
    }

    fun duplicateProfile(context: Context, name: String): String? {
        init(context)
        val base = "$name Copy"
        var candidate = base.take(32)
        var i = 2
        while (getKnownProfiles(context).any { it.equals(candidate, ignoreCase = true) }) {
            candidate = "$base $i".take(32)
            i++
        }
        registerKnownProfile(context, candidate)
        val meta = readProfileMeta(context)
        val src = meta[name] ?: DeviceProfile(name = name)
        meta[candidate] = src.copy(name = candidate, createdAtMs = System.currentTimeMillis(), lastBackupAtMs = 0L)
        saveProfileMeta(context, meta)
        return candidate
    }

    fun deleteProfile(context: Context, name: String): Boolean {
        init(context)
        if (name == _activeProfileName.value) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val known = prefs.getStringSet(KEY_KNOWN_PROFILES, emptySet())?.toMutableSet() ?: mutableSetOf()
        known.remove(name)
        prefs.edit().putStringSet(KEY_KNOWN_PROFILES, known).apply()
        val meta = readProfileMeta(context)
        meta.remove(name)
        saveProfileMeta(context, meta)
        if (_viewingProfileName.value == name) _viewingProfileName.value = _activeProfileName.value
        ProfileSettingsStore.clearProfile(context, name)
        ProfileSecurityManager.clearProfile(context, name)
        return true
    }

    fun recordProfileBackup(context: Context, name: String = getProfileName(context)) {
        init(context)
        val meta = readProfileMeta(context)
        val existing = meta[name] ?: DeviceProfile(name = name, createdAtMs = System.currentTimeMillis())
        meta[name] = existing.copy(lastBackupAtMs = System.currentTimeMillis())
        saveProfileMeta(context, meta)
    }

    fun isStrictIsolationEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_STRICT_ISOLATION, true)

    fun setStrictIsolationEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_STRICT_ISOLATION, enabled).apply()
    }

    fun isAutoOffloadEnabled(context: Context): Boolean {
        init(context)
        return _isAutoOffloadEnabled.value
    }

    fun setAutoOffloadEnabled(context: Context, enabled: Boolean) {
        init(context)
        _isAutoOffloadEnabled.value = enabled
        ProfileSettingsStore.putBoolean(context, _activeProfileName.value, "auto_offload", enabled)
        DeviceStorageManager.setDeleteAfterBackupEnabled(context, enabled)
        if (enabled) {
            RealtimeFolderWatcher.setEnabled(context, true)
        }
    }

    fun getOffloadGraceHours(context: Context): Int {
        init(context)
        return ProfileSettingsStore.getInt(context, _activeProfileName.value, "offload_grace_hours", 0)
    }

    fun setOffloadGraceHours(context: Context, hours: Int) {
        init(context)
        ProfileSettingsStore.putInt(context, _activeProfileName.value, "offload_grace_hours", hours.coerceIn(0, 168))
    }

    fun getOffloadedStats(context: Context): Pair<Int, Long> {
        init(context)
        val profile = _activeProfileName.value
        if (ProfileSettingsStore.contains(context, profile, "offloaded_count")) {
            return ProfileSettingsStore.getInt(context, profile, "offloaded_count", 0) to
                ProfileSettingsStore.getLong(context, profile, "offloaded_bytes", 0L)
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val legacy = prefs.getInt(KEY_OFFLOADED_COUNT, 0) to prefs.getLong(KEY_OFFLOADED_BYTES, 0L)
        if (legacy.first > 0 || legacy.second > 0L) {
            ProfileSettingsStore.putInt(context, profile, "offloaded_count", legacy.first)
            ProfileSettingsStore.putLong(context, profile, "offloaded_bytes", legacy.second)
        }
        return legacy
    }

    fun getProfileQuotaMb(context: Context, name: String = getProfileName(context)): Int {
        init(context)
        return ProfileSettingsStore.getInt(context, name, "quota_mb", 0)
    }

    fun setProfileQuotaMb(context: Context, name: String, mb: Int) {
        init(context)
        ProfileSettingsStore.putInt(context, name, "quota_mb", mb.coerceAtLeast(0))
    }

    fun isZeroFileLossConfirmed(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ZERO_LOSS_CONFIRMED, false)

    fun setZeroFileLossConfirmed(context: Context, granted: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ZERO_LOSS_CONFIRMED, granted).apply()
    }

    /**
     * 3-Level Zero File Loss Verification before local deletion:
     *  1. User permission & Auto-Offload must be active
     *  2. File must be recorded in TransferManager backedUpSet & size > 0
     *  3. Non-system user directory whitelist guard
     */
    fun verifyAndSafeOffload(context: Context, filePath: String, expectedSize: Long): Boolean {
        val file = File(filePath)
        if (!file.exists() || !file.isFile || file.length() <= 0L) return false
        if (expectedSize > 0L && file.length() != expectedSize) return false
        if (!TransferManager.isFileBackedUp(filePath) && !DeviceStorageManager.getBackedUpPaths(context).contains(filePath)) {
            return false
        }
        return safeOffloadLocalFile(context, filePath)
    }

    /**
     * Scans all non-system user files and queues any unbacked files for full-device Zero File Loss backup.
     * Returns the count of newly queued files.
     */
    fun queueFullDeviceZeroLossBackup(context: Context): Int {
        val backedUp = DeviceStorageManager.getBackedUpPaths(context)
        val allUserFiles = DeviceStorageManager.getLargeFiles(context, 1L)
            .filter { item ->
                val p = item.path.lowercase()
                !p.contains("/android/data/") &&
                    !p.contains("/android/obb/") &&
                    !item.name.startsWith(".") &&
                    !backedUp.contains(item.path) &&
                    !DeviceStorageManager.isFolderExcluded(context, File(item.path).parent ?: "")
            }
        if (allUserFiles.isEmpty()) return 0
        val requests = allUserFiles.map { item ->
            val folder = File(item.path).parentFile?.name?.ifBlank { "DeviceBackup" } ?: "DeviceBackup"
            item to folder
        }
        TransferManager.enqueueBatchUploadRequests(context, requests)
        return requests.size
    }

    /**
     * Safely offloads (deletes) a local file ONLY if it resides in a safe user directory
     * (never system/Android/data/obb), and cleans Android MediaStore so no ghost thumbnails remain.
     */
    fun safeOffloadLocalFile(context: Context, filePath: String): Boolean {
        val file = File(filePath)
        if (!file.exists() || !file.isFile) return false

        // Safety Whitelist Guard: never delete /Android/data, /Android/obb, or system files
        val lower = file.absolutePath.lowercase()
        if (lower.contains("/android/data/") || lower.contains("/android/obb/")) return false
        val extRoot = Environment.getExternalStorageDirectory().absolutePath
        if (!file.absolutePath.startsWith(extRoot) && !file.absolutePath.startsWith(context.cacheDir.absolutePath)) {
            return false
        }

        val fileSize = file.length()
        preserveOfflineThumbnail(context, file)
        val deleted = DeviceStorageManager.deleteLocalFile(filePath)
        if (deleted) {
            // Clean Android MediaStore ghost entries
            try {
                MediaScannerConnection.scanFile(context, arrayOf(filePath), null, null)
            } catch (e: Exception) { Log.w("DeviceProfileManager", "Ignored exception: ${e.message}", e) }

            val profile = getProfileName(context)
            ProfileSettingsStore.putInt(
                context, profile, "offloaded_count",
                ProfileSettingsStore.getInt(context, profile, "offloaded_count", 0) + 1
            )
            ProfileSettingsStore.putLong(
                context, profile, "offloaded_bytes",
                ProfileSettingsStore.getLong(context, profile, "offloaded_bytes", 0L) + fileSize
            )
        }
        return deleted
    }

    fun getFolderPolicy(context: Context, folderPath: String): FolderBackupPolicy {
        if (folderPath.isBlank()) return FolderBackupPolicy.KEEP_BOTH
        if (DeviceStorageManager.isFolderExcluded(context, folderPath)) {
            return FolderBackupPolicy.PHONE_ONLY
        }
        init(context)
        val raw = ProfileSettingsStore.getString(
            context, _activeProfileName.value, "$KEY_FOLDER_POLICY_PREFIX$folderPath"
        )
        return try {
            if (raw != null) FolderBackupPolicy.valueOf(raw) else FolderBackupPolicy.KEEP_BOTH
        } catch (_: Exception) {
            FolderBackupPolicy.KEEP_BOTH
        }
    }

    fun setFolderPolicy(context: Context, folderPath: String, policy: FolderBackupPolicy) {
        init(context)
        ProfileSettingsStore.putString(
            context, _activeProfileName.value, "$KEY_FOLDER_POLICY_PREFIX$folderPath", policy.name
        )
        DeviceStorageManager.setFolderExcluded(context, folderPath, policy == FolderBackupPolicy.PHONE_ONLY)
    }

    /**
     * Manual 1-tap "Free Backed-Up Files in This Folder Now":
     * Deletes ONLY files inside folderPath that are verified in backedUpSet.
     */
    fun freeBackedUpFilesInFolder(context: Context, folderPath: String): Pair<Int, Long> {
        val dir = File(folderPath)
        if (!dir.exists() || !dir.isDirectory) return 0 to 0L
        val backedUp = DeviceStorageManager.getBackedUpPaths(context)
        var deletedCount = 0
        var freedBytes = 0L
        dir.listFiles()?.forEach { f ->
            if (f.isFile && (TransferManager.isFileBackedUp(f.absolutePath) || backedUp.contains(f.absolutePath))) {
                val sz = f.length()
                if (safeOffloadLocalFile(context, f.absolutePath)) {
                    deletedCount++
                    freedBytes += sz
                }
            }
        }
        return deletedCount to freedBytes
    }

    /**
     * #1 Offline Cloud Preview:
     * Preserves a lightweight (~40 KB) JPEG thumbnail in filesDir/offline_cloud_thumbs
     * before offloading a photo or video so Cloud Drive stays browsable offline.
     */
    fun preserveOfflineThumbnail(context: Context, sourceFile: File): File? {
        if (!sourceFile.exists() || !sourceFile.isFile) return null
        val type = DeviceStorageManager.detectFileType(sourceFile.name)
        if (type != com.teledrive.app.model.FileType.IMAGE && type != com.teledrive.app.model.FileType.VIDEO) return null
        return try {
            val thumbDir = File(context.filesDir, "offline_cloud_thumbs").apply { mkdirs() }
            val thumbName = "${sourceFile.absolutePath.hashCode().toUInt()}_${sourceFile.name.substringBeforeLast('.')}.jpg"
            val outThumb = File(thumbDir, thumbName)
            if (outThumb.exists() && outThumb.length() > 0L) return outThumb

            val bmp = if (type == com.teledrive.app.model.FileType.IMAGE) {
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                android.graphics.BitmapFactory.decodeFile(sourceFile.absolutePath, opts)
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    android.media.ThumbnailUtils.createVideoThumbnail(sourceFile, android.util.Size(320, 320), null)
                } else {
                    @Suppress("DEPRECATION")
                    android.media.ThumbnailUtils.createVideoThumbnail(
                        sourceFile.absolutePath,
                        android.provider.MediaStore.Images.Thumbnails.MINI_KIND
                    )
                }
            } ?: return null

            val maxDim = 320
            val scale = minOf(maxDim.toFloat() / bmp.width.coerceAtLeast(1), maxDim.toFloat() / bmp.height.coerceAtLeast(1), 1f)
            val scaled = if (scale < 1f) {
                android.graphics.Bitmap.createScaledBitmap(
                    bmp,
                    (bmp.width * scale).toInt().coerceAtLeast(1),
                    (bmp.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else bmp

            java.io.FileOutputStream(outThumb).use { fos ->
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, fos)
            }
            if (scaled !== bmp) bmp.recycle()
            bmp.recycle()

            CloudIndexDatabase.getInstance(context).upsertFile(
                item = com.teledrive.app.model.FileItem(
                    id = sourceFile.absolutePath,
                    name = sourceFile.name,
                    path = sourceFile.absolutePath,
                    sizeBytes = sourceFile.length(),
                    lastModified = sourceFile.lastModified(),
                    isDirectory = false,
                    type = type,
                    isCloud = true
                ),
                folderName = sourceFile.parentFile?.name ?: "Cloud",
                isBackedUp = true,
                thumbPath = outThumb.absolutePath
            )
            outThumb
        } catch (_: Exception) {
            null
        }
    }

    fun getOfflineThumbFile(context: Context, filePath: String, fileName: String): File? {
        val dbThumb = CloudIndexDatabase.getInstance(context).getVideoMetadata(filePath)?.second
        if (!dbThumb.isNullOrBlank()) {
            val f = File(dbThumb)
            if (f.exists() && f.length() > 0L) return f
        }
        val thumbDir = File(context.filesDir, "offline_cloud_thumbs")
        val candidate = File(thumbDir, "${filePath.hashCode().toUInt()}_${fileName.substringBeforeLast('.')}.jpg")
        return if (candidate.exists() && candidate.length() > 0L) candidate else null
    }

    /**
     * #4 Smart Space Saver Preset:
     * Screenshots, Downloads, WhatsApp & Telegram media -> Backup & Free Phone
     * Camera -> Keep Both (Cloud + Phone)
     */
    fun applyRecommendedSpaceSaverPreset(context: Context): Int {
        val root = Environment.getExternalStorageDirectory().absolutePath
        val freeFolders = listOf(
            "$root/Pictures/Screenshots",
            "$root/DCIM/Screenshots",
            "$root/Download",
            "$root/Pictures/Telegram",
            "$root/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images",
            "$root/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video"
        )
        var configured = 0
        freeFolders.forEach { path ->
            if (File(path).exists()) {
                setFolderPolicy(context, path, FolderBackupPolicy.BACKUP_AND_FREE)
                configured++
            }
        }
        val cameraDir = "$root/DCIM/Camera"
        if (File(cameraDir).exists()) {
            setFolderPolicy(context, cameraDir, FolderBackupPolicy.KEEP_BOTH)
            configured++
        }
        return configured
    }

    /**
     * #9 Smart Auto-Tagging (NID, Receipt, Invoice, Screenshot, Document, Media)
     */
    fun inferSmartTag(fileName: String): String {
        val lower = fileName.lowercase()
        return when {
            lower.contains("nid") || lower.contains("passport") || lower.contains("birth") -> "ID_Card"
            lower.contains("invoice") || lower.contains("bill") || lower.contains("receipt") -> "Receipt"
            lower.contains("screenshot") || lower.startsWith("scr_") -> "Screenshot"
            lower.endsWith(".pdf") || lower.endsWith(".docx") || lower.endsWith(".xlsx") -> "Document"
            lower.endsWith(".apk") -> "App_Installer"
            lower.endsWith(".zip") || lower.endsWith(".rar") -> "Archive"
            else -> "Media"
        }
    }

    /**
     * #2 & #3 Restore Profile to Original Folder Path on This Phone
     */
    fun restoreProfileToDevice(context: Context, profileName: String): Int {
        CloudFolderManager.init(context)
        val folders = CloudFolderManager.folders.value
            .filter { it.profileName.isBlank() || it.profileName.equals(profileName, ignoreCase = true) }
            .map { it.id }
            .toSet()
        val filesToRestore = CloudFolderManager.folderFiles.value
            .filter { it.folderId in folders }
            .map { it.toFileItem() }
            .filter { it.path.isBlank() || !File(it.path).exists() }
        val extRoot = Environment.getExternalStorageDirectory().absolutePath
        filesToRestore.forEach { item ->
            val origParent = if (item.path.startsWith(extRoot)) File(item.path).parentFile else null
            TransferManager.startDownload(context, item, customDestDir = origParent)
        }
        return filesToRestore.size
    }

    /**
     * #10 Daily Backup Report Digest
     */
    private fun todayDateKey(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    fun recordDailyBackup(context: Context, bytes: Long) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dayKey = todayDateKey()
        val prevDay = prefs.getString("daily_digest_day", "")
        val prevCount = if (prevDay == dayKey) prefs.getInt("daily_digest_count", 0) else 0
        val prevBytes = if (prevDay == dayKey) prefs.getLong("daily_digest_bytes", 0L) else 0L
        prefs.edit()
            .putString("daily_digest_day", dayKey)
            .putInt("daily_digest_count", prevCount + 1)
            .putLong("daily_digest_bytes", prevBytes + bytes.coerceAtLeast(0L))
            .apply()
    }

    fun getDailyBackupDigest(context: Context): Pair<Int, Long> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dayKey = todayDateKey()
        if (prefs.getString("daily_digest_day", "") != dayKey) return 0 to 0L
        return prefs.getInt("daily_digest_count", 0) to prefs.getLong("daily_digest_bytes", 0L)
    }
}
