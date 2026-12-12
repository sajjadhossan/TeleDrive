package com.teledrive.app.ui.components

import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Restore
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
import com.teledrive.app.model.FileItem
import com.teledrive.app.storage.RecycleBinManager
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.DangerRed
import com.teledrive.app.ui.theme.SuccessGreen
import com.teledrive.app.ui.theme.SurfaceDark
import java.io.File

@Composable
fun RecycleBinDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var trashedItems by remember { mutableStateOf<List<FileItem>>(emptyList()) }

    LaunchedEffect(Unit) {
        trashedItems = RecycleBinManager.listTrash(context)
    }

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
                    .padding(20.dp)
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
                                .background(DangerRed.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🗑️", fontSize = 20.sp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Recycle Bin", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                            Text("Auto-deleted after 30 days", fontSize = 11.sp, color = Color.Gray)
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                if (trashedItems.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                RecycleBinManager.emptyTrash(context)
                                trashedItems = emptyList()
                                Toast.makeText(context, "Recycle Bin Emptied", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = DangerRed, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Empty Bin", color = DangerRed, fontSize = 12.sp)
                        }
                    }
                }

                if (trashedItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("♻️", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Recycle Bin is Empty", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                            Text("Deleted files stay here for 30 days before permanent wipe.", fontSize = 12.sp, color = Color.Gray)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(trashedItems) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, fontWeight = FontWeight.Medium, color = Color.White, fontSize = 14.sp, maxLines = 1)
                                        Text(item.formattedSize, fontSize = 11.sp, color = Color.Gray)
                                    }

                                    IconButton(
                                        onClick = {
                                            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                                            val restored = RecycleBinManager.restoreItem(context, File(item.path), downloads)
                                            trashedItems = RecycleBinManager.listTrash(context)
                                            Toast.makeText(
                                                context,
                                                if (restored) "Restored to its original location 📥" else "Could not restore item",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Restore, contentDescription = "Restore", tint = SuccessGreen)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
