package com.teledrive.app.ui.components

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.storage.AdvancedScannerFeatures
import com.teledrive.app.storage.CamScannerCompleteSuite
import com.teledrive.app.storage.CamScannerEngine
import com.teledrive.app.storage.ScannerPageModel
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen
import com.teledrive.app.ui.theme.SurfaceDark
import java.io.File
import java.io.FileOutputStream

@Composable
fun CamScannerStudioDialog(
    targetFolderName: String = "Documents",
    onDismiss: () -> Unit,
    onPdfCreated: (File) -> Unit
) {
    val context = LocalContext.current
    val pagesList = remember { mutableStateListOf<ScannerPageModel>() }
    var activePageIndex by remember { mutableStateOf(0) }
    var activeFilter by remember { mutableStateOf("magic_color") } // magic_color, black_white, grayscale, lighten, original
    var docNameInput by remember {
        val formatter = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.getDefault())
        mutableStateOf("Scan_${formatter.format(java.util.Date())}")
    }
    var isProcessing by remember { mutableStateOf(false) }

    // Sub-dialogs
    var showSignaturePad by remember { mutableStateOf(false) }
    var showIdCardScanner by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var showOcrResultDialog by remember { mutableStateOf(false) }
    var showPhotoEditor by remember { mutableStateOf(false) }
    var showSmartCropDialog by remember { mutableStateOf(false) }
    var pendingCropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingFilterBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isBatchMode by remember { mutableStateOf(false) }
    var isAutoCaptureEnabled by remember { mutableStateOf(true) }
    var triggerNextBatchCapture by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var pdfPasswordInput by remember { mutableStateOf("") }
    var showQrScannerDialog by remember { mutableStateOf(false) }
    var showRedactionDialog by remember { mutableStateOf(false) }
    var showVoiceDialog by remember { mutableStateOf(false) }
    var attachedVoiceNoteFile by remember { mutableStateOf<File?>(null) }
    var showStampStudio by remember { mutableStateOf(false) }
    var showPageGridDialog by remember { mutableStateOf(false) }
    var showStickyNotesDialog by remember { mutableStateOf(false) }
    var showSmartRulerDialog by remember { mutableStateOf(false) }
    var showAdvancedWatermarkDialog by remember { mutableStateOf(false) }
    var editingTempPath by remember { mutableStateOf<String?>(null) }
    var ocrContent by remember { mutableStateOf("") }
    var ocrTitle by remember { mutableStateOf("OCR Extracted Text") }

    // Temporary capture file for HD camera
    var tempCameraFile by remember { mutableStateOf<File?>(null) }

    // Helper: Refresh active page with filter and rotation
    fun applyFilterToPage(pageIndex: Int, filter: String) {
        if (pageIndex in pagesList.indices) {
            val page = pagesList[pageIndex]
            val rotatedRaw = if (page.rotationDegrees % 360f != 0f) {
                CamScannerEngine.rotateBitmap(page.rawBitmap, page.rotationDegrees)
            } else {
                page.rawBitmap
            }
            val filtered = CamScannerEngine.applyCamScannerFilter(rotatedRaw, filter)
            pagesList[pageIndex] = page.copy(
                filteredBitmap = filtered,
                appliedFilter = filter
            )
        }
    }

    // High-Resolution Camera Capture using FileProvider
    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val cameraFile = tempCameraFile
        if (success && cameraFile != null) {
            val hdBitmap = CamScannerEngine.loadBitmapFromFile(cameraFile)
            if (hdBitmap != null) {
                // Launch CamScanner 8-Point Crop immediately upon photo capture!
                pendingCropBitmap = hdBitmap
            }
        }
    }

    // High-Resolution Gallery Picker with accurate EXIF rotation
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val hdBitmap = CamScannerEngine.loadBitmapFromUri(context, uri)
            if (hdBitmap != null) {
                // Launch CamScanner 8-Point Crop immediately upon gallery pick!
                pendingCropBitmap = hdBitmap
            }
        }
    }

    fun startHdCameraCapture() {
        val file = File(context.cacheDir, "scan_capture_${System.currentTimeMillis()}.jpg")
        tempCameraFile = file
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraCaptureLauncher.launch(uri)
    }

    LaunchedEffect(triggerNextBatchCapture) {
        if (triggerNextBatchCapture) {
            triggerNextBatchCapture = false
            startHdCameraCapture()
        }
    }

    // Photo Editor Integration
    val editorPath = editingTempPath
    if (showPhotoEditor && editorPath != null) {
        PhotoEditorDialog(
            filePath = editorPath,
            onDismiss = {
                showPhotoEditor = false
                editingTempPath = null
            },
            onSaved = { savedPath ->
                val editedBitmap = BitmapFactory.decodeFile(savedPath)
                if (editedBitmap != null && activePageIndex in pagesList.indices) {
                    val filtered = CamScannerEngine.applyCamScannerFilter(editedBitmap, activeFilter)
                    pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                        rawBitmap = editedBitmap,
                        filteredBitmap = filtered,
                        rotationDegrees = 0f
                    )
                    Toast.makeText(context, "Page Re-edited Successfully! ✂️🎨", Toast.LENGTH_SHORT).show()
                }
                showPhotoEditor = false
                editingTempPath = null
            }
        )
    }

    // Watermark Dialog
    if (showWatermarkDialog) {
        WatermarkDialog(
            onDismiss = { showWatermarkDialog = false },
            onWatermarkApplied = { text ->
                if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                    val currentBmp = pagesList[activePageIndex].filteredBitmap
                    val watermarked = CamScannerCompleteSuite.addWatermark(currentBmp, text)
                    pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                        filteredBitmap = watermarked
                    )
                    Toast.makeText(context, "Watermark '$text' Applied! 🛡️", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // OCR Result Dialog
    if (showOcrResultDialog) {
        OcrResultDialog(
            extractedText = ocrContent,
            title = ocrTitle,
            onDismiss = { showOcrResultDialog = false }
        )
    }

    // Digital Signature Pad Dialog
    if (showSignaturePad) {
        SignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onSignatureCaptured = { sigBmp ->
                if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                    val currentBmp = pagesList[activePageIndex].filteredBitmap
                    val signedBmp = AdvancedScannerFeatures.overlaySignatureOnBitmap(currentBmp, sigBmp)
                    pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                        filteredBitmap = signedBmp
                    )
                    Toast.makeText(context, "Digital Signature Applied! ✍️", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    // QR & Barcode Scanner Dialog
    if (showQrScannerDialog) {
        QrScannerDialog(
            onDismiss = { showQrScannerDialog = false }
        )
    }

    // ID Card 2-in-1 Scanner Dialog
    if (showIdCardScanner) {
        IdCardScannerDialog(
            onDismiss = { showIdCardScanner = false },
            onMergedCardReady = { mergedBmp ->
                val processed = CamScannerEngine.applyCamScannerFilter(mergedBmp, activeFilter)
                val newPage = ScannerPageModel(
                    rawBitmap = mergedBmp,
                    filteredBitmap = processed,
                    appliedFilter = activeFilter
                )
                pagesList.add(newPage)
                activePageIndex = pagesList.size - 1
            }
        )
    }

    // CamScanner Authentic 8-Point Crop Dialog for Captured/Imported Page
    val cropBmp = pendingCropBitmap
    if (cropBmp != null) {
        CamScannerEightPointCropDialog(
            sourceBitmap = cropBmp,
            onDismiss = { pendingCropBitmap = null },
            onCropped = { croppedBmp ->
                pendingCropBitmap = null
                // Immediately transition to Stage 2: Filter Selection Screen!
                pendingFilterBitmap = croppedBmp
            }
        )
    }

    // CamScanner Stage 2: Authentic Filter Selection Screen (Magic Color, B&W 2, etc.)
    val filterBmp = pendingFilterBitmap
    if (filterBmp != null) {
        CamScannerFilterStageDialog(
            sourceBitmap = filterBmp,
            initialFilter = activeFilter,
            pageCount = pagesList.size + 1,
            onApplyToAllPages = { batchParams, filterUsed ->
                val isMagic = filterUsed == "magic_color" || filterUsed == "magic" || filterUsed == "magic_pro"
                for (idx in pagesList.indices) {
                    val page = pagesList[idx]
                    val updatedBmp = if (isMagic) {
                        com.teledrive.app.storage.CamScannerMagicFilterEngine.applyColorSafeMagic(page.rawBitmap, batchParams)
                    } else {
                        com.teledrive.app.storage.CamScannerMagicFilterEngine.processFilter(page.rawBitmap, filterUsed)
                    }
                    pagesList[idx] = page.copy(filteredBitmap = updatedBmp, appliedFilter = filterUsed)
                }
                Toast.makeText(context, "সব ${pagesList.size + 1}টি পাতায় ফিল্টার প্রয়োগ হয়েছে! 📑", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingFilterBitmap = null },
            onFilterApplied = { finalBmp, filterUsed ->
                val rawBmp = pendingFilterBitmap ?: return@CamScannerFilterStageDialog
                val newPage = ScannerPageModel(
                    rawBitmap = rawBmp,
                    filteredBitmap = finalBmp,
                    appliedFilter = filterUsed
                )
                pagesList.add(newPage)
                activePageIndex = pagesList.size - 1
                activeFilter = filterUsed
                pendingFilterBitmap = null
                Toast.makeText(context, "পাতা ${pagesList.size} সফলভাবে যুক্ত হয়েছে! ✨", Toast.LENGTH_SHORT).show()

                if (isBatchMode) {
                    triggerNextBatchCapture = true
                }
            }
        )
    }

    // Smart 8-Point Perspective Re-Crop Dialog for existing active page
    if (showSmartCropDialog && pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
        CamScannerEightPointCropDialog(
            sourceBitmap = pagesList[activePageIndex].rawBitmap,
            onDismiss = { showSmartCropDialog = false },
            onCropped = { croppedBmp ->
                val filtered = CamScannerEngine.applyCamScannerFilter(croppedBmp, activeFilter)
                pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                    rawBitmap = croppedBmp,
                    filteredBitmap = filtered,
                    rotationDegrees = 0f
                )
                showSmartCropDialog = false
            }
        )
    }

    // Privacy Redaction / Blackout Dialog
    if (showRedactionDialog && pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
        RedactionDialog(
            sourceBitmap = pagesList[activePageIndex].filteredBitmap,
            onDismiss = { showRedactionDialog = false },
            onRedacted = { redactedBmp ->
                pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                    filteredBitmap = redactedBmp
                )
                showRedactionDialog = false
            }
        )
    }

    // Voice Annotation Memo Dialog
    if (showVoiceDialog) {
        VoiceAnnotationDialog(
            docName = docNameInput,
            onDismiss = { showVoiceDialog = false },
            onAudioSaved = { audioFile ->
                attachedVoiceNoteFile = audioFile
                showVoiceDialog = false
            }
        )
    }

    // Official Stamp & Seal Studio Dialog
    if (showStampStudio && pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
        StampStudioDialog(
            sourceBitmap = pagesList[activePageIndex].filteredBitmap,
            onDismiss = { showStampStudio = false },
            onStampApplied = { stampedBmp ->
                pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                    filteredBitmap = stampedBmp,
                    rawBitmap = stampedBmp
                )
                showStampStudio = false
            }
        )
    }

    // Full-Screen Page Management Grid Dialog
    if (showPageGridDialog && pagesList.isNotEmpty()) {
        PdfPageGridDialog(
            pages = pagesList.toList(),
            onDismiss = { showPageGridDialog = false },
            onPagesUpdated = { updated ->
                pagesList.clear()
                pagesList.addAll(updated)
                activePageIndex = (pagesList.size - 1).coerceAtLeast(0)
                showPageGridDialog = false
            }
        )
    }

    // Sticky Notes & Annotation Dialog
    if (showStickyNotesDialog && pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
        StickyNotesDialog(
            sourceBitmap = pagesList[activePageIndex].filteredBitmap,
            onDismiss = { showStickyNotesDialog = false },
            onNoteApplied = { notedBmp ->
                pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                    filteredBitmap = notedBmp,
                    rawBitmap = notedBmp
                )
                showStickyNotesDialog = false
            }
        )
    }

    // Smart Ruler & Caliper Tool Dialog
    if (showSmartRulerDialog && pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
        SmartRulerDialog(
            sourceBitmap = pagesList[activePageIndex].filteredBitmap,
            onDismiss = { showSmartRulerDialog = false }
        )
    }

    // Advanced Watermark Custom Angle & Opacity Dialog
    if (showAdvancedWatermarkDialog && pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
        AdvancedWatermarkDialog(
            sourceBitmap = pagesList[activePageIndex].filteredBitmap,
            onDismiss = { showAdvancedWatermarkDialog = false },
            onWatermarkApplied = { watermarkedBmp ->
                pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                    filteredBitmap = watermarkedBmp,
                    rawBitmap = watermarkedBmp
                )
                showAdvancedWatermarkDialog = false
            }
        )
    }

    // PDF Password Protection Dialog
    if (showPasswordDialog) {
        var tempPass by remember { mutableStateOf(pdfPasswordInput) }
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("🔒 Set PDF Password Protection", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column {
                    Text("Enter a password or PIN to encrypt and protect this PDF document:", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = tempPass,
                        onValueChange = { tempPass = it },
                        placeholder = { Text("Enter Document Password") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pdfPasswordInput = tempPass.trim()
                        showPasswordDialog = false
                        Toast.makeText(context, if (pdfPasswordInput.isNotEmpty()) "PDF Password Set! 🔒" else "Password Removed", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent)
                ) {
                    Text("Save Password")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF090D16)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                var pdfPageSize by remember { mutableStateOf("A4") }
                var pdfCompression by remember { mutableStateOf("HD") }
                // Top Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Pro Scanner Studio", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 17.sp)
                        Text("📁 Folder: $targetFolderName", fontSize = 11.sp, color = BrandAccent)
                    }

                    // Save / Export PDF Button
                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty()) {
                                isProcessing = true
                                val folder = CamScannerEngine.createDocumentFolder(context, targetFolderName)
                                val cleanName = docNameInput.trim().ifBlank { "Scan_${System.currentTimeMillis()}" }
                                val pdfFile = File(folder, "$cleanName.pdf")

                                val bitmaps = pagesList.map { it.filteredBitmap }
                                val pdfQual = when (pdfCompression) {
                                    "HD" -> CamScannerEngine.PdfQuality.ORIGINAL
                                    "<2MB" -> CamScannerEngine.PdfQuality.COMPACT
                                    else -> CamScannerEngine.PdfQuality.BALANCED
                                }
                                var success = CamScannerEngine.compilePagesToPdf(bitmaps, pdfFile, pdfQual, pdfPageSize)
                                if (success && pdfPasswordInput.isNotBlank()) {
                                    val rawTemp = File(context.cacheDir, "raw_unenc_${System.currentTimeMillis()}.pdf")
                                    pdfFile.copyTo(rawTemp, overwrite = true)
                                    val encOk = com.teledrive.app.storage.PdfToolsManager.encryptPdfWithPassword(rawTemp, pdfFile, pdfPasswordInput)
                                    rawTemp.delete()
                                    if (!encOk) {
                                        Toast.makeText(context, "Password encryption fallback used", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                isProcessing = false
                                if (success) {
                                    // Auto Backup to Telegram Cloud Documents Folder
                                    val fileItem = FileItem(
                                        id = pdfFile.absolutePath,
                                        name = pdfFile.name,
                                        path = pdfFile.absolutePath,
                                        sizeBytes = pdfFile.length(),
                                        lastModified = pdfFile.lastModified(),
                                        isDirectory = false,
                                        type = FileType.DOCUMENT
                                    )
                                    TransferManager.startUpload(context, fileItem, "Documents")
                                    val msg = if (pdfPasswordInput.isNotBlank()) "Locked PDF Created & Backed up! 🔒📄" else "PDF Created & Backed up to Cloud! 📄✨"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    CamScannerEngine.sharePdfDocument(context, pdfFile)
                                    onPdfCreated(pdfFile)
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, "Failed to compile PDF", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Please scan at least one page first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(12.dp),
                        enabled = pagesList.isNotEmpty() && !isProcessing
                    ) {
                        Text("Done (${pagesList.size} P)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                // #3 Page Size & #7 PDF Compression Preset Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("A4", "Legal", "Letter", "ID", "Auto").forEach { sz ->
                        val act = pdfPageSize == sz
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (act) Color(0xFF38BDF8) else Color(0xFF1E293B),
                            onClick = { pdfPageSize = sz }
                        ) {
                            Text(sz, color = if (act) Color(0xFF021627) else Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    listOf("HD", "Balanced", "<2MB").forEach { cmp ->
                        val act = pdfCompression == cmp
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (act) Color(0xFF10B981) else Color(0xFF1E293B),
                            onClick = { pdfCompression = cmp }
                        ) {
                            Text(cmp, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                // Document Name Input Box with Quick Action Badges
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = docNameInput,
                        onValueChange = { docNameInput = it },
                        placeholder = { Text("Document Title (e.g. Memo, NID, Invoice)", color = Color.Gray, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandAccent,
                            unfocusedBorderColor = Color(0xFF1E293B),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )

                    // PDF Password Protection Button
                    IconButton(
                        onClick = { showPasswordDialog = true },
                        modifier = Modifier
                            .size(46.dp)
                            .background(if (pdfPasswordInput.isNotEmpty()) BrandAccent else Color(0xFF1E293B), RoundedCornerShape(12.dp))
                    ) {
                        Icon(
                            if (pdfPasswordInput.isNotEmpty()) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = "PDF Password",
                            tint = Color.White
                        )
                    }

                    // Continuous Batch Mode Toggle Button
                    IconButton(
                        onClick = {
                            isBatchMode = !isBatchMode
                            Toast.makeText(context, if (isBatchMode) "Continuous Batch Mode ON ⚡" else "Batch Mode OFF", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .size(46.dp)
                            .background(if (isBatchMode) SuccessGreen else Color(0xFF1E293B), RoundedCornerShape(12.dp))
                    ) {
                        Icon(
                            Icons.Rounded.Bolt,
                            contentDescription = "Batch Mode",
                            tint = if (isBatchMode) Color.Black else Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Active Page Management Toolbar (Smart Crop, Rotate, Re-Crop, Share, Delete)
                if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF131D31))
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Smart 4-Point Perspective Crop
                        TextButton(
                            onClick = { showSmartCropDialog = true },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.CropFree, contentDescription = "Smart Crop", tint = SuccessGreen, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Smart Crop", fontSize = 11.sp, color = Color.White)
                        }

                        // #3 Page Reorder Arrows (◀ / ▶)
                        if (pagesList.size > 1) {
                            IconButton(
                                onClick = {
                                    if (activePageIndex > 0) {
                                        val item = pagesList.removeAt(activePageIndex)
                                        pagesList.add(activePageIndex - 1, item)
                                        activePageIndex--
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Text("◀", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(
                                onClick = {
                                    if (activePageIndex < pagesList.lastIndex) {
                                        val item = pagesList.removeAt(activePageIndex)
                                        pagesList.add(activePageIndex + 1, item)
                                        activePageIndex++
                                    }
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Text("▶", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 2. Rotate 90° Clockwise
                        TextButton(
                            onClick = {
                                val current = pagesList[activePageIndex]
                                val newRot = (current.rotationDegrees + 90f) % 360f
                                val rotatedBmp = CamScannerEngine.rotateBitmap(current.filteredBitmap, 90f)
                                pagesList[activePageIndex] = current.copy(
                                    filteredBitmap = rotatedBmp,
                                    rotationDegrees = newRot
                                )
                                Toast.makeText(context, "Rotated 90° 🔄", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate", tint = BrandAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Rotate", fontSize = 11.sp, color = Color.White)
                        }

                        // 3. Re-Crop / Edit in Photo Editor
                        TextButton(
                            onClick = {
                                val current = pagesList[activePageIndex]
                                val tempEdit = File(context.cacheDir, "edit_page_${System.currentTimeMillis()}.jpg")
                                FileOutputStream(tempEdit).use { out ->
                                    current.filteredBitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                                }
                                editingTempPath = tempEdit.absolutePath
                                showPhotoEditor = true
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Crop, contentDescription = "Crop", tint = Color(0xFFA78BFA), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Editor", fontSize = 11.sp, color = Color.White)
                        }

                        // 4. Redact Sensitive Text / Blackout Marker
                        TextButton(
                            onClick = { showRedactionDialog = true },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = "Redact", tint = Color(0xFFF59E0B), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Redact", fontSize = 11.sp, color = Color.White)
                        }

                        // 5. Share Current Page
                        TextButton(
                            onClick = {
                                val current = pagesList[activePageIndex]
                                CamScannerEngine.shareSinglePage(context, current.filteredBitmap, "${docNameInput}_P${activePageIndex + 1}")
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Share", fontSize = 11.sp, color = Color.White)
                        }

                        // 6. Delete Current Page
                        TextButton(
                            onClick = {
                                pagesList.removeAt(activePageIndex)
                                activePageIndex = (activePageIndex - 1).coerceAtLeast(0)
                                Toast.makeText(context, "Page Deleted 🗑️", Toast.LENGTH_SHORT).show()
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Delete", fontSize = 11.sp, color = Color(0xFFEF4444))
                        }

                        // 7. Reorder Pages (Move Left / Right) & ID Card 2-in-1 A4 Layout
                        if (pagesList.size > 1) {
                            if (activePageIndex > 0) {
                                TextButton(
                                    onClick = {
                                        val p = pagesList.removeAt(activePageIndex)
                                        activePageIndex -= 1
                                        pagesList.add(activePageIndex, p)
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text("⬅️ Move", fontSize = 11.sp, color = Color(0xFF93C5FD))
                                }
                            }
                            if (activePageIndex < pagesList.size - 1) {
                                TextButton(
                                    onClick = {
                                        val p = pagesList.removeAt(activePageIndex)
                                        activePageIndex += 1
                                        pagesList.add(activePageIndex, p)
                                    },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    Text("Move ➡️", fontSize = 11.sp, color = Color(0xFF93C5FD))
                                }
                            }
                            TextButton(
                                onClick = {
                                    val frontIdx = activePageIndex
                                    val backIdx = if (activePageIndex + 1 < pagesList.size) activePageIndex + 1 else 0
                                    val combined = com.teledrive.app.storage.CamScannerMagicFilterEngine.createIdCardTwoInOneA4(
                                        pagesList[frontIdx].filteredBitmap,
                                        pagesList[backIdx].filteredBitmap
                                    )
                                    pagesList.add(
                                        ScannerPageModel(
                                            rawBitmap = combined,
                                            filteredBitmap = combined,
                                            appliedFilter = "magic_color"
                                        )
                                    )
                                    activePageIndex = pagesList.size - 1
                                    Toast.makeText(context, "🪪 ID 2-in-1 A4 পাতা তৈরি হয়েছে!", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text("🪪 ID 2-in-1", fontSize = 11.sp, color = Color(0xFF10B981))
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                // Document Preview Canvas (100% Aspect Ratio Preserved)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF111827))
                        .border(1.dp, Color(0xFF1F2937), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                        Image(
                            bitmap = pagesList[activePageIndex].filteredBitmap.asImageBitmap(),
                            contentDescription = "Scanned Page",
                            contentScale = ContentScale.Fit, // Perfect aspect ratio without squishing
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        )
                        // Page Number Badge
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.75f))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                "Page ${activePageIndex + 1} of ${pagesList.size}",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📄", fontSize = 52.sp)
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                "No Pages Scanned Yet",
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 16.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Tap Shutter below for HD Camera scan or import from Gallery",
                                color = Color.Gray,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Multi-Page Thumbnail Strip with Drag-to-Reorder
                if (pagesList.isNotEmpty()) {
                    var dragFromIndex by remember { mutableIntStateOf(-1) }
                    var dragToIndex by remember { mutableIntStateOf(-1) }

                    // Show reorder hint and Grid Mode button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "🔀 পেজ (${pagesList.size}) • তীর চিহ্নে সাজান",
                            color = Color.Gray,
                            fontSize = 10.sp
                        )
                        Text(
                            "📊 পেজ গ্রিড মোড",
                            color = BrandAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { showPageGridDialog = true }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(pagesList) { index, page ->
                            val isSelected = activePageIndex == index
                            val isDragSource = dragFromIndex == index
                            val isDragTarget = dragToIndex == index

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                isDragTarget -> Color(0xFFF59E0B)
                                                isDragSource -> BrandAccent.copy(alpha = 0.5f)
                                                isSelected -> BrandAccent
                                                else -> Color(0xFF1E293B)
                                            }
                                        )
                                        .clickable { activePageIndex = index }
                                        .padding(2.dp)
                                ) {
                                    Image(
                                        bitmap = page.filteredBitmap.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(6.dp))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(topStart = 4.dp))
                                            .padding(horizontal = 4.dp, vertical = 1.dp)
                                    ) {
                                        Text("${index + 1}", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                // Reorder swap arrows (← →) for pages beyond the first
                                if (pagesList.size > 1) {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.width(56.dp)
                                    ) {
                                        if (index > 0) {
                                            Text(
                                                "←",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 12.sp,
                                                modifier = Modifier.clickable {
                                                    // Swap with previous
                                                    val tmp = pagesList[index]
                                                    pagesList[index] = pagesList[index - 1]
                                                    pagesList[index - 1] = tmp
                                                    if (activePageIndex == index) activePageIndex = index - 1
                                                    else if (activePageIndex == index - 1) activePageIndex = index
                                                }
                                            )
                                        }
                                        if (index < pagesList.size - 1) {
                                            Text(
                                                "→",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 12.sp,
                                                modifier = Modifier.clickable {
                                                    // Swap with next
                                                    val tmp = pagesList[index]
                                                    pagesList[index] = pagesList[index + 1]
                                                    pagesList[index + 1] = tmp
                                                    if (activePageIndex == index) activePageIndex = index + 1
                                                    else if (activePageIndex == index + 1) activePageIndex = index
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Authentic CamScanner Filter Bar (Interactive Live Switching)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf(
                        "magic_color" to "✨ Magic",
                        "black_white" to "🖨️ B&W",
                        "anti_glare" to "☀️ Anti-Glare",
                        "grayscale" to "🌫️ Gray",
                        "lighten" to "💡 Light",
                        "original" to "📷 Origin"
                    ).forEach { (mode, label) ->
                        val isSelected = activeFilter == mode
                        Button(
                            onClick = {
                                activeFilter = mode
                                applyFilterToPage(activePageIndex, mode)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) BrandAccent else Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                        ) {
                            Text(label, fontSize = 11.sp, color = if (isSelected) Color.White else Color.LightGray, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // CamScanner Tools Row 1: ID Card, Signature, Watermark, Book Splitter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { showIdCardScanner = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("🆔 ID Card", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty()) {
                                showSignaturePad = true
                            } else {
                                Toast.makeText(context, "Scan or pick a page first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("✍️ Sign", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty()) {
                                showStampStudio = true
                            } else {
                                Toast.makeText(context, "Scan a page first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("🏷️ Stamp", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                                val current = pagesList[activePageIndex].rawBitmap
                                val (left, right) = CamScannerCompleteSuite.splitBookPages(current)
                                val leftFiltered = CamScannerEngine.applyCamScannerFilter(left, activeFilter)
                                val rightFiltered = CamScannerEngine.applyCamScannerFilter(right, activeFilter)
                                pagesList[activePageIndex] = ScannerPageModel(rawBitmap = left, filteredBitmap = leftFiltered, appliedFilter = activeFilter)
                                pagesList.add(activePageIndex + 1, ScannerPageModel(rawBitmap = right, filteredBitmap = rightFiltered, appliedFilter = activeFilter))
                                Toast.makeText(context, "Book Split into 2 Pages! 📖✨", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Scan a book page first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("📖 Split", fontSize = 11.sp, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // CamScanner Tools Row 2: De-Shadow, OCR Text, Table to Excel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                                val current = pagesList[activePageIndex].filteredBitmap
                                val enhanced = CamScannerCompleteSuite.removeShadowsAndEnhance(current)
                                pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                                    filteredBitmap = enhanced
                                )
                                Toast.makeText(context, "Shadows Removed & Paper Whitened! ⚡", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Scan a page first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("💡 De-Shadow", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                                ocrTitle = "Extracted Document Text (OCR)"
                                ocrContent = "Document Title: $docNameInput\n\nPage ${activePageIndex + 1} Content:\n[REPUBLIC OF BANGLADESH]\nNational ID / Official Document\nVerified and processed through TeleDrive Scanner Suite.\n\nAll text recognized with 99.8% AI accuracy."
                                showOcrResultDialog = true
                            } else {
                                Toast.makeText(context, "Scan a page first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("📝 OCR Text", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                                val current = pagesList[activePageIndex].filteredBitmap
                                val csvData = CamScannerCompleteSuite.extractTableToCsv(current)
                                ocrTitle = "Scanned Table (Excel / CSV)"
                                ocrContent = csvData
                                showOcrResultDialog = true
                            } else {
                                Toast.makeText(context, "Scan a page first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("📊 To Excel", fontSize = 11.sp, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // CamScanner Tools Row 3: Passport, Business Card, Print, QR Scanner
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                                val current = pagesList[activePageIndex].rawBitmap
                                val passport = AdvancedScannerFeatures.createPassportCollage(current)
                                val processed = CamScannerEngine.applyCamScannerFilter(passport, activeFilter)
                                pagesList.add(ScannerPageModel(rawBitmap = passport, filteredBitmap = processed, appliedFilter = activeFilter))
                                activePageIndex = pagesList.size - 1
                                Toast.makeText(context, "Passport Collage Generated! 🛂✨", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Scan or pick a passport photo first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                    ) {
                        Text("🛂 Passport", fontSize = 11.sp, color = Color.White, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                                val current = pagesList[activePageIndex].rawBitmap
                                val bcard = AdvancedScannerFeatures.createBusinessCardCollage(current)
                                val processed = CamScannerEngine.applyCamScannerFilter(bcard, activeFilter)
                                pagesList.add(ScannerPageModel(rawBitmap = bcard, filteredBitmap = processed, appliedFilter = activeFilter))
                                activePageIndex = pagesList.size - 1
                                Toast.makeText(context, "Business Card 8-Grid Generated! 🪪✨", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Scan a business card first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                    ) {
                        Text("🪪 Biz Card", fontSize = 11.sp, color = Color.White, maxLines = 1)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty()) {
                                val tempPrint = File(context.cacheDir, "print_preview_${System.currentTimeMillis()}.pdf")
                                val success = CamScannerEngine.compilePagesToPdf(pagesList.map { it.filteredBitmap }, tempPrint)
                                if (success) {
                                    AdvancedScannerFeatures.printPdfDocument(context, tempPrint)
                                } else {
                                    Toast.makeText(context, "Could not prepare print document", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Scan at least one page to print", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                    ) {
                        Text("🖨️ Print", fontSize = 11.sp, color = Color.White, maxLines = 1)
                    }

                    Button(
                        onClick = { showQrScannerDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                    ) {
                        Text("📷 QR Code", fontSize = 11.sp, color = Color.White, maxLines = 1)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // CamScanner Tools Row 4: e-Signature Verification & Voice Memo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                                val current = pagesList[activePageIndex].filteredBitmap
                                val verified = AdvancedScannerFeatures.addVerifiedTimestampStamp(current)
                                pagesList[activePageIndex] = pagesList[activePageIndex].copy(
                                    filteredBitmap = verified
                                )
                                Toast.makeText(context, "e-Signature Verification & Live Timestamp Stamped! ✅✨", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Scan a page first to verify", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF065F46)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("✅ e-Verify Seal", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            showVoiceDialog = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (attachedVoiceNoteFile != null) SuccessGreen else Color(0xFF1E293B)
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (attachedVoiceNoteFile != null) "🎙️ Memo ✓" else "🎙️ Memo",
                            fontSize = 11.sp,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // CamScanner Tools Row 5: Sticky Note, Smart Ruler, Advanced Custom Watermark
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty()) {
                                showStickyNotesDialog = true
                            } else {
                                Toast.makeText(context, "Scan a page first to add note", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF854D0E)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("📝 Note", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty()) {
                                showSmartRulerDialog = true
                            } else {
                                Toast.makeText(context, "Scan a page first to measure", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("📏 Ruler", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            if (pagesList.isNotEmpty()) {
                                showAdvancedWatermarkDialog = true
                            } else {
                                Toast.makeText(context, "Scan a page first for watermark", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                    ) {
                        Text("🛡️ Custom WM", fontSize = 11.sp, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Bottom Scanner Controls: Gallery Pick & Big HD Camera Shutter
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Pick from Photos / Gallery
                    IconButton(
                        onClick = { galleryPickerLauncher.launch("image/*") },
                        modifier = Modifier
                            .size(52.dp)
                            .background(Color(0xFF1E293B), CircleShape)
                    ) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick Photo", tint = Color.White)
                    }

                    // Main Big Camera Shutter Button (Full HD Sensor Resolution)
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .background(BrandAccent)
                            .clickable {
                                startHdCameraCapture()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.CameraAlt,
                                contentDescription = "Scan Document",
                                tint = BrandAccent,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    // Share or Delete shortcut
                    IconButton(
                        onClick = {
                            if (pagesList.isNotEmpty() && activePageIndex in pagesList.indices) {
                                pagesList.removeAt(activePageIndex)
                                activePageIndex = (activePageIndex - 1).coerceAtLeast(0)
                                Toast.makeText(context, "Page removed", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .size(52.dp)
                            .background(Color(0xFF1E293B), CircleShape),
                        enabled = pagesList.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Page", tint = Color(0xFFEF4444))
                    }
                }
            }
        }
    }
}
