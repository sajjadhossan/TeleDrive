package com.teledrive.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.TransferState
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen

@Composable
fun TransferHubDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val taskQueue by TransferManager.taskQueue.collectAsState()
    val activeDownloads by TransferManager.activeDownloads.collectAsState()
    val bundleState by TransferManager.bundleDownloadState.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Active, 1=Queued, 2=Done, 3=Failed
    var searchQuery by remember { mutableStateOf("") }

    val activeTasks = remember(taskQueue, searchQuery) {
        taskQueue.filter { it.state == TransferState.UPLOADING && (searchQuery.isBlank() || it.fileItem.name.contains(searchQuery, ignoreCase = true)) }
    }
    val queuedTasks = remember(taskQueue, searchQuery) {
        taskQueue.filter { it.state == TransferState.PENDING && (searchQuery.isBlank() || it.fileItem.name.contains(searchQuery, ignoreCase = true)) }
    }
    val doneTasks = remember(taskQueue, searchQuery) {
        taskQueue.filter { it.state == TransferState.COMPLETED && (searchQuery.isBlank() || it.fileItem.name.contains(searchQuery, ignoreCase = true)) }
    }
    val failedTasks = remember(taskQueue, searchQuery) {
        taskQueue.filter { it.state == TransferState.FAILED && (searchQuery.isBlank() || it.fileItem.name.contains(searchQuery, ignoreCase = true)) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF141824)),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            modifier = Modifier.fillMaxWidth(0.94f).fillMaxHeight(0.84f)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "⚡ Transfer Hub",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        )
                        Text(
                            text = "${activeTasks.size} চলমান • ${queuedTasks.size} কিউতে • ${doneTasks.size} সম্পন্ন",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val isPaused by TransferManager.isQueuePaused.collectAsState()
                        if (activeTasks.isNotEmpty() || queuedTasks.isNotEmpty() || isPaused) {
                            TextButton(onClick = {
                                if (isPaused) TransferManager.resumeAllQueue(context)
                                else TransferManager.pauseAllQueue()
                            }) {
                                Text(
                                    text = if (isPaused) "▶️ Resume" else "⏸️ Pause",
                                    color = if (isPaused) Color(0xFF10B981) else Color(0xFFF59E0B),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (failedTasks.isNotEmpty()) {
                            TextButton(onClick = { TransferManager.retryFailedTasks(context) }) {
                                Text("Retry (${failedTasks.size})", color = BrandAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = {
                                try {
                                    val logText = buildString {
                                        appendLine("=== TeleDrive Failed Uploads Log ===")
                                        failedTasks.forEach { t ->
                                            appendLine("${t.fileItem.name} | Error: ${t.error ?: "Unknown"}")
                                        }
                                    }
                                    val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                    dir.mkdirs()
                                    val out = java.io.File(dir, "TeleDrive_FailedLog_${System.currentTimeMillis()}.txt")
                                    out.writeText(logText)
                                    android.widget.Toast.makeText(context, "📄 Log saved: ${out.name}", android.widget.Toast.LENGTH_LONG).show()
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(context, "Log error: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Text("📄 Log", color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (doneTasks.isNotEmpty()) {
                            TextButton(onClick = { TransferManager.clearCompletedTasks() }) {
                                Text("🧹 Clear (${doneTasks.size})", color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.Gray)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search queue files...", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = BrandAccent,
                        unfocusedBorderColor = Color(0xFF334155)
                    )
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (bundleState.isRunning) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0EA5E9).copy(alpha = 0.14f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("📦 Bundle: ${bundleState.completedFiles}/${bundleState.totalFiles} • ${bundleState.speedText}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            LinearProgressIndicator(
                                progress = { bundleState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                color = Color(0xFF38BDF8)
                            )
                        }
                    }
                }

                // Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "Active (${activeTasks.size + activeDownloads.size})",
                        "Queued (${queuedTasks.size})",
                        "Done (${doneTasks.size})",
                        "Failed (${failedTasks.size})"
                    ).forEachIndexed { idx, label ->
                        val selected = selectedTab == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) BrandAccent else Color(0xFF1E293B),
                            modifier = Modifier.weight(1f).clickable { selectedTab = idx }
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.White else Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                val shownTasks = when (selectedTab) {
                    0 -> activeTasks
                    1 -> queuedTasks
                    2 -> doneTasks
                    else -> failedTasks
                }

                if (shownTasks.isEmpty() && !(selectedTab == 0 && activeDownloads.isNotEmpty())) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("এই ট্যাবে কোনো ট্রান্সফার নেই", color = Color.Gray, fontSize = 12.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (selectedTab == 0 && activeDownloads.isNotEmpty()) {
                            items(activeDownloads.entries.toList(), key = { "dl_${it.key}" }) { (id, prog) ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("⬇️ ডাউনলোড: $id", color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                            Text("${(prog * 100).toInt()}%", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(progress = { prog.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(4.dp), color = Color(0xFF38BDF8))
                                    }
                                }
                            }
                        }

                        items(shownTasks, key = { "${it.state}_${it.fileItem.path.ifBlank { it.fileItem.id }}" }) { task ->
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
                            ) {
                                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = task.fileItem.name,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = when (task.state) {
                                                    TransferState.UPLOADING -> "${(task.progress * 100).toInt()}% • ${task.formattedSpeed} → ${task.targetFolderName}"
                                                    TransferState.PENDING -> "অপেক্ষমাণ → ${task.targetFolderName}"
                                                    TransferState.COMPLETED -> "✅ সম্পন্ন → ${task.targetFolderName}"
                                                    TransferState.FAILED -> "❌ ${task.error ?: "ব্যর্থ"}"
                                                },
                                                color = when (task.state) {
                                                    TransferState.COMPLETED -> SuccessGreen
                                                    TransferState.FAILED -> Color(0xFFEF4444)
                                                    TransferState.UPLOADING -> Color(0xFF38BDF8)
                                                    else -> Color(0xFF94A3B8)
                                                },
                                                fontSize = 10.5.sp
                                            )
                                        }
                                        if (task.state == TransferState.UPLOADING || task.state == TransferState.PENDING) {
                                            IconButton(
                                                onClick = { TransferManager.cancelUpload(task.fileItem.path.ifBlank { task.fileItem.id }) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = Color.Gray, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                    if (task.state == TransferState.UPLOADING) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { task.progress.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                            color = BrandAccent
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
}
