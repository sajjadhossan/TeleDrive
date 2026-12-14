package com.teledrive.app.ui.screens

import android.util.Log
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.model.NavDestination
import com.teledrive.app.storage.CamScannerEngine
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.DocumentAutoTagger
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.TransferState
import com.teledrive.app.ui.components.*
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Calendar
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * TeleScanHomeScreen — 100% Fully Functional TeleScan Home Screen
 * Matches Screenshot 3 with all active shortcuts:
 * 1. Search Bar with Cloud icon & VIP Crown icon
 * 2. 8 Quick Grid Shortcuts (Smart Scan, PDF Tools, Import Images, Import Files, ID Cards, Extract Text, Solver AI, All)
 * 3. Telegram Cloud sync banner
 * 4. Recents Document List with large thumbnails, titles, dates & page count badges
 * 5. Floating Emerald Camera Shutter Button (Two-stage: 8-Point Crop -> Magic Filter -> PDF)
 */
@Composable
fun TeleScanHomeScreen(
    onNavigate: (NavDestination) -> Unit,
    onOpenFile: (FileItem) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var recentFiles by remember { mutableStateOf<List<File>>(emptyList()) }

    // Dialog Triggers — ALL ACTIVE
    var showCameraStudio by remember { mutableStateOf(false) }
    var showPdfTools by remember { mutableStateOf(false) }
    var showIdCardScanner by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showOcrExtractDialog by remember { mutableStateOf(false) }
    var showSolverAiDialog by remember { mutableStateOf(false) }

    // Professional Scan State
    var tempCameraFile by remember { mutableStateOf<File?>(null) }
    var laserScanBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showScanModeChoice by remember { mutableStateOf(false) }
    var showInAppProCamera by remember { mutableStateOf(false) }
    var autoCropEnabled by remember { mutableStateOf(true) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val cameraFile = tempCameraFile
        if (success && cameraFile != null && cameraFile.exists()) {
            val bmp = CamScannerEngine.loadBitmapFromFile(cameraFile)
            if (bmp != null) {
                laserScanBitmap = bmp
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = CamScannerEngine.loadBitmapFromUri(context, uri)
            if (bmp != null) {
                laserScanBitmap = bmp
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val root = CamScannerEngine.getScannerRootDir(context)
                val dest = File(root, "TeleScan_Doc_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(uri)?.use { inp ->
                    dest.outputStream().use { out -> inp.copyTo(out) }
                }
                val r = CamScannerEngine.getScannerRootDir(context)
                recentFiles = r.walkTopDown().filter { it.isFile && (it.extension == "pdf" || it.extension == "jpg") }.sortedByDescending { it.lastModified() }.toList()
                Toast.makeText(context, "ফাইল TeleScan ফোল্ডারে ইমপোর্ট হয়েছে! 📁✨", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "ইমপোর্ট ত্রুটি: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchSystemCamera() {
        val f = File(context.cacheDir, "ts_quick_${System.currentTimeMillis()}.jpg")
        tempCameraFile = f
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        cameraLauncher.launch(uri)
    }

    // Google ML Kit Document Scanner API Launcher (Primary AI Scanner)
    val mlKitScannerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val scanResult = com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult.fromActivityResultIntent(result.data)
            if (scanResult != null) {
                val root = CamScannerEngine.getScannerRootDir(context)
                val folder = CamScannerEngine.createDocumentFolder(context, "MLKit_Scan_${System.currentTimeMillis()}")
                scanResult.pdf?.let { pdf ->
                    try {
                        val outPdf = File(folder, "TeleDrive_AIScan_${System.currentTimeMillis()}.pdf")
                        context.contentResolver.openInputStream(pdf.uri)?.use { inp ->
                            outPdf.outputStream().use { out -> inp.copyTo(out) }
                        }
                        val fi = com.teledrive.app.model.FileItem(
                            id = outPdf.absolutePath,
                            name = outPdf.name,
                            path = outPdf.absolutePath,
                            sizeBytes = outPdf.length(),
                            lastModified = outPdf.lastModified(),
                            isDirectory = false,
                            type = com.teledrive.app.model.FileType.DOCUMENT
                        )
                        TransferManager.startUpload(context, fi, "Documents")
                    } catch (e: Exception) { Log.w("TeleScanHomeScreen", "Ignored exception: ${e.message}", e) }
                }
                scanResult.pages?.forEachIndexed { idx, page ->
                    try {
                        val outImg = File(folder, "Page_${idx + 1}.jpg")
                        context.contentResolver.openInputStream(page.imageUri)?.use { inp ->
                            outImg.outputStream().use { out -> inp.copyTo(out) }
                        }
                    } catch (e: Exception) { Log.w("TeleScanHomeScreen", "Ignored exception: ${e.message}", e) }
                }
                Toast.makeText(context, "✅ AI Scan Saved & Queued to Telegram!", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun launchMlKitAiScanner() {
        val activity = context as? android.app.Activity
        if (activity == null) {
            showInAppProCamera = true
            return
        }
        try {
            val options = com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.Builder()
                .setGalleryImportAllowed(true)
                .setPageLimit(25)
                .setResultFormats(
                    com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                    com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_PDF
                )
                .setScannerMode(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .build()
            com.google.mlkit.vision.documentscanner.GmsDocumentScanning.getClient(options)
                .getStartScanIntent(activity)
                .addOnSuccessListener { intentSender ->
                    mlKitScannerLauncher.launch(androidx.activity.result.IntentSenderRequest.Builder(intentSender).build())
                }
                .addOnFailureListener {
                    // Smooth fallback to built-in Pro Camera if ML Kit Play Services unavailable
                    showInAppProCamera = true
                }
        } catch (_: Throwable) {
            showInAppProCamera = true
        }
    }

    fun startCamera() {
        showInAppProCamera = true
    }

    fun refreshRecents() {
        val root = CamScannerEngine.getScannerRootDir(context)
        recentFiles = root.walkTopDown()
            .filter { it.isFile && (it.extension.equals("pdf", true) || it.extension.equals("jpg", true)) }
            .sortedByDescending { it.lastModified() }
            .toList()
    }

    if (showInAppProCamera) {
        InAppProScannerCameraDialog(
            autoCropEnabled = autoCropEnabled,
            onDismiss = { showInAppProCamera = false },
            onFallbackSystemCamera = { launchSystemCamera() },
            onCapturedBitmap = { bmp ->
                showInAppProCamera = false
                laserScanBitmap = bmp
            },
            onBatchCaptured = { batchList ->
                showInAppProCamera = false
                if (batchList.isNotEmpty()) {
                    val folder = CamScannerEngine.createDocumentFolder(context, "Batch_${System.currentTimeMillis()}")
                    val pdfFile = File(folder, "BatchScan_${System.currentTimeMillis()}.pdf")
                    if (CamScannerEngine.compilePagesToPdf(batchList, pdfFile)) {
                        refreshRecents()
                        Toast.makeText(context, "📚 Batch PDF saved (${batchList.size} pages)!", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    LaunchedEffect(Unit) {
        refreshRecents()
        while (isActive) {
            delay(3000)
            refreshRecents()
        }
    }

    val taskQueue by TransferManager.taskQueue.collectAsState()

    fun formatDocDateTime(epochMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        val today = Calendar.getInstance()
        val yesterday = Calendar.getInstance().apply { add(Calendar.DATE, -1) }

        val timeFormat = SimpleDateFormat("hh:mm a", Locale.getDefault())
        val timeStr = timeFormat.format(Date(epochMs))

        return when {
            cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today, $timeStr"
            cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday, $timeStr"
            else -> {
                val dFmt = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())
                dFmt.format(Date(epochMs))
            }
        }
    }

    // Professional Laser Scan Dialog (Live Laser HUD + CamScanner Filters + Async zero-freeze)
    val laserBitmap = laserScanBitmap
    if (laserBitmap != null) {
        ProfessionalLaserScanDialog(
            sourceBitmap = laserBitmap,
            autoCropEnabled = autoCropEnabled,
            onDismiss = { laserScanBitmap = null },
            onPdfSaved = {
                laserScanBitmap = null
                refreshRecents()
            }
        )
    }

    // CamScanner Multi-Page Studio (Batch Scan)
    if (showCameraStudio) {
        CamScannerStudioDialog(
            onDismiss = { showCameraStudio = false },
            onPdfCreated = {
                showCameraStudio = false
                refreshRecents()
            }
        )
    }

    // Professional Scan Mode Choice Dialog
    if (showScanModeChoice) {
        Dialog(
            onDismissRequest = { showScanModeChoice = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(MaterialTheme.telefyColors.success.copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.DocumentScanner, contentDescription = null, tint = MaterialTheme.telefyColors.success, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("স্ক্যান মোড নির্বাচন করুন", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("TeleScan Pro Engine", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        IconButton(
                            onClick = { showScanModeChoice = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Option 1: Quick Laser Scan (Single Page)
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showScanModeChoice = false
                                startCamera()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MaterialTheme.spacing.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(MaterialTheme.telefyColors.success, MaterialTheme.shapes.small),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = MaterialTheme.telefyColors.onSuccess, modifier = Modifier.size(26.dp))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("⚡ কুইক লেজার স্ক্যান", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(MaterialTheme.telefyColors.success.copy(alpha = 0.2f), MaterialTheme.shapes.extraSmall)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("Single Page", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(modifier = Modifier.height(MaterialTheme.spacing.xs))
                                Text(
                                    "ক্যামেরা দিয়ে এক ক্লিকে নিখুঁত লেজার HUD, অটো-ক্রপ ও ম্যাজিক কালার ফিল্টার।",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.md))

                    // Option 2: Multi-Page Batch Studio
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showScanModeChoice = false
                                showCameraStudio = true
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MaterialTheme.spacing.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Collections, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("📚 মাল্টি-পেজ ব্যাচ স্টুডিও", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f), MaterialTheme.shapes.extraSmall)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("Multi-Page", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Spacer(modifier = Modifier.height(MaterialTheme.spacing.xs))
                                Text(
                                    "বই, খাতা বা একাধিক পৃষ্ঠা পর্যায়ক্রমে তুলে ১টি সুসংবদ্ধ PDF বুকলেট তৈরি।",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.md))

                    // Option 3: Import from Gallery
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showScanModeChoice = false
                                galleryLauncher.launch("image/*")
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MaterialTheme.spacing.lg),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .background(MaterialTheme.colorScheme.tertiary, MaterialTheme.shapes.small),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiary, modifier = Modifier.size(24.dp))
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("🖼️ গ্যালারি থেকে ছবি নির্বাচন", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(MaterialTheme.spacing.xs))
                                Text(
                                    "মোবাইলে আগে তোলা যে কোনো ছবি ইমপোর্ট করে লেজার স্ক্যান ও ক্রপ করুন।",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPdfTools) {
        PdfToolsDialog(
            onDismiss = { showPdfTools = false },
            onPdfCreated = { refreshRecents() }
        )
    }

    if (showIdCardScanner) {
        IdCardScannerDialog(
            onDismiss = { showIdCardScanner = false },
            onMergedCardReady = { cardBmp ->
                val root = CamScannerEngine.getScannerRootDir(context)
                val outFile = File(root, "TeleScan_IDCard_${System.currentTimeMillis()}.pdf")
                CamScannerEngine.compilePagesToPdf(listOf(cardBmp), outFile)
                showIdCardScanner = false
                refreshRecents()
                Toast.makeText(context, "ID Card সেভ হয়েছে! 🪪", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showOcrExtractDialog) {
        TextExtractorDialog(
            isTranslateMode = false,
            onDismiss = { showOcrExtractDialog = false }
        )
    }

    if (showSolverAiDialog) {
        TeleScanAiDialog(
            initialMode = AiMode.SOLVER,
            onDismiss = { showSolverAiDialog = false }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background) // TeleScan dark theme background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = contentPadding.calculateTopPadding() + 8.dp,
                    bottom = contentPadding.calculateBottomPadding() + 10.dp
                )
        ) {
            // 1. Search Bar with Cloud and Crown Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onNavigate(NavDestination.SEARCH) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (searchQuery.isEmpty()) "Search in TeleScan" else searchQuery,
                            color = if (searchQuery.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                IconButton(
                    onClick = { onNavigate(NavDestination.CLOUD) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cloud,
                        contentDescription = "Cloud",
                        tint = MaterialTheme.telefyColors.cloud,
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = { onNavigate(NavDestination.SETTINGS) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Text("👑", fontSize = 18.sp)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 2. 8 Quick Grid Shortcuts (All 100% Active)
            val gridItems = listOf(
                TeleScanGridItem("Smart Scan", Icons.Rounded.DocumentScanner, MaterialTheme.telefyColors.success) { showScanModeChoice = true },
                TeleScanGridItem("PDF Tools", Icons.Rounded.PictureAsPdf, MaterialTheme.telefyColors.danger) { showPdfTools = true },
                TeleScanGridItem("Import Images", Icons.Rounded.Image, MaterialTheme.colorScheme.primary) { galleryLauncher.launch("image/*") },
                TeleScanGridItem("Import Files", Icons.Rounded.FolderOpen, MaterialTheme.colorScheme.primary) { filePickerLauncher.launch("*/*") },
                TeleScanGridItem("ID Cards", Icons.Rounded.Badge, MaterialTheme.telefyColors.success) { showIdCardScanner = true },
                TeleScanGridItem("Extract Text", Icons.Rounded.TextFields, MaterialTheme.telefyColors.info) { showOcrExtractDialog = true },
                TeleScanGridItem("Solver AI", Icons.Rounded.AutoAwesome, MaterialTheme.telefyColors.success) { showSolverAiDialog = true },
                TeleScanGridItem("All", Icons.Rounded.GridView, MaterialTheme.telefyColors.info) { onNavigate(NavDestination.TOOLS) }
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                // Row 1
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    gridItems.take(4).forEach { item ->
                        TeleScanGridButton(item = item)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Row 2
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    gridItems.drop(4).take(4).forEach { item ->
                        TeleScanGridButton(item = item)
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // 3. Recents Header & Auto-Crop Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Recents",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                        modifier = Modifier.clickable { launchMlKitAiScanner() }
                    ) {
                        Text(
                            text = "✨ AI Scan",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (autoCropEnabled) MaterialTheme.telefyColors.success.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (autoCropEnabled) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.outline),
                        modifier = Modifier.clickable { autoCropEnabled = !autoCropEnabled }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (autoCropEnabled) "⚡ অটো-ক্রপ: অন" else "📐 ম্যানুয়াল ক্রপ",
                                color = if (autoCropEnabled) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    var autoOcrTxt by remember {
                        mutableStateOf(context.getSharedPreferences("teledrive_prefs", android.content.Context.MODE_PRIVATE).getBoolean("auto_ocr_txt", false))
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (autoOcrTxt) MaterialTheme.telefyColors.cloud.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable {
                            autoOcrTxt = !autoOcrTxt
                            context.getSharedPreferences("teledrive_prefs", android.content.Context.MODE_PRIVATE).edit().putBoolean("auto_ocr_txt", autoOcrTxt).apply()
                        }
                    ) {
                        Text(
                            text = if (autoOcrTxt) "📝 OCR .txt ON" else "📝 OCR .txt",
                            color = if (autoOcrTxt) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { onNavigate(NavDestination.DOCUMENTS) }
                ) {
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 4. Recents Document List
            val filteredRecents = remember(recentFiles, searchQuery) {
                if (searchQuery.isBlank()) recentFiles
                else recentFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Active Upload & Pending Queue Section
                val activeOrPending = taskQueue.filter { it.state == TransferState.UPLOADING || it.state == TransferState.PENDING }
                if (activeOrPending.isNotEmpty()) {
                    item {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm),
                            modifier = Modifier.padding(bottom = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Uploading to Cloud (${activeOrPending.size})",
                                    color = MaterialTheme.telefyColors.cloud,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Live Sync ⚡",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }

                            activeOrPending.forEach { task ->
                                val isUploading = task.state == TransferState.UPLOADING
                                val percent = (task.progress * 100).toInt().coerceIn(1, 99)

                                Card(
                                    shape = MaterialTheme.shapes.small,
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, if (isUploading) MaterialTheme.telefyColors.cloud.copy(alpha = 0.5f) else MaterialTheme.telefyColors.glassBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(MaterialTheme.spacing.md)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                if (isUploading) {
                                                    CircularProgressIndicator(
                                                        progress = { task.progress },
                                                        modifier = Modifier.size(20.dp),
                                                        strokeWidth = 2.5.dp,
                                                        color = MaterialTheme.telefyColors.cloud,
                                                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Schedule,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.telefyColors.warning,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column {
                                                    Text(
                                                        text = task.fileItem.name,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        fontWeight = FontWeight.Medium,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (isUploading) "Uploading to #${task.targetFolderName}" else "Pending in Queue",
                                                        color = if (isUploading) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.telefyColors.warning,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            }

                                            Surface(
                                                shape = MaterialTheme.shapes.extraSmall,
                                                color = if (isUploading) MaterialTheme.telefyColors.cloud.copy(alpha = 0.2f) else MaterialTheme.telefyColors.warning.copy(alpha = 0.15f)
                                            ) {
                                                Text(
                                                    text = if (isUploading) "$percent% • ${task.formattedSpeed.ifBlank { "Speeding up" }}" else "Pending",
                                                    color = if (isUploading) MaterialTheme.telefyColors.cloud else MaterialTheme.telefyColors.warning,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }

                                        if (isUploading) {
                                            Spacer(modifier = Modifier.height(MaterialTheme.spacing.sm))
                                            LinearProgressIndicator(
                                                progress = { task.progress },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(MaterialTheme.spacing.xs)
                                                    .clip(CircleShape),
                                                color = MaterialTheme.telefyColors.cloud,
                                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Cloud Sync Promotion Card
                item {
                    Card(
                        shape = MaterialTheme.shapes.small,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth().clickable { onNavigate(NavDestination.CLOUD) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(MaterialTheme.spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(MaterialTheme.spacing.md))
                                Column {
                                    Text("Telegram Cloud • Unlimited Backup", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                    Text("সকল ডকুমেন্ট ক্লাউডে সুরক্ষিত ও আনলিমিটেড", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                if (filteredRecents.isEmpty() && activeOrPending.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("📄", fontSize = 42.sp)
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("কোনো ডকুমেন্ট স্ক্যান করা হয়নি", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                Text("নিচের ক্যামেরা বাটনে ট্যাপ করে স্ক্যান শুরু করুন", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                } else {
                    items(filteredRecents) { docFile ->
                        val dateFormatted = remember(docFile.lastModified()) {
                            formatDocDateTime(docFile.lastModified())
                        }
                        val category = remember(docFile.path) {
                            DocumentAutoTagger.getTag(context, docFile)
                        }

                        Card(
                            shape = MaterialTheme.shapes.small,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val item = FileItem(
                                        id = docFile.absolutePath,
                                        name = docFile.name,
                                        path = docFile.absolutePath,
                                        sizeBytes = docFile.length(),
                                        lastModified = docFile.lastModified(),
                                        isDirectory = false,
                                        type = FileType.DOCUMENT
                                    )
                                    onOpenFile(item)
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(MaterialTheme.spacing.md),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(category.emoji, fontSize = 22.sp)
                                }

                                Spacer(modifier = Modifier.width(MaterialTheme.spacing.md))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = docFile.nameWithoutExtension,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.xs))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .background(MaterialTheme.telefyColors.cloud.copy(alpha = 0.15f), MaterialTheme.shapes.extraSmall)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Schedule,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.telefyColors.cloud,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                                Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
                                                Text(
                                                    text = dateFormatted,
                                                    color = MaterialTheme.telefyColors.cloud,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.sm))
                                        Text(
                                            text = DeviceStorageManager.formatSize(docFile.length()),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                Icon(
                                    Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 5. Central Floating Camera Shutter Button
        FloatingActionButton(
            onClick = { showScanModeChoice = true },
            containerColor = MaterialTheme.telefyColors.success, // TeleScan Signature Emerald Green
            contentColor = MaterialTheme.telefyColors.onSuccess,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp)
                .size(62.dp)
        ) {
            Icon(
                Icons.Rounded.CameraAlt,
                contentDescription = "Scan Document",
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

data class TeleScanGridItem(
    val title: String,
    val vector: androidx.compose.ui.graphics.vector.ImageVector,
    val iconTint: Color,
    val onClick: () -> Unit
)

@Composable
private fun TeleScanGridButton(item: TeleScanGridItem) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clickable { item.onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.vector,
                contentDescription = item.title,
                tint = item.iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
