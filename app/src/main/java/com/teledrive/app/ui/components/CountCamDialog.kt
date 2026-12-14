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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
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

data class CountMarker(val id: Int, val normalizedOffset: Offset)

@Composable
fun CountCamDialog(
    initialBitmap: Bitmap? = null,
    onDismiss: () -> Unit,
    onSaved: (File) -> Unit = {}
) {
    val context = LocalContext.current
    var sourceBitmap by remember { mutableStateOf(initialBitmap) }
    val markers = remember { mutableStateListOf<CountMarker>() }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = CamScannerEngine.loadBitmapFromUri(context, uri)
            if (bmp != null) {
                sourceBitmap = bmp
                markers.clear()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (sourceBitmap == null) galleryLauncher.launch("image/*")
    }

    fun renderCountedBitmap(): Bitmap? {
        val source = sourceBitmap ?: return null
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(220, 239, 68, 68) // Red pill
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = (mutable.width * 0.035f).coerceIn(24f, 54f)
            textAlign = Paint.Align.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }

        markers.forEach { m ->
            val realX = m.normalizedOffset.x * mutable.width
            val realY = m.normalizedOffset.y * mutable.height
            val r = (textPaint.textSize * 0.85f)
            canvas.drawCircle(realX, realY, r, circlePaint)
            canvas.drawText("${m.id}", realX, realY + (textPaint.textSize * 0.35f), textPaint)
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
                modifier = Modifier.fillMaxSize().padding(16.dp),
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
                        text = "CountCam Object Counter 🔢",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick Image", tint = Color(0xFF38BDF8))
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Stats Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("মোট গণনা: ", color = Color.LightGray, fontSize = 14.sp)
                        Text("${markers.size}", color = Color(0xFF10B981), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Text(" টি অবজেক্ট", color = Color.LightGray, fontSize = 14.sp)
                    }

                    Row {
                        IconButton(
                            onClick = { if (markers.isNotEmpty()) markers.removeLast() },
                            enabled = markers.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.Undo, contentDescription = "Undo", tint = if (markers.isNotEmpty()) Color.White else Color.Gray)
                        }
                        IconButton(
                            onClick = { markers.clear() },
                            enabled = markers.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear", tint = if (markers.isNotEmpty()) Color(0xFFEF4444) else Color.Gray)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Touch Canvas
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
                        var boxW by remember { mutableStateOf(1f) }
                        var boxH by remember { mutableStateOf(1f) }

                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTapGestures { tapOffset ->
                                        val norm = Offset(tapOffset.x / boxW, tapOffset.y / boxH)
                                        markers.add(CountMarker(markers.size + 1, norm))
                                    }
                                }
                        ) {
                            boxW = size.width
                            boxH = size.height

                            drawImage(
                                image = srcBmp.asImageBitmap(),
                                dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt())
                            )

                            markers.forEach { m ->
                                drawCircle(
                                    color = Color(0xFFEF4444),
                                    radius = 16f,
                                    center = Offset(m.normalizedOffset.x * size.width, m.normalizedOffset.y * size.height)
                                )
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🔢", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("ছবি বেছে নিয়ে আইটেমগুলোর ওপর ট্যাপ করুন", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Save
                Button(
                    onClick = {
                        val countedBmp = renderCountedBitmap()
                        if (countedBmp == null) {
                            Toast.makeText(context, "আগে ছবি বেছে নিন", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val root = CamScannerEngine.getScannerRootDir(context)
                        val outFile = File(root, "TeleScan_Count_${markers.size}_items_${System.currentTimeMillis()}.pdf")
                        CamScannerEngine.compilePagesToPdf(listOf(countedBmp), outFile)
                        Toast.makeText(context, "কাউন্ট করা ডকুমেন্ট সেভ হয়েছে! (মোট ${markers.size} টি) 🔢📄", Toast.LENGTH_SHORT).show()
                        onSaved(outFile)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("সংরক্ষণ করুন (মোট ${markers.size} টি আইটেম)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
