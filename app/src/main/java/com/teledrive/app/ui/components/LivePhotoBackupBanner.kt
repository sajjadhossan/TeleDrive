package com.teledrive.app.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teledrive.app.storage.MediaItem
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.TransferState
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen

/**
 * LivePhotoBackupBanner — Google Photos / iCloud Masterpiece Cloud Sync Dashboard
 * Live real-time stats:
 * 1. Synchronizing / Active Queue: Pulsing glow, live progress %, speed (MB/s), file countdown
 * 2. Unbacked Photos Available: Amber/Cyan reminder with 1-tap "Start Full Photo Backup"
 * 3. All Up to Date: Emerald green checkmark indicating 100% cloud sync
 */
@Composable
fun LivePhotoBackupBanner(
    allPhotos: List<MediaItem>,
    modifier: Modifier = Modifier,
    onViewQueueClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val backedUpSet by TransferManager.backedUpSet.collectAsState()
    val activeUploads by TransferManager.activeUploads.collectAsState()
    val taskQueue by TransferManager.taskQueue.collectAsState()

    val totalCount = allPhotos.size
    val backedUpCount = remember(allPhotos, backedUpSet) {
        allPhotos.count { backedUpSet.contains(it.path) || backedUpSet.contains(it.uriString) }
    }

    val activeTasks = remember(taskQueue) {
        taskQueue.filter { it.state == TransferState.UPLOADING || it.state == TransferState.PENDING }
    }
    val currentUploading = remember(activeTasks) {
        activeTasks.firstOrNull { it.state == TransferState.UPLOADING } ?: activeTasks.firstOrNull()
    }

    val isSyncing = activeTasks.isNotEmpty()
    val isAllBackedUp = totalCount > 0 && backedUpCount >= totalCount && !isSyncing
    val hasPendingToBackup = totalCount > backedUpCount && !isSyncing

    // Pulsing animation for active sync
    val infiniteTransition = rememberInfiniteTransition(label = "SyncPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "PulseAlpha"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(
                when {
                    isSyncing -> Modifier.border(
                        1.5.dp,
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF0284C7).copy(alpha = pulseAlpha),
                                Color(0xFF38BDF8).copy(alpha = pulseAlpha)
                            )
                        ),
                        RoundedCornerShape(16.dp)
                    )
                    hasPendingToBackup -> Modifier.border(
                        1.dp,
                        Color(0xFF38BDF8).copy(alpha = 0.35f),
                        RoundedCornerShape(16.dp)
                    )
                    else -> Modifier.border(
                        1.dp,
                        SuccessGreen.copy(alpha = 0.3f),
                        RoundedCornerShape(16.dp)
                    )
                }
            ),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isSyncing -> Color(0xFF0F172A).copy(alpha = 0.95f)
                hasPendingToBackup -> Color(0xFF1E2230)
                else -> Color(0xFF0D2818).copy(alpha = 0.75f)
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    // Status Icon Avatar
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSyncing -> Color(0xFF0284C7).copy(alpha = 0.25f)
                                    hasPendingToBackup -> Color(0xFF38BDF8).copy(alpha = 0.2f)
                                    else -> SuccessGreen.copy(alpha = 0.2f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isSyncing -> {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = Color(0xFF38BDF8),
                                    strokeWidth = 2.5.dp
                                )
                            }
                            hasPendingToBackup -> {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = "Upload Available",
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            else -> {
                                Icon(
                                    imageVector = Icons.Rounded.CloudDone,
                                    contentDescription = "All Synced",
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Text Details
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = when {
                                    isSyncing -> "ফটো ক্লাউড ব্যাকআপ হচ্ছে..."
                                    hasPendingToBackup -> "${totalCount - backedUpCount}টি নতুন ছবি বাকি আছে"
                                    else -> "সব ছবি সুরক্ষিত ব্যাকআপ হয়েছে ✓"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = when {
                                    isSyncing -> Color(0xFF38BDF8)
                                    hasPendingToBackup -> Color.White
                                    else -> SuccessGreen
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.height(2.dp))

                        Text(
                            text = when {
                                isSyncing -> {
                                    val currentProgressInt = ((currentUploading?.progress ?: 0f) * 100).toInt()
                                    val speedStr = currentUploading?.formattedSpeed ?: ""
                                    "${backedUpCount}/$totalCount সম্পন্ন • $speedStr • $currentProgressInt%"
                                }
                                hasPendingToBackup -> {
                                    "$backedUpCount/$totalCount টি ক্লাউডে • আনলিমিটেড ফ্রি স্টোরেজ"
                                }
                                else -> {
                                    "$totalCount টি ফটো ও ভিডিও • টেলিগ্রাম আনলিমিটেড ক্লাউড"
                                }
                            },
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Action CTA
                when {
                    isSyncing -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF0284C7).copy(alpha = 0.25f))
                                .clickable { onViewQueueClick?.invoke() }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${activeTasks.size} বাকি",
                                color = Color(0xFF38BDF8),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    hasPendingToBackup -> {
                        Button(
                            onClick = {
                                val queued = TransferManager.backupAllPendingFiles(context)
                                Toast.makeText(
                                    context,
                                    "🚀 $queued টি ছবি টেলিগ্রাম ক্লাউডে ব্যাকআপ শুরু হয়েছে!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(
                                Icons.Rounded.CloudUpload,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                "Start Backup",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(SuccessGreen.copy(alpha = 0.15f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Synced ☁️",
                                color = SuccessGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Live Linear Progress Bar when syncing
            AnimatedVisibility(
                visible = isSyncing,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    val batchProgress = if (totalCount > 0) {
                        (backedUpCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    LinearProgressIndicator(
                        progress = { batchProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF38BDF8),
                        trackColor = Color(0xFF1E293B)
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "বর্তমান আপলোড: ${currentUploading?.fileItem?.name?.take(22) ?: "..."}",
                            color = Color.Gray,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${(batchProgress * 100).toInt()}% সম্পন্ন",
                            color = Color(0xFF38BDF8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
