package com.teledrive.app.ui.components

import android.graphics.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.*

enum class StampType(
    val title: String,
    val subtitle: String,
    val colorHex: Int,
    val shape: String // "RECT", "OVAL", "CIRCLE"
) {
    CONFIDENTIAL("CONFIDENTIAL", "DO NOT DISCLOSE", android.graphics.Color.parseColor("#EF4444"), "RECT"),
    APPROVED("APPROVED", "VERIFIED & SIGNED", android.graphics.Color.parseColor("#10B981"), "CIRCLE"),
    URGENT("URGENT", "PRIORITY ACTION", android.graphics.Color.parseColor("#F59E0B"), "RECT"),
    OFFICIAL_COPY("OFFICIAL COPY", "VALIDATED ORIGINAL", android.graphics.Color.parseColor("#3B82F6"), "OVAL"),
    PAID("PAID", "TRANSACTION COMPLETE", android.graphics.Color.parseColor("#8B5CF6"), "RECT"),
    REJECTED("REJECTED", "NON-COMPLIANT", android.graphics.Color.parseColor("#DC2626"), "RECT")
}

/**
 * StampStudioDialog — CamScanner Pro Realistic Rubber Stamp & Official Seal Studio
 */
@Composable
fun StampStudioDialog(
    sourceBitmap: Bitmap,
    onDismiss: () -> Unit,
    onStampApplied: (Bitmap) -> Unit
) {
    var selectedStamp by remember { mutableStateOf(StampType.CONFIDENTIAL) }
    var rotationAngle by remember { mutableFloatStateOf(-12f) }
    var stampScale by remember { mutableFloatStateOf(1f) }
    var stampOpacity by remember { mutableFloatStateOf(0.85f) }
    var customSubText by remember { mutableStateOf("") }

    val previewBitmap = remember(sourceBitmap, selectedStamp, rotationAngle, stampScale, stampOpacity, customSubText) {
        renderStampedBitmap(
            base = sourceBitmap,
            stamp = selectedStamp,
            angle = rotationAngle,
            scale = stampScale,
            opacity = stampOpacity,
            subText = customSubText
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
                            "🏷️ অফিশিয়াল স্ট্যাম্প ও সিল স্টুডিও",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "TeleDrive Scanner অফিশিয়াল রাবার স্ট্যাম্প সিল",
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

                Spacer(modifier = Modifier.height(12.dp))

                // Canvas Live Preview Box
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = "Stamped Document",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Stamp Selection Carousel
                Text("স্ট্যাম্পের ধরন বেছে নিন:", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(StampType.values()) { stamp ->
                        val isSelected = selectedStamp == stamp
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) Color(stamp.colorHex).copy(alpha = 0.25f) else Color(0xFF1E293B)
                            ),
                            modifier = Modifier
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) Color(stamp.colorHex) else Color(0xFF334155),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { selectedStamp = stamp }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    stamp.title,
                                    color = Color(stamp.colorHex),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                                Text(
                                    stamp.shape,
                                    color = TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Rotation & Opacity Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ঘূর্ণন: ${rotationAngle.toInt()}°", color = TextSecondary, fontSize = 11.sp)
                        Slider(
                            value = rotationAngle,
                            onValueChange = { rotationAngle = it },
                            valueRange = -45f..45f,
                            colors = SliderDefaults.colors(thumbColor = BrandAccent, activeTrackColor = BrandAccent)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("গাঢ়ত্ব: ${(stampOpacity * 100).toInt()}%", color = TextSecondary, fontSize = 11.sp)
                        Slider(
                            value = stampOpacity,
                            onValueChange = { stampOpacity = it },
                            valueRange = 0.3f..1f,
                            colors = SliderDefaults.colors(thumbColor = BrandAccent, activeTrackColor = BrandAccent)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Apply Button
                Button(
                    onClick = {
                        onStampApplied(previewBitmap)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("স্ট্যাম্প যুক্ত করুন ✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

/**
 * Native Canvas drawing engine for authentic CamScanner rubber stamps & seals
 */
fun renderStampedBitmap(
    base: Bitmap,
    stamp: StampType,
    angle: Float,
    scale: Float,
    opacity: Float,
    subText: String
): Bitmap {
    val result = base.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(result)

    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date())
    val sub = if (subText.isNotBlank()) subText else "$dateStr • ${stamp.subtitle}"

    val cx = result.width * 0.72f
    val cy = result.height * 0.22f
    val stampW = (result.width * 0.42f) * scale
    val stampH = (stampW * 0.42f)

    canvas.save()
    canvas.rotate(angle, cx, cy)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = stamp.colorHex
        alpha = (opacity * 255).toInt().coerceIn(0, 255)
    }

    when (stamp.shape) {
        "CIRCLE" -> {
            val r = stampW * 0.32f
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f
            canvas.drawCircle(cx, cy, r, paint)
            paint.strokeWidth = 2.5f
            canvas.drawCircle(cx, cy, r - 10f, paint)

            paint.style = Paint.Style.FILL
            paint.textSize = r * 0.28f
            paint.isFakeBoldText = true
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText("★ ${stamp.title} ★", cx, cy - 6f, paint)

            paint.textSize = r * 0.16f
            paint.isFakeBoldText = false
            canvas.drawText(dateStr, cx, cy + r * 0.32f, paint)
        }
        "OVAL" -> {
            val oval = RectF(cx - stampW / 2f, cy - stampH / 2f, cx + stampW / 2f, cy + stampH / 2f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            canvas.drawOval(oval, paint)
            oval.inset(8f, 6f)
            paint.strokeWidth = 2f
            canvas.drawOval(oval, paint)

            paint.style = Paint.Style.FILL
            paint.textSize = stampH * 0.36f
            paint.isFakeBoldText = true
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(stamp.title, cx, cy, paint)

            paint.textSize = stampH * 0.20f
            paint.isFakeBoldText = false
            canvas.drawText(sub, cx, cy + stampH * 0.28f, paint)
        }
        else -> {
            // RECTANGLE DOUBLE-BORDER STAMP
            val rect = RectF(cx - stampW / 2f, cy - stampH / 2f, cx + stampW / 2f, cy + stampH / 2f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 6f
            canvas.drawRoundRect(rect, 10f, 10f, paint)
            rect.inset(8f, 6f)
            paint.strokeWidth = 2f
            canvas.drawRoundRect(rect, 8f, 8f, paint)

            paint.style = Paint.Style.FILL
            paint.textSize = stampH * 0.40f
            paint.isFakeBoldText = true
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(stamp.title, cx, cy + 4f, paint)

            paint.textSize = stampH * 0.20f
            paint.isFakeBoldText = false
            canvas.drawText(sub, cx, cy + stampH * 0.32f, paint)
        }
    }

    canvas.restore()
    return result
}
