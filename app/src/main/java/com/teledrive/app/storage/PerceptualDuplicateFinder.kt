package com.teledrive.app.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import java.io.File

/**
 * PerceptualDuplicateFinder (#9 Smart Duplicate Finder — Perceptual Photo Similarity)
 *
 * Uses an 8x8 grayscale average-hash (aHash) + Hamming distance (<= 6) to find
 * burst shots and visually similar photos, recommending the highest-resolution "Best Shot".
 */
object PerceptualDuplicateFinder {
    data class DuplicatePhotoCandidate(
        val file: File,
        val pixelsCount: Long,
        val width: Int,
        val height: Int,
        val isBestShot: Boolean
    )

    data class SimilarPhotoGroup(
        val groupId: String,
        val photos: List<DuplicatePhotoCandidate>,
        val recoverableBytes: Long
    )

    private fun computeAverageHash(file: File): Triple<Long, Int, Int>? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = maxOf(bounds.outWidth / 64, bounds.outHeight / 64).coerceAtLeast(1)
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val scaled = Bitmap.createScaledBitmap(bmp, 8, 8, true)
            if (scaled !== bmp) bmp.recycle()

            val lum = IntArray(64)
            var sum = 0
            for (y in 0 until 8) {
                for (x in 0 until 8) {
                    val p = scaled.getPixel(x, y)
                    val gray = (Color.red(p) * 30 + Color.green(p) * 59 + Color.blue(p) * 11) / 100
                    lum[y * 8 + x] = gray
                    sum += gray
                }
            }
            scaled.recycle()

            val avg = sum / 64
            var hash = 0L
            for (i in 0 until 64) {
                if (lum[i] >= avg) hash = hash or (1L shl i)
            }
            Triple(hash, bounds.outWidth, bounds.outHeight)
        } catch (_: Exception) {
            null
        }
    }

    fun findSimilarPhotos(context: Context, maxPhotos: Int = 250): List<SimilarPhotoGroup> {
        val photos = DeviceStorageManager.getLargeFiles(context, 1024L)
            .filter { it.type == com.teledrive.app.model.FileType.IMAGE }
            .take(maxPhotos)
            .mapNotNull { item ->
                val f = File(item.path)
                val meta = if (f.exists()) computeAverageHash(f) else null
                if (meta != null) Pair(f, meta) else null
            }

        val used = BooleanArray(photos.size)
        val groups = mutableListOf<SimilarPhotoGroup>()

        for (i in photos.indices) {
            if (used[i]) continue
            val (baseFile, baseMeta) = photos[i]
            val cluster = mutableListOf(Pair(baseFile, baseMeta))
            used[i] = true

            for (j in (i + 1) until photos.size) {
                if (used[j]) continue
                val hamming = java.lang.Long.bitCount(baseMeta.first xor photos[j].second.first)
                if (hamming <= 6) {
                    cluster.add(photos[j])
                    used[j] = true
                }
            }

            if (cluster.size >= 2) {
                val sorted = cluster.sortedByDescending { it.second.second.toLong() * it.second.third.toLong() }
                val candidates = sorted.mapIndexed { idx, (file, meta) ->
                    DuplicatePhotoCandidate(
                        file = file,
                        pixelsCount = meta.second.toLong() * meta.third.toLong(),
                        width = meta.second,
                        height = meta.third,
                        isBestShot = idx == 0
                    )
                }
                val recoverable = candidates.drop(1).sumOf { it.file.length() }
                groups.add(
                    SimilarPhotoGroup(
                        groupId = baseFile.absolutePath,
                        photos = candidates,
                        recoverableBytes = recoverable
                    )
                )
            }
        }
        return groups
    }
}
