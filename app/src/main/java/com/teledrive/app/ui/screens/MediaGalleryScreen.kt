package com.teledrive.app.ui.screens

import android.util.Log
import androidx.compose.ui.layout.onSizeChanged

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.border
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.launch
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.storage.BackupStatus
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.RecycleBinManager
import com.teledrive.app.storage.ExifExtractor
import com.teledrive.app.storage.MediaItem
import com.teledrive.app.storage.OfflineCacheManager
import com.teledrive.app.storage.PhotoAlbum
import com.teledrive.app.storage.SmartOcrSearchEngine
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.TransferState
import com.teledrive.app.ui.components.LivePhotoBackupBanner
import com.teledrive.app.telegram.TelegramManager
import com.teledrive.app.ui.components.StoragePermissionCard
import com.teledrive.app.ui.components.bounceClick
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors
import java.io.File

data class FullscreenViewerState(
    val items: List<MediaItem>,
    val initialIndex: Int
)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun MediaGalleryScreen(
    onFullscreenChanged: (Boolean) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    var viewerState by remember { mutableStateOf<FullscreenViewerState?>(null) }

    LaunchedEffect(viewerState) {
        onFullscreenChanged(viewerState != null)
    }

    SharedTransitionLayout(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = viewerState,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "SharedMediaTransition"
        ) { targetViewerState ->
            if (targetViewerState != null && targetViewerState.items.isNotEmpty()) {
                FullscreenMediaViewer(
                    items = targetViewerState.items,
                    initialIndex = targetViewerState.initialIndex.coerceIn(0, targetViewerState.items.size - 1),
                    onBack = { viewerState = null },
                    onStatusUpdated = { updatedItem ->
                        val updatedList = targetViewerState.items.map { if (it.id == updatedItem.id) updatedItem else it }
                        viewerState = targetViewerState.copy(items = updatedList)
                    },
                    animatedVisibilityScope = this@AnimatedContent,
                    sharedTransitionScope = this@SharedTransitionLayout
                )
            } else {
                MediaGalleryMainContent(
                    onOpenViewer = { list, index ->
                        viewerState = FullscreenViewerState(items = list, initialIndex = index)
                    },
                    contentPadding = contentPadding,
                    animatedVisibilityScope = this@AnimatedContent,
                    sharedTransitionScope = this@SharedTransitionLayout
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
fun MediaGalleryMainContent(
    onOpenViewer: (List<MediaItem>, Int) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    animatedVisibilityScope: AnimatedVisibilityScope,
    sharedTransitionScope: SharedTransitionScope,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(DeviceStorageManager.hasPermission(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        hasPermission = permissions.values.any { it } || DeviceStorageManager.hasPermission(context)
    }

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = listOf("Photos (Google Photos)", "Videos", "Folders / Albums")

    var gridColumnCount by remember { mutableStateOf(3) }
    var searchQuery by remember { mutableStateOf("") }

    var timelinePhotos by remember { mutableStateOf<Map<String, List<MediaItem>>>(emptyMap()) }
    var albumsList by remember { mutableStateOf<List<PhotoAlbum>>(emptyList()) }
    var videosList by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var activeAlbumFilter by remember { mutableStateOf<PhotoAlbum?>(null) }
    val selectedMediaMap = remember { mutableStateMapOf<String, MediaItem>() }
    val isSelectionMode = selectedMediaMap.isNotEmpty()
    val backedUpSet by TransferManager.backedUpSet.collectAsState()
    val activeUploads by TransferManager.activeUploads.collectAsState()
    val activeDownloads by TransferManager.activeDownloads.collectAsState()
    val taskQueue by TransferManager.taskQueue.collectAsState()
    val pendingPathsSet = remember(taskQueue) {
        taskQueue.filter { it.state == TransferState.PENDING }
            .flatMap { listOf(it.fileItem.path, it.fileItem.id) }
            .toSet()
    }
    val galleryScope = rememberCoroutineScope()
    val liveSpeedEta by TransferManager.liveSpeedEtaText.collectAsState()
    val isQueuePaused by TransferManager.isQueuePaused.collectAsState()
    val needsDeletePerm by TransferManager.needsAllFilesPermissionForDelete.collectAsState()
    var wifiOnlyOn by remember { mutableStateOf(DeviceStorageManager.isWifiOnlyBackup(context)) }
    var nightlySyncOn by remember { mutableStateOf(com.teledrive.app.storage.NightOwlScheduler.isNightOwlEnabled(context)) }
    val mediaStoreDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            Toast.makeText(context, "🗑️ ব্যাকআপ হওয়া ফাইলগুলো ফোন থেকে মুছে ফেলা হয়েছে!", Toast.LENGTH_SHORT).show()
            galleryScope.launch {
                val (realTimeline, realAlbums, realVideos) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    Triple(
                        DeviceStorageManager.getTimelinePhotos(context),
                        DeviceStorageManager.getPhotoAlbums(context),
                        DeviceStorageManager.getVideos(context)
                    )
                }
                timelinePhotos = realTimeline
                albumsList = realAlbums
                videosList = realVideos
            }
        }
    }
    var statusModalAlbum by remember { mutableStateOf<PhotoAlbum?>(null) }
    var showLiveUploadSheet by remember { mutableStateOf(false) }
    var confirmBackupDeleteAlbum by remember { mutableStateOf<PhotoAlbum?>(null) }
    var folderBrowserMode by remember { mutableStateOf("folders") } // "folders" (Parent+Subfolders) or "albums"
    var currentStorageDir by remember { mutableStateOf(android.os.Environment.getExternalStorageDirectory()) }
    var showAllFilesPermissionDialog by remember { mutableStateOf(false) }

    fun refreshLocalMedia() {
        galleryScope.launch {
            val (realTimeline, realAlbums, realVideos) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Triple(
                    DeviceStorageManager.getTimelinePhotos(context),
                    DeviceStorageManager.getPhotoAlbums(context),
                    DeviceStorageManager.getVideos(context)
                )
            }
            timelinePhotos = realTimeline
            albumsList = realAlbums
            videosList = realVideos
        }
    }

    LaunchedEffect(needsDeletePerm) {
        if (needsDeletePerm) {
            showAllFilesPermissionDialog = true
            TransferManager.clearDeletePermissionAlert()
        }
    }

    LaunchedEffect(backedUpSet.size) {
        if (hasPermission && backedUpSet.isNotEmpty()) {
            kotlinx.coroutines.delay(700)
            refreshLocalMedia()
        }
    }

    var mediaStoreTick by remember { mutableIntStateOf(0) }
    var pendingMediaTick by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                super.onChange(selfChange)
                // Ignore the churn caused by our own upload/offload/delete while transfers run.
                val busy = com.teledrive.app.storage.TransferManager.activeUploads.value.isNotEmpty() ||
                    com.teledrive.app.storage.TransferManager.activeDownloads.value.isNotEmpty()
                if (!busy) pendingMediaTick++
            }
        }
        try {
            context.contentResolver.registerContentObserver(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
            context.contentResolver.registerContentObserver(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)
        } catch (e: Exception) { Log.w("MediaGalleryScreen", "Ignored exception: ${e.message}", e) }
        onDispose {
            try { context.contentResolver.unregisterContentObserver(observer) } catch (e: Exception) { Log.w("MediaGalleryScreen", "Ignored exception: ${e.message}", e) }
        }
    }

    // Debounce MediaStore bursts into one reload, and never reload while a transfer is active.
    LaunchedEffect(pendingMediaTick) {
        if (pendingMediaTick == 0) return@LaunchedEffect
        kotlinx.coroutines.delay(900)
        val busy = com.teledrive.app.storage.TransferManager.activeUploads.value.isNotEmpty() ||
            com.teledrive.app.storage.TransferManager.activeDownloads.value.isNotEmpty()
        if (!busy) mediaStoreTick = pendingMediaTick
    }

    LaunchedEffect(hasPermission, mediaStoreTick) {
        if (hasPermission) {
            val (realTimeline, realAlbums, realVideos) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Triple(
                    DeviceStorageManager.getTimelinePhotos(context),
                    DeviceStorageManager.getPhotoAlbums(context),
                    DeviceStorageManager.getVideos(context)
                )
            }
            timelinePhotos = realTimeline
            albumsList = realAlbums
            videosList = realVideos
            if (realVideos.isNotEmpty()) {
                com.teledrive.app.storage.MediaThumbnailHelper.preCacheThumbnails(
                    context,
                    realVideos.take(25).map { it.uriString.ifBlank { it.path } }
                )
            }
        } else {
            timelinePhotos = emptyMap()
        }
    }

    BackHandler(enabled = isSelectionMode || activeAlbumFilter != null) {
        if (isSelectionMode) {
            selectedMediaMap.clear()
        } else {
            activeAlbumFilter = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 16.dp
                )
        ) {
            if (isSelectionMode) {
                // Multi-Select Action Bar (Google Photos Style)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { selectedMediaMap.clear() },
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
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "${selectedMediaMap.size} selected",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    TextButton(
                        onClick = {
                            val allItems = when (selectedTab) {
                                0 -> if (activeAlbumFilter != null) activeAlbumFilter!!.items else timelinePhotos.values.flatten()
                                1 -> if (videosList.isNotEmpty()) videosList else emptyList()
                                else -> emptyList()
                            }
                            if (selectedMediaMap.size == allItems.size && allItems.isNotEmpty()) {
                                selectedMediaMap.clear()
                            } else {
                                allItems.forEach { selectedMediaMap[it.id] = it }
                            }
                        }
                    ) {
                        Text("Select All", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                // Live Upload Progress & Status Banner (shows when any upload is active, pending, failed, or recently completed)
                if (taskQueue.isNotEmpty()) {
                    val activeTask = taskQueue.firstOrNull { it.state == TransferState.UPLOADING }
                    val pendingCnt = taskQueue.count { it.state == TransferState.PENDING }
                    val doneCnt = taskQueue.count { it.state == TransferState.COMPLETED }
                    val failCnt = taskQueue.count { it.state == TransferState.FAILED }
                    val pct = ((activeTask?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(
                            1.dp,
                            when {
                                activeTask != null -> MaterialTheme.telefyColors.cloud.copy(alpha = 0.65f)
                                failCnt > 0 -> MaterialTheme.telefyColors.danger.copy(alpha = 0.65f)
                                else -> MaterialTheme.telefyColors.success.copy(alpha = 0.55f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                            .clickable { showLiveUploadSheet = true }
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        isQueuePaused -> "⏸️ আপলোড পজ করা আছে ($pendingCnt বাকি)"
                                        activeTask != null -> "⬆️ ${activeTask.fileItem.name} ($pct%)"
                                        pendingCnt > 0 -> "⏳ $pendingCnt টি ফাইল কিউতে অপেক্ষায়"
                                        failCnt > 0 -> "⚠️ $failCnt টি আপলোড ফেইল্ড"
                                        else -> "✅ $doneCnt টি ফাইল আপলোড সম্পন্ন"
                                    },
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                                    if (activeTask != null || pendingCnt > 0 || isQueuePaused) {
                                        Text(
                                            text = if (isQueuePaused) "▶️ Resume" else "⏸️ Pause",
                                            color = if (isQueuePaused) MaterialTheme.telefyColors.success else MaterialTheme.telefyColors.warning,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
                                                .clickable {
                                                    if (isQueuePaused) TransferManager.resumeAllQueue(context)
                                                    else TransferManager.pauseAllQueue()
                                                }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = "বিস্তারিত ▸",
                                        color = MaterialTheme.telefyColors.cloud,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (activeTask != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (activeTask.progress).coerceIn(0.03f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(MaterialTheme.shapes.extraSmall),
                                    color = MaterialTheme.telefyColors.cloud,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    append("✅ সম্পন্ন: $doneCnt  ⏳ বাকি: $pendingCnt  ❌ ফেইল্ড: $failCnt")
                                    if (liveSpeedEta.isNotBlank() && !isQueuePaused) {
                                        append("  •  ⚡ $liveSpeedEta")
                                    }
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Sleek Pill Segmented Bar (Photos • Videos • Folders)
                val tabItems = listOf(
                    Triple("Photos", Icons.Rounded.PhotoLibrary, timelinePhotos.values.sumOf { it.size }),
                    Triple("Videos", Icons.Rounded.VideoLibrary, videosList.size),
                    Triple("Folders", Icons.Rounded.FolderCopy, albumsList.size)
                )
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        tabItems.forEachIndexed { index, (label, iconVec, count) ->
                            val isSel = selectedTab == index
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        selectedTab = index
                                        activeAlbumFilter = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = iconVec,
                                        contentDescription = label,
                                        tint = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (count > 0) "$label ($count)" else label,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!hasPermission) {
                StoragePermissionCard(
                    onGrantPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            permissionLauncher.launch(
                                arrayOf(
                                    android.Manifest.permission.READ_MEDIA_IMAGES,
                                    android.Manifest.permission.READ_MEDIA_VIDEO
                                )
                            )
                        } else {
                            permissionLauncher.launch(
                                arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                            )
                        }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Google Photos / iCloud Live Masterpiece Photo Backup Banner
            if (hasPermission && !isSelectionMode) {
                val flatPhotos = remember(timelinePhotos) { timelinePhotos.values.flatten() }
                LivePhotoBackupBanner(
                    allPhotos = flatPhotos,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            // Modern AI OCR Search & Pinch Zoom Bar
            if (selectedTab == 0 && !isSelectionMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search photos, NID, receipt, text...", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                        leadingIcon = { Text("🔍", style = MaterialTheme.typography.bodyMedium) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    // Google Photos Pinch/Grid Toggle (2, 3, or 4 columns)
                    IconButton(
                        onClick = {
                            gridColumnCount = when (gridColumnCount) {
                                2 -> 3
                                3 -> 4
                                else -> 2
                            }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                    ) {
                        Text(
                            text = "${gridColumnCount}x",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    // GOOGLE PHOTOS TIMELINE VIEW
                    val currentAlbum = activeAlbumFilter
                    if (currentAlbum != null) {
                        val albumTotal = currentAlbum.items.size.takeIf { it > 0 } ?: currentAlbum.photoCount
                        val albumBackedUp = remember(currentAlbum.items, backedUpSet) {
                            currentAlbum.items.count { backedUpSet.contains(it.path) || backedUpSet.contains(it.uriString) }
                        }
                        val albumMissing = (albumTotal - albumBackedUp).coerceAtLeast(0)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = { activeAlbumFilter = null },
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                                ) {
                                    Text("←", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = currentAlbum.name,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (albumMissing == 0 && albumTotal > 0) {
                                            "✓ $albumBackedUp / $albumTotal Backed Up"
                                        } else {
                                            "$albumBackedUp / $albumTotal Backed Up • $albumMissing বাকি"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (albumMissing == 0 && albumTotal > 0) MaterialTheme.telefyColors.success else MaterialTheme.telefyColors.danger
                                    )
                                }
                            }

                            if (albumMissing > 0) {
                                Button(
                                    onClick = {
                                        val pendingReqs = currentAlbum.items.filter {
                                            !backedUpSet.contains(it.path) && !backedUpSet.contains(it.uriString)
                                        }.map { media ->
                                            val f = File(media.path)
                                            FileItem(
                                                id = media.id,
                                                name = media.name,
                                                path = media.path,
                                                sizeBytes = if (media.sizeBytes > 0L) media.sizeBytes else if (f.exists()) f.length() else 1024L,
                                                lastModified = media.dateTakenMs,
                                                isDirectory = false,
                                                type = if (media.isVideo) FileType.VIDEO else FileType.IMAGE
                                            ) to currentAlbum.name
                                        }
                                        if (pendingReqs.isNotEmpty()) {
                                            TransferManager.enqueueBatchUploadRequests(context, pendingReqs)
                                            Toast.makeText(context, "☁️ ${pendingReqs.size}টি বাকি ছবি ব্যাকআপ শুরু হয়েছে!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.telefyColors.success),
                                    shape = MaterialTheme.shapes.medium,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("Backup ($albumMissing)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.telefyColors.onSuccess)
                                }
                            }
                        }

                        // Live Folder Upload & Download % Dashboard inside opened folder
                        val folderUploadingTasks = remember(currentAlbum.items, taskQueue) {
                            val albumPaths = currentAlbum.items.map { it.path }.toSet()
                            val albumIds = currentAlbum.items.map { it.id }.toSet()
                            taskQueue.filter {
                                (it.state == TransferState.UPLOADING || it.state == TransferState.PENDING) &&
                                    (albumPaths.contains(it.fileItem.path) || albumIds.contains(it.fileItem.id) || it.targetFolderName.equals(currentAlbum.name, ignoreCase = true))
                            }
                        }
                        val folderActiveUpload = folderUploadingTasks.firstOrNull { it.state == TransferState.UPLOADING }
                        val folderDownloadProgresses = remember(currentAlbum.items, activeDownloads) {
                            currentAlbum.items.mapNotNull { item ->
                                activeDownloads[item.id] ?: activeDownloads[item.path] ?: activeDownloads[item.uriString]
                            }
                        }

                        if (folderUploadingTasks.isNotEmpty() || folderDownloadProgresses.isNotEmpty()) {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                border = BorderStroke(1.dp, MaterialTheme.telefyColors.cloud.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (folderUploadingTasks.isNotEmpty()) {
                                        val folderUploadPct = if (albumTotal > 0) ((albumBackedUp.toFloat() / albumTotal.toFloat()) * 100f).toInt().coerceIn(0, 100) else 0
                                        val currentFilePct = ((folderActiveUpload?.progress ?: 0f) * 100f).toInt().coerceIn(1, 99)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (folderActiveUpload != null) {
                                                    "⬆️ আপলোড হচ্ছে: $currentFilePct% (${folderActiveUpload.formattedSpeed})"
                                                } else {
                                                    "⏳ আপলোড কিউতে ${folderUploadingTasks.size}টি ছবি..."
                                                },
                                                color = MaterialTheme.telefyColors.cloud,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "ফোল্ডার: $folderUploadPct%",
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { (folderActiveUpload?.progress ?: 0.1f).coerceIn(0.05f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(MaterialTheme.shapes.extraSmall),
                                            color = MaterialTheme.telefyColors.cloud,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }

                                    if (folderDownloadProgresses.isNotEmpty()) {
                                        val avgDownloadPct = (folderDownloadProgresses.average() * 100).toInt().coerceIn(1, 100)
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "⬇️ ডাউনলোড হচ্ছে (${folderDownloadProgresses.size}টি ফাইল)",
                                                color = MaterialTheme.telefyColors.success,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "$avgDownloadPct%",
                                                color = MaterialTheme.telefyColors.success,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { (avgDownloadPct / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                                .clip(MaterialTheme.shapes.extraSmall),
                                            color = MaterialTheme.telefyColors.success,
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(gridColumnCount),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            val currentAlbumItems = currentAlbum.items
                            itemsIndexed(currentAlbumItems) { index, item ->
                                val isSelected = selectedMediaMap.containsKey(item.id)
                                PhotoGridItem(
                                    item = item,
                                    isSelected = isSelected,
                                    isSelectionMode = isSelectionMode,
                                    backedUpSet = backedUpSet,
                                    activeUploads = activeUploads,
                                    activeDownloads = activeDownloads,
                                    pendingPathsSet = pendingPathsSet,
                                    onClick = {
                                        if (isSelectionMode) {
                                            if (isSelected) selectedMediaMap.remove(item.id) else selectedMediaMap[item.id] = item
                                        } else {
                                            onOpenViewer(currentAlbumItems, index)
                                        }
                                    },
                                    onLongClick = {
                                        if (!isSelectionMode) {
                                            selectedMediaMap[item.id] = item
                                        }
                                    },
                                    sharedTransitionScope = sharedTransitionScope,
                                    animatedVisibilityScope = animatedVisibilityScope
                                )
                            }
                        }
                    } else {
                        val isVaultUnlocked by com.teledrive.app.security.CloudCryptoManager.isSecretVaultUnlocked.collectAsState()
                        val hiddenKeys by com.teledrive.app.security.CloudCryptoManager.hiddenFileKeys.collectAsState()
                        val allTimelineFlat = remember(timelinePhotos, searchQuery, isVaultUnlocked, hiddenKeys) {
                            val raw = if (searchQuery.isNotBlank()) {
                                SmartOcrSearchEngine.searchPhotosByOcr(context, searchQuery, timelinePhotos.values.flatten())
                            } else {
                                timelinePhotos.values.flatten()
                            }
                            if (isVaultUnlocked) raw else raw.filterNot { item ->
                                com.teledrive.app.security.CloudCryptoManager.isMediaHidden(item.path, item.name)
                            }
                        }
                        val filteredGroupedPhotos = remember(allTimelineFlat) {
                            allTimelineFlat.groupBy { it.dateHeader }.entries.toList()
                        }

                        val timelineGridState = rememberLazyGridState()
                        val timelineScope = rememberCoroutineScope()
                        val groupStartIndices = remember(filteredGroupedPhotos) {
                            var cursor = 0
                            filteredGroupedPhotos.associate { (hdr, list) ->
                                val idx = cursor
                                cursor += 1 + list.size
                                hdr to idx
                            }
                        }

                        Column(modifier = Modifier.fillMaxSize()) {
                            if (filteredGroupedPhotos.size > 1) {
                                val dateKeys = remember(filteredGroupedPhotos) { filteredGroupedPhotos.map { it.key } }
                                androidx.compose.foundation.lazy.LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                                ) {
                                    items(dateKeys.size) { idx ->
                                        val dateLbl = dateKeys[idx]
                                        Surface(
                                            shape = MaterialTheme.shapes.small,
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                            modifier = Modifier.clickable {
                                                val targetIdx = groupStartIndices[dateLbl] ?: 0
                                                timelineScope.launch {
                                                    timelineGridState.animateScrollToItem(targetIdx)
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = dateLbl,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            LazyVerticalGrid(
                                state = timelineGridState,
                                columns = GridCells.Fixed(gridColumnCount),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f).fillMaxWidth()
                            ) {
                                filteredGroupedPhotos.forEach { (dateHeader, itemsList) ->
                                    item(span = { GridItemSpan(gridColumnCount) }) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "$dateHeader (${itemsList.size})",
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (isSelectionMode) {
                                                val allGroupSel = itemsList.all { selectedMediaMap.containsKey(it.id) }
                                                Text(
                                                    text = if (allGroupSel) "Deselect Group" else "Select Group",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.clickable {
                                                        if (allGroupSel) itemsList.forEach { selectedMediaMap.remove(it.id) }
                                                        else itemsList.forEach { selectedMediaMap[it.id] = it }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                items(itemsList, key = { it.id }) { item ->
                                    val isSelected = selectedMediaMap.containsKey(item.id)
                                    PhotoGridItem(
                                        item = item,
                                        isSelected = isSelected,
                                        isSelectionMode = isSelectionMode,
                                        backedUpSet = backedUpSet,
                                        activeUploads = activeUploads,
                                        activeDownloads = activeDownloads,
                                        pendingPathsSet = pendingPathsSet,
                                        onClick = {
                                            if (isSelectionMode) {
                                                if (isSelected) selectedMediaMap.remove(item.id) else selectedMediaMap[item.id] = item
                                            } else {
                                                val flatIndex = allTimelineFlat.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                                                onOpenViewer(allTimelineFlat, flatIndex)
                                            }
                                        },
                                        onLongClick = {
                                            if (!isSelectionMode) {
                                                selectedMediaMap[item.id] = item
                                            }
                                        },
                                        sharedTransitionScope = sharedTransitionScope,
                                        animatedVisibilityScope = animatedVisibilityScope
                                    )
                                }
                            }
                        }
                        }
                    }
                }
            1 -> {
                // DEDICATED VIDEOS VIEW with Real Video Frame Thumbnails & 1x/2x/3x View Switcher
                val displayedVideos = videosList

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${displayedVideos.size} টি ভিডিও",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            gridColumnCount = when (gridColumnCount) {
                                1 -> 2
                                2 -> 3
                                else -> 1
                            }
                        }
                    ) {
                        Text(
                            text = when (gridColumnCount) {
                                1 -> "1x Large"
                                2 -> "2x Grid"
                                else -> "3x Compact"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumnCount),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(displayedVideos) { videoIndex, item ->
                        val isSelected = selectedMediaMap.containsKey(item.id)
                        with(sharedTransitionScope) {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium) else Modifier
                                    )
                                    .bounceClick()
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelectionMode) {
                                                if (isSelected) selectedMediaMap.remove(item.id) else selectedMediaMap[item.id] = item
                                            } else {
                                                onOpenViewer(displayedVideos, videoIndex)
                                            }
                                        },
                                        onLongClick = {
                                            if (!isSelectionMode) {
                                                selectedMediaMap[item.id] = item
                                            }
                                        }
                                    )
                            ) {
                                Column {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(if (gridColumnCount == 1) 185.dp else if (gridColumnCount == 2) 115.dp else 88.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        com.teledrive.app.ui.components.RealVideoThumbnail(
                                            pathOrUri = item.uriString.ifBlank { item.path },
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        // Multi-Select Checkbox Badge
                                        if (isSelectionMode) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(6.dp)
                                                    .size(24.dp)
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                                                        CircleShape
                                                    )
                                                    .border(1.5.dp, if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "Selected",
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                }
                                            }
                                        }
                                        // Backup Status Badge
                                        CloudBackupBadge(
                                            status = item.backupStatus,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                        )
                                        // Play Icon Overlay
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.6f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("▶", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        if (item.formattedDuration != null) {
                                            Text(
                                                text = item.formattedDuration,
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(6.dp)
                                                    .background(Color.Black.copy(alpha = 0.7f), MaterialTheme.shapes.extraSmall)
                                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                // CLEAN GOOGLE DRIVE-STYLE FOLDER & SUBFOLDER MANAGER
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("folders" to "📁 Phone Folders", "albums" to "🖼️ Media Albums").forEach { (mode, label) ->
                            val sel = folderBrowserMode == mode
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { folderBrowserMode = mode }
                            ) {
                                Text(
                                    text = label,
                                    color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Live System Health & Storage Freed Banner
                    val hasAllFilesNow = DeviceStorageManager.hasAllFilesDeletePermission()
                    val tgAuthState by com.teledrive.app.telegram.TelegramManager.getInstance(context).authState.collectAsState()
                    val isTgReady = tgAuthState is com.teledrive.app.telegram.TelegramAuthState.Authenticated
                    val freedBytes = remember(backedUpSet) { DeviceStorageManager.getTotalFreedBytes(context) }
                    val freedLabel = remember(freedBytes) {
                        when {
                            freedBytes >= 1024L * 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f GB", freedBytes / (1024.0 * 1024.0 * 1024.0))
                            freedBytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", freedBytes / (1024.0 * 1024.0))
                            else -> "${freedBytes / 1024L} KB"
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (!hasAllFilesNow || !isTgReady) MaterialTheme.telefyColors.warningContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, if (!hasAllFilesNow || !isTgReady) MaterialTheme.telefyColors.warning else MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clickable {
                                if (!hasAllFilesNow) showAllFilesPermissionDialog = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = (if (hasAllFilesNow) "✅ All Files" else "⚠️ All Files (Tap)") +
                                    "  •  " + (if (isTgReady) "✅ Telegram" else "⚠️ Login Needed"),
                                color = if (!hasAllFilesNow || !isTgReady) MaterialTheme.telefyColors.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "💾 খালি: $freedLabel",
                                color = MaterialTheme.telefyColors.success,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Wi-Fi Only & Nightly Sync Quick Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = if (wifiOnlyOn) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    val next = !wifiOnlyOn
                                    wifiOnlyOn = next
                                    DeviceStorageManager.setWifiOnlyBackup(context, next)
                                    Toast.makeText(context, if (next) "📶 শুধু Wi-Fi-তে অটো-ব্যাকআপ চালু" else "📶 মোবাইল ডেটা + Wi-Fi চালু", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Text(
                                text = if (wifiOnlyOn) "📶 Wi-Fi Only: ON" else "📶 Wi-Fi Only: OFF",
                                color = if (wifiOnlyOn) MaterialTheme.telefyColors.onCloud else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = if (nightlySyncOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    val next = !nightlySyncOn
                                    nightlySyncOn = next
                                    com.teledrive.app.storage.NightOwlScheduler.setNightOwlEnabled(context, next)
                                    Toast.makeText(context, if (next) "🌙 Nightly Sync (রাত ১২টা-৬টা, চার্জে) চালু" else "🌙 Nightly Sync বন্ধ (সবসময় সিঙ্ক)", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Text(
                                text = if (nightlySyncOn) "🌙 Nightly Sync: ON" else "🌙 Nightly Sync: OFF",
                                color = if (nightlySyncOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        Surface(
                            shape = MaterialTheme.shapes.extraSmall,
                            color = MaterialTheme.telefyColors.successContainer,
                            modifier = Modifier
                                .clickable {
                                    com.teledrive.app.storage.RealtimeFolderWatcher.refreshWatchers(context)
                                    com.teledrive.app.storage.AutoSyncEngine.triggerImmediateSync(context)
                                    Toast.makeText(context, "⚡ সব অটো-ব্যাকআপ ফোল্ডার সিঙ্ক শুরু হয়েছে!", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Text(
                                text = "⚡ Sync",
                                color = MaterialTheme.telefyColors.onSuccessContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (folderBrowserMode == "folders") {
                        val rootStorage = android.os.Environment.getExternalStorageDirectory()
                        val isAtRoot = currentStorageDir.absolutePath == rootStorage.absolutePath
                        val subFolders = remember(currentStorageDir, backedUpSet) {
                            DeviceStorageManager.getPhoneStorageFolders(currentStorageDir)
                        }

                        if (!isAtRoot) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        currentStorageDir = currentStorageDir.parentFile ?: rootStorage
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.telefyColors.cloud, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("⬆️ ${currentStorageDir.name} (উপরে যান)", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(subFolders, key = { it.absolutePath }) { dir ->
                                var isRecAuto by remember(dir.absolutePath) {
                                    mutableStateOf(DeviceStorageManager.isRecursiveAutoBackupPathEnabled(context, dir.absolutePath))
                                }
                                var isRecDelete by remember(dir.absolutePath) {
                                    mutableStateOf(DeviceStorageManager.isRecursiveDeleteAfterBackupPathEnabled(context, dir.absolutePath))
                                }
                                var showDirMenu by remember(dir.absolutePath) { mutableStateOf(false) }

                                val (allFiles, pendingPairs) = remember(dir.absolutePath, backedUpSet) {
                                    DeviceStorageManager.collectFilesRecursively(dir, backedUpSet)
                                }
                                val totalFiles = allFiles.size
                                val backedCount = (totalFiles - pendingPairs.size).coerceAtLeast(0)
                                val subDirCount = remember(dir.absolutePath) {
                                    DeviceStorageManager.getPhoneStorageFolders(dir).size
                                }
                                val folderTasks = remember(dir.absolutePath, taskQueue) {
                                    taskQueue.filter {
                                        (it.state == TransferState.UPLOADING || it.state == TransferState.PENDING) &&
                                            it.fileItem.path.startsWith(dir.absolutePath + "/")
                                    }
                                }
                                val activeTask = folderTasks.firstOrNull { it.state == TransferState.UPLOADING }
                                val activePct = ((activeTask?.progress ?: 0f) * 100f).toInt()
                                val prog = if (totalFiles > 0) (backedCount.toFloat() / totalFiles.toFloat()).coerceIn(0f, 1f) else 0f

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            isRecDelete -> MaterialTheme.telefyColors.danger.copy(alpha = 0.45f)
                                            isRecAuto -> MaterialTheme.telefyColors.success.copy(alpha = 0.45f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (subDirCount > 0) {
                                                currentStorageDir = dir
                                            } else {
                                                val syntheticAlbum = PhotoAlbum(
                                                    name = dir.name,
                                                    coverUri = allFiles.firstOrNull()?.path ?: "",
                                                    photoCount = totalFiles,
                                                    items = allFiles.map {
                                                        MediaItem(
                                                            id = it.id,
                                                            name = it.name,
                                                            path = it.path,
                                                            uriString = "",
                                                            dateTakenMs = it.lastModified,
                                                            dateHeader = "",
                                                            albumName = dir.name,
                                                            isVideo = it.type == FileType.VIDEO,
                                                            sizeBytes = it.sizeBytes
                                                        )
                                                    },
                                                    isAutoBackupEnabled = isRecAuto
                                                )
                                                statusModalAlbum = syntheticAlbum
                                            }
                                        }
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(MaterialTheme.shapes.small)
                                                    .background(
                                                        when {
                                                            isRecDelete -> MaterialTheme.telefyColors.dangerContainer.copy(alpha = 0.35f)
                                                            isRecAuto -> MaterialTheme.telefyColors.successContainer.copy(alpha = 0.35f)
                                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                                        }
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.FolderCopy,
                                                    contentDescription = dir.name,
                                                    tint = when {
                                                        isRecDelete -> MaterialTheme.telefyColors.onDangerContainer
                                                        isRecAuto -> MaterialTheme.telefyColors.success
                                                        else -> MaterialTheme.telefyColors.cloud
                                                    },
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(dir.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                                    if (isRecDelete) {
                                                        Text("BACKUP+DEL", color = MaterialTheme.telefyColors.onDangerContainer, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.background(MaterialTheme.telefyColors.dangerContainer, MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp, vertical = 1.dp))
                                                    } else if (isRecAuto) {
                                                        Text("BOTH", color = MaterialTheme.telefyColors.onSuccessContainer, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.background(MaterialTheme.telefyColors.successContainer, MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp, vertical = 1.dp))
                                                    }
                                                }
                                                Text(
                                                    text = when {
                                                        activeTask != null -> "⬆️ আপলোড: $activePct% • ফোল্ডার থাকবে, ফাইল অটো-সরে যাবে"
                                                        subDirCount > 0 -> "$subDirCount সাব-ফোল্ডার • $backedCount/$totalFiles ব্যাকআপ (${pendingPairs.size} বাকি)"
                                                        else -> "$backedCount/$totalFiles ব্যাকআপ (${pendingPairs.size} বাকি)"
                                                    },
                                                    color = if (activeTask != null) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1
                                                )
                                            }
                                            Box {
                                                IconButton(onClick = { showDirMenu = true }) {
                                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Menu", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                DropdownMenu(expanded = showDirMenu, onDismissRequest = { showDirMenu = false }) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                "✂️ Backup & Delete (ব্যাকআপ + ফোন থেকে ডিলিট)",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.telefyColors.danger
                                                            )
                                                        },
                                                        onClick = {
                                                            showDirMenu = false
                                                            if (!DeviceStorageManager.hasAllFilesDeletePermission()) {
                                                                showAllFilesPermissionDialog = true
                                                            }
                                                            isRecDelete = true
                                                            isRecAuto = true
                                                            DeviceStorageManager.setRecursiveDeleteAfterBackupPath(context, dir.absolutePath, true)
                                                            DeviceStorageManager.setRecursiveAutoBackupPath(context, dir.absolutePath, true)
                                                            com.teledrive.app.storage.RealtimeFolderWatcher.refreshWatchers(context)
                                                            com.teledrive.app.storage.AutoSyncEngine.triggerImmediateSync(context)
                                                            var deletedAlready = 0
                                                            val failedDeletePaths = mutableListOf<String>()
                                                            allFiles.filter { backedUpSet.contains(it.path) }.forEach { item ->
                                                                if (DeviceStorageManager.deleteLocalMediaFile(context, item.path)) {
                                                                    deletedAlready++
                                                                } else {
                                                                    failedDeletePaths.add(item.path)
                                                                }
                                                            }
                                                            if (failedDeletePaths.isNotEmpty() && !DeviceStorageManager.hasAllFilesDeletePermission()) {
                                                                DeviceStorageManager.createMediaStoreDeleteIntentSender(context, failedDeletePaths)?.let { sender ->
                                                                    mediaStoreDeleteLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(sender).build())
                                                                }
                                                            }
                                                            if (pendingPairs.isNotEmpty()) {
                                                                TransferManager.enqueueBatchUploadRequests(context, pendingPairs)
                                                            }
                                                            refreshLocalMedia()
                                                            Toast.makeText(
                                                                context,
                                                                "✂️ ${dir.name}: $deletedAlready টি ডিলিট ও ${pendingPairs.size}টি ব্যাকআপ+ডিলিট শুরু (সাব-ফোল্ডারসহ)!",
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                "☁️ Both (ব্যাকআপ + ফোনেও থাকবে)",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.telefyColors.success
                                                            )
                                                        },
                                                        onClick = {
                                                            showDirMenu = false
                                                            isRecDelete = false
                                                            isRecAuto = true
                                                            DeviceStorageManager.setRecursiveDeleteAfterBackupPath(context, dir.absolutePath, false)
                                                            DeviceStorageManager.setRecursiveAutoBackupPath(context, dir.absolutePath, true)
                                                            com.teledrive.app.storage.RealtimeFolderWatcher.refreshWatchers(context)
                                                            com.teledrive.app.storage.AutoSyncEngine.triggerImmediateSync(context)
                                                            if (pendingPairs.isNotEmpty()) {
                                                                TransferManager.enqueueBatchUploadRequests(context, pendingPairs)
                                                            }
                                                            Toast.makeText(
                                                                context,
                                                                "☁️ ${dir.name}: Both মোড চালু — ${pendingPairs.size}টি ফাইল ব্যাকআপ শুরু!",
                                                                Toast.LENGTH_SHORT
                                                            ).show()
                                                        }
                                                    )
                                                    if (isRecAuto || isRecDelete) {
                                                        DropdownMenuItem(
                                                            text = { Text("⏸️ অটো-সিঙ্ক বন্ধ করুন", style = MaterialTheme.typography.labelMedium) },
                                                            onClick = {
                                                                showDirMenu = false
                                                                isRecAuto = false
                                                                isRecDelete = false
                                                                DeviceStorageManager.setRecursiveAutoBackupPath(context, dir.absolutePath, false)
                                                                DeviceStorageManager.setRecursiveDeleteAfterBackupPath(context, dir.absolutePath, false)
                                                                Toast.makeText(context, "⚪ ${dir.name}: অটো-সিঙ্ক বন্ধ", Toast.LENGTH_SHORT).show()
                                                            }
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text("📊 ব্যাকআপ স্ট্যাটাস দেখুন", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) },
                                                        onClick = {
                                                            showDirMenu = false
                                                            statusModalAlbum = PhotoAlbum(
                                                                name = dir.name,
                                                                coverUri = allFiles.firstOrNull()?.path ?: "",
                                                                photoCount = totalFiles,
                                                                items = allFiles.map {
                                                                    MediaItem(
                                                                        id = it.id,
                                                                        name = it.name,
                                                                        path = it.path,
                                                                        uriString = "",
                                                                        dateTakenMs = it.lastModified,
                                                                        dateHeader = "",
                                                                        albumName = dir.name,
                                                                        isVideo = it.type == FileType.VIDEO,
                                                                        sizeBytes = it.sizeBytes
                                                                    )
                                                                },
                                                                isAutoBackupEnabled = isRecAuto
                                                            )
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        if (totalFiles > 0 || activeTask != null) {
                                            Spacer(modifier = Modifier.height(6.dp))
                                            LinearProgressIndicator(
                                                progress = { activeTask?.progress?.coerceIn(0.05f, 1f) ?: prog },
                                                modifier = Modifier.fillMaxWidth().height(3.dp).clip(MaterialTheme.shapes.extraSmall),
                                                color = if (activeTask != null) MaterialTheme.telefyColors.cloud else if (pendingPairs.isEmpty()) MaterialTheme.telefyColors.success else MaterialTheme.telefyColors.warning,
                                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // CLEAN GOOGLE DRIVE-STYLE MEDIA ALBUMS LIST
                        val displayedAlbums = if (albumsList.isNotEmpty()) albumsList else listOf(
                            PhotoAlbum("Camera", "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=800", 124, emptyList(), isAutoBackupEnabled = true),
                            PhotoAlbum("Screenshots", "https://images.unsplash.com/photo-1519501025264-65ba15a82390?w=800", 38, emptyList(), isAutoBackupEnabled = false),
                            PhotoAlbum("Telegram", "https://images.unsplash.com/photo-1448375240586-882707db888b?w=800", 52, emptyList(), isAutoBackupEnabled = true),
                            PhotoAlbum("WhatsApp Images", "https://images.unsplash.com/photo-1509316975850-ff9c5deb0cd9?w=800", 86, emptyList(), isAutoBackupEnabled = false),
                            PhotoAlbum("Downloads", "https://images.unsplash.com/photo-1464822759023-fed622ff2c3b?w=800", 21, emptyList(), isAutoBackupEnabled = false)
                        )

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedAlbums, key = { it.name }) { album ->
                                var isAutoBackupOn by remember(album.name, album.isAutoBackupEnabled) {
                                    mutableStateOf(DeviceStorageManager.isAutoBackupFolderEnabled(context, album.name))
                                }
                                var isDeleteAfterBackupOn by remember(album.name) {
                                    mutableStateOf(DeviceStorageManager.isDeleteAfterBackupFolderEnabled(context, album.name))
                                }
                                var showAlbumMenu by remember(album.name) { mutableStateOf(false) }
                                val totalCount = album.items.size.takeIf { it > 0 } ?: album.photoCount
                                val backedUpCount = remember(album.items, backedUpSet) {
                                    album.items.count { backedUpSet.contains(it.path) || backedUpSet.contains(it.uriString) }
                                }
                                val missingCount = (totalCount - backedUpCount).coerceAtLeast(0)
                                val albumProgress = if (totalCount > 0) (backedUpCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f

                                val albumTasks = remember(album.name, album.items, taskQueue) {
                                    val paths = album.items.map { it.path }.toSet()
                                    taskQueue.filter {
                                        (it.state == TransferState.UPLOADING || it.state == TransferState.PENDING) &&
                                            (paths.contains(it.fileItem.path) || it.targetFolderName.equals(album.name, ignoreCase = true))
                                    }
                                }
                                val activeUpTask = albumTasks.firstOrNull { it.state == TransferState.UPLOADING }
                                val activeUpPct = ((activeUpTask?.progress ?: 0f) * 100f).toInt()
                                val albumDownPct = remember(album.items, activeDownloads) {
                                    val downs = album.items.mapNotNull { activeDownloads[it.id] ?: activeDownloads[it.path] }
                                    if (downs.isNotEmpty()) (downs.average() * 100).toInt().coerceIn(1, 100) else 0
                                }
                                val isTransferring = albumTasks.isNotEmpty() || albumDownPct > 0

                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            isTransferring -> MaterialTheme.telefyColors.cloud.copy(alpha = 0.75f)
                                            isDeleteAfterBackupOn -> MaterialTheme.telefyColors.danger.copy(alpha = 0.55f)
                                            isAutoBackupOn -> MaterialTheme.telefyColors.success.copy(alpha = 0.45f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            activeAlbumFilter = album
                                            selectedTab = 0
                                        }
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            AsyncImage(
                                                model = ImageRequest.Builder(LocalContext.current)
                                                    .data(album.coverUri)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = album.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(MaterialTheme.shapes.small)
                                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Text(album.name, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                                    if (isDeleteAfterBackupOn) {
                                                        Text("BACKUP+DEL", color = MaterialTheme.telefyColors.onDangerContainer, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.background(MaterialTheme.telefyColors.dangerContainer, MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp, vertical = 1.dp))
                                                    } else if (isAutoBackupOn) {
                                                        Text("BOTH", color = MaterialTheme.telefyColors.onSuccessContainer, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.background(MaterialTheme.telefyColors.successContainer, MaterialTheme.shapes.extraSmall).padding(horizontal = 4.dp, vertical = 1.dp))
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = when {
                                                        albumDownPct > 0 -> "⬇️ ডাউনলোড: $albumDownPct%"
                                                        activeUpTask != null -> "⬆️ আপলোড: $activeUpPct% • $backedUpCount/$totalCount"
                                                        missingCount == 0 && totalCount > 0 -> "✅ সব ব্যাকআপ ($backedUpCount/$totalCount)"
                                                        else -> "✅ $backedUpCount ব্যাকআপ  •  ⏳ $missingCount বাকি"
                                                    },
                                                    color = when {
                                                        albumTasks.isNotEmpty() || albumDownPct > 0 -> MaterialTheme.telefyColors.cloud
                                                        missingCount == 0 && totalCount > 0 -> MaterialTheme.telefyColors.success
                                                        else -> MaterialTheme.telefyColors.warning
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1
                                                )
                                            }
                                            Box {
                                                IconButton(onClick = { showAlbumMenu = true }) {
                                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Folder Menu", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                                DropdownMenu(
                                                    expanded = showAlbumMenu,
                                                    onDismissRequest = { showAlbumMenu = false }
                                                ) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                "✂️ Backup & Delete (ব্যাকআপ + ফোন থেকে ডিলিট)",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.telefyColors.danger
                                                            )
                                                        },
                                                        onClick = {
                                                            showAlbumMenu = false
                                                            if (!DeviceStorageManager.hasAllFilesDeletePermission()) {
                                                                showAllFilesPermissionDialog = true
                                                            }
                                                            isDeleteAfterBackupOn = true
                                                            isAutoBackupOn = true
                                                            DeviceStorageManager.setDeleteAfterBackupFolder(context, album.name, true)
                                                            DeviceStorageManager.setAutoBackupFolder(context, album.name, true)
                                                            com.teledrive.app.storage.RealtimeFolderWatcher.refreshWatchers(context)
                                                            com.teledrive.app.storage.AutoSyncEngine.triggerImmediateSync(context)
                                                            var delCount = 0
                                                            val failedAlbumDeletes = mutableListOf<String>()
                                                            album.items.filter { backedUpSet.contains(it.path) || backedUpSet.contains(it.uriString) }.forEach { m ->
                                                                if (DeviceStorageManager.deleteLocalMediaFile(context, m.path, m.uriString)) {
                                                                    delCount++
                                                                } else {
                                                                    failedAlbumDeletes.add(m.uriString.ifBlank { m.path })
                                                                }
                                                            }
                                                            if (failedAlbumDeletes.isNotEmpty() && !DeviceStorageManager.hasAllFilesDeletePermission()) {
                                                                DeviceStorageManager.createMediaStoreDeleteIntentSender(context, failedAlbumDeletes)?.let { sender ->
                                                                    mediaStoreDeleteLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(sender).build())
                                                                }
                                                            }
                                                            val pendingItems = album.items.filter {
                                                                !backedUpSet.contains(it.path) && !backedUpSet.contains(it.uriString)
                                                            }.map { media ->
                                                                val f = File(media.path)
                                                                FileItem(
                                                                    id = media.id,
                                                                    name = media.name,
                                                                    path = media.path,
                                                                    sizeBytes = if (media.sizeBytes > 0L) media.sizeBytes else if (f.exists()) f.length() else 1024L,
                                                                    lastModified = media.dateTakenMs,
                                                                    isDirectory = false,
                                                                    type = if (media.isVideo) FileType.VIDEO else FileType.IMAGE
                                                                ) to album.name
                                                            }
                                                            if (pendingItems.isNotEmpty()) {
                                                                TransferManager.enqueueBatchUploadRequests(context, pendingItems)
                                                            }
                                                            refreshLocalMedia()
                                                            Toast.makeText(context, "✂️ ${album.name}: $delCount টি ডিলিট ও ${pendingItems.size}টি ব্যাকআপ+ডিলিট শুরু!", Toast.LENGTH_LONG).show()
                                                        }
                                                    )
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                "☁️ Both (ব্যাকআপ + ফোনেও থাকবে)",
                                                                style = MaterialTheme.typography.labelMedium,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.telefyColors.success
                                                            )
                                                        },
                                                        onClick = {
                                                            showAlbumMenu = false
                                                            isDeleteAfterBackupOn = false
                                                            isAutoBackupOn = true
                                                            DeviceStorageManager.setDeleteAfterBackupFolder(context, album.name, false)
                                                            DeviceStorageManager.setAutoBackupFolder(context, album.name, true)
                                                            albumsList = albumsList.map {
                                                                if (it.name == album.name) it.copy(isAutoBackupEnabled = true) else it
                                                            }
                                                            com.teledrive.app.storage.RealtimeFolderWatcher.refreshWatchers(context)
                                                            com.teledrive.app.storage.AutoSyncEngine.triggerImmediateSync(context)
                                                            val pendingItems = album.items.filter {
                                                                !backedUpSet.contains(it.path) && !backedUpSet.contains(it.uriString)
                                                            }.map { media ->
                                                                val f = File(media.path)
                                                                FileItem(
                                                                    id = media.id,
                                                                    name = media.name,
                                                                    path = media.path,
                                                                    sizeBytes = if (media.sizeBytes > 0L) media.sizeBytes else if (f.exists()) f.length() else 1024L,
                                                                    lastModified = media.dateTakenMs,
                                                                    isDirectory = false,
                                                                    type = if (media.isVideo) FileType.VIDEO else FileType.IMAGE
                                                                ) to album.name
                                                            }
                                                            if (pendingItems.isNotEmpty()) {
                                                                TransferManager.enqueueBatchUploadRequests(context, pendingItems)
                                                            }
                                                            Toast.makeText(context, "☁️ ${album.name}: Both মোড চালু — ${pendingItems.size}টি ব্যাকআপ শুরু!", Toast.LENGTH_SHORT).show()
                                                        }
                                                    )
                                                    if (isAutoBackupOn || isDeleteAfterBackupOn) {
                                                        DropdownMenuItem(
                                                            text = { Text("⏸️ অটো-সিঙ্ক বন্ধ করুন", style = MaterialTheme.typography.labelMedium) },
                                                            onClick = {
                                                                showAlbumMenu = false
                                                                isAutoBackupOn = false
                                                                isDeleteAfterBackupOn = false
                                                                DeviceStorageManager.setAutoBackupFolder(context, album.name, false)
                                                                DeviceStorageManager.setDeleteAfterBackupFolder(context, album.name, false)
                                                                albumsList = albumsList.map {
                                                                    if (it.name == album.name) it.copy(isAutoBackupEnabled = false) else it
                                                                }
                                                                Toast.makeText(context, "⚪ ${album.name}: অটো-সিঙ্ক বন্ধ", Toast.LENGTH_SHORT).show()
                                                            }
                                                        )
                                                    }
                                                    DropdownMenuItem(
                                                        text = { Text("📊 ব্যাকআপ স্ট্যাটাস দেখুন", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) },
                                                        onClick = {
                                                            showAlbumMenu = false
                                                            statusModalAlbum = album
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = {
                                                when {
                                                    albumDownPct > 0 -> (albumDownPct / 100f).coerceIn(0f, 1f)
                                                    activeUpTask != null -> activeUpTask.progress.coerceIn(0.05f, 1f)
                                                    else -> albumProgress
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .clip(MaterialTheme.shapes.extraSmall),
                                            color = when {
                                                albumTasks.isNotEmpty() || albumDownPct > 0 -> MaterialTheme.telefyColors.cloud
                                                missingCount == 0 && totalCount > 0 -> MaterialTheme.telefyColors.success
                                                else -> MaterialTheme.telefyColors.warning
                                            },
                                            trackColor = MaterialTheme.colorScheme.surfaceVariant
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

    // Google Photos Style Multi-Select Floating Action Bar
    if (isSelectionMode) {
        Card(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 16.dp,
                    end = 16.dp,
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
                        text = "${selectedMediaMap.size} item(s) selected",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Batch backup to Telegram Cloud",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Free Up Space (Delete Local Copy)
                    IconButton(
                        onClick = {
                            val count = selectedMediaMap.size
                            var moved = 0
                            selectedMediaMap.values.forEach { media ->
                                if (media.path.isNotBlank() && RecycleBinManager.moveToTrash(context, File(media.path))) moved++
                            }
                            selectedMediaMap.clear()
                            Toast.makeText(
                                context,
                                if (moved > 0) "$moved item(s) moved to Bin (kept ${RecycleBinManager.RETENTION_DAYS} days) 🗑️"
                                else "Could not move the selected item(s) to Bin",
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

                    // #8 Photo Collage Maker + #3 Custom Border Color Picker (when 2..4 images selected)
                    val selectedImages = selectedMediaMap.values.filter { !it.isVideo && it.path.isNotBlank() }
                    var showCollageColorDialog by remember { mutableStateOf(false) }
                    if (showCollageColorDialog) {
                        AlertDialog(
                            onDismissRequest = { showCollageColorDialog = false },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            title = { Text("Choose Collage Background", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                            text = {
                                Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                                    listOf(
                                        "White" to android.graphics.Color.WHITE,
                                        "Black" to android.graphics.Color.BLACK,
                                        "Sky" to android.graphics.Color.rgb(14, 165, 233)
                                    ).forEach { (lbl, bgCol) ->
                                        Button(
                                            onClick = {
                                                showCollageColorDialog = false
                                                try {
                                                    val cellSize = 520
                                                    val gap = 14
                                                    val totalDim = cellSize * 2 + gap * 3
                                                    val outBmp = android.graphics.Bitmap.createBitmap(totalDim, totalDim, android.graphics.Bitmap.Config.ARGB_8888)
                                                    val canvas = android.graphics.Canvas(outBmp)
                                                    canvas.drawColor(bgCol)
                                                    selectedImages.take(4).forEachIndexed { idx, media ->
                                                        val bmp = android.graphics.BitmapFactory.decodeFile(media.path)
                                                        if (bmp != null) {
                                                            val scaled = android.graphics.Bitmap.createScaledBitmap(bmp, cellSize, cellSize, true)
                                                            val col = idx % 2
                                                            val row = idx / 2
                                                            val x = gap + col * (cellSize + gap).toFloat()
                                                            val y = gap + row * (cellSize + gap).toFloat()
                                                            canvas.drawBitmap(scaled, x, y, null)
                                                            scaled.recycle()
                                                            bmp.recycle()
                                                        }
                                                    }
                                                    val picDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES)
                                                    picDir.mkdirs()
                                                    val outFile = File(picDir, "TeleDrive_Collage_${System.currentTimeMillis()}.jpg")
                                                    java.io.FileOutputStream(outFile).use { outBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
                                                    outBmp.recycle()
                                                    Toast.makeText(context, "🧩 Collage saved: ${outFile.name}", Toast.LENGTH_LONG).show()
                                                    selectedMediaMap.clear()
                                                } catch (e: Exception) {
                                                    Toast.makeText(context, "Collage error: ${e.message}", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                    }
                                }
                            },
                            confirmButton = {},
                            dismissButton = {
                                TextButton(onClick = { showCollageColorDialog = false }) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        )
                    }
                    if (selectedImages.size in 2..4) {
                        IconButton(
                            onClick = { showCollageColorDialog = true },
                            modifier = Modifier
                                .size(38.dp)
                                .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f), CircleShape)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = "Create Collage",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // #2 Move/Upload to Custom Cloud Folder Picker
                    var showTargetFolderPicker by remember { mutableStateOf(false) }
                    if (showTargetFolderPicker) {
                        val availableFolders = com.teledrive.app.storage.CloudFolderManager.folders.collectAsState().value
                        AlertDialog(
                            onDismissRequest = { showTargetFolderPicker = false },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            title = { Text("Move to Cloud Folder", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val folderNames = (listOf("Favorites_Move") + availableFolders.map { it.name }).distinct().take(8)
                                    folderNames.forEach { targetName ->
                                        OutlinedButton(
                                            onClick = {
                                                val requests = selectedMediaMap.values.mapNotNull { media ->
                                                    if (media.path.isNotBlank()) {
                                                        FileItem(
                                                            id = media.id,
                                                            name = media.name,
                                                            path = media.path,
                                                            sizeBytes = media.sizeBytes.coerceAtLeast(1024L),
                                                            lastModified = media.dateTakenMs,
                                                            isDirectory = false,
                                                            type = if (media.isVideo) FileType.VIDEO else FileType.IMAGE
                                                        ) to targetName
                                                    } else null
                                                }
                                                if (requests.isNotEmpty()) {
                                                    TransferManager.enqueueBatchUploadRequests(context, requests)
                                                    Toast.makeText(context, "📁 ${requests.size}টি ফাইল '$targetName' ফোল্ডারে পাঠানো হয়েছে!", Toast.LENGTH_SHORT).show()
                                                }
                                                showTargetFolderPicker = false
                                                selectedMediaMap.clear()
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("📁 $targetName", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            },
                            confirmButton = {},
                            dismissButton = {
                                TextButton(onClick = { showTargetFolderPicker = false }) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        )
                    }
                    IconButton(
                        onClick = { showTargetFolderPicker = true },
                        modifier = Modifier
                            .size(38.dp)
                            .background(MaterialTheme.telefyColors.success.copy(alpha = 0.2f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderCopy,
                            contentDescription = "Move to Cloud Folder",
                            tint = MaterialTheme.telefyColors.success,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Cloud Batch Backup Button
                    Button(
                        onClick = {
                            val items = selectedMediaMap.values.toList()
                            val requests = items.mapNotNull { media ->
                                if (media.path.isNotBlank()) {
                                    val f = File(media.path)
                                    val fileItem = FileItem(
                                        id = media.id,
                                        name = media.name,
                                        path = media.path,
                                        sizeBytes = if (media.sizeBytes > 0L) media.sizeBytes else if (f.exists()) f.length() else 1024L,
                                        lastModified = media.dateTakenMs,
                                        isDirectory = false,
                                        type = if (media.isVideo) FileType.VIDEO else FileType.IMAGE
                                    )
                                    val targetFolder = when {
                                        media.albumName.contains("Screenshot", ignoreCase = true) -> "Screenshots"
                                        media.isVideo -> "Videos"
                                        media.albumName.isNotBlank() -> media.albumName
                                        else -> "Camera"
                                    }
                                    fileItem to targetFolder
                                } else null
                            }
                            if (requests.isNotEmpty()) {
                                TransferManager.enqueueBatchUploadRequests(context, requests)
                                Toast.makeText(context, "☁️ ${requests.size}টি ফাইল টেলিগ্রাম ক্লাউডে ব্যাকআপ শুরু হয়েছে!", Toast.LENGTH_LONG).show()
                            }
                            selectedMediaMap.clear()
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
                            text = "Backup (${selectedMediaMap.size})",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }

    // 1. Confirm Backup & Delete Local Dialog
    val targetAlbum = confirmBackupDeleteAlbum
    if (targetAlbum != null) {
        val alreadyBacked = targetAlbum.items.filter { backedUpSet.contains(it.path) || backedUpSet.contains(it.uriString) }
        val notBacked = targetAlbum.items.filter { !backedUpSet.contains(it.path) && !backedUpSet.contains(it.uriString) }
        AlertDialog(
            onDismissRequest = { confirmBackupDeleteAlbum = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("🗑️ ব্যাকআপ করে ফোন থেকে মুছুন?", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "ফোল্ডার: ${targetAlbum.name}",
                        color = MaterialTheme.telefyColors.cloud,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• আগে থেকেই ব্যাকআপ আছে: ${alreadyBacked.size}টি (ফোন থেকে মুছে যাবে)\n• নতুন ব্যাকআপ হবে: ${notBacked.size}টি (আপলোড শেষে ফোন থেকে অটো-ডিলিট হবে)",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmBackupDeleteAlbum = null
                        DeviceStorageManager.setDeleteAfterBackupFolder(context, targetAlbum.name, true)
                        DeviceStorageManager.setAutoBackupFolder(context, targetAlbum.name, true)
                        var deletedLocal = 0
                        alreadyBacked.forEach { m ->
                            if (DeviceStorageManager.deleteLocalMediaFile(context, m.path, m.uriString)) {
                                deletedLocal++
                            }
                        }
                        if (notBacked.isNotEmpty()) {
                            val pendingItems = notBacked.map { media ->
                                val f = File(media.path)
                                FileItem(
                                    id = media.id,
                                    name = media.name,
                                    path = media.path,
                                    sizeBytes = if (media.sizeBytes > 0L) media.sizeBytes else if (f.exists()) f.length() else 1024L,
                                    lastModified = media.dateTakenMs,
                                    isDirectory = false,
                                    type = if (media.isVideo) FileType.VIDEO else FileType.IMAGE
                                ) to targetAlbum.name
                            }
                            TransferManager.enqueueBatchUploadRequests(context, pendingItems)
                        }
                        refreshLocalMedia()
                        Toast.makeText(
                            context,
                            "🗑️ $deletedLocal টি মুছে ফেলা হয়েছে এবং ${notBacked.size}টি ব্যাকআপ+ডিলিট কিউতে!",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.telefyColors.danger)
                ) {
                    Text("Backup & Delete", color = MaterialTheme.telefyColors.onDanger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmBackupDeleteAlbum = null }) {
                    Text("বাতিল", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    // 2. Folder Backup Status Dialog (Backed Up / Pending / Failed / Uploading %)
    val album = statusModalAlbum
    if (album != null) {
        var statusFilter by remember { mutableStateOf("all") } // all, done, pending, failed
        val taskByPath = remember(taskQueue) { taskQueue.associateBy { it.fileItem.path } }

        val categorized = remember(album.items, backedUpSet, taskQueue) {
            album.items.map { media ->
                val t = taskByPath[media.path]
                val isBacked = backedUpSet.contains(media.path) || backedUpSet.contains(media.uriString)
                val cat = when {
                    t?.state == TransferState.UPLOADING -> "uploading"
                    t?.state == TransferState.FAILED -> "failed"
                    t?.state == TransferState.PENDING -> "pending"
                    isBacked -> "done"
                    else -> "pending"
                }
                Triple(media, cat, t)
            }
        }
        val doneCount = categorized.count { it.second == "done" }
        val pendingCount = categorized.count { it.second == "pending" || it.second == "uploading" }
        val failedCount = categorized.count { it.second == "failed" }
        val filteredList = remember(categorized, statusFilter) {
            when (statusFilter) {
                "done" -> categorized.filter { it.second == "done" }
                "pending" -> categorized.filter { it.second == "pending" || it.second == "uploading" }
                "failed" -> categorized.filter { it.second == "failed" }
                else -> categorized
            }
        }

        AlertDialog(
            onDismissRequest = { statusModalAlbum = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Column {
                    Text("📊 ${album.name} — ব্যাকআপ স্ট্যাটাস", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            Triple("all", "সব (${categorized.size})", MaterialTheme.colorScheme.surfaceVariant),
                            Triple("done", "✅ হয়েছে ($doneCount)", MaterialTheme.telefyColors.successContainer),
                            Triple("pending", "⏳ বাকি ($pendingCount)", MaterialTheme.telefyColors.info),
                            Triple("failed", "❌ ফেইল্ড ($failedCount)", MaterialTheme.telefyColors.dangerContainer)
                        ).forEach { (key, label, bg) ->
                            val sel = statusFilter == key
                            Box(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(if (sel) bg else MaterialTheme.colorScheme.surfaceVariant)
                                    .border(1.dp, if (sel) MaterialTheme.colorScheme.outline else Color.Transparent, MaterialTheme.shapes.extraSmall)
                                    .clickable { statusFilter = key }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(label, color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 340.dp)) {
                    if (filteredList.isEmpty()) {
                        Text("এই ক্যাটাগরিতে কোনো ফাইল নেই", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredList, key = { it.first.id }) { (media, cat, task) ->
                                val pct = ((task?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = media.name,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            when (cat) {
                                                "uploading" -> Text("⬆️ $pct%", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                "done" -> Text("✅ Backed Up", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                "failed" -> Text(
                                                    text = "🔄 Retry",
                                                    color = MaterialTheme.telefyColors.onDangerContainer,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier
                                                        .background(MaterialTheme.telefyColors.dangerContainer, MaterialTheme.shapes.extraSmall)
                                                        .clickable { TransferManager.retrySingleTask(context, media.path) }
                                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                                else -> Text("⏳ বাকি", color = MaterialTheme.telefyColors.warning, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        if (cat == "uploading" && task != null) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            LinearProgressIndicator(
                                                progress = { task.progress.coerceIn(0.03f, 1f) },
                                                modifier = Modifier.fillMaxWidth().height(3.dp).clip(MaterialTheme.shapes.extraSmall),
                                                color = MaterialTheme.telefyColors.cloud,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                    if (pendingCount > 0 || failedCount > 0) {
                        Button(
                            onClick = {
                                if (failedCount > 0) TransferManager.retryFailedTasks(context)
                                val toUpload = categorized.filter { it.second == "pending" && it.third == null }.map { (media, _, _) ->
                                    val f = File(media.path)
                                    FileItem(
                                        id = media.id,
                                        name = media.name,
                                        path = media.path,
                                        sizeBytes = if (media.sizeBytes > 0L) media.sizeBytes else if (f.exists()) f.length() else 1024L,
                                        lastModified = media.dateTakenMs,
                                        isDirectory = false,
                                        type = if (media.isVideo) FileType.VIDEO else FileType.IMAGE
                                    ) to album.name
                                }
                                if (toUpload.isNotEmpty()) {
                                    TransferManager.enqueueBatchUploadRequests(context, toUpload)
                                }
                                Toast.makeText(context, "⬆️ ${album.name}: বাকি/ফেইল্ড আপলোড শুরু!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Text("Backup Rest", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    TextButton(onClick = { statusModalAlbum = null }) {
                        Text("বন্ধ করুন", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        )
    }

    // 3. Global Live Upload Progress & Queue Sheet
    if (showLiveUploadSheet) {
        var queueFilter by remember { mutableStateOf("all") }
        val filteredTasks = remember(taskQueue, queueFilter) {
            when (queueFilter) {
                "uploading" -> taskQueue.filter { it.state == TransferState.UPLOADING || it.state == TransferState.PENDING }
                "done" -> taskQueue.filter { it.state == TransferState.COMPLETED }
                "failed" -> taskQueue.filter { it.state == TransferState.FAILED }
                else -> taskQueue
            }
        }
        AlertDialog(
            onDismissRequest = { showLiveUploadSheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Column {
                    Text("⬆️ লাইভ আপলোড প্রগ্রেস ও স্ট্যাটাস", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "all" to "সব (${taskQueue.size})",
                            "uploading" to "⬆️ চলছে/বাকি (${taskQueue.count { it.state == TransferState.UPLOADING || it.state == TransferState.PENDING }})",
                            "done" to "✅ হয়েছে (${taskQueue.count { it.state == TransferState.COMPLETED }})",
                            "failed" to "❌ ফেইল্ড (${taskQueue.count { it.state == TransferState.FAILED }})"
                        ).forEach { (key, label) ->
                            val sel = queueFilter == key
                            Box(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { queueFilter = key }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(label, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            },
            text = {
                Box(modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp, max = 340.dp)) {
                    if (filteredTasks.isEmpty()) {
                        Text("কোনো আপলোড টাস্ক নেই", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.Center))
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(filteredTasks, key = { "${it.fileItem.path}_${it.targetFolderName}" }) { task ->
                                val pct = (task.progress * 100f).toInt().coerceIn(0, 100)
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(task.fileItem.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                                                Text("#${task.targetFolderName}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            when (task.state) {
                                                TransferState.UPLOADING -> Text("⬆️ $pct%", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                TransferState.PENDING -> Text("⏳ বাকি (0%)", color = MaterialTheme.telefyColors.warning, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                TransferState.COMPLETED -> Text("✅ 100% Done", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                TransferState.FAILED -> Text(
                                                    text = "❌ Retry",
                                                    color = MaterialTheme.telefyColors.onDangerContainer,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier
                                                        .background(MaterialTheme.telefyColors.dangerContainer, MaterialTheme.shapes.extraSmall)
                                                        .clickable { TransferManager.retrySingleTask(context, task.fileItem.path) }
                                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                                )
                                                else -> Text(task.state.name, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        if (task.state == TransferState.UPLOADING) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            LinearProgressIndicator(
                                                progress = { task.progress.coerceIn(0.03f, 1f) },
                                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(MaterialTheme.shapes.extraSmall),
                                                color = MaterialTheme.telefyColors.cloud,
                                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                    if (taskQueue.any { it.state == TransferState.FAILED }) {
                        Button(
                            onClick = { TransferManager.retryFailedTasks(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.telefyColors.danger)
                        ) {
                            Text("Retry Failed", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (taskQueue.any { it.state == TransferState.COMPLETED }) {
                        TextButton(onClick = { TransferManager.clearCompletedTasks() }) {
                            Text("Clear Done", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    TextButton(onClick = { showLiveUploadSheet = false }) {
                        Text("বন্ধ করুন", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        )
        // 4. All Files Access Permission Dialog (Android 11+ Auto-Delete)
    if (showAllFilesPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showAllFilesPermissionDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("🔐 অটো-ডিলিট পারমিশন প্রয়োজন", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "ব্যাকআপ শেষ হলে ফোন থেকে স্বয়ংক্রিয়ভাবে ফাইল মুছে ফেলতে (ম্যানুয়াল কনফার্ম ছাড়াই) TeleDrive-কে 'All Files Access' পারমিশন দিন।",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAllFilesPermissionDialog = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            try {
                                val intent = Intent(
                                    android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                context.startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("পারমিশন দিন", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAllFilesPermissionDialog = false }) {
                    Text("পরে", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}
}
}

/**
 * Visual Cloud Backup Badge (Google Photos Style)
 */
@Composable
fun CloudBackupBadge(
    status: BackupStatus,
    progress: Float = 0f,
    downloadProgress: Float = 0f,
    modifier: Modifier = Modifier
) {
    val isDownloading = downloadProgress > 0f
    val bgColor = when {
        isDownloading -> MaterialTheme.telefyColors.success
        status == BackupStatus.BACKED_UP -> MaterialTheme.telefyColors.success
        status == BackupStatus.SYNCING -> MaterialTheme.telefyColors.cloud
        status == BackupStatus.PENDING -> MaterialTheme.telefyColors.warning
        else -> MaterialTheme.telefyColors.danger
    }
    val contentColor = when {
        isDownloading -> MaterialTheme.telefyColors.onSuccess
        status == BackupStatus.BACKED_UP -> MaterialTheme.telefyColors.onSuccess
        status == BackupStatus.SYNCING -> MaterialTheme.telefyColors.onCloud
        status == BackupStatus.PENDING -> MaterialTheme.telefyColors.onWarning
        else -> MaterialTheme.telefyColors.onDanger
    }

    if (isDownloading || status == BackupStatus.SYNCING) {
        val pct = (((if (isDownloading) downloadProgress else progress)) * 100f).toInt().coerceIn(1, 99)
        Row(
            modifier = modifier
                .clip(MaterialTheme.shapes.small)
                .background(bgColor.copy(alpha = 0.94f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(
                progress = { if (isDownloading) downloadProgress else progress.coerceIn(0.05f, 1f) },
                color = contentColor,
                strokeWidth = 1.8.dp,
                modifier = Modifier.size(11.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = if (isDownloading) "↓$pct%" else "↑$pct%",
                color = contentColor,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
    } else {
        Box(
            modifier = modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            when (status) {
                BackupStatus.BACKED_UP -> {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Backed Up",
                        tint = MaterialTheme.telefyColors.onSuccess,
                        modifier = Modifier.size(14.dp)
                    )
                }
                BackupStatus.PENDING -> {
                    Icon(
                        imageVector = Icons.Rounded.HourglassTop,
                        contentDescription = "Pending in Queue",
                        tint = MaterialTheme.telefyColors.onWarning,
                        modifier = Modifier.size(13.dp)
                    )
                }
                else -> {
                    Icon(
                        imageVector = Icons.Rounded.CloudUpload,
                        contentDescription = "Upload Available",
                        tint = contentColor,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalFoundationApi::class)
@Composable
private fun PhotoGridItem(
    item: MediaItem,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    backedUpSet: Set<String>,
    activeUploads: Map<String, Float>,
    activeDownloads: Map<String, Float>,
    pendingPathsSet: Set<String>,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope
) {
    val isBackedUp = backedUpSet.contains(item.path) || backedUpSet.contains(item.uriString)
    val uploadProgress = activeUploads[item.path] ?: activeUploads[item.uriString] ?: 0f
    val downloadProgress = activeDownloads[item.id] ?: activeDownloads[item.path] ?: activeDownloads[item.uriString] ?: 0f
    val isSyncing = activeUploads.containsKey(item.path) || activeUploads.containsKey(item.uriString)
    val isPending = pendingPathsSet.contains(item.path) || pendingPathsSet.contains(item.id)

    val liveStatus = when {
        isBackedUp -> BackupStatus.BACKED_UP
        isSyncing -> BackupStatus.SYNCING
        isPending -> BackupStatus.PENDING
        else -> BackupStatus.NOT_BACKED_UP
    }

    with(sharedTransitionScope) {
        Box(
            modifier = Modifier
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.extraSmall)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .then(
                    if (isSelected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall) else Modifier
                )
                .bounceClick()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick
                )
        ) {
            val itemCtx = LocalContext.current
            val isCloudOnly = remember(item.path) { item.path.isNotBlank() && !File(item.path).exists() }
            com.teledrive.app.ui.components.SmartMediaThumb(
                uriString = item.uriString,
                filePath = item.path,
                fallbackThumbPath = if (isCloudOnly) {
                    com.teledrive.app.storage.DeviceProfileManager.getOfflineThumbFile(itemCtx, item.path, item.name)?.absolutePath
                } else null,
                requestedSizePx = 320,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .sharedElement(
                        sharedContentState = rememberSharedContentState(key = "media-${item.id}"),
                        animatedVisibilityScope = animatedVisibilityScope
                    )
            )

            if (isCloudOnly && !isSelectionMode) {
                Surface(
                    color = MaterialTheme.telefyColors.cloud.copy(alpha = 0.85f),
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                ) {
                    Text(
                        text = "☁️",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }

            // Multi-Select Checkbox Tick (Top-Start)
            if (isSelectionMode) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .size(24.dp)
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                            CircleShape
                        )
                        .border(1.5.dp, if (isSelected) MaterialTheme.colorScheme.onPrimary else Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Visual Cloud Backup Indicator on each thumbnail (Top-End)
            CloudBackupBadge(
                status = liveStatus,
                progress = uploadProgress,
                downloadProgress = downloadProgress,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
            )
        }
    }
}

/**
 * Fullscreen Interactive Media Viewer — Google Photos & Telegram Media Viewer Style
 * Features:
 * - True edge-to-edge fullscreen image with smooth Pinch-to-Zoom & Pan gestures
 * - Single-tap to toggle Immersive UI controls (top bar & bottom dock)
 * - Double-tap to instantly zoom to 2.5x and reset
 * - Floating frosted bottom action dock: Share, Edit, TeleScan Tools, Info Sheet, Delete
 * - Swipe-Up / ModalBottomSheet for Cloud details & EXIF metadata
 */
@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FullscreenMediaViewer(
    items: List<MediaItem>,
    initialIndex: Int,
    onBack: () -> Unit,
    onStatusUpdated: (MediaItem) -> Unit,
    animatedVisibilityScope: AnimatedVisibilityScope,
    sharedTransitionScope: SharedTransitionScope,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))) {
        items.size
    }
    val filmstripListState = rememberLazyListState()

    val currentItem = items.getOrNull(pagerState.currentPage) ?: items.firstOrNull()
    if (currentItem == null) {
        onBack()
        return
    }

    var currentStatus by remember(currentItem.id, currentItem.backupStatus) {
        mutableStateOf(currentItem.backupStatus)
    }
    val exifDetails = remember(currentItem.path) { ExifExtractor.extractDetails(currentItem.path) }
    var isOfflineSaved by remember(currentItem.name) {
        mutableStateOf(OfflineCacheManager.isFileAvailableOffline(context, currentItem.name))
    }

    // Keep filmstrip centered on active image
    LaunchedEffect(pagerState.currentPage) {
        filmstripListState.animateScrollToItem(pagerState.currentPage)
    }

    // Gestures & Immersive mode
    var scale by remember(pagerState.currentPage) { mutableFloatStateOf(1f) }
    var offset by remember(pagerState.currentPage) { mutableStateOf(Offset.Zero) }
    var areControlsVisible by remember { mutableStateOf(true) }

    // Dialog & Sheet States
    var showExifSheet by remember { mutableStateOf(false) }
    var showPhotoEditor by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteAfterBackup by remember {
        mutableStateOf(DeviceStorageManager.isDeleteAfterBackupEnabled(context))
    }

    if (showPhotoEditor) {
        com.teledrive.app.ui.components.PhotoEditorDialog(
            filePath = currentItem.path,
            onDismiss = { showPhotoEditor = false },
            onSaved = { showPhotoEditor = false }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("রিসাইকেল বিনে পাঠাবেন?", fontWeight = FontWeight.Bold) },
            text = { Text("ছবিটি রিসাইকেল বিনে যাবে এবং ৩০ দিন থাকবে। আপনি চাইলে যেকোনো সময় ফিরিয়ে আনতে পারবেন।", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        val file = File(currentItem.path)
                        if (file.exists()) {
                            RecycleBinManager.moveToTrash(context, file)
                            Toast.makeText(context, "ছবি রিসাইকেল বিনে পাঠানো হয়েছে (৩০ দিন সংরক্ষিত থাকবে) 🗑️", Toast.LENGTH_SHORT).show()
                        } else {
                            DeviceStorageManager.deleteLocalFile(currentItem.path)
                            Toast.makeText(context, "ছবি মুছে ফেলা হয়েছে", Toast.LENGTH_SHORT).show()
                        }
                        onBack()
                    }
                ) {
                    Text("রিসাইকেল বিনে পাঠান", color = MaterialTheme.telefyColors.danger, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("বাতিল", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            shape = MaterialTheme.shapes.medium
        )
    }

    BackHandler { onBack() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Horizontal Pager with Full Gesture Support (Pinch, Zoom, Pan, Swipe)
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = scale <= 1.05f,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 1
        ) { pageIndex ->
            val pageItem = items[pageIndex]
            val isCurrentPage = pageIndex == pagerState.currentPage

            var pageBoxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
            val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
                val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                scale = newScale
                if (newScale > 1.02f) {
                    val maxX = (pageBoxSize.width * (newScale - 1f)) / 2f
                    val maxY = (pageBoxSize.height * (newScale - 1f)) / 2f
                    val nextX = offset.x + panChange.x
                    val nextY = offset.y + panChange.y
                    if (nextX > maxX + 90f && pageIndex > 0) {
                        scale = 1f
                        offset = Offset.Zero
                        coroutineScope.launch { pagerState.animateScrollToPage(pageIndex - 1) }
                    } else if (nextX < -maxX - 90f && pageIndex < items.lastIndex) {
                        scale = 1f
                        offset = Offset.Zero
                        coroutineScope.launch { pagerState.animateScrollToPage(pageIndex + 1) }
                    } else {
                        offset = Offset(nextX.coerceIn(-maxX, maxX), nextY.coerceIn(-maxY, maxY))
                    }
                } else {
                    offset = Offset.Zero
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { pageBoxSize = it }
                    .pointerInput(pageIndex) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (scale > 1.05f) {
                                    scale = 1f
                                    offset = Offset.Zero
                                } else {
                                    scale = 2.5f
                                }
                            },
                            onTap = {
                                areControlsVisible = !areControlsVisible
                            }
                        )
                    }
                    .transformable(state = transformableState, canPan = { scale > 1.05f }),
                contentAlignment = Alignment.Center
            ) {
                if (pageItem.isVideo && isCurrentPage) {
                    com.teledrive.app.ui.components.InAppVideoPlayerBox(
                        pathOrUri = pageItem.uriString.ifBlank { pageItem.path },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    with(sharedTransitionScope) {
                        com.teledrive.app.ui.components.SmartMediaThumb(
                            uriString = pageItem.uriString,
                            filePath = pageItem.path,
                            fallbackThumbPath = com.teledrive.app.storage.DeviceProfileManager
                                .getOfflineThumbFile(LocalContext.current, pageItem.path, pageItem.name)?.absolutePath,
                            contentDescription = pageItem.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer(
                                    scaleX = if (isCurrentPage) scale else 1f,
                                    scaleY = if (isCurrentPage) scale else 1f,
                                    translationX = if (isCurrentPage) offset.x else 0f,
                                    translationY = if (isCurrentPage) offset.y else 0f
                                )
                                .sharedElement(
                                    sharedContentState = rememberSharedContentState(key = "media-${pageItem.id}"),
                                    animatedVisibilityScope = animatedVisibilityScope
                                )
                        )
                    }
                }
            }
        }

        // 2. Top Scrim & Header Bar (AnimatedVisibility)
        AnimatedVisibility(
            visible = areControlsVisible,
            enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { -it }),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.85f),
                                Color.Black.copy(alpha = 0.45f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Back button & Title with photo count
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.2f))
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = currentItem.dateHeader.ifBlank { currentItem.albumName },
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${pagerState.currentPage + 1}/${items.size}",
                                    color = MaterialTheme.telefyColors.cloud,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = currentItem.albumName.ifBlank { "TeleDrive Gallery" },
                                color = Color.White.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    // Telegram Cloud Status Pill with 1-tap backup
                    when (currentStatus) {
                        BackupStatus.BACKED_UP -> {
                            Row(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.large)
                                    .background(MaterialTheme.telefyColors.success.copy(alpha = 0.25f))
                                    .clickable { showExifSheet = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.telefyColors.success, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Backed Up", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                        BackupStatus.SYNCING -> {
                            Row(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.large)
                                    .background(MaterialTheme.telefyColors.cloud.copy(alpha = 0.25f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.telefyColors.cloud, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Uploading...", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                            }
                        }
                        BackupStatus.PENDING -> {
                            Row(
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.large)
                                    .background(MaterialTheme.telefyColors.warning.copy(alpha = 0.25f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.HourglassTop, contentDescription = null, tint = MaterialTheme.telefyColors.warning, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("In Queue", color = MaterialTheme.telefyColors.warning, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                            }
                        }
                        BackupStatus.NOT_BACKED_UP -> {
                            Button(
                                onClick = {
                                    currentStatus = BackupStatus.SYNCING
                                    val f = File(currentItem.path)
                                    val fileItem = FileItem(
                                        id = currentItem.id,
                                        name = currentItem.name,
                                        path = currentItem.path,
                                        sizeBytes = if (currentItem.sizeBytes > 0L) currentItem.sizeBytes else if (f.exists()) f.length() else 1024L,
                                        lastModified = currentItem.dateTakenMs,
                                        isDirectory = false,
                                        type = if (currentItem.isVideo) FileType.VIDEO else FileType.IMAGE
                                    )
                                    val targetFolder = when {
                                        currentItem.albumName.contains("Screenshot", ignoreCase = true) -> "Screenshots"
                                        currentItem.isVideo -> "Videos"
                                        currentItem.albumName.isNotBlank() -> currentItem.albumName
                                        else -> "Camera"
                                    }
                                    TransferManager.startUpload(context, fileItem, targetFolderName = targetFolder, onCompleted = { success: Boolean ->
                                        currentStatus = if (success) {
                                            DeviceStorageManager.markFileBackedUp(context, currentItem.uriString)
                                            if (deleteAfterBackup) {
                                                DeviceStorageManager.deleteLocalFile(currentItem.path)
                                            }
                                            BackupStatus.BACKED_UP
                                        } else {
                                            BackupStatus.NOT_BACKED_UP
                                        }
                                        onStatusUpdated(currentItem.copy(backupStatus = currentStatus))
                                    })
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                shape = MaterialTheme.shapes.large,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Backup ☁️", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // 3. Bottom Scrim with Filmstrip & Floating Action Dock (AnimatedVisibility)
        AnimatedVisibility(
            visible = areControlsVisible,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.5f),
                                Color.Black.copy(alpha = 0.95f)
                            )
                        )
                    )
                    .navigationBarsPadding()
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Filmstrip Carousel (Google Photos / iOS Photos Style)
                if (items.size > 1) {
                    LazyRow(
                        state = filmstripListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp)
                    ) {
                        itemsIndexed(items) { thumbIdx, thumbItem ->
                            val isSelectedThumb = thumbIdx == pagerState.currentPage
                            Box(
                                modifier = Modifier
                                    .size(width = 44.dp, height = 44.dp)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .border(
                                        width = if (isSelectedThumb) 2.dp else 0.5.dp,
                                        color = if (isSelectedThumb) MaterialTheme.colorScheme.primary else MaterialTheme.telefyColors.glassBorder,
                                        shape = MaterialTheme.shapes.extraSmall
                                    )
                                    .clickable {
                                        coroutineScope.launch {
                                            pagerState.animateScrollToPage(thumbIdx)
                                        }
                                    }
                            ) {
                                com.teledrive.app.ui.components.SmartMediaThumb(
                                    uriString = thumbItem.uriString,
                                    filePath = thumbItem.path,
                                    requestedSizePx = 88,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                // Sleek Floating Action Dock
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 8.dp,
                    border = BorderStroke(0.5.dp, MaterialTheme.telefyColors.glassBorder),
                    modifier = Modifier
                        .padding(horizontal = 20.dp)
                        .fillMaxWidth()
                        .height(56.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Share
                        IconButton(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = if (currentItem.isVideo) "video/*" else "image/*"
                                    val uri = try { Uri.parse(currentItem.uriString) } catch (e: Exception) { Uri.fromFile(File(currentItem.path)) }
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Photo"))
                            }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                Text("Share", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        // 2. Edit & Markup
                        IconButton(onClick = { showPhotoEditor = true }) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                Text("Edit", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        // 3. Pin Offline Vault
                        IconButton(
                            onClick = {
                                val f = File(currentItem.path)
                                if (isOfflineSaved) {
                                    OfflineCacheManager.removeOfflineFile(context, currentItem.name)
                                    isOfflineSaved = false
                                    Toast.makeText(context, "Removed from Offline Vault", Toast.LENGTH_SHORT).show()
                                } else if (f.exists()) {
                                    OfflineCacheManager.saveFileForOffline(context, f)
                                    isOfflineSaved = true
                                    Toast.makeText(context, "Saved to Offline Vault 📌", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    contentDescription = "Pin Offline",
                                    tint = if (isOfflineSaved) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text("Pin", color = if (isOfflineSaved) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        // 4. Details / Info Sheet
                        IconButton(onClick = { showExifSheet = true }) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.Info, contentDescription = "Info", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                                Text("Info", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        // 5. Delete
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.telefyColors.danger, modifier = Modifier.size(20.dp))
                                Text("Delete", color = MaterialTheme.telefyColors.danger, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // 4. Google Photos Style Swipe-Up Info Bottom Sheet
        if (showExifSheet) {
            ModalBottomSheet(
                onDismissRequest = { showExifSheet = false },
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.onSurfaceVariant) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding()
                ) {
                    Text(
                        text = "Photo & Cloud Details",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // Cloud Vault Info Card
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = MaterialTheme.telefyColors.cloud, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Telegram Cloud Backup", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Vault Folder: #${currentItem.albumName.ifBlank { "Photos" }}",
                                color = MaterialTheme.telefyColors.cloud,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (currentStatus == BackupStatus.BACKED_UP) "✓ Backed up to Unlimited Cloud Storage" else "Not yet uploaded",
                                color = if (currentStatus == BackupStatus.BACKED_UP) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Metadata details
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("File Name:", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        Text(currentItem.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Resolution:", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        Text(exifDetails.resolution.ifBlank { "Original Quality" }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Date Taken:", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        Text(exifDetails.dateTaken.ifBlank { currentItem.dateHeader }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Camera Device:", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        Text(exifDetails.cameraModel.ifBlank { "Mobile Device" }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Auto-delete local toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deleteAfterBackup = !deleteAfterBackup },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = deleteAfterBackup,
                            onCheckedChange = { deleteAfterBackup = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Delete local file after Telegram backup (Free space)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}
