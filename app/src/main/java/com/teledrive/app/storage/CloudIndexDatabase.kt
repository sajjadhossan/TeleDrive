package com.teledrive.app.storage

import android.util.Log
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType

/**
 * CloudIndexDatabase (#8 Video Thumbnail/Seek Metadata Cache & #11 Indexed SQLite File Index)
 *
 * Replaces slow linear JSON/SharedPreferences scans with an indexed SQLite database
 * for O(log N) search, instant backed-up lookups, and cached video thumbnail/duration metadata.
 */
class CloudIndexDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    /** One row of the persistent cloud index. Survives app updates, unlike SharedPreferences. */
    data class IndexedEntry(
        val path: String,
        val name: String,
        val sizeBytes: Long,
        val type: FileType,
        val isBackedUp: Boolean
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS cloud_index (
                path TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                folder_name TEXT NOT NULL,
                size_bytes INTEGER NOT NULL DEFAULT 0,
                last_modified INTEGER NOT NULL DEFAULT 0,
                file_type TEXT NOT NULL DEFAULT 'OTHER',
                duration_ms INTEGER NOT NULL DEFAULT 0,
                thumb_path TEXT,
                is_backed_up INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_name ON cloud_index(name)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_folder ON cloud_index(folder_name)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_backed ON cloud_index(is_backed_up)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    fun upsertFile(
        item: FileItem,
        folderName: String = "General",
        isBackedUp: Boolean = item.isCloud,
        durationMs: Long = 0L,
        thumbPath: String? = null
    ) {
        try {
            val cv = ContentValues().apply {
                put("path", item.path.ifBlank { item.id })
                put("name", item.name)
                put("folder_name", folderName)
                put("size_bytes", item.sizeBytes)
                put("last_modified", item.lastModified)
                put("file_type", item.type.name)
                put("duration_ms", durationMs)
                if (thumbPath != null) put("thumb_path", thumbPath)
                put("is_backed_up", if (isBackedUp) 1 else 0)
            }
            writableDatabase.insertWithOnConflict("cloud_index", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) { Log.w("CloudIndexDatabase", "Ignored exception: ${e.message}", e) }
    }

    fun getVideoMetadata(path: String): Pair<Long, String?>? {
        return try {
            readableDatabase.rawQuery(
                "SELECT duration_ms, thumb_path FROM cloud_index WHERE path = ? LIMIT 1",
                arrayOf(path)
            ).use { c ->
                if (c.moveToFirst()) c.getLong(0) to c.getString(1) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun searchIndexedFiles(query: String, limit: Int = 100): List<FileItem> {
        val out = mutableListOf<FileItem>()
        try {
            readableDatabase.rawQuery(
                "SELECT path, name, size_bytes, last_modified, file_type, is_backed_up FROM cloud_index WHERE name LIKE ? ORDER BY last_modified DESC LIMIT ?",
                arrayOf("%$query%", limit.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    val path = c.getString(0)
                    val name = c.getString(1)
                    val type = try { FileType.valueOf(c.getString(4)) } catch (_: Exception) { FileType.OTHER }
                    out.add(
                        FileItem(
                            id = path,
                            name = name,
                            path = path,
                            sizeBytes = c.getLong(2),
                            lastModified = c.getLong(3),
                            isDirectory = false,
                            type = type,
                            isCloud = c.getInt(5) == 1
                        )
                    )
                }
            }
        } catch (e: Exception) { Log.w("CloudIndexDatabase", "Ignored exception: ${e.message}", e) }
        return out
    }

    fun getAllEntries(onlyBackedUp: Boolean = false): List<IndexedEntry> {
        val out = mutableListOf<IndexedEntry>()
        try {
            val where = if (onlyBackedUp) " WHERE is_backed_up = 1" else ""
            readableDatabase.rawQuery(
                "SELECT path, name, size_bytes, file_type, is_backed_up FROM cloud_index$where",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val type = try { FileType.valueOf(c.getString(3)) } catch (_: Exception) { FileType.OTHER }
                    out.add(
                        IndexedEntry(
                            path = c.getString(0) ?: "",
                            name = c.getString(1) ?: "",
                            sizeBytes = c.getLong(2),
                            type = type,
                            isBackedUp = c.getInt(4) == 1
                        )
                    )
                }
            }
        } catch (e: Exception) { Log.w("CloudIndexDatabase", "Ignored exception: ${e.message}", e) }
        return out
    }

    fun countIndexedFiles(): Int {
        return try {
            readableDatabase.rawQuery("SELECT COUNT(*) FROM cloud_index", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        } catch (_: Exception) { 0 }
    }

    companion object {
        private const val DB_NAME = "teledrive_index.db"
        private const val DB_VERSION = 1

        @Volatile
        private var instance: CloudIndexDatabase? = null

        fun getInstance(context: Context): CloudIndexDatabase {
            return instance ?: synchronized(this) {
                instance ?: CloudIndexDatabase(context).also { instance = it }
            }
        }
    }
}
