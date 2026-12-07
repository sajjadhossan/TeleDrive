package com.teledrive.app.ui.components

import android.graphics.Bitmap
import android.graphics.Matrix
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.ScannerPageModel
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.TextSecondary

/**
 * PdfPageGridDialog — CamScanner Pro Page Management Grid
 * Overview of all pages in a 2-column or 3-column grid with Rotate, Duplicate, Delete, and Reorder actions
 */
@Composable
fun PdfPageGridDialog(
    pages: List<ScannerPageModel>,
    onDismiss: () -> Unit,
    onPagesUpdated: (List<ScannerPageModel>) -> Unit
) {
    val context = LocalContext.current
    val currentPages = remember { mutableStateListOf<ScannerPageModel>().apply { addAll(pages) } }
    val selectedIndices = remember { mutableStateListOf<Int>() }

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
                            "📑 পেজ ম্যানেজমেন্ট গ্রিড",
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "মোট ${currentPages.size}টি পাতা • সাজান, ঘোরান অথবা ডিলিট করুন",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(
                            onClick = {
                                if (selectedIndices.size == currentPages.size) {
                                    selectedIndices.clear()
                                } else {
                                    selectedIndices.clear()
                                    selectedIndices.addAll(currentPages.indices)
                                }
                            },
                            modifier = Modifier.background(Color(0xFF1E293B), CircleShape)
                        ) {
                            Icon(
                                if (selectedIndices.size == currentPages.size) Icons.Rounded.Deselect else Icons.Rounded.SelectAll,
                                contentDescription = "Select All",
                                tint = BrandAccent
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.background(Color(0xFF1E293B), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Batch action bar when items are selected
                if (selectedIndices.isNotEmpty()) {
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${selectedIndices.size}টি পাতা নির্বাচিত",
                                color = BrandAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                // Rotate selected
                                IconButton(
                                    onClick = {
                                        selectedIndices.forEach { idx ->
                                            val p = currentPages[idx]
                                            val rot = rotateBitmap(p.filteredBitmap, 90f)
                                            val rotRaw = rotateBitmap(p.rawBitmap, 90f)
                                            currentPages[idx] = p.copy(filteredBitmap = rot, rawBitmap = rotRaw)
                                        }
                                        Toast.makeText(context, "ঘোরানো সম্পন্ন! 🔄", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate", tint = Color.White, modifier = Modifier.size(18.dp))
                                }

                                // Delete selected
                                IconButton(
                                    onClick = {
                                        if (currentPages.size <= selectedIndices.size) {
                                            Toast.makeText(context, "সব পাতা মোছা যাবে না", Toast.LENGTH_SHORT).show()
                                            return@IconButton
                                        }
                                        val toRemove = selectedIndices.sortedDescending().map { currentPages[it] }
                                        toRemove.forEach { currentPages.remove(it) }
                                        selectedIndices.clear()
                                        Toast.makeText(context, "মুছে ফেলা হয়েছে! 🗑️", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Grid View of All Pages
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    itemsIndexed(currentPages) { index, page ->
                        val isSelected = selectedIndices.contains(index)
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) BrandAccent.copy(alpha = 0.2f) else Color(0xFF1E293B)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) BrandAccent else Color(0xFF334155),
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    if (isSelected) selectedIndices.remove(index)
                                    else selectedIndices.add(index)
                                }
                        ) {
                            Column {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .background(Color.Black)
                                ) {
                                    Image(
                                        bitmap = page.filteredBitmap.asImageBitmap(),
                                        contentDescription = "Page ${index + 1}",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )

                                    // Page Number Chip
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp)
                                            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("${index + 1}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }

                                    // Selection Checkbox
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                    ) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                if (checked) selectedIndices.add(index)
                                                else selectedIndices.remove(index)
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = BrandAccent, uncheckedColor = Color.White)
                                        )
                                    }
                                }

                                // Per-page Toolbar
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Move Left / Right
                                    Row {
                                        if (index > 0) {
                                            IconButton(
                                                onClick = {
                                                    val tmp = currentPages[index]
                                                    currentPages[index] = currentPages[index - 1]
                                                    currentPages[index - 1] = tmp
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Rounded.ArrowBack, contentDescription = "Move Left", tint = TextSecondary, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                        if (index < currentPages.size - 1) {
                                            IconButton(
                                                onClick = {
                                                    val tmp = currentPages[index]
                                                    currentPages[index] = currentPages[index + 1]
                                                    currentPages[index + 1] = tmp
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(Icons.Rounded.ArrowForward, contentDescription = "Move Right", tint = TextSecondary, modifier = Modifier.size(15.dp))
                                            }
                                        }
                                    }

                                    Row {
                                        // Rotate 90
                                        IconButton(
                                            onClick = {
                                                val p = currentPages[index]
                                                val rot = rotateBitmap(p.filteredBitmap, 90f)
                                                val rotRaw = rotateBitmap(p.rawBitmap, 90f)
                                                currentPages[index] = p.copy(filteredBitmap = rot, rawBitmap = rotRaw)
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate", tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                                        }

                                        // Duplicate
                                        IconButton(
                                            onClick = {
                                                val copy = currentPages[index].copy()
                                                currentPages.add(index + 1, copy)
                                                Toast.makeText(context, "পাতা ডুপ্লিকেট করা হয়েছে! 📑", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                                        }

                                        // Delete
                                        IconButton(
                                            onClick = {
                                                if (currentPages.size > 1) {
                                                    currentPages.removeAt(index)
                                                } else {
                                                    Toast.makeText(context, "কমপক্ষে ১টি পাতা থাকা প্রয়োজন", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Save / Update Button
                Button(
                    onClick = {
                        onPagesUpdated(currentPages.toList())
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Rounded.DoneAll, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("পরিবর্তন সংরক্ষণ করুন (${currentPages.size} পাতা) ✓", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }
        }
    }
}

private fun rotateBitmap(src: Bitmap, degrees: Float): Bitmap {
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
}
