package com.teledrive.app.model

enum class FileType {
    FOLDER, IMAGE, VIDEO, AUDIO, DOCUMENT, ARCHIVE, APK, OTHER
}

data class FileItem(
    val id: String,
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val isDirectory: Boolean,
    val type: FileType,
    val isCloud: Boolean = false,
    val isStarred: Boolean = false,
    val telegramMessageId: Long = 0L,
    val telegramChatId: Long = 0L,
    val remoteDownloadUrl: String? = null
) {
    val formattedSize: String
        get() {
            if (isDirectory) return ""
            if (sizeBytes < 1024) return "$sizeBytes B"
            val exp = (Math.log(sizeBytes.toDouble()) / Math.log(1024.0)).toInt()
            val pre = "KMGTPE"[exp - 1]
            return String.format("%.1f %cB", sizeBytes / Math.pow(1024.0, exp.toDouble()), pre)
        }
}
