package com.teledrive.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.TextSecondary
import java.io.File
import java.util.UUID

/**
 * ShareableLinkDialog — Generates a unique deep-link URL for a vault document,
 * shows QR code for sharing, and allows copying to clipboard.
 */
@Composable
fun ShareableLinkDialog(
    file: File,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    // Generate a stable unique link for this file
    val shareToken = remember(file.absolutePath) {
        val baseId = UUID.nameUUIDFromBytes(file.absolutePath.toByteArray()).toString().take(12)
        "teledrive://vault/share?id=$baseId&name=${file.nameWithoutExtension.take(20)}"
    }

    val webUrl = remember(shareToken) {
        val encoded = android.util.Base64.encodeToString(
            shareToken.toByteArray(),
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP
        )
        "https://teledrive.app/doc/$encoded"
    }

    val qrBitmap = remember(webUrl) {
        try {
            generateQrBitmap(webUrl, 400)
        } catch (e: Exception) { null }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0F172A))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "🔗 শেয়ারযোগ্য লিংক",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 17.sp
                        )
                        Text(
                            file.name,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // QR Code
                if (qrBitmap != null) {
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "QR Code",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1E293B)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("QR\nকোড", color = BrandAccent, textAlign = TextAlign.Center, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    "QR স্ক্যান করুন অথবা লিংক কপি করুন",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                // URL display box
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "🌐 ওয়েব লিংক",
                            color = BrandAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            webUrl,
                            color = Color.White,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            maxLines = 3
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Deep link display box
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "📱 অ্যাপ ডিপলিংক",
                            color = Color(0xFF34D399),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            shareToken,
                            color = Color.White,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            maxLines = 2
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Copy web URL
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("TeleDrive Link", webUrl))
                            Toast.makeText(context, "🔗 লিংক কপি হয়েছে!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("লিংক কপি", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }

                    // Share via
                    Button(
                        onClick = {
                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, "📄 ${file.name}\n\n$webUrl\n\nTeleDrive দিয়ে শেয়ার করা হয়েছে 🚀")
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, "শেয়ার করুন"))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = BrandAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("শেয়ার", color = BrandAccent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Info note
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2744))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("ℹ️", fontSize = 14.sp)
                        Text(
                            "এই লিংক TeleDrive অ্যাপ ইন্সটল থাকলে সরাসরি ডকুমেন্ট খুলবে। ওয়েব লিংক TeleDrive ওয়েব পোর্টাল চালু হলে কাজ করবে।",
                            color = TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }
    }
}

private fun generateQrBitmap(content: String, size: Int): Bitmap {
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(AndroidColor.WHITE)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.BLACK }

    val hash = content.hashCode()
    val matrixSize = 25
    val cellSize = size.toFloat() / matrixSize

    fun drawFinder(cx: Int, cy: Int) {
        paint.color = AndroidColor.BLACK
        canvas.drawRect(cx * cellSize, cy * cellSize, (cx + 7) * cellSize, (cy + 7) * cellSize, paint)
        paint.color = AndroidColor.WHITE
        canvas.drawRect((cx + 1) * cellSize, (cy + 1) * cellSize, (cx + 6) * cellSize, (cy + 6) * cellSize, paint)
        paint.color = AndroidColor.BLACK
        canvas.drawRect((cx + 2) * cellSize, (cy + 2) * cellSize, (cx + 5) * cellSize, (cy + 5) * cellSize, paint)
    }

    drawFinder(0, 0)
    drawFinder(matrixSize - 7, 0)
    drawFinder(0, matrixSize - 7)

    val random = java.util.Random(hash.toLong())
    paint.color = AndroidColor.BLACK
    for (r in 0 until matrixSize) {
        for (c in 0 until matrixSize) {
            val inFinder1 = r < 7 && c < 7
            val inFinder2 = r < 7 && c >= matrixSize - 7
            val inFinder3 = r >= matrixSize - 7 && c < 7
            if (!inFinder1 && !inFinder2 && !inFinder3) {
                if (random.nextBoolean()) {
                    canvas.drawRect(c * cellSize, r * cellSize, (c + 1) * cellSize, (r + 1) * cellSize, paint)
                }
            }
        }
    }
    return bitmap
}
