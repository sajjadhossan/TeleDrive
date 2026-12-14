package com.teledrive.app.ui.screens

import android.util.Log
import android.os.Build
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.FullDeviceBackupAudit
import com.teledrive.app.storage.RecycleBinManager
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.UniversalBackupAuditor
import com.teledrive.app.ui.components.FileListItem
import com.teledrive.app.ui.components.StorageOverviewCard
import com.teledrive.app.ui.components.StoragePermissionCard
import com.teledrive.app.ui.components.UniversalBackupAuditDialog
import com.teledrive.app.ui.components.bounceClick
import kotlinx.coroutines.launch
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors
import java.io.File

@Composable
fun LocalFilesScreen(
    onOpenFile: (FileItem) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var hasPermission by remember { mutableStateOf(DeviceStorageManager.hasPermission(context)) }
    var deviceAudit by remember { mutableStateOf<FullDeviceBackupAudit?>(null) }
    var showAuditDialog by remember { mutableStateOf(false) }

    LaunchedEffect(hasPermission) {
        if (hasPermission) {
            deviceAudit = UniversalBackupAuditor.auditAllDeviceFiles(context)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission = permissions.values.any { it } || DeviceStorageManager.hasPermission(context)
    }

    val defaultRootPath = remember { Environment.getExternalStorageDirectory().absolutePath }
    var activeRootPath by remember { mutableStateOf(defaultRootPath) }
    val storageVolumes = remember(hasPermission) { DeviceStorageManager.getStorageVolumes(context) }
    var showHiddenFolders by remember { mutableStateOf(DeviceStorageManager.isShowHiddenFolders(context)) }
    var safTreeUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val safTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (e: Exception) { Log.w("LocalFilesScreen", "Ignored exception: ${e.message}", e) }
            safTreeUri = uri
        }
    }
    var currentPath by remember { mutableStateOf(defaultRootPath) }
    var storageStats by remember { mutableStateOf(DeviceStorageManager.getStorageStats()) }
    var filesList by remember { mutableStateOf<List<FileItem>>(emptyList()) }

    // Google Drive Mode: 0 = Device Storage, 1 = Telegram Cloud
    var driveTab by remember { mutableStateOf(0) }
    var isGridView by remember { mutableStateOf(false) }
    val selectedFilesMap = remember { mutableStateMapOf<String, FileItem>() }
    val isFileSelectionMode = selectedFilesMap.isNotEmpty()
    var showBatchRenameDialog by remember { mutableStateOf(false) }
    var batchRenamePrefix by remember { mutableStateOf("TeleDrive_File") }

    val backedUpSet by TransferManager.backedUpSet.collectAsState()
    val cloudFiles = remember(driveTab, backedUpSet) {
        if (driveTab == 1) DeviceStorageManager.getBackedUpFiles(context) else emptyList()
    }
    val activeUploads by TransferManager.activeUploads.collectAsState()
    val taskQueue by TransferManager.taskQueue.collectAsState()
    var backupFilterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Pending, 2=BackedUp
    var folderStatsMap by remember { mutableStateOf<Map<String, DeviceStorageManager.FolderBackupStats>>(emptyMap()) }
    var currentFolderStats by remember { mutableStateOf(DeviceStorageManager.FolderBackupStats()) }

    // Reload files whenever currentPath, showHiddenFolders, safTreeUri, or permission changes
    LaunchedEffect(currentPath, hasPermission, showHiddenFolders, safTreeUri) {
        if (hasPermission) {
            filesList = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val direct = DeviceStorageManager.listDirectory(currentPath, includeHidden = showHiddenFolders)
                val treeUri = safTreeUri
                if (direct.isEmpty() && treeUri != null && (currentPath.endsWith("/Android/data") || currentPath.endsWith("/Android/obb"))) {
                    DeviceStorageManager.listSafTree(context, treeUri)
                } else {
                    direct
                }
            }
            storageStats = DeviceStorageManager.getStorageStats()
        }
    }

    // Intercept back button to clear selection or navigate up folders
    BackHandler(enabled = isFileSelectionMode || (currentPath != activeRootPath && driveTab == 0)) {
        if (isFileSelectionMode) {
            selectedFilesMap.clear()
        } else {
            val parent = File(currentPath).parent
            if (parent != null && parent.startsWith(activeRootPath)) {
                currentPath = parent
            } else {
                currentPath = activeRootPath
            }
        }
    }

    val activeList = if (driveTab == 0) filesList else cloudFiles
    val folders = activeList.filter { it.isDirectory }
    val files = activeList.filter { !it.isDirectory }
    var fileSortMode by remember { mutableIntStateOf(0) } // 0=Name, 1=Size, 2=Newest
    val displayedFiles = remember(files, backupFilterMode, backedUpSet, driveTab, fileSortMode) {
        val base = if (driveTab != 0) files
        else when (backupFilterMode) {
            1 -> files.filter { !backedUpSet.contains(it.path) }
            2 -> files.filter { backedUpSet.contains(it.path) }
            else -> files
        }
        when (fileSortMode) {
            1 -> base.sortedByDescending { it.sizeBytes }
            2 -> base.sortedByDescending { it.lastModified }
            else -> base.sortedBy { it.name.lowercase() }
        }
    }

    LaunchedEffect(currentPath, folders, backedUpSet, driveTab, hasPermission, showHiddenFolders) {
        if (hasPermission && driveTab == 0) {
            val (curStats, mapStats) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val cur = DeviceStorageManager.getFolderBackupStats(currentPath, backedUpSet, includeHidden = showHiddenFolders)
                val map = folders.associate { f ->
                    f.path to DeviceStorageManager.getFolderBackupStats(f.path, backedUpSet, includeHidden = showHiddenFolders)
                }
                cur to map
            }
            currentFolderStats = curStats
            folderStatsMap = mapStats
        }
    }

    val audit = deviceAudit
    if (showAuditDialog && audit != null) {
        UniversalBackupAuditDialog(
            audit = audit,
            onRefreshAudit = {
                coroutineScope.launch {
                    deviceAudit = UniversalBackupAuditor.auditAllDeviceFiles(context)
                }
            },
            onDismiss = { showAuditDialog = false }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = contentPadding.calculateTopPadding(),
                    bottom = contentPadding.calculateBottomPadding() + 88.dp
                )
        ) {
            if (isFileSelectionMode) {
                // Multi-Select Action Bar (Google Drive Style)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { selectedFilesMap.clear() },
                            modifier = Modifier
                                .size(36.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.md))
                        Text(
                            text = "${selectedFilesMap.size} selected",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    TextButton(
                        onClick = {
                            if (selectedFilesMap.size == files.size && files.isNotEmpty()) {
                                selectedFilesMap.clear()
                            } else {
                                files.forEach { selectedFilesMap[it.path] = it }
                            }
                        }
                    ) {
                        Text("Select All", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // Top Header: Title & Grid/List View Toggle (Google Drive Style)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Phone Storage",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (driveTab == 0) "Internal Storage • Browse & Backup" else "Telegram Cloud Storage (Unlimited ∞)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
                    ) {
                        // Universal All-Files Backup Status Pill
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (deviceAudit?.isAllBackedUp == true) MaterialTheme.telefyColors.success.copy(alpha = 0.16f) else MaterialTheme.telefyColors.warning.copy(alpha = 0.16f),
                            modifier = Modifier.clickable {
                                if (deviceAudit != null) {
                                    showAuditDialog = true
                                } else {
                                    coroutineScope.launch {
                                        deviceAudit = UniversalBackupAuditor.auditAllDeviceFiles(context)
                                        showAuditDialog = true
                                    }
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (deviceAudit?.isAllBackedUp == true) Icons.Rounded.Verified else Icons.AutoMirrored.Rounded.FactCheck,
                                    contentDescription = "Backup Audit",
                                    tint = if (deviceAudit?.isAllBackedUp == true) MaterialTheme.telefyColors.success else MaterialTheme.telefyColors.warning,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
                                val audit = deviceAudit
                                Text(
                                    text = when {
                                        audit == null -> "Audit"
                                        audit.isAllBackedUp -> "All Synced"
                                        else -> "${audit.pendingFiles} Pending"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (deviceAudit?.isAllBackedUp == true) MaterialTheme.telefyColors.success else MaterialTheme.telefyColors.warning
                                )
                            }
                        }

                        IconButton(
                            onClick = { isGridView = !isGridView },
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), CircleShape)
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                                contentDescription = "Toggle View",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

        // Google Drive Style Dual Tab: "On Device" vs "Telegram Cloud"
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 8.dp)
                .height(44.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .bounceClick()
                        .clickable { driveTab = 0 },
                    shape = MaterialTheme.shapes.large,
                    color = if (driveTab == 0) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (driveTab == 0) 2.dp else 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "📱 On Device",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (driveTab == 0) FontWeight.Bold else FontWeight.Medium,
                            color = if (driveTab == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .bounceClick()
                        .clickable { driveTab = 1 },
                    shape = MaterialTheme.shapes.large,
                    color = if (driveTab == 1) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (driveTab == 1) 2.dp else 0.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "☁️ Telegram Cloud",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (driveTab == 1) FontWeight.Bold else FontWeight.Medium,
                            color = if (driveTab == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (!hasPermission && driveTab == 0) {
            Box(modifier = Modifier.padding(18.dp)) {
                StoragePermissionCard(
                    onGrantPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(
                                arrayOf(
                                    android.Manifest.permission.READ_MEDIA_IMAGES,
                                    android.Manifest.permission.READ_MEDIA_VIDEO,
                                    android.Manifest.permission.READ_MEDIA_AUDIO
                                )
                            )
                        } else {
                            permissionLauncher.launch(
                                arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                            )
                        }
                    }
                )
            }
        } else {
            // Interactive Clickable Breadcrumb path row (if in local storage)
            if (driveTab == 0 && currentPath != activeRootPath) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            val parent = File(currentPath).parent
                            if (parent != null && parent.startsWith(activeRootPath)) {
                                currentPath = parent
                            } else {
                                currentPath = activeRootPath
                            }
                        },
                        modifier = Modifier
                            .size(34.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(MaterialTheme.spacing.sm))
                    val relSegments = currentPath.removePrefix(activeRootPath).trim('/').split('/').filter { it.isNotBlank() }
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        item {
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                modifier = Modifier.clickable { currentPath = activeRootPath }
                            ) {
                                Text(
                                    text = "Root",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        items(relSegments.size) { idx ->
                            val seg = relSegments[idx]
                            val segPath = "$activeRootPath/${relSegments.take(idx + 1).joinToString("/")}"
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 4.dp))
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = if (idx == relSegments.lastIndex) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable { currentPath = segPath }
                                ) {
                                    Text(
                                        text = seg,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (idx == relSegments.lastIndex) FontWeight.Bold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Storage Card
                item {
                    StorageOverviewCard(
                        title = if (driveTab == 0) "Device Internal Storage" else "Telegram Cloud Storage (Unlimited)",
                        usedText = if (driveTab == 0) storageStats.formattedUsed else "Active",
                        totalText = if (driveTab == 0) storageStats.formattedTotal else "Unlimited",
                        progress = if (driveTab == 0) storageStats.progress else 1.0f
                    )
                }

                // Live Active Upload Progress Card (shows which files are uploading & %)
                if (activeUploads.isNotEmpty()) {
                    item {
                        val uploadingTasks = taskQueue.filter { it.state == com.teledrive.app.storage.TransferState.UPLOADING }
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.telefyColors.cloud.copy(alpha = 0.12f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(MaterialTheme.spacing.md),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "🚀 লাইভ আপলোড চলছে (${activeUploads.size}টি ফাইল)",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.telefyColors.cloud
                                )
                                if (uploadingTasks.isNotEmpty()) {
                                    uploadingTasks.take(4).forEach { task ->
                                        val pct = (task.progress * 100).toInt()
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = task.fileItem.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(MaterialTheme.spacing.sm))
                                            Text(
                                                text = "$pct% ${task.formattedSpeed}",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { task.progress.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(MaterialTheme.shapes.extraSmall),
                                            color = MaterialTheme.telefyColors.cloud
                                        )
                                    }
                                } else {
                                    activeUploads.entries.take(4).forEach { (p, prog) ->
                                        val pct = (prog * 100).toInt()
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = p.substringAfterLast('/'),
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text("$pct%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Current Folder Backup Summary Banner (On Device)
                if (driveTab == 0 && currentFolderStats.totalFiles > 0) {
                    item {
                        val isAllDone = currentFolderStats.backedUpFiles == currentFolderStats.totalFiles
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = if (isAllDone) MaterialTheme.telefyColors.success.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(MaterialTheme.spacing.md),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isAllDone) "✅ এই ফোল্ডারের সব ফাইল ব্যাকআপ হয়েছে!" else "📊 ফোল্ডার ব্যাকআপ স্ট্যাটাস",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isAllDone) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${currentFolderStats.backedUpFiles}/${currentFolderStats.totalFiles} ফাইল ব্যাকআপ (${currentFolderStats.percent}%) • বাকি ${currentFolderStats.remainingFiles}টি",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (currentFolderStats.remainingFiles > 0) {
                                        Button(
                                            onClick = {
                                                coroutineScope.launch {
                                                    val remaining = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                        DeviceStorageManager.getUnbackedFilesInFolder(currentPath, backedUpSet, includeHidden = showHiddenFolders)
                                                    }
                                                    if (remaining.isNotEmpty()) {
                                                        val folderName = File(currentPath).name.ifBlank { "Device" }
                                                        TransferManager.enqueueBatchUpload(context, remaining, folderName)
                                                        Toast.makeText(context, "☁️ ${remaining.size}টি বাকি ফাইল ব্যাকআপ শুরু হয়েছে!", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("Backup (${currentFolderStats.remainingFiles})", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                LinearProgressIndicator(
                                    progress = { (currentFolderStats.percent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(MaterialTheme.shapes.extraSmall),
                                    color = if (isAllDone) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.primary
                                )
                                if (currentPath != activeRootPath) {
                                    var folderPolicy by remember(currentPath) {
                                        mutableStateOf(com.teledrive.app.storage.DeviceProfileManager.getFolderPolicy(context, currentPath))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        com.teledrive.app.storage.DeviceProfileManager.FolderBackupPolicy.entries.forEach { pol ->
                                            val isSel = folderPolicy == pol
                                            Surface(
                                                shape = MaterialTheme.shapes.extraSmall,
                                                color = if (isSel) {
                                                    when (pol) {
                                                        com.teledrive.app.storage.DeviceProfileManager.FolderBackupPolicy.BACKUP_AND_FREE -> MaterialTheme.telefyColors.success
                                                        com.teledrive.app.storage.DeviceProfileManager.FolderBackupPolicy.PHONE_ONLY -> MaterialTheme.telefyColors.danger
                                                        else -> MaterialTheme.colorScheme.primary
                                                    }
                                                } else MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.weight(1f).clickable {
                                                    folderPolicy = pol
                                                    com.teledrive.app.storage.DeviceProfileManager.setFolderPolicy(context, currentPath, pol)
                                                    Toast.makeText(context, "${pol.icon} ${pol.label}", Toast.LENGTH_SHORT).show()
                                                }
                                            ) {
                                                Text(
                                                    text = when (pol) {
                                                        com.teledrive.app.storage.DeviceProfileManager.FolderBackupPolicy.KEEP_BOTH -> "☁️ Keep Both"
                                                        com.teledrive.app.storage.DeviceProfileManager.FolderBackupPolicy.BACKUP_AND_FREE -> "⚡ Free Phone"
                                                        com.teledrive.app.storage.DeviceProfileManager.FolderBackupPolicy.PHONE_ONLY -> "📱 No Backup"
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSel) {
                                                        when (pol) {
                                                            com.teledrive.app.storage.DeviceProfileManager.FolderBackupPolicy.BACKUP_AND_FREE -> MaterialTheme.telefyColors.onSuccess
                                                            com.teledrive.app.storage.DeviceProfileManager.FolderBackupPolicy.PHONE_ONLY -> MaterialTheme.telefyColors.onDanger
                                                            else -> MaterialTheme.colorScheme.onPrimary
                                                        }
                                                    } else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (currentFolderStats.backedUpFiles > 0) {
                                        OutlinedButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    val (cnt, freed) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                        com.teledrive.app.storage.DeviceProfileManager.freeBackedUpFilesInFolder(context, currentPath)
                                                    }
                                                    filesList = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                        DeviceStorageManager.listDirectory(currentPath, includeHidden = showHiddenFolders)
                                                    }
                                                    Toast.makeText(
                                                        context,
                                                        if (cnt > 0) "🗑️ Freed $cnt backed-up files (${String.format("%.1f", freed / (1024.0 * 1024.0))} MB)!" else "No backed-up local files to free",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth().height(34.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            shape = MaterialTheme.shapes.small
                                        ) {
                                            Text(
                                                text = "🗑️ Free ${currentFolderStats.backedUpFiles} Backed-Up Files From Phone Now",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.telefyColors.success
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // A-to-Z Storage Volumes + Show Hidden (.) Toggle Row
                if (driveTab == 0) {
                    item {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(storageVolumes.size) { vIdx ->
                                val vol = storageVolumes[vIdx]
                                val isSel = activeRootPath == vol.path
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable {
                                        activeRootPath = vol.path
                                        currentPath = vol.path
                                    }
                                ) {
                                    Text(
                                        text = (if (vol.isRemovable) "💾 " else "📱 ") + vol.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            item {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = if (showHiddenFolders) MaterialTheme.telefyColors.success.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable {
                                        val next = !showHiddenFolders
                                        showHiddenFolders = next
                                        DeviceStorageManager.setShowHiddenFolders(context, next)
                                    }
                                ) {
                                    Text(
                                        text = if (showHiddenFolders) "👁️ Hidden: ON" else "👁️ Hidden: OFF",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (showHiddenFolders) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // SAF Access Banner if inside restricted Android/data or Android/obb
                    if ((currentPath.endsWith("/Android/data") || currentPath.endsWith("/Android/obb")) && filesList.isEmpty()) {
                        item {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(MaterialTheme.spacing.md),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Restricted System Folder", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                        Text("Tap Grant Access to browse via Android SAF", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Button(
                                        onClick = { safTreeLauncher.launch(null) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Grant SAF", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }

                // Folders Header
                if (folders.isNotEmpty()) {
                    item {
                        Text(
                            text = "Folders (${folders.size})",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }

                    // Google Drive Style 2-Column Folder Grid (All folders with backup stats)
                    items(folders.chunked(2), key = { row -> row.joinToString("_") { it.path } }) { rowFolders ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowFolders.forEach { folder ->
                                DriveFolderCard(
                                    folder = folder,
                                    stats = folderStatsMap[folder.path],
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        currentPath = folder.path
                                    },
                                    onLongClick = {
                                        coroutineScope.launch {
                                            val remaining = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                DeviceStorageManager.getUnbackedFilesInFolder(folder.path, backedUpSet)
                                            }
                                            if (remaining.isNotEmpty()) {
                                                TransferManager.enqueueBatchUpload(context, remaining, folder.name)
                                                Toast.makeText(context, "☁️ '${folder.name}' ফোল্ডারের ${remaining.size}টি ফাইল ব্যাকআপ শুরু হয়েছে!", Toast.LENGTH_SHORT).show()
                                            } else {
                                                Toast.makeText(context, "✅ '${folder.name}' ফোল্ডারের সব ফাইল আগেই ব্যাকআপ করা!", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    autoUploadEnabled = DeviceStorageManager.isRecursiveAutoBackupPathEnabled(context, folder.path),
                                    deleteAfterUploadEnabled = DeviceStorageManager.isRecursiveDeleteAfterBackupPathEnabled(context, folder.path),
                                    onToggleAutoUpload = {
                                        val next = !DeviceStorageManager.isRecursiveAutoBackupPathEnabled(context, folder.path)
                                        DeviceStorageManager.setRecursiveAutoBackupPath(context, folder.path, next)
                                        com.teledrive.app.storage.RealtimeFolderWatcher.refreshWatchers(context)
                                        com.teledrive.app.storage.AutoSyncEngine.triggerImmediateSync(context)
                                        Toast.makeText(
                                            context,
                                            if (next) "☁️ '${folder.name}' অটো আপলোড চালু হয়েছে" else "⏸️ '${folder.name}' অটো আপলোড বন্ধ",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onToggleDeleteAfterUpload = {
                                        val next = !DeviceStorageManager.isRecursiveDeleteAfterBackupPathEnabled(context, folder.path)
                                        DeviceStorageManager.setRecursiveDeleteAfterBackupPath(context, folder.path, next)
                                        com.teledrive.app.storage.RealtimeFolderWatcher.refreshWatchers(context)
                                        com.teledrive.app.storage.AutoSyncEngine.triggerImmediateSync(context)
                                        Toast.makeText(
                                            context,
                                            if (next) "🗑️ '${folder.name}' আপলোডের পর ফোন থেকে ডিলিট চালু" else "⏸️ '${folder.name}' আপলোডের পর ডিলিট বন্ধ",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                            if (rowFolders.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Files Header + Smart Backup Filter Chips
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Files (${displayedFiles.size})",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (driveTab == 0 && files.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("All", "Pending", "Backed Up").forEachIndexed { idx, label ->
                                        val selected = backupFilterMode == idx
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                            modifier = Modifier.clickable { backupFilterMode = idx }
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = MaterialTheme.telefyColors.success.copy(alpha = 0.2f),
                                        modifier = Modifier.clickable { fileSortMode = (fileSortMode + 1) % 3 }
                                    ) {
                                        val sortLabel = when (fileSortMode) {
                                            1 -> "Size ↓"
                                            2 -> "New ↓"
                                            else -> "A-Z"
                                        }
                                        Text(
                                            text = sortLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.telefyColors.success,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (displayedFiles.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No files found in this folder",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                } else if (isGridView) {
                    // Google Drive 2-Column Grid View for Files
                    items(displayedFiles.chunked(2)) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { file ->
                                val isSelected = selectedFilesMap.containsKey(file.path)
                                DriveFileGridItem(
                                    file = file,
                                    isSelected = isSelected,
                                    isSelectionMode = isFileSelectionMode,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        if (isFileSelectionMode) {
                                            if (isSelected) selectedFilesMap.remove(file.path) else selectedFilesMap[file.path] = file
                                        } else {
                                            onOpenFile(file)
                                        }
                                    },
                                    onLongClick = {
                                        if (!isFileSelectionMode && !file.isDirectory) {
                                            selectedFilesMap[file.path] = file
                                        }
                                    }
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    // Google Drive Detailed List View
                    items(displayedFiles) { file ->
                        val isSelected = selectedFilesMap.containsKey(file.path)
                        FileListItem(
                            file = file,
                            isSelected = isSelected,
                            isSelectionMode = isFileSelectionMode,
                            onClick = {
                                if (isFileSelectionMode) {
                                    if (isSelected) selectedFilesMap.remove(file.path) else selectedFilesMap[file.path] = file
                                } else {
                                    onOpenFile(file)
                                }
                            },
                            onLongClick = {
                                if (!isFileSelectionMode && !file.isDirectory) {
                                    selectedFilesMap[file.path] = file
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    // Multi-Select Batch Backup Floating Action Bar
    if (isFileSelectionMode) {
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(
                        start = 18.dp,
                        end = 18.dp,
                        bottom = contentPadding.calculateBottomPadding() + 84.dp
                    )
                    .fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "${selectedFilesMap.size} file(s) selected",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Batch backup to Telegram Cloud",
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Delete Local
                        IconButton(
                            onClick = {
                                val items = selectedFilesMap.values.toList()
                                var moved = 0
                                items.forEach { fileItem ->
                                    if (fileItem.path.isNotBlank() && RecycleBinManager.moveToTrash(context, File(fileItem.path))) moved++
                                }
                                selectedFilesMap.clear()
                                filesList = DeviceStorageManager.listDirectory(currentPath, includeHidden = showHiddenFolders)
                                storageStats = DeviceStorageManager.getStorageStats()
                                Toast.makeText(
                                    context,
                                    if (moved > 0) "$moved file(s) moved to Bin (kept ${RecycleBinManager.RETENTION_DAYS} days) 🗑️"
                                    else "Could not move the selected file(s) to Bin",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .background(MaterialTheme.telefyColors.danger.copy(alpha = 0.2f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete Local",
                                tint = MaterialTheme.telefyColors.danger,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Batch Rename with Serial Prefix
                        IconButton(
                            onClick = { showBatchRenameDialog = true },
                            modifier = Modifier
                                .size(38.dp)
                                .background(MaterialTheme.telefyColors.cloud.copy(alpha = 0.2f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DriveFileRenameOutline,
                                contentDescription = "Batch Rename",
                                tint = MaterialTheme.telefyColors.cloud,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Cloud Batch Backup Button
                        Button(
                            onClick = {
                                val items = selectedFilesMap.values.toList()
                                items.forEach { fileItem ->
                                    val targetFolder = if (fileItem.type == FileType.ARCHIVE) "Archives" else "Documents"
                                TransferManager.startUpload(context, fileItem, targetFolderName = targetFolder)
                                }
                                Toast.makeText(context, "☁️ Backing up ${items.size} file(s) to Telegram Cloud!", Toast.LENGTH_LONG).show()
                                selectedFilesMap.clear()
                            },
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Backup (${selectedFilesMap.size})",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        if (showBatchRenameDialog) {
            AlertDialog(
                onDismissRequest = { showBatchRenameDialog = false },
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                title = { Text("Batch Rename (${selectedFilesMap.size} files)", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            text = "Files will be renamed as <prefix>_01.ext, <prefix>_02.ext...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = batchRenamePrefix,
                            onValueChange = { batchRenamePrefix = it },
                            label = { Text("Serial Prefix", style = MaterialTheme.typography.labelMedium) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedBorderColor = MaterialTheme.telefyColors.cloud,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        val previewPrefix = batchRenamePrefix.trim().ifBlank { "File" }
                        val previewItems = selectedFilesMap.values.sortedBy { it.name }.take(4)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Preview:", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            previewItems.forEachIndexed { idx, item ->
                                val ext = File(item.path).extension.let { if (it.isNotBlank()) ".$it" else "" }
                                val num = String.format(java.util.Locale.US, "%02d", idx + 1)
                                Text(
                                    text = "${item.name} → ${previewPrefix}_$num$ext",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (selectedFilesMap.size > 4) {
                                Text("+${selectedFilesMap.size - 4} more...", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val prefix = batchRenamePrefix.trim().ifBlank { "File" }
                            var renamedCount = 0
                            selectedFilesMap.values.sortedBy { it.name }.forEachIndexed { idx, item ->
                                try {
                                    val src = File(item.path)
                                    if (src.exists()) {
                                        val ext = src.extension.let { if (it.isNotBlank()) ".$it" else "" }
                                        val num = String.format(java.util.Locale.US, "%02d", idx + 1)
                                        val target = File(src.parentFile, "${prefix}_$num$ext")
                                        if (!target.exists() && src.renameTo(target)) {
                                            renamedCount++
                                        }
                                    }
                                } catch (e: Exception) { Log.w("LocalFilesScreen", "Ignored exception: ${e.message}", e) }
                            }
                            selectedFilesMap.clear()
                            showBatchRenameDialog = false
                            filesList = DeviceStorageManager.listDirectory(currentPath, includeHidden = showHiddenFolders)
                            Toast.makeText(context, "✏️ Renamed $renamedCount file(s)!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.telefyColors.cloud)
                    ) {
                        Text("Rename All", color = MaterialTheme.telefyColors.onCloud, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBatchRenameDialog = false }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DriveFolderCard(
    folder: FileItem,
    stats: DeviceStorageManager.FolderBackupStats? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    autoUploadEnabled: Boolean = false,
    deleteAfterUploadEnabled: Boolean = false,
    onToggleAutoUpload: (() -> Unit)? = null,
    onToggleDeleteAfterUpload: (() -> Unit)? = null
) {
    val isAllDone = stats != null && stats.totalFiles > 0 && stats.backedUpFiles == stats.totalFiles
    val accentColor = if (isAllDone) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.primary
    var menuExpanded by remember { mutableStateOf(false) }
    var autoUploadOn by remember(folder.path) { mutableStateOf(autoUploadEnabled) }
    var deleteAfterUploadOn by remember(folder.path) { mutableStateOf(deleteAfterUploadEnabled) }

    Card(
        modifier = modifier
            .height(72.dp)
            .bounceClick()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = MaterialTheme.spacing.md, vertical = MaterialTheme.spacing.sm),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .background(accentColor.copy(alpha = 0.15f), MaterialTheme.shapes.extraSmall),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isAllDone) Icons.Rounded.CloudDone else Icons.Rounded.Folder,
                        contentDescription = folder.name,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(MaterialTheme.spacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.name,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            stats == null -> "হিসাব হচ্ছে..."
                            stats.totalFiles == 0 -> "ফাঁকা ফোল্ডার"
                            else -> "${stats.backedUpFiles}/${stats.totalFiles} • ${stats.percent}%"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isAllDone) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Folder options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("অটো আপলোড", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (autoUploadOn) Icons.Rounded.Check else Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                    tint = if (autoUploadOn) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                autoUploadOn = !autoUploadOn
                                onToggleAutoUpload?.invoke()
                                menuExpanded = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("আপলোডের পর ডিলিট", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (deleteAfterUploadOn) Icons.Rounded.Check else Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = if (deleteAfterUploadOn) MaterialTheme.telefyColors.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                deleteAfterUploadOn = !deleteAfterUploadOn
                                onToggleDeleteAfterUpload?.invoke()
                                menuExpanded = false
                            }
                        )
                    }
                }
            }
            if (stats != null && stats.totalFiles > 0) {
                LinearProgressIndicator(
                    progress = { (stats.percent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(MaterialTheme.shapes.extraSmall),
                    color = if (isAllDone) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DriveFileGridItem(
    file: FileItem,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val backedUpSet by TransferManager.backedUpSet.collectAsState()
    val activeUploads by TransferManager.activeUploads.collectAsState()
    val isUploading = activeUploads.containsKey(file.path)
    val isBackedUp = file.isCloud || backedUpSet.contains(file.path)

    Card(
        modifier = modifier
            .then(
                if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier
            )
            .bounceClick()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                when (file.type) {
                    FileType.IMAGE -> {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(file.path).size(320).crossfade(true).build(),
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    FileType.VIDEO -> {
                        com.teledrive.app.ui.components.RealVideoThumbnail(
                            pathOrUri = file.path,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                    FileType.AUDIO -> {
                        com.teledrive.app.ui.components.RealAudioThumbnail(
                            pathOrUri = file.path,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        val (vec, tintCol) = when (file.type) {
                            FileType.DOCUMENT -> Icons.Rounded.PictureAsPdf to MaterialTheme.telefyColors.danger
                            FileType.ARCHIVE -> Icons.Rounded.FolderZip to MaterialTheme.telefyColors.warning
                            FileType.APK -> Icons.Rounded.Android to MaterialTheme.telefyColors.success
                            else -> Icons.AutoMirrored.Rounded.InsertDriveFile to MaterialTheme.colorScheme.primary
                        }
                        Icon(vec, contentDescription = null, tint = tintCol, modifier = Modifier.size(34.dp))
                    }
                }

                // Selection Checkbox (Top Left)
                if (isSelectionMode && !file.isDirectory) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(22.dp)
                            .background(if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f), CircleShape)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(13.dp))
                        }
                    }
                }

                // Upload / Backed Up Status Badge (Top Right)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    if (isUploading) {
                        val pct = ((activeUploads[file.path] ?: 0f) * 100).toInt()
                        Surface(shape = MaterialTheme.shapes.extraSmall, color = Color.Black.copy(alpha = 0.7f)) {
                            Text("$pct%", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp))
                        }
                    } else if (isBackedUp) {
                        Box(
                            modifier = Modifier.size(20.dp).background(MaterialTheme.telefyColors.success, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.telefyColors.onSuccess, modifier = Modifier.size(12.dp))
                        }
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.size(22.dp).clickable {
                                val parentName = File(file.path).parentFile?.name?.takeIf { it.isNotBlank() }
                                val targetFolder = parentName ?: if (file.type == FileType.ARCHIVE) "Archives" else "Documents"
                                TransferManager.startUpload(context, file, targetFolderName = targetFolder)
                            }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = "Backup", tint = Color.White, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {

            Text(
                text = file.name,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

                val extText = file.name.substringAfterLast('.', "").uppercase().ifBlank { file.type.name }
                val dateText = if (file.lastModified > 0L) {
                    java.text.SimpleDateFormat("dd MMM yy", java.util.Locale.getDefault()).format(java.util.Date(file.lastModified))
                } else ""
                val meta = listOfNotNull(file.formattedSize.takeIf { it.isNotBlank() }, extText, dateText.takeIf { it.isNotBlank() }).joinToString(" • ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
