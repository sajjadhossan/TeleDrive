package com.teledrive.app.model

data class TelegramFolder(
    val id: String,
    val title: String,
    val iconEmoji: String = "📁",
    val chatIds: List<Long> = emptyList(),
    val totalFiles: Int = 0,
    val totalSizeBytes: Long = 0L
)
