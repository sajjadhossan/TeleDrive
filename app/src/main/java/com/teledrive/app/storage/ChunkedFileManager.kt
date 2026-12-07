package com.teledrive.app.storage

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * ChunkedFileManager (#7 2GB+ Large File Auto-Chunking: Split & Merge)
 *
 * Splits files exceeding Telegram's 2GB limit (~1.9 GB chunks) into .part001, .part002...
 * plus a .tdchunk.json manifest, and reassembles them automatically on download.
 */
object ChunkedFileManager {
    const val DEFAULT_CHUNK_SIZE_BYTES = 1900L * 1024L * 1024L // 1.9 GB
    const val MANIFEST_SUFFIX = ".tdchunk.json"

    fun needsChunking(file: File, thresholdBytes: Long = DEFAULT_CHUNK_SIZE_BYTES): Boolean {
        return file.exists() && file.isFile && file.length() > thresholdBytes
    }

    fun splitFileIntoChunks(
        sourceFile: File,
        outputDir: File,
        chunkSizeBytes: Long = DEFAULT_CHUNK_SIZE_BYTES
    ): List<File> {
        if (!sourceFile.exists() || chunkSizeBytes <= 0L) return emptyList()
        outputDir.mkdirs()
        val chunks = mutableListOf<File>()
        val partNames = JSONArray()

        val buf = ByteArray(1024 * 1024) // 1 MB buffer
        var partIndex = 1
        FileInputStream(sourceFile).use { fis ->
            var currentOut: FileOutputStream? = null
            var bytesInCurrentPart = 0L

            try {
                while (true) {
                    val read = fis.read(buf)
                    if (read == -1) break
                    var offset = 0
                    while (offset < read) {
                        if (currentOut == null || bytesInCurrentPart >= chunkSizeBytes) {
                            currentOut?.close()
                            val partName = "${sourceFile.name}.part${partIndex.toString().padStart(3, '0')}"
                            val partFile = File(outputDir, partName)
                            chunks.add(partFile)
                            partNames.put(partName)
                            currentOut = FileOutputStream(partFile)
                            bytesInCurrentPart = 0L
                            partIndex++
                        }
                        val remaining = (chunkSizeBytes - bytesInCurrentPart).toInt().coerceAtLeast(1)
                        val toWrite = minOf(read - offset, remaining)
                        currentOut!!.write(buf, offset, toWrite)
                        bytesInCurrentPart += toWrite
                        offset += toWrite
                    }
                }
            } finally {
                currentOut?.close()
            }
        }

        val manifestFile = File(outputDir, "${sourceFile.name}$MANIFEST_SUFFIX")
        val manifest = JSONObject().apply {
            put("originalName", sourceFile.name)
            put("totalBytes", sourceFile.length())
            put("chunkSizeBytes", chunkSizeBytes)
            put("parts", partNames)
        }
        manifestFile.writeText(manifest.toString(2))
        chunks.add(manifestFile)
        return chunks
    }

    fun mergeChunks(partFiles: List<File>, destFile: File): Boolean {
        if (partFiles.isEmpty()) return false
        return try {
            destFile.parentFile?.mkdirs()
            val sortedParts = partFiles.sortedBy { it.name }
            val buf = ByteArray(1024 * 1024)
            FileOutputStream(destFile).use { fos ->
                for (part in sortedParts) {
                    if (!part.exists()) return false
                    FileInputStream(part).use { fis ->
                        var read: Int
                        while (fis.read(buf).also { read = it } != -1) {
                            fos.write(buf, 0, read)
                        }
                    }
                }
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            destFile.delete()
            false
        }
    }
}
