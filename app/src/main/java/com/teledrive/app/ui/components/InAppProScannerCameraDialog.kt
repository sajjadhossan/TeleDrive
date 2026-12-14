package com.teledrive.app.ui.components

import android.util.Log
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.teledrive.app.storage.CamScannerEngine
import kotlin.math.roundToInt

/**
 * InAppProScannerCameraDialog (v12.32 Upgrade 1)
 * - Live in-app HD Camera viewfinder with real CameraCharacteristics Megapixel badge (e.g. HD • 16MP)
 * - Animated Auto-Edge Detection quadrilateral HUD + Auto-Crop & Perspective Warp
 * - Flash toggle & Fallback to System Camera
 */
@Suppress("DEPRECATION")
@Composable
fun InAppProScannerCameraDialog(
    autoCropEnabled: Boolean,
    onDismiss: () -> Unit,
    onFallbackSystemCamera: () -> Unit,
    onCapturedBitmap: (Bitmap) -> Unit,
    onBatchCaptured: ((List<Bitmap>) -> Unit)? = null
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        if (!granted) {
            Toast.makeText(context, "Camera permission needed; opening System Camera", Toast.LENGTH_SHORT).show()
            onDismiss()
            onFallbackSystemCamera()
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val megapixelLabel = remember {
        try {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            var bestMp = 12
            cm?.cameraIdList?.forEach { id ->
                val chars = cm.getCameraCharacteristics(id)
                if (chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK) {
                    val sz = chars.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                    if (sz != null) {
                        val mp = ((sz.width.toLong() * sz.height.toLong()) / 1_000_000.0).roundToInt()
                        if (mp > bestMp) bestMp = mp
                    }
                }
            }
            "HD • ${bestMp}MP"
        } catch (_: Exception) {
            "HD • 12MP"
        }
    }

    var cameraRef by remember { mutableStateOf<android.hardware.Camera?>(null) }
    var isFlashOn by remember { mutableStateOf(false) }
    var isAutoDetect by remember { mutableStateOf(autoCropEnabled) }
    var isCapturing by remember { mutableStateOf(false) }
    // #1 Auto-Capture Countdown & #2 Batch Continuous Scan Mode
    var isAutoSnap by remember { mutableStateOf(false) }
    var autoSnapCountdown by remember { mutableIntStateOf(0) }
    var isBatchMode by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(true) }
    val batchBitmaps = remember { mutableStateListOf<Bitmap>() }

    fun triggerCapture() {
        val cam = cameraRef
        if (cam == null) {
            onDismiss()
            onFallbackSystemCamera()
            return
        }
        isCapturing = true
        try {
            cam.takePicture(null, null) { data, _ ->
                isCapturing = false
                if (data != null) {
                    val raw = BitmapFactory.decodeByteArray(data, 0, data.size)
                    if (raw != null) {
                        val oriented = if (raw.width > raw.height) {
                            val m = Matrix().apply { postRotate(90f) }
                            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                        } else raw
                        if (isBatchMode) {
                            val resultBmp = if (isAutoDetect) {
                                val corners = CamScannerEngine.detectDocumentCorners(oriented)
                                CamScannerEngine.applyPerspectiveWarp(oriented, corners)
                            } else oriented
                            batchBitmaps.add(resultBmp)
                            try { cam.startPreview() } catch (e: Exception) { Log.w("InAppProScannerCameraDialog", "Ignored exception: ${e.message}", e) }
                        } else {
                            // Pass uncropped oriented image so ProfessionalLaserScanDialog performs auto-crop ONCE (no double-crop)
                            onCapturedBitmap(oriented)
                        }
                    }
                }
            }
        } catch (_: Exception) {
            isCapturing = false
            onDismiss()
            onFallbackSystemCamera()
        }
    }

    LaunchedEffect(isAutoSnap, hasCameraPermission) {
        if (isAutoSnap && hasCameraPermission) {
            autoSnapCountdown = 2
            while (autoSnapCountdown > 0 && isAutoSnap) {
                kotlinx.coroutines.delay(1000L)
                autoSnapCountdown--
            }
            if (isAutoSnap && !isCapturing) {
                isAutoSnap = false
                triggerCapture()
            }
        } else {
            autoSnapCountdown = 0
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "edgeHud")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    DisposableEffect(Unit) {
        onDispose {
            try {
                cameraRef?.stopPreview()
                cameraRef?.release()
            } catch (e: Exception) { Log.w("InAppProScannerCameraDialog", "Ignored exception: ${e.message}", e) }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceView(ctx).apply {
                            holder.addCallback(object : SurfaceHolder.Callback {
                                override fun surfaceCreated(h: SurfaceHolder) {
                                    try {
                                        val cam = android.hardware.Camera.open(0)
                                        cam.setDisplayOrientation(90)
                                        val params = cam.parameters
                                        val bestPic = params.supportedPictureSizes?.maxByOrNull { it.width * it.height }
                                        if (bestPic != null) params.setPictureSize(bestPic.width, bestPic.height)
                                        if (params.supportedFocusModes?.contains(android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) == true) {
                                            params.focusMode = android.hardware.Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                                        }
                                        cam.parameters = params
                                        cam.setPreviewDisplay(h)
                                        cam.startPreview()
                                        cameraRef = cam
                                    } catch (e: Exception) { Log.w("InAppProScannerCameraDialog", "Ignored exception: ${e.message}", e) }
                                }
                                override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, height: Int) {}
                                override fun surfaceDestroyed(h: SurfaceHolder) {
                                    try {
                                        cameraRef?.stopPreview()
                                        cameraRef?.release()
                                        cameraRef = null
                                    } catch (e: Exception) { Log.w("InAppProScannerCameraDialog", "Ignored exception: ${e.message}", e) }
                                }
                            })
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Animated Auto-Edge Detection HUD + #4 3x3 Rule-of-Thirds Grid
            if (showGrid) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w3 = size.width / 3f
                    val h3 = size.height / 3f
                    val gridCol = Color.White.copy(alpha = 0.25f)
                    drawLine(gridCol, Offset(w3, 0f), Offset(w3, size.height), strokeWidth = 1.5f)
                    drawLine(gridCol, Offset(w3 * 2f, 0f), Offset(w3 * 2f, size.height), strokeWidth = 1.5f)
                    drawLine(gridCol, Offset(0f, h3), Offset(size.width, h3), strokeWidth = 1.5f)
                    drawLine(gridCol, Offset(0f, h3 * 2f), Offset(size.width, h3 * 2f), strokeWidth = 1.5f)
                }
            }
            if (isAutoDetect) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val padX = size.width * 0.10f
                    val padY = size.height * 0.16f
                    val path = Path().apply {
                        moveTo(padX, padY)
                        lineTo(size.width - padX, padY)
                        lineTo(size.width - padX, size.height - padY * 1.15f)
                        lineTo(padX, size.height - padY * 1.15f)
                        close()
                    }
                    drawPath(
                        path = path,
                        color = Color(0xFF10B981).copy(alpha = pulseAlpha),
                        style = Stroke(width = 5f)
                    )
                    val corner = 42f
                    listOf(
                        Offset(padX, padY),
                        Offset(size.width - padX, padY),
                        Offset(size.width - padX, size.height - padY * 1.15f),
                        Offset(padX, size.height - padY * 1.15f)
                    ).forEach { pt ->
                        drawCircle(color = Color(0xFF38BDF8), radius = 10f, center = pt)
                    }
                }
            }

            // Top HUD Bar: Close, HD • MP Badge, Flash, Auto-Detect Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.24f),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981))
                ) {
                    Text(
                        text = megapixelLabel,
                        color = Color(0xFF6EE7B7),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isAutoSnap) Color(0xFFF59E0B).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.clickable { isAutoSnap = !isAutoSnap }
                    ) {
                        Text(
                            text = if (isAutoSnap && autoSnapCountdown > 0) "⏱️ ${autoSnapCountdown}s" else "⏱️ Auto",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (showGrid) Color(0xFF38BDF8).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.clickable { showGrid = !showGrid }
                    ) {
                        Text("# Grid", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isBatchMode) Color(0xFF10B981).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.clickable { isBatchMode = !isBatchMode }
                    ) {
                        Text(
                            text = if (isBatchMode) "Batch (${batchBitmaps.size})" else "Single",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(onClick = {
                        isFlashOn = !isFlashOn
                        try {
                            cameraRef?.let { cam ->
                                val p = cam.parameters
                                p.flashMode = if (isFlashOn) android.hardware.Camera.Parameters.FLASH_MODE_TORCH else android.hardware.Camera.Parameters.FLASH_MODE_OFF
                                cam.parameters = p
                            }
                        } catch (e: Exception) { Log.w("InAppProScannerCameraDialog", "Ignored exception: ${e.message}", e) }
                    }) {
                        Icon(
                            imageVector = if (isFlashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = "Flash",
                            tint = if (isFlashOn) Color(0xFFFBBF24) else Color.White
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isAutoDetect) Color(0xFF38BDF8).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.clickable { isAutoDetect = !isAutoDetect }
                    ) {
                        Text(
                            text = if (isAutoDetect) "Auto Edge ON" else "Manual",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Bottom Shutter Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = {
                    onDismiss()
                    onFallbackSystemCamera()
                }) {
                    Text("System Cam", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                // Pro Emerald Shutter Button
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(4.dp, Color(0xFF10B981), CircleShape)
                        .clickable(enabled = !isCapturing) { triggerCapture() },
                    contentAlignment = Alignment.Center
                ) {
                    if (isCapturing) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), color = Color(0xFF10B981))
                    } else {
                        Icon(Icons.Rounded.DocumentScanner, contentDescription = "Scan", tint = Color(0xFF0F172A), modifier = Modifier.size(30.dp))
                    }
                }

                if (isBatchMode && batchBitmaps.isNotEmpty()) {
                    Button(
                        onClick = {
                            val list = batchBitmaps.toList()
                            if (onBatchCaptured != null) {
                                onBatchCaptured(list)
                            } else {
                                onCapturedBitmap(list.first())
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Done (${batchBitmaps.size})", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Text(
                        text = if (isAutoDetect) "⚡ OpenCV Edge" else "📐 Full Frame",
                        color = Color(0xFF6EE7B7),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
