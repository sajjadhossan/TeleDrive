package com.teledrive.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.TextSecondary
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * SmartRulerDialog — CamScanner Pro Smart Measurement & Document Caliper Tool
 * Allows measuring physical/pixel distances, card dimensions, A4 aspect ratios with live caliper lines
 */
@Composable
fun SmartRulerDialog(
    sourceBitmap: Bitmap,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var startPoint by remember { mutableStateOf(Offset(120f, 250f)) }
    var endPoint by remember { mutableStateOf(Offset(450f, 250f)) }
    var activeHandle by remember { mutableStateOf<String?>(null) } // "start", "end", or null

    // Distance calculation
    val dx = endPoint.x - startPoint.x
    val dy = endPoint.y - startPoint.y
    val pixelDistance = sqrt((dx * dx + dy * dy).toDouble()).toFloat()

    // Approximate physical scale based on standard A4 page width (~210mm)
    val mmEstimate = (pixelDistance * 0.264f).roundToInt()
    val inchEstimate = String.format("%.2f", pixelDistance * 0.0104f)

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
                            "📏 স্মার্ট রুলার ও পরিমাপক",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "ডকুমেন্টের যেকোনো অংশে টেনে মাপুন",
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

                // Measurement Stats Card
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("দৈর্ঘ্য (মিলিমিটার)", color = TextSecondary, fontSize = 11.sp)
                            Text("≈ $mmEstimate mm", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Box(modifier = Modifier.width(1.dp).height(30.dp).background(Color(0xFF334155)))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("ইঞ্চি", color = TextSecondary, fontSize = 11.sp)
                            Text("≈ $inchEstimate in", color = Color(0xFF34D399), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Box(modifier = Modifier.width(1.dp).height(30.dp).background(Color(0xFF334155)))
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("পিক্সেল", color = TextSecondary, fontSize = 11.sp)
                            Text("${pixelDistance.roundToInt()} px", color = BrandAccent, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Interactive Canvas on Document Image
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E293B))
                ) {
                    Image(
                        bitmap = sourceBitmap.asImageBitmap(),
                        contentDescription = "Document Under Measure",
                        modifier = Modifier.fillMaxSize()
                    )

                    // Caliper overlay canvas
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val distToStart = (offset - startPoint).getDistance()
                                        val distToEnd = (offset - endPoint).getDistance()
                                        activeHandle = if (distToStart < 60f) "start" else if (distToEnd < 60f) "end" else null
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        when (activeHandle) {
                                            "start" -> startPoint += dragAmount
                                            "end" -> endPoint += dragAmount
                                        }
                                    },
                                    onDragEnd = { activeHandle = null }
                                )
                            }
                    ) {
                        // Main measurement line
                        drawLine(
                            color = androidx.compose.ui.graphics.Color(0xFFF59E0B),
                            start = startPoint,
                            end = endPoint,
                            strokeWidth = 5f
                        )

                        // Caliper End caps (Tick marks perpendicular to line)
                        drawCircle(
                            color = androidx.compose.ui.graphics.Color(0xFFEF4444),
                            radius = 16f,
                            center = startPoint
                        )
                        drawCircle(
                            color = androidx.compose.ui.graphics.Color.White,
                            radius = 6f,
                            center = startPoint
                        )

                        drawCircle(
                            color = androidx.compose.ui.graphics.Color(0xFF10B981),
                            radius = 16f,
                            center = endPoint
                        )
                        drawCircle(
                            color = androidx.compose.ui.graphics.Color.White,
                            radius = 6f,
                            center = endPoint
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Quick Presets (NID Card Width, Credit Card, A4 Width)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            startPoint = Offset(100f, 300f)
                            endPoint = Offset(425f, 300f)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("🪪 NID কার্ড (86mm)", fontSize = 11.sp, color = Color.White)
                    }

                    Button(
                        onClick = {
                            startPoint = Offset(60f, 250f)
                            endPoint = Offset(650f, 250f)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("📄 A4 প্রস্থ (210mm)", fontSize = 11.sp, color = Color.White)
                    }
                }
            }
        }
    }
}
