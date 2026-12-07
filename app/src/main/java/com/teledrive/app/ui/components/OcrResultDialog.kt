package com.teledrive.app.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen
import com.teledrive.app.ui.theme.SurfaceDark

@Composable
fun OcrResultDialog(
    extractedText: String,
    title: String = "Extracted Document Text (OCR)",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var selectedLanguage by remember { mutableStateOf("auto") } // "en", "bn", or "auto"
    var editableText by remember(extractedText) { mutableStateOf(extractedText) }

    val displayText = editableText

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0F172A),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .heightIn(max = 520.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Language Selector Chips (English & বাংলা)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Button(
                        onClick = { selectedLanguage = "en" },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedLanguage == "en") BrandAccent else Color(0xFF1E293B)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("English 🇬🇧", fontSize = 12.sp, color = Color.White)
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Button(
                        onClick = { selectedLanguage = "bn" },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedLanguage == "bn") SuccessGreen else Color(0xFF1E293B)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("বাংলা 🇧🇩", fontSize = 12.sp, color = Color.White)
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Button(
                        onClick = { selectedLanguage = "auto" },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selectedLanguage == "auto") Color(0xFF8B5CF6) else Color(0xFF1E293B)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Auto ✨", fontSize = 12.sp, color = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // #8 Receipt / Bill Expense OCR Summary
                val expenseAmounts = remember(displayText) {
                    val regex = Regex("""(?:৳|Tk\.?|BDT|\$|USD)\s*([0-9]+(?:,[0-9]{3})*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
                    regex.findAll(displayText).mapNotNull { m ->
                        m.groupValues[1].replace(",", "").toDoubleOrNull()
                    }.toList()
                }
                if (expenseAmounts.isNotEmpty()) {
                    val totalExpense = expenseAmounts.sum()
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🧾 Receipt Summary (${expenseAmounts.size} items)",
                                color = Color(0xFF6EE7B7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Total: ${String.format(java.util.Locale.US, "%.2f", totalExpense)}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                color = Color(0xFF38BDF8).copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                onClick = {
                                    try {
                                        val csv = buildString {
                                            appendLine("Item,Amount")
                                            expenseAmounts.forEachIndexed { idx, v ->
                                                appendLine("Item_${idx + 1},${String.format(java.util.Locale.US, "%.2f", v)}")
                                            }
                                            appendLine("Total,${String.format(java.util.Locale.US, "%.2f", totalExpense)}")
                                        }
                                        val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                        dir.mkdirs()
                                        val outFile = java.io.File(dir, "TeleDrive_Receipt_${System.currentTimeMillis()}.csv")
                                        outFile.writeText(csv)
                                        Toast.makeText(context, "📥 Saved CSV: ${outFile.name}", Toast.LENGTH_LONG).show()
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "CSV Error: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Text(
                                    text = "📥 CSV",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                Card(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                        val wordCount = remember(editableText) {
                            editableText.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
                        }
                        Text(
                            text = "Editable OCR • $wordCount words • ${editableText.length} chars",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        OutlinedTextField(
                            value = editableText,
                            onValueChange = { editableText = it },
                            textStyle = androidx.compose.ui.text.TextStyle(
                                color = Color.White,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 19.sp
                            ),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrandAccent.copy(alpha = 0.6f),
                                unfocusedBorderColor = Color(0xFF334155),
                                cursorColor = Color(0xFF38BDF8)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Copy Button
                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(editableText))
                            Toast.makeText(context, "Copied to Clipboard! 📋", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }

                    // Save .txt Button
                    Button(
                        onClick = {
                            try {
                                val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                dir.mkdirs()
                                val outFile = java.io.File(dir, "TeleDrive_OCR_${System.currentTimeMillis()}.txt")
                                outFile.writeText(editableText)
                                Toast.makeText(context, "Saved: ${outFile.name} 📝", Toast.LENGTH_LONG).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Save Error: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text("💾 .TXT", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 11.sp)
                    }

                    // Share Button
                    Button(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, editableText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share OCR Text"))
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color.Black)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share", fontWeight = FontWeight.Bold, color = Color.Black, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
