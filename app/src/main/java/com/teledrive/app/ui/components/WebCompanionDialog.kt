package com.teledrive.app.ui.components

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.LocalWifiShareServer
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SurfaceDark

/**
 * WebCompanionDialog (v12.5 — #19 Instant Local-to-PC / Web Share)
 * Starts a real embedded HTTP server over local Wi-Fi so any PC/Mac browser
 * on the same network can download phone files or upload files to the phone without cables.
 */
@Composable
fun WebCompanionDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val isRunning by LocalWifiShareServer.isRunning.collectAsState()
    val serverUrl by LocalWifiShareServer.serverUrl.collectAsState()
    val lastActivity by LocalWifiShareServer.lastActivity.collectAsState()
    val telegramWebUrl = "https://web.telegram.org/a/#"

    DisposableEffect(Unit) {
        LocalWifiShareServer.start(context)
        onDispose { LocalWifiShareServer.stop() }
    }

    Dialog(
        onDismissRequest = {
            LocalWifiShareServer.stop()
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            color = Color(0xFF0D1B2A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    IconButton(onClick = {
                        LocalWifiShareServer.stop()
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(if (isRunning) Color(0xFF10B981).copy(alpha = 0.2f) else BrandAccent.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        tint = if (isRunning) Color(0xFF10B981) else BrandAccent,
                        modifier = Modifier.size(38.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    "Wi-Fi PC Transfer & Web Share",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    "Open the link below in any PC/Mac browser on the same Wi-Fi to upload or download files wirelessly.",
                    fontSize = 13.sp,
                    color = Color.LightGray,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Live Local HTTP Server URL Card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, if (isRunning) Color(0xFF10B981) else Color(0xFF334155), RoundedCornerShape(16.dp)),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isRunning) "🟢 Wi-Fi Server Active" else "⚪ Server Stopped",
                            color = if (isRunning) Color(0xFF10B981) else Color.Gray,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = serverUrl ?: "Starting server...",
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = lastActivity,
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (isRunning) LocalWifiShareServer.stop() else LocalWifiShareServer.start(context)
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRunning) Color(0xFFEF4444) else Color(0xFF10B981)
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (isRunning) "Stop Server" else "Start Server", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                enabled = serverUrl != null,
                                onClick = {
                                    serverUrl?.let {
                                        clipboardManager.setText(AnnotatedString(it))
                                        Toast.makeText(context, "Wi-Fi URL copied: $it", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy URL", color = Color.White)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Telegram Web Fallback
                OutlinedButton(
                    onClick = {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(telegramWebUrl)))
                        } catch (_: Exception) {
                            clipboardManager.setText(AnnotatedString(telegramWebUrl))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Telegram Web Cloud Vault", color = Color.White, fontSize = 13.sp)
                }
            }
        }
    }
}
