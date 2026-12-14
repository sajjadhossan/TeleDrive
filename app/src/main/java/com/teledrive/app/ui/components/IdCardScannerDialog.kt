package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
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
import com.teledrive.app.storage.AdvancedScannerFeatures
import com.teledrive.app.storage.CamScannerEngine
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen
import com.teledrive.app.ui.theme.SurfaceDark
import java.io.File

@Composable
fun IdCardScannerDialog(
    onDismiss: () -> Unit,
    onMergedCardReady: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    var frontBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var backBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var capturingSide by remember { mutableStateOf<String?>(null) } // "front" or "back"
    var tempPhotoFile by remember { mutableStateOf<File?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val photoFile = tempPhotoFile
        if (success && photoFile != null) {
            val bmp = CamScannerEngine.loadBitmapFromFile(photoFile)
            if (bmp != null) {
                if (capturingSide == "front") {
                    frontBitmap = bmp
                    Toast.makeText(context, "Front Side Captured in HD! 💳", Toast.LENGTH_SHORT).show()
                } else if (capturingSide == "back") {
                    backBitmap = bmp
                    Toast.makeText(context, "Back Side Captured in HD! 💳", Toast.LENGTH_SHORT).show()
                }
            }
        }
        capturingSide = null
    }

    fun launchCameraFor(side: String) {
        capturingSide = side
        val file = File(context.cacheDir, "id_card_${side}_${System.currentTimeMillis()}.jpg")
        tempPhotoFile = file
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        cameraLauncher.launch(uri)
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
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🆔 ID Card 2-in-1 Scanner", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text("Scan both sides of NID, Smart Card or License onto 1 single page with true HD clarity", fontSize = 12.sp, color = Color.Gray)

                Spacer(modifier = Modifier.height(20.dp))

                // Front Side Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            launchCameraFor("front")
                        },
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val frontPreview = frontBitmap
                        if (frontPreview != null) {
                            Image(
                                bitmap = frontPreview.asImageBitmap(),
                                contentDescription = "Front Side",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(6.dp)
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = BrandAccent, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Tap to Scan FRONT Side (HD) 🪪", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Back Side Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            launchCameraFor("back")
                        },
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark)
                ) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        val backPreview = backBitmap
                        if (backPreview != null) {
                            Image(
                                bitmap = backPreview.asImageBitmap(),
                                contentDescription = "Back Side",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(6.dp)
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Tap to Scan BACK Side (HD) 🪪", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Button(
                    onClick = {
                        val front = frontBitmap
                        val back = backBitmap
                        if (front != null && back != null) {
                            val merged = AdvancedScannerFeatures.mergeIdCardSides(front, back)
                            Toast.makeText(context, "ID Card Merged onto 1 Page! ✨", Toast.LENGTH_SHORT).show()
                            onMergedCardReady(merged)
                            onDismiss()
                        } else {
                            Toast.makeText(context, "Please capture both front and back sides", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                    shape = RoundedCornerShape(14.dp),
                    enabled = frontBitmap != null && backBitmap != null
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Merge Both Sides onto 1 Page", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
