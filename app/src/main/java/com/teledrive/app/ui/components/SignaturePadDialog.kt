package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.DangerRed
import com.teledrive.app.ui.theme.SuccessGreen

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SignaturePadDialog(
    onDismiss: () -> Unit,
    onSignatureCaptured: (Bitmap) -> Unit
) {
    var paths by remember { mutableStateOf(listOf<androidx.compose.ui.graphics.Path>()) }
    var currentPath by remember { mutableStateOf<androidx.compose.ui.graphics.Path?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF1E293B),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("✍️ Draw Your Digital Signature", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Canvas Area for drawing signature
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .pointerInteropFilter { motionEvent ->
                            when (motionEvent.action) {
                                MotionEvent.ACTION_DOWN -> {
                                    val newP = androidx.compose.ui.graphics.Path().apply {
                                        moveTo(motionEvent.x, motionEvent.y)
                                    }
                                    currentPath = newP
                                    true
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    currentPath?.lineTo(motionEvent.x, motionEvent.y)
                                    paths = paths.toList() // trigger recomposition
                                    true
                                }
                                MotionEvent.ACTION_UP -> {
                                    currentPath?.let {
                                        paths = paths + it
                                    }
                                    currentPath = null
                                    true
                                }
                                else -> false
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        paths.forEach { p ->
                            drawPath(
                                path = p,
                                color = Color.Black,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f)
                            )
                        }
                        currentPath?.let { p ->
                            drawPath(
                                path = p,
                                color = Color.Black,
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 6f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = {
                            paths = emptyList()
                            currentPath = null
                        }
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear", color = DangerRed)
                    }

                    Button(
                        onClick = {
                            // Generate Bitmap from drawn paths
                            val bitmap = Bitmap.createBitmap(500, 250, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bitmap)
                            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.BLACK
                                strokeWidth = 8f
                                style = Paint.Style.STROKE
                            }
                            paths.forEach { p ->
                                canvas.drawPath(p.asAndroidPath(), paint)
                            }
                            onSignatureCaptured(bitmap)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(12.dp),
                        enabled = paths.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apply Signature")
                    }
                }
            }
        }
    }
}
