package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class NestedCloudFolder(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
    val profileName: String = ""
)

data class CloudFolderFileRef(
    val id: String,
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val type: FileType,
    val folderId: String
) {
    fun toFileItem(): FileItem = FileItem(
        id = id,
        name = name,
        path = path,
        sizeBytes = sizeBytes,
        lastModified = lastModified,
        isDirectory = false,
        type = type,
        isCloud = true
    )
}

/**
 * CloudFolderManager — Manages unlimited multi-level nested folders in TeleDrive Cloud.
 * Example: Root -> Screenshots -> Important -> 2026 -> Receipts
 */
object CloudFolderManager {
    private const val PREFS_NAME = "teledrive_nested_folders"
    private const val KEY_FOLDERS = "folders_json"
    private const val KEY_FILES = "folder_files_json"

    private val _folders = MutableStateFlow<List<NestedCloudFolder>>(emptyList())
    val folders: StateFlow<List<NestedCloudFolder>> = _folders.asStateFlow()

    private val _folderFiles = MutableStateFlow<List<CloudFolderFileRef>>(emptyList())
    val folderFiles: StateFlow<List<CloudFolderFileRef>> = _folderFiles.asStateFlow()

    private var initialized = false

    fun init(context: Context) {
        if (initialized && _folders.value.isNotEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val foldersJson = prefs.getString(KEY_FOLDERS, null)
        val filesJson = prefs.getString(KEY_FILES, null)

        val parsedFolders = mutableListOf<NestedCloudFolder>()
        if (!foldersJson.isNullOrBlank()) {
            try {
                val arr = JSONArray(foldersJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val pId = obj.optString("parentId", "")
                    val prof = obj.optString("profileName", "").ifBlank {
                        DeviceProfileManager.getProfileName(context)
                    }
                    parsedFolders.add(
                        NestedCloudFolder(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            parentId = if (pId.isBlank() || pId == "null") null else pId,
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                            profileName = prof
                        )
                    )
                }
            } catch (e: Exception) { Log.w("CloudFolderManager", "Ignored exception: ${e.message}", e) }
        }

        // Seed default root folders on first launch so user can immediately nest inside them
        if (parsedFolders.isEmpty()) {
            val now = System.currentTimeMillis()
            parsedFolders.addAll(
                listOf(
                    NestedCloudFolder("root_camera", "Camera", null, now),
                    NestedCloudFolder("root_screenshots", "Screenshots", null, now + 1),
                    NestedCloudFolder("root_documents", "Documents", null, now + 2),
                    NestedCloudFolder("root_downloads", "Downloads", null, now + 3)
                )
            )
            saveFolders(context, parsedFolders)
        }
        _folders.value = parsedFolders

        val parsedFiles = mutableListOf<CloudFolderFileRef>()
        if (!filesJson.isNullOrBlank()) {
            try {
                val arr = JSONArray(filesJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val typeStr = obj.optString("type", FileType.OTHER.name)
                    val fileType = try {
                        FileType.valueOf(typeStr)
                    } catch (_: Exception) {
                        FileType.OTHER
                    }
                    parsedFiles.add(
                        CloudFolderFileRef(
                            id = obj.getString("id"),
                            name = obj.getString("name"),
                            path = obj.getString("path"),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            lastModified = obj.optLong("lastModified", System.currentTimeMillis()),
                            type = fileType,
                            folderId = obj.getString("folderId")
                        )
                    )
                }
            } catch (e: Exception) { Log.w("CloudFolderManager", "Ignored exception: ${e.message}", e) }
        }
        _folderFiles.value = parsedFiles

        val trashJson = prefs.getString("cloud_trash_json", null)
        if (!trashJson.isNullOrBlank()) {
            try {
                val arr = JSONArray(trashJson)
                val parsedTrash = mutableListOf<CloudTrashItem>()
                val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val deletedAt = obj.optLong("deletedAtMs", System.currentTimeMillis())
                    if (deletedAt >= cutoff) {
                        val fileType = try {
                            FileType.valueOf(obj.optString("type", FileType.OTHER.name))
                        } catch (_: Exception) { FileType.OTHER }
                        parsedTrash.add(
                            CloudTrashItem(
                                id = obj.getString("id"),
                                deletedAtMs = deletedAt,
                                fileRef = CloudFolderFileRef(
                                    id = obj.getString("fileId"),
                                    name = obj.getString("name"),
                                    path = obj.optString("path", ""),
                                    sizeBytes = obj.optLong("sizeBytes", 0L),
                                    lastModified = obj.optLong("lastModified", deletedAt),
                                    type = fileType,
                                    folderId = obj.getString("folderId")
                                )
                            )
                        )
                    }
                }
                _trashItems.value = parsedTrash
            } catch (e: Exception) { Log.w("CloudFolderManager", "Ignored exception: ${e.message}", e) }
        }
        initialized = true
    }

    fun createFolder(context: Context, name: String, parentId: String? = null): NestedCloudFolder {
        init(context)
        val trimmed = name.trim()
        val activeProf = DeviceProfileManager.viewingProfileName.value.ifBlank { DeviceProfileManager.getProfileName(context) }
        val existing = _folders.value.firstOrNull {
            it.parentId == parentId && it.name.equals(trimmed, ignoreCase = true) &&
                (it.profileName.isBlank() || it.profileName.equals(activeProf, ignoreCase = true))
        }
        if (existing != null) return existing

        val newFolder = NestedCloudFolder(
            id = "fld_${UUID.randomUUID().toString().take(8)}",
            name = trimmed,
            parentId = parentId,
            createdAtMs = System.currentTimeMillis(),
            profileName = activeProf
        )
        val updated = _folders.value + newFolder
        _folders.value = updated
        saveFolders(context, updated)
        return newFolder
    }

    fun renameFolder(context: Context, folderId: String, newName: String) {
        init(context)
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        val updated = _folders.value.map {
            if (it.id == folderId) it.copy(name = trimmed) else it
        }
        _folders.value = updated
        saveFolders(context, updated)
    }

    fun renameProfile(context: Context, oldName: String, newName: String) {
        init(context)
        if (oldName.isBlank() || newName.isBlank() || oldName == newName) return
        val updated = _folders.value.map {
            if (it.profileName.equals(oldName, ignoreCase = true)) it.copy(profileName = newName) else it
        }
        if (updated != _folders.value) {
            _folders.value = updated
            saveFolders(context, updated)
        }
    }

    fun deleteFolder(context: Context, folderId: String) {
        init(context)
        val idsToRemove = mutableSetOf<String>()
        fun collectChildren(id: String) {
            idsToRemove.add(id)
            _folders.value.filter { it.parentId == id }.forEach { child ->
                collectChildren(child.id)
            }
        }
        collectChildren(folderId)

        val updatedFolders = _folders.value.filterNot { idsToRemove.contains(it.id) }
        val updatedFiles = _folderFiles.value.filterNot { idsToRemove.contains(it.folderId) }
        _folders.value = updatedFolders
        _folderFiles.value = updatedFiles
        saveFolders(context, updatedFolders)
        saveFiles(context, updatedFiles)
    }

    fun assignFileToFolder(context: Context, fileItem: FileItem, folderId: String) {
        init(context)
        val ref = CloudFolderFileRef(
            id = fileItem.id.ifBlank { fileItem.path },
            name = fileItem.name,
            path = fileItem.path.ifBlank { fileItem.id },
            sizeBytes = fileItem.sizeBytes,
            lastModified = fileItem.lastModified,
            type = fileItem.type,
            folderId = folderId
        )
        val updated = _folderFiles.value.filterNot {
            it.folderId == folderId && (it.path == ref.path || it.name == ref.name)
        } + ref
        _folderFiles.value = updated
        saveFiles(context, updated)
    }

    fun getChildFolders(parentId: String?): List<NestedCloudFolder> {
        return _folders.value.filter { it.parentId == parentId }
    }

    fun getFilesInFolder(folderId: String): List<FileItem> {
        return _folderFiles.value.filter { it.folderId == folderId }.map { it.toFileItem() }
    }

    /**
     * #5 Move a Cloud file ref into another Cloud folder
     */
    fun moveFileToFolder(context: Context, filePathOrId: String, targetFolderId: String) {
        init(context)
        val updated = _folderFiles.value.map { ref ->
            if (ref.path == filePathOrId || ref.id == filePathOrId) {
                ref.copy(folderId = targetFolderId)
            } else ref
        }
        _folderFiles.value = updated
        saveFiles(context, updated)
    }

    /**
     * #10 Export all available files in a Cloud folder into a single .zip in Downloads/TeleDrive_Downloads
     */
    fun exportFolderAsZip(context: Context, folderId: String, folderName: String): java.io.File? {
        init(context)
        val files = getFilesInFolder(folderId)
        if (files.isEmpty()) return null
        val dlDir = java.io.File(
            android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),
            "TeleDrive_Downloads"
        ).apply { mkdirs() }
        val safeName = folderName.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "CloudFolder" }
        val outZip = java.io.File(dlDir, "${safeName}_Export_${System.currentTimeMillis()}.zip")
        var added = 0
        try {
            java.util.zip.ZipOutputStream(java.io.FileOutputStream(outZip)).use { zos ->
                val buf = ByteArray(64 * 1024)
                files.forEach { item ->
                    val f = java.io.File(item.path)
                    if (f.exists() && f.isFile) {
                        zos.putNextEntry(java.util.zip.ZipEntry(f.name))
                        java.io.FileInputStream(f).use { fis ->
                            var r: Int
                            while (fis.read(buf).also { r = it } != -1) {
                                zos.write(buf, 0, r)
                            }
                        }
                        zos.closeEntry()
                        added++
                    }
                }
            }
            if (added == 0) {
                outZip.delete()
                return null
            }
            return outZip
        } catch (_: Exception) {
            outZip.delete()
            return null
        }
    }

    fun getSubFolderCount(folderId: String): Int {
        return _folders.value.count { it.parentId == folderId }
    }

    fun getTotalItemCount(folderId: String): Int {
        return _folderFiles.value.count { it.folderId == folderId }
    }

    fun getBreadcrumbPath(folderId: String?): List<NestedCloudFolder> {
        if (folderId == null) return emptyList()
        val chain = mutableListOf<NestedCloudFolder>()
        var currentId: String? = folderId
        var guard = 0
        while (currentId != null && guard < 30) {
            val found = _folders.value.firstOrNull { it.id == currentId } ?: break
            chain.add(0, found)
            currentId = found.parentId
            guard++
        }
        return chain
    }

    fun getFullFolderPathString(folderId: String?): String {
        val chain = getBreadcrumbPath(folderId)
        return if (chain.isEmpty()) "General" else chain.joinToString("/") { it.name }
    }

    /**
     * Directly mirrors the exact phone folder hierarchy at root level in Cloud Drive
     * (e.g. /storage/emulated/0/Download/SealPlus/video.mp4 -> Download -> SealPlus -> video.mp4).
     */
    @Synchronized
    fun assignFileToSmartHierarchy(
        context: Context,
        fileItem: FileItem,
        sourceFolderHint: String? = null
    ) {
        init(context)
        val rawPath = fileItem.path
        if (rawPath.startsWith("/") && !rawPath.startsWith("/cloud")) {
            val rootPrefix = android.os.Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
            val rel = if (rawPath.startsWith("$rootPrefix/")) {
                rawPath.removePrefix("$rootPrefix/")
            } else {
                rawPath.trimStart('/')
            }
            val segments = rel.split("/").dropLast(1).filter { it.isNotBlank() && !it.startsWith(".") }
            if (segments.isNotEmpty()) {
                var parentNode: NestedCloudFolder? = null
                for (seg in segments.take(6)) {
                    parentNode = createFolder(context, seg, parentNode?.id)
                }
                if (parentNode != null) {
                    assignFileToFolder(context, fileItem.copy(isCloud = true), parentNode.id)
                    return
                }
            }
        }

        val fallbackName = sourceFolderHint?.trim()?.takeIf { it.isNotBlank() && !it.equals("General", ignoreCase = true) }
            ?: when (fileItem.type) {
                FileType.IMAGE -> "Pictures"
                FileType.VIDEO -> "Movies"
                FileType.AUDIO -> "Music"
                else -> "Documents"
            }
        val targetFolder = createFolder(context, fallbackName, null)
        assignFileToFolder(context, fileItem.copy(isCloud = true), targetFolder.id)
    }

    @Synchronized
    fun organizeAllBackedUpFiles(context: Context, backedUpFiles: List<FileItem>) {
        init(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val migratedV5 = prefs.getBoolean("smart_hierarchy_v5", false)
        if (!migratedV5) {
            // One-time migration: rebuild direct phone folder-by-folder hierarchy at root level
            _folders.value = emptyList()
            _folderFiles.value = emptyList()
            saveFolders(context, emptyList())
            saveFiles(context, emptyList())
            prefs.edit().putBoolean("smart_hierarchy_v5", true).apply()
        }

        val existingPaths = _folderFiles.value.map { it.path }.toSet()
        val existingNames = _folderFiles.value.map { it.name }.toSet()
        for (item in backedUpFiles) {
            val p = item.path.ifBlank { item.id }
            if (!existingPaths.contains(p) && !existingNames.contains(item.name)) {
                val parentHint = java.io.File(p).parentFile?.name
                assignFileToSmartHierarchy(context, item, parentHint)
            }
        }
    }

    /** A file that exists only in the Telegram vault (no local copy on this phone). */
    data class CloudOnlyEntry(val name: String, val sizeBytes: Long, val type: FileType)

    /**
     * Rebuilds gallery entries for files that live only in the Telegram vault, so the
     * Cloud Gallery still lists them after a reinstall / data wipe / local offload.
     * Skips names that are already indexed (or sitting in the cloud trash) to avoid duplicates.
     */
    @Synchronized
    fun addCloudOnlyEntries(context: Context, entries: List<CloudOnlyEntry>): Int {
        if (entries.isEmpty()) return 0
        init(context)
        val activeProf = DeviceProfileManager.viewingProfileName.value.ifBlank { DeviceProfileManager.getProfileName(context) }
        val folderName = "Telegram Cloud"
        val folder = _folders.value.firstOrNull {
            it.name.equals(folderName, ignoreCase = true) &&
                (it.profileName.isBlank() || it.profileName.equals(activeProf, ignoreCase = true))
        } ?: createFolder(context, folderName)
        val existingNames = _folderFiles.value.map { it.name.lowercase() }.toMutableSet()
        _trashItems.value.forEach { existingNames.add(it.fileRef.name.lowercase()) }
        val now = System.currentTimeMillis()
        val additions = ArrayList<CloudFolderFileRef>()
        for (entry in entries) {
            val clean = entry.name.trim()
            if (clean.isBlank() || !existingNames.add(clean.lowercase())) continue
            additions.add(
                CloudFolderFileRef(
                    id = "tg_" + UUID.nameUUIDFromBytes(clean.toByteArray()).toString().take(8),
                    name = clean,
                    path = "",
                    sizeBytes = entry.sizeBytes,
                    lastModified = now,
                    type = entry.type,
                    folderId = folder.id
                )
            )
        }
        if (additions.isEmpty()) return 0
        _folderFiles.value = _folderFiles.value + additions
        saveFiles(context, _folderFiles.value)
        return additions.size
    }

    private fun saveFolders(context: Context, list: List<NestedCloudFolder>) {
        val arr = JSONArray()
        list.forEach { f ->
            val obj = JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("parentId", f.parentId ?: JSONObject.NULL)
                put("createdAtMs", f.createdAtMs)
                put("profileName", f.profileName)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FOLDERS, arr.toString())
            .apply()
        saveSyncIndexSnapshot(context)
    }

    private fun saveSyncIndexSnapshot(context: Context) {
        try {
            val outFile = java.io.File(context.filesDir, "teledrive_sync_index.json")
            outFile.writeText(exportMetadataJson(context))
        } catch (e: Exception) { Log.w("CloudFolderManager", "Ignored exception: ${e.message}", e) }
    }

    fun pushSyncIndexToTelegram(context: Context, onResult: (Boolean, String) -> Unit = { _, _ -> }) {
        init(context)
        val outFile = java.io.File(context.filesDir, "teledrive_sync_index.json")
        outFile.writeText(exportMetadataJson(context))
        com.teledrive.app.telegram.TelegramManager.getInstance(context).uploadFileToFolder(
            filePath = outFile.absolutePath,
            folderName = "TeleDrive_Sync_Index",
            onProgress = {},
            onComplete = { ok, msg -> onResult(ok, msg) }
        )
    }

    /**
     * #1 Auto-Download & Merge latest Sync Index from Telegram Vault on login/switch
     */
    fun pullSyncIndexFromTelegram(context: Context, onResult: (Int, Int) -> Unit = { _, _ -> }) {
        init(context)
        val dlDir = java.io.File(context.cacheDir, "sync_index_pull").apply { mkdirs() }
        com.teledrive.app.telegram.TelegramManager.getInstance(context).downloadCloudFile(
            fileName = "teledrive_sync_index.json",
            fallbackLocalPath = "",
            destDir = dlDir,
            onProgress = {},
            onComplete = { ok, outFile, _ ->
                if (ok && outFile != null && outFile.exists()) {
                    try {
                        val (fCount, fileCount) = importMetadataJson(context, outFile.readText())
                        onResult(fCount, fileCount)
                    } catch (_: Exception) {
                        onResult(0, 0)
                    }
                } else {
                    onResult(0, 0)
                }
            }
        )
    }

    private fun saveFiles(context: Context, list: List<CloudFolderFileRef>) {
        val arr = JSONArray()
        list.forEach { ref ->
            val obj = JSONObject().apply {
                put("id", ref.id)
                put("name", ref.name)
                put("path", ref.path)
                put("sizeBytes", ref.sizeBytes)
                put("lastModified", ref.lastModified)
                put("type", ref.type.name)
                put("folderId", ref.folderId)
            }
            arr.put(obj)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FILES, arr.toString())
            .apply()
    }

    /**
     * #20 Export entire nested folder structure & file index as JSON.
     */
    fun exportMetadataJson(context: Context): String {
        init(context)
        val root = JSONObject()
        root.put("schema", "teledrive_metadata_v1")
        root.put("exportedAtMs", System.currentTimeMillis())

        val fArr = JSONArray()
        _folders.value.forEach { f ->
            fArr.put(JSONObject().apply {
                put("id", f.id)
                put("name", f.name)
                put("parentId", f.parentId ?: JSONObject.NULL)
                put("createdAtMs", f.createdAtMs)
                put("profileName", f.profileName)
            })
        }
        root.put("folders", fArr)

        val fileArr = JSONArray()
        _folderFiles.value.forEach { ref ->
            fileArr.put(JSONObject().apply {
                put("id", ref.id)
                put("name", ref.name)
                put("path", ref.path)
                put("sizeBytes", ref.sizeBytes)
                put("lastModified", ref.lastModified)
                put("type", ref.type.name)
                put("folderId", ref.folderId)
            })
        }
        root.put("folderFiles", fileArr)
        return root.toString(2)
    }

    /**
     * #20 Import & restore nested folder hierarchy + file index in 1 tap.
     * Returns Pair(foldersRestored, filesRestored).
     */
    @Synchronized
    fun importMetadataJson(context: Context, jsonStr: String): Pair<Int, Int> {
        init(context)
        return try {
            val root = JSONObject(jsonStr)
            val fArr = root.optJSONArray("folders") ?: JSONArray()
            val fileArr = root.optJSONArray("folderFiles") ?: JSONArray()

            val currentFolders = _folders.value.toMutableList()
            val existingIds = currentFolders.map { it.id }.toMutableSet()
            var addedFolders = 0

            for (i in 0 until fArr.length()) {
                val obj = fArr.getJSONObject(i)
                val id = obj.getString("id")
                val name = obj.getString("name")
                val pId = obj.optString("parentId", "").let { if (it.isBlank() || it == "null") null else it }
                val created = obj.optLong("createdAtMs", System.currentTimeMillis())
                if (id !in existingIds) {
                    currentFolders.add(NestedCloudFolder(id = id, name = name, parentId = pId, createdAtMs = created))
                    existingIds.add(id)
                    addedFolders++
                }
            }

            val currentFiles = _folderFiles.value.toMutableList()
            val existingKeys = currentFiles.map { "${it.folderId}|${it.path}|${it.name}" }.toMutableSet()
            var addedFiles = 0

            for (i in 0 until fileArr.length()) {
                val obj = fileArr.getJSONObject(i)
                val folderId = obj.getString("folderId")
                val path = obj.optString("path", "")
                val name = obj.getString("name")
                val key = "$folderId|$path|$name"
                if (key !in existingKeys) {
                    val type = try {
                        FileType.valueOf(obj.optString("type", "OTHER"))
                    } catch (_: Exception) { FileType.OTHER }
                    currentFiles.add(
                        CloudFolderFileRef(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = name,
                            path = path,
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            lastModified = obj.optLong("lastModified", System.currentTimeMillis()),
                            type = type,
                            folderId = folderId
                        )
                    )
                    existingKeys.add(key)
                    addedFiles++
                }
            }

            _folders.value = currentFolders
            _folderFiles.value = currentFiles
            saveFolders(context, currentFolders)
            saveFiles(context, currentFiles)
            addedFolders to addedFiles
        } catch (e: Exception) {
            e.printStackTrace()
            0 to 0
        }
    }

    /**
     * #4 Duplicate Cloud Reference Cleanup:
     * Deduplicates folderFiles by (folderId, name.lowercase(), sizeBytes) and returns removed count.
     */
    @Synchronized
    fun cleanupDuplicateCloudRefs(context: Context): Int {
        init(context)
        val current = _folderFiles.value
        val seen = HashSet<String>()
        val deduped = ArrayList<CloudFolderFileRef>(current.size)
        for (ref in current) {
            val key = "${ref.folderId}|${ref.name.lowercase()}|${ref.sizeBytes}"
            if (seen.add(key)) {
                deduped.add(ref)
            }
        }
        val removed = current.size - deduped.size
        if (removed > 0) {
            _folderFiles.value = deduped
            saveFiles(context, deduped)
        }
        return removed
    }

    // #3 Cloud Trash / Recycle Bin (30-Day Recovery)
    data class CloudTrashItem(
        val id: String,
        val fileRef: CloudFolderFileRef,
        val deletedAtMs: Long = System.currentTimeMillis()
    )

    private val _trashItems = MutableStateFlow<List<CloudTrashItem>>(emptyList())
    val trashItems: StateFlow<List<CloudTrashItem>> = _trashItems.asStateFlow()

    @Synchronized
    fun moveFileToTrash(context: Context, fileRef: CloudFolderFileRef) {
        init(context)
        _folderFiles.value = _folderFiles.value.filterNot { it.id == fileRef.id && it.folderId == fileRef.folderId }
        saveFiles(context, _folderFiles.value)
        val newTrash = CloudTrashItem(id = UUID.randomUUID().toString(), fileRef = fileRef)
        _trashItems.value = listOf(newTrash) + _trashItems.value
        saveTrash(context, _trashItems.value)
    }

    @Synchronized
    fun restoreFromTrash(context: Context, trashId: String) {
        init(context)
        val item = _trashItems.value.firstOrNull { it.id == trashId } ?: return
        _trashItems.value = _trashItems.value.filterNot { it.id == trashId }
        saveTrash(context, _trashItems.value)
        _folderFiles.value = _folderFiles.value + item.fileRef
        saveFiles(context, _folderFiles.value)
    }

    @Synchronized
    fun emptyTrash(context: Context) {
        _trashItems.value = emptyList()
        saveTrash(context, emptyList())
    }

    @Synchronized
    fun purgeExpiredTrash(context: Context) {
        val cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
        val filtered = _trashItems.value.filter { it.deletedAtMs >= cutoff }
        if (filtered.size != _trashItems.value.size) {
            _trashItems.value = filtered
            saveTrash(context, filtered)
        }
    }

    private fun saveTrash(context: Context, list: List<CloudTrashItem>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(JSONObject().apply {
                put("id", t.id)
                put("deletedAtMs", t.deletedAtMs)
                put("fileId", t.fileRef.id)
                put("name", t.fileRef.name)
                put("path", t.fileRef.path)
                put("sizeBytes", t.fileRef.sizeBytes)
                put("lastModified", t.fileRef.lastModified)
                put("type", t.fileRef.type.name)
                put("folderId", t.fileRef.folderId)
            })
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString("cloud_trash_json", arr.toString()).apply()
    }

    fun exportMirrorJson(context: Context): String {
        init(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return JSONObject().apply {
            put("folders", prefs.getString(KEY_FOLDERS, "[]") ?: "[]")
            put("files", prefs.getString(KEY_FILES, "[]") ?: "[]")
        }.toString()
    }

    @Synchronized
    fun importMirrorJson(context: Context, jsonStr: String): Boolean {
        return try {
            val obj = JSONObject(jsonStr.trim())
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_FOLDERS, obj.optString("folders", "[]"))
                .putString(KEY_FILES, obj.optString("files", "[]"))
                .apply()
            initialized = false
            init(context)
            true
        } catch (_: Exception) {
            false
        }
    }

    @Synchronized
    fun cleanEmptyFolders(context: Context): Int {
        init(context)
        val usedFolderIds = _folderFiles.value.map { it.folderId }.toSet()
        val parentIds = _folders.value.mapNotNull { it.parentId }.toSet()
        val remaining = _folders.value.filter { it.id in usedFolderIds || it.id in parentIds }
        val removed = _folders.value.size - remaining.size
        if (removed > 0) {
            _folders.value = remaining
            saveFolders(context, remaining)
        }
        return removed
    }

    // #8 Cloud Folder Color Tagging
    fun getFolderColorHex(context: Context, folderId: String): Long =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("folder_color_$folderId", 0xFF38BDF8L)

    fun setFolderColorHex(context: Context, folderId: String, colorHex: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putLong("folder_color_$folderId", colorHex).apply()
    }
}
