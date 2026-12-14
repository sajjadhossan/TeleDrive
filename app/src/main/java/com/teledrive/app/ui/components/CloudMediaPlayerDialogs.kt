package com.teledrive.app.ui.components

import android.util.Log
import android.graphics.Bitmap
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.model.FileItem
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.MediaThumbnailHelper
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@Composable
fun RealVideoThumbnail(
    pathOrUri: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bmp by remember(pathOrUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pathOrUri) {
        bmp = MediaThumbnailHelper.getVideoThumbnail(context, pathOrUri)
    }

    val videoBmp = bmp
    if (videoBmp != null) {
        Image(
            bitmap = videoBmp.asImageBitmap(),
            contentDescription = "Video Thumbnail",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        // Fallback to Coil VideoFrameDecoder for WebM/VP9/AV1/MKV & Scoped Storage URIs
        Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF0F172A), Color(0xFF1E293B)))
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Movie,
                contentDescription = null,
                tint = Color(0xFF38BDF8).copy(alpha = 0.55f),
                modifier = Modifier.size(32.dp)
            )
            coil.compose.AsyncImage(
                model = coil.request.ImageRequest.Builder(context)
                    .data(if (pathOrUri.startsWith("content://")) android.net.Uri.parse(pathOrUri) else java.io.File(pathOrUri))
                    .decoderFactory(coil.decode.VideoFrameDecoder.Factory())
                    .size(320)
                    .crossfade(true)
                    .build(),
                contentDescription = "Video Thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun RealAudioThumbnail(
    pathOrUri: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var bmp by remember(pathOrUri) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(pathOrUri) {
        bmp = MediaThumbnailHelper.getAudioAlbumArt(context, pathOrUri)
    }

    val audioBmp = bmp
    if (audioBmp != null) {
        Image(
            bitmap = audioBmp.asImageBitmap(),
            contentDescription = "Audio Cover",
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(
                Brush.linearGradient(listOf(Color(0xFF4C1D95), Color(0xFF7C3AED)))
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
fun InAppVideoPlayerBox(
    pathOrUri: String,
    modifier: Modifier = Modifier,
    autoPlay: Boolean = true
) {
    val context = LocalContext.current
    var isPrepared by remember(pathOrUri) { mutableStateOf(false) }
    var hasError by remember(pathOrUri) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (hasError) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(44.dp))
                Spacer(modifier = Modifier.height(10.dp))
                Text("ভিডিওটি প্লে করা যায়নি", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text("ফাইলটি ডাউনলোড করে আবার চেষ্টা করুন", color = Color.Gray, fontSize = 12.sp)
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        val parsedUri = if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("http")) {
                            Uri.parse(pathOrUri)
                        } else {
                            Uri.fromFile(File(pathOrUri))
                        }
                        setVideoURI(parsedUri)
                        setOnPreparedListener { mp ->
                            isPrepared = true
                            mp.isLooping = false
                            if (autoPlay) start()
                        }
                        setOnErrorListener { _, _, _ ->
                            hasError = true
                            true
                        }
                    }
                },
                update = { view ->
                    // Keep existing playback instance smooth
                },
                modifier = Modifier.fillMaxSize()
            )

            if (!isPrepared) {
                CircularProgressIndicator(color = Color(0xFF38BDF8), strokeWidth = 3.dp)
            }
        }
    }
}

@Composable
fun InAppVideoPlayerDialog(
    file: FileItem,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            InAppVideoPlayerBox(
                pathOrUri = file.path.ifBlank { file.id },
                modifier = Modifier.fillMaxSize()
            )

            // Sleek Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.8f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(38.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = file.name,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "TeleDrive Cloud Player • ${DeviceStorageManager.formatSize(file.sizeBytes)}",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InAppAudioPlayerDialog(
    file: FileItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var durationMs by remember { mutableIntStateOf(0) }
    var currentPosMs by remember { mutableIntStateOf(0) }
    var hasError by remember { mutableStateOf(false) }

    DisposableEffect(file.path) {
        val mp = MediaPlayer()
        try {
            val source = file.path.ifBlank { file.id }
            if (source.startsWith("content://")) {
                mp.setDataSource(context, Uri.parse(source))
            } else {
                mp.setDataSource(source)
            }
            mp.prepareAsync()
            mp.setOnPreparedListener {
                durationMs = it.duration.coerceAtLeast(1)
                it.start()
                isPlaying = true
            }
            mp.setOnCompletionListener {
                isPlaying = false
                currentPosMs = 0
            }
            mp.setOnErrorListener { _, _, _ ->
                hasError = true
                true
            }
            mediaPlayer = mp
        } catch (_: Exception) {
            hasError = true
        }

        onDispose {
            try {
                if (mp.isPlaying) mp.stop()
                mp.release()
            } catch (e: Exception) { Log.w("CloudMediaPlayerDialogs", "Ignored exception: ${e.message}", e) }
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            try {
                currentPosMs = mediaPlayer?.currentPosition ?: currentPosMs
            } catch (e: Exception) { Log.w("CloudMediaPlayerDialogs", "Ignored exception: ${e.message}", e) }
            delay(300)
        }
    }

    fun formatMs(ms: Int): String {
        val totalSec = (ms / 1000).coerceAtLeast(0)
        val min = totalSec / 60
        val sec = totalSec % 60
        return String.format(Locale.US, "%02d:%02d", min, sec)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "AudioPulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "Pulse"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(26.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF131624)),
            border = BorderStroke(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth(0.90f)
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🎵 Cloud Audio Player",
                        color = Color(0xFFA78BFA),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.Gray)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Glowing Music Disc
                Box(
                    modifier = Modifier
                        .size((96 * if (isPlaying) pulseScale else 1f).dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(Color(0xFF8B5CF6), Color(0xFF4C1D95))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = file.name,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (hasError) "অডিও লোড করা যায়নি" else "TeleDrive Cloud • ${DeviceStorageManager.formatSize(file.sizeBytes)}",
                    color = if (hasError) Color(0xFFEF4444) else Color(0xFF94A3B8),
                    fontSize = 11.sp
                )

                Spacer(modifier = Modifier.height(18.dp))

                Slider(
                    value = if (durationMs > 0) (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                    onValueChange = { frac ->
                        val target = (frac * durationMs).toInt()
                        currentPosMs = target
                        try {
                            mediaPlayer?.seekTo(target)
                        } catch (e: Exception) { Log.w("CloudMediaPlayerDialogs", "Ignored exception: ${e.message}", e) }
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFFA78BFA),
                        activeTrackColor = Color(0xFF8B5CF6),
                        inactiveTrackColor = Color(0xFF1E293B)
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatMs(currentPosMs), color = Color.Gray, fontSize = 11.sp)
                    Text(formatMs(durationMs), color = Color.Gray, fontSize = 11.sp)
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val target = (currentPosMs - 10000).coerceAtLeast(0)
                            currentPosMs = target
                            try { mediaPlayer?.seekTo(target) } catch (e: Exception) { Log.w("CloudMediaPlayerDialogs", "Ignored exception: ${e.message}", e) }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    ) {
                        Icon(Icons.Rounded.Replay10, contentDescription = "-10s", tint = Color.White)
                    }

                    IconButton(
                        onClick = {
                            try {
                                val mp = mediaPlayer
                                if (mp != null) {
                                    if (mp.isPlaying) {
                                        mp.pause()
                                        isPlaying = false
                                    } else {
                                        mp.start()
                                        isPlaying = true
                                    }
                                }
                            } catch (e: Exception) { Log.w("CloudMediaPlayerDialogs", "Ignored exception: ${e.message}", e) }
                        },
                        modifier = Modifier
                            .size(62.dp)
                            .background(Color(0xFF8B5CF6), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            val target = (currentPosMs + 10000).coerceAtMost(durationMs)
                            currentPosMs = target
                            try { mediaPlayer?.seekTo(target) } catch (e: Exception) { Log.w("CloudMediaPlayerDialogs", "Ignored exception: ${e.message}", e) }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .background(Color.White.copy(alpha = 0.08f), CircleShape)
                    ) {
                        Icon(Icons.Rounded.Forward10, contentDescription = "+10s", tint = Color.White)
                    }
                }
            }
        }
    }
}
