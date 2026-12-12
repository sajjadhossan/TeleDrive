package com.teledrive.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.valentinilk.shimmer.shimmer
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors

/**
 * Spring-animated bounce feedback on click for premium UX tactile response
 */
fun Modifier.bounceClick(scaleDown: Float = 0.95f) = composed {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    var buttonState by remember { mutableStateOf(ButtonState.Idle) }
    val scale by animateFloatAsState(
        targetValue = if (buttonState == ButtonState.Pressed) scaleDown else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "bounceScale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(buttonState) {
            awaitPointerEventScope {
                buttonState = if (buttonState == ButtonState.Pressed) {
                    waitForUpOrCancellation()
                    ButtonState.Idle
                } else {
                    awaitFirstDown(false)
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    ButtonState.Pressed
                }
            }
        }
}

private enum class ButtonState { Pressed, Idle }

@Composable
fun ShimmerLoadingItem(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shimmer()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(MaterialTheme.telefyColors.skeleton, MaterialTheme.shapes.small)
        )
        Spacer(modifier = Modifier.width(MaterialTheme.spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(14.dp)
                    .background(MaterialTheme.telefyColors.skeleton, MaterialTheme.shapes.extraSmall)
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.3f)
                    .height(10.dp)
                    .background(MaterialTheme.telefyColors.skeleton, MaterialTheme.shapes.extraSmall)
            )
        }
    }
}

@Composable
fun StorageOverviewCard(
    title: String,
    usedText: String,
    totalText: String,
    progress: Float,
    trailingContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = MaterialTheme.spacing.sm)
            .bounceClick(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(modifier = Modifier.padding(MaterialTheme.spacing.lg)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.xxs))
                    Text(
                        "$usedText / $totalText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (trailingContent != null) {
                    trailingContent()
                }
            }
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.md))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(MaterialTheme.shapes.extraSmall),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileListItem(
    file: FileItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activeUploads by TransferManager.activeUploads.collectAsState()
    val backedUpSet by TransferManager.backedUpSet.collectAsState()
    val isUploading = activeUploads.containsKey(file.path)
    val uploadProgress = activeUploads[file.path] ?: 0f
    val isBackedUp = file.isCloud || backedUpSet.contains(file.path) || backedUpSet.contains(file.id)
    var showDetails by remember { mutableStateOf(false) }
    val extBadge = remember(file.name) { file.name.substringAfterLast('.', "").uppercase().ifBlank { file.type.name } }
    val dateText = remember(file.lastModified) {
        if (file.lastModified > 0L) java.text.SimpleDateFormat("dd MMM yy", java.util.Locale.getDefault()).format(java.util.Date(file.lastModified))
        else ""
    }

    val icon = when (file.type) {
        FileType.FOLDER -> "📁"
        FileType.IMAGE -> "🖼️"
        FileType.VIDEO -> "🎬"
        FileType.AUDIO -> "🎵"
        FileType.DOCUMENT -> "📄"
        FileType.ARCHIVE -> "📦"
        FileType.APK -> "🤖"
        FileType.OTHER -> "📎"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else Color.Transparent
            )
            .bounceClick()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Multi-select Checkbox Tick
        if (isSelectionMode && !file.isDirectory) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        androidx.compose.foundation.shape.CircleShape
                    )
                    .border(
                        1.5.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        androidx.compose.foundation.shape.CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center
        ) {
            when (file.type) {
                FileType.IMAGE -> {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(file.path).size(240).crossfade(true).build(),
                        contentDescription = file.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                FileType.VIDEO -> {
                    RealVideoThumbnail(
                        pathOrUri = file.path,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .background(Color.Black.copy(alpha = 0.6f), androidx.compose.foundation.shape.CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                    }
                }
                FileType.AUDIO -> {
                    RealAudioThumbnail(
                        pathOrUri = file.path,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    val (vec, tintCol) = when (file.type) {
                        FileType.FOLDER -> Icons.Rounded.Folder to MaterialTheme.telefyColors.info
                        FileType.DOCUMENT -> Icons.Rounded.PictureAsPdf to MaterialTheme.telefyColors.danger
                        FileType.ARCHIVE -> Icons.Rounded.FolderZip to MaterialTheme.telefyColors.warning
                        FileType.APK -> Icons.Rounded.Android to MaterialTheme.telefyColors.success
                        else -> Icons.AutoMirrored.Rounded.InsertDriveFile to MaterialTheme.colorScheme.primary
                    }
                    Icon(vec, contentDescription = null, tint = tintCol, modifier = Modifier.size(24.dp))
                }
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.xxs))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val metaParts = listOfNotNull(
                    file.formattedSize.takeIf { it.isNotBlank() },
                    extBadge,
                    dateText.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                Text(
                    text = metaParts,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isUploading) {
                    Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
                    Text(
                        text = "• ${(uploadProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (isBackedUp) {
                    Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
                    Text(
                        text = "• ☁️✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.telefyColors.success,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (!file.isDirectory) {
            IconButton(
                onClick = { showDetails = true },
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        // Action icon button
        if (isUploading) {
            CircularProgressIndicator(
                progress = { uploadProgress },
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.5.dp,
                color = MaterialTheme.colorScheme.primary
            )
        } else if (file.isCloud) {
            IconButton(
                onClick = {
                    TransferManager.startDownload(context, file)
                },
                modifier = Modifier.size(36.dp)
            ) {
                Text("⬇️", fontSize = 16.sp)
            }
        } else if (!file.isDirectory && !isBackedUp) {
            IconButton(
                onClick = {
                    val parentFolder = java.io.File(file.path).parentFile?.name?.takeIf { it.isNotBlank() } ?: "Documents"
                    TransferManager.startUpload(context, file, targetFolderName = parentFolder)
                },
                modifier = Modifier.size(36.dp)
            ) {
                Text("☁️↑", fontSize = 16.sp)
            }
        }
    }

    if (showDetails) {
        FileDetailsDialog(file = file, onDismiss = { showDetails = false })
    }
}

@Composable
fun StoragePermissionCard(
    onGrantPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(MaterialTheme.spacing.lg)
            .bounceClick(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(MaterialTheme.spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text("📁", fontSize = 28.sp)
            }
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.md))
            Text("Storage Permission Needed", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.xs))
            Text(
                "TeleDrive needs permission to scan and display your photos, videos, and folders.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.lg))
            Button(
                onClick = onGrantPermission,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Grant Storage Permission", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
