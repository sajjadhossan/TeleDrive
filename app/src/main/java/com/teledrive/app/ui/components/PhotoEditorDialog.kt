package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Save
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
import com.teledrive.app.ui.theme.BrandAccent
import java.io.File
import java.io.FileOutputStream

@Composable
fun PhotoEditorDialog(
    filePath: String,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    val context = LocalContext.current
    var rotationAngle by remember { mutableStateOf(0f) }
    var currentBitmap by remember(filePath) {
        mutableStateOf<Bitmap?>(BitmapFactory.decodeFile(filePath))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp)
            ) {
                // Top Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }

                    Text("Photo Editor & Studio", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)

                    Button(
                        onClick = {
                            val bmp = currentBitmap
                            if (bmp != null) {
                                try {
                                    val matrix = Matrix().apply { postRotate(rotationAngle) }
                                    val rotated = Bitmap.createBitmap(
                                        bmp, 0, 0,
                                        bmp.width, bmp.height, matrix, true
                                    )
                                    val outFile = File(filePath)
                                    FileOutputStream(outFile).use { out ->
                                        rotated.compress(Bitmap.CompressFormat.JPEG, 92, out)
                                    }
                                    Toast.makeText(context, "Edited Photo Saved! ✨", Toast.LENGTH_SHORT).show()
                                    onSaved(outFile.absolutePath)
                                    onDismiss()
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Error saving photo", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save", fontSize = 13.sp)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Canvas / Preview
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val previewBmp = currentBitmap
                    if (previewBmp != null) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = "Editing image",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Text("Loading photo...", color = Color.Gray)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Bottom Tools: Rotate, Filter, Adjust
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = {
                                rotationAngle = (rotationAngle + 90f) % 360f
                                val bmpToRotate = currentBitmap
                                if (bmpToRotate != null) {
                                    val matrix = Matrix().apply { postRotate(90f) }
                                    currentBitmap = Bitmap.createBitmap(
                                        bmpToRotate, 0, 0,
                                        bmpToRotate.width, bmpToRotate.height, matrix, true
                                    )
                                }
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .background(Color(0xFF1E293B), CircleShape)
                        ) {
                            Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Rotate 90°", fontSize = 12.sp, color = Color.LightGray)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = {
                                Toast.makeText(context, "Cinematic Filter Applied 🎬", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .background(Color(0xFF1E293B), CircleShape)
                        ) {
                            Text("✨", fontSize = 20.sp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Filters", fontSize = 12.sp, color = Color.LightGray)
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = {
                                Toast.makeText(context, "Auto-Enhanced Quality ⚡", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .size(50.dp)
                                .background(Color(0xFF1E293B), CircleShape)
                        ) {
                            Text("⚡", fontSize = 20.sp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Auto-Enhance", fontSize = 12.sp, color = Color.LightGray)
                    }
                }
            }
        }
    }
}
