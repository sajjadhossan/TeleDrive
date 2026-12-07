package com.teledrive.app.ui.components

import android.graphics.*
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.TextSecondary

/**
 * AdvancedWatermarkDialog — CamScanner Pro Custom Angle, Spacing, Density & Font Watermark Studio
 */
@Composable
fun AdvancedWatermarkDialog(
    sourceBitmap: Bitmap,
    onDismiss: () -> Unit,
    onWatermarkApplied: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    var watermarkText by remember { mutableStateOf("গোপনীয় • TeleDrive") }
    var angleDegrees by remember { mutableFloatStateOf(-35f) }
    var opacity by remember { mutableFloatStateOf(0.35f) }
    var fontSizeRatio by remember { mutableFloatStateOf(0.045f) }
    var isTiledGrid by remember { mutableStateOf(true) }

    val presets = listOf("গোপনীয়", "CONFIDENTIAL", "DO NOT COPY", "FOR VERIFICATION ONLY", "ORIGINAL COPY", "নকল নিষিদ্ধ")

    val previewBitmap = remember(sourceBitmap, watermarkText, angleDegrees, opacity, fontSizeRatio, isTiledGrid) {
        renderCustomWatermark(
            base = sourceBitmap,
            text = watermarkText,
            angle = angleDegrees,
            opacity = opacity,
            fontSizeRatio = fontSizeRatio,
            isTiled = isTiledGrid
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A))
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "🛡️ কাস্টম ওয়াটারমার্ক স্টুডিও",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "অ্যাঙ্গেল, ফন্ট সাইজ ও অপাসিটি কাস্টমাইজ করুন",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.background(Color(0xFF1E293B), CircleShape)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Canvas Live Preview Box
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Watermarked Preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Presets Carousel
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(presets) { preset ->
                        val isSel = watermarkText == preset
                        Card(
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSel) BrandAccent.copy(alpha = 0.2f) else Color(0xFF1E293B)
                            ),
                            modifier = Modifier
                                .border(
                                    width = if (isSel) 1.5.dp else 1.dp,
                                    color = if (isSel) BrandAccent else Color(0xFF334155),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { watermarkText = preset }
                        ) {
                            Text(
                                text = preset,
                                color = if (isSel) BrandAccent else Color.White,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Text Input
                OutlinedTextField(
                    value = watermarkText,
                    onValueChange = { watermarkText = it },
                    label = { Text("ওয়াটারমার্ক টেক্সট", fontSize = 11.sp, color = TextSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandAccent,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Angle & Opacity Sliders
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("কোণ (Angle): ${angleDegrees.toInt()}°", color = TextSecondary, fontSize = 10.sp)
                        Slider(
                            value = angleDegrees,
                            onValueChange = { angleDegrees = it },
                            valueRange = -90f..90f,
                            colors = SliderDefaults.colors(thumbColor = BrandAccent, activeTrackColor = BrandAccent)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("গাঢ়ত্ব (Opacity): ${(opacity * 100).toInt()}%", color = TextSecondary, fontSize = 10.sp)
                        Slider(
                            value = opacity,
                            onValueChange = { opacity = it },
                            valueRange = 0.1f..0.8f,
                            colors = SliderDefaults.colors(thumbColor = BrandAccent, activeTrackColor = BrandAccent)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Apply Button
                Button(
                    onClick = {
                        onWatermarkApplied(previewBitmap)
                        Toast.makeText(context, "ওয়াটারমার্ক যুক্ত হয়েছে! 🛡️", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("ওয়াটারমার্ক সেভ করুন ✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

private fun renderCustomWatermark(
    base: Bitmap,
    text: String,
    angle: Float,
    opacity: Float,
    fontSizeRatio: Float,
    isTiled: Boolean
): Bitmap {
    val result = base.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(result)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        alpha = (opacity * 255).toInt().coerceIn(10, 255)
        textSize = (result.width * fontSizeRatio).coerceIn(20f, 90f)
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
    }

    canvas.save()
    canvas.rotate(angle, result.width / 2f, result.height / 2f)

    if (isTiled) {
        val stepX = (result.width * 0.45f).coerceAtLeast(200f)
        val stepY = (result.height * 0.20f).coerceAtLeast(150f)
        var y = -result.height * 0.5f
        while (y < result.height * 1.5f) {
            var x = -result.width * 0.5f
            while (x < result.width * 1.5f) {
                canvas.drawText(text, x, y, paint)
                x += stepX
            }
            y += stepY
        }
    } else {
        canvas.drawText(text, result.width / 2f, result.height / 2f, paint)
    }

    canvas.restore()
    return result
}
