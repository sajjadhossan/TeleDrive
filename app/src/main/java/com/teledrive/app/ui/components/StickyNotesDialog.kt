package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import java.text.SimpleDateFormat
import java.util.*

enum class NoteColor(val colorHex: Int, val label: String) {
    YELLOW(android.graphics.Color.parseColor("#FEF08A"), "হলুদ"),
    PINK(android.graphics.Color.parseColor("#FBCFE8"), "গোলাপী"),
    CYAN(android.graphics.Color.parseColor("#BAE6FD"), "আকাশি"),
    GREEN(android.graphics.Color.parseColor("#BBF7D0"), "সবুজ"),
    ORANGE(android.graphics.Color.parseColor("#FED7AA"), "কমলা")
}

/**
 * StickyNotesDialog — CamScanner Pro Sticky Notes & Marker Highlights
 */
@Composable
fun StickyNotesDialog(
    sourceBitmap: Bitmap,
    onDismiss: () -> Unit,
    onNoteApplied: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    var noteText by remember { mutableStateOf("জরুরি নোট: সঠিক প্রমাণপত্র যুক্ত করুন") }
    var noteAuthor by remember { mutableStateOf("Admin") }
    var selectedColor by remember { mutableStateOf(NoteColor.YELLOW) }
    var posXRatio by remember { mutableFloatStateOf(0.55f) }
    var posYRatio by remember { mutableFloatStateOf(0.72f) }

    val previewBitmap = remember(sourceBitmap, noteText, noteAuthor, selectedColor, posXRatio, posYRatio) {
        renderStickyNoteOnBitmap(
            base = sourceBitmap,
            text = noteText,
            author = noteAuthor,
            color = selectedColor,
            xRatio = posXRatio,
            yRatio = posYRatio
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
                            "📝 স্টিকি নোট ও অ্যানোটেশন",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "ডকুমেন্টে অফিশিয়াল নোট ও মন্তব্য যুক্ত করুন",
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
                        contentDescription = "Sticky Note Document",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(10.dp))
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Note Color Palette
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("রং বেছে নিন:", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NoteColor.values().forEach { col ->
                            val isSel = selectedColor == col
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(col.colorHex))
                                    .border(
                                        width = if (isSel) 3.dp else 1.dp,
                                        color = if (isSel) BrandAccent else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = col }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Input field for text
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("নোট টেক্সট লিখুন", fontSize = 11.sp, color = TextSecondary) },
                    singleLine = false,
                    maxLines = 2,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandAccent,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Position sliders
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("ডানে-বামে সরান", color = TextSecondary, fontSize = 10.sp)
                        Slider(
                            value = posXRatio,
                            onValueChange = { posXRatio = it },
                            valueRange = 0.1f..0.85f,
                            colors = SliderDefaults.colors(thumbColor = BrandAccent, activeTrackColor = BrandAccent)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("উপরে-নিচে সরান", color = TextSecondary, fontSize = 10.sp)
                        Slider(
                            value = posYRatio,
                            onValueChange = { posYRatio = it },
                            valueRange = 0.1f..0.85f,
                            colors = SliderDefaults.colors(thumbColor = BrandAccent, activeTrackColor = BrandAccent)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Apply Button
                Button(
                    onClick = {
                        onNoteApplied(previewBitmap)
                        Toast.makeText(context, "স্টিকি নোট যুক্ত হয়েছে! 📝", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(Icons.Rounded.NoteAdd, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("নোট যুক্ত করুন ✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

private fun renderStickyNoteOnBitmap(
    base: Bitmap,
    text: String,
    author: String,
    color: NoteColor,
    xRatio: Float,
    yRatio: Float
): Bitmap {
    val result = base.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(result)

    val noteW = (result.width * 0.44f).coerceAtLeast(240f)
    val noteH = (noteW * 0.58f).coerceAtLeast(140f)
    val left = (result.width * xRatio).coerceIn(10f, result.width - noteW - 10f)
    val top = (result.height * yRatio).coerceIn(10f, result.height - noteH - 10f)
    val rect = RectF(left, top, left + noteW, top + noteH)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Note shadow
    paint.color = android.graphics.Color.argb(80, 0, 0, 0)
    canvas.drawRoundRect(RectF(rect.left + 8f, rect.top + 8f, rect.right + 8f, rect.bottom + 8f), 12f, 12f, paint)

    // Note paper
    paint.color = color.colorHex
    canvas.drawRoundRect(rect, 12f, 12f, paint)

    // Tape on top
    paint.color = android.graphics.Color.argb(120, 255, 255, 255)
    val tapeRect = RectF(left + noteW * 0.3f, top - 6f, left + noteW * 0.7f, top + 14f)
    canvas.drawRoundRect(tapeRect, 4f, 4f, paint)

    // Note header (Pin / Date)
    val dateStr = SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date())
    paint.color = android.graphics.Color.parseColor("#4B5563")
    paint.textSize = noteH * 0.13f
    paint.isFakeBoldText = true
    canvas.drawText("📌 $author • $dateStr", left + 14f, top + noteH * 0.24f, paint)

    // Note content text
    paint.color = android.graphics.Color.parseColor("#1F2937")
    paint.textSize = noteH * 0.15f
    paint.isFakeBoldText = false

    // Multi-line wrap
    val words = text.split(" ")
    var line = ""
    var lineY = top + noteH * 0.46f
    val maxLineWidth = noteW - 28f

    for (word in words) {
        val testLine = if (line.isEmpty()) word else "$line $word"
        if (paint.measureText(testLine) > maxLineWidth) {
            canvas.drawText(line, left + 14f, lineY, paint)
            line = word
            lineY += noteH * 0.20f
            if (lineY > top + noteH - 10f) break
        } else {
            line = testLine
        }
    }
    if (line.isNotEmpty() && lineY <= top + noteH - 10f) {
        canvas.drawText(line, left + 14f, lineY, paint)
    }

    return result
}
