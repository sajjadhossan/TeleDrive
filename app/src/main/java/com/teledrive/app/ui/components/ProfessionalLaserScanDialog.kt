package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.storage.CamScannerEngine
import com.teledrive.app.storage.CamScannerMagicFilterEngine
import com.teledrive.app.storage.TransferManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfessionalLaserScanDialog(
    sourceBitmap: Bitmap,
    autoCropEnabled: Boolean = true,
    onDismiss: () -> Unit,
    onPdfSaved: (File) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var scanStage by remember { mutableStateOf(1) } // 1 = Laser Scanning, 2 = Ready / Editing
    var stageMessage by remember { mutableStateOf("ডকুমেন্টের কোণা ও মার্জিন স্বয়ংক্রিয়ভাবে শনাক্ত হচ্ছে...") }
    var scanProgress by remember { mutableFloatStateOf(0.15f) }

    var croppedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedFilter by remember { mutableStateOf("magic_color") }
    var rotationDegrees by remember { mutableFloatStateOf(0f) }
    var showCropDialog by remember { mutableStateOf(false) }
    var isSavingPdf by remember { mutableStateOf(false) }
    var autoUploadToTelegram by remember { mutableStateOf(true) }

    // Laser Animation Transition
    val infiniteTransition = rememberInfiniteTransition(label = "Laser")
    val laserYOffset by infiniteTransition.animateFloat(
        initialValue = 0.05f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LaserSweep"
    )

    // Initial background scan pipeline
    LaunchedEffect(sourceBitmap) {
        withContext(Dispatchers.Default) {
            stageMessage = "🔍 ডকুমেন্টের বর্ডার ও কোণা ডিটেক্ট করা হচ্ছে..."
            scanProgress = 0.35f
            delay(250)

            val initialCropped = if (autoCropEnabled) {
                try {
                    val corners = CamScannerEngine.detectDocumentCorners(sourceBitmap)
                    CamScannerEngine.applyPerspectiveWarp(sourceBitmap, corners)
                } catch (_: Exception) {
                    sourceBitmap
                }
            } else {
                sourceBitmap
            }

            stageMessage = "✨ টেলিড্রাইভ স্ক্যানার ম্যাজিক কালার ফিল্টার ও কনট্রাস্ট সক্রিয় হচ্ছে..."
            scanProgress = 0.70f
            delay(250)

            val magicFiltered = CamScannerMagicFilterEngine.processFilter(initialCropped, "magic_color")

            stageMessage = "✓ স্ক্যান সম্পন্ন হয়েছে!"
            scanProgress = 1.0f
            delay(150)

            croppedBitmap = initialCropped
            processedBitmap = magicFiltered
            scanStage = 2 // Move to interactive preview
            TransferManager.triggerSuccessHaptic(context)
        }
    }

    // Filter update
    fun changeFilter(filterKey: String) {
        selectedFilter = filterKey
        val base = croppedBitmap ?: return
        coroutineScope.launch(Dispatchers.Default) {
            val rotated = if (rotationDegrees % 360f != 0f) {
                CamScannerEngine.rotateBitmap(base, rotationDegrees)
            } else {
                base
            }
            val filtered = if (filterKey == "original") rotated else CamScannerMagicFilterEngine.processFilter(rotated, filterKey)
            withContext(Dispatchers.Main) {
                processedBitmap = filtered
            }
        }
    }

    fun rotateCurrent() {
        rotationDegrees = (rotationDegrees + 90f) % 360f
        val base = croppedBitmap ?: return
        coroutineScope.launch(Dispatchers.Default) {
            val rotated = CamScannerEngine.rotateBitmap(base, rotationDegrees)
            val filtered = if (selectedFilter == "original") rotated else CamScannerMagicFilterEngine.processFilter(rotated, selectedFilter)
            withContext(Dispatchers.Main) {
                processedBitmap = filtered
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSavingPdf) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0C0E14))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (scanStage == 1) {
                // STAGE 1: Visual Laser Scanning HUD
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "TeleScan AI • Pro Scanner ⚡",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "হাই-রেজোলিউশন স্মার্ট স্ক্যানিং চলছে...",
                        color = Color(0xFF38BDF8),
                        fontSize = 13.sp
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Document Preview Frame with Laser Beam
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .height(420.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF161922))
                            .border(1.5.dp, Color(0xFF38BDF8).copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    ) {
                        Image(
                            bitmap = sourceBitmap.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )

                        // Dark scanner tint overlay
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF0F172A).copy(alpha = 0.25f))
                        )

                        // Animated Sweeping Laser Beam
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.04f)
                                .align(Alignment.TopCenter)
                                .offset(y = (420 * laserYOffset).dp)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color(0xFF10B981).copy(alpha = 0.1f),
                                            Color(0xFF38BDF8),
                                            Color(0xFF10B981)
                                        )
                                    )
                                )
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Progress info
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        LinearProgressIndicator(
                            progress = { scanProgress },
                            color = Color(0xFF10B981),
                            trackColor = Color(0xFF1E293B),
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stageMessage,
                            color = Color.LightGray,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                // STAGE 2: Finished Clean Scanned Document Studio
                Column(modifier = Modifier.fillMaxSize()) {

                    // Top Action Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color(0xFF1E232F), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "TeleScan Document 📄",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = { rotateCurrent() },
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color(0xFF1E232F), CircleShape)
                            ) {
                                Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate", tint = Color(0xFF38BDF8))
                            }

                            IconButton(
                                onClick = { showCropDialog = true },
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color(0xFF1E232F), CircleShape)
                            ) {
                                Icon(Icons.Rounded.Crop, contentDescription = "Crop", tint = Color(0xFF10B981))
                            }
                        }
                    }

                    // Main Processed Image Preview
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF14171F))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val displayBmp = processedBitmap ?: croppedBitmap ?: sourceBitmap
                        Image(
                            bitmap = displayBmp.asImageBitmap(),
                            contentDescription = "Scanned Page",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }

                    // #5 Unified Pro Studio & #4 Real ML Kit OCR Quick Bar
                    var showProFilterStudio by remember { mutableStateOf(false) }
                    var realOcrText by remember { mutableStateOf<String?>(null) }
                    val cropped = croppedBitmap
                    if (showProFilterStudio && cropped != null) {
                        CamScannerFilterStageDialog(
                            sourceBitmap = cropped,
                            onDismiss = { showProFilterStudio = false },
                            onFilterApplied = { editedBmp, filterKey ->
                                processedBitmap = editedBmp
                                selectedFilter = filterKey
                                showProFilterStudio = false
                            }
                        )
                    }
                    val ocrText = realOcrText
                    if (ocrText != null) {
                        OcrResultDialog(
                            extractedText = ocrText,
                            title = "ML Kit Real OCR Result",
                            onDismiss = { realOcrText = null }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showProFilterStudio = true },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("🎛️ Pro Studio (Sign/Stamp)", fontSize = 11.sp, color = Color(0xFF38BDF8), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val targetBmp = processedBitmap ?: croppedBitmap ?: sourceBitmap
                                try {
                                    val img = com.google.mlkit.vision.common.InputImage.fromBitmap(targetBmp, 0)
                                    val recognizer = com.google.mlkit.vision.text.TextRecognition.getClient(
                                        com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS
                                    )
                                    recognizer.process(img)
                                        .addOnSuccessListener { visionText ->
                                            realOcrText = visionText.text.ifBlank { "No text detected on this page." }
                                        }
                                        .addOnFailureListener { e ->
                                            Toast.makeText(context, "OCR Error: ${e.message}", Toast.LENGTH_SHORT).show()
                                        }
                                } catch (e: Exception) {
                                    Toast.makeText(context, "OCR unavailable: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("📝 Real OCR (ML Kit)", fontSize = 11.sp, color = Color(0xFF10B981), maxLines = 1)
                        }
                    }

                    // Bottom Filter Selector Strip
                    val filters = listOf(
                        Triple("magic_color", "Magic Color", "✨"),
                        Triple("black_white", "B&W Clean", "🖨️"),
                        Triple("grayscale", "Grayscale", "🌫️"),
                        Triple("original", "Original HD", "📷")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        filters.forEach { (key, name, emoji) ->
                            val isSel = selectedFilter == key
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSel) Color(0xFF10B981).copy(alpha = 0.2f) else Color(0xFF1E232F),
                                border = androidx.compose.foundation.BorderStroke(1.dp, if (isSel) Color(0xFF10B981) else Color.Transparent),
                                modifier = Modifier
                                    .clickable { changeFilter(key) }
                                    .weight(1f)
                                    .padding(horizontal = 4.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(text = emoji, fontSize = 16.sp)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = name,
                                        color = if (isSel) Color(0xFF10B981) else Color.LightGray,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }

                    // Save / Export Bar
                    Card(
                        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("টেলিগ্রাম ক্লাউডে অটো-আপলোড", color = Color.White, fontSize = 13.sp)
                                }
                                Switch(
                                    checked = autoUploadToTelegram,
                                    onCheckedChange = { autoUploadToTelegram = it }
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = {
                                    if (isSavingPdf) return@Button
                                    isSavingPdf = true
                                    val finalBmp = processedBitmap ?: croppedBitmap ?: sourceBitmap

                                    coroutineScope.launch(Dispatchers.IO) {
                                        val root = CamScannerEngine.getScannerRootDir(context)
                                        val formatter = SimpleDateFormat("dd-MM-yyyy_HH.mm.ss", Locale.getDefault())
                                        val outFile = File(root, "TeleScan_${formatter.format(Date())}.pdf")

                                        val success = CamScannerEngine.compilePagesToPdf(listOf(finalBmp), outFile)

                                        withContext(Dispatchers.Main) {
                                            isSavingPdf = false
                                            if (success) {
                                                TransferManager.triggerSuccessHaptic(context)
                                                Toast.makeText(context, "ডকুমেন্ট সফলভাবে সেভ হয়েছে! 📄✓", Toast.LENGTH_SHORT).show()

                                                if (autoUploadToTelegram) {
                                                    val fileItem = FileItem(
                                                        id = outFile.absolutePath,
                                                        name = outFile.name,
                                                        path = outFile.absolutePath,
                                                        sizeBytes = outFile.length(),
                                                        lastModified = outFile.lastModified(),
                                                        isDirectory = false,
                                                        type = FileType.DOCUMENT
                                                    )
                                                    TransferManager.startUpload(context, fileItem, "Documents")
                                                }

                                                onPdfSaved(outFile)
                                            } else {
                                                Toast.makeText(context, "PDF তৈরিতে সমস্যা হয়েছে", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                if (isSavingPdf) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text("Generating High-Res PDF...", fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Save PDF Document (TeleScan) 📄", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }
                        }
                    }
                }
            }

            // Optional Re-Crop Dialog
            if (showCropDialog) {
                val cropSrc = croppedBitmap ?: sourceBitmap
                CamScannerEightPointCropDialog(
                    sourceBitmap = cropSrc,
                    onDismiss = { showCropDialog = false },
                    onCropped = { newCropped ->
                        showCropDialog = false
                        croppedBitmap = newCropped
                        changeFilter(selectedFilter)
                    }
                )
            }
        }
    }
}
