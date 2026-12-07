package com.teledrive.app.ui.screens

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.layout.onSizeChanged

import java.io.File
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.model.NavDestination
import com.teledrive.app.telegram.TelegramAuthState
import com.teledrive.app.model.TelegramFolder
import com.teledrive.app.storage.BackupStatus
import com.teledrive.app.storage.CloudFolderManager
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.FullDeviceBackupAudit
import com.teledrive.app.storage.MediaItem
import com.teledrive.app.storage.NestedCloudFolder
import com.teledrive.app.storage.PhotoAlbum
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.TransferState
import com.teledrive.app.storage.TransferTask
import com.teledrive.app.storage.UniversalBackupAuditor
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.teledrive.app.telegram.TelegramManager
import com.teledrive.app.ui.components.FileListItem
import com.teledrive.app.ui.components.ShimmerLoadingItem
import com.teledrive.app.ui.components.UniversalBackupAuditDialog
import com.teledrive.app.ui.components.bounceClick
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen

@Composable
fun CloudDriveScreen(
    onNavigate: (NavDestination) -> Unit = {},
    onOpenFile: (FileItem) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val telegramManager = remember { TelegramManager.getInstance(context) }
    val authState by telegramManager.authState.collectAsState()

    LaunchedEffect(Unit) {
        CloudFolderManager.init(context)
    }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var newFolderParentId by remember { mutableStateOf<String?>(null) }
    var activeNestedFolderId by remember { mutableStateOf<String?>(null) }
    val nestedFolders by CloudFolderManager.folders.collectAsState()
    val nestedFolderFiles by CloudFolderManager.folderFiles.collectAsState()

    var backupAudit by remember { mutableStateOf<FullDeviceBackupAudit?>(null) }
    var isAuditingAllFiles by remember { mutableStateOf(false) }
    var showAuditDialog by remember { mutableStateOf(false) }
    var showSecretVaultDialog by remember { mutableStateOf(false) }
    var showCloudImportDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showMoveFolderPicker by remember { mutableStateOf(false) }
    val activeProfileName by com.teledrive.app.storage.DeviceProfileManager.activeProfileName.collectAsState()
    val viewingProfileName by com.teledrive.app.storage.DeviceProfileManager.viewingProfileName.collectAsState()
    val autoOffloadActive by com.teledrive.app.storage.DeviceProfileManager.isAutoOffloadEnabled.collectAsState()
    val isVaultUnlocked by com.teledrive.app.security.CloudCryptoManager.isSecretVaultUnlocked.collectAsState()
    val hiddenFolderIds by com.teledrive.app.security.CloudCryptoManager.hiddenFolderIds.collectAsState()
    var showAllCloudDocs by remember { mutableStateOf(false) }
    var cloudDocsColumns by remember { mutableIntStateOf(3) } // 1 = Single Large, 3/4/5 = Grid Columns

    var selectedCloudAlbum by remember { mutableStateOf<PhotoAlbum?>(null) }
    var allAlbums by remember { mutableStateOf<List<PhotoAlbum>>(emptyList()) }
    var isBackingUpAll by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var streamingVideoFile by remember { mutableStateOf<FileItem?>(null) }
    var playingAudioFile by remember { mutableStateOf<FileItem?>(null) }
    var cloudMainTab by remember { mutableIntStateOf(0) } // 0 = Folders, 1 = Gallery, 2 = Recent
    var cloudSizeFilterMb by remember { mutableIntStateOf(0) }
    var cloudGalleryTab by remember { mutableIntStateOf(0) } // 0 = Photos, 1 = Videos, 2 = Audio
    var cloudGalleryCols by remember { mutableIntStateOf(3) } // 1 = Large, 2 = Medium, 3 = Compact Grid
    var cloudGalleryGroupByFolder by remember { mutableStateOf(false) } // false = By Date, true = By Folder
    var selectedCloudFolderFilter by remember { mutableStateOf<String?>(null) }
    val selectedCloudMediaMap = remember { mutableStateMapOf<String, FileItem>() }
    var folderToDelete by remember { mutableStateOf<NestedCloudFolder?>(null) }
    var folderToRename by remember { mutableStateOf<NestedCloudFolder?>(null) }
    var renameFolderInput by remember { mutableStateOf("") }
    var showFabMenu by remember { mutableStateOf(false) }
    var showBundleDownloadDialog by remember { mutableStateOf(false) }
    var activeViewerIndex by remember { mutableStateOf<Int?>(null) }
    var backedUpFiles by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    val taskQueue by TransferManager.taskQueue.collectAsState()
    val backedUpSet by TransferManager.backedUpSet.collectAsState()
    val activeUploads by TransferManager.activeUploads.collectAsState()
    val bundleState by TransferManager.bundleDownloadState.collectAsState()

    val nestedFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val targetId = activeNestedFolderId
            val targetPathStr = CloudFolderManager.getFullFolderPathString(targetId)
            var displayName = "File_${System.currentTimeMillis()}"
            var sizeBytes = 0L
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                    if (c.moveToFirst()) {
                        val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                        if (nIdx >= 0) displayName = c.getString(nIdx) ?: displayName
                        if (sIdx >= 0) sizeBytes = c.getLong(sIdx)
                    }
                }
            } catch (_: Exception) {}

            val fItem = FileItem(
                id = uri.toString(),
                name = displayName,
                path = uri.toString(),
                sizeBytes = sizeBytes,
                lastModified = System.currentTimeMillis(),
                isDirectory = false,
                type = FileType.OTHER,
                isCloud = true
            )
            if (targetId != null) {
                CloudFolderManager.assignFileToFolder(context, fItem, targetId)
            }
            TransferManager.startUpload(context, fItem, targetFolderName = targetPathStr)
            Toast.makeText(context, "☁️ '$displayName' আপলোড হচ্ছে ($targetPathStr)", Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler(enabled = activeNestedFolderId != null && selectedCloudAlbum == null && activeViewerIndex == null) {
        val current = nestedFolders.firstOrNull { it.id == activeNestedFolderId }
        activeNestedFolderId = current?.parentId
    }

    fun runAllFilesAudit() {
        coroutineScope.launch {
            isAuditingAllFiles = true
            backupAudit = UniversalBackupAuditor.auditAllDeviceFiles(context)
            isAuditingAllFiles = false
        }
    }

    fun refreshCloudData() {
        coroutineScope.launch {
            val (albums, files) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val a = DeviceStorageManager.getMediaAlbums(context)
                val f = DeviceStorageManager.getBackedUpFiles(context)
                CloudFolderManager.organizeAllBackedUpFiles(context, f)
                // Merge CloudFolderManager files with backedUpFiles so Cloud Gallery shows 100% of Videos/Photos/Audio
                val merged = LinkedHashMap<String, FileItem>()
                f.forEach { merged[it.path.ifBlank { it.id }] = it }
                CloudFolderManager.folderFiles.value.forEach { ref ->
                    val key = ref.path.ifBlank { ref.id }
                    if (!merged.containsKey(key)) {
                        merged[key] = ref.toFileItem()
                    }
                }
                a to merged.values.sortedByDescending { it.lastModified }
            }
            allAlbums = albums
            backedUpFiles = files
        }
    }

    LaunchedEffect(authState) {
        refreshCloudData()
        runAllFilesAudit()
        if (authState is TelegramAuthState.Authenticated) {
            telegramManager.provisionCloudVault {
                telegramManager.syncBackedUpFilesFromTelegram(context) {
                    refreshCloudData()
                    runAllFilesAudit()
                }
            }
        }
    }

    LaunchedEffect(backedUpSet) {
        kotlinx.coroutines.delay(200)
        refreshCloudData()
        if (backupAudit != null) {
            backupAudit = UniversalBackupAuditor.auditAllDeviceFiles(context)
        }
    }

    val (userName, isConnected) = remember(authState) {
        when (val state = authState) {
            is TelegramAuthState.Authenticated -> {
                val name = listOfNotNull(state.user?.firstName, state.user?.lastName).joinToString(" ").ifBlank { "Telegram Cloud" }
                name to true
            }
            else -> "Telegram Cloud (Unlimited ∞)" to true
        }
    }

    if (streamingVideoFile != null) {
        com.teledrive.app.ui.components.InAppVideoPlayerDialog(
            file = streamingVideoFile!!,
            onDismiss = { streamingVideoFile = null }
        )
    }

    if (playingAudioFile != null) {
        com.teledrive.app.ui.components.InAppAudioPlayerDialog(
            file = playingAudioFile!!,
            onDismiss = { playingAudioFile = null }
        )
    }

    BackHandler(enabled = selectedCloudAlbum != null) {
        if (activeViewerIndex != null) {
            activeViewerIndex = null
        } else {
            selectedCloudAlbum = null
        }
    }

    // Fullscreen Interactive Photo Viewer with HorizontalPager (Swipe Next / Previous)
    if (selectedCloudAlbum != null && activeViewerIndex != null) {
        val album = selectedCloudAlbum!!
        val initialPage = activeViewerIndex!!.coerceIn(0, (album.items.size - 1).coerceAtLeast(0))
        val pagerState = rememberPagerState(initialPage = initialPage) {
            album.items.size
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val coroutineScope = rememberCoroutineScope()
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1
            ) { pageIndex ->
                val currentItem = album.items[pageIndex]
                var scale by remember(pageIndex) { mutableFloatStateOf(1f) }
                var offset by remember(pageIndex) { mutableStateOf(Offset.Zero) }
                LaunchedEffect(pagerState.currentPage) {
                    if (pagerState.currentPage != pageIndex) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                }
                var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

                val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
                    val newScale = (scale * zoomChange).coerceIn(1f, 4.5f)
                    scale = newScale
                    if (newScale > 1.05f) {
                        val maxX = (boxSize.width * (newScale - 1f)) / 2f
                        val maxY = (boxSize.height * (newScale - 1f)) / 2f
                        val nextX = offset.x + panChange.x
                        val nextY = offset.y + panChange.y
                        // If user swipes strongly past left/right edge while zoomed, switch photo!
                        if (nextX > maxX + 90f && pageIndex > 0) {
                            scale = 1f
                            offset = Offset.Zero
                            coroutineScope.launch { pagerState.animateScrollToPage(pageIndex - 1) }
                        } else if (nextX < -maxX - 90f && pageIndex < album.items.lastIndex) {
                            scale = 1f
                            offset = Offset.Zero
                            coroutineScope.launch { pagerState.animateScrollToPage(pageIndex + 1) }
                        } else {
                            offset = Offset(
                                x = nextX.coerceIn(-maxX, maxX),
                                y = nextY.coerceIn(-maxY, maxY)
                            )
                        }
                    } else {
                        offset = Offset.Zero
                    }
                }

                val imageModifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { boxSize = it }
                    .pointerInput(pageIndex) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            }
                        )
                    }
                    .transformable(state = transformableState, canPan = { scale > 1.05f })

                Box(
                    modifier = imageModifier,
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(currentItem.uriString.ifBlank { currentItem.path })
                            .crossfade(true)
                            .build(),
                        contentDescription = currentItem.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y
                            )
                    )
                }
            }

            // Always-accessible Left / Right Navigation Arrows (even when zoomed in!)
            if (pagerState.currentPage > 0) {
                IconButton(
                    onClick = {
                        coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 10.dp)
                        .size(42.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous Photo", tint = Color.White)
                }
            }
            if (pagerState.currentPage < album.items.lastIndex) {
                IconButton(
                    onClick = {
                        coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                        .size(42.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next Photo", tint = Color.White)
                }
            }

            // Top Header Bar
            val currentPageItem = album.items.getOrNull(pagerState.currentPage)
            val isCurrentBackedUp = currentPageItem?.backupStatus == BackupStatus.BACKED_UP

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { activeViewerIndex = null },
                        modifier = Modifier
                            .size(36.dp)
                            .background(Color.White.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close", tint = Color.White)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "${pagerState.currentPage + 1} / ${album.items.size}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = currentPageItem?.name ?: "",
                            color = Color.LightGray,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrentBackedUp) Color(0xFF10B981) else Color(0xFFF59E0B)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isCurrentBackedUp) Icons.Rounded.CloudDone else Icons.Rounded.CloudUpload,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isCurrentBackedUp) "Backed Up" else "Pending",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Bottom Action Bar
            if (currentPageItem != null && !isCurrentBackedUp) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF10B981),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp)
                        .clickable {
                            val uploadPath = currentPageItem.uriString.ifBlank { currentPageItem.path }
                            TransferManager.startUpload(
                                context = context,
                                fileItem = FileItem(
                                    id = currentPageItem.id,
                                    name = currentPageItem.name,
                                    path = uploadPath,
                                    sizeBytes = currentPageItem.sizeBytes,
                                    lastModified = currentPageItem.dateTakenMs,
                                    isDirectory = false,
                                    type = if (currentPageItem.isVideo) FileType.VIDEO else FileType.IMAGE
                                ),
                                targetFolderName = album.name
                            )
                            Toast.makeText(context, "টেলিগ্রাম ক্লাউডে আপলোড শুরু হয়েছে! ☁️", Toast.LENGTH_SHORT).show()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("টেলিগ্রাম ক্লাউডে ব্যাকআপ করুন", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
        return
    }

    // Detail Album View with Clean Backed Up vs Pending Indicators
    if (selectedCloudAlbum != null) {
        val album = selectedCloudAlbum!!
        val backedUpCount = remember(album.items, backedUpSet) {
            album.items.count { backedUpSet.contains(it.path) || backedUpSet.contains(it.uriString) }
        }
        val pendingCount = album.items.size - backedUpCount

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp
                )
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { selectedCloudAlbum = null },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📁 ${album.name}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Cloud Vault: $backedUpCount Backed Up • $pendingCount Pending",
                        fontSize = 11.sp,
                        color = if (pendingCount == 0) Color(0xFF10B981) else Color(0xFFF59E0B),
                        fontWeight = FontWeight.Medium
                    )
                }

                // Backup All Button
                if (pendingCount > 0) {
                    Button(
                        onClick = {
                            val pendingItems = album.items.filter { !backedUpSet.contains(it.path) && !backedUpSet.contains(it.uriString) }
                            val requests = pendingItems.mapNotNull { pendingItem ->
                                val uploadPath = pendingItem.uriString.ifBlank { pendingItem.path }
                                val f = File(pendingItem.path)
                                val fileItem = FileItem(
                                    id = pendingItem.id,
                                    name = pendingItem.name,
                                    path = uploadPath,
                                    sizeBytes = if (pendingItem.sizeBytes > 0L) pendingItem.sizeBytes else if (f.exists()) f.length() else 1024L,
                                    lastModified = pendingItem.dateTakenMs,
                                    isDirectory = false,
                                    type = if (pendingItem.isVideo) FileType.VIDEO else FileType.IMAGE
                                )
                                fileItem to album.name
                            }
                            if (requests.isNotEmpty()) {
                                TransferManager.enqueueBatchUploadRequests(context, requests)
                                Toast.makeText(context, "☁️ ${album.name}-এর ${requests.size}টি ছবি ব্যাকআপ শুরু হয়েছে!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sync All (${pendingCount})", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Grid of Photos with Clear Cloud Indicators
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(album.items) { item ->
                    val isBackedUp = backedUpSet.contains(item.path) || backedUpSet.contains(item.uriString)
                    val isSyncing = activeUploads.containsKey(item.path) || activeUploads.containsKey(item.uriString)
                    val isPending = taskQueue.any { (it.fileItem.path == item.path || it.fileItem.id == item.id) && it.state == TransferState.PENDING }
                    val currentProgress = activeUploads[item.path] ?: activeUploads[item.uriString] ?: 0f

                    val liveStatus = when {
                        isBackedUp -> BackupStatus.BACKED_UP
                        isSyncing -> BackupStatus.SYNCING
                        isPending -> BackupStatus.PENDING
                        else -> BackupStatus.NOT_BACKED_UP
                    }

                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(
                            1.dp,
                            when (liveStatus) {
                                BackupStatus.BACKED_UP -> Color(0xFF10B981).copy(alpha = 0.7f)
                                BackupStatus.SYNCING -> Color(0xFF0284C7).copy(alpha = 0.8f)
                                BackupStatus.PENDING -> Color(0xFFD97706).copy(alpha = 0.7f)
                                BackupStatus.NOT_BACKED_UP -> Color(0xFF475569).copy(alpha = 0.4f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clickable {
                                activeViewerIndex = album.items.indexOf(item)
                            }
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            if (item.isVideo) {
                                com.teledrive.app.ui.components.RealVideoThumbnail(
                                    pathOrUri = item.path.ifBlank { item.uriString },
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(28.dp)
                                        .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            } else {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(item.uriString.ifBlank { item.path })
                                        .size(320)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = item.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Status Pill Badge (Top-End)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when (liveStatus) {
                                            BackupStatus.BACKED_UP -> Color(0xFF10B981)
                                            BackupStatus.SYNCING -> Color(0xFF0284C7)
                                            BackupStatus.PENDING -> Color(0xFFD97706)
                                            BackupStatus.NOT_BACKED_UP -> Color.Black.copy(alpha = 0.65f)
                                        }
                                    )
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    when (liveStatus) {
                                        BackupStatus.BACKED_UP -> {
                                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Backed Up", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                        BackupStatus.SYNCING -> {
                                            CircularProgressIndicator(color = Color.White, strokeWidth = 1.5.dp, modifier = Modifier.size(10.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("${(currentProgress * 100).toInt()}%", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                        BackupStatus.PENDING -> {
                                            Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = Color.White, modifier = Modifier.size(10.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("In Queue", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                        BackupStatus.NOT_BACKED_UP -> {
                                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("Pending", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // File Name Strip (Bottom)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = item.name,
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        return
    }

    if (showAuditDialog && backupAudit != null) {
        UniversalBackupAuditDialog(
            audit = backupAudit!!,
            onRefreshAudit = { runAllFilesAudit() },
            onDismiss = { showAuditDialog = false }
        )
    }

    if (showSecretVaultDialog) {
        com.teledrive.app.ui.components.SecretCloudVaultDialog(
            onDismiss = { showSecretVaultDialog = false }
        )
    }

    if (showCloudImportDialog) {
        com.teledrive.app.ui.components.CloudImportDialog(
            onDismiss = { showCloudImportDialog = false }
        )
    }

    if (showProfileDialog) {
        com.teledrive.app.ui.components.DeviceProfileQuickDialog(
            activeProfileName = activeProfileName,
            autoOffloadActive = autoOffloadActive,
            onDismiss = { showProfileDialog = false }
        )
    }

    if (showMoveFolderPicker && selectedCloudMediaMap.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showMoveFolderPicker = false },
            title = { Text("Move ${selectedCloudMediaMap.size} item(s) to Folder", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(nestedFolders) { targetFolder ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().clickable {
                                val list = selectedCloudMediaMap.values.toList()
                                list.forEach {
                                    CloudFolderManager.moveFileToFolder(context, it.path.ifBlank { it.id }, targetFolder.id)
                                }
                                selectedCloudMediaMap.clear()
                                showMoveFolderPicker = false
                                Toast.makeText(context, "📂 Moved ${list.size} item(s) to '${targetFolder.name}'", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text(
                                text = "📁 ${targetFolder.name}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoveFolderPicker = false }) { Text("Cancel") }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (folderToDelete != null) {
        val fDel = folderToDelete!!
        AlertDialog(
            onDismissRequest = { folderToDelete = null },
            title = { Text("ফোল্ডার ডিলিট করবেন?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "'${fDel.name}' এবং এর ভেতরের সব সাব-ফোল্ডার ডিলিট হয়ে যাবে। আপনি কি নিশ্চিত?",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        CloudFolderManager.deleteFolder(context, fDel.id)
                        if (activeNestedFolderId == fDel.id) activeNestedFolderId = fDel.parentId
                        Toast.makeText(context, "🗑️ '${fDel.name}' ডিলিট হয়েছে", Toast.LENGTH_SHORT).show()
                        folderToDelete = null
                    }
                ) {
                    Text("Delete", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToDelete = null }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (folderToRename != null) {
        val fRen = folderToRename!!
        AlertDialog(
            onDismissRequest = { folderToRename = null },
            title = { Text("ফোল্ডারের নাম পরিবর্তন", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = renameFolderInput,
                    onValueChange = { renameFolderInput = it },
                    label = { Text("New Folder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (renameFolderInput.isNotBlank()) {
                            CloudFolderManager.renameFolder(context, fRen.id, renameFolderInput.trim())
                            Toast.makeText(context, "✓ নাম পরিবর্তন হয়েছে", Toast.LENGTH_SHORT).show()
                        }
                        folderToRename = null
                    }
                ) {
                    Text("Save", color = BrandAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { folderToRename = null }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    if (showNewFolderDialog) {
        val parentPathLabel = CloudFolderManager.getFullFolderPathString(newFolderParentId)
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = {
                Column {
                    Text(
                        if (newFolderParentId == null) "নতুন ফোল্ডার তৈরি করুন" else "ভেতরে সাব-ফোল্ডার তৈরি করুন",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                    if (newFolderParentId != null) {
                        Text(
                            text = "📁 $parentPathLabel / ...",
                            fontSize = 11.sp,
                            color = BrandAccent,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder Name (যেমন: Important, 2026)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            val created = CloudFolderManager.createFolder(context, newFolderName.trim(), newFolderParentId)
                            Toast.makeText(
                                context,
                                "📁 '${created.name}' ফোল্ডার তৈরি হয়েছে!",
                                Toast.LENGTH_SHORT
                            ).show()
                            newFolderName = ""
                        }
                        showNewFolderDialog = false
                    }
                ) {
                    Text("Create", color = BrandAccent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Unlimited Nested Multi-Level Folder Explorer (e.g., Screenshots -> Important -> 2026)
    if (activeNestedFolderId != null) {
        val currentFolder = nestedFolders.firstOrNull { it.id == activeNestedFolderId }
        val breadcrumbs = remember(activeNestedFolderId, nestedFolders) {
            CloudFolderManager.getBreadcrumbPath(activeNestedFolderId)
        }
        val childSubFolders = remember(activeNestedFolderId, nestedFolders, isVaultUnlocked, hiddenFolderIds, viewingProfileName) {
            val strict = com.teledrive.app.storage.DeviceProfileManager.isStrictIsolationEnabled(context)
            nestedFolders.filter {
                it.parentId == activeNestedFolderId &&
                    (!strict || it.profileName.isBlank() || it.profileName.equals(viewingProfileName, ignoreCase = true)) &&
                    (isVaultUnlocked || !com.teledrive.app.security.CloudCryptoManager.isFolderHidden(it.id, it.name))
            }
        }
        val filesInHere = remember(activeNestedFolderId, nestedFolderFiles) {
            nestedFolderFiles.filter { it.folderId == activeNestedFolderId }.map { it.toFileItem() }
        }
        val fullPathStr = CloudFolderManager.getFullFolderPathString(activeNestedFolderId)

        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 80.dp
                )
        ) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { activeNestedFolderId = currentFolder?.parentId },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📁 ${currentFolder?.name ?: "Folder"}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${childSubFolders.size} সাব-ফোল্ডার • ${filesInHere.size} ফাইল",
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8)
                    )
                }

                // + Sub-Folder Button inside this folder
                Button(
                    onClick = {
                        newFolderParentId = activeNestedFolderId
                        newFolderName = ""
                        showNewFolderDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("+ Sub-Folder", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Clickable Breadcrumb Trail (Drive > Screenshots > Important > 2026)
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.clickable { activeNestedFolderId = null }
                    ) {
                        Text(
                            text = "☁️ Drive",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = BrandAccent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                items(breadcrumbs) { crumb ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(" › ", color = Color.Gray, fontSize = 13.sp)
                        val isLast = crumb.id == activeNestedFolderId
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isLast) BrandAccent.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.clickable { activeNestedFolderId = crumb.id }
                        ) {
                            Text(
                                text = crumb.name,
                                fontSize = 11.sp,
                                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                                color = if (isLast) BrandAccent else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Upload into this nested folder button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { nestedFilePickerLauncher.launch("*/*") },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("এই ফোল্ডারে ফাইল আপলোড করুন", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (childSubFolders.isEmpty() && filesInHere.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("📂", fontSize = 36.sp)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("ফোল্ডারটি খালি আছে", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "উপরের '+ Sub-Folder' বাটনে ট্যাপ করে '${currentFolder?.name}'-এর ভেতরে আরেকটি ফোল্ডার তৈরি করুন, অথবা ফাইল আপলোড করুন।",
                                    fontSize = 11.sp,
                                    color = Color.Gray,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }

                // Sub-Folders List
                if (childSubFolders.isNotEmpty()) {
                    item {
                        Text(
                            "সাব-ফোল্ডারসমূহ (${childSubFolders.size})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    items(childSubFolders) { sub ->
                        val subCount = nestedFolders.count { it.parentId == sub.id }
                        val fileCount = nestedFolderFiles.count { it.folderId == sub.id }
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activeNestedFolderId = sub.id }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .background(BrandAccent.copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = BrandAccent, modifier = Modifier.size(22.dp))
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(sub.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            "$subCount সাব-ফোল্ডার • $fileCount ফাইল",
                                            fontSize = 11.sp,
                                            color = Color.Gray
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    var menuExpanded by remember { mutableStateOf(false) }
                                    Box {
                                        IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = Color.Gray, modifier = Modifier.size(18.dp))
                                        }
                                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                            DropdownMenuItem(
                                                text = { Text("Rename") },
                                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                onClick = {
                                                    menuExpanded = false
                                                    renameFolderInput = sub.name
                                                    folderToRename = sub
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Delete", color = Color(0xFFEF4444)) },
                                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFEF4444)) },
                                                onClick = {
                                                    menuExpanded = false
                                                    folderToDelete = sub
                                                }
                                            )
                                        }
                                    }
                                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray)
                                }
                            }
                        }
                    }
                }

                // Files inside this nested folder
                if (filesInHere.isNotEmpty()) {
                    item {
                        Text(
                            "ফাইলসমূহ (${filesInHere.size}) • $fullPathStr",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(filesInHere) { file ->
                        FileListItem(
                            file = file,
                            onClick = { onOpenFile(file) }
                        )
                    }
                }
            }
        }
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 92.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Compact Top Header + Audit Pill
        item {
            val audit = backupAudit
            Column(modifier = Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Cloud Drive",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp).clickable { showProfileDialog = true }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(if (autoOffloadActive) Color(0xFF10B981) else SuccessGreen, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "📱 $viewingProfileName" + if (autoOffloadActive) " • Zero-Local ⚡" else " • Tap to switch",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Slim Audit Chip (Tap for Full Device File Audit)
                    Surface(
                        color = when {
                            audit == null || isAuditingAllFiles -> Color(0xFF0284C7).copy(alpha = 0.14f)
                            audit.isAllBackedUp -> SuccessGreen.copy(alpha = 0.15f)
                            else -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.clickable {
                            if (audit != null) showAuditDialog = true else runAllFilesAudit()
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isAuditingAllFiles) {
                                CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = Color(0xFF38BDF8))
                            } else {
                                Icon(
                                    imageVector = if (audit?.isAllBackedUp == true) Icons.Rounded.Verified else Icons.AutoMirrored.Rounded.FactCheck,
                                    contentDescription = "Audit",
                                    tint = if (audit?.isAllBackedUp == true) SuccessGreen else Color(0xFFF59E0B),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = when {
                                    isAuditingAllFiles || audit == null -> "Checking..."
                                    audit.isAllBackedUp -> "All Synced ✓"
                                    else -> "${audit.pendingFiles} বাকি • Audit"
                                },
                                color = when {
                                    isAuditingAllFiles || audit == null -> Color(0xFF38BDF8)
                                    audit.isAllBackedUp -> SuccessGreen
                                    else -> Color(0xFFF59E0B)
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Global Cloud Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search folders, photos, videos, audio...", fontSize = 13.sp, color = Color.Gray) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search", tint = BrandAccent, modifier = Modifier.size(20.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BrandAccent,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                ),
                modifier = Modifier.fillMaxWidth()
            )
            // #1 Quick Search History Chips
            val searchPrefs = remember { context.getSharedPreferences("teledrive_search_history", android.content.Context.MODE_PRIVATE) }
            var historyCsv by remember { mutableStateOf(searchPrefs.getString("history_csv", "NID,Receipt,Passport,Video") ?: "") }
            LaunchedEffect(searchQuery) {
                val q = searchQuery.trim()
                if (q.length >= 3) {
                    val existing = historyCsv.split(",").map { it.trim() }.filter { it.isNotBlank() && !it.equals(q, ignoreCase = true) }
                    val updated = (listOf(q) + existing).take(4).joinToString(",")
                    historyCsv = updated
                    searchPrefs.edit().putString("history_csv", updated).apply()
                }
            }
            val historyList = remember(historyCsv) { historyCsv.split(",").map { it.trim() }.filter { it.isNotBlank() } }
            if (historyList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(historyList.size) { idx ->
                        val term = historyList[idx]
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            onClick = { searchQuery = term }
                        ) {
                            Text(term, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
            }
        }

        // Clean 3-Tab Pill Switcher (Folders • Gallery • Recent) — Zero Clutter!
        item {
            val mainTabs = listOf(
                Triple("Folders", Icons.Rounded.FolderCopy, 0),
                Triple("Gallery", Icons.Rounded.PhotoLibrary, 1),
                Triple("Recent", Icons.Rounded.History, 2)
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    mainTabs.forEach { (label, iconVec, idx) ->
                        val isSel = cloudMainTab == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) BrandAccent else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { cloudMainTab = idx }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = iconVec,
                                    contentDescription = label,
                                    tint = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // v12.15 Modular 2-Column Cloud Quick Action Cards (Secret Vault + Cloud Import)
        item {
            com.teledrive.app.ui.components.CloudQuickActionCardsRow(
                isVaultUnlocked = isVaultUnlocked,
                hiddenFoldersCount = hiddenFolderIds.size,
                onOpenVault = { showSecretVaultDialog = true },
                onOpenImport = { showCloudImportDialog = true }
            )
        }

        // TAB 0: FOLDERS (Nested Folders Grid with Delete/Rename + Cloud Photo Albums)
        if (cloudMainTab == 0) {
        item {
            val rootNestedFolders = remember(nestedFolders, searchQuery, isVaultUnlocked, hiddenFolderIds, viewingProfileName) {
                val strict = com.teledrive.app.storage.DeviceProfileManager.isStrictIsolationEnabled(context)
                val roots = nestedFolders.filter {
                    it.parentId == null &&
                        (!strict || it.profileName.isBlank() || it.profileName.equals(viewingProfileName, ignoreCase = true)) &&
                        (isVaultUnlocked || !com.teledrive.app.security.CloudCryptoManager.isFolderHidden(it.id, it.name))
                }
                if (searchQuery.isBlank()) roots else roots.filter { it.name.contains(searchQuery, ignoreCase = true) }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "My Cloud Folders",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "ফোল্ডারে ঢুকে আনলিমিটেড সাব-ফোল্ডার ও ডিলিট/রিনেম করুন",
                            fontSize = 10.sp,
                            color = Color.Gray
                        )
                    }
                    TextButton(
                        onClick = {
                            newFolderParentId = null
                            newFolderName = ""
                            showNewFolderDialog = true
                        }
                    ) {
                        Text("+ New Folder", color = BrandAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rootNestedFolders.chunked(2).forEach { rowFolders ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowFolders.forEach { folder ->
                                val subCount = nestedFolders.count { it.parentId == folder.id }
                                val fileCount = nestedFolderFiles.count { it.folderId == folder.id }
                                var menuOpen by remember { mutableStateOf(false) }

                                Card(
                                    modifier = Modifier
                                        .weight(1f)
                                        .bounceClick()
                                        .clickable { activeNestedFolderId = folder.id },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            var folderColorHex by remember(folder.id) { mutableLongStateOf(CloudFolderManager.getFolderColorHex(context, folder.id)) }
                                            var showRenameFolderDialog by remember { mutableStateOf(false) }
                                            var renameInput by remember(folder.name) { mutableStateOf(folder.name) }
                                            if (showRenameFolderDialog) {
                                                AlertDialog(
                                                    onDismissRequest = { showRenameFolderDialog = false },
                                                    containerColor = Color(0xFF141824),
                                                    title = { Text("Rename Folder", color = Color.White, fontWeight = FontWeight.Bold) },
                                                    text = {
                                                        OutlinedTextField(
                                                            value = renameInput,
                                                            onValueChange = { renameInput = it },
                                                            singleLine = true,
                                                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                                        )
                                                    },
                                                    confirmButton = {
                                                        Button(onClick = {
                                                            CloudFolderManager.renameFolder(context, folder.id, renameInput)
                                                            refreshCloudData()
                                                            showRenameFolderDialog = false
                                                        }) { Text("Save") }
                                                    },
                                                    dismissButton = {
                                                        TextButton(onClick = { showRenameFolderDialog = false }) { Text("Cancel", color = Color.Gray) }
                                                    }
                                                )
                                            }
                                            val folderTint = Color(folderColorHex)
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .background(folderTint.copy(alpha = 0.16f), RoundedCornerShape(9.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = folderTint, modifier = Modifier.size(20.dp))
                                            }

                                            Box {
                                                IconButton(
                                                    onClick = { menuOpen = true },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Folder Menu", tint = Color.Gray, modifier = Modifier.size(17.dp))
                                                }
                                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                                    DropdownMenuItem(
                                                        text = { Text("✏️ Rename Folder") },
                                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color(0xFF38BDF8)) },
                                                        onClick = {
                                                            menuOpen = false
                                                            showRenameFolderDialog = true
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("🎨 Cycle Color Tag") },
                                                        leadingIcon = { Icon(Icons.Rounded.Palette, contentDescription = null, tint = folderTint) },
                                                        onClick = {
                                                            menuOpen = false
                                                            val palette = listOf(0xFF38BDF8L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L)
                                                            val nextColor = palette[(palette.indexOf(folderColorHex) + 1) % palette.size]
                                                            folderColorHex = nextColor
                                                            CloudFolderManager.setFolderColorHex(context, folder.id, nextColor)
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Export Folder (.zip) 📦") },
                                                        leadingIcon = { Icon(Icons.Rounded.FolderZip, contentDescription = null) },
                                                        onClick = {
                                                            menuOpen = false
                                                            coroutineScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                                                val zipFile = CloudFolderManager.exportFolderAsZip(context, folder.id, folder.name)
                                                                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                                                    Toast.makeText(
                                                                        context,
                                                                        if (zipFile != null) "📦 Exported: Downloads/TeleDrive_Downloads/${zipFile.name}" else "No local cached files in folder to ZIP",
                                                                        Toast.LENGTH_LONG
                                                                    ).show()
                                                                }
                                                            }
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Hide in Secret Vault 🔒") },
                                                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                                        onClick = {
                                                            menuOpen = false
                                                            com.teledrive.app.security.CloudCryptoManager.hideFolderInVault(context, folder.id)
                                                            Toast.makeText(context, "'${folder.name}' hidden in Secret Vault 🔒", Toast.LENGTH_SHORT).show()
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Rename") },
                                                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                        onClick = {
                                                            menuOpen = false
                                                            renameFolderInput = folder.name
                                                            folderToRename = folder
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = { Text("Delete", color = Color(0xFFEF4444)) },
                                                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFEF4444)) },
                                                        onClick = {
                                                            menuOpen = false
                                                            folderToDelete = folder
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = folder.name,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "$subCount সাব-ফোল্ডার • $fileCount ফাইল",
                                                fontSize = 10.sp,
                                                color = Color.Gray
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowFolders.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        }

        // TAB 1: DEDICATED CLOUD MEDIA GALLERY (Photos • Videos • Audio) — Lazy Virtualized for 120fps!
        if (cloudMainTab == 1) {
            val minBytes = cloudSizeFilterMb * 1024L * 1024L
            val cloudPhotos = backedUpFiles.filter {
                it.type == FileType.IMAGE && it.sizeBytes >= minBytes && (searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true))
            }
            val cloudVideos = backedUpFiles.filter {
                it.type == FileType.VIDEO && it.sizeBytes >= minBytes && (searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true))
            }
            val cloudAudio = backedUpFiles.filter {
                it.type == FileType.AUDIO && it.sizeBytes >= minBytes && (searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true))
            }

            item(key = "cloud_gallery_header") {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        listOf(0 to "All Sizes", 10 to "> 10 MB", 100 to "> 100 MB").forEach { (mb, lbl) ->
                            val active = cloudSizeFilterMb == mb
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) Color(0xFF38BDF8) else MaterialTheme.colorScheme.surfaceVariant,
                                onClick = { cloudSizeFilterMb = mb }
                            ) {
                                Text(lbl, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) Color(0xFF021627) else MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Cloud Media Gallery",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "তারিখ অনুযায়ী সাজানো • বড়/ছোট ভিউ পরিবর্তন করুন",
                                fontSize = 10.5.sp,
                                color = Color.Gray
                            )
                        }

                        // Multi-Style View Switcher: 1x Large, 2x Medium, 3x Compact
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = BrandAccent.copy(alpha = 0.14f),
                            modifier = Modifier.clickable {
                                cloudGalleryCols = when (cloudGalleryCols) {
                                    1 -> 2
                                    2 -> 3
                                    else -> 1
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (cloudGalleryCols) {
                                        1 -> Icons.Rounded.ViewAgenda
                                        2 -> Icons.Rounded.GridView
                                        else -> Icons.Rounded.Apps
                                    },
                                    contentDescription = "Switch View",
                                    tint = BrandAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = when (cloudGalleryCols) {
                                        1 -> "1x বড়"
                                        2 -> "2x মাঝারি"
                                        else -> "3x ছোট"
                                    },
                                    color = BrandAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Sleek Segmented Tabs for Cloud Photos / Videos / Audio
                    val galleryTabs = listOf(
                        Triple("Photos", Icons.Rounded.PhotoLibrary, cloudPhotos.size),
                        Triple("Videos", Icons.Rounded.PlayCircle, cloudVideos.size),
                        Triple("Audio", Icons.Rounded.MusicNote, cloudAudio.size)
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            galleryTabs.forEachIndexed { idx, (label, iconVec, cnt) ->
                                val isSel = cloudGalleryTab == idx
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSel) BrandAccent else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { cloudGalleryTab = idx }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = iconVec,
                                            contentDescription = label,
                                            tint = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "$label ($cnt)",
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val rawMediaList = when (cloudGalleryTab) {
                0 -> cloudPhotos
                1 -> cloudVideos
                else -> cloudAudio
            }.sortedByDescending { it.lastModified }

            val folderNameById = nestedFolders.associate { it.id to it.name }
            val folderIdByFilePath = nestedFolderFiles.associate { it.path to it.folderId }
            fun resolveMediaFolderName(item: FileItem): String {
                val fId = folderIdByFilePath[item.path] ?: folderIdByFilePath[item.id]
                val mapped = fId?.let { folderNameById[it] }
                if (!mapped.isNullOrBlank()) return mapped
                val parent = java.io.File(item.path).parentFile?.name
                return if (!parent.isNullOrBlank() && parent != "0" && parent != "emulated") parent else "Cloud"
            }

            val folderCounts = rawMediaList.groupingBy { resolveMediaFolderName(it) }.eachCount().entries
                .sortedByDescending { it.value }

            val activeMediaList = if (selectedCloudFolderFilter == null) rawMediaList
                else rawMediaList.filter { resolveMediaFolderName(it) == selectedCloudFolderFilter }

            // v12.19 Non-Blocking Cloud Gallery Multi-Select Action Bar
            if (selectedCloudMediaMap.isNotEmpty()) {
                item(key = "cloud_gallery_multiselect_bar") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF161B26),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${selectedCloudMediaMap.size} selected",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(
                                    onClick = { showMoveFolderPicker = true },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("📂 Move", color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = {
                                        val list = selectedCloudMediaMap.values.toList()
                                        list.forEach { TransferManager.startDownload(context, it) }
                                        selectedCloudMediaMap.clear()
                                        Toast.makeText(context, "⬇️ Downloading ${list.size} item(s)...", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("⬇️ Download", color = Color(0xFF38BDF8), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = {
                                        val list = selectedCloudMediaMap.values.toList()
                                        list.forEach {
                                            com.teledrive.app.security.CloudCryptoManager.hideFileInVault(context, it.path.ifBlank { it.name })
                                        }
                                        selectedCloudMediaMap.clear()
                                        Toast.makeText(context, "🔒 Moved ${list.size} to Secret Vault!", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("🔒 Vault", color = Color(0xFFA855F7), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = {
                                        val list = selectedCloudMediaMap.values.toList()
                                        val clipMgr = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val summary = list.joinToString("\n") {
                                            "☁️ TeleDrive Cloud: ${it.name} (${DeviceStorageManager.formatSize(it.sizeBytes)})"
                                        }
                                        clipMgr.setPrimaryClip(ClipData.newPlainText("TeleDrive Share", summary))
                                        selectedCloudMediaMap.clear()
                                        Toast.makeText(context, "🔗 Copied ${list.size} Cloud Share card(s)!", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("🔗 Share", color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = {
                                        val list = selectedCloudMediaMap.values.toList()
                                        val tg = com.teledrive.app.telegram.TelegramManager.getInstance(context)
                                        list.forEach { tg.deleteCloudMessageByName(it.name) }
                                        selectedCloudMediaMap.clear()
                                        Toast.makeText(context, "🗑️ Requested Telegram Vault delete for ${list.size} item(s)", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("🗑️", fontSize = 12.sp)
                                }
                                TextButton(
                                    onClick = { selectedCloudMediaMap.clear() },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("✕", color = Color.Gray, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }

            // v12.18 Date / Folder Toggle + 1-Tap Folder Filter Chips
            if (rawMediaList.isNotEmpty()) {
                item(key = "cloud_gallery_folder_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (!cloudGalleryGroupByFolder) BrandAccent else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable { cloudGalleryGroupByFolder = false }
                                ) {
                                    Text(
                                        text = "📅 By Date",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (!cloudGalleryGroupByFolder) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            item {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (cloudGalleryGroupByFolder) Color(0xFF10B981) else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable { cloudGalleryGroupByFolder = true }
                                ) {
                                    Text(
                                        text = "📁 By Folder",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (cloudGalleryGroupByFolder) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            item {
                                val isAll = selectedCloudFolderFilter == null
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isAll) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.clickable { selectedCloudFolderFilter = null }
                                ) {
                                    Text(
                                        text = "All (${rawMediaList.size})",
                                        fontSize = 11.sp,
                                        fontWeight = if (isAll) FontWeight.Bold else FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            items(folderCounts.size) { fIdx ->
                                val (fName, fCnt) = folderCounts[fIdx]
                                val isSel = selectedCloudFolderFilter == fName
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSel) BrandAccent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.clickable {
                                        selectedCloudFolderFilter = if (isSel) null else fName
                                    }
                                ) {
                                    Text(
                                        text = "📁 $fName ($fCnt)",
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val groupedByDate = if (cloudGalleryGroupByFolder) {
                activeMediaList.groupBy { "📁 ${resolveMediaFolderName(it)}" }
            } else {
                activeMediaList.groupBy { formatCloudDateGroupHeader(it.lastModified) }
            }

            if (activeMediaList.isEmpty()) {
                item(key = "cloud_gallery_empty") {
                    Text(
                        text = when (cloudGalleryTab) {
                            0 -> "ক্লাউডে কোনো ছবি এখনো ব্যাকআপ করা নেই"
                            1 -> "ক্লাউডে কোনো ভিডিও এখনো ব্যাকআপ করা নেই"
                            else -> "ক্লাউডে কোনো অডিও ফাইল এখনো ব্যাকআপ করা নেই"
                        },
                        color = Color.Gray,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                }
            } else {
                val cols = cloudGalleryCols
                groupedByDate.forEach { (dateLabel, dateItems) ->
                    item(key = "date_hdr_${cloudGalleryTab}_$dateLabel") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${dateItems.size} টি",
                                fontSize = 11.sp,
                                color = Color.Gray
                            )
                        }
                    }

                    val rows = dateItems.chunked(cols)
                    items(rows, key = { row -> "row_${cloudGalleryTab}_${cols}_${row.first().id}" }) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowItems.forEach { mediaItem ->
                                val itemHeight = when (cols) {
                                    1 -> if (cloudGalleryTab == 2) 84.dp else 210.dp
                                    2 -> 145.dp
                                    else -> 108.dp
                                }
                                val isMediaSel = selectedCloudMediaMap.containsKey(mediaItem.id.ifBlank { mediaItem.path })
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (cloudGalleryTab == 2) Color(0xFF1E1B3A) else Color(0xFF0F172A)
                                    ),
                                    border = BorderStroke(
                                        if (isMediaSel) 2.5.dp else 0.8.dp,
                                        if (isMediaSel) Color(0xFF38BDF8) else when (cloudGalleryTab) {
                                            0 -> Color(0xFF10B981).copy(alpha = 0.45f)
                                            1 -> Color(0xFF38BDF8).copy(alpha = 0.45f)
                                            else -> Color(0xFF8B5CF6).copy(alpha = 0.45f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(itemHeight)
                                        .bounceClick()
                                        .combinedClickable(
                                            onClick = {
                                                val key = mediaItem.id.ifBlank { mediaItem.path }
                                                if (selectedCloudMediaMap.isNotEmpty()) {
                                                    if (isMediaSel) selectedCloudMediaMap.remove(key) else selectedCloudMediaMap[key] = mediaItem
                                                } else {
                                                    when (cloudGalleryTab) {
                                                        0 -> onOpenFile(mediaItem)
                                                        1 -> streamingVideoFile = mediaItem
                                                        else -> playingAudioFile = mediaItem
                                                    }
                                                }
                                            },
                                            onLongClick = {
                                                val key = mediaItem.id.ifBlank { mediaItem.path }
                                                if (isMediaSel) selectedCloudMediaMap.remove(key) else selectedCloudMediaMap[key] = mediaItem
                                            }
                                        )
                                ) {
                                    if (cloudGalleryTab == 2 && cols == 1) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                com.teledrive.app.ui.components.RealAudioThumbnail(
                                                    pathOrUri = mediaItem.path,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = mediaItem.name,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Spacer(modifier = Modifier.height(3.dp))
                                                Text(
                                                    text = "${formatCloudDocTime(mediaItem.lastModified)} • ${DeviceStorageManager.formatSize(mediaItem.sizeBytes)}",
                                                    color = Color(0xFFA78BFA),
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF8B5CF6)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = Color.White, modifier = Modifier.size(22.dp))
                                            }
                                        }
                                    } else {
                                        Box(modifier = Modifier.fillMaxSize()) {
                                            when (cloudGalleryTab) {
                                                0 -> {
                                                    val thumbPath = remember(mediaItem.path, mediaItem.name) {
                                                        val f = java.io.File(mediaItem.path)
                                                        if (f.exists()) mediaItem.path
                                                        else com.teledrive.app.storage.DeviceProfileManager.getOfflineThumbFile(context, mediaItem.path, mediaItem.name)?.absolutePath
                                                            ?: mediaItem.path
                                                    }
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(context)
                                                            .data(thumbPath)
                                                            .size(if (cols == 1) 720 else 320)
                                                            .crossfade(true)
                                                            .build(),
                                                        contentDescription = mediaItem.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                1 -> com.teledrive.app.ui.components.RealVideoThumbnail(
                                                    pathOrUri = mediaItem.path,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                                else -> com.teledrive.app.ui.components.RealAudioThumbnail(
                                                    pathOrUri = mediaItem.path,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }

                                            if (cloudGalleryTab == 1 || cloudGalleryTab == 2) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.Center)
                                                        .size(if (cols == 1) 48.dp else 34.dp)
                                                        .clip(CircleShape)
                                                        .background(Color.Black.copy(alpha = 0.6f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.PlayArrow,
                                                        contentDescription = "Play",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(if (cols == 1) 28.dp else 20.dp)
                                                    )
                                                }
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(5.dp)
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF10B981)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                            }

                                            if (cols <= 2 || cloudGalleryTab != 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomCenter)
                                                        .fillMaxWidth()
                                                        .background(Color.Black.copy(alpha = 0.68f))
                                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                                ) {
                                                    Column {
                                                        Text(
                                                            text = mediaItem.name,
                                                            color = Color.White,
                                                            fontSize = if (cols == 1) 12.sp else 10.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (cols == 1) {
                                                            Text(
                                                                text = "${formatCloudDocTime(mediaItem.lastModified)} • ${DeviceStorageManager.formatSize(mediaItem.sizeBytes)}",
                                                                color = Color.LightGray,
                                                                fontSize = 10.sp
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            repeat(cols - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // TAB 0 CONTINUED: Cloud Photo Albums
        if (cloudMainTab == 0) {
        item {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Cloud Photo & Video Albums (টেলিগ্রাম ব্যাকআপ)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val displayAlbums = allAlbums

                    if (displayAlbums.isEmpty()) {
                        item {
                            Text("গ্যালারিতে কোনো অ্যালবাম পাওয়া যায়নি", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                        }
                    } else {
                        items(displayAlbums) { album ->
                        val backedUp = album.items.count { backedUpSet.contains(it.path) || backedUpSet.contains(it.uriString) }
                        val total = album.items.size.takeIf { it > 0 } ?: album.photoCount

                        Card(
                            modifier = Modifier
                                .width(150.dp)
                                .height(140.dp)
                                .bounceClick()
                                .clickable { selectedCloudAlbum = album },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ),
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .background(Color(0xFF10B981).copy(alpha = 0.15f), RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = when {
                                                album.name.contains("Camera", ignoreCase = true) -> "📸"
                                                album.name.contains("Screenshot", ignoreCase = true) -> "📱"
                                                else -> "📁"
                                            },
                                            fontSize = 18.sp
                                        )
                                    }

                                    // Cloud Badge
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color(0xFF10B981).copy(alpha = 0.2f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("Cloud ☁️", color = Color(0xFF10B981), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Column {
                                    Text(
                                        text = album.name,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "$backedUp / $total Backed Up",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (backedUp >= total && total > 0) Color(0xFF10B981) else Color(0xFFF59E0B)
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

    // TAB 2: RECENT ACTIVITY & QUEUE
    if (cloudMainTab == 2) {
    // Active Uploads & Pending Queue Card
    val activeOrPendingCloud = taskQueue.filter { it.state == TransferState.UPLOADING || it.state == TransferState.PENDING }
    if (activeOrPendingCloud.isNotEmpty()) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E232F)),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cloud Backup Queue (${activeOrPendingCloud.size})",
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Text(
                            text = "Live Sync ⚡",
                            color = Color.LightGray,
                            fontSize = 11.sp
                        )
                    }

                    activeOrPendingCloud.forEach { task ->
                        val isUp = task.state == TransferState.UPLOADING
                        val pct = (task.progress * 100).toInt().coerceIn(1, 99)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                if (isUp) {
                                    CircularProgressIndicator(
                                        progress = { task.progress },
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF38BDF8)
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Schedule,
                                        contentDescription = null,
                                        tint = Color(0xFFE89624),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = task.fileItem.name,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isUp) "Uploading • ${task.formattedSpeed}" else "Pending in Queue",
                                        color = if (isUp) Color(0xFF38BDF8) else Color(0xFFE89624),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isUp) Color(0xFF0284C7).copy(alpha = 0.2f) else Color(0xFFE89624).copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = if (isUp) "$pct%" else "Pending",
                                    color = if (isUp) Color(0xFF38BDF8) else Color(0xFFE89624),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Recent Cloud Files (Professional Google Drive / Apple Files Style)
    item {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Recent Cloud Documents",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (backedUpFiles.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(BrandAccent.copy(alpha = 0.15f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${backedUpFiles.size}",
                            color = BrandAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (backedUpFiles.isNotEmpty()) {
                    IconButton(
                        onClick = { showBundleDownloadDialog = true },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Archive,
                            contentDescription = "Download Bundle ZIP",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                // 1x, 3x, 4x, 5x Column Size Switcher
                listOf(1, 3, 4, 5).forEach { cols ->
                    val selected = cloudDocsColumns == cols
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) BrandAccent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.clickable { cloudDocsColumns = cols }
                    ) {
                        Text(
                            text = "${cols}x",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                }
                TextButton(
                    onClick = { showAllCloudDocs = !showAllCloudDocs },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (showAllCloudDocs) "Less" else "All",
                        color = BrandAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

        val filteredFiles = if (searchQuery.isNotBlank()) {
            backedUpFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
        } else {
            backedUpFiles
        }
        val displayedFiles = if (showAllCloudDocs || searchQuery.isNotBlank()) filteredFiles else filteredFiles.take(15)

        if (authState is TelegramAuthState.Initializing) {
            items(3) {
                ShimmerLoadingItem()
            }
        } else if (displayedFiles.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("কোনো ক্লাউড ফাইল ব্যাকআপ করা নেই", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("উপরের অ্যালবাম থেকে ছবি বা ভিডিও সিলেক্ট করে ব্যাকআপ করুন। ব্যাকআপ করা ফাইল সরাসরি টেলিগ্রামে সিঙ্ক হবে।", fontSize = 11.sp, color = Color.Gray, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        } else if (cloudDocsColumns > 1) {
            val chunkedRows = displayedFiles.chunked(cloudDocsColumns)
            items(chunkedRows) { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (cloudDocsColumns >= 4) 6.dp else 8.dp)
                ) {
                    rowItems.forEach { file ->
                        ProCloudDocumentGridCard(
                            file = file,
                            columns = cloudDocsColumns,
                            onClick = {
                                when (file.type) {
                                    FileType.VIDEO -> streamingVideoFile = file
                                    FileType.AUDIO -> playingAudioFile = file
                                    else -> onOpenFile(file)
                                }
                            },
                            onCopyLink = {
                                val shareLink = "https://t.me/teledrive_cloud_bot?start=file_${file.id}"
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Cloud Link", shareLink))
                                Toast.makeText(context, "ক্লাউড শেয়ার লিংক কপি হয়েছে! 🔗", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(cloudDocsColumns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        } else {
            items(displayedFiles) { file ->
                ProCloudDocumentCard(
                    file = file,
                    onClick = {
                        when (file.type) {
                            FileType.VIDEO -> streamingVideoFile = file
                            FileType.AUDIO -> playingAudioFile = file
                            else -> onOpenFile(file)
                        }
                    },
                    onDownload = {
                        TransferManager.startDownload(context, file)
                        Toast.makeText(context, "⬇️ '${file.name}' ডাউনলোড শুরু হয়েছে...", Toast.LENGTH_SHORT).show()
                    },
                    onCopyLink = {
                        val shareLink = "https://t.me/teledrive_cloud_bot?start=file_${file.id}"
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Cloud Link", shareLink))
                        Toast.makeText(context, "ক্লাউড শেয়ার লিংক কপি হয়েছে! 🔗", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }
    }

    // Google Drive Style Floating '+' Button (New Folder • Upload File • Sync Cloud)
    Box(
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .padding(
                end = 18.dp,
                bottom = contentPadding.calculateBottomPadding() + 18.dp
            )
    ) {
        FloatingActionButton(
            onClick = { showFabMenu = true },
            containerColor = BrandAccent,
            contentColor = Color.White,
            shape = RoundedCornerShape(18.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Create or Upload", modifier = Modifier.size(26.dp))
        }

        DropdownMenu(
            expanded = showFabMenu,
            onDismissRequest = { showFabMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text("New Folder", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = BrandAccent) },
                onClick = {
                    showFabMenu = false
                    newFolderParentId = null
                    newFolderName = ""
                    showNewFolderDialog = true
                }
            )
            DropdownMenuItem(
                text = { Text("Upload File", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color(0xFF10B981)) },
                onClick = {
                    showFabMenu = false
                    nestedFilePickerLauncher.launch("*/*")
                }
            )
            DropdownMenuItem(
                text = { Text("Sync Cloud Vault", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color(0xFF38BDF8)) },
                onClick = {
                    showFabMenu = false
                    Toast.makeText(context, "টেলিগ্রাম ক্লাউডের সাথে ডেটা সিঙ্ক হচ্ছে... 🔄", Toast.LENGTH_SHORT).show()
                    telegramManager.provisionCloudVault { chatId ->
                        if (chatId != 0L) {
                            telegramManager.syncBackedUpFilesFromTelegram(context) { count ->
                                refreshCloudData()
                                runAllFilesAudit()
                                Toast.makeText(
                                    context,
                                    "সিঙ্ক সম্পন্ন! টেলিগ্রামে $count টি ব্যাকআপ ফাইল পাওয়া গেছে। ☁️✓",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        } else {
                            Toast.makeText(context, "টেলিগ্রাম কানেকশন চেক করুন", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
            DropdownMenuItem(
                text = { Text("Clean Duplicate Refs", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = Color(0xFF22C55E)) },
                onClick = {
                    showFabMenu = false
                    val removed = CloudFolderManager.cleanupDuplicateCloudRefs(context)
                    refreshCloudData()
                    runAllFilesAudit()
                    Toast.makeText(
                        context,
                        if (removed > 0) "🧹 Removed $removed duplicate cloud reference(s)!" else "✅ No duplicate cloud references found!",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
            var showCloudTrashDialog by remember { mutableStateOf(false) }
            var showBreakdownDialog by remember { mutableStateOf(false) }
            var showImportMirrorDialog by remember { mutableStateOf(false) }
            DropdownMenuItem(
                text = { Text("Cloud Trash (30d)", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = Color(0xFFEF4444)) },
                onClick = {
                    showFabMenu = false
                    CloudFolderManager.purgeExpiredTrash(context)
                    showCloudTrashDialog = true
                }
            )
            DropdownMenuItem(
                text = { Text("Clean Empty Folders", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.FolderDelete, contentDescription = null, tint = Color(0xFFF59E0B)) },
                onClick = {
                    showFabMenu = false
                    val removed = CloudFolderManager.cleanEmptyFolders(context)
                    refreshCloudData()
                    Toast.makeText(context, if (removed > 0) "🧹 Removed $removed empty folder(s)!" else "✅ No empty folders found!", Toast.LENGTH_SHORT).show()
                }
            )
            DropdownMenuItem(
                text = { Text("Quota & Type Breakdown", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.PieChart, contentDescription = null, tint = Color(0xFF38BDF8)) },
                onClick = {
                    showFabMenu = false
                    showBreakdownDialog = true
                }
            )
            DropdownMenuItem(
                text = { Text("Mirror Folder Metadata", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.Sync, contentDescription = null, tint = Color(0xFF10B981)) },
                onClick = {
                    showFabMenu = false
                    val json = CloudFolderManager.exportMirrorJson(context)
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("TeleDriveMirror", json))
                    try {
                        val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                        dir.mkdirs()
                        val outFile = java.io.File(dir, "TeleDrive_Mirror_${System.currentTimeMillis()}.json")
                        outFile.writeText(json)
                        Toast.makeText(context, "🔄 Copied & saved ${outFile.name}!", Toast.LENGTH_LONG).show()
                    } catch (_: Exception) {
                        Toast.makeText(context, "🔄 Folder mirror metadata copied to clipboard!", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            DropdownMenuItem(
                text = { Text("Import Mirror Metadata", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.Download, contentDescription = null, tint = Color(0xFF38BDF8)) },
                onClick = {
                    showFabMenu = false
                    showImportMirrorDialog = true
                }
            )
            if (showImportMirrorDialog) {
                var mirrorInput by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { showImportMirrorDialog = false },
                    containerColor = Color(0xFF141824),
                    title = { Text("Import Folder Mirror JSON", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
                    text = {
                        OutlinedTextField(
                            value = mirrorInput,
                            onValueChange = { mirrorInput = it },
                            label = { Text("Paste Mirror JSON", fontSize = 12.sp) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            val ok = CloudFolderManager.importMirrorJson(context, mirrorInput)
                            refreshCloudData()
                            showImportMirrorDialog = false
                            Toast.makeText(context, if (ok) "✅ Folder structure imported!" else "❌ Invalid Mirror JSON", Toast.LENGTH_SHORT).show()
                        }) { Text("Import") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showImportMirrorDialog = false }) { Text("Cancel", color = Color.Gray) }
                    }
                )
            }
            if (showCloudTrashDialog) {
                val trashList by CloudFolderManager.trashItems.collectAsState()
                AlertDialog(
                    onDismissRequest = { showCloudTrashDialog = false },
                    containerColor = Color(0xFF141824),
                    title = { Text("🗑️ Cloud Trash (30-Day Recovery)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
                    text = {
                        if (trashList.isEmpty()) {
                            Text("Trash is empty. Deleted cloud items stay here for 30 days.", color = Color.LightGray, fontSize = 12.sp)
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                trashList.take(8).forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pointerInput(item.id) {
                                                detectHorizontalDragGestures { _, dragAmount ->
                                                    if (dragAmount > 30f) {
                                                        CloudFolderManager.restoreFromTrash(context, item.id)
                                                        refreshCloudData()
                                                    }
                                                }
                                            },
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(item.fileRef.name, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        TextButton(onClick = {
                                            CloudFolderManager.restoreFromTrash(context, item.id)
                                            refreshCloudData()
                                        }) {
                                            Text("Restore", color = Color(0xFF22C55E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        if (trashList.isNotEmpty()) {
                            TextButton(onClick = {
                                CloudFolderManager.emptyTrash(context)
                                showCloudTrashDialog = false
                            }) { Text("Empty Trash", color = Color(0xFFEF4444)) }
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showCloudTrashDialog = false }) { Text("Close", color = Color.Gray) }
                    }
                )
            }
            if (showBreakdownDialog) {
                val imgBytes = backedUpFiles.filter { it.type == FileType.IMAGE }.sumOf { it.sizeBytes }
                val vidBytes = backedUpFiles.filter { it.type == FileType.VIDEO }.sumOf { it.sizeBytes }
                val docBytes = backedUpFiles.filter { it.type == FileType.DOCUMENT || it.type == FileType.OTHER }.sumOf { it.sizeBytes }
                val audBytes = backedUpFiles.filter { it.type == FileType.AUDIO }.sumOf { it.sizeBytes }
                val totalB = (imgBytes + vidBytes + docBytes + audBytes).coerceAtLeast(1L).toFloat()
                AlertDialog(
                    onDismissRequest = { showBreakdownDialog = false },
                    containerColor = Color(0xFF141824),
                    title = { Text("📊 Cloud Storage Breakdown", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp))) {
                                Box(modifier = Modifier.weight((imgBytes / totalB).coerceAtLeast(0.05f)).fillMaxHeight().background(Color(0xFF38BDF8)))
                                Box(modifier = Modifier.weight((vidBytes / totalB).coerceAtLeast(0.05f)).fillMaxHeight().background(Color(0xFF8B5CF6)))
                                Box(modifier = Modifier.weight((docBytes / totalB).coerceAtLeast(0.05f)).fillMaxHeight().background(Color(0xFF10B981)))
                                Box(modifier = Modifier.weight((audBytes / totalB).coerceAtLeast(0.05f)).fillMaxHeight().background(Color(0xFFF59E0B)))
                            }
                            Text("📷 Photos: ${backedUpFiles.count { it.type == FileType.IMAGE }} (${imgBytes / (1024 * 1024)} MB)", color = Color(0xFF38BDF8), fontSize = 12.sp)
                            Text("🎬 Videos: ${backedUpFiles.count { it.type == FileType.VIDEO }} (${vidBytes / (1024 * 1024)} MB)", color = Color(0xFF8B5CF6), fontSize = 12.sp)
                            Text("📄 Docs: ${backedUpFiles.count { it.type == FileType.DOCUMENT || it.type == FileType.OTHER }} (${docBytes / (1024 * 1024)} MB)", color = Color(0xFF10B981), fontSize = 12.sp)
                            Text("🎵 Audio: ${backedUpFiles.count { it.type == FileType.AUDIO }} (${audBytes / (1024 * 1024)} MB)", color = Color(0xFFF59E0B), fontSize = 12.sp)
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { showBreakdownDialog = false }) { Text("OK", color = Color.White) }
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Export Cloud List (CSV)", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.TableChart, contentDescription = null, tint = Color(0xFF10B981)) },
                onClick = {
                    showFabMenu = false
                    try {
                        val csv = buildString {
                            appendLine("Name,Type,SizeBytes,LastModified")
                            backedUpFiles.forEach { f ->
                                appendLine("\"${f.name.replace("\"", "")}\",${f.type.name},${f.sizeBytes},${f.lastModified}")
                            }
                        }
                        val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                        dir.mkdirs()
                        val outFile = java.io.File(dir, "TeleDrive_CloudInventory_${System.currentTimeMillis()}.csv")
                        outFile.writeText(csv)
                        Toast.makeText(context, "📊 Exported ${backedUpFiles.size} files to ${outFile.name}", Toast.LENGTH_LONG).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "CSV Error: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            )
            DropdownMenuItem(
                text = { Text("Share Cloud File List", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null, tint = Color(0xFFF59E0B)) },
                onClick = {
                    showFabMenu = false
                    val listText = backedUpFiles.take(30).joinToString("\n") { "• ${it.name} (${it.formattedSize})" }
                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_TEXT, "☁️ TeleDrive Cloud Files:\n$listText")
                    }
                    context.startActivity(android.content.Intent.createChooser(intent, "Share Cloud File List"))
                }
            )
            DropdownMenuItem(
                text = { Text("Copy Cloud Summary Link", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null, tint = Color(0xFF38BDF8)) },
                onClick = {
                    showFabMenu = false
                    val shareText = "☁️ TeleDrive Cloud Vault • ${backedUpFiles.size} files synced securely on Telegram"
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("TeleDriveCloudLink", shareText))
                    Toast.makeText(context, "🔗 Cloud Vault summary link copied!", Toast.LENGTH_SHORT).show()
                }
            )
            DropdownMenuItem(
                text = { Text("Download Bundle (ZIP)", fontWeight = FontWeight.SemiBold) },
                leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null, tint = Color(0xFFF59E0B)) },
                onClick = {
                    showFabMenu = false
                    showBundleDownloadDialog = true
                }
            )
        }
    }

    if (showBundleDownloadDialog) {
        var selectedFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Media, 2=Docs
        var selectedBatchBytes by remember { mutableStateOf(20L * 1024L * 1024L * 1024L) } // Default: 20 GB batch
        var selectedPartBytes by remember { mutableStateOf(10L * 1024L * 1024L * 1024L) } // Default: 10 GB per ZIP
        var skipAlreadyBundled by remember { mutableStateOf(true) }
        val bundledKeys by TransferManager.bundledFileKeys.collectAsState()

        val filteredByCategory = remember(backedUpFiles, selectedFilter) {
            when (selectedFilter) {
                1 -> backedUpFiles.filter { it.type == FileType.IMAGE || it.type == FileType.VIDEO }
                2 -> backedUpFiles.filter { it.type == FileType.DOCUMENT || it.type == FileType.ARCHIVE || it.type == FileType.OTHER }
                else -> backedUpFiles
            }
        }
        val targetFiles = remember(filteredByCategory, skipAlreadyBundled, selectedBatchBytes, bundledKeys) {
            TransferManager.selectFilesForBatch(context, filteredByCategory, skipAlreadyBundled, selectedBatchBytes)
        }
        val totalSizeBytes = remember(targetFiles) { targetFiles.sumOf { it.sizeBytes.coerceAtLeast(0L) } }
        val freeBytes = remember(showBundleDownloadDialog) { DeviceStorageManager.getAvailableStorageBytes() }

        fun formatGbMb(bytes: Long): String {
            val gb = bytes / (1024.0 * 1024.0 * 1024.0)
            return if (gb >= 1.0) String.format("%.2f GB", gb)
            else String.format("%.1f MB", bytes / (1024.0 * 1024.0))
        }

        AlertDialog(
            onDismissRequest = {
                if (!bundleState.isRunning) {
                    TransferManager.resetBundleState()
                    showBundleDownloadDialog = false
                }
            },
            title = {
                Text(
                    "📦 Bundle Backup Downloader",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (bundleState.isRunning || bundleState.isCompleted || bundleState.error != null) {
                        Text(
                            text = bundleState.statusMessage.ifBlank { bundleState.error ?: "" },
                            fontSize = 12.sp,
                            color = if (bundleState.error != null) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface
                        )
                        if (bundleState.isRunning || bundleState.isCompleted) {
                            LinearProgressIndicator(
                                progress = { bundleState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = Color(0xFF10B981)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "${bundleState.completedFiles}/${bundleState.totalFiles} ফাইল (${(bundleState.progress * 100).toInt()}%)",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    bundleState.speedText,
                                    fontSize = 11.sp,
                                    color = BrandAccent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (bundleState.partPaths.size > 1) {
                            Text(
                                "তৈরি হয়েছে ${bundleState.partPaths.size}টি পার্ট (Downloads/TeleDrive_Backups/)",
                                fontSize = 11.sp,
                                color = Color(0xFF10B981)
                            )
                        }
                    } else {
                        Text(
                            "সব ব্যাকআপ ফাইল একসাথে ডাউনলোড করে একটি ১০/২০/৫০ GB+ ZIP আর্কাইভে প্যাক করুন (4x Turbo Speed):",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = selectedFilter == 0,
                                onClick = { selectedFilter = 0 },
                                label = { Text("সব (${backedUpFiles.size})", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = selectedFilter == 1,
                                onClick = { selectedFilter = 1 },
                                label = { Text("Media", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = selectedFilter == 2,
                                onClick = { selectedFilter = 2 },
                                label = { Text("Docs", fontSize = 11.sp) }
                            )
                        }
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("মোট ফাইল: ${targetFiles.size} টি • সাইজ: ${formatGbMb(totalSizeBytes)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("ফোনে খালি জায়গা: ${formatGbMb(freeBytes)}", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).clickable { skipAlreadyBundled = !skipAlreadyBundled }
                            ) {
                                Checkbox(checked = skipAlreadyBundled, onCheckedChange = { skipAlreadyBundled = it })
                                Text("আগের ডাউনলোড বাদে নতুন ফাইল (${bundledKeys.size} টি সেভড)", fontSize = 11.sp)
                            }
                            if (bundledKeys.isNotEmpty()) {
                                TextButton(
                                    onClick = { TransferManager.clearBundledHistory(context) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text("Reset", fontSize = 11.sp, color = Color(0xFFEF4444))
                                }
                            }
                        }

                        Text("এই বারে সর্বোচ্চ কত GB নেবেন (Batch):", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        val batchOptions = listOf(
                            "5 GB" to (5L * 1024L * 1024L * 1024L),
                            "10 GB" to (10L * 1024L * 1024L * 1024L),
                            "20 GB" to (20L * 1024L * 1024L * 1024L),
                            "All" to 0L
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            batchOptions.forEach { (label, bytesVal) ->
                                FilterChip(
                                    selected = selectedBatchBytes == bytesVal,
                                    onClick = { selectedBatchBytes = bytesVal },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }

                        Text("প্রতি ZIP ফাইলের সাইজ বেছে নিন:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        val partOptions = listOf(
                            "5 GB" to (5L * 1024L * 1024L * 1024L),
                            "10 GB" to (10L * 1024L * 1024L * 1024L),
                            "20 GB" to (20L * 1024L * 1024L * 1024L),
                            "Single" to 0L
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            partOptions.forEach { (label, bytesVal) ->
                                FilterChip(
                                    selected = selectedPartBytes == bytesVal,
                                    onClick = { selectedPartBytes = bytesVal },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                        val estParts = if (selectedPartBytes > 0L && totalSizeBytes > 0L) {
                            ((totalSizeBytes + selectedPartBytes - 1L) / selectedPartBytes).toInt().coerceAtLeast(1)
                        } else 1
                        Text(
                            text = if (targetFiles.isEmpty()) "নতুন কোনো ফাইল বাকি নেই (Reset চাপলে আবার শুরু থেকে নেওয়া যাবে)"
                            else if (selectedPartBytes == 0L) "এই ব্যাচের ${targetFiles.size}টি ফাইল ১টি ZIP-এ সেভ হবে"
                            else "এই ব্যাচে আনুমানিক $estParts টি ZIP ফাইল তৈরি হবে (Downloads/TeleDrive_Backups/)",
                            fontSize = 11.sp,
                            color = if (targetFiles.isEmpty()) Color(0xFFF59E0B) else Color(0xFF10B981)
                        )
                    }
                }
            },
            confirmButton = {
                if (bundleState.isRunning) {
                    TextButton(onClick = { TransferManager.cancelBundleDownload() }) {
                        Text("বাতিল করুন", color = Color(0xFFEF4444))
                    }
                } else if (bundleState.isCompleted || bundleState.error != null) {
                    Button(onClick = {
                        TransferManager.resetBundleState()
                        showBundleDownloadDialog = false
                    }) {
                        Text("ঠিক আছে")
                    }
                } else {
                    Button(
                        enabled = targetFiles.isNotEmpty(),
                        onClick = {
                            val name = "TeleDrive_Bundle_${System.currentTimeMillis() / 1000}"
                            TransferManager.startBundleDownload(
                                context = context,
                                files = filteredByCategory,
                                bundleName = name,
                                maxPartSizeBytes = selectedPartBytes,
                                skipAlreadyBundled = skipAlreadyBundled,
                                maxBatchBytes = selectedBatchBytes
                            )
                        }
                    ) {
                        Text("ডাউনলোড শুরু করুন")
                    }
                }
            },
            dismissButton = {
                if (!bundleState.isRunning && !bundleState.isCompleted && bundleState.error == null) {
                    TextButton(onClick = { showBundleDownloadDialog = false }) {
                        Text("বন্ধ করুন")
                    }
                }
            }
        )
    }
    }
}

private fun formatCloudDateGroupHeader(epochMs: Long): String {
    if (epochMs <= 0L) return "Recent"
    val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DATE, -1) }
    return when {
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today (আজ)"
        cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday (গতকাল)"
        else -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(epochMs))
    }
}

private fun formatCloudDocTime(epochMs: Long): String {
    if (epochMs <= 0L) return "Cloud Synced"
    val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DATE, -1) }
    val tStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(epochMs))
    return when {
        cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today, $tStr"
        cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday, $tStr"
        else -> SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(epochMs))
    }
}

@Composable
private fun ProCloudDocumentCard(
    file: FileItem,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onCopyLink: () -> Unit
) {
    val context = LocalContext.current
    val formattedDate = remember(file.lastModified) { formatCloudDocTime(file.lastModified) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        modifier = Modifier
            .fillMaxWidth()
            .bounceClick()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Real Thumbnail Preview for Photos & Videos, Rich Vector Icon for Others
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                when (file.type) {
                    FileType.IMAGE -> {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(file.path).crossfade(true).build(),
                            contentDescription = file.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    FileType.VIDEO -> {
                        var videoDurationLabel by remember(file.path) { mutableStateOf("VIDEO") }
                        LaunchedEffect(file.path) {
                            val f = java.io.File(file.path)
                            if (f.exists()) {
                                val dur = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                    try {
                                        val r = android.media.MediaMetadataRetriever()
                                        r.setDataSource(file.path)
                                        val ms = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                                        r.release()
                                        ms
                                    } catch (_: Exception) { 0L }
                                }
                                if (dur > 0L) {
                                    val sec = (dur / 1000) % 60
                                    val min = (dur / 1000) / 60
                                    videoDurationLabel = String.format(java.util.Locale.US, "VIDEO • %02d:%02d", min, sec)
                                }
                            }
                        }
                        com.teledrive.app.ui.components.RealVideoThumbnail(
                            pathOrUri = file.path,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = videoDurationLabel,
                            color = Color.White,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(3.dp)
                                .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                    FileType.AUDIO -> {
                        com.teledrive.app.ui.components.RealAudioThumbnail(
                            pathOrUri = file.path,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        val (iconVec, tintCol) = when (file.type) {
                            FileType.DOCUMENT -> Icons.Rounded.PictureAsPdf to Color(0xFFEF4444)
                            FileType.ARCHIVE -> Icons.Rounded.FolderZip to Color(0xFFF59E0B)
                            FileType.APK -> Icons.Rounded.Android to Color(0xFF10B981)
                            else -> Icons.AutoMirrored.Rounded.InsertDriveFile to BrandAccent
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(tintCol.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(iconVec, contentDescription = null, tint = tintCol, modifier = Modifier.size(26.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // File Title, Date/Time, Size & Cloud Badge
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = file.name,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                val isCloudOnly = remember(file.path) { file.path.isBlank() || !java.io.File(file.path).exists() }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "$formattedDate • ${DeviceStorageManager.formatSize(file.sizeBytes)}",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isCloudOnly) {
                        Surface(
                            color = Color(0xFF0EA5E9).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "☁️ Cloud-Only",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF38BDF8),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = SuccessGreen.copy(alpha = 0.14f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(11.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "Cloud",
                                color = SuccessGreen,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Clean Action Pill Buttons
            IconButton(
                onClick = onDownload,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudDownload,
                    contentDescription = "Download",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(17.dp)
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = onCopyLink,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0284C7).copy(alpha = 0.12f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = "Copy Cloud Link",
                    tint = Color(0xFF0284C7),
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun ProCloudDocumentGridCard(
    file: FileItem,
    columns: Int = 3,
    onClick: () -> Unit,
    onCopyLink: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val thumbHeight = when {
        columns >= 5 -> 64.dp
        columns == 4 -> 78.dp
        else -> 98.dp
    }
    Card(
        shape = RoundedCornerShape(if (columns >= 4) 12.dp else 16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
        modifier = modifier
            .bounceClick()
            .clickable { onClick() }
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(thumbHeight)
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
                                .size(if (columns >= 4) 20.dp else 26.dp)
                                .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (columns >= 4) 12.dp else 16.dp))
                        }
                    }
                    FileType.AUDIO -> {
                        com.teledrive.app.ui.components.RealAudioThumbnail(
                            pathOrUri = file.path,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        val (iconVec, tintCol) = when (file.type) {
                            FileType.DOCUMENT -> Icons.Rounded.PictureAsPdf to Color(0xFFEF4444)
                            FileType.ARCHIVE -> Icons.Rounded.FolderZip to Color(0xFFF59E0B)
                            FileType.APK -> Icons.Rounded.Android to Color(0xFF10B981)
                            else -> Icons.AutoMirrored.Rounded.InsertDriveFile to BrandAccent
                        }
                        Icon(
                            imageVector = iconVec,
                            contentDescription = null,
                            tint = tintCol,
                            modifier = Modifier.size(if (columns >= 4) 24.dp else 34.dp)
                        )
                    }
                }

                // Cloud Verified Badge
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(if (columns >= 4) 16.dp else 20.dp)
                        .clip(CircleShape)
                        .background(SuccessGreen),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(if (columns >= 4) 10.dp else 12.dp))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = file.name,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = DeviceStorageManager.formatSize(file.sizeBytes),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onCopyLink, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Link, contentDescription = "Link", tint = Color(0xFF0284C7), modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
