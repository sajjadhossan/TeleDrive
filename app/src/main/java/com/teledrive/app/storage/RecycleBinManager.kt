package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import android.media.MediaScannerConnection
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class TrashedItem(
    val id: String,
    val originalName: String,
    val originalPath: String,
    val trashedPath: String,
    val trashedTimestamp: Long,
    val sizeBytes: Long,
    val isCloud: Boolean = false
)

/**
 * App-wide Recycle Bin.
 *
 * Files are moved into a hidden `.teledrive_bin` folder next to their original
 * location (same volume => instant rename, no extra internal storage needed).
 * A manifest in filesDir remembers the original path so items can be restored
 * where they came from. Items older than [RETENTION_DAYS] are purged
 * automatically by AutoSyncEngine.
 *
 * Legacy entries from the old internal `.teledrive_recycle_bin` folder are
 * still listed, restorable and purgeable.
 */
object RecycleBinManager {
    private const val LEGACY_TRASH_FOLDER = ".teledrive_recycle_bin"
    private const val MANIFEST_NAME = "recycle_bin_manifest.json"
    private const val BIN_DIR_NAME = ".teledrive_bin"
    const val RETENTION_DAYS = 30

    fun getTrashDir(context: Context): File {
        val dir = File(context.filesDir, LEGACY_TRASH_FOLDER)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun getManifestFile(context: Context) = File(context.filesDir, MANIFEST_NAME)

    private fun readManifest(context: Context): MutableList<TrashedItem> {
        val list = mutableListOf<TrashedItem>()
        try {
            val f = getManifestFile(context)
            if (!f.exists()) return list
            val arr = JSONArray(f.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    TrashedItem(
                        id = o.optString("trashedPath"),
                        originalName = o.optString("originalName"),
                        originalPath = o.optString("originalPath"),
                        trashedPath = o.optString("trashedPath"),
                        trashedTimestamp = o.optLong("timestamp"),
                        sizeBytes = o.optLong("sizeBytes")
                    )
                )
            }
        } catch (e: Exception) { Log.w("RecycleBinManager", "Ignored exception: ${e.message}", e) }
        return list
    }

    private fun writeManifest(context: Context, items: List<TrashedItem>) {
        try {
            val arr = JSONArray()
            items.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("originalName", t.originalName)
                        put("originalPath", t.originalPath)
                        put("trashedPath", t.trashedPath)
                        put("timestamp", t.trashedTimestamp)
                        put("sizeBytes", t.sizeBytes)
                    }
                )
            }
            getManifestFile(context).writeText(arr.toString())
        } catch (e: Exception) { Log.w("RecycleBinManager", "Ignored exception: ${e.message}", e) }
    }

    /** Moves a file to the Bin. Returns true when the file was trashed. */
    fun moveToTrash(context: Context, file: File): Boolean {
        return try {
            if (!file.exists() || !file.isFile) return false
            val stamp = System.currentTimeMillis()
            val parent = file.parentFile
            var binDir = if (parent != null && parent.canWrite()) File(parent, BIN_DIR_NAME) else getTrashDir(context)
            if (!binDir.exists() && !binDir.mkdirs()) binDir = getTrashDir(context)
            if (!binDir.exists()) return false

            var target = File(binDir, "${stamp}_${file.name}")
            var idx = 1
            while (target.exists()) target = File(binDir, "${stamp}_${idx++}_${file.name}")

            val moved = if (file.renameTo(target)) {
                true
            } else {
                try {
                    file.copyTo(target, overwrite = false)
                    if (file.delete()) true else { target.delete(); false }
                } catch (_: Exception) {
                    target.delete()
                    false
                }
            }
            if (!moved) return false

            target.setLastModified(stamp)
            val items = readManifest(context)
            items.add(
                TrashedItem(
                    id = target.absolutePath,
                    originalName = file.name,
                    originalPath = file.absolutePath,
                    trashedPath = target.absolutePath,
                    trashedTimestamp = stamp,
                    sizeBytes = target.length()
                )
            )
            writeManifest(context, items)
            try { MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null) } catch (e: Exception) { Log.w("RecycleBinManager", "Ignored exception: ${e.message}", e) }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun listTrash(context: Context): List<FileItem> {
        val result = mutableListOf<FileItem>()
        readManifest(context).forEach { t ->
            val f = File(t.trashedPath)
            if (f.exists()) {
                result.add(
                    FileItem(
                        id = t.trashedPath,
                        name = t.originalName,
                        path = t.trashedPath,
                        sizeBytes = f.length(),
                        lastModified = t.trashedTimestamp,
                        isDirectory = false,
                        type = DeviceStorageManager.detectFileType(t.originalName)
                    )
                )
            }
        }
        // Legacy internal bin entries
        File(context.filesDir, LEGACY_TRASH_FOLDER).listFiles()?.forEach { f ->
            if (f.isFile) {
                result.add(
                    FileItem(
                        id = f.absolutePath,
                        name = f.name.substringAfter("_", f.name),
                        path = f.absolutePath,
                        sizeBytes = f.length(),
                        lastModified = f.lastModified(),
                        isDirectory = false,
                        type = FileType.OTHER
                    )
                )
            }
        }
        return result.sortedByDescending { it.lastModified }
    }

    /**
     * Restores a trashed file. Prefers the original location recorded in the
     * manifest; falls back to [destinationFolder] for legacy entries.
     */
    fun restoreItem(context: Context, trashedFile: File, destinationFolder: File): Boolean {
        return try {
            val items = readManifest(context)
            val entry = items.firstOrNull { it.trashedPath == trashedFile.absolutePath }
            if (entry != null) {
                val original = File(entry.originalPath)
                val destDir = original.parentFile ?: destinationFolder
                if (!destDir.exists()) destDir.mkdirs()
                var dest = File(destDir, original.name)
                var i = 1
                while (dest.exists()) {
                    val base = original.name.substringBeforeLast('.')
                    val ext = original.name.substringAfterLast('.', "")
                    dest = File(destDir, if (ext.isBlank()) "${base}_$i" else "${base}_$i.$ext")
                    i++
                }
                val restored = restoreFile(trashedFile, dest)
                if (restored) {
                    items.removeAll { it.trashedPath == entry.trashedPath }
                    writeManifest(context, items)
                    try { MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null) } catch (e: Exception) { Log.w("RecycleBinManager", "Ignored exception: ${e.message}", e) }
                }
                restored
            } else {
                // Legacy entry: restore into destination with the clean name
                if (!destinationFolder.exists()) destinationFolder.mkdirs()
                var dest = File(destinationFolder, trashedFile.name.substringAfter("_", trashedFile.name))
                var i = 1
                while (dest.exists()) {
                    dest = File(destinationFolder, "${trashedFile.name.substringAfter("_", trashedFile.name)}_$i")
                    i++
                }
                restoreFile(trashedFile, dest)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun restoreFile(from: File, to: File): Boolean {
        if (from.renameTo(to)) return true
        return try {
            from.copyTo(to, overwrite = false)
            from.delete()
        } catch (_: Exception) {
            false
        }
    }

    fun emptyTrash(context: Context): Boolean {
        try {
            readManifest(context).forEach { t ->
                File(t.trashedPath).delete()
                cleanupBinDirFor(t.trashedPath)
            }
            writeManifest(context, emptyList())
            val legacy = File(context.filesDir, LEGACY_TRASH_FOLDER)
            legacy.listFiles()?.forEach { it.delete() }
            if (legacy.listFiles()?.isEmpty() != false) legacy.delete()
        } catch (e: Exception) { Log.w("RecycleBinManager", "Ignored exception: ${e.message}", e) }
        return true
    }

    /** Deletes Bin items older than [maxAgeDays] (default 30 days). */
    fun purgeExpiredTrash(context: Context, maxAgeDays: Int = RETENTION_DAYS) {
        try {
            val cutoffMs = System.currentTimeMillis() - (maxAgeDays * 24L * 60L * 60L * 1000L)
            val items = readManifest(context)
            val kept = mutableListOf<TrashedItem>()
            items.forEach { t ->
                val f = File(t.trashedPath)
                if (!f.exists() || t.trashedTimestamp in 1 until cutoffMs) {
                    if (f.exists()) f.delete()
                    cleanupBinDirFor(t.trashedPath)
                } else {
                    kept.add(t)
                }
            }
            if (kept.size != items.size) writeManifest(context, kept)

            File(context.filesDir, LEGACY_TRASH_FOLDER).listFiles()?.forEach { f ->
                val stamp = f.name.substringBefore("_", "").toLongOrNull() ?: f.lastModified()
                if (stamp in 1 until cutoffMs) f.delete()
            }
        } catch (e: Exception) { Log.w("RecycleBinManager", "Ignored exception: ${e.message}", e) }
    }

    /** Removes the hidden Bin folder once its last item is gone. */
    private fun cleanupBinDirFor(trashedPath: String) {
        try {
            val parent = File(trashedPath).parentFile ?: return
            if (parent.name == BIN_DIR_NAME && parent.listFiles()?.isEmpty() != false) parent.delete()
        } catch (e: Exception) { Log.w("RecycleBinManager", "Ignored exception: ${e.message}", e) }
    }
}
