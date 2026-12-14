package com.teledrive.app.ui.components

import android.util.Log
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.teledrive.app.storage.CamScannerMagicFilterEngine
import com.teledrive.app.storage.ColorSafeFilterParams
import com.teledrive.app.storage.TouchShadowSpot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FilterPreset(val key: String, val name: String, val icon: String)

/**
 * CamScannerFilterStageDialog
 * Stage 3 of authentic CamScanner: Live filter thumbnail strip + manual contrast/brightness fine-tuning
 */
@Composable
fun CamScannerFilterStageDialog(
    sourceBitmap: Bitmap,
    initialFilter: String = "magic_color",
    pageCount: Int = 1,
    onApplyToAllPages: ((ColorSafeFilterParams, String) -> Unit)? = null,
    onDismiss: () -> Unit,
    onRecropRequested: (() -> Unit)? = null,
    onFilterApplied: (Bitmap, String) -> Unit
) {
    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var fineBrightness by remember { mutableFloatStateOf(0f) }
    var fineContrast by remember { mutableFloatStateOf(1.0f) }
    var inkDepth by remember { mutableFloatStateOf(1.0f) }
    var shadowCleanser by remember { mutableFloatStateOf(0f) }
    var stampColorPop by remember { mutableFloatStateOf(1.1f) }
    var paperEraserOn by remember { mutableStateOf(false) }
    var stampText by remember { mutableStateOf("") }
    var sharpnessBoost by remember { mutableFloatStateOf(0f) }
    var showSliders by remember { mutableStateOf(true) }
    var showCustomStampDialog by remember { mutableStateOf(false) }
    var customStampInput by remember { mutableStateOf("") }
    var showSignDialog by remember { mutableStateOf(false) }
    var signedStrokes by remember { mutableStateOf<List<List<androidx.compose.ui.geometry.Offset>>>(emptyList()) }
    var signInkColor by remember { mutableIntStateOf(android.graphics.Color.rgb(15, 23, 42)) }
    var signPosXNorm by remember { mutableFloatStateOf(0.62f) }
    var signPosYNorm by remember { mutableFloatStateOf(0.78f) }
    var signScale by remember { mutableFloatStateOf(1.0f) }
    var stampAlpha by remember { mutableFloatStateOf(165f) }
    var stampAngle by remember { mutableFloatStateOf(-18f) }
    var stampPosXNorm by remember { mutableFloatStateOf(0.72f) }
    var stampPosYNorm by remember { mutableFloatStateOf(0.82f) }
    var isDraggingSignMode by remember { mutableStateOf(false) }
    var isDraggingStampMode by remember { mutableStateOf(false) }
    var selectiveInkTarget by remember { mutableStateOf("none") }
    var selectiveInkBoost by remember { mutableFloatStateOf(0f) }
    var clippingAlert by remember { mutableStateOf<String?>(null) }
    var whitenessBoost by remember { mutableFloatStateOf(0f) }
    var magicStrength by remember { mutableFloatStateOf(75f) }
    var cornerShadowRemoval by remember { mutableFloatStateOf(60f) }
    var edgeBias by remember { mutableFloatStateOf(65f) }
    var highlightsTune by remember { mutableFloatStateOf(0f) }
    var shadowsTune by remember { mutableFloatStateOf(10f) }
    var whiteLevel by remember { mutableFloatStateOf(55f) }
    var darkLevel by remember { mutableFloatStateOf(15f) }
    var colorRichness by remember { mutableFloatStateOf(45f) }
    var isSpotModeOn by remember { mutableStateOf(false) }
    var spotRadiusNorm by remember { mutableFloatStateOf(0.22f) }
    var spotLiftStrength by remember { mutableFloatStateOf(75f) }
    var touchSpots by remember { mutableStateOf<List<TouchShadowSpot>>(emptyList()) }
    var previewBoxSize by remember { mutableStateOf(IntSize.Zero) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var isExportingFullRes by remember { mutableStateOf(false) }
    var isSmartLinkOn by remember { mutableStateOf(true) }
    var warmthTune by remember { mutableFloatStateOf(0f) }
    var clarityTune by remember { mutableFloatStateOf(0f) }
    var denoiseTune by remember { mutableFloatStateOf(0f) }
    var isSplitViewOn by remember { mutableStateOf(false) }
    var splitRatio by remember { mutableFloatStateOf(0.5f) }
    var deskewAngle by remember { mutableFloatStateOf(0f) }
    var showHistogram by remember { mutableStateOf(false) }
    var histogramBins by remember { mutableStateOf(FloatArray(32)) }
    val studioCtx = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    fun resetSliders() {
        fineBrightness = 0f
        fineContrast = 1.0f
        inkDepth = 1.0f
        shadowCleanser = 0f
        stampColorPop = 1.1f
        paperEraserOn = false
        stampText = ""
        sharpnessBoost = 0f
        whitenessBoost = 0f
        magicStrength = 75f
        cornerShadowRemoval = 60f
        edgeBias = 65f
        highlightsTune = 0f
        shadowsTune = 10f
        whiteLevel = 55f
        darkLevel = 15f
        colorRichness = 45f
        warmthTune = 0f
        clarityTune = 0f
        denoiseTune = 0f
        touchSpots = emptyList()
        signPosXNorm = 0.62f
        signPosYNorm = 0.78f
        signScale = 1.0f
        stampAlpha = 165f
        stampAngle = -18f
        deskewAngle = 0f
        isDraggingSignMode = false
    }

    fun applySmartLinkMagic(newMagic: Float) {
        val delta = newMagic - magicStrength
        magicStrength = newMagic
        if (isSmartLinkOn) {
            whiteLevel = (whiteLevel + delta * 0.35f).coerceIn(0f, 100f)
            cornerShadowRemoval = (cornerShadowRemoval + delta * 0.40f).coerceIn(0f, 100f)
            fineContrast = (fineContrast + delta * 0.002f).coerceIn(0.8f, 2.0f)
        }
    }

    fun applySmartLinkWhite(newWhite: Float) {
        val delta = newWhite - whiteLevel
        whiteLevel = newWhite
        if (isSmartLinkOn) {
            colorRichness = (colorRichness + delta * 0.20f).coerceIn(0f, 100f)
        }
    }

    fun applySmartLinkDark(newDark: Float) {
        val delta = newDark - darkLevel
        darkLevel = newDark
        if (isSmartLinkOn) {
            inkDepth = (inkDepth + delta * 0.003f).coerceIn(0.7f, 2.2f)
            fineContrast = (fineContrast + delta * 0.0015f).coerceIn(0.8f, 2.0f)
        }
    }

    val filterPresets = listOf(
        FilterPreset("magic_color", "Magic Color", "✨"),
        FilterPreset("magic_pro", "Magic Pro", "🔥"),
        FilterPreset("oss_adaptive", "Adaptive", "📐"),
        FilterPreset("whiteboard_pro", "Whiteboard", "🧑‍🏫"),
        FilterPreset("receipt_pro", "Receipt", "🧾"),
        FilterPreset("official_stamp", "Stamp Pop", "🏵️"),
        FilterPreset("exam_notes", "Notes", "📚"),
        FilterPreset("book_flatten", "Book Flat", "📖"),
        FilterPreset("anti_moire", "Anti-Moiré", "🖥️"),
        FilterPreset("bleed_clean", "Clean Back", "📄"),
        FilterPreset("black_white", "B&W 2", "🖨️"),
        FilterPreset("crisp_text", "Crisp Text", "📝"),
        FilterPreset("deshadow", "De-Shadow", "💡"),
        FilterPreset("grayscale", "Grayscale", "🌫️"),
        FilterPreset("original", "Original", "📷")
    )

    // Generate thumbnails for the filter bar
    val previewThumb = remember(sourceBitmap) {
        val maxDim = 120
        val scale = minOf(maxDim.toFloat() / sourceBitmap.width, maxDim.toFloat() / sourceBitmap.height)
        Bitmap.createScaledBitmap(
            sourceBitmap,
            (sourceBitmap.width * scale).toInt().coerceAtLeast(60),
            (sourceBitmap.height * scale).toInt().coerceAtLeast(60),
            true
        )
    }

    val thumbBitmaps = remember(previewThumb) {
        filterPresets.associate { preset ->
            preset.key to CamScannerMagicFilterEngine.processFilter(previewThumb, preset.key)
        }
    }

    // 720px Proxy Bitmap for instant real-time slider feedback (full-res rendered on export)
    val previewProxyBitmap = remember(sourceBitmap) {
        val maxDim = 720
        val largest = maxOf(sourceBitmap.width, sourceBitmap.height)
        if (largest <= maxDim) {
            sourceBitmap
        } else {
            val scale = maxDim.toFloat() / largest.toFloat()
            Bitmap.createScaledBitmap(
                sourceBitmap,
                (sourceBitmap.width * scale).toInt().coerceAtLeast(1),
                (sourceBitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        }
    }

    fun buildCurrentParams(): ColorSafeFilterParams {
        val proBoost = if (selectedFilter == "magic_pro") 12f else 0f
        return ColorSafeFilterParams(
            magicStrength = (magicStrength + whitenessBoost * 25f + shadowCleanser * 0.25f + proBoost).coerceIn(0f, 100f),
            cornerShadowRemoval = (cornerShadowRemoval + shadowCleanser * 0.70f).coerceIn(0f, 100f),
            edgeBias = edgeBias,
            whiteLevel = (whiteLevel + whitenessBoost * 20f).coerceIn(0f, 100f),
            darkLevel = darkLevel,
            colorRichness = (colorRichness + (stampColorPop - 1.1f) * 45f).coerceIn(0f, 100f),
            highlights = highlightsTune,
            shadows = (shadowsTune + shadowCleanser * 0.85f).coerceIn(-100f, 100f),
            brightness = (fineBrightness * 1.6f + whitenessBoost * 18f).coerceIn(-100f, 100f),
            contrast = (((fineContrast - 1.0f) * 95f) + 12f + proBoost).coerceIn(-100f, 100f),
            sharpness = (sharpnessBoost * 100f + 22f).coerceIn(0f, 100f),
            inkDepth = inkDepth,
            warmth = warmthTune,
            clarity = clarityTune,
            denoise = denoiseTune,
            selectiveInkTarget = selectiveInkTarget,
            selectiveInkBoost = selectiveInkBoost,
            spots = touchSpots
        )
    }

    fun renderFilteredBitmap(targetBitmap: Bitmap): Bitmap {
        val deskewedInput = if (kotlin.math.abs(deskewAngle) >= 0.1f) {
            CamScannerMagicFilterEngine.rotateFine(targetBitmap, deskewAngle)
        } else {
            targetBitmap
        }
        val isColorSafeMagic = selectedFilter == "magic_color" || selectedFilter == "magic" || selectedFilter == "magic_pro"
        val currentParams = buildCurrentParams()
        val tuned = if (isColorSafeMagic) {
            CamScannerMagicFilterEngine.applyColorSafeMagic(deskewedInput, currentParams)
        } else {
            val base = CamScannerMagicFilterEngine.processFilter(deskewedInput, selectedFilter)
            val nonMagicParams = currentParams.copy(
                magicStrength = if (selectedFilter == "original") 0f else (currentParams.magicStrength * 0.25f).coerceIn(0f, 35f),
                cornerShadowRemoval = if (selectedFilter == "original") 0f else (currentParams.cornerShadowRemoval * 0.45f).coerceIn(0f, 60f),
                contrast = (((fineContrast - 1.0f) * 95f)).coerceIn(-100f, 100f),
                sharpness = (sharpnessBoost * 100f).coerceIn(0f, 100f)
            )
            CamScannerMagicFilterEngine.applyColorSafeMagic(base, nonMagicParams)
        }
        val cleaned = if (paperEraserOn) {
            CamScannerMagicFilterEngine.applyPaperEraser(tuned)
        } else if (!isColorSafeMagic && shadowCleanser > 15f) {
            CamScannerMagicFilterEngine.applyFingerAndEdgeClean(tuned)
        } else {
            tuned
        }
        val stamped = if (stampText.isNotBlank()) {
            CamScannerMagicFilterEngine.applyStampOverlay(cleaned, stampText, stampAlpha.toInt(), stampAngle, stampPosXNorm, stampPosYNorm)
        } else {
            cleaned
        }
        return if (signedStrokes.isEmpty()) {
            stamped
        } else {
            val out = stamped.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = signInkColor
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = (out.width * 0.008f * signScale).coerceAtLeast(3f)
                strokeCap = android.graphics.Paint.Cap.ROUND
            }
            val baseX = out.width * signPosXNorm.coerceIn(0.05f, 0.72f)
            val baseY = out.height * signPosYNorm.coerceIn(0.05f, 0.88f)
            val scaleW = ((out.width * 0.30f) / 300f) * signScale
            val scaleH = ((out.height * 0.12f) / 140f) * signScale
            signedStrokes.forEach { stroke ->
                for (i in 1 until stroke.size) {
                    val p0 = stroke[i - 1]
                    val p1 = stroke[i]
                    canvas.drawLine(baseX + p0.x * scaleW, baseY + p0.y * scaleH, baseX + p1.x * scaleW, baseY + p1.y * scaleH, paint)
                }
            }
            out
        }
    }

    var activePreviewBitmap by remember(previewProxyBitmap) { mutableStateOf(previewProxyBitmap) }
    LaunchedEffect(
        previewProxyBitmap, selectedFilter, fineBrightness, fineContrast, inkDepth,
        shadowCleanser, stampColorPop, paperEraserOn, stampText, sharpnessBoost,
        whitenessBoost, signInkColor, signedStrokes, magicStrength, cornerShadowRemoval,
        edgeBias, highlightsTune, shadowsTune, whiteLevel, darkLevel, colorRichness, touchSpots,
        signPosXNorm, signPosYNorm, warmthTune, clarityTune, denoiseTune, signScale, stampAlpha, stampAngle,
        stampPosXNorm, stampPosYNorm, selectiveInkTarget, selectiveInkBoost, deskewAngle, showHistogram
    ) {
        val (rendered, alert, hist) = withContext(Dispatchers.Default) {
            val out = renderFilteredBitmap(previewProxyBitmap)
            val w = out.width; val h = out.height
            var whiteClip = 0; var blackClip = 0; var total = 0
            val stepX = (w / 48).coerceAtLeast(1)
            val stepY = (h / 48).coerceAtLeast(1)
            for (y in 0 until h step stepY) {
                for (x in 0 until w step stepX) {
                    val p = out.getPixel(x, y)
                    val lum = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
                    if (lum >= 253) whiteClip++ else if (lum <= 16) blackClip++
                    total++
                }
            }
            val warn = when {
                total > 0 && whiteClip.toFloat() / total > 0.88f -> "⚠️ Over-White (White কমান)"
                total > 0 && blackClip.toFloat() / total > 0.45f -> "⚠️ Too Dark (Dark বাড়ান)"
                else -> null
            }
            val hBins = if (showHistogram) CamScannerMagicFilterEngine.computeLumaHistogram(out) else FloatArray(32)
            Triple(out, warn, hBins)
        }
        activePreviewBitmap = rendered
        clippingAlert = alert
        if (showHistogram) histogramBins = hist
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {

                // Top Action Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.background(Color(0xFF1E293B), CircleShape).size(38.dp)
                        ) {
                            Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                        }

                        if (onRecropRequested != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF1E293B),
                                modifier = Modifier.clickable { onRecropRequested() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Crop, contentDescription = "Re-crop", tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ক্রপ ✂️", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "টেলিড্রাইভ স্ক্যানার ফিল্টার স্টুডিও",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            "মাস্টার কোয়ালিটি এনহ্যান্সমেন্ট",
                            color = Color(0xFF10B981),
                            fontSize = 10.sp
                        )
                    }

                    // Quick #10 Cloud + Green "Done ✓" Buttons
                    val stageCtx = androidx.compose.ui.platform.LocalContext.current
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            enabled = !isExportingFullRes,
                            onClick = {
                                isExportingFullRes = true
                                coroutineScope.launch {
                                    val fullRes = withContext(Dispatchers.Default) {
                                        renderFilteredBitmap(sourceBitmap)
                                    }
                                    try {
                                        val dir = com.teledrive.app.storage.CamScannerEngine.getScannerRootDir(stageCtx)
                                        val f = java.io.File(dir, "Scan_${System.currentTimeMillis()}.jpg")
                                        withContext(Dispatchers.IO) {
                                            java.io.FileOutputStream(f).use { fullRes.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                                        }
                                        val fi = com.teledrive.app.model.FileItem(
                                            id = f.absolutePath,
                                            name = f.name,
                                            path = f.absolutePath,
                                            sizeBytes = f.length(),
                                            lastModified = f.lastModified(),
                                            isDirectory = false,
                                            type = com.teledrive.app.model.FileType.IMAGE
                                        )
                                        com.teledrive.app.storage.TransferManager.startUpload(stageCtx, fi, "Scanned_Docs")
                                        android.widget.Toast.makeText(stageCtx, "☁️ Uploading scan to Telegram Scanned_Docs!", android.widget.Toast.LENGTH_SHORT).show()
                                    } catch (e: Exception) { Log.w("CamScannerFilterStageDialog", "Ignored exception: ${e.message}", e) }
                                    isExportingFullRes = false
                                    onFilterApplied(fullRes, selectedFilter)
                                    onDismiss()
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text("☁️", fontSize = 13.sp)
                        }
                        if (pageCount > 1 && onApplyToAllPages != null) {
                            OutlinedButton(
                                enabled = !isExportingFullRes,
                                onClick = {
                                    isExportingFullRes = true
                                    coroutineScope.launch {
                                        val fullRes = withContext(Dispatchers.Default) {
                                            renderFilteredBitmap(sourceBitmap)
                                        }
                                        val paramsSnapshot = buildCurrentParams()
                                        isExportingFullRes = false
                                        onApplyToAllPages(paramsSnapshot, selectedFilter)
                                        onFilterApplied(fullRes, selectedFilter)
                                        onDismiss()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("📑 সব ($pageCount)", fontSize = 10.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(
                            enabled = !isExportingFullRes,
                            onClick = {
                                isExportingFullRes = true
                                coroutineScope.launch {
                                    val fullRes = withContext(Dispatchers.Default) {
                                        renderFilteredBitmap(sourceBitmap)
                                    }
                                    isExportingFullRes = false
                                    onFilterApplied(fullRes, selectedFilter)
                                    onDismiss()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(if (isExportingFullRes) "সেভ হচ্ছে..." else "সম্পন্ন", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }

                // Main Document Preview Box (1080px proxy for 60fps sliders; Touch-to-Fix Spot Mode OR Hold to Compare)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E293B))
                        .onSizeChanged { previewBoxSize = it }
                        .pointerInput(isSpotModeOn, spotRadiusNorm, spotLiftStrength, previewBoxSize, previewProxyBitmap) {
                            fun toNorm(offset: androidx.compose.ui.geometry.Offset): Pair<Float, Float> {
                                val bw = previewBoxSize.width.toFloat().coerceAtLeast(1f)
                                val bh = previewBoxSize.height.toFloat().coerceAtLeast(1f)
                                val imgAspect = previewProxyBitmap.width.toFloat() / previewProxyBitmap.height.toFloat().coerceAtLeast(1f)
                                val boxAspect = bw / bh
                                val drawW = if (imgAspect > boxAspect) bw else bh * imgAspect
                                val drawH = if (imgAspect > boxAspect) bw / imgAspect else bh
                                val offX = (bw - drawW) / 2f
                                val offY = (bh - drawH) / 2f
                                return ((offset.x - offX) / drawW).coerceIn(0f, 1f) to
                                    ((offset.y - offY) / drawH).coerceIn(0f, 1f)
                            }
                            if (isSpotModeOn) {
                                detectTapGestures(
                                    onTap = { tap ->
                                        val (nx, ny) = toNorm(tap)
                                        touchSpots = touchSpots + TouchShadowSpot(
                                            normX = nx,
                                            normY = ny,
                                            radiusNorm = spotRadiusNorm,
                                            liftStrength = spotLiftStrength
                                        )
                                    }
                                )
                            } else {
                                detectTapGestures(
                                    onPress = {
                                        isComparingOriginal = true
                                        tryAwaitRelease()
                                        isComparingOriginal = false
                                    }
                                )
                            }
                        }
                        .pointerInput(isSpotModeOn, isDraggingSignMode, isDraggingStampMode, spotRadiusNorm, spotLiftStrength, previewBoxSize, previewProxyBitmap) {
                            if (isDraggingStampMode && stampText.isNotBlank()) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val bw = previewBoxSize.width.toFloat().coerceAtLeast(1f)
                                    val bh = previewBoxSize.height.toFloat().coerceAtLeast(1f)
                                    val imgAspect = previewProxyBitmap.width.toFloat() / previewProxyBitmap.height.toFloat().coerceAtLeast(1f)
                                    val boxAspect = bw / bh
                                    val drawW = if (imgAspect > boxAspect) bw else bh * imgAspect
                                    val drawH = if (imgAspect > boxAspect) bw / imgAspect else bh
                                    stampPosXNorm = ((change.position.x - (bw - drawW) / 2f) / drawW).coerceIn(0.12f, 0.88f)
                                    stampPosYNorm = ((change.position.y - (bh - drawH) / 2f) / drawH).coerceIn(0.10f, 0.90f)
                                }
                            } else if (isDraggingSignMode && signedStrokes.isNotEmpty()) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val bw = previewBoxSize.width.toFloat().coerceAtLeast(1f)
                                    val bh = previewBoxSize.height.toFloat().coerceAtLeast(1f)
                                    val imgAspect = previewProxyBitmap.width.toFloat() / previewProxyBitmap.height.toFloat().coerceAtLeast(1f)
                                    val boxAspect = bw / bh
                                    val drawW = if (imgAspect > boxAspect) bw else bh * imgAspect
                                    val drawH = if (imgAspect > boxAspect) bw / imgAspect else bh
                                    signPosXNorm = (((change.position.x - (bw - drawW) / 2f) / drawW) - 0.14f).coerceIn(0.05f, 0.72f)
                                    signPosYNorm = (((change.position.y - (bh - drawH) / 2f) / drawH) - 0.05f).coerceIn(0.05f, 0.88f)
                                }
                            } else if (isSpotModeOn) {
                                detectDragGestures { change, _ ->
                                    change.consume()
                                    val bw = previewBoxSize.width.toFloat().coerceAtLeast(1f)
                                    val bh = previewBoxSize.height.toFloat().coerceAtLeast(1f)
                                    val imgAspect = previewProxyBitmap.width.toFloat() / previewProxyBitmap.height.toFloat().coerceAtLeast(1f)
                                    val boxAspect = bw / bh
                                    val drawW = if (imgAspect > boxAspect) bw else bh * imgAspect
                                    val drawH = if (imgAspect > boxAspect) bw / imgAspect else bh
                                    val nx = ((change.position.x - (bw - drawW) / 2f) / drawW).coerceIn(0f, 1f)
                                    val ny = ((change.position.y - (bh - drawH) / 2f) / drawH).coerceIn(0f, 1f)
                                    val last = touchSpots.lastOrNull()
                                    val minStep = spotRadiusNorm * 0.42f
                                    if (last == null || kotlin.math.hypot(nx - last.normX, ny - last.normY) >= minStep) {
                                        touchSpots = touchSpots + TouchShadowSpot(
                                            normX = nx,
                                            normY = ny,
                                            radiusNorm = spotRadiusNorm,
                                            liftStrength = spotLiftStrength
                                        )
                                    }
                                }
                            }
                        }
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = (if (isComparingOriginal) previewProxyBitmap else activePreviewBitmap).asImageBitmap(),
                        contentDescription = "Enhanced Document",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Fit
                    )
                    if (isSplitViewOn && !isComparingOriginal) {
                        Image(
                            bitmap = previewProxyBitmap.asImageBitmap(),
                            contentDescription = "Before Split",
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(androidx.compose.foundation.shape.GenericShape { size, _ ->
                                    val splitX = size.width * splitRatio.coerceIn(0.08f, 0.92f)
                                    moveTo(0f, 0f)
                                    lineTo(splitX, 0f)
                                    lineTo(splitX, size.height)
                                    lineTo(0f, size.height)
                                    close()
                                }),
                            contentScale = ContentScale.Fit
                        )
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        val w = size.width.toFloat().coerceAtLeast(1f)
                                        splitRatio = (change.position.x / w).coerceIn(0.08f, 0.92f)
                                    }
                                }
                        ) {
                            val sx = size.width * splitRatio.coerceIn(0.08f, 0.92f)
                            drawLine(
                                color = Color(0xFF38BDF8),
                                start = androidx.compose.ui.geometry.Offset(sx, 0f),
                                end = androidx.compose.ui.geometry.Offset(sx, size.height),
                                strokeWidth = 4f
                            )
                            drawCircle(
                                color = Color(0xFF38BDF8),
                                radius = 14f,
                                center = androidx.compose.ui.geometry.Offset(sx, size.height / 2f)
                            )
                        }
                    }
                    if (isSpotModeOn && touchSpots.isNotEmpty()) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val imgAspect = previewProxyBitmap.width.toFloat() / previewProxyBitmap.height.toFloat().coerceAtLeast(1f)
                            val boxAspect = size.width / size.height.coerceAtLeast(1f)
                            val drawW = if (imgAspect > boxAspect) size.width else size.height * imgAspect
                            val drawH = if (imgAspect > boxAspect) size.width / imgAspect else size.height
                            val offX = (size.width - drawW) / 2f
                            val offY = (size.height - drawH) / 2f
                            val maxDraw = maxOf(drawW, drawH)
                            touchSpots.forEach { sp ->
                                val cx = offX + sp.normX * drawW
                                val cy = offY + sp.normY * drawH
                                val r = sp.radiusNorm * maxDraw * 0.45f
                                drawCircle(
                                    color = Color(0x5538BDF8),
                                    radius = r,
                                    center = androidx.compose.ui.geometry.Offset(cx, cy),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
                                )
                            }
                        }
                    }
                    if (isSpotModeOn) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(8.dp)
                                .background(Color(0xCC0EA5E9), RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("🪄 কালো/ছায়া জায়গায় টাচ করুন (${touchSpots.size})", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (isComparingOriginal) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .background(Color(0xCC0F172A), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("ORIGINAL", color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    val alert = clippingAlert
                    if (alert != null && !isComparingOriginal) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                                .background(Color(0xCCEAB308), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(alert, color = Color(0xFF0F172A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(if (isSpotModeOn) Color(0xDD0284C7) else Color(0xCC1E293B), RoundedCornerShape(16.dp))
                                .border(1.dp, if (isSpotModeOn) Color(0xFF7DD3FC) else Color(0xFF475569), RoundedCornerShape(16.dp))
                                .clickable {
                                    isSpotModeOn = !isSpotModeOn
                                    if (isSpotModeOn) { isDraggingSignMode = false; isDraggingStampMode = false }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (isSpotModeOn) "🪄 Spot Lift: ON" else "🪄 Touch Dark Area",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (signedStrokes.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .background(if (isDraggingSignMode) Color(0xDD10B981) else Color(0xCC1E293B), RoundedCornerShape(16.dp))
                                    .border(1.dp, if (isDraggingSignMode) Color(0xFF6EE7B7) else Color(0xFF475569), RoundedCornerShape(16.dp))
                                    .clickable {
                                        isDraggingSignMode = !isDraggingSignMode
                                        if (isDraggingSignMode) { isSpotModeOn = false; isDraggingStampMode = false }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isDraggingSignMode) "✍️ Moving..." else "✍️ Move Sign",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        if (stampText.isNotBlank()) {
                            Box(
                                modifier = Modifier
                                    .background(if (isDraggingStampMode) Color(0xDDEF4444) else Color(0xCC1E293B), RoundedCornerShape(16.dp))
                                    .border(1.dp, if (isDraggingStampMode) Color(0xFFFCA5A5) else Color(0xFF475569), RoundedCornerShape(16.dp))
                                    .clickable {
                                        isDraggingStampMode = !isDraggingStampMode
                                        if (isDraggingStampMode) { isSpotModeOn = false; isDraggingSignMode = false }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = if (isDraggingStampMode) "🏵️ Moving..." else "🏵️ Move Stamp",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    if (showHistogram) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .background(Color(0xBB0F172A), RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            androidx.compose.foundation.Canvas(modifier = Modifier.size(width = 112.dp, height = 42.dp)) {
                                val barW = size.width / histogramBins.size.coerceAtLeast(1)
                                histogramBins.forEachIndexed { idx, norm ->
                                    val barH = (norm * size.height).coerceAtLeast(1.5f)
                                    val barColor = when {
                                        idx < 6 -> Color(0xFF60A5FA)
                                        idx > 25 -> Color(0xFFFDE68A)
                                        else -> Color(0xFF34D399)
                                    }
                                    drawRect(
                                        color = barColor.copy(alpha = 0.88f),
                                        topLeft = androidx.compose.ui.geometry.Offset(idx * barW, size.height - barH),
                                        size = androidx.compose.ui.geometry.Size((barW - 1f).coerceAtLeast(1f), barH)
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .background(if (showHistogram) Color(0xDD10B981) else Color(0xCC1E293B), RoundedCornerShape(16.dp))
                                .border(1.dp, if (showHistogram) Color(0xFF6EE7B7) else Color(0xFF475569), RoundedCornerShape(16.dp))
                                .clickable { showHistogram = !showHistogram }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "📊 Hist",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(if (isSplitViewOn) Color(0xDD0284C7) else Color(0xCC1E293B), RoundedCornerShape(16.dp))
                                .border(1.dp, if (isSplitViewOn) Color(0xFF7DD3FC) else Color(0xFF475569), RoundedCornerShape(16.dp))
                                .clickable { isSplitViewOn = !isSplitViewOn }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (isSplitViewOn) "↔️ Split: ON" else "↔️ Split",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .background(Color(0xCC1E293B), RoundedCornerShape(16.dp))
                                .border(1.dp, Color(0xFF38BDF8), RoundedCornerShape(16.dp))
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            isComparingOriginal = true
                                            tryAwaitRelease()
                                            isComparingOriginal = false
                                        }
                                    )
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (isComparingOriginal) "👁️ Original" else "👁️ তুলনা (Hold)",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Live Pro Tuning Sliders (Contrast, Ink Depth, Brightness, Shadow Cleanser, Stamps)
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E2433)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 225.dp)
                        .padding(horizontal = 14.dp, vertical = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("প্রো ফাইন-টিউনিং স্টুডিও", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "🤖 Auto",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(Color(0xFF7C3AED), RoundedCornerShape(8.dp))
                                        .clickable {
                                            coroutineScope.launch {
                                                val suggested = withContext(Dispatchers.Default) {
                                                    CamScannerMagicFilterEngine.analyzeAndSuggestAutoParams(previewProxyBitmap)
                                                }
                                                magicStrength = suggested.magicStrength
                                                cornerShadowRemoval = suggested.cornerShadowRemoval
                                                edgeBias = suggested.edgeBias
                                                whiteLevel = suggested.whiteLevel
                                                darkLevel = suggested.darkLevel
                                                colorRichness = suggested.colorRichness
                                                shadowsTune = suggested.shadows
                                                fineBrightness = suggested.brightness / 1.6f
                                                fineContrast = (1f + (suggested.contrast - 12f) / 95f).coerceIn(0.8f, 2.0f)
                                                inkDepth = suggested.inkDepth
                                                warmthTune = suggested.warmth
                                                clarityTune = suggested.clarity
                                                denoiseTune = suggested.denoise
                                                selectedFilter = "magic_color"
                                                android.widget.Toast.makeText(studioCtx, "🤖 Auto-Tune সম্পন্ন!", android.widget.Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                                Text(
                                    text = if (isSmartLinkOn) "🔗 Link: ON" else "🔗 Link: OFF",
                                    color = if (isSmartLinkOn) Color(0xFF6EE7B7) else Color.Gray,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                        .clickable { isSmartLinkOn = !isSmartLinkOn }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                                Text(
                                    "↺ রিসেট",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { resetSliders() }
                                )
                            }
                        }

                        // 1-Tap Lighting Profile Presets + Custom Preset Save/Load
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val prefs = studioCtx.getSharedPreferences("teledrive_studio_prefs", android.content.Context.MODE_PRIVATE)
                            val profiles = listOf(
                                "☀️ Daylight" to {
                                    magicStrength = 65f; cornerShadowRemoval = 30f; edgeBias = 50f
                                    whiteLevel = 55f; darkLevel = 5f; colorRichness = 45f; warmthTune = 0f; clarityTune = 10f
                                },
                                "🌙 Dim Room" to {
                                    magicStrength = 80f; cornerShadowRemoval = 65f; edgeBias = 60f
                                    whiteLevel = 65f; darkLevel = 25f; colorRichness = 50f; denoiseTune = 25f; clarityTune = 25f
                                },
                                "💡 Desk Shadow" to {
                                    magicStrength = 90f; cornerShadowRemoval = 90f; edgeBias = 80f
                                    whiteLevel = 72f; darkLevel = 32f; colorRichness = 50f; clarityTune = 20f
                                },
                                "🏵️ Colored Form" to {
                                    magicStrength = 60f; cornerShadowRemoval = 45f; edgeBias = 50f
                                    whiteLevel = 50f; darkLevel = 10f; colorRichness = 75f; warmthTune = 0f
                                },
                                "💾 Save" to {
                                    prefs.edit()
                                        .putFloat("magic", magicStrength)
                                        .putFloat("corner", cornerShadowRemoval)
                                        .putFloat("white", whiteLevel)
                                        .putFloat("dark", darkLevel)
                                        .putFloat("color", colorRichness)
                                        .putFloat("warmth", warmthTune)
                                        .putFloat("clarity", clarityTune)
                                        .putFloat("denoise", denoiseTune)
                                        .apply()
                                    android.widget.Toast.makeText(studioCtx, "⭐ প্রিসেট সেভ হয়েছে!", android.widget.Toast.LENGTH_SHORT).show()
                                },
                                "⭐ My Preset" to {
                                    magicStrength = prefs.getFloat("magic", 75f)
                                    cornerShadowRemoval = prefs.getFloat("corner", 60f)
                                    whiteLevel = prefs.getFloat("white", 55f)
                                    darkLevel = prefs.getFloat("dark", 15f)
                                    colorRichness = prefs.getFloat("color", 45f)
                                    warmthTune = prefs.getFloat("warmth", 0f)
                                    clarityTune = prefs.getFloat("clarity", 0f)
                                    denoiseTune = prefs.getFloat("denoise", 0f)
                                }
                            )
                            items(profiles) { (label, applyProfile) ->
                                Text(
                                    text = label,
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .background(Color(0xFF0F172A), RoundedCornerShape(8.dp))
                                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(8.dp))
                                        .clickable { applyProfile() }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Row 1: Contrast & Ink Depth
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("কনট্রাস্ট (Contrast): ${String.format("%.1fx", fineContrast)}", color = Color.LightGray, fontSize = 10.sp)
                            Text("কালির গভীরতা (Ink): ${String.format("%.1fx", inkDepth)}", color = Color(0xFFF59E0B), fontSize = 10.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Slider(
                                value = fineContrast,
                                onValueChange = { fineContrast = it },
                                valueRange = 0.8f..2.0f,
                                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
                                modifier = Modifier.weight(1f).height(24.dp)
                            )
                            Slider(
                                value = inkDepth,
                                onValueChange = { inkDepth = it },
                                valueRange = 0.7f..2.2f,
                                colors = SliderDefaults.colors(thumbColor = Color(0xFFF59E0B), activeTrackColor = Color(0xFFF59E0B)),
                                modifier = Modifier.weight(1f).height(24.dp)
                            )
                        }

                        // Row 2: Brightness & Shadow Cleanser
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("উজ্জ্বলতা (Brightness): ${fineBrightness.toInt()}", color = Color(0xFF10B981), fontSize = 10.sp)
                            Text("শ্যাডো রিমুভার (Shadow): ${shadowCleanser.toInt()}", color = Color(0xFF38BDF8), fontSize = 10.sp)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Slider(
                                value = fineBrightness,
                                onValueChange = { fineBrightness = it },
                                valueRange = -35f..45f,
                                colors = SliderDefaults.colors(thumbColor = Color(0xFF10B981), activeTrackColor = Color(0xFF10B981)),
                                modifier = Modifier.weight(1f).height(24.dp)
                            )
                            Slider(
                                value = shadowCleanser,
                                onValueChange = { shadowCleanser = it },
                                valueRange = 0f..70f,
                                colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8)),
                                modifier = Modifier.weight(1f).height(24.dp)
                            )
                        }

                        // Row 2.4: Touch-to-Fix Spot Shadow Controls (when Spot Mode is ON or spots exist)
                        if (isSpotModeOn || touchSpots.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    listOf("Small" to 0.12f, "Medium" to 0.22f, "Large" to 0.34f).forEach { (rLabel, rVal) ->
                                        val selected = kotlin.math.abs(spotRadiusNorm - rVal) < 0.02f
                                        Text(
                                            text = rLabel,
                                            color = if (selected) Color.White else Color.Gray,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier
                                                .background(if (selected) Color(0xFF0284C7) else Color(0xFF0F172A), RoundedCornerShape(6.dp))
                                                .clickable { spotRadiusNorm = rVal }
                                                .padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (touchSpots.isNotEmpty()) {
                                        Text(
                                            text = "↩️ Undo",
                                            color = Color(0xFF38BDF8),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable { touchSpots = touchSpots.dropLast(1) }
                                        )
                                        Text(
                                            text = "🗑️ Clear (${touchSpots.size})",
                                            color = Color(0xFFEF4444),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable { touchSpots = emptyList() }
                                        )
                                    }
                                }
                            }
                            CompactStepSlider(
                                label = "স্পট লিফট (Spot Lift)",
                                value = spotLiftStrength,
                                valueRange = 0f..100f,
                                step = 10f,
                                accentColor = Color(0xFF38BDF8),
                                onValueChange = { spotLiftStrength = it }
                            )
                        }

                        // Row 2.45: Dedicated White, Dark, Color, Warmth, Clarity & Denoise with - / + & Smart Link
                        CompactStepSlider(
                            label = if (isSmartLinkOn) "সাদা (White) 🔗" else "সাদা (White)",
                            value = whiteLevel,
                            valueRange = 0f..100f,
                            step = 10f,
                            accentColor = Color(0xFFF8FAFC),
                            onValueChange = { applySmartLinkWhite(it) }
                        )
                        CompactStepSlider(
                            label = if (isSmartLinkOn) "কালো/ছায়া (Dark) 🔗" else "কালো/ছায়া (Dark)",
                            value = darkLevel,
                            valueRange = -100f..100f,
                            step = 15f,
                            accentColor = Color(0xFF94A3B8),
                            onValueChange = { applySmartLinkDark(it) }
                        )
                        CompactStepSlider(
                            label = "রঙ / স্পট কালার (Color)",
                            value = colorRichness,
                            valueRange = 0f..100f,
                            step = 10f,
                            accentColor = Color(0xFFEC4899),
                            onValueChange = { colorRichness = it }
                        )
                        CompactStepSlider(
                            label = "উষ্ণতা (Warmth / Tint)",
                            value = warmthTune,
                            valueRange = -50f..50f,
                            step = 10f,
                            accentColor = Color(0xFFFBBF24),
                            onValueChange = { warmthTune = it }
                        )
                        CompactStepSlider(
                            label = "স্বচ্ছতা (Clarity / Dehaze)",
                            value = clarityTune,
                            valueRange = 0f..100f,
                            step = 15f,
                            accentColor = Color(0xFF2DD4BF),
                            onValueChange = { clarityTune = it }
                        )
                        CompactStepSlider(
                            label = "নয়েজ কমানো (Denoise)",
                            value = denoiseTune,
                            valueRange = 0f..100f,
                            step = 15f,
                            accentColor = Color(0xFF818CF8),
                            onValueChange = { denoiseTune = it }
                        )
                        CompactStepSlider(
                            label = "সোজা করুন (Deskew°)",
                            value = deskewAngle,
                            valueRange = -15f..15f,
                            step = 1f,
                            accentColor = Color(0xFF38BDF8),
                            onValueChange = { deskewAngle = it }
                        )

                        // Row 2.5: Color-Safe Magic Strength, Corner Shadow & Highlights/Shadows with - / +
                        CompactStepSlider(
                            label = if (isSmartLinkOn) "ম্যাজিক (Magic 🔗)" else "ম্যাজিক (Magic)",
                            value = magicStrength,
                            valueRange = 0f..100f,
                            step = 10f,
                            accentColor = Color(0xFFA78BFA),
                            onValueChange = { applySmartLinkMagic(it) }
                        )
                        CompactStepSlider(
                            label = "কর্নার শ্যাডো (Corner Shadow)",
                            value = cornerShadowRemoval,
                            valueRange = 0f..100f,
                            step = 15f,
                            accentColor = Color(0xFF60A5FA),
                            onValueChange = { cornerShadowRemoval = it }
                        )
                        CompactStepSlider(
                            label = "হাইলাইট (Highlights)",
                            value = highlightsTune,
                            valueRange = -100f..100f,
                            step = 15f,
                            accentColor = Color(0xFFFDE68A),
                            onValueChange = { highlightsTune = it }
                        )
                        CompactStepSlider(
                            label = "শ্যাডো রিকভারি (Shadows)",
                            value = shadowsTune,
                            valueRange = -100f..100f,
                            step = 15f,
                            accentColor = Color(0xFF93C5FD),
                            onValueChange = { shadowsTune = it }
                        )

                        // Selective Ink Boost (Black / Blue / Red)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("কালি বুস্ট (Ink Pop):", color = Color.LightGray, fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf("none" to "All", "black" to "⚫ Black", "blue" to "🔵 Blue", "red" to "🔴 Red").forEach { (key, label) ->
                                    val sel = selectiveInkTarget == key
                                    Text(
                                        text = label,
                                        color = if (sel) Color.White else Color.Gray,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .background(if (sel) Color(0xFF3B82F6) else Color(0xFF0F172A), RoundedCornerShape(6.dp))
                                            .clickable {
                                                selectiveInkTarget = key
                                                if (key != "none" && selectiveInkBoost < 20f) selectiveInkBoost = 60f
                                            }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        if (selectiveInkTarget != "none") {
                            CompactStepSlider(
                                label = "সিলেক্টিভ বুস্ট (${selectiveInkTarget.uppercase()})",
                                value = selectiveInkBoost,
                                valueRange = 0f..100f,
                                step = 10f,
                                accentColor = Color(0xFF60A5FA),
                                onValueChange = { selectiveInkBoost = it }
                            )
                        }

                        // Row 3: Stamps & Signatures Pop
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("সিল ও সই এর রঙ (Stamps & Signatures)", color = Color.LightGray, fontSize = 10.sp)
                            Text("${String.format("%.1fx", stampColorPop)}", color = Color(0xFFEC4899), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = stampColorPop,
                            onValueChange = { stampColorPop = it },
                            valueRange = 0.6f..2.0f,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFFEC4899), activeTrackColor = Color(0xFFEC4899)),
                            modifier = Modifier.fillMaxWidth().height(24.dp)
                        )
                        // Row 4: Sharpness Boost + Paper Eraser + Official Stamp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("ধারালো লেখা (Sharpness): ${(sharpnessBoost * 100).toInt()}%", color = Color(0xFFFBBF24), fontSize = 10.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (paperEraserOn) "🧹 Paper Clean ON" else "🧹 Paper Clean",
                                    color = if (paperEraserOn) Color(0xFF10B981) else Color.Gray,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { paperEraserOn = !paperEraserOn }
                                )
                                Text(
                                    text = if (stampText.isBlank()) "🏵️ Stamp" else "🏵️ $stampText",
                                    color = if (stampText.isNotBlank()) Color(0xFFEF4444) else Color.Gray,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { showCustomStampDialog = true }
                                )
                                Text(
                                    text = if (signedStrokes.isEmpty()) "✍️ Sign" else "✍️ Signed",
                                    color = if (signedStrokes.isNotEmpty()) Color(0xFF38BDF8) else Color.Gray,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.clickable { showSignDialog = true }
                                )
                            }
                        }
                        if (signedStrokes.isNotEmpty()) {
                            CompactStepSlider(
                                label = "স্বাক্ষরের আকার (Sign Size)",
                                value = signScale * 100f,
                                valueRange = 50f..200f,
                                step = 15f,
                                accentColor = Color(0xFF38BDF8),
                                onValueChange = { signScale = (it / 100f).coerceIn(0.5f, 2.0f) }
                            )
                        }
                        if (stampText.isNotBlank()) {
                            CompactStepSlider(
                                label = "স্ট্যাম্প অপাসিটি (Opacity)",
                                value = stampAlpha,
                                valueRange = 60f..255f,
                                step = 20f,
                                accentColor = Color(0xFFEF4444),
                                onValueChange = { stampAlpha = it }
                            )
                            CompactStepSlider(
                                label = "স্ট্যাম্প কোণ (Angle°)",
                                value = stampAngle,
                                valueRange = -45f..45f,
                                step = 5f,
                                accentColor = Color(0xFFF59E0B),
                                onValueChange = { stampAngle = it }
                            )
                        }
                        if (showCustomStampDialog) {
                            AlertDialog(
                                onDismissRequest = { showCustomStampDialog = false },
                                containerColor = Color(0xFF141824),
                                title = { Text("Custom Stamp / Watermark", color = Color.White, fontWeight = FontWeight.Bold) },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = customStampInput,
                                            onValueChange = { customStampInput = it },
                                            label = { Text("Enter Stamp Text", fontSize = 11.sp) },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            listOf("VERIFIED", "COPY", "CLEAR").forEach { preset ->
                                                TextButton(onClick = {
                                                    stampText = if (preset == "CLEAR") "" else preset
                                                    showCustomStampDialog = false
                                                }) { Text(preset, fontSize = 10.sp, color = Color(0xFF38BDF8)) }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    if (pageCount > 1 && onApplyToAllPages != null) {
                            OutlinedButton(
                                enabled = !isExportingFullRes,
                                onClick = {
                                    isExportingFullRes = true
                                    coroutineScope.launch {
                                        val fullRes = withContext(Dispatchers.Default) {
                                            renderFilteredBitmap(sourceBitmap)
                                        }
                                        val paramsSnapshot = buildCurrentParams()
                                        isExportingFullRes = false
                                        onApplyToAllPages(paramsSnapshot, selectedFilter)
                                        onFilterApplied(fullRes, selectedFilter)
                                        onDismiss()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("📑 সব ($pageCount)", fontSize = 10.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(onClick = {
                                        stampText = customStampInput.trim().uppercase()
                                        showCustomStampDialog = false
                                    }) { Text("Apply") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { showCustomStampDialog = false }) { Text("Cancel", color = Color.Gray) }
                                }
                            )
                        }
                        if (showSignDialog) {
                            val currentStroke = remember { mutableStateListOf<androidx.compose.ui.geometry.Offset>() }
                            val tempStrokes = remember { mutableStateListOf<List<androidx.compose.ui.geometry.Offset>>().apply { addAll(signedStrokes) } }
                            AlertDialog(
                                onDismissRequest = { showSignDialog = false },
                                containerColor = Color(0xFF141824),
                                title = { Text("✍️ Draw E-Signature", color = Color.White, fontWeight = FontWeight.Bold) },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TextButton(onClick = { signInkColor = android.graphics.Color.rgb(15, 23, 42) }) {
                                                Text("⚫ Black Ink", color = Color.White, fontSize = 11.sp)
                                            }
                                            TextButton(onClick = { signInkColor = android.graphics.Color.rgb(29, 78, 216) }) {
                                                Text("🔵 Blue Ink", color = Color(0xFF38BDF8), fontSize = 11.sp)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(140.dp)
                                                .background(Color.White, RoundedCornerShape(10.dp))
                                                .pointerInput(Unit) {
                                                    detectDragGestures(
                                                        onDragStart = { pos -> currentStroke.clear(); currentStroke.add(pos) },
                                                        onDrag = { change, _ -> change.consume(); currentStroke.add(change.position) },
                                                        onDragEnd = {
                                                            if (currentStroke.isNotEmpty()) tempStrokes.add(currentStroke.toList())
                                                            currentStroke.clear()
                                                        }
                                                    )
                                                }
                                        ) {
                                            Canvas(modifier = Modifier.fillMaxSize()) {
                                                val drawCol = Color(signInkColor)
                                                (tempStrokes + listOf(currentStroke.toList())).forEach { stroke ->
                                                    for (i in 1 until stroke.size) {
                                                        drawLine(drawCol, stroke[i - 1], stroke[i], strokeWidth = 5f)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    if (pageCount > 1 && onApplyToAllPages != null) {
                            OutlinedButton(
                                enabled = !isExportingFullRes,
                                onClick = {
                                    isExportingFullRes = true
                                    coroutineScope.launch {
                                        val fullRes = withContext(Dispatchers.Default) {
                                            renderFilteredBitmap(sourceBitmap)
                                        }
                                        val paramsSnapshot = buildCurrentParams()
                                        isExportingFullRes = false
                                        onApplyToAllPages(paramsSnapshot, selectedFilter)
                                        onFilterApplied(fullRes, selectedFilter)
                                        onDismiss()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("📑 সব ($pageCount)", fontSize = 10.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                            }
                        }
                        Button(onClick = {
                                        signedStrokes = tempStrokes.toList()
                                        showSignDialog = false
                                    }) { Text("Apply Sign") }
                                },
                                dismissButton = {
                                    TextButton(onClick = {
                                        signedStrokes = emptyList()
                                        showSignDialog = false
                                    }) { Text("Clear", color = Color(0xFFEF4444)) }
                                }
                            )
                        }
                        Slider(
                            value = sharpnessBoost,
                            onValueChange = { sharpnessBoost = it },
                            valueRange = 0f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = Color(0xFFFBBF24), activeTrackColor = Color(0xFFFBBF24)),
                            modifier = Modifier.fillMaxWidth().height(22.dp)
                        )
                        Text("⬜ সাদা ভাব (Whiteness): ${(whitenessBoost * 100).toInt()}%", color = Color.White, fontSize = 10.sp)
                        Slider(
                            value = whitenessBoost,
                            onValueChange = { whitenessBoost = it },
                            valueRange = 0f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White),
                            modifier = Modifier.fillMaxWidth().height(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Iconic CamScanner Filter Bar with Live Image Thumbnails
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    items(filterPresets) { preset ->
                        val isSelected = selectedFilter == preset.key
                        val thumb = thumbBitmaps[preset.key]

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(74.dp)
                                .clickable { selectedFilter = preset.key }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFF1E293B))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) Color(0xFF10B981) else Color(0xFF334155),
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .padding(2.dp)
                            ) {
                                if (thumb != null) {
                                    Image(
                                        bitmap = thumb.asImageBitmap(),
                                        contentDescription = preset.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                }
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .background(Color(0xFF10B981), RoundedCornerShape(topStart = 6.dp))
                                            .padding(2.dp)
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = preset.name,
                                color = if (isSelected) Color(0xFF10B981) else Color.White,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun CompactStepSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.LightGray, fontSize = 10.sp)
            Text("${value.toInt()}", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .background(Color(0xFF1E293B), CircleShape)
                    .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape)
                    .clickable { onValueChange((value - step).coerceIn(valueRange.start, valueRange.endInclusive)) }
                    .padding(horizontal = 11.dp, vertical = 4.dp)
            ) {
                Text("−", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = valueRange,
                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
                modifier = Modifier.weight(1f).height(26.dp)
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .background(Color(0xFF1E293B), CircleShape)
                    .border(1.dp, accentColor.copy(alpha = 0.45f), CircleShape)
                    .clickable { onValueChange((value + step).coerceIn(valueRange.start, valueRange.endInclusive)) }
                    .padding(horizontal = 11.dp, vertical = 4.dp)
            ) {
                Text("+", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
