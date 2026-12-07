package com.teledrive.app.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.SecureCloudLink
import com.teledrive.app.storage.SecureShareManager
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SurfaceDark

@Composable
fun SecureShareDialog(
    fileName: String,
    fileId: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var passcode by remember { mutableStateOf("") }
    var expiryHours by remember { mutableStateOf(24) }
    var generatedLink by remember { mutableStateOf<SecureCloudLink?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(BrandAccent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = BrandAccent)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Secure Share Link", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("📄 Sharing File:", fontSize = 12.sp, color = Color.Gray)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(fileName, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = passcode,
                    onValueChange = { passcode = it },
                    placeholder = { Text("Set Optional Access Passcode (PIN)", color = Color.Gray) },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = BrandAccent) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text("Link Expiry Timer (Self-Destruct):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color.White)
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1 to "1 Hour", 24 to "24 Hours", 168 to "7 Days").forEach { (hours, label) ->
                        val isSelected = expiryHours == hours
                        Button(
                            onClick = { expiryHours = hours },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) BrandAccent else SurfaceDark
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(label, fontSize = 11.sp, color = if (isSelected) Color.White else Color.LightGray)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        val link = SecureShareManager.generateSecureShareLink(
                            fileId = fileId,
                            fileName = fileName,
                            passcode = passcode.ifBlank { null },
                            expiryHours = expiryHours
                        )
                        generatedLink = link

                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Download $fileName via TeleDrive")
                            val pinText = if (passcode.isNotBlank()) "\n🔑 Access Passcode: $passcode" else ""
                            putExtra(Intent.EXTRA_TEXT, "Download file via TeleDrive Cloud (Expires in $expiryHours hrs):\n${link.publicUrl}$pinText")
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Secure Cloud Link"))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Generate & Share Protected Link 🔗", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
