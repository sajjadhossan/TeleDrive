package com.teledrive.app.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File

/**
 * AsyncImage with a candidate fallback chain and a visible error placeholder.
 *
 * Tries [uriString] first (content:// or file:// Uri), then [filePath] if the file
 * exists, then [fallbackThumbPath] if it exists. When every candidate fails a
 * broken-image icon is shown instead of an invisible blank box.
 */
@Composable
fun SmartMediaThumb(
    uriString: String,
    filePath: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
    fallbackThumbPath: String? = null,
    requestedSizePx: Int? = null
) {
    val context = LocalContext.current
    val candidates = remember(uriString, filePath, fallbackThumbPath) {
        buildList {
            if (uriString.isNotBlank()) add(uriString)
            if (filePath.isNotBlank() && File(filePath).exists()) add(filePath)
            if (!fallbackThumbPath.isNullOrBlank() && File(fallbackThumbPath).exists()) add(fallbackThumbPath)
        }
    }
    var candidateIndex by remember(candidates) { mutableIntStateOf(0) }
    var exhausted by remember(candidates) { mutableStateOf(candidates.isEmpty()) }
    val fallbackBg = MaterialTheme.colorScheme.surfaceVariant
    val current = candidates.getOrNull(candidateIndex)

    if (exhausted || current == null) {
        Box(modifier = modifier.background(fallbackBg), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.BrokenImage,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        val model = remember(current, requestedSizePx) {
            val data: Any = if (current.contains("://")) Uri.parse(current) else File(current)
            ImageRequest.Builder(context)
                .data(data)
                .crossfade(true)
                .apply { if (requestedSizePx != null) size(requestedSizePx) }
                .build()
        }
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
            placeholder = ColorPainter(fallbackBg),
            onError = {
                if (candidateIndex < candidates.lastIndex) candidateIndex++ else exhausted = true
            },
            onSuccess = { exhausted = false }
        )
    }
}
