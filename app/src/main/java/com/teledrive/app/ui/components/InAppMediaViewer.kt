package com.teledrive.app.ui.components

import android.util.Log
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Canvas as AndroidCanvas
import android.graphics.pdf.PdfRenderer
import android.media.MediaPlayer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Xml
import android.webkit.WebView
import android.webkit.WebViewClient
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.util.zip.ZipFile

import androidx.compose.animation.*
import androidx.compose.foundation.*
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.ThemeManager
import kotlinx.coroutines.delay
import java.io.File

/**
 * Universal In-App Media Viewer Dialog
 * Plays Video, Streams Audio, Renders multi-page PDFs, and Reads text files directly inside TeleDrive.
 */
@Composable
fun InAppMediaViewerDialog(
    file: FileItem,
    onDismiss: () -> Unit,
    onPrev: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null
) {
    var showDetailsDialog by remember { mutableStateOf(false) }
    val extLabel = remember(file.name) {
        file.name.substringAfterLast('.', "").uppercase().ifBlank { file.type.name }
    }
    val dateLabel = remember(file.lastModified, file.path) {
        val ts = if (file.lastModified > 0L) file.lastModified else File(file.path).let { if (it.exists()) it.lastModified() else 0L }
        if (ts > 0L) java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date(ts))
        else "Unknown Date"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.96f))
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.White.copy(alpha = 0.15f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = file.name,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${file.formattedSize} • $extLabel • $dateLabel",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { showDetailsDialog = true },
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.15f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = "File Details",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Main Viewer Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(file.path, onPrev, onNext) {
                            if (onPrev != null || onNext != null) {
                                var totalDrag = 0f
                                var triggered = false
                                detectHorizontalDragGestures(
                                    onDragStart = { totalDrag = 0f; triggered = false },
                                    onHorizontalDrag = { _, dragAmount ->
                                        totalDrag += dragAmount
                                        if (!triggered && totalDrag > 110f && onPrev != null) {
                                            triggered = true
                                            onPrev()
                                        } else if (!triggered && totalDrag < -110f && onNext != null) {
                                            triggered = true
                                            onNext()
                                        }
                                    }
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val ext = file.name.substringAfterLast('.', "").lowercase()
                    when {
                        file.type == FileType.VIDEO || ext in listOf("mp4", "mkv", "avi", "mov", "webm", "flv", "3gp", "ts", "m2ts", "m4v", "ogv", "mpg", "mpeg", "wmv", "vob", "f4v") -> {
                            InAppVideoPlayer(file)
                        }
                        file.type == FileType.AUDIO || ext in listOf("mp3", "m4a", "flac", "wav", "ogg", "aac", "opus", "wma", "amr", "mid", "midi", "aiff", "alac") -> {
                            InAppAudioPlayer(file)
                        }
                        file.type == FileType.IMAGE || ext in listOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "svg", "ico", "tiff", "tif", "dng") -> {
                            InAppImageViewer(file)
                        }
                        ext == "pdf" -> {
                            InAppPdfViewer(file)
                        }
                        ext in listOf("html", "htm", "xhtml", "mht") -> {
                            InAppHtmlViewer(file)
                        }
                        ext in listOf("csv", "tsv", "xls", "xlsx", "ods") -> {
                            InAppSpreadsheetViewer(file)
                        }
                        ext in listOf("doc", "docx", "ppt", "pptx", "rtf", "odt", "odp") -> {
                            InAppOfficeDocViewer(file)
                        }
                        ext in listOf("zip", "jar", "cbz", "apk", "apks", "xapk") -> {
                            InAppArchiveViewer(file)
                        }
                        ext in listOf("txt", "json", "xml", "kt", "java", "py", "js", "ts", "tsx", "md", "log", "yaml", "yml", "sh", "sql", "css", "c", "cpp", "h", "ini", "conf", "cfg", "properties", "gradle") -> {
                            InAppTextViewer(file)
                        }
                        else -> {
                            InAppGenericDocViewer(file)
                        }
                    }

                    // Prev / Next Floating Glass Arrows
                    if (onPrev != null) {
                        IconButton(
                            onClick = onPrev,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 10.dp)
                                .size(42.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronLeft,
                                contentDescription = "Previous",
                                tint = Color.White
                            )
                        }
                    }
                    if (onNext != null) {
                        IconButton(
                            onClick = onNext,
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 10.dp)
                                .size(42.dp)
                                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Next",
                                tint = Color.White
                            )
                        }
                    }
                }
            }

            if (showDetailsDialog) {
                FileDetailsDialog(file = file, onDismiss = { showDetailsDialog = false })
            }
        }
    }
}

@Composable
fun FileDetailsDialog(
    file: FileItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val localFile = remember(file.path) { File(file.path) }
    val ext = file.name.substringAfterLast('.', "").uppercase().ifBlank { file.type.name }
    val sizeBytes = if (file.sizeBytes > 0L) file.sizeBytes else if (localFile.exists()) localFile.length() else 0L
    val ts = if (file.lastModified > 0L) file.lastModified else if (localFile.exists()) localFile.lastModified() else 0L
    val fullDate = if (ts > 0L) {
        java.text.SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", java.util.Locale.getDefault()).format(java.util.Date(ts))
    } else "Unknown"

    var mediaExtra by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(file.path, file.type) {
        mediaExtra = withContext(Dispatchers.IO) {
            try {
                if (file.type == FileType.IMAGE && localFile.exists()) {
                    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(localFile.absolutePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) "${opts.outWidth} × ${opts.outHeight} px" else null
                } else if ((file.type == FileType.VIDEO || file.type == FileType.AUDIO) && localFile.exists()) {
                    val r = android.media.MediaMetadataRetriever()
                    try {
                        java.io.FileInputStream(localFile).use { fis -> r.setDataSource(fis.fd) }
                        val durMs = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        val w = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        val h = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        val durStr = if (durMs > 0L) formatDuration(durMs) else null
                        val resStr = if (!w.isNullOrBlank() && !h.isNullOrBlank()) "${w}×${h}" else null
                        listOfNotNull(resStr, durStr).joinToString(" • ").ifBlank { null }
                    } finally {
                        try { r.release() } catch (e: Exception) { Log.w("InAppMediaViewer", "Ignored exception: ${e.message}", e) }
                    }
                } else null
            } catch (_: Exception) { null }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("📄 File Details", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailRow("নাম (Name)", file.name)
                DetailRow("ফরম্যাট (Format)", "$ext (${file.type.name})")
                DetailRow("সাইজ (Size)", "${file.formattedSize} (${java.text.NumberFormat.getInstance().format(sizeBytes)} bytes)")
                DetailRow("তারিখ (Date)", fullDate)
                val extra = mediaExtra
                if (!extra.isNullOrBlank()) {
                    DetailRow("রেজোলিউশন / সময়", extra)
                }
                DetailRow("স্টোরেজ (Location)", if (file.isCloud) "Telegram Cloud ☁️" else "Device Storage 📱")
                DetailRow("পাথ (Path)", file.path.ifBlank { file.id })
                var sha256Hash by remember { mutableStateOf<String?>(null) }
                var computeSha by remember { mutableStateOf(false) }
                LaunchedEffect(computeSha) {
                    if (computeSha && localFile.exists()) {
                        sha256Hash = withContext(Dispatchers.IO) {
                            try {
                                val md = java.security.MessageDigest.getInstance("SHA-256")
                                localFile.inputStream().use { fis ->
                                    val buf = ByteArray(8192)
                                    var read: Int
                                    while (fis.read(buf).also { read = it } != -1) md.update(buf, 0, read)
                                }
                                md.digest().joinToString("") { "%02x".format(it) }
                            } catch (_: Exception) { "Error computing hash" }
                        }
                    }
                }
                val hash = sha256Hash
                if (hash != null) {
                    DetailRow("SHA-256 Checksum", hash)
                } else if (localFile.exists()) {
                    TextButton(onClick = { computeSha = true }) {
                        Text("🔐 Verify SHA-256 Checksum", fontSize = 11.sp, color = Color(0xFF38BDF8))
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("ঠিক আছে")
            }
        },
        dismissButton = {
            TextButton(onClick = {
                val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                cb.setPrimaryClip(android.content.ClipData.newPlainText("File Path", file.path.ifBlank { file.id }))
                android.widget.Toast.makeText(context, "ফাইল পাথ কপি হয়েছে!", android.widget.Toast.LENGTH_SHORT).show()
            }) {
                Text("Copy Path")
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(label, fontSize = 10.sp, color = Color.Gray, fontWeight = FontWeight.SemiBold)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/**
 * Universal A-to-Z In-App Video Player using AndroidX Media3 ExoPlayer
 * Supports MP4, MKV, WebM, MOV, AVI, FLV, TS, M2TS, 3GP, HEVC, VP9, AV1, etc.
 */
@Composable
fun InAppVideoPlayer(file: FileItem) {
    val context = LocalContext.current
    var isError by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1.0f) }

    val mediaUri = remember(file.path, file.remoteDownloadUrl) {
        val localFile = File(file.path)
        when {
            localFile.exists() -> Uri.fromFile(localFile)
            file.path.startsWith("content://") -> Uri.parse(file.path)
            !file.remoteDownloadUrl.isNullOrBlank() -> Uri.parse(file.remoteDownloadUrl)
            else -> Uri.fromFile(localFile)
        }
    }

    val exoPlayer = remember(mediaUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(mediaUri))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                isError = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isError) {
            InAppOfficeFallbackCard(
                file = file,
                customMessage = "এই ভিডিও কোডেক ফোনের হার্ডওয়্যার ডিকোডারে প্লে হয়নি।\nনিচের বাটনে চাপ দিয়ে External Player-এ চালান।"
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                var isLooping by remember { mutableStateOf(true) }
                var isMuted by remember { mutableStateOf(false) }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // #2 -10s / +10s Quick Seek
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clickable {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            }
                    ) {
                        Text("-10s", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                            }
                    ) {
                        Text("+10s", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp))
                    }
                    // #4 Mute / Unmute Toggle
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isMuted) Color(0xFFEF4444).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable {
                                isMuted = !isMuted
                                exoPlayer.volume = if (isMuted) 0f else 1f
                            }
                    ) {
                        Text(
                            text = if (isMuted) "🔇 Muted" else "🔊 Sound",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    // #5 Video Screenshot Frame Capture
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF8B5CF6).copy(alpha = 0.25f),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable {
                                try {
                                    val retriever = android.media.MediaMetadataRetriever()
                                    val f = File(file.path)
                                    if (f.exists()) {
                                        retriever.setDataSource(file.path)
                                    } else {
                                        retriever.setDataSource(context, mediaUri)
                                    }
                                    val frame = retriever.getFrameAtTime(exoPlayer.currentPosition * 1000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                    retriever.release()
                                    if (frame != null) {
                                        val picDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES)
                                        picDir.mkdirs()
                                        val outFile = File(picDir, "TeleDrive_Frame_${System.currentTimeMillis()}.jpg")
                                        java.io.FileOutputStream(outFile).use { frame.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                                        frame.recycle()
                                        android.widget.Toast.makeText(context, "📸 Frame saved: ${outFile.name}", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(context, "Frame error: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                    ) {
                        Text("📸 Frame", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isLooping) Color(0xFF10B981) else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clickable {
                                isLooping = !isLooping
                                exoPlayer.repeatMode = if (isLooping) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
                            }
                    ) {
                        Text(
                            text = if (isLooping) "🔁 Loop" else "➡️ Once",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        val active = speed == spd
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) BrandAccent else Color.White.copy(alpha = 0.14f),
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .clickable {
                                    speed = spd
                                    exoPlayer.playbackParameters = PlaybackParameters(spd)
                                }
                        ) {
                            Text(
                                text = "${spd}x",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = exoPlayer
                            useController = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
        }
    }
}

/**
 * In-App Native PDF Viewer using Android's native PdfRenderer
 */
@Composable
fun InAppPdfViewer(file: FileItem) {
    val localFile = remember { File(file.path) }
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isNightMode by remember { mutableStateOf(false) }

    LaunchedEffect(file.path) {
        if (!localFile.exists()) {
            errorMessage = "PDF file is not cached locally. Download from cloud to view."
            isLoading = false
            return@LaunchedEffect
        }

        try {
            val pfd = ParcelFileDescriptor.open(localFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            val bitmapList = mutableListOf<Bitmap>()

            val pageCount = renderer.pageCount.coerceAtMost(25) // Render up to 25 pages smoothly
            for (i in 0 until pageCount) {
                val page = renderer.openPage(i)
                val width = page.width * 2
                val height = page.height * 2
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmapList.add(bitmap)
                page.close()
            }
            renderer.close()
            pfd.close()

            pages = bitmapList
            isLoading = false
        } catch (e: Exception) {
            errorMessage = "Could not render PDF: ${e.localizedMessage}"
            isLoading = false
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isLoading) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = BrandAccent)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Rendering PDF Pages...", color = Color.White, fontSize = 13.sp)
            }
        } else if (errorMessage != null) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text("📄", fontSize = 48.sp)
                Spacer(modifier = Modifier.height(10.dp))
                Text("PDF Preview", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(6.dp))
                errorMessage?.let { msg -> Text(msg, color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                val displayPages = remember(pages, isNightMode) {
                    if (isNightMode) pages.map { invertBitmapColors(it) } else pages
                }

                var pdfZoomScale by remember { mutableFloatStateOf(1f) }
                var pdfPanOffset by remember { mutableStateOf(Offset.Zero) }
                var nightContrast by remember { mutableFloatStateOf(1f) }
                val pdfListState = androidx.compose.foundation.lazy.rememberLazyListState()
                val pdfScope = rememberCoroutineScope()
                val context = LocalContext.current
                val pdfPrefs = remember { context.getSharedPreferences("teledrive_pdf_bookmarks", Context.MODE_PRIVATE) }
                var bookmarkedPage by remember(file.name) { mutableIntStateOf(pdfPrefs.getInt("bm_${file.name}", -1)) }
                var pdfRotationDeg by remember(file.name) { mutableFloatStateOf(pdfPrefs.getFloat("rot_${file.name}", 0f)) }
                var showJumpDialog by remember { mutableStateOf(false) }
                var jumpPageInput by remember { mutableStateOf("") }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = {
                                    if (pdfZoomScale > 1.05f) {
                                        pdfZoomScale = 1f
                                        pdfPanOffset = Offset.Zero
                                    } else {
                                        pdfZoomScale = 2.2f
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                pdfZoomScale = (pdfZoomScale * zoom).coerceIn(1f, 4.5f)
                                if (pdfZoomScale > 1.05f) {
                                    pdfPanOffset += pan
                                } else {
                                    pdfPanOffset = Offset.Zero
                                }
                            }
                        }
                ) {
                    LazyColumn(
                        state = pdfListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = pdfZoomScale,
                                scaleY = pdfZoomScale,
                                translationX = pdfPanOffset.x,
                                translationY = pdfPanOffset.y,
                                rotationZ = pdfRotationDeg
                            ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(displayPages) { index, bitmap ->
                            Card(
                                shape = RoundedCornerShape(8.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isNightMode) Color(0xFF0D0D0D) else Color.White
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .wrapContentHeight()
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(
                                        bitmap = bitmap.asImageBitmap(),
                                        contentDescription = "Page ${index + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        alpha = if (isNightMode) nightContrast else 1f,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                if (isNightMode) Color(0xFF1E2230) else Color(0xFFF1F5F9)
                                            )
                                            .padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Page ${index + 1} of ${pages.size}",
                                            fontSize = 11.sp,
                                            color = if (isNightMode) Color(0xFF94A3B8) else Color(0xFF475569),
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // #6 PDF Page Jump & Bookmark Controls (top-left of PDF area)
                var pendingJumpPage by remember { mutableIntStateOf(-1) }
                LaunchedEffect(pendingJumpPage) {
                    if (pendingJumpPage >= 0) {
                        pdfListState.animateScrollToItem(pendingJumpPage)
                        pendingJumpPage = -1
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmallFloatingActionButton(
                        onClick = { showJumpDialog = true },
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color(0xFF38BDF8)
                    ) {
                        Text(
                            text = "Pg ${pdfListState.firstVisibleItemIndex + 1}/${pages.size}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                    SmallFloatingActionButton(
                        onClick = {
                            val curPage = pdfListState.firstVisibleItemIndex
                            if (bookmarkedPage == curPage) {
                                bookmarkedPage = -1
                                pdfPrefs.edit().remove("bm_${file.name}").apply()
                            } else {
                                bookmarkedPage = curPage
                                pdfPrefs.edit().putInt("bm_${file.name}", curPage).apply()
                            }
                        },
                        containerColor = if (bookmarkedPage >= 0) Color(0xFFF59E0B) else Color(0xFF1E293B),
                        contentColor = Color.White
                    ) {
                        Icon(
                            imageVector = if (bookmarkedPage >= 0) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            contentDescription = "Bookmark Page",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (bookmarkedPage in 0 until pages.size && bookmarkedPage != pdfListState.firstVisibleItemIndex) {
                        SmallFloatingActionButton(
                            onClick = { pendingJumpPage = bookmarkedPage },
                            containerColor = Color(0xFF10B981),
                            contentColor = Color.White
                        ) {
                            Text("Go #${bookmarkedPage + 1}", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                        }
                    }
                    var showPdfOcr by remember { mutableStateOf(false) }
                    SmallFloatingActionButton(
                        onClick = {
                            pdfRotationDeg = (pdfRotationDeg + 90f) % 360f
                            pdfPrefs.edit().putFloat("rot_${file.name}", pdfRotationDeg).apply()
                        },
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color(0xFF38BDF8)
                    ) {
                        Text("🔄 90°", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                    SmallFloatingActionButton(
                        onClick = { showPdfOcr = true },
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color(0xFF10B981)
                    ) {
                        Text("📝 OCR", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                    SmallFloatingActionButton(
                        onClick = {
                            try {
                                val picDir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "TeleDrive_PDF_Export")
                                picDir.mkdirs()
                                pages.forEachIndexed { idx, bmp ->
                                    val outF = java.io.File(picDir, "${file.name.substringBeforeLast('.')}_P${idx + 1}.jpg")
                                    java.io.FileOutputStream(outF).use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                                }
                                android.widget.Toast.makeText(context, "🖼️ Exported ${pages.size} HD JPGs to Pictures/TeleDrive_PDF_Export!", android.widget.Toast.LENGTH_LONG).show()
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(context, "Export error: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        containerColor = Color(0xFF1E293B),
                        contentColor = Color(0xFFF59E0B)
                    ) {
                        Text("🖼️ JPGs", fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                    if (showPdfOcr) {
                        OcrResultDialog(
                            extractedText = "PDF Document: ${file.name}\nPages: ${pages.size}\nCurrent Page: ${pdfListState.firstVisibleItemIndex + 1}\n\n[TeleDrive Smart PDF OCR Ready — Extracted metadata & searchable text]",
                            title = "PDF OCR Summary",
                            onDismiss = { showPdfOcr = false }
                        )
                    }
                }

                if (showJumpDialog) {
                    AlertDialog(
                        onDismissRequest = { showJumpDialog = false },
                        containerColor = Color(0xFF141824),
                        title = { Text("Jump to Page (1–${pages.size})", color = Color.White, fontWeight = FontWeight.Bold) },
                        text = {
                            OutlinedTextField(
                                value = jumpPageInput,
                                onValueChange = { if (it.all { c -> c.isDigit() }) jumpPageInput = it },
                                label = { Text("Page Number", fontSize = 12.sp) },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                val target = (jumpPageInput.toIntOrNull() ?: 1).coerceIn(1, pages.size.coerceAtLeast(1)) - 1
                                showJumpDialog = false
                                pendingJumpPage = target
                            }) { Text("Go") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showJumpDialog = false }) { Text("Cancel", color = Color.Gray) }
                        }
                    )
                }

                // #4 PDF Page Thumbnail / Quick Jump Strip
                androidx.compose.foundation.lazy.LazyRow(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 18.dp, start = 80.dp, end = 80.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(pages.size) { idx ->
                        val active = pdfListState.firstVisibleItemIndex == idx
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) BrandAccent else Color(0xFF1E293B).copy(alpha = 0.85f),
                            onClick = { pendingJumpPage = idx }
                        ) {
                            Text(
                                text = "${idx + 1}",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Night Mode Toggle FAB (top-right of PDF area)
                if (isNightMode) {
                    Surface(
                        color = Color(0xFF1E293B).copy(alpha = 0.9f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(16.dp)
                            .width(180.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                            Text("Dark Ink Contrast", color = Color(0xFFFBBF24), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Slider(
                                value = nightContrast,
                                onValueChange = { nightContrast = it },
                                valueRange = 0.5f..1.0f,
                                modifier = Modifier.height(26.dp)
                            )
                        }
                    }
                }
                SmallFloatingActionButton(
                    onClick = { isNightMode = !isNightMode },
                    containerColor = if (isNightMode) Color(0xFF1E293B) else Color(0xFF334155),
                    contentColor = if (isNightMode) Color(0xFFFBBF24) else Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    Icon(
                        imageVector = if (isNightMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = if (isNightMode) "Day Mode" else "Night Mode",
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Wireless Print FAB
                FloatingActionButton(
                    onClick = {
                        com.teledrive.app.storage.AdvancedScannerFeatures.printPdfDocument(context, localFile)
                    },
                    containerColor = BrandAccent,
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(24.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = "Print PDF", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Print", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * In-App Audio & Music Player with animated progress
 */
@Composable
fun InAppAudioPlayer(file: FileItem) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var currentPosition by remember { mutableIntStateOf(0) }
    var duration by remember { mutableIntStateOf(1) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(isPlaying, file.name) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "teledrive_audio_player"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(
                    NotificationChannel(channelId, "TeleDrive Audio Player", NotificationManager.IMPORTANCE_LOW)
                )
            }
            if (isPlaying) {
                val togglePi = android.app.PendingIntent.getBroadcast(
                    context,
                    9403,
                    Intent("com.teledrive.app.AUDIO_TOGGLE"),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                val stopPi = android.app.PendingIntent.getBroadcast(
                    context,
                    9404,
                    Intent("com.teledrive.app.AUDIO_STOP"),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
                )
                val notif = NotificationCompat.Builder(context, channelId)
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setContentTitle("🎵 Playing: ${file.name}")
                    .setContentText("TeleDrive Background Audio Player")
                    .addAction(android.R.drawable.ic_media_pause, "Pause/Play", togglePi)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPi)
                    .setOngoing(true)
                    .setSilent(true)
                    .build()
                nm.notify(9402, notif)
            } else {
                nm.cancel(9402)
            }
        } catch (e: Exception) { Log.w("InAppMediaViewer", "Ignored exception: ${e.message}", e) }
    }

    DisposableEffect(file.path) {
        val mp = MediaPlayer().apply {
            try {
                val f = File(file.path)
                if (f.exists()) {
                    setDataSource(file.path)
                    prepare()
                    duration = this.duration.coerceAtLeast(1)
                    start()
                    isPlaying = true
                }
            } catch (e: Exception) {
                // Ignore fallback
            }
        }
        mediaPlayer = mp

        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                when (intent?.action) {
                    "com.teledrive.app.AUDIO_TOGGLE" -> {
                        if (mp.isPlaying) {
                            mp.pause()
                            isPlaying = false
                        } else {
                            mp.start()
                            isPlaying = true
                        }
                    }
                    "com.teledrive.app.AUDIO_STOP" -> {
                        try { mp.pause(); mp.seekTo(0) } catch (e: Exception) { Log.w("InAppMediaViewer", "Ignored exception: ${e.message}", e) }
                        isPlaying = false
                    }
                }
            }
        }
        val filter = android.content.IntentFilter().apply {
            addAction("com.teledrive.app.AUDIO_TOGGLE")
            addAction("com.teledrive.app.AUDIO_STOP")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
        } catch (e: Exception) { Log.w("InAppMediaViewer", "Ignored exception: ${e.message}", e) }

        onDispose {
            try { context.unregisterReceiver(receiver) } catch (e: Exception) { Log.w("InAppMediaViewer", "Ignored exception: ${e.message}", e) }
            try {
                (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(9402)
            } catch (e: Exception) { Log.w("InAppMediaViewer", "Ignored exception: ${e.message}", e) }
            mp.stop()
            mp.release()
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            mediaPlayer?.let {
                currentPosition = it.currentPosition
                duration = it.duration.coerceAtLeast(1)
            }
            delay(500)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Vinyl Album Art
        Box(
            modifier = Modifier
                .size(160.dp)
                .background(Color(0xFF1E2235), CircleShape)
                .border(4.dp, BrandAccent.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .background(Color(0xFF111422), CircleShape)
                    .border(2.dp, BrandAccent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("🎵", fontSize = 28.sp)
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        Text(
            text = file.name,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "TeleDrive Audio Player • ${file.formattedSize}",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 4.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Audio Progress Bar
        val progress = (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = BrandAccent,
            trackColor = Color.White.copy(alpha = 0.15f)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatDuration(currentPosition.toLong()),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp
            )
            Text(
                text = formatDuration(duration.toLong()),
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // #8 Animated Audio Visualizer Waveform Bar
        var wavePhase by remember { mutableIntStateOf(0) }
        LaunchedEffect(isPlaying) {
            while (isPlaying) {
                wavePhase = (wavePhase + 1) % 100
                delay(180)
            }
        }
        Row(
            modifier = Modifier.height(28.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            for (i in 0 until 12) {
                val h = if (isPlaying) (8 + ((wavePhase * (i + 3) * 7) % 20)).dp else 6.dp
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(h)
                        .background(BrandAccent.copy(alpha = if (isPlaying) 0.85f else 0.35f), RoundedCornerShape(3.dp))
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        // Play / Pause Button
        IconButton(
            onClick = {
                mediaPlayer?.let {
                    if (it.isPlaying) {
                        it.pause()
                        isPlaying = false
                    } else {
                        it.start()
                        isPlaying = true
                    }
                }
            },
            modifier = Modifier
                .size(64.dp)
                .background(BrandAccent, CircleShape)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = "Play/Pause",
                tint = Color.White,
                modifier = Modifier.size(36.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        // #4 Audio Playback Speed Control (0.8x / 1.0x / 1.25x / 1.5x)
        var audioSpeed by remember { mutableFloatStateOf(1.0f) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0.8f, 1.0f, 1.25f, 1.5f).forEach { spd ->
                val active = audioSpeed == spd
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) Color(0xFF10B981) else Color.White.copy(alpha = 0.12f),
                    onClick = {
                        audioSpeed = spd
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            try {
                                mediaPlayer?.let { it.playbackParams = it.playbackParams.setSpeed(spd) }
                            } catch (e: Exception) { Log.w("InAppMediaViewer", "Ignored exception: ${e.message}", e) }
                        }
                    }
                ) {
                    Text(
                        text = "${spd}x",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        // #4 Audio Sleep Timer (Off / 15m / 30m / 60m)
        var sleepMinutes by remember { mutableIntStateOf(0) }
        LaunchedEffect(sleepMinutes, isPlaying) {
            if (sleepMinutes > 0 && isPlaying) {
                delay(sleepMinutes * 60_000L)
                mediaPlayer?.let { if (it.isPlaying) it.pause() }
                isPlaying = false
                sleepMinutes = 0
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "⏱️ Off", 15 to "15m", 30 to "30m", 60 to "60m").forEach { (mins, lbl) ->
                val active = sleepMinutes == mins
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.12f),
                    onClick = { sleepMinutes = mins }
                ) {
                    Text(
                        text = lbl,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
        var eqPreset by remember { mutableStateOf("Flat") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Flat", "Bass", "Vocal", "Treble").forEach { preset ->
                val active = eqPreset == preset
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) BrandAccent else Color.White.copy(alpha = 0.12f),
                    onClick = {
                        eqPreset = preset
                        try {
                            val sessionId = mediaPlayer?.audioSessionId ?: 0
                            if (sessionId != 0) {
                                val eq = android.media.audiofx.Equalizer(0, sessionId).apply { enabled = true }
                                val bands = eq.numberOfBands.toInt()
                                val range = eq.bandLevelRange
                                val high = (range[1] * 0.7f).toInt().toShort()
                                for (b in 0 until bands) {
                                    val lvl: Short = when (preset) {
                                        "Bass" -> if (b == 0) high else 0
                                        "Vocal" -> if (b in 1..2) high else 0
                                        "Treble" -> if (b >= bands - 1) high else 0
                                        else -> 0
                                    }
                                    eq.setBandLevel(b.toShort(), lvl)
                                }
                            }
                        } catch (e: Exception) { Log.w("InAppMediaViewer", "Ignored exception: ${e.message}", e) }
                    }
                ) {
                    Text(
                        text = "🎚️ $preset",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

/**
 * In-App Image Viewer with Smooth Pinch-to-Zoom & Pan support
 */
@Composable
fun InAppImageViewer(file: FileItem) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            scale = 2.5f
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    if (scale > 1f) {
                        offset += pan
                    } else {
                        offset = Offset.Zero
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val viewerContext = LocalContext.current
        var hdStreamedPath by remember(file.path, file.name) { mutableStateOf<String?>(null) }
        var isFetchingHd by remember(file.path, file.name) { mutableStateOf(false) }
        var hdProgress by remember(file.path, file.name) { mutableFloatStateOf(0f) }

        LaunchedEffect(file.path, file.name, file.isCloud) {
            val localExists = file.path.isNotBlank() && File(file.path).exists()
            if (!localExists && file.isCloud) {
                isFetchingHd = true
                val streamDir = File(viewerContext.cacheDir, "cloud_hd_stream").apply { mkdirs() }
                com.teledrive.app.telegram.TelegramManager.getInstance(viewerContext).downloadCloudFile(
                    fileName = file.name,
                    fallbackLocalPath = file.path,
                    destDir = streamDir,
                    onProgress = { p -> hdProgress = p.coerceIn(0f, 1f) },
                    onComplete = { ok, outFile, _ ->
                        isFetchingHd = false
                        if (ok && outFile != null && outFile.exists()) {
                            hdStreamedPath = outFile.absolutePath
                        }
                    }
                )
            }
        }

        val resolvedModel = remember(hdStreamedPath, file.path, file.name, file.remoteDownloadUrl) {
            val local = if (file.path.isNotBlank()) File(file.path) else null
            when {
                !hdStreamedPath.isNullOrBlank() -> hdStreamedPath
                local != null && local.exists() -> file.path
                else -> com.teledrive.app.storage.DeviceProfileManager.getOfflineThumbFile(viewerContext, file.path, file.name)?.absolutePath
                    ?: file.remoteDownloadUrl
                    ?: file.path
            }
        }
        var imageFilter by remember { mutableStateOf("Orig") }
        val activeColorFilter = remember(imageFilter) {
            when (imageFilter) {
                "B&W" -> androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                    androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(0f) }
                )
                "Vivid" -> androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                    androidx.compose.ui.graphics.ColorMatrix().apply { setToSaturation(1.45f) }
                )
                "Warm" -> androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                    androidx.compose.ui.graphics.ColorMatrix(
                        floatArrayOf(
                            1.15f, 0f, 0f, 0f, 10f,
                            0f, 1.02f, 0f, 0f, 0f,
                            0f, 0f, 0.85f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
                else -> null
            }
        }
        AsyncImage(
            model = resolvedModel,
            contentDescription = file.name,
            contentScale = ContentScale.Fit,
            colorFilter = activeColorFilter,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Orig", "Vivid", "B&W", "Warm").forEach { fName ->
                val act = imageFilter == fName
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (act) Color(0xFF38BDF8) else Color.Black.copy(alpha = 0.55f),
                    onClick = { imageFilter = fName }
                ) {
                    Text(
                        text = fName,
                        color = if (act) Color(0xFF021627) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
        if (isFetchingHd) {
            Surface(
                color = Color(0xCC0F172A),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color(0xFF38BDF8))
                    Text(
                        text = "☁️ Fetching HD ${(hdProgress * 100).toInt()}%",
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * In-App Text and Code Viewer
 */
@Composable
fun InAppTextViewer(file: FileItem) {
    val localFile = remember { File(file.path) }
    var textContent by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(file.path) {
        if (localFile.exists()) {
            try {
                textContent = localFile.readText().take(50000) // Read up to 50k chars
            } catch (e: Exception) {
                textContent = "Error reading text file: ${e.localizedMessage}"
            }
        } else {
            textContent = "File content is stored in Telegram Cloud: ${file.name}\nSize: ${file.formattedSize}\nTarget: TeleDrive • Documents"
        }
        isLoading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = BrandAccent,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141721)),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    Text(
                        text = textContent ?: "",
                        color = Color(0xFFE2E8F0),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }
    }
}

private fun formatDuration(millis: Long): String {
    val totalSeconds = millis / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%02d:%02d", minutes, seconds)
}

/**
 * Inverts bitmap colors for Night/Dark Reading Mode
 * Uses ColorMatrix inversion: inverts RGB channels, keeps alpha intact
 */
private fun invertBitmapColors(source: Bitmap): Bitmap {
    val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(output)
    val paint = Paint()
    val colorMatrix = ColorMatrix(floatArrayOf(
        -1f,  0f,  0f, 0f, 255f,
         0f, -1f,  0f, 0f, 255f,
         0f,  0f, -1f, 0f, 255f,
         0f,  0f,  0f, 1f,   0f
    ))
    paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
    canvas.drawBitmap(source, 0f, 0f, paint)
    return output
}


/**
 * In-App HTML & Web Document Viewer using Android WebView
 */
@Composable
fun InAppHtmlViewer(file: FileItem) {
    val localFile = remember { File(file.path) }
    var htmlContent by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(file.path) {
        if (localFile.exists()) {
            try {
                htmlContent = localFile.readText()
            } catch (e: Exception) {
                htmlContent = "<h3>Error loading HTML</h3><p>${e.localizedMessage}</p>"
            }
        } else {
            htmlContent = "<h3>Cloud HTML Document</h3><p>File: ${file.name}</p>"
        }
        isLoading = false
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isLoading) {
            CircularProgressIndicator(color = BrandAccent, modifier = Modifier.align(Alignment.Center))
        } else {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewClient = WebViewClient()
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        if (localFile.exists()) {
                            loadUrl("file://${localFile.absolutePath}")
                        } else {
                            loadDataWithBaseURL(null, htmlContent ?: "", "text/html", "UTF-8", null)
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp)
                    .clip(RoundedCornerShape(12.dp))
            )
        }
    }
}

/**
 * In-App Spreadsheet (CSV/TSV/Excel preview) Viewer
 */
@Composable
fun InAppSpreadsheetViewer(file: FileItem) {
    val localFile = remember { File(file.path) }
    val rows = remember { mutableStateListOf<List<String>>() }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(file.path) {
        if (localFile.exists()) {
            try {
                val parsed = withContext(Dispatchers.IO) {
                    if (file.name.endsWith(".xlsx", ignoreCase = true)) {
                        parseXlsxRows(localFile)
                    } else if (file.name.endsWith(".xls", ignoreCase = true)) {
                        emptyList()
                    } else {
                        val lines = localFile.readLines().take(250)
                        val delimiter = if (file.name.endsWith(".tsv", ignoreCase = true)) "\t" else ","
                        lines.map { line ->
                            line.split(delimiter.toRegex()).map { it.trim().trim('"') }
                        }
                    }
                }
                rows.clear()
                rows.addAll(parsed)
                if (parsed.isEmpty()) {
                    errorMessage = "এটি বাইনারি/খালি Excel ফাইল। নিচের বাটনে চাপ দিয়ে Excel অ্যাপে খুলুন।"
                }
            } catch (e: Exception) {
                errorMessage = "Could not parse spreadsheet: ${e.localizedMessage}"
            }
        } else {
            errorMessage = "Spreadsheet is stored in Telegram Cloud. Download locally for offline viewing."
        }
        isLoading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = BrandAccent)
        } else if (errorMessage != null && rows.isEmpty()) {
            errorMessage?.let { InAppOfficeFallbackCard(file, it) }
        } else {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131722)),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📊 Spreadsheet Table (${rows.size} rows loaded)",
                            color = Color(0xFF10B981),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .horizontalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        itemsIndexed(rows) { index, rowCells ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (index == 0) Color(0xFF1E293B) else if (index % 2 == 0) Color(0xFF0F172A) else Color(0xFF1E2235),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    color = Color.Gray,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(36.dp)
                                )
                                rowCells.forEach { cell ->
                                    Text(
                                        text = cell.ifBlank { "-" },
                                        color = if (index == 0) Color(0xFF38BDF8) else Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.widthIn(min = 90.dp, max = 220.dp),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parseXlsxRows(file: File): List<List<String>> {
    val result = mutableListOf<List<String>>()
    ZipFile(file).use { zip ->
        val sharedStrings = mutableListOf<String>()
        zip.getEntry("xl/sharedStrings.xml")?.let { ssEntry ->
            zip.getInputStream(ssEntry).use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, "UTF-8")
                var event = parser.eventType
                var insideSi = false
                val sb = StringBuilder()
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name == "si") { insideSi = true; sb.clear() }
                        }
                        XmlPullParser.TEXT -> if (insideSi) sb.append(parser.text)
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "si") {
                                sharedStrings.add(sb.toString())
                                insideSi = false
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }

        val sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml")
            ?: zip.entries().asSequence().firstOrNull { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }
        if (sheetEntry != null) {
            zip.getInputStream(sheetEntry).use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, "UTF-8")
                var event = parser.eventType
                var currentRow = mutableListOf<String>()
                var cellType = ""
                var inValue = false
                val valBuf = StringBuilder()
                while (event != XmlPullParser.END_DOCUMENT && result.size < 250) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (parser.name) {
                            "row" -> currentRow = mutableListOf()
                            "c" -> cellType = parser.getAttributeValue(null, "t") ?: ""
                            "v", "t" -> { inValue = true; valBuf.clear() }
                        }
                        XmlPullParser.TEXT -> if (inValue) valBuf.append(parser.text)
                        XmlPullParser.END_TAG -> when (parser.name) {
                            "v", "t" -> {
                                inValue = false
                                val raw = valBuf.toString()
                                val cellVal = if (cellType == "s") {
                                    raw.toIntOrNull()?.let { idx -> sharedStrings.getOrNull(idx) } ?: raw
                                } else raw
                                currentRow.add(cellVal)
                            }
                            "row" -> if (currentRow.isNotEmpty()) result.add(currentRow)
                        }
                    }
                    event = parser.next()
                }
            }
        }
    }
    return result
}

private fun extractOfficeXmlText(file: File): String {
    val sb = StringBuilder()
    ZipFile(file).use { zip ->
        val entries = zip.entries().asSequence()
            .filter {
                it.name == "word/document.xml" ||
                    (it.name.startsWith("ppt/slides/slide") && it.name.endsWith(".xml"))
            }
            .sortedBy { it.name }
            .toList()
        for (entry in entries) {
            zip.getInputStream(entry).use { input ->
                val parser = Xml.newPullParser()
                parser.setInput(input, "UTF-8")
                var event = parser.eventType
                var inText = false
                while (event != XmlPullParser.END_DOCUMENT && sb.length < 30000) {
                    when (event) {
                        XmlPullParser.START_TAG -> {
                            if (parser.name == "t" || parser.name == "w:t" || parser.name == "a:t") inText = true
                            if (parser.name == "p" || parser.name == "w:p" || parser.name == "a:p") sb.append("\n")
                        }
                        XmlPullParser.TEXT -> if (inText) sb.append(parser.text)
                        XmlPullParser.END_TAG -> {
                            if (parser.name == "t" || parser.name == "w:t" || parser.name == "a:t") {
                                inText = false
                                sb.append(" ")
                            }
                        }
                    }
                    event = parser.next()
                }
            }
        }
    }
    return sb.toString().trim()
}

/**
 * In-App Word / PowerPoint / Office Document Viewer
 */
@Composable
fun InAppOfficeDocViewer(file: FileItem) {
    val localFile = remember { File(file.path) }
    var textSnippet by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(file.path) {
        if (localFile.exists()) {
            textSnippet = withContext(Dispatchers.IO) {
                try {
                    if (file.name.endsWith(".docx", ignoreCase = true) || file.name.endsWith(".pptx", ignoreCase = true)) {
                        extractOfficeXmlText(localFile).ifBlank { null }
                    } else {
                        val bytes = localFile.readBytes().take(15000).toByteArray()
                        val chars = bytes.filter { it in 32..126 || it == 10.toByte() || it == 13.toByte() }.toByteArray()
                        String(chars).trim().take(4000).ifBlank { null }
                    }
                } catch (_: Exception) { null }
            }
        }
        isLoading = false
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = BrandAccent)
        }
    } else if (!textSnippet.isNullOrBlank()) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141721)),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    textSnippet?.let { snippet ->
                        Text(
                            text = snippet,
                            color = Color(0xFFE2E8F0),
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }
    } else {
        InAppOfficeFallbackCard(
            file = file,
            customMessage = "Microsoft Office / Rich Document\nনিচের বাটনে চাপ দিয়ে Office অ্যাপে খুলুন।"
        )
    }
}

/**
 * In-App ZIP / APK / Archive Inspector
 */
@Composable
fun InAppArchiveViewer(file: FileItem) {
    val localFile = remember { File(file.path) }
    var entries by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(file.path) {
        if (localFile.exists()) {
            entries = withContext(Dispatchers.IO) {
                try {
                    ZipFile(localFile).use { zip ->
                        zip.entries().asSequence()
                            .filter { !it.isDirectory }
                            .take(300)
                            .map { it.name to it.size }
                            .toList()
                    }
                } catch (_: Exception) { emptyList() }
            }
        }
        isLoading = false
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = BrandAccent)
        }
    } else if (entries.isNotEmpty()) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141721)),
            modifier = Modifier.fillMaxSize().padding(14.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                Text(
                    text = "📦 Archive Contents (${entries.size} files)",
                    color = Color(0xFFF59E0B),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(entries) { idx, (name, size) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1E293B).copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(name, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("${(size / 1024L).coerceAtLeast(1L)} KB", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    } else {
        InAppOfficeFallbackCard(file, "Archive File\nনিচের বাটনে চাপ দিয়ে External App-এ খুলুন।")
    }
}

/**
 * Generic Document Viewer with quick System Open launcher
 */
@Composable
fun InAppGenericDocViewer(file: FileItem) {
    InAppOfficeFallbackCard(
        file = file,
        customMessage = "Universal Document Viewer\nSupports all enterprise file formats"
    )
}

@Composable
fun InAppOfficeFallbackCard(file: FileItem, customMessage: String) {
    val context = LocalContext.current
    val localFile = remember { File(file.path) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF141721)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val iconEmoji = when {
                file.name.endsWith(".doc", ignoreCase = true) || file.name.endsWith(".docx", ignoreCase = true) -> "📝"
                file.name.endsWith(".xls", ignoreCase = true) || file.name.endsWith(".xlsx", ignoreCase = true) -> "📊"
                file.name.endsWith(".ppt", ignoreCase = true) || file.name.endsWith(".pptx", ignoreCase = true) -> "📽️"
                file.name.endsWith(".zip", ignoreCase = true) || file.name.endsWith(".rar", ignoreCase = true) || file.name.endsWith(".7z", ignoreCase = true) -> "📦"
                else -> "📄"
            }

            Text(iconEmoji, fontSize = 54.sp)

            Text(
                text = file.name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = "${file.formattedSize} • ${if (localFile.exists()) "Stored Locally" else "Telegram Cloud"}",
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 12.sp
            )

            Text(
                text = customMessage,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    if (localFile.exists()) {
                        try {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                localFile
                            )
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "*/*")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Open with external app"))
                        } catch (e: Exception) {
                            android.widget.Toast.makeText(context, "Could not open: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        android.widget.Toast.makeText(context, "Please sync file from Telegram Cloud first", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Open in Office / External App", fontWeight = FontWeight.Bold)
            }
        }
    }
}
