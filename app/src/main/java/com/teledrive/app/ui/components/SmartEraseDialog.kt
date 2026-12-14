package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.CamScannerEngine
import java.io.File

data class ErasePoint(val offset: Offset, val radius: Float)

@Composable
fun SmartEraseDialog(
    initialBitmap: Bitmap? = null,
    onDismiss: () -> Unit,
    onSaved: (File) -> Unit = {}
) {
    val context = LocalContext.current
    var sourceBitmap by remember { mutableStateOf(initialBitmap) }
    var brushRadius by remember { mutableStateOf(24f) }
    val strokeHistory = remember { mutableStateListOf<List<ErasePoint>>() }
    var currentStroke by remember { mutableStateOf(mutableListOf<ErasePoint>()) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = CamScannerEngine.loadBitmapFromUri(context, uri)
            if (bmp != null) {
                sourceBitmap = bmp
                strokeHistory.clear()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (sourceBitmap == null) {
            galleryLauncher.launch("image/*")
        }
    }

    fun renderErasedBitmap(): Bitmap? {
        val source = sourceBitmap ?: return null
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            style = Paint.Style.FILL
        }

        val scaleX = mutable.width.toFloat()
        val scaleY = mutable.height.toFloat()

        strokeHistory.forEach { stroke ->
            stroke.forEach { pt ->
                val realX = pt.offset.x * scaleX
                val realY = pt.offset.y * scaleY
                val realR = pt.radius * (scaleX / 400f)
                canvas.drawCircle(realX, realY, realR, paint)
            }
        }
        return mutable
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Text(
                        text = "Smart Erase & Marks Remover 🧹",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick Image", tint = Color(0xFF38BDF8))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Canvas Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center
                ) {
                    val srcBmp = sourceBitmap
                    if (srcBmp != null) {
                        var boxWidth by remember { mutableStateOf(1f) }
                        var boxHeight by remember { mutableStateOf(1f) }

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(brushRadius) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            val normPt = ErasePoint(
                                                Offset(offset.x / boxWidth, offset.y / boxHeight),
                                                brushRadius
                                            )
                                            currentStroke = mutableListOf(normPt)
                                        },
                                        onDrag = { change, _ ->
                                            val normPt = ErasePoint(
                                                Offset(change.position.x / boxWidth, change.position.y / boxHeight),
                                                brushRadius
                                            )
                                            currentStroke.add(normPt)
                                        },
                                        onDragEnd = {
                                            if (currentStroke.isNotEmpty()) {
                                                strokeHistory.add(currentStroke.toList())
                                                currentStroke = mutableListOf()
                                            }
                                        }
                                    )
                                }
                        ) {
                            boxWidth = size.width
                            boxHeight = size.height

                            // Draw original image scaled
                            drawImage(
                                image = srcBmp.asImageBitmap(),
                                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())
                            )

                            // Draw erasure strokes
                            strokeHistory.forEach { stroke ->
                                stroke.forEach { pt ->
                                    drawCircle(
                                        color = Color.White,
                                        radius = pt.radius,
                                        center = Offset(pt.offset.x * size.width, pt.offset.y * size.height)
                                    )
                                }
                            }
                            // Draw active stroke
                            currentStroke.forEach { pt ->
                                drawCircle(
                                    color = Color.White,
                                    radius = pt.radius,
                                    center = Offset(pt.offset.x * size.width, pt.offset.y * size.height)
                                )
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🧹", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("ছবি বা ডকুমেন্ট বেছে নিন", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Brush Size Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("ইরেজার সাইজ: ${brushRadius.toInt()}px", color = Color.LightGray, fontSize = 12.sp)
                    Row {
                        IconButton(
                            onClick = { if (strokeHistory.isNotEmpty()) strokeHistory.removeLast() },
                            enabled = strokeHistory.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.Undo, contentDescription = "Undo", tint = if (strokeHistory.isNotEmpty()) Color.White else Color.Gray)
                        }
                        IconButton(
                            onClick = { strokeHistory.clear() },
                            enabled = strokeHistory.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear", tint = if (strokeHistory.isNotEmpty()) Color(0xFFEF4444) else Color.Gray)
                        }
                    }
                }

                Slider(
                    value = brushRadius,
                    onValueChange = { brushRadius = it },
                    valueRange = 8f..60f,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFF10B981),
                        activeTrackColor = Color(0xFF10B981)
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Save button
                Button(
                    onClick = {
                        val finalBmp = renderErasedBitmap()
                        if (finalBmp == null) {
                            Toast.makeText(context, "আগে একটি ছবি বেছে নিন", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val root = CamScannerEngine.getScannerRootDir(context)
                        val outFile = File(root, "TeleScan_Cleaned_${System.currentTimeMillis()}.pdf")
                        CamScannerEngine.compilePagesToPdf(listOf(finalBmp), outFile)
                        Toast.makeText(context, "ডকুমেন্ট থেকে দাগ মুছে PDF সেভ হয়েছে! 🧹📄", Toast.LENGTH_SHORT).show()
                        onSaved(outFile)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("মুছে পরিষ্কার ডকুমেন্ট সংরক্ষণ করুন", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
