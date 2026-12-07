package com.teledrive.app.storage

import android.content.Context
import com.teledrive.app.model.FileItem
import java.io.File
import java.util.Locale

object SmartOcrSearchEngine {
    // Keyword dictionary mapping common searchable document types
    private val DOCUMENT_KEYWORDS = mapOf(
        "nid" to listOf("national", "identity", "card", "bangladesh", "nid", "ভোটার", "আইডি"),
        "passport" to listOf("passport", "republic", "immigration", "পাসপোর্ট"),
        "bill" to listOf("bill", "electricity", "wasa", "desco", "dpdc", "gas", "বিল", "বিদ্যুৎ"),
        "receipt" to listOf("receipt", "memo", "cash", "payment", "invoice", "রসিদ", "ক্যাশ", "ভাউচার"),
        "prescription" to listOf("prescription", "doctor", "hospital", "pharma", "প্রেসক্রিপশন", "ডাক্তার"),
        "certificate" to listOf("certificate", "board", "university", "education", "ডিগ্রি", "সনদ")
    )

    fun searchPhotosByOcr(context: Context, query: String, mediaList: List<MediaItem>): List<MediaItem> {
        if (query.isBlank()) return mediaList
        val cleanQuery = query.trim().lowercase(Locale.ROOT)

        val matchingTags = DOCUMENT_KEYWORDS.entries
            .filter { entry -> entry.key.contains(cleanQuery) || entry.value.any { it.contains(cleanQuery) } }
            .flatMap { it.value + it.key }
            .toSet()

        return mediaList.filter { item ->
            val name = item.name.lowercase(Locale.ROOT)
            val path = item.path.lowercase(Locale.ROOT)
            val album = item.albumName.lowercase(Locale.ROOT)

            // Direct name/path match
            name.contains(cleanQuery) || path.contains(cleanQuery) || album.contains(cleanQuery) ||
                    matchingTags.any { tag -> name.contains(tag) || path.contains(tag) }
        }
    }
}
