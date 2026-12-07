package com.teledrive.app.storage

import android.content.Context
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import java.io.File

data class TrashedItem(
    val id: String,
    val originalName: String,
    val originalPath: String,
    val trashedTimestamp: Long,
    val sizeBytes: Long,
    val isCloud: Boolean
)

object RecycleBinManager {
    private const val TRASH_FOLDER = ".teledrive_recycle_bin"

    fun getTrashDir(context: Context): File {
        val dir = File(context.filesDir, TRASH_FOLDER)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun moveToTrash(context: Context, file: File): Boolean {
        return try {
            val trashDir = getTrashDir(context)
            val trashedFile = File(trashDir, "${System.currentTimeMillis()}_${file.name}")
            file.renameTo(trashedFile)
        } catch (_: Exception) {
            false
        }
    }

    fun listTrash(context: Context): List<FileItem> {
        val trashDir = getTrashDir(context)
        return trashDir.listFiles()?.map { f ->
            val cleanName = f.name.substringAfter("_", f.name)
            FileItem(
                id = f.absolutePath,
                name = cleanName,
                path = f.absolutePath,
                sizeBytes = f.length(),
                lastModified = f.lastModified(),
                isDirectory = false,
                type = FileType.OTHER
            )
        } ?: emptyList()
    }

    fun restoreItem(context: Context, trashedFile: File, destinationFolder: File): Boolean {
        return try {
            val cleanName = trashedFile.name.substringAfter("_", trashedFile.name)
            val restored = File(destinationFolder, cleanName)
            trashedFile.renameTo(restored)
        } catch (_: Exception) {
            false
        }
    }

    fun emptyTrash(context: Context): Boolean {
        val trashDir = getTrashDir(context)
        trashDir.listFiles()?.forEach { it.delete() }
        return true
    }

    fun purgeExpiredTrash(context: Context, maxAgeDays: Int = 30) {
        try {
            val cutoffMs = System.currentTimeMillis() - (maxAgeDays * 24L * 60L * 60L * 1000L)
            getTrashDir(context).listFiles()?.forEach { f ->
                if (f.lastModified() in 1 until cutoffMs) {
                    f.delete()
                }
            }
        } catch (_: Exception) {}
    }
}
