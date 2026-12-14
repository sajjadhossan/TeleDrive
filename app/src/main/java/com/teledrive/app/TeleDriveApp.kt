package com.teledrive.app

import android.util.Log
import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.teledrive.app.storage.TransferManager
import java.io.File

class TeleDriveApp : Application(), ImageLoaderFactory {

    companion object {
        lateinit var instance: TeleDriveApp
            private set

        fun getImageCacheDir(): File {
            return instance.cacheDir.resolve("image_cache")
        }

        fun getCacheSizeBytes(): Long {
            val dir = getImageCacheDir()
            if (!dir.exists()) return 0L
            return dir.walkTopDown().filter { it.isFile }.map { it.length() }.sum()
        }

        fun clearAppCache(): Boolean {
            return try {
                val dir = getImageCacheDir()
                if (dir.exists()) {
                    dir.deleteRecursively()
                }
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        TransferManager.init(this)
        com.teledrive.app.storage.CloudFolderManager.init(this)
        com.teledrive.app.storage.AutoSyncEngine.startAutoSync(this)

        // Initialize OpenCV Native Engine (non-fatal if unavailable)
        try {
            org.opencv.android.OpenCVLoader.initLocal()
        } catch (e: Exception) { Log.w("TeleDriveApp", "Ignored exception: ${e.message}", e) }

        // Initialize Telegram Client immediately on app startup
        try {
            val telegramManager = com.teledrive.app.telegram.TelegramManager.getInstance(this)
            telegramManager.initialize()
        } catch (e: Exception) { Log.w("TeleDriveApp", "Ignored exception: ${e.message}", e) }
    }

    override fun newImageLoader(): ImageLoader {
        val lowRam = (getSystemService(android.content.Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= 28) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (lowRam) 0.10 else 0.20) // Lower cap on low-RAM devices
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(getImageCacheDir())
                    .maxSizeBytes(256L * 1024 * 1024) // 256 MB high-performance disk cache limit
                    .build()
            }
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .crossfade(true)
            .respectCacheHeaders(false)
            .apply {
                if (lowRam) bitmapConfig(android.graphics.Bitmap.Config.RGB_565)
            }
            .build()
    }
}
