package com.teledrive.app.ui.components

import android.content.Intent
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.model.FileType
import com.teledrive.app.storage.CloudFolderManager
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.TransferManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class StorageCategoryStat(
    val label: String,
    val color: Color,
    val bytes: Long,
    val count: Int
)

private fun formatBytesReadable(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) return String.format("%.2f GB", gb)
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 0.1) String.format("%.1f MB", mb) else "${bytes / 1024} KB"
}

/**
 * #18 Live Storage Analytics Dashboard + 1-Click "Safe Free Up Space"
 */
@Composable
fun StorageAnalyticsDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(true) }
    var stats by remember { mutableStateOf<List<StorageCategoryStat>>(emptyList()) }
    var totalUsedBytes by remember { mutableStateOf(0L) }
    var safeCleanableBytes by remember { mutableStateOf(0L) }
    var cacheBytes by remember { mutableStateOf(0L) }
    var backedUpFilesToClean by remember { mutableStateOf<List<File>>(emptyList()) }
    var alsoCleanBackedUpMedia by remember { mutableStateOf(false) }

    suspend fun scanStorage() {
        isLoading = true
        withContext(Dispatchers.IO) {
            val allFiles = DeviceStorageManager.getLargeFiles(context, 0L)
            var videoBytes = 0L; var videoCount = 0
            var photoBytes = 0L; var photoCount = 0
            var apkBytes = 0L; var apkCount = 0
            var zipBytes = 0L; var zipCount = 0
            var docBytes = 0L; var docCount = 0
            val cleanable = mutableListOf<File>()
            var cleanableSize = 0L

            for (item in allFiles) {
                when (item.type) {
                    FileType.VIDEO -> { videoBytes += item.sizeBytes; videoCount++ }
                    FileType.IMAGE -> { photoBytes += item.sizeBytes; photoCount++ }
                    FileType.APK -> { apkBytes += item.sizeBytes; apkCount++ }
                    FileType.ARCHIVE -> { zipBytes += item.sizeBytes; zipCount++ }
                    else -> { docBytes += item.sizeBytes; docCount++ }
                }
                if (TransferManager.isFileBackedUp(item.path)) {
                    val f = File(item.path)
                    if (f.exists()) {
                        cleanable.add(f)
                        cleanableSize += item.sizeBytes
                    }
                }
            }

            fun dirSize(dir: File?): Long {
                if (dir == null || !dir.exists()) return 0L
                return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            }
            val cBytes = dirSize(context.cacheDir)

            val list = listOf(
                StorageCategoryStat("Videos", Color(0xFF38BDF8), videoBytes, videoCount),
                StorageCategoryStat("Photos", Color(0xFF10B981), photoBytes, photoCount),
                StorageCategoryStat("APKs", Color(0xFFF59E0B), apkBytes, apkCount),
                StorageCategoryStat("ZIPs & Archives", Color(0xFFA855F7), zipBytes, zipCount),
                StorageCategoryStat("Docs & Other", Color(0xFF6366F1), docBytes, docCount),
                StorageCategoryStat("App Cache", Color(0xFFEF4444), cBytes, 1)
            )
            stats = list
            totalUsedBytes = list.sumOf { it.bytes }
            cacheBytes = cBytes
            backedUpFilesToClean = cleanable
            safeCleanableBytes = cBytes + (if (alsoCleanBackedUpMedia) cleanableSize else 0L)
        }
        isLoading = false
    }

    LaunchedEffect(alsoCleanBackedUpMedia) {
        scanStorage()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.82f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0E121A))
                .border(1.dp, Color(0xFF242B3A), RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "Live Storage Analytics",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            "Total Scanned: ${formatBytesReadable(totalUsedBytes)}",
                            color = Color(0xFF38BDF8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.Gray)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF38BDF8))
                    }
                } else {
                    // Segmented Bar Chart
                    val safeTotal = totalUsedBytes.coerceAtLeast(1L).toFloat()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(Color(0xFF1F2937))
                    ) {
                        stats.filter { it.bytes > 0L }.forEach { stat ->
                            val frac = (stat.bytes / safeTotal).coerceAtLeast(0.03f)
                            Box(
                                modifier = Modifier
                                    .weight(frac)
                                    .fillMaxHeight()
                                    .background(stat.color)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(stats) { stat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color(0xFF161B26))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(stat.color)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(stat.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        Text("${stat.count} items", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                                    }
                                }
                                Text(
                                    text = formatBytesReadable(stat.bytes),
                                    color = stat.color,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Option to include already backed-up local files
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Include Cloud-Backed-Up Files", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            Text("${backedUpFilesToClean.size} local files safely stored in Telegram Cloud", color = Color.Gray, fontSize = 11.sp)
                        }
                        Switch(
                            checked = alsoCleanBackedUpMedia,
                            onCheckedChange = { alsoCleanBackedUpMedia = it }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // 1-Click Safe Free Up Space Button
                    Button(
                        onClick = {
                            scope.launch {
                                var freed = 0L
                                withContext(Dispatchers.IO) {
                                    context.cacheDir?.listFiles()?.forEach { f ->
                                        val sz = if (f.isFile) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                                        if (f.deleteRecursively()) freed += sz
                                    }
                                    if (alsoCleanBackedUpMedia) {
                                        backedUpFilesToClean.forEach { f ->
                                            val sz = f.length()
                                            if (f.exists() && f.delete()) freed += sz
                                        }
                                    }
                                }
                                Toast.makeText(
                                    context,
                                    "Safe Free Up Space complete: Freed ${formatBytesReadable(freed)} 🧹",
                                    Toast.LENGTH_LONG
                                ).show()
                                scanStorage()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Safe Free Up Space (${formatBytesReadable(safeCleanableBytes)})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                    }
                }
            }
        }
    }
}

/**
 * #20 Cloud Backup Export / Metadata Backup JSON
 */
@Composable
fun MetadataBackupDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val folders by CloudFolderManager.folders.collectAsState()
    val files by CloudFolderManager.folderFiles.collectAsState()
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                val (restoredFolders, restoredFiles) = CloudFolderManager.importMetadataJson(context, json)
                statusMessage = "✅ Restored $restoredFolders folders & $restoredFiles file links in <1s!"
                Toast.makeText(context, statusMessage, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                statusMessage = "❌ Failed to import JSON: ${e.message}"
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Cloud Metadata Backup JSON", color = Color.White, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Export your entire Cloud folder hierarchy & file index as JSON, or import it on a new phone to restore everything in 1 second.",
                    color = Color(0xFF9CA3AF),
                    fontSize = 12.sp
                )
                Surface(
                    color = Color(0xFF161B26),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Indexed Folders: ${folders.size}", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("Indexed Cloud Files: ${files.size}", color = Color(0xFF10B981), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                val msg = statusMessage
                if (msg != null) {
                    Text(msg, color = Color(0xFF22C55E), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = {
                        val json = CloudFolderManager.exportMetadataJson(context)
                        val dlDir = File(
                            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                            "TeleDrive_Downloads"
                        ).apply { mkdirs() }
                        val outFile = File(dlDir, "TeleDrive_Cloud_Index_${System.currentTimeMillis()}.json")
                        outFile.writeText(json)
                        statusMessage = "✅ Exported to Downloads/TeleDrive_Downloads/${outFile.name}"
                        Toast.makeText(context, "Metadata JSON saved! 📦", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export Index (.json)", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Import & Restore (.json)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color(0xFF38BDF8))
            }
        },
        containerColor = Color(0xFF1A1D24),
        shape = RoundedCornerShape(20.dp)
    )
}

/**
 * #9 Smart Perceptual Photo Duplicate Finder (Best Shot Keep)
 */
@Composable
fun PerceptualDuplicateDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isScanning by remember { mutableStateOf(true) }
    var groups by remember { mutableStateOf<List<com.teledrive.app.storage.PerceptualDuplicateFinder.SimilarPhotoGroup>>(emptyList()) }
    var minSizeMb by remember { mutableIntStateOf(0) } // 0=All, 1=>1MB, 5=>5MB

    suspend fun rescan() {
        isScanning = true
        groups = withContext(Dispatchers.IO) {
            com.teledrive.app.storage.PerceptualDuplicateFinder.findSimilarPhotos(context)
        }
        isScanning = false
    }

    LaunchedEffect(Unit) {
        rescan()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.80f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0E121A))
                .border(1.dp, Color(0xFF242B3A), RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Perceptual Photo Deduplicator", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Finds similar burst shots • Keeps Best Shot", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.Gray)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "All Sizes", 1 to "> 1 MB", 5 to "> 5 MB").forEach { (mb, lbl) ->
                        val active = minSizeMb == mb
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) Color(0xFF38BDF8) else Color(0xFF1F2937),
                            onClick = { minSizeMb = mb }
                        ) {
                            Text(
                                text = lbl,
                                color = if (active) Color(0xFF021627) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                val filteredGroups = remember(groups, minSizeMb) {
                    if (minSizeMb == 0) groups
                    else groups.filter { g -> g.recoverableBytes >= minSizeMb * 1024L * 1024L }
                }
                if (isScanning) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFF38BDF8))
                    }
                } else if (filteredGroups.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("✅ No visually duplicate burst photos found!", color = Color(0xFF10B981), fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    val totalRecoverable = filteredGroups.sumOf { it.recoverableBytes }
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "🧹 Total Recoverable Space: ${formatBytesReadable(totalRecoverable)}",
                            color = Color(0xFF6EE7B7),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(filteredGroups, key = { it.groupId }) { grp ->
                            Surface(
                                color = Color(0xFF161B26),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "${grp.photos.size} Similar Photos • Save ${formatBytesReadable(grp.recoverableBytes)}",
                                        color = Color(0xFF38BDF8),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    grp.photos.forEach { cand ->
                                        Text(
                                            text = (if (cand.isBestShot) "⭐ BEST SHOT (Keep): " else "🗑️ Duplicate: ") +
                                                "${cand.file.name} (${cand.width}x${cand.height})",
                                            color = if (cand.isBestShot) Color(0xFF10B981) else Color(0xFF9CA3AF),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                var deletedCount = 0
                                withContext(Dispatchers.IO) {
                                    groups.forEach { grp ->
                                        grp.photos.filter { !it.isBestShot }.forEach { dup ->
                                            if (dup.file.exists() && dup.file.delete()) deletedCount++
                                        }
                                    }
                                }
                                Toast.makeText(context, "Cleaned $deletedCount duplicate photos! Best shots kept ⭐", Toast.LENGTH_LONG).show()
                                rescan()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Keep Best Shots & Clean (${formatBytesReadable(totalRecoverable)})", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
