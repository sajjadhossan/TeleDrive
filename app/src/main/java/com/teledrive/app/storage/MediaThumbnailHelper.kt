package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

/**
 * MediaThumbnailHelper — Fast, concurrency-limited, downsampled thumbnail extractor
 * for Videos and Audio files. Uses Semaphore(2) and 320px max dimension for 120fps scroll smoothness.
 */
object MediaThumbnailHelper {
    private val cache = object : LruCache<String, Bitmap>(160) {}
    private val decodeSemaphore = Semaphore(3)

    fun preCacheThumbnails(context: Context, videoPathsOrUris: List<String>) {
        if (videoPathsOrUris.isEmpty()) return
        kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            for (p in videoPathsOrUris.take(25)) {
                if (p.isBlank() || cache.get("vid_$p") != null) continue
                try {
                    getVideoThumbnail(context, p)
                } catch (e: Exception) { Log.w("MediaThumbnailHelper", "Ignored exception: ${e.message}", e) }
            }
        }
    }

    private fun downscaleBitmap(bmp: Bitmap, maxDim: Int = 320): Bitmap {
        val w = bmp.width
        val h = bmp.height
        if (w <= maxDim && h <= maxDim) return bmp
        val scale = maxDim.toFloat() / maxOf(w, h).toFloat()
        val nw = (w * scale).toInt().coerceAtLeast(1)
        val nh = (h * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bmp, nw, nh, true)
        if (scaled != bmp) bmp.recycle()
        return scaled
    }

    private fun diskCacheFile(context: Context, key: String): File {
        val dir = File(context.cacheDir, "media_thumb_cache").apply { mkdirs() }
        return File(dir, "${key.hashCode().toUInt().toString(16)}.jpg")
    }

    private fun readDiskCache(context: Context, key: String): Bitmap? {
        return try {
            val f = diskCacheFile(context, key)
            if (f.exists() && f.length() > 0L) BitmapFactory.decodeFile(f.absolutePath) else null
        } catch (_: Exception) {
            null
        }
    }

    private fun writeDiskCache(context: Context, key: String, bmp: Bitmap) {
        try {
            java.io.FileOutputStream(diskCacheFile(context, key)).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
        } catch (e: Exception) { Log.w("MediaThumbnailHelper", "Ignored exception: ${e.message}", e) }
    }

    suspend fun getVideoThumbnail(context: Context, pathOrUri: String): Bitmap? {
        if (pathOrUri.isBlank()) return null
        val key = "vid_$pathOrUri"
        cache.get(key)?.let { return it }

        return decodeSemaphore.withPermit {
            cache.get(key)?.let { return@withPermit it }
            withContext(Dispatchers.IO) {
                readDiskCache(context, key)?.let { cache.put(key, it); return@withContext it }
                var bmp: Bitmap? = null
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (pathOrUri.startsWith("content://")) {
                            bmp = context.contentResolver.loadThumbnail(Uri.parse(pathOrUri), Size(320, 320), null)
                        } else {
                            // Query MediaStore for content:// URI of this file path or display name (works under Scoped Storage!)
                            val fName = File(pathOrUri).name
                            context.contentResolver.query(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                arrayOf(MediaStore.Video.Media._ID),
                                "${MediaStore.Video.Media.DATA} = ? OR ${MediaStore.Video.Media.DISPLAY_NAME} = ?",
                                arrayOf(pathOrUri, fName),
                                null
                            )?.use { c ->
                                if (c.moveToFirst()) {
                                    val vidId = c.getLong(0)
                                    val uri = android.content.ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vidId)
                                    bmp = context.contentResolver.loadThumbnail(uri, Size(320, 320), null)
                                }
                            }
                        }
                    }
                } catch (e: Exception) { Log.w("MediaThumbnailHelper", "Ignored exception: ${e.message}", e) }

                if (bmp == null && !pathOrUri.startsWith("content://")) {
                    val f = File(pathOrUri)
                    if (f.exists()) {
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                bmp = ThumbnailUtils.createVideoThumbnail(f, Size(320, 320), null)
                            } else {
                                @Suppress("DEPRECATION")
                                bmp = ThumbnailUtils.createVideoThumbnail(pathOrUri, MediaStore.Video.Thumbnails.MINI_KIND)
                            }
                        } catch (e: Exception) { Log.w("MediaThumbnailHelper", "Ignored exception: ${e.message}", e) }
                    }
                }

                if (bmp == null) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        if (pathOrUri.startsWith("content://")) {
                            retriever.setDataSource(context, Uri.parse(pathOrUri))
                        } else {
                            val f = File(pathOrUri)
                            if (f.exists() && f.canRead()) {
                                FileInputStream(f).use { fis ->
                                    retriever.setDataSource(fis.fd)
                                }
                            }
                        }
                        bmp = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: retriever.frameAtTime
                    } catch (e: Exception) { Log.w("MediaThumbnailHelper", "Ignored exception: ${e.message}", e) } finally {
                        try { retriever.release() } catch (e: Exception) { Log.w("MediaThumbnailHelper", "Ignored exception: ${e.message}", e) }
                    }
                }

                val finalBmp = bmp?.let { downscaleBitmap(it, 320) }
                if (finalBmp != null) {
                    cache.put(key, finalBmp)
                    writeDiskCache(context, key, finalBmp)
                }
                finalBmp
            }
        }
    }

    suspend fun getAudioAlbumArt(context: Context, pathOrUri: String): Bitmap? {
        if (pathOrUri.isBlank()) return null
        val key = "aud_$pathOrUri"
        cache.get(key)?.let { return it }

        return decodeSemaphore.withPermit {
            cache.get(key)?.let { return@withPermit it }
            withContext(Dispatchers.IO) {
                readDiskCache(context, key)?.let { cache.put(key, it); return@withContext it }
                var bmp: Bitmap? = null
                val retriever = MediaMetadataRetriever()
                try {
                    if (pathOrUri.startsWith("content://")) {
                        retriever.setDataSource(context, Uri.parse(pathOrUri))
                    } else {
                        val f = File(pathOrUri)
                        if (f.exists() && f.canRead()) {
                            FileInputStream(f).use { fis ->
                                retriever.setDataSource(fis.fd)
                            }
                        }
                    }
                    val bytes = retriever.embeddedPicture
                    if (bytes != null && bytes.isNotEmpty()) {
                        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                        var sample = 1
                        while (opts.outWidth / sample > 320 || opts.outHeight / sample > 320) {
                            sample *= 2
                        }
                        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                        bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    }
                } catch (e: Exception) { Log.w("MediaThumbnailHelper", "Ignored exception: ${e.message}", e) } finally {
                    try { retriever.release() } catch (e: Exception) { Log.w("MediaThumbnailHelper", "Ignored exception: ${e.message}", e) }
                }

                val finalBmp = bmp?.let { downscaleBitmap(it, 320) }
                if (finalBmp != null) {
                    cache.put(key, finalBmp)
                    writeDiskCache(context, key, finalBmp)
                }
                finalBmp
            }
        }
    }
}
