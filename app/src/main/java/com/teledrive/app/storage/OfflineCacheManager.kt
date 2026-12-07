package com.teledrive.app.storage

import android.content.Context
import java.io.File

object OfflineCacheManager {
    private const val OFFLINE_FOLDER = "teledrive_offline_cache"

    fun getOfflineDir(context: Context): File {
        val dir = File(context.filesDir, OFFLINE_FOLDER)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun isFileAvailableOffline(context: Context, fileName: String): Boolean {
        val file = File(getOfflineDir(context), fileName)
        return file.exists() && file.length() > 0
    }

    fun saveFileForOffline(context: Context, sourceFile: File): Boolean {
        return try {
            val target = File(getOfflineDir(context), sourceFile.name)
            sourceFile.copyTo(target, overwrite = true)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun removeOfflineFile(context: Context, fileName: String): Boolean {
        val file = File(getOfflineDir(context), fileName)
        return if (file.exists()) file.delete() else true
    }

    fun getOfflineFiles(context: Context): List<File> {
        return getOfflineDir(context).listFiles()?.filter { it.isFile } ?: emptyList()
    }
}
