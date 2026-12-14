package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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

enum class IdPhotoSize(val label: String, val aspectWidth: Int, val aspectHeight: Int) {
    PASSPORT("Passport (2x2 in)", 1, 1),
    VISA("Visa (35x45 mm)", 35, 45),
    STAMP("Stamp Size", 20, 25)
}

@Composable
fun IdPhotoMakerDialog(
    onDismiss: () -> Unit,
    onSaved: (File) -> Unit = {}
) {
    val context = LocalContext.current
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedSize by remember { mutableStateOf(IdPhotoSize.PASSPORT) }
    var selectedBgColor by remember { mutableStateOf(android.graphics.Color.WHITE) }
    var makeSheet by remember { mutableStateOf(true) }
    var tempCameraFile by remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val cameraFile = tempCameraFile
        if (success && cameraFile != null) {
            val bmp = CamScannerEngine.loadBitmapFromFile(cameraFile)
            if (bmp != null) currentBitmap = bmp
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = CamScannerEngine.loadBitmapFromUri(context, uri)
            if (bmp != null) currentBitmap = bmp
        }
    }

    fun launchCamera() {
        val f = File(context.cacheDir, "id_raw_${System.currentTimeMillis()}.jpg")
        tempCameraFile = f
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        cameraLauncher.launch(uri)
    }

    LaunchedEffect(Unit) {
        galleryLauncher.launch("image/*")
    }

    fun cropToIdSize(src: Bitmap, size: IdPhotoSize): Bitmap {
        val targetAspect = size.aspectWidth.toFloat() / size.aspectHeight.toFloat()
        val srcAspect = src.width.toFloat() / src.height.toFloat()

        var cropW = src.width
        var cropH = src.height

        if (srcAspect > targetAspect) {
            cropW = (src.height * targetAspect).toInt()
        } else {
            cropH = (src.width / targetAspect).toInt()
        }

        val startX = (src.width - cropW) / 2
        val startY = (src.height - cropH) / 2

        val cropped = Bitmap.createBitmap(src, startX, startY, cropW, cropH)
        val scaled = Bitmap.createScaledBitmap(cropped, 600, (600 / targetAspect).toInt(), true)

        // Apply clean border
        val result = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(selectedBgColor)
        canvas.drawBitmap(scaled, 0f, 0f, null)

        val borderPaint = Paint().apply {
            color = android.graphics.Color.LTGRAY
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRect(0f, 0f, result.width.toFloat(), result.height.toFloat(), borderPaint)
        return result
    }

    fun createPrintableSheet(singlePhoto: Bitmap): Bitmap {
        // Create 4x6 inch standard photo sheet (1200 x 1800 px) with 6 or 8 photos
        val sheetW = 1200
        val sheetH = 1800
        val sheet = Bitmap.createBitmap(sheetW, sheetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(android.graphics.Color.WHITE)

        val cols = 2
        val rows = 3
        val photoW = 500
        val photoH = (photoW / (singlePhoto.width.toFloat() / singlePhoto.height.toFloat())).toInt()

        val gapX = (sheetW - (cols * photoW)) / (cols + 1)
        val gapY = (sheetH - (rows * photoH)) / (rows + 1)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val x = gapX + c * (photoW + gapX)
                val y = gapY + r * (photoH + gapY)
                val destRect = Rect(x, y, x + photoW, y + photoH)
                canvas.drawBitmap(singlePhoto, null, destRect, paint)
            }
        }

        return sheet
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
                        text = "ID Photo Maker 👤",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        IconButton(onClick = { launchCamera() }) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Camera", tint = Color(0xFF10B981))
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
                        .height(300.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = currentBitmap
                    if (bmp != null) {
                        val singlePhoto = remember(bmp, selectedSize, selectedBgColor) {
                            cropToIdSize(bmp, selectedSize)
                        }
                        val displayBmp = if (makeSheet) {
                            remember(singlePhoto) { createPrintableSheet(singlePhoto) }
                        } else singlePhoto

                        Image(
                            bitmap = displayBmp.asImageBitmap(),
                            contentDescription = "ID Photo Preview",
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("👤", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("গ্যালারি বা ক্যামেরা থেকে ছবি বেছে নিন", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Size Selector
                Text("সাইজ নির্বাচন করুন:", color = Color.LightGray, fontSize = 13.sp, modifier = Modifier.align(Alignment.Start))
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IdPhotoSize.values().forEach { size ->
                        val isSelected = selectedSize == size
                        Button(
                            onClick = { selectedSize = size },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) Color(0xFF10B981) else Color(0xFF26282E)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(size.label, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Print Sheet Switch
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("প্রিন্টেবল ৬-ছবির শিট (Print Sheet)", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("এক পৃষ্ঠায় ৬টি পাসপোর্ট ছবি তৈরি হবে", color = Color.Gray, fontSize = 11.sp)
                    }
                    Switch(
                        checked = makeSheet,
                        onCheckedChange = { makeSheet = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF10B981))
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = {
                            val bmp = currentBitmap ?: run {
                                Toast.makeText(context, "আগে একটি ছবি বেছে নিন", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val singlePhoto = cropToIdSize(bmp, selectedSize)
                            val finalBmp = if (makeSheet) createPrintableSheet(singlePhoto) else singlePhoto
                            val root = CamScannerEngine.getScannerRootDir(context)
                            val outFile = File(root, "TeleScan_IDPhoto_${System.currentTimeMillis()}.pdf")
                            CamScannerEngine.compilePagesToPdf(listOf(finalBmp), outFile)
                            Toast.makeText(context, "আইডি ছবি PDF আকারে সেভ হয়েছে! 👤📄", Toast.LENGTH_SHORT).show()
                            onSaved(outFile)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(50.dp)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("সংরক্ষণ", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            val bmp = currentBitmap ?: run {
                                Toast.makeText(context, "আগে একটি ছবি বেছে নিন", Toast.LENGTH_SHORT).show()
                                return@OutlinedButton
                            }
                            val singlePhoto = cropToIdSize(bmp, selectedSize)
                            val finalBmp = if (makeSheet) createPrintableSheet(singlePhoto) else singlePhoto
                            PrintManagerHelper.printBitmap(context, finalBmp, "TeleScan_ID_Photo")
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
