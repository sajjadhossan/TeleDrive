package com.teledrive.app.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.PdfToolsManager
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SurfaceDark
import com.teledrive.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * BatchExportDialog — Multi-select PDF files, apply watermark text to all pages, ZIP export
 */
@Composable
fun BatchExportDialog(
    vaultDir: File,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pdfFiles = remember {
        vaultDir.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".pdf", ignoreCase = true) }
            .toList()
    }

    val selectedFiles = remember { mutableStateListOf<File>() }
    var watermarkText by remember { mutableStateOf("TeleDrive") }
    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    var statusMsg by remember { mutableStateOf("") }
    var isDone by remember { mutableStateOf(false) }
    var outputZipPath by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF0F172A))
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            "📦 ব্যাচ ওয়াটারমার্ক ও ZIP Export",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 16.sp
                        )
                        Text(
                            "একাধিক PDF বেছে নিন — ওয়াটারমার্ক দিয়ে ZIP করুন",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    IconButton(onClick = { if (!isProcessing) onDismiss() }) {
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = TextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Select All / Deselect All
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${selectedFiles.size} / ${pdfFiles.size} ফাইল নির্বাচিত",
                        color = BrandAccent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            selectedFiles.clear()
                            selectedFiles.addAll(pdfFiles)
                        }) {
                            Text("সব", color = BrandAccent, fontSize = 12.sp)
                        }
                        TextButton(onClick = { selectedFiles.clear() }) {
                            Text("বাতিল", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // PDF file list
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (pdfFiles.isEmpty()) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("📂", fontSize = 36.sp)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("ভল্টে কোনো PDF নেই", color = TextSecondary, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                    items(pdfFiles) { file ->
                        val isSelected = selectedFiles.contains(file)
                        Card(
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) BrandAccent.copy(alpha = 0.18f)
                                else Color(0xFF1E293B)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isSelected) selectedFiles.remove(file)
                                    else selectedFiles.add(file)
                                }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("📄", fontSize = 20.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            file.name,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${(file.length() / 1024)} KB • ${file.parentFile?.name ?: ""}",
                                            color = TextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        if (checked) selectedFiles.add(file)
                                        else selectedFiles.remove(file)
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = BrandAccent,
                                        uncheckedColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Watermark text input
                OutlinedTextField(
                    value = watermarkText,
                    onValueChange = { watermarkText = it },
                    label = { Text("ওয়াটারমার্ক টেক্সট", color = TextSecondary, fontSize = 12.sp) },
                    leadingIcon = {
                        Text("🔏", fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp))
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandAccent,
                        unfocusedBorderColor = Color(0xFF334155),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Progress bar
                if (isProcessing) {
                    Column {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = BrandAccent,
                            trackColor = Color(0xFF1E293B)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(statusMsg, color = TextSecondary, fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Done result
                if (isDone && outputZipPath.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF064E3B))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("✅", fontSize = 20.sp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ZIP Export সম্পন্ন!", color = Color(0xFF34D399), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(File(outputZipPath).name, color = TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Export Button
                Button(
                    onClick = {
                        if (selectedFiles.isEmpty()) {
                            Toast.makeText(context, "কমপক্ষে ১টি PDF বেছে নিন", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        isProcessing = true
                        isDone = false
                        progress = 0f

                        scope.launch {
                            val result = withContext(Dispatchers.IO) {
                                batchWatermarkAndZip(
                                    context = context,
                                    files = selectedFiles.toList(),
                                    watermark = watermarkText.ifBlank { "TeleDrive" },
                                    onProgress = { prog, msg ->
                                        progress = prog
                                        statusMsg = msg
                                    }
                                )
                            }
                            isProcessing = false
                            outputZipPath = result ?: ""
                            isDone = result != null
                            if (result != null) {
                                Toast.makeText(context, "✅ ZIP তৈরি হয়েছে! 📦", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "❌ Export ব্যর্থ হয়েছে", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isProcessing && selectedFiles.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("প্রক্রিয়া চলছে...", color = Color.White, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Rounded.Archive, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("ওয়াটারমার্ক দিয়ে ZIP Export করুন", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private suspend fun batchWatermarkAndZip(
    context: Context,
    files: List<File>,
    watermark: String,
    onProgress: (Float, String) -> Unit
): String? {
    return try {
        val outputDir = File(context.cacheDir, "batch_export").apply { mkdirs() }
        val zipFile = File(
            context.getExternalFilesDir(null),
            "TeleDrive_BatchExport_${System.currentTimeMillis()}.zip"
        )

        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            files.forEachIndexed { index, file ->
                val progressFraction = index.toFloat() / files.size
                withContext(Dispatchers.Main) {
                    onProgress(progressFraction, "প্রক্রিয়া: ${file.name}")
                }

                // Apply watermark via PdfToolsManager, then add to zip
                val watermarked = try {
                    val wmOut = File(outputDir, "wm_${file.name}")
                    PdfToolsManager.addWatermark(
                        inputFile = file,
                        outputFile = wmOut,
                        watermarkText = watermark
                    )
                    wmOut
                } catch (e: Exception) {
                    file // fallback: include original
                }

                // Add to ZIP
                val entry = ZipEntry(watermarked.name)
                zos.putNextEntry(entry)
                FileInputStream(watermarked).use { fis ->
                    val buf = ByteArray(4096)
                    var n: Int
                    while (fis.read(buf).also { n = it } != -1) {
                        zos.write(buf, 0, n)
                    }
                }
                zos.closeEntry()
            }
            withContext(Dispatchers.Main) {
                onProgress(1f, "ZIP সংকোচন সম্পন্ন...")
            }
        }

        zipFile.absolutePath
    } catch (e: Exception) {
        null
    }
}
