package com.teledrive.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.DocumentAutoTagger
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.TextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * TelegramDocPublisherDialog — Formats and publishes scanned documents to Telegram Channels/Groups/Cloud
 */
@Composable
fun TelegramDocPublisherDialog(
    docFile: File,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val category = remember(docFile.path) { DocumentAutoTagger.getTag(context, docFile) }
    var customCaption by remember { mutableStateOf("Official document scanned with TeleDrive Scanner.") }
    var includeHashtags by remember { mutableStateOf(true) }
    var includeTimestamp by remember { mutableStateOf(true) }

    val formattedPost = remember(docFile, customCaption, includeHashtags, includeTimestamp) {
        buildString {
            append("📄 **${docFile.nameWithoutExtension}**\n")
            append("────────────────────\n")
            append("🏷️ **ক্যাটাগরি:** ${category.emoji} ${category.label}\n")
            append("📦 **আকার:** ${DeviceStorageManager.formatSize(docFile.length())}\n")
            if (includeTimestamp) {
                val now = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
                append("🕒 **তারিখ:** $now\n")
            }
            append("────────────────────\n")
            append("💬 $customCaption\n\n")
            if (includeHashtags) {
                append("#TeleDrive #Document #${category.name.lowercase()} #TeleDriveScanner")
            }
        }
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
                .padding(20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "✈️ টেলিগ্রাম চ্যানেল পাবলিশার",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            docFile.name,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Post Preview Box
                Text("পোস্ট প্রিভিউ (Telegram Formatting):", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formattedPost,
                        color = Color(0xFFE2E8F0),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Custom Caption Input
                OutlinedTextField(
                    value = customCaption,
                    onValueChange = { customCaption = it },
                    label = { Text("ক্যাপশন বা বিবরণ", fontSize = 12.sp, color = TextSecondary) },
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

                Spacer(modifier = Modifier.height(10.dp))

                // Toggles
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = includeHashtags,
                            onCheckedChange = { includeHashtags = it },
                            colors = CheckboxDefaults.colors(checkedColor = BrandAccent)
                        )
                        Text("হ্যাশট্যাগ", color = Color.White, fontSize = 12.sp)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = includeTimestamp,
                            onCheckedChange = { includeTimestamp = it },
                            colors = CheckboxDefaults.colors(checkedColor = BrandAccent)
                        )
                        Text("টাইমস্ট্যাম্প", color = Color.White, fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Copy Post Text
                    Button(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cb.setPrimaryClip(ClipData.newPlainText("Telegram Post", formattedPost))
                            Toast.makeText(context, "টেক্সট কপি হয়েছে! 📋", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = BrandAccent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("কপি", color = BrandAccent, fontSize = 13.sp)
                    }

                    // Send Directly to Telegram
                    Button(
                        onClick = {
                            try {
                                val uri: Uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    docFile
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_TEXT, formattedPost)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    setPackage("org.telegram.messenger")
                                }
                                context.startActivity(sendIntent)
                            } catch (e: Exception) {
                                // Fallback to universal chooser
                                val universal = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    val uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        docFile
                                    )
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_TEXT, formattedPost)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(universal, "টেলিগ্রামে পাঠান"))
                            }
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF229ED9)), // Telegram Blue
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("টেলিগ্রাম ✈️", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
