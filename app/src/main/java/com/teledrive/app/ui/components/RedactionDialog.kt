package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen

data class RedactionBox(
    val id: String = java.util.UUID.randomUUID().toString(),
    var x: Float, // normalized 0..1
    var y: Float,
    var width: Float = 0.35f,
    var height: Float = 0.05f
)

@Composable
fun RedactionDialog(
    sourceBitmap: Bitmap,
    onDismiss: () -> Unit,
    onRedacted: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val bmpWidth = sourceBitmap.width.toFloat()
    val bmpHeight = sourceBitmap.height.toFloat()

    val redactionBoxes = remember {
        mutableStateListOf(
            RedactionBox(x = 0.3f, y = 0.45f, width = 0.4f, height = 0.06f)
        )
    }

    fun applyRedactionBurn(): Bitmap {
        val result = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.BLACK
            style = Paint.Style.FILL
        }

        for (box in redactionBoxes) {
            val left = box.x * bmpWidth
            val top = box.y * bmpHeight
            val right = (box.x + box.width) * bmpWidth
            val bottom = (box.y + box.height) * bmpHeight
            canvas.drawRect(left, top, right, bottom, paint)
        }
        return result
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF090D16)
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

                    Text("Privacy Blackout / Redaction", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 16.sp)

                    Button(
                        onClick = {
                            val redacted = applyRedactionBurn()
                            Toast.makeText(context, "Sensitive Info Redacted & Burned! 🛡️✓", Toast.LENGTH_SHORT).show()
                            onRedacted(redacted)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Burn", fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Drag black boxes over sensitive NID numbers, bank details or personal info", fontSize = 11.sp, color = Color.Gray)

                Spacer(modifier = Modifier.height(10.dp))

                // Canvas Area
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

                    val scale = minOf(boxW / bmpWidth, boxH / bmpHeight)
                    val dispW = bmpWidth * scale
                    val dispH = bmpHeight * scale
                    val offX = (boxW - dispW) / 2f
                    val offY = (boxH - dispH) / 2f

                    val localDensity = LocalDensity.current
                    val dispWDp = with(localDensity) { dispW.toDp() }
                    val dispHDp = with(localDensity) { dispH.toDp() }

                    Image(
                        bitmap = sourceBitmap.asImageBitmap(),
                        contentDescription = "Redaction Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(dispWDp, dispHDp)
                    )

                    // Render Draggable Blackout Boxes
                    for (box in redactionBoxes) {
                        val leftPx = offX + box.x * dispW
                        val topPx = offY + box.y * dispH
                        val wPx = box.width * dispW
                        val hPx = box.height * dispH

                        Box(
                            modifier = Modifier
                                .offset { IntOffset(leftPx.toInt(), topPx.toInt()) }
                                .size(
                                    width = with(localDensity) { wPx.toDp() },
                                    height = with(localDensity) { hPx.toDp() }
                                )
                                .background(Color.Black, RoundedCornerShape(2.dp))
                                .border(1.dp, Color.Red, RoundedCornerShape(2.dp))
                                .pointerInput(box.id) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        box.x = (box.x + dragAmount.x / dispW).coerceIn(0f, 1f - box.width)
                                        box.y = (box.y + dragAmount.y / dispH).coerceIn(0f, 1f - box.height)
                                    }
                                }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Action Bar: Add More Boxes & Clear
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Button(
                        onClick = {
                            redactionBoxes.add(
                                RedactionBox(x = 0.2f, y = 0.2f + redactionBoxes.size * 0.08f, width = 0.45f, height = 0.05f)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = BrandAccent)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+ Add Blackout Bar", color = Color.White)
                    }

                    Button(
                        onClick = {
                            if (redactionBoxes.isNotEmpty()) redactionBoxes.removeLast()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(12.dp),
                        enabled = redactionBoxes.isNotEmpty()
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = Color(0xFFEF4444))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Remove Last", color = Color(0xFFEF4444))
                    }
                }
            }
        }
    }
}
