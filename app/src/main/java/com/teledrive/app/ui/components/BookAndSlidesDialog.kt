package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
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

enum class SpecialScanMode(val title: String, val desc: String, val icon: String, val tint: Color) {
    BOOK("Book 2-Page Split", "খোলা বইয়ের ২ পৃষ্ঠা স্বয়ংক্রিয়ভাবে আলাদা করে ২ পেজ PDF বানায়", "📖", Color(0xFF06B6D4)),
    SLIDES("Slides Presentation", "প্রেজেন্টেশন স্ক্রিন বা স্লাইডের কি-স্টোন সোজা করে", "📽️", Color(0xFFF97316)),
    WHITEBOARD("Whiteboard Anti-Glare", "হোয়াইটবোর্ডের আলোর প্রতিফলন ও ছায়া মুছে স্পষ্ট লেখা ফুটিয়ে তোলে", "📋", Color(0xFF0EA5E9))
}

@Composable
fun BookAndSlidesDialog(
    initialMode: SpecialScanMode = SpecialScanMode.BOOK,
    onDismiss: () -> Unit,
    onSaved: (File) -> Unit = {}
) {
    val context = LocalContext.current
    var scanMode by remember { mutableStateOf(initialMode) }
    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var tempCameraFile by remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val cameraFile = tempCameraFile
        if (success && cameraFile != null) {
            val bmp = CamScannerEngine.loadBitmapFromFile(cameraFile)
            if (bmp != null) sourceBitmap = bmp
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = CamScannerEngine.loadBitmapFromUri(context, uri)
            if (bmp != null) sourceBitmap = bmp
        }
    }

    fun launchCamera() {
        val f = File(context.cacheDir, "spec_raw_${System.currentTimeMillis()}.jpg")
        tempCameraFile = f
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
        cameraLauncher.launch(uri)
    }

    LaunchedEffect(Unit) {
        launchCamera()
    }

    fun processSpecial(bmp: Bitmap): List<Bitmap> {
        return when (scanMode) {
            SpecialScanMode.BOOK -> {
                // Split vertically into Left Page and Right Page
                val halfW = bmp.width / 2
                val left = Bitmap.createBitmap(bmp, 0, 0, halfW, bmp.height)
                val right = Bitmap.createBitmap(bmp, halfW, 0, halfW, bmp.height)
                listOf(left, right)
            }
            SpecialScanMode.WHITEBOARD -> {
                // High contrast white paper + glare suppression
                val result = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(result)
                val cm = ColorMatrix(
                    floatArrayOf(
                        1.5f, 0f, 0f, 0f, 25f,
                        0f, 1.5f, 0f, 0f, 25f,
                        0f, 0f, 1.5f, 0f, 25f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
                canvas.drawBitmap(bmp, 0f, 0f, paint)
                listOf(result)
            }
            SpecialScanMode.SLIDES -> {
                // Slides sharpness boost
                val result = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(result)
                val cm = ColorMatrix(
                    floatArrayOf(
                        1.25f, 0f, 0f, 0f, 10f,
                        0f, 1.25f, 0f, 0f, 10f,
                        0f, 0f, 1.25f, 0f, 10f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = ColorMatrixColorFilter(cm) }
                canvas.drawBitmap(bmp, 0f, 0f, paint)
                listOf(result)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF0F172A)) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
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
                        text = "${scanMode.icon} ${scanMode.title}",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row {
                        IconButton(onClick = { launchCamera() }) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = "Camera", tint = scanMode.tint)
                        }
                        IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Gallery", tint = Color(0xFF38BDF8))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Mode Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpecialScanMode.values().forEach { m ->
                        val isSel = scanMode == m
                        Button(
                            onClick = { scanMode = m },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSel) m.tint else Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            Text("${m.icon} ${m.name}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Info banner
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(scanMode.icon, fontSize = 24.sp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(scanMode.desc, color = Color.LightGray, fontSize = 12.sp, lineHeight = 16.sp)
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
                    val bmp = sourceBitmap
                    if (bmp != null) {
                        val processed = remember(bmp, scanMode) { processSpecial(bmp) }
                        Image(
                            bitmap = processed.first().asImageBitmap(),
                            contentDescription = "Preview",
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                            contentScale = ContentScale.Fit
                        )
                        if (scanMode == SpecialScanMode.BOOK && processed.size > 1) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(12.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF06B6D4))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("২ পৃষ্ঠায় বিভক্ত করা হয়েছে (Page 1 & 2)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📸", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("ছবি তুলুন অথবা গ্যালারি থেকে সিলেক্ট করুন", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Save PDF
                Button(
                    onClick = {
                        val source = sourceBitmap
                        if (source == null) {
                            Toast.makeText(context, "আগে ছবি তুলুন", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val pages = processSpecial(source)
                        val root = CamScannerEngine.getScannerRootDir(context)
                        val outFile = File(root, "TeleScan_${scanMode.name}_${System.currentTimeMillis()}.pdf")
                        CamScannerEngine.compilePagesToPdf(pages, outFile)
                        Toast.makeText(context, "${scanMode.title} PDF সেভ হয়েছে! 📄✨", Toast.LENGTH_SHORT).show()
                        onSaved(outFile)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = scanMode.tint),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("PDF সেভ করুন (${if (scanMode == SpecialScanMode.BOOK) "২ পৃষ্ঠার PDF" else "১ পৃষ্ঠার PDF"})", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
