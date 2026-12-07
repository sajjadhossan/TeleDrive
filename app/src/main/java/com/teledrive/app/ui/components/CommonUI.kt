package com.teledrive.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.teledrive.app.ui.theme.SuccessGreen
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SurfaceDark
import com.teledrive.app.ui.theme.TextSecondary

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
                .background(Color(0xFF24366A), RoundedCornerShape(12.dp))
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .height(14.dp)
                    .background(Color(0xFF24366A), RoundedCornerShape(4.dp))
            )
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.3f)
                    .height(10.dp)
                    .background(Color(0xFF24366A), RoundedCornerShape(4.dp))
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
            .padding(vertical = 8.dp)
            .bounceClick(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
        border = androidx.compose.foundation.BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("$usedText / $totalText", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
                if (trailingContent != null) {
                    trailingContent()
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = BrandAccent,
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
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isSelected) BrandAccent.copy(alpha = 0.12f) else Color.Transparent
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
                        if (isSelected) Color(0xFF4285F4) else Color.Transparent,
                        androidx.compose.foundation.shape.CircleShape
                    )
                    .border(
                        1.5.dp,
                        if (isSelected) Color(0xFF4285F4) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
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
                .clip(RoundedCornerShape(12.dp))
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
                        FileType.FOLDER -> Icons.Rounded.Folder to Color(0xFF3B82F6)
                        FileType.DOCUMENT -> Icons.Rounded.PictureAsPdf to Color(0xFFEF4444)
                        FileType.ARCHIVE -> Icons.Rounded.FolderZip to Color(0xFFF59E0B)
                        FileType.APK -> Icons.Rounded.Android to Color(0xFF10B981)
                        else -> Icons.AutoMirrored.Rounded.InsertDriveFile to BrandAccent
                    }
                    Icon(vec, contentDescription = null, tint = tintCol, modifier = Modifier.size(24.dp))
                }
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val metaParts = listOfNotNull(
                    file.formattedSize.takeIf { it.isNotBlank() },
                    extBadge,
                    dateText.takeIf { it.isNotBlank() }
                ).joinToString(" • ")
                Text(
                    text = metaParts,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isUploading) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "• ${(uploadProgress * 100).toInt()}%",
                        color = BrandAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (isBackedUp) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "• ☁️✓",
                        color = SuccessGreen,
                        fontSize = 11.sp,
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
                color = BrandAccent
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
            .padding(16.dp)
            .bounceClick(),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF1E295A)),
                contentAlignment = Alignment.Center
            ) {
                Text("📁", fontSize = 28.sp)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("Storage Permission Needed", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "TeleDrive needs permission to scan and display your photos, videos, and folders.",
                color = TextSecondary,
                fontSize = 12.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onGrantPermission,
                colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Grant Storage Permission", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
