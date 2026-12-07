package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.CamScannerEngine
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Authentic Flawless CamScanner 4-Corner Crop Dialog
 * Every corner moves independently with zero touch conflicts.
 */
@Composable
fun CamScannerEightPointCropDialog(
    sourceBitmap: Bitmap,
    onDismiss: () -> Unit,
    onCropped: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val bmpWidth = sourceBitmap.width.toFloat()
    val bmpHeight = sourceBitmap.height.toFloat()

    // 4 Corner Normalized Coordinates (0f to 1f)
    var tl by remember { mutableStateOf(Offset(0.04f, 0.04f)) }
    var tr by remember { mutableStateOf(Offset(0.96f, 0.04f)) }
    var br by remember { mutableStateOf(Offset(0.96f, 0.96f)) }
    var bl by remember { mutableStateOf(Offset(0.04f, 0.96f)) }

    // Magnifier Loupe states
    var activeMagnifierPoint by remember { mutableStateOf<Offset?>(null) }
    var activeMagnifierBmpOffset by remember { mutableStateOf<Offset?>(null) }

    fun autoDetectFull() {
        tl = Offset(0.02f, 0.02f)
        tr = Offset(0.98f, 0.02f)
        br = Offset(0.98f, 0.98f)
        bl = Offset(0.02f, 0.98f)
    }

    fun applyAspectFormat(aspectRatio: Float?) {
        if (aspectRatio == null) {
            autoDetectFull()
            return
        }
        val imgRatio = bmpWidth / bmpHeight
        if (aspectRatio > imgRatio) {
            val targetH = (bmpWidth / aspectRatio) / bmpHeight
            val marginY = ((1f - targetH) / 2f).coerceIn(0.02f, 0.45f)
            tl = Offset(0.04f, marginY)
            tr = Offset(0.96f, marginY)
            br = Offset(0.96f, 1f - marginY)
            bl = Offset(0.04f, 1f - marginY)
        } else {
            val targetW = (bmpHeight * aspectRatio) / bmpWidth
            val marginX = ((1f - targetW) / 2f).coerceIn(0.02f, 0.45f)
            tl = Offset(marginX, 0.04f)
            tr = Offset(1f - marginX, 0.04f)
            br = Offset(1f - marginX, 0.96f)
            bl = Offset(marginX, 0.96f)
        }
    }

    fun autoDetectSmart() {
        try {
            val detected = CamScannerEngine.detectDocumentCorners(sourceBitmap)
            tl = detected.tl
            tr = detected.tr
            br = detected.br
            bl = detected.bl
        } catch (_: Exception) {
            autoDetectFull()
        }
    }

    fun applyPerspectiveWarp(): Bitmap {
        val pTlX = tl.x * bmpWidth
        val pTlY = tl.y * bmpHeight
        val pTrX = tr.x * bmpWidth
        val pTrY = tr.y * bmpHeight
        val pBrX = br.x * bmpWidth
        val pBrY = br.y * bmpHeight
        val pBlX = bl.x * bmpWidth
        val pBlY = bl.y * bmpHeight

        val widthTop = hypot(pTrX - pTlX, pTrY - pTlY)
        val widthBottom = hypot(pBrX - pBlX, pBrY - pBlY)
        var targetW = maxOf(widthTop, widthBottom).toInt().coerceAtLeast(300)

        val heightLeft = hypot(pBlX - pTlX, pBlY - pTlY)
        val heightRight = hypot(pBrX - pTrX, pBrY - pTrY)
        var targetH = maxOf(heightLeft, heightRight).toInt().coerceAtLeast(300)

        val naturalRatio = bmpHeight / bmpWidth.coerceAtLeast(1f)
        val currentCropRatio = targetH.toFloat() / targetW.toFloat().coerceAtLeast(1f)
        if (Math.abs(currentCropRatio - naturalRatio) > 0.85f && naturalRatio > 1.3f) {
            targetH = (targetW * naturalRatio).toInt()
        }

        val src = floatArrayOf(
            pTlX, pTlY,
            pTrX, pTrY,
            pBrX, pBrY,
            pBlX, pBlY
        )
        val dst = floatArrayOf(
            0f, 0f,
            targetW.toFloat(), 0f,
            targetW.toFloat(), targetH.toFloat(),
            0f, targetH.toFloat()
        )

        val matrix = Matrix()
        matrix.setPolyToPoly(src, 0, dst, 0, 4)

        val resultBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(resultBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(sourceBitmap, matrix, paint)
        return resultBitmap
    }

    LaunchedEffect(Unit) {
        autoDetectSmart()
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

                // Top Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.background(Color(0xFF1E293B), CircleShape)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "ক্রপ ও পারসপেক্টিভ অ্যাডজাস্ট",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            "যে কোনো কোণা টেনে সোজা করুন",
                            color = Color.Gray,
                            fontSize = 11.sp
                        )
                    }

                    Button(
                        onClick = {
                            val warped = applyPerspectiveWarp()
                            onCropped(warped)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("পরবর্তী ➔", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 13.sp)
                    }
                }

                // Main Interactive Canvas
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    val boxW = constraints.maxWidth.toFloat()
                    val boxH = constraints.maxHeight.toFloat()

                    val scale = minOf(boxW / bmpWidth, boxH / bmpHeight)
                    val dispW = bmpWidth * scale
                    val dispH = bmpHeight * scale
                    val offX = (boxW - dispW) / 2f
                    val offY = (boxH - dispH) / 2f

                    val density = LocalDensity.current
                    val dispWDp = with(density) { dispW.toDp() }
                    val dispHDp = with(density) { dispH.toDp() }

                    // Source Image
                    Image(
                        bitmap = sourceBitmap.asImageBitmap(),
                        contentDescription = "Document to crop",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(dispWDp, dispHDp)
                    )

                    // Polygon Boundary & Crosshair Lines
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ptTl = Offset(offX + tl.x * dispW, offY + tl.y * dispH)
                        val ptTr = Offset(offX + tr.x * dispW, offY + tr.y * dispH)
                        val ptBr = Offset(offX + br.x * dispW, offY + br.y * dispH)
                        val ptBl = Offset(offX + bl.x * dispW, offY + bl.y * dispH)

                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(ptTl.x, ptTl.y)
                            lineTo(ptTr.x, ptTr.y)
                            lineTo(ptBr.x, ptBr.y)
                            lineTo(ptBl.x, ptBl.y)
                            close()
                        }

                        // Shaded area
                        drawPath(path, color = Color(0xFF10B981).copy(alpha = 0.12f))
                        drawPath(path, color = Color(0xFF10B981), style = Stroke(width = 4f))

                        // Grid Lines
                        drawLine(
                            color = Color(0xFF10B981).copy(alpha = 0.35f),
                            start = Offset(ptTl.x + (ptTr.x - ptTl.x) * 0.33f, ptTl.y + (ptTr.y - ptTl.y) * 0.33f),
                            end = Offset(ptBl.x + (ptBr.x - ptBl.x) * 0.33f, ptBl.y + (ptBr.y - ptBl.y) * 0.33f),
                            strokeWidth = 1.5f
                        )
                        drawLine(
                            color = Color(0xFF10B981).copy(alpha = 0.35f),
                            start = Offset(ptTl.x + (ptTr.x - ptTl.x) * 0.66f, ptTl.y + (ptTr.y - ptTl.y) * 0.66f),
                            end = Offset(ptBl.x + (ptBr.x - ptBl.x) * 0.66f, ptBl.y + (ptBr.y - ptBl.y) * 0.66f),
                            strokeWidth = 1.5f
                        )
                    }

                    // 4 Individual Corner Handles - Each with its own independent drag detector
                    // 1. Top-Left Corner Handle
                    CamScannerHandle(
                        coord = tl,
                        offX = offX,
                        offY = offY,
                        dispW = dispW,
                        dispH = dispH,
                        cornerType = "TL",
                        onDrag = { dx, dy ->
                            val nx = (tl.x + dx / dispW).coerceIn(0f, 1f)
                            val ny = (tl.y + dy / dispH).coerceIn(0f, 1f)
                            tl = Offset(nx, ny)
                            activeMagnifierPoint = Offset(offX + nx * dispW, offY + ny * dispH)
                            activeMagnifierBmpOffset = Offset(nx * bmpWidth, ny * bmpHeight)
                        },
                        onDragEnd = { activeMagnifierPoint = null }
                    )

                    // 2. Top-Right Corner Handle
                    CamScannerHandle(
                        coord = tr,
                        offX = offX,
                        offY = offY,
                        dispW = dispW,
                        dispH = dispH,
                        cornerType = "TR",
                        onDrag = { dx, dy ->
                            val nx = (tr.x + dx / dispW).coerceIn(0f, 1f)
                            val ny = (tr.y + dy / dispH).coerceIn(0f, 1f)
                            tr = Offset(nx, ny)
                            activeMagnifierPoint = Offset(offX + nx * dispW, offY + ny * dispH)
                            activeMagnifierBmpOffset = Offset(nx * bmpWidth, ny * bmpHeight)
                        },
                        onDragEnd = { activeMagnifierPoint = null }
                    )

                    // 3. Bottom-Right Corner Handle
                    CamScannerHandle(
                        coord = br,
                        offX = offX,
                        offY = offY,
                        dispW = dispW,
                        dispH = dispH,
                        cornerType = "BR",
                        onDrag = { dx, dy ->
                            val nx = (br.x + dx / dispW).coerceIn(0f, 1f)
                            val ny = (br.y + dy / dispH).coerceIn(0f, 1f)
                            br = Offset(nx, ny)
                            activeMagnifierPoint = Offset(offX + nx * dispW, offY + ny * dispH)
                            activeMagnifierBmpOffset = Offset(nx * bmpWidth, ny * bmpHeight)
                        },
                        onDragEnd = { activeMagnifierPoint = null }
                    )

                    // 4. Bottom-Left Corner Handle
                    CamScannerHandle(
                        coord = bl,
                        offX = offX,
                        offY = offY,
                        dispW = dispW,
                        dispH = dispH,
                        cornerType = "BL",
                        onDrag = { dx, dy ->
                            val nx = (bl.x + dx / dispW).coerceIn(0f, 1f)
                            val ny = (bl.y + dy / dispH).coerceIn(0f, 1f)
                            bl = Offset(nx, ny)
                            activeMagnifierPoint = Offset(offX + nx * dispW, offY + ny * dispH)
                            activeMagnifierBmpOffset = Offset(nx * bmpWidth, ny * bmpHeight)
                        },
                        onDragEnd = { activeMagnifierPoint = null }
                    )

                    // Magnifier Loupe
                    activeMagnifierPoint?.let { pt ->
                        val loupeSize = 88.dp
                        val loupeSizePx = with(density) { loupeSize.toPx() }
                        val loupeX = (pt.x - loupeSizePx / 2f).coerceIn(10f, boxW - loupeSizePx - 10f)
                        val loupeY = (pt.y - loupeSizePx - 20f).coerceAtLeast(10f)

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .offset { IntOffset(loupeX.roundToInt(), loupeY.roundToInt()) }
                                .size(loupeSize)
                                .clip(CircleShape)
                                .background(Color.White)
                                .border(3.dp, Color(0xFF10B981), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            activeMagnifierBmpOffset?.let { bmpPt ->
                                val cropRadius = 80
                                val x0 = (bmpPt.x - cropRadius).toInt().coerceIn(0, (sourceBitmap.width - cropRadius * 2).coerceAtLeast(0))
                                val y0 = (bmpPt.y - cropRadius).toInt().coerceIn(0, (sourceBitmap.height - cropRadius * 2).coerceAtLeast(0))
                                val zoomBmp = Bitmap.createBitmap(sourceBitmap, x0, y0, (cropRadius * 2).coerceAtMost(sourceBitmap.width), (cropRadius * 2).coerceAtMost(sourceBitmap.height))

                                Image(
                                    bitmap = zoomBmp.asImageBitmap(),
                                    contentDescription = "Magnifier Loupe",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawLine(Color.Red, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = 2f)
                                drawLine(Color.Red, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 2f)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Aspect Formats Row (অটো, A4, লম্বা, চওড়া, বর্গ, পুরো পেজ)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val formats = listOf(
                        Triple("অটো", null, "✨"),
                        Triple("A4", 210f / 297f, "📄"),
                        Triple("লম্বা (3:4)", 3f / 4f, "📱"),
                        Triple("চওড়া (4:3)", 4f / 3f, "🖥️"),
                        Triple("বর্গ (1:1)", 1f, "⏹️"),
                        Triple("পুরো পেজ", null, "🔲")
                    )

                    var selectedFormatName by remember { mutableStateOf("অটো") }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(formats) { (name, ratio, icon) ->
                            val isSel = selectedFormatName == name
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSel) Color(0xFF10B981) else Color(0xFF1E293B),
                                modifier = Modifier.clickable {
                                    selectedFormatName = name
                                    if (name == "অটো") autoDetectSmart()
                                    else if (name == "পুরো পেজ") autoDetectFull()
                                    else applyAspectFormat(ratio)
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(icon, fontSize = 12.sp)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = name,
                                        color = if (isSel) Color.White else Color.LightGray,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Tools Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { autoDetectSmart() }
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = "Auto Detect", tint = Color(0xFF10B981), modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("অটো ক্রপ", color = Color.White, fontSize = 11.sp)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { autoDetectFull() }
                    ) {
                        Icon(Icons.Rounded.CropFree, contentDescription = "Full Page", tint = Color.LightGray, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("পুরো পেজ", color = Color.White, fontSize = 11.sp)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            val matrix = Matrix().apply { postRotate(90f) }
                            val rotated = Bitmap.createBitmap(sourceBitmap, 0, 0, sourceBitmap.width, sourceBitmap.height, matrix, true)
                            onCropped(rotated)
                            onDismiss()
                        }
                    ) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate", tint = Color.LightGray, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("ঘোরান", color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

/**
 * Clean CamScanner Corner Handle with "L" shape
 */
@Composable
private fun BoxScope.CamScannerHandle(
    coord: Offset,
    offX: Float,
    offY: Float,
    dispW: Float,
    dispH: Float,
    cornerType: String,
    onDrag: (Float, Float) -> Unit,
    onDragEnd: () -> Unit
) {
    val density = LocalDensity.current
    val touchRadiusDp = 44.dp
    val touchRadiusPx = with(density) { touchRadiusDp.toPx() }

    val posX = offX + coord.x * dispW
    val posY = offY + coord.y * dispH

    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    Box(
        modifier = Modifier
            .align(Alignment.TopStart)
            .offset {
                IntOffset(
                    (posX - touchRadiusPx).roundToInt(),
                    (posY - touchRadiusPx).roundToInt()
                )
            }
            .size(touchRadiusDp * 2)
            .pointerInput(cornerType) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDrag(dragAmount.x, dragAmount.y)
                    },
                    onDragEnd = {
                        currentOnDragEnd()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(36.dp)) {
            val stroke = 4.5.dp.toPx()
            val armLen = 22.dp.toPx()
            val w = size.width
            val h = size.height
            val bracketColor = Color(0xFF10B981)

            when (cornerType) {
                "TL" -> {
                    drawLine(bracketColor, Offset(0f, 0f), Offset(armLen, 0f), strokeWidth = stroke)
                    drawLine(bracketColor, Offset(0f, 0f), Offset(0f, armLen), strokeWidth = stroke)
                    drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(0f, 0f))
                    drawCircle(bracketColor, radius = 3.dp.toPx(), center = Offset(0f, 0f))
                }
                "TR" -> {
                    drawLine(bracketColor, Offset(w, 0f), Offset(w - armLen, 0f), strokeWidth = stroke)
                    drawLine(bracketColor, Offset(w, 0f), Offset(w, armLen), strokeWidth = stroke)
                    drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(w, 0f))
                    drawCircle(bracketColor, radius = 3.dp.toPx(), center = Offset(w, 0f))
                }
                "BR" -> {
                    drawLine(bracketColor, Offset(w, h), Offset(w - armLen, h), strokeWidth = stroke)
                    drawLine(bracketColor, Offset(w, h), Offset(w, h - armLen), strokeWidth = stroke)
                    drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(w, h))
                    drawCircle(bracketColor, radius = 3.dp.toPx(), center = Offset(w, h))
                }
                "BL" -> {
                    drawLine(bracketColor, Offset(0f, h), Offset(armLen, h), strokeWidth = stroke)
                    drawLine(bracketColor, Offset(0f, h), Offset(0f, h - armLen), strokeWidth = stroke)
                    drawCircle(Color.White, radius = 5.dp.toPx(), center = Offset(0f, h))
                    drawCircle(bracketColor, radius = 3.dp.toPx(), center = Offset(0f, h))
                }
            }
        }
    }
}
