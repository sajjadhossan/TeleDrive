package com.teledrive.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.CamScannerEngine
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.PdfToolsManager
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen
import com.teledrive.app.ui.theme.SurfaceDark
import java.io.File

@Composable
fun PdfToolsDialog(
    onDismiss: () -> Unit,
    onPdfCreated: () -> Unit
) {
    val context = LocalContext.current
    var activeTab by remember { mutableStateOf("merge") } // "merge", "split", "compress"
    var availablePdfs by remember {
        val root = CamScannerEngine.getScannerRootDir(context)
        val allFiles = mutableListOf<File>()
        root.walkTopDown().forEach { if (it.isFile && it.extension.equals("pdf", ignoreCase = true)) allFiles.add(it) }
        mutableStateOf(allFiles.toList())
    }

    // Merge State
    val selectedFilesForMerge = remember { mutableStateListOf<File>() }

    // Split State
    var selectedFileForSplit by remember { mutableStateOf<File?>(null) }
    var splitStartPage by remember { mutableStateOf("1") }
    var splitEndPage by remember { mutableStateOf("2") }

    // Compress State
    var selectedFileForCompress by remember { mutableStateOf<File?>(null) }
    var compressionLevel by remember { mutableStateOf("medium") } // "medium", "high"
    var isProcessing by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF090E17)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🧰 PDF Tools Suite", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Navigation Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "merge" to "📑 Merge PDFs",
                        "split" to "✂️ Split PDF",
                        "compress" to "📦 Compress"
                    ).forEach { (tabKey, title) ->
                        val isSelected = activeTab == tabKey
                        Button(
                            onClick = { activeTab = tabKey },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) BrandAccent else Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 4.dp)
                        ) {
                            Text(title, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, color = Color.White, maxLines = 1)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Tab 1: Merge PDFs
                if (activeTab == "merge") {
                    Text("Select 2 or more PDF files to combine into 1 document:", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(availablePdfs) { file ->
                            val isChecked = selectedFilesForMerge.contains(file)
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isChecked) selectedFilesForMerge.remove(file) else selectedFilesForMerge.add(file)
                                    },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isChecked) Color(0xFF1E3A8A) else SurfaceDark
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { checked ->
                                            if (checked) selectedFilesForMerge.add(file) else selectedFilesForMerge.remove(file)
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(file.name, fontWeight = FontWeight.Medium, color = Color.White, fontSize = 13.sp, maxLines = 1)
                                        Text(DeviceStorageManager.formatSize(file.length()), color = Color.Gray, fontSize = 11.sp)
                                    }
                                    if (isChecked) {
                                        val idx = selectedFilesForMerge.indexOf(file)
                                        Row {
                                            IconButton(
                                                onClick = {
                                                    if (idx > 0) {
                                                        val prev = selectedFilesForMerge[idx - 1]
                                                        selectedFilesForMerge[idx - 1] = file
                                                        selectedFilesForMerge[idx] = prev
                                                    }
                                                },
                                                enabled = idx > 0,
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Move Up", tint = if (idx > 0) Color.White else Color.DarkGray)
                                            }
                                            IconButton(
                                                onClick = {
                                                    if (idx < selectedFilesForMerge.size - 1) {
                                                        val next = selectedFilesForMerge[idx + 1]
                                                        selectedFilesForMerge[idx + 1] = file
                                                        selectedFilesForMerge[idx] = next
                                                    }
                                                },
                                                enabled = idx < selectedFilesForMerge.size - 1,
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Move Down", tint = if (idx < selectedFilesForMerge.size - 1) Color.White else Color.DarkGray)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            if (selectedFilesForMerge.size >= 2) {
                                isProcessing = true
                                val root = CamScannerEngine.getScannerRootDir(context)
                                val target = File(root, "Merged_${System.currentTimeMillis()}.pdf")
                                val success = PdfToolsManager.mergePdfs(selectedFilesForMerge.toList(), target)
                                isProcessing = false
                                if (success) {
                                    Toast.makeText(context, "PDFs Merged Successfully! 📑✨", Toast.LENGTH_SHORT).show()
                                    onPdfCreated()
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, "Failed to merge PDFs", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Please select at least 2 PDFs", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        enabled = selectedFilesForMerge.size >= 2 && !isProcessing
                    ) {
                        Text("Merge (${selectedFilesForMerge.size}) PDFs", fontWeight = FontWeight.Bold)
                    }
                }

                // Tab 2: Split PDF
                if (activeTab == "split") {
                    Text("Select a PDF and specify the page range to extract:", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(availablePdfs) { file ->
                            val isSelected = selectedFileForSplit == file
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFileForSplit = file },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) BrandAccent.copy(alpha = 0.25f) else SurfaceDark
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = isSelected, onClick = { selectedFileForSplit = file })
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(file.name, fontWeight = FontWeight.Medium, color = Color.White, fontSize = 13.sp, maxLines = 1)
                                        Text(DeviceStorageManager.formatSize(file.length()), color = Color.Gray, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = splitStartPage,
                            onValueChange = { splitStartPage = it },
                            label = { Text("From Page") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                        OutlinedTextField(
                            value = splitEndPage,
                            onValueChange = { splitEndPage = it },
                            label = { Text("To Page") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            val splitFile = selectedFileForSplit
                            if (splitFile != null) {
                                val s = splitStartPage.toIntOrNull() ?: 1
                                val e = splitEndPage.toIntOrNull() ?: 2
                                val root = CamScannerEngine.getScannerRootDir(context)
                                val target = File(root, "Split_P${s}_to_P${e}_${System.currentTimeMillis()}.pdf")
                                val success = PdfToolsManager.splitPdf(splitFile, s, e, target)
                                if (success) {
                                    Toast.makeText(context, "Page Range Extracted! ✂️📄", Toast.LENGTH_SHORT).show()
                                    onPdfCreated()
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, "Could not extract pages", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Please select a PDF file first", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        enabled = selectedFileForSplit != null
                    ) {
                        Text("Extract Specified Pages", fontWeight = FontWeight.Bold)
                    }
                }

                // Tab 3: Compress PDF
                if (activeTab == "compress") {
                    Text("Select a PDF to compress and reduce file size:", fontSize = 12.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(10.dp))

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(availablePdfs) { file ->
                            val isSelected = selectedFileForCompress == file
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedFileForCompress = file },
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isSelected) SuccessGreen.copy(alpha = 0.25f) else SurfaceDark
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = isSelected, onClick = { selectedFileForCompress = file })
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(file.name, fontWeight = FontWeight.Medium, color = Color.White, fontSize = 13.sp, maxLines = 1)
                                        Text("Original Size: ${DeviceStorageManager.formatSize(file.length())}", color = SuccessGreen, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center
                    ) {
                        listOf("medium" to "Medium (Good Quality)", "high" to "High (Smallest Size)").forEach { (lvl, title) ->
                            val isSelected = compressionLevel == lvl
                            Button(
                                onClick = { compressionLevel = lvl },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) BrandAccent else Color(0xFF1E293B)
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.padding(horizontal = 4.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(title, fontSize = 11.sp, color = Color.White)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = {
                            val compressFile = selectedFileForCompress
                            if (compressFile != null) {
                                isProcessing = true
                                val root = CamScannerEngine.getScannerRootDir(context)
                                val target = File(root, "Compressed_${compressFile.name}")
                                val (success, savedBytes) = PdfToolsManager.compressPdf(
                                    compressFile,
                                    target,
                                    compressionLevel
                                )
                                isProcessing = false
                                if (success) {
                                    val savedStr = DeviceStorageManager.formatSize(savedBytes)
                                    Toast.makeText(context, "Compressed! Saved $savedStr 📦✨", Toast.LENGTH_LONG).show()
                                    onPdfCreated()
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, "Compression failed", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "Please select a PDF to compress", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        enabled = selectedFileForCompress != null && !isProcessing
                    ) {
                        Text(if (isProcessing) "Compressing..." else "Compress PDF Now", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
