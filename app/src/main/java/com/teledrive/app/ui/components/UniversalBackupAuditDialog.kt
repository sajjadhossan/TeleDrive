package com.teledrive.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import com.teledrive.app.storage.CategoryBackupStat
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.FullDeviceBackupAudit
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen
import kotlinx.coroutines.launch

@Composable
fun UniversalBackupAuditDialog(
    audit: FullDeviceBackupAudit,
    onRefreshAudit: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedCategory by remember { mutableStateOf<CategoryBackupStat?>(null) }
    var searchInCategory by remember { mutableStateOf("") }
    var viewingFileDetail by remember { mutableStateOf<com.teledrive.app.model.FileItem?>(null) }
    var confirmRebackup by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = {
            if (selectedCategory != null) {
                selectedCategory = null
                searchInCategory = ""
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF161822)),
            border = BorderStroke(1.dp, Color(0xFF334155)),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f)
        ) {
            val cat = selectedCategory
            if (cat != null) {
                val activeUploads by TransferManager.activeUploads.collectAsState()
                val backedUpSet by TransferManager.backedUpSet.collectAsState()
                val livePending = remember(cat, backedUpSet, searchInCategory) {
                    cat.pendingFiles.filter { f ->
                        !backedUpSet.contains(f.path) &&
                            (searchInCategory.isBlank() || f.name.contains(searchInCategory, ignoreCase = true) || f.path.contains(searchInCategory, ignoreCase = true))
                    }
                }

                Column(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            IconButton(
                                onClick = {
                                    selectedCategory = null
                                    searchInCategory = ""
                                },
                                modifier = Modifier.size(34.dp).background(Color(0xFF202430), CircleShape)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${cat.emoji} ${cat.label}",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "বাকি আছে: ${livePending.size}টি ফাইল",
                                    color = Color(0xFFFBBF24),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    OutlinedTextField(
                        value = searchInCategory,
                        onValueChange = { searchInCategory = it },
                        placeholder = { Text("ফাইল বা ফোল্ডারের নাম খুঁজুন...", fontSize = 12.sp, color = Color.Gray) },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    if (livePending.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("✅ এই ক্যাটাগরির সব ফাইল ব্যাকআপ হয়ে গেছে!", color = SuccessGreen, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(livePending, key = { it.path.ifBlank { it.id } }) { pending ->
                                val isUploading = activeUploads.containsKey(pending.path)
                                val uploadPct = ((activeUploads[pending.path] ?: 0f) * 100).toInt()
                                val parentFolder = java.io.File(pending.path).parentFile?.name ?: cat.targetFolder
                                val ext = pending.name.substringAfterLast('.', "").uppercase().ifBlank { pending.type.name }

                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFF202430)),
                                    modifier = Modifier.fillMaxWidth().clickable { viewingFileDetail = pending }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pending.name,
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 12.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${DeviceStorageManager.formatSize(pending.sizeBytes)} • $ext • 📁 $parentFolder",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (isUploading) {
                                            Text("$uploadPct%", color = BrandAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        } else {
                                            IconButton(
                                                onClick = {
                                                    TransferManager.startUpload(context, pending, targetFolderName = parentFolder)
                                                    Toast.makeText(context, "☁️ '${pending.name}' আপলোড শুরু হয়েছে", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(32.dp).background(BrandAccent.copy(alpha = 0.2f), CircleShape)
                                            ) {
                                                Icon(Icons.Rounded.CloudUpload, contentDescription = "Backup", tint = BrandAccent, modifier = Modifier.size(17.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (livePending.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                TransferManager.enqueueBatchUploadRequests(
                                    context,
                                    livePending.map { it to (java.io.File(it.path).parentFile?.name ?: cat.targetFolder) }
                                )
                                Toast.makeText(context, "🚀 ${livePending.size}টি ফাইল ব্যাকআপ শুরু হয়েছে!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Text("এই ক্যাটাগরির বাকি ${livePending.size}টি ব্যাকআপ করুন", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(
                                    if (audit.isAllBackedUp) SuccessGreen.copy(alpha = 0.2f) else Color(0xFFF59E0B).copy(alpha = 0.2f),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (audit.isAllBackedUp) Icons.Rounded.Verified else Icons.Rounded.FactCheck,
                                contentDescription = null,
                                tint = if (audit.isAllBackedUp) SuccessGreen else Color(0xFFF59E0B),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                "সকল ফাইল ব্যাকআপ অডিট",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                "${audit.backedUpFiles}/${audit.totalFiles} ফাইল ক্লাউডে সুরক্ষিত",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row {
                        IconButton(onClick = onRefreshAudit, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color(0xFF38BDF8))
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.Gray)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Overall Progress Banner
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (audit.isAllBackedUp) Color(0xFF0D2818) else Color(0xFF1E2330)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (audit.isAllBackedUp) {
                                    "✓ ফোনের সব ধরনের ফাইল ব্যাকআপ আছে"
                                } else {
                                    "⚠️ ${audit.pendingFiles}টি ফাইল ব্যাকআপ বাকি আছে"
                                },
                                color = if (audit.isAllBackedUp) SuccessGreen else Color(0xFFFBBF24),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = "${(audit.overallProgress * 100).toInt()}%",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { audit.overallProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = if (audit.isAllBackedUp) SuccessGreen else Color(0xFF38BDF8),
                            trackColor = Color(0xFF0F172A)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "মোট সাইজ: ${DeviceStorageManager.formatSize(audit.totalBytes)} • ব্যাকআপ হয়েছে: ${DeviceStorageManager.formatSize(audit.backedUpBytes)}",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Category Breakdown
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(audit.categories) { cat: CategoryBackupStat ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF202430)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedCategory = cat
                                    searchInCategory = ""
                                }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Text(cat.emoji, fontSize = 22.sp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                cat.label,
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                "${cat.backedUpCount}/${cat.totalCount} ব্যাকআপ • ${DeviceStorageManager.formatSize(cat.totalBytes)}" +
                                                    if (cat.pendingCount > 0) " • দেখতে ট্যাপ করুন ›" else "",
                                                color = if (cat.pendingCount == 0) SuccessGreen else Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    if (cat.pendingCount == 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(SuccessGreen.copy(alpha = 0.2f))
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("✓ Complete", color = SuccessGreen, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                TransferManager.enqueueBatchUpload(
                                                    context = context,
                                                    items = cat.pendingFiles,
                                                    targetFolderName = cat.targetFolder
                                                )
                                                Toast.makeText(
                                                    context,
                                                    "☁️ ${cat.label}-এর ${cat.pendingCount}টি বাকি ফাইল ব্যাকআপ শুরু হয়েছে!",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text("Backup (${cat.pendingCount})", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { cat.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = if (cat.pendingCount == 0) SuccessGreen else Color(0xFFF59E0B),
                                    trackColor = Color(0xFF0F172A)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom Action CTA
                if (audit.allPendingItems.isNotEmpty()) {
                    Button(
                        onClick = {
                            TransferManager.enqueueBatchUploadRequests(context, audit.allPendingItems)
                            Toast.makeText(
                                context,
                                "🚀 সকল ক্যাটাগরির ${audit.allPendingItems.size}টি বাকি ফাইল ব্যাকআপ শুরু হয়েছে!",
                                Toast.LENGTH_LONG
                            ).show()
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "বাকি ${audit.pendingFiles}টি ফাইল একসাথে ব্যাকআপ করুন",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Text("সব ফাইল ব্যাকআপ আছে — ঠিক আছে ✓", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                TextButton(
                    onClick = { confirmRebackup = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "🔄 ব্যাকআপ করা ফাইলগুলো আবার ব্যাকআপ করুন",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            }
        }
    }

    if (confirmRebackup) {
        AlertDialog(
            onDismissRequest = { confirmRebackup = false },
            title = { Text("আবার ব্যাকআপ") },
            text = { Text("আগে ব্যাকআপ হওয়া সব ফাইল আবার ক্লাউড ভল্টে আপলোড করা হবে। ফোনের ফাইল মুছে ফেলা হবে না। চালিয়ে যাবেন?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRebackup = false
                    scope.launch {
                        val count = TransferManager.rebackupAllBackedUpFiles(context)
                        Toast.makeText(context, "🔄 ${count}টি ফাইল আবার ব্যাকআপের জন্য কিউতে যোগ হয়েছে", Toast.LENGTH_LONG).show()
                        onDismiss()
                    }
                }) { Text("হ্যাঁ, শুরু করুন") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRebackup = false }) { Text("বাতিল") }
            }
        )
    }

    val detailFile = viewingFileDetail
    if (detailFile != null) {
        FileDetailsDialog(file = detailFile, onDismiss = { viewingFileDetail = null })
    }
}
