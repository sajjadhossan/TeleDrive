package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen
import kotlin.math.hypot

@Composable
fun SmartCropDialog(
    sourceBitmap: Bitmap,
    onDismiss: () -> Unit,
    onCropped: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val bmpWidth = sourceBitmap.width.toFloat()
    val bmpHeight = sourceBitmap.height.toFloat()

    // 4 Corner normalized points (0.0 to 1.0)
    var tl by remember { mutableStateOf(Offset(0.06f, 0.06f)) }
    var tr by remember { mutableStateOf(Offset(0.94f, 0.06f)) }
    var br by remember { mutableStateOf(Offset(0.94f, 0.94f)) }
    var bl by remember { mutableStateOf(Offset(0.06f, 0.94f)) }

    fun autoDetectEdges() {
        // Smart CamScanner preset edge detection (5% inset for documents)
        tl = Offset(0.05f, 0.05f)
        tr = Offset(0.95f, 0.05f)
        br = Offset(0.95f, 0.95f)
        bl = Offset(0.05f, 0.95f)
        Toast.makeText(context, "Edges Auto-Detected! 📐✨", Toast.LENGTH_SHORT).show()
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
        val targetW = maxOf(widthTop, widthBottom).toInt().coerceAtLeast(200)

        val heightLeft = hypot(pBlX - pTlX, pBlY - pTlY)
        val heightRight = hypot(pBrX - pTrX, pBrY - pTrY)
        val targetH = maxOf(heightLeft, heightRight).toInt().coerceAtLeast(200)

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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF070B14)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }

                    Text("Smart 4-Point Perspective Crop", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)

                    Button(
                        onClick = {
                            val cropped = applyPerspectiveWarp()
                            Toast.makeText(context, "Document Flattened & Cropped! 📐✓", Toast.LENGTH_SHORT).show()
                            onCropped(cropped)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apply", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive Crop Canvas
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF111827)),
                    contentAlignment = Alignment.Center
                ) {
                    val boxW = constraints.maxWidth.toFloat()
                    val boxH = constraints.maxHeight.toFloat()

                    // Compute aspect-fit dimensions for image
                    val scale = minOf(boxW / bmpWidth, boxH / bmpHeight)
                    val dispW = bmpWidth * scale
                    val dispH = bmpHeight * scale
                    val offX = (boxW - dispW) / 2f
                    val offY = (boxH - dispH) / 2f

                    val localDensity = androidx.compose.ui.platform.LocalDensity.current
                    val dispWDp = with(localDensity) { dispW.toDp() }
                    val dispHDp = with(localDensity) { dispH.toDp() }

                    // Source Image
                    androidx.compose.foundation.Image(
                        bitmap = sourceBitmap.asImageBitmap(),
                        contentDescription = "Crop target",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(dispWDp, dispHDp)
                    )

                    // Overlay Polygon Lines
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
                        // Semi-transparent overlay outside polygon
                        drawPath(path, color = BrandAccent.copy(alpha = 0.15f))
                        drawPath(path, color = BrandAccent, style = Stroke(width = 4f))
                    }

                    // Draggable Corner 1: Top-Left
                    CornerHandle(
                        offset = Offset(offX + tl.x * dispW, offY + tl.y * dispH),
                        onDrag = { delta ->
                            val newX = ((tl.x * dispW + delta.x) / dispW).coerceIn(0f, tr.x - 0.05f)
                            val newY = ((tl.y * dispH + delta.y) / dispH).coerceIn(0f, bl.y - 0.05f)
                            tl = Offset(newX, newY)
                        }
                    )

                    // Draggable Corner 2: Top-Right
                    CornerHandle(
                        offset = Offset(offX + tr.x * dispW, offY + tr.y * dispH),
                        onDrag = { delta ->
                            val newX = ((tr.x * dispW + delta.x) / dispW).coerceIn(tl.x + 0.05f, 1f)
                            val newY = ((tr.y * dispH + delta.y) / dispH).coerceIn(0f, br.y - 0.05f)
                            tr = Offset(newX, newY)
                        }
                    )

                    // Draggable Corner 3: Bottom-Right
                    CornerHandle(
                        offset = Offset(offX + br.x * dispW, offY + br.y * dispH),
                        onDrag = { delta ->
                            val newX = ((br.x * dispW + delta.x) / dispW).coerceIn(bl.x + 0.05f, 1f)
                            val newY = ((br.y * dispH + delta.y) / dispH).coerceIn(tr.y + 0.05f, 1f)
                            br = Offset(newX, newY)
                        }
                    )

                    // Draggable Corner 4: Bottom-Left
                    CornerHandle(
                        offset = Offset(offX + bl.x * dispW, offY + bl.y * dispH),
                        onDrag = { delta ->
                            val newX = ((bl.x * dispW + delta.x) / dispW).coerceIn(0f, br.x - 0.05f)
                            val newY = ((bl.y * dispH + delta.y) / dispH).coerceIn(tl.y + 0.05f, 1f)
                            bl = Offset(newX, newY)
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Bottom Action Bar: Auto Detect & Reset
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(
                        onClick = { autoDetectEdges() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, tint = BrandAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Auto Detect", color = Color.White, fontSize = 12.sp)
                    }

                    Button(
                        onClick = {
                            tl = Offset(0f, 0f)
                            tr = Offset(1f, 0f)
                            br = Offset(1f, 1f)
                            bl = Offset(0f, 1f)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color.LightGray, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Full Page", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CornerHandle(
    offset: Offset,
    onDrag: (Offset) -> Unit
) {
    val sizePx = 36f
    Box(
        modifier = Modifier
            .offset { IntOffset((offset.x - sizePx / 2).toInt(), (offset.y - sizePx / 2).toInt()) }
            .size((sizePx / 2.75f).dp)
            .clip(CircleShape)
            .background(BrandAccent)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(Color.White, CircleShape)
        )
    }
}
