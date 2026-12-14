package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.teledrive.app.storage.CamScannerEngine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TimestampCameraDialog(
    onDismiss: () -> Unit,
    onSaved: (File) -> Unit = {}
) {
    val context = LocalContext.current
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var locationText by remember { mutableStateOf("TeleScan Verified • Dhaka, BD") }
    var noteText by remember { mutableStateOf("Official Record") }
    var tempCameraFile by remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val cameraFile = tempCameraFile
        if (success && cameraFile != null) {
            val bmp = CamScannerEngine.loadBitmapFromFile(cameraFile)
            if (bmp != null) {
                currentBitmap = bmp
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = CamScannerEngine.loadBitmapFromUri(context, uri)
            if (bmp != null) {
                currentBitmap = bmp
            }
        }
    }

    fun launchCamera() {
        val f = File(context.cacheDir, "ts_raw_${System.currentTimeMillis()}.jpg")
        tempCameraFile = f
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        cameraLauncher.launch(uri)
    }

    LaunchedEffect(Unit) {
        launchCamera()
    }

    fun applyTimestamp(source: Bitmap): Bitmap {
        val mutable = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutable)

        val timeStr = SimpleDateFormat("yyyy-MM-dd  HH:mm:ss", Locale.getDefault()).format(Date())
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = (mutable.height * 0.024f).coerceIn(24f, 64f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(220, 255, 255, 255)
            textSize = (mutable.height * 0.018f).coerceIn(18f, 48f)
            typeface = android.graphics.Typeface.DEFAULT
        }

        val padding = 24f
        val lineHeight = textPaint.textSize * 1.35f
        val totalHeight = (lineHeight * 3) + (padding * 2)
        val boxWidth = (mutable.width * 0.65f).coerceAtLeast(400f)

        val left = padding
        val bottom = mutable.height - padding
        val top = bottom - totalHeight
        val right = left + boxWidth

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(170, 15, 23, 42) // Dark translucent slate
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(200, 16, 185, 129) // Emerald accent line
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }

        canvas.drawRoundRect(RectF(left, top, right, bottom), 16f, 16f, bgPaint)
        canvas.drawRoundRect(RectF(left, top, right, bottom), 16f, 16f, borderPaint)

        var y = top + padding + textPaint.textSize
        canvas.drawText("🕒 $timeStr", left + padding, y, textPaint)
        y += lineHeight
        canvas.drawText("📍 $locationText", left + padding, y, subTextPaint)
        y += lineHeight
        canvas.drawText("🏷️ $noteText", left + padding, y, subTextPaint)

        return mutable
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A)),
            color = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Text(
                        text = "Timestamp Camera 🕒",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        IconButton(onClick = { launchCamera() }) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Retake", tint = Color(0xFF10B981))
                        }
                        IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Gallery", tint = Color(0xFF38BDF8))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Preview Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center
                ) {
                    val previewSource = currentBitmap
                    if (previewSource != null) {
                        val previewBmp = remember(previewSource, locationText, noteText) {
                            applyTimestamp(previewSource)
                        }
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = "Timestamp Preview",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📸", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("ছবি তুলুন অথবা গ্যালারি থেকে নিন", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Stamp Customization Fields
                OutlinedTextField(
                    value = locationText,
                    onValueChange = { locationText = it },
                    label = { Text("লোকেশন / জিপিএস ট্যাগ") },
                    leadingIcon = { Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = Color(0xFF10B981)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF10B981),
                        unfocusedBorderColor = Color.Gray
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("নোট / স্ট্যাম্প শিরোনাম") },
                    leadingIcon = { Icon(Icons.Rounded.EditNote, contentDescription = null, tint = Color(0xFF38BDF8)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color.Gray
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Save buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            val bmpToStampPdf = currentBitmap
                            if (bmpToStampPdf == null) {
                                Toast.makeText(context, "আগে ছবি তুলুন", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val stamped = applyTimestamp(bmpToStampPdf)
                            val root = CamScannerEngine.getScannerRootDir(context)
                            val outFile = File(root, "TeleScan_Timestamp_${System.currentTimeMillis()}.pdf")
                            CamScannerEngine.compilePagesToPdf(listOf(stamped), outFile)
                            Toast.makeText(context, "টাইমস্ট্যাম্প PDF সেভ হয়েছে! 🕒📄", Toast.LENGTH_SHORT).show()
                            onSaved(outFile)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("PDF সংরক্ষণ", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            val bmpToStampImg = currentBitmap
                            if (bmpToStampImg == null) {
                                Toast.makeText(context, "আগে ছবি তুলুন", Toast.LENGTH_SHORT).show()
                                return@OutlinedButton
                            }
                            val stamped = applyTimestamp(bmpToStampImg)
                            PrintManagerHelper.printBitmap(context, stamped, "TeleScan_Timestamp")
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, tint = Color(0xFF38BDF8))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("প্রিন্ট করুন", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
