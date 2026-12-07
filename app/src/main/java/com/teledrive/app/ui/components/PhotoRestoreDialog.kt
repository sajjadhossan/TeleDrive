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
import com.teledrive.app.storage.CamScannerEngine
import java.io.File

@Composable
fun PhotoRestoreDialog(
    initialBitmap: Bitmap? = null,
    onDismiss: () -> Unit,
    onSaved: (File) -> Unit = {}
) {
    val context = LocalContext.current
    var sourceBitmap by remember { mutableStateOf(initialBitmap) }
    var contrastLevel by remember { mutableStateOf(1.3f) }
    var brightnessLevel by remember { mutableStateOf(15f) }
    var showOriginal by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = CamScannerEngine.loadBitmapFromUri(context, uri)
            if (bmp != null) sourceBitmap = bmp
        }
    }

    LaunchedEffect(Unit) {
        if (sourceBitmap == null) galleryLauncher.launch("image/*")
    }

    fun applyRestore(src: Bitmap, contrast: Float, brightness: Float): Bitmap {
        val result = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)

        // ColorMatrix for contrast and brightness
        val cm = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, brightness,
                0f, contrast, 0f, 0f, brightness,
                0f, 0f, contrast, 0f, brightness,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return result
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
                        text = "Restore Photo & Doc 🎨",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Pick Image", tint = Color(0xFF38BDF8))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Preview Box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = sourceBitmap
                    if (bmp != null) {
                        val displayBmp = if (showOriginal) bmp else remember(bmp, contrastLevel, brightnessLevel) {
                            applyRestore(bmp, contrastLevel, brightnessLevel)
                        }
                        Image(
                            bitmap = displayBmp.asImageBitmap(),
                            contentDescription = "Restored Photo Preview",
                            modifier = Modifier.fillMaxSize().padding(10.dp),
                            contentScale = ContentScale.Fit
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.6f))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(if (showOriginal) "আসল ছবি" else "রিস্টোর করা", color = Color.White, fontSize = 11.sp)
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🖼️", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("পুরোনো বা ঝাপসা ছবি সিলেক্ট করুন", color = Color.Gray, fontSize = 14.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Sliders
                Text("কন্ট্রাস্ট / শার্পনেস: ${(contrastLevel * 100).toInt()}%", color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.align(Alignment.Start))
                Slider(
                    value = contrastLevel,
                    onValueChange = { contrastLevel = it },
                    valueRange = 1.0f..2.5f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF10B981), activeTrackColor = Color(0xFF10B981))
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text("উজ্জ্বলতা / ব্রাইটনেস: ${brightnessLevel.toInt()}", color = Color.LightGray, fontSize = 12.sp, modifier = Modifier.align(Alignment.Start))
                Slider(
                    value = brightnessLevel,
                    onValueChange = { brightnessLevel = it },
                    valueRange = 0f..50f,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8))
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Hold to see original
                OutlinedButton(
                    onClick = { showOriginal = !showOriginal },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Compare, contentDescription = null, tint = Color.LightGray)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (showOriginal) "রিস্টোর ভিউ দেখুন" else "আগের ছবির সাথে তুলনা করুন", color = Color.LightGray, fontSize = 12.sp)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Save
                Button(
                    onClick = {
                        val bmp = sourceBitmap ?: run {
                            Toast.makeText(context, "আগে একটি ছবি বেছে নিন", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val restored = applyRestore(bmp, contrastLevel, brightnessLevel)
                        val root = CamScannerEngine.getScannerRootDir(context)
                        val outFile = File(root, "TeleScan_Restored_${System.currentTimeMillis()}.pdf")
                        CamScannerEngine.compilePagesToPdf(listOf(restored), outFile)
                        Toast.makeText(context, "রিস্টোর করা ডকুমেন্ট PDF হিসেবে সেভ হয়েছে! 🎨📄", Toast.LENGTH_SHORT).show()
                        onSaved(outFile)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("রিস্টোর করা ফাইল সংরক্ষণ করুন", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
