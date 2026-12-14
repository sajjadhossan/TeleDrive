package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * CloudPhotosImporter v2 (v12.9 — Production Google Photos & Apple iCloud Migration Engine)
 *
 * Upgrades:
 *  1. iCloud Shared Album Video (.mp4) + Photo (.jpg) detection via mediaAssetType
 *  2. Google Takeout .json metadata sidecar parsing (preserves original photoTakenTime)
 *  3. Background SupervisorJob + TransferForegroundService + Live Progress StateFlow + Cancel
 *  4. Resumable & Duplicate-Free tracking (skips already imported checksums / files)
 *  5. Multi-ZIP batch import (takeout-001.zip, 002.zip...)
 *  6. Direct URL download helper for In-App WebView Bridge
 */
object CloudPhotosImporter {

    private const val PREFS_NAME = "teledrive_cloud_imports_v2"
    private const val KEY_IMPORTED_SIGNATURES = "imported_signatures"

    private val MEDIA_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "dng",
        "mp4", "mov", "mkv", "avi", "3gp", "webm", "m4v"
    )

    data class ImportProgress(
        val isActive: Boolean = false,
        val current: Int = 0,
        val total: Int = 0,
        val message: String = ""
    ) {
        val fraction: Float get() = if (total > 0) (current.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _progress = MutableStateFlow(ImportProgress())
    val progress: StateFlow<ImportProgress> = _progress.asStateFlow()

    fun cancelImport() {
        activeJob?.cancel()
        activeJob = null
        _progress.value = ImportProgress(isActive = false, message = "Import cancelled")
    }

    private fun getImportedSignatures(context: Context): MutableSet<String> =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_IMPORTED_SIGNATURES, emptySet())?.toMutableSet() ?: mutableSetOf()

    private fun markSignatureImported(context: Context, sig: String) {
        val set = getImportedSignatures(context)
        if (set.add(sig)) {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_IMPORTED_SIGNATURES, set).apply()
        }
    }

    fun startImportUrisInBackground(
        context: Context,
        uris: List<Uri>,
        targetFolder: String = "Google_Photos_Import"
    ) {
        if (uris.isEmpty()) return
        val appCtx = context.applicationContext
        TransferForegroundService.ensureRunning(appCtx)
        activeJob?.cancel()
        activeJob = scope.launch {
            _progress.value = ImportProgress(true, 0, uris.size, "Preparing ${uris.size} items...")
            val importDir = File(appCtx.cacheDir, "cloud_imports/${System.currentTimeMillis()}").apply { mkdirs() }
            val importedSigs = getImportedSignatures(appCtx)
            val items = mutableListOf<FileItem>()

            for ((idx, uri) in uris.withIndex()) {
                if (!isActive) break
                _progress.value = ImportProgress(true, idx + 1, uris.size, "Importing ${idx + 1}/${uris.size}...")
                try {
                    var dispName = "photo_${System.currentTimeMillis()}_$idx.jpg"
                    var size = 0L
                    appCtx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val col = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val szCol = c.getColumnIndex(OpenableColumns.SIZE)
                        if (col >= 0 && c.moveToFirst()) {
                            dispName = c.getString(col) ?: dispName
                            if (szCol >= 0) size = c.getLong(szCol)
                        }
                    }
                    val sig = "$targetFolder|$dispName|$size"
                    if (sig in importedSigs) continue

                    val outFile = File(importDir, dispName)
                    appCtx.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(outFile).use { output -> input.copyTo(output) }
                    }
                    if (outFile.exists() && outFile.length() > 0L) {
                        markSignatureImported(appCtx, sig)
                        items.add(
                            FileItem(
                                id = outFile.absolutePath,
                                name = outFile.name,
                                path = outFile.absolutePath,
                                sizeBytes = outFile.length(),
                                lastModified = System.currentTimeMillis(),
                                isDirectory = false,
                                type = DeviceStorageManager.detectFileType(outFile.name)
                            )
                        )
                    }
                } catch (e: Exception) { Log.w("CloudPhotosImporter", "Ignored exception: ${e.message}", e) }
            }

            if (items.isNotEmpty() && isActive) {
                TransferManager.enqueueBatchUpload(appCtx, items, targetFolderName = targetFolder)
            }
            _progress.value = ImportProgress(
                isActive = false,
                current = uris.size,
                total = uris.size,
                message = "✅ Queued ${items.size} new items to $targetFolder"
            )
        }
    }

    fun startMultiZipImportInBackground(
        context: Context,
        zipUris: List<Uri>,
        sourcePrefix: String = "CloudImport"
    ) {
        if (zipUris.isEmpty()) return
        val appCtx = context.applicationContext
        TransferForegroundService.ensureRunning(appCtx)
        activeJob?.cancel()
        activeJob = scope.launch {
            _progress.value = ImportProgress(true, 0, zipUris.size, "Scanning ${zipUris.size} archive(s)...")
            val importRoot = File(appCtx.cacheDir, "takeout_import_${System.currentTimeMillis()}").apply { mkdirs() }
            val importedSigs = getImportedSignatures(appCtx)
            val requests = mutableListOf<Pair<FileItem, String>>()
            val timestampsByEntryPath = mutableMapOf<String, Long>()
            val buf = ByteArray(64 * 1024)

            for ((zIdx, zipUri) in zipUris.withIndex()) {
                if (!isActive) break
                _progress.value = ImportProgress(true, zIdx + 1, zipUris.size, "Reading ZIP ${zIdx + 1}/${zipUris.size}...")
                try {
                    appCtx.contentResolver.openInputStream(zipUri)?.use { rawIn ->
                        ZipInputStream(BufferedInputStream(rawIn, 64 * 1024)).use { zis ->
                            var entry = zis.nextEntry
                            while (entry != null && isActive) {
                                if (!entry.isDirectory) {
                                    val entryName = entry.name
                                    val fileName = File(entryName).name
                                    val ext = fileName.substringAfterLast('.', "").lowercase()

                                    // Parse Google Takeout sidecar .json for original photoTakenTime
                                    if (ext == "json") {
                                        try {
                                            val jsonText = zis.readBytes().toString(Charsets.UTF_8)
                                            val obj = JSONObject(jsonText)
                                            val tsSec = obj.optJSONObject("photoTakenTime")
                                                ?.optString("timestamp", "")
                                                ?.toLongOrNull()
                                            val title = obj.optString("title", "")
                                            if (tsSec != null && tsSec > 0L) {
                                                val parentDir = File(entryName).parent ?: ""
                                                if (title.isNotBlank()) {
                                                    timestampsByEntryPath["$parentDir/$title"] = tsSec * 1000L
                                                }
                                                timestampsByEntryPath[entryName.removeSuffix(".json")] = tsSec * 1000L
                                            }
                                        } catch (e: Exception) { Log.w("CloudPhotosImporter", "Ignored exception: ${e.message}", e) }
                                    } else if (ext in MEDIA_EXTENSIONS && !fileName.startsWith(".")) {
                                        val parentSeg = File(entryName).parentFile?.name
                                            ?.takeIf { it.isNotBlank() && it != "Takeout" && it != "Google Photos" }
                                            ?: "All_Photos"
                                        val sig = "ZIP|$parentSeg|$fileName|${entry.size}"
                                        if (sig !in importedSigs) {
                                            val targetFolder = "${sourcePrefix}_$parentSeg"
                                            val outFile = File(importRoot, "${requests.size}_$fileName")
                                            FileOutputStream(outFile).use { fos ->
                                                var read: Int
                                                while (zis.read(buf).also { read = it } != -1) {
                                                    fos.write(buf, 0, read)
                                                }
                                            }
                                            if (outFile.length() > 0L) {
                                                val origTs = timestampsByEntryPath[entryName]
                                                    ?: entry.time.takeIf { it > 0L }
                                                    ?: System.currentTimeMillis()
                                                outFile.setLastModified(origTs)
                                                markSignatureImported(appCtx, sig)
                                                val item = FileItem(
                                                    id = outFile.absolutePath,
                                                    name = fileName,
                                                    path = outFile.absolutePath,
                                                    sizeBytes = outFile.length(),
                                                    lastModified = origTs,
                                                    isDirectory = false,
                                                    type = DeviceStorageManager.detectFileType(fileName)
                                                )
                                                requests.add(item to targetFolder)
                                                if (requests.size % 10 == 0) {
                                                    _progress.value = ImportProgress(
                                                        true,
                                                        zIdx + 1,
                                                        zipUris.size,
                                                        "Extracted ${requests.size} media files..."
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                zis.closeEntry()
                                entry = zis.nextEntry
                            }
                        }
                    }
                } catch (e: Exception) { Log.w("CloudPhotosImporter", "Ignored exception: ${e.message}", e) }
            }

            if (requests.isNotEmpty() && isActive) {
                TransferManager.enqueueBatchUploadRequests(appCtx, requests)
            }
            _progress.value = ImportProgress(
                isActive = false,
                current = zipUris.size,
                total = zipUris.size,
                message = "✅ Extracted & queued ${requests.size} new media files from ${zipUris.size} ZIP(s)"
            )
        }
    }

    fun startIcloudSharedAlbumImportInBackground(
        context: Context,
        shareUrl: String
    ) {
        val token = shareUrl.trim().substringAfter("#", "").substringBefore("?").trim()
        if (token.length < 6) {
            _progress.value = ImportProgress(false, message = "Invalid iCloud Shared Album link (must contain #token)")
            return
        }
        val appCtx = context.applicationContext
        TransferForegroundService.ensureRunning(appCtx)
        activeJob?.cancel()
        activeJob = scope.launch {
            try {
                _progress.value = ImportProgress(true, 0, 1, "Connecting to iCloud Shared Album...")
                var baseHost = "p01-sharedstreams.icloud.com"
                val webstreamResp = postJsonWithHostRedirect(
                    "https://$baseHost/$token/sharedstreams/webstream",
                    """{"streamCtag":null}"""
                )
                baseHost = webstreamResp.first
                val streamJson = JSONObject(webstreamResp.second)
                val streamName = streamJson.optString("streamName", "iCloud_Album")
                    .replace(Regex("[^a-zA-Z0-9_\\- ]"), "")
                    .ifBlank { "iCloud_Album" }

                val photosArr = streamJson.optJSONArray("photos") ?: JSONArray()
                if (photosArr.length() == 0) {
                    _progress.value = ImportProgress(false, message = "No photos or videos found in this iCloud album")
                    return@launch
                }

                data class AssetMeta(val checksum: String, val isVideo: Boolean)
                val photoGuids = JSONArray()
                val assetsToFetch = mutableListOf<AssetMeta>()
                val importedSigs = getImportedSignatures(appCtx)

                for (i in 0 until photosArr.length()) {
                    val p = photosArr.getJSONObject(i)
                    val guid = p.optString("photoGuid", "")
                    if (guid.isBlank()) continue
                    val isVideo = p.optString("mediaAssetType", "").equals("video", ignoreCase = true)
                    photoGuids.put(guid)

                    val derivs = p.optJSONObject("derivatives")
                    if (derivs != null) {
                        var bestSize = -1L
                        var bestChecksum = ""
                        val keys = derivs.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val d = derivs.optJSONObject(k) ?: continue
                            val sz = d.optLong("fileSize", 0L)
                            val cs = d.optString("checksum", "")
                            if (cs.isNotBlank() && sz >= bestSize) {
                                bestSize = sz
                                bestChecksum = cs
                            }
                        }
                        if (bestChecksum.isNotBlank() && "ICLOUD|$token|$bestChecksum" !in importedSigs) {
                            assetsToFetch.add(AssetMeta(bestChecksum, isVideo))
                        }
                    }
                }

                if (assetsToFetch.isEmpty()) {
                    _progress.value = ImportProgress(false, message = "✅ All items from '$streamName' are already imported!")
                    return@launch
                }

                _progress.value = ImportProgress(true, 0, assetsToFetch.size, "Resolving ${assetsToFetch.size} iCloud URLs...")
                val assetBody = JSONObject().put("photoGuids", photoGuids).toString()
                val assetResp = postJsonWithHostRedirect(
                    "https://$baseHost/$token/sharedstreams/webasseturls",
                    assetBody
                )
                val itemsObj = JSONObject(assetResp.second).optJSONObject("items") ?: JSONObject()

                val dlDir = File(appCtx.cacheDir, "icloud_import_${System.currentTimeMillis()}").apply { mkdirs() }
                val importedItems = mutableListOf<FileItem>()

                val distinctAssets = assetsToFetch.distinctBy { it.checksum }
                distinctAssets.forEachIndexed { idx, meta ->
                    if (!isActive) return@forEachIndexed
                    val itemInfo = itemsObj.optJSONObject(meta.checksum) ?: return@forEachIndexed
                    val urlLocation = itemInfo.optString("url_location", "")
                    val urlPath = itemInfo.optString("url_path", "")
                    if (urlLocation.isBlank() || urlPath.isBlank()) return@forEachIndexed

                    _progress.value = ImportProgress(
                        true,
                        idx + 1,
                        distinctAssets.size,
                        "Downloading ${if (meta.isVideo) "video" else "photo"} ${idx + 1}/${distinctAssets.size}..."
                    )
                    val downloadUrl = "https://$urlLocation$urlPath"
                    val ext = if (meta.isVideo) "mp4" else "jpg"
                    val outFile = File(dlDir, "iCloud_${streamName}_${idx + 1}.$ext")
                    if (downloadUrlToFile(downloadUrl, outFile) && outFile.length() > 0L) {
                        markSignatureImported(appCtx, "ICLOUD|$token|${meta.checksum}")
                        importedItems.add(
                            FileItem(
                                id = outFile.absolutePath,
                                name = outFile.name,
                                path = outFile.absolutePath,
                                sizeBytes = outFile.length(),
                                lastModified = System.currentTimeMillis(),
                                isDirectory = false,
                                type = if (meta.isVideo) FileType.VIDEO else FileType.IMAGE
                            )
                        )
                    }
                }

                if (importedItems.isNotEmpty() && isActive) {
                    TransferManager.enqueueBatchUpload(appCtx, importedItems, targetFolderName = "iCloud_$streamName")
                }
                _progress.value = ImportProgress(
                    isActive = false,
                    current = distinctAssets.size,
                    total = distinctAssets.size,
                    message = "✅ Imported ${importedItems.size} items from '$streamName'"
                )
            } catch (e: Exception) {
                _progress.value = ImportProgress(false, message = "iCloud import error: ${e.message}")
            }
        }
    }

    fun importFromWebDownloadUrl(
        context: Context,
        downloadUrl: String,
        suggestedName: String,
        targetFolder: String,
        cookieHeader: String? = null
    ) {
        val appCtx = context.applicationContext
        TransferForegroundService.ensureRunning(appCtx)
        scope.launch {
            _progress.value = ImportProgress(true, 0, 1, "Capturing $suggestedName from Web...")
            val dir = File(appCtx.cacheDir, "web_bridge_${System.currentTimeMillis()}").apply { mkdirs() }
            val outFile = File(dir, suggestedName.ifBlank { "web_media_${System.currentTimeMillis()}.jpg" })
            if (downloadUrlToFile(downloadUrl, outFile, cookieHeader) && outFile.length() > 0L) {
                val item = FileItem(
                    id = outFile.absolutePath,
                    name = outFile.name,
                    path = outFile.absolutePath,
                    sizeBytes = outFile.length(),
                    lastModified = System.currentTimeMillis(),
                    isDirectory = false,
                    type = DeviceStorageManager.detectFileType(outFile.name)
                )
                TransferManager.enqueueBatchUpload(appCtx, listOf(item), targetFolderName = targetFolder)
                _progress.value = ImportProgress(false, 1, 1, "✅ Captured '${outFile.name}' → $targetFolder")
            } else {
                _progress.value = ImportProgress(false, message = "❌ Could not capture download URL")
            }
        }
    }

    fun importFromWebBase64(
        context: Context,
        base64DataUrl: String,
        suggestedName: String,
        targetFolder: String
    ) {
        val appCtx = context.applicationContext
        TransferForegroundService.ensureRunning(appCtx)
        scope.launch {
            _progress.value = ImportProgress(true, 0, 1, "Saving $suggestedName from Web...")
            try {
                val pureBase64 = base64DataUrl.substringAfter("base64,", base64DataUrl)
                val bytes = android.util.Base64.decode(pureBase64, android.util.Base64.DEFAULT)
                val dir = File(appCtx.cacheDir, "web_bridge_${System.currentTimeMillis()}").apply { mkdirs() }
                val safeName = suggestedName.ifBlank { "web_blob_${System.currentTimeMillis()}.jpg" }
                val outFile = File(dir, safeName)
                outFile.writeBytes(bytes)
                if (outFile.exists() && outFile.length() > 0L) {
                    val item = FileItem(
                        id = outFile.absolutePath,
                        name = outFile.name,
                        path = outFile.absolutePath,
                        sizeBytes = outFile.length(),
                        lastModified = System.currentTimeMillis(),
                        isDirectory = false,
                        type = DeviceStorageManager.detectFileType(outFile.name)
                    )
                    TransferManager.enqueueBatchUpload(appCtx, listOf(item), targetFolderName = targetFolder)
                    _progress.value = ImportProgress(false, 1, 1, "✅ Captured '${outFile.name}' → $targetFolder")
                } else {
                    _progress.value = ImportProgress(false, message = "❌ Empty blob download")
                }
            } catch (e: Exception) {
                _progress.value = ImportProgress(false, message = "❌ Blob decode failed: ${e.message}")
            }
        }
    }

    private fun postJsonWithHostRedirect(urlStr: String, jsonBody: String): Pair<String, String> {
        var currentUrl = urlStr
        repeat(3) {
            val url = URL(currentUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(jsonBody.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            if (code == 330) {
                val newHost = conn.getHeaderField("X-Apple-MMe-Host")
                conn.disconnect()
                if (!newHost.isNullOrBlank()) {
                    currentUrl = "https://$newHost${url.path}"
                    return@repeat
                }
            }
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: "{}"
            conn.disconnect()
            return url.host to body
        }
        return URL(currentUrl).host to "{}"
    }

    private fun downloadUrlToFile(urlStr: String, destFile: File, cookieHeader: String? = null): Boolean {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                if (!cookieHeader.isNullOrBlank()) {
                    setRequestProperty("Cookie", cookieHeader)
                }
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                )
            }
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            }
            conn.disconnect()
            true
        } catch (_: Exception) {
            destFile.delete()
            false
        }
    }
}
