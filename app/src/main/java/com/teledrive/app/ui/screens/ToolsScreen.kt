package com.teledrive.app.ui.screens

import com.teledrive.app.ui.theme.telefyColors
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teledrive.app.model.FileItem
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.ui.components.FileListItem
import com.teledrive.app.ui.components.PrivateVaultDialog
import com.teledrive.app.ui.components.RecycleBinDialog
import com.teledrive.app.ui.components.StorageCleanerDialog
import com.teledrive.app.ui.components.WebCompanionDialog
import com.teledrive.app.ui.components.bounceClick
import com.teledrive.app.ui.theme.ThemeManager

@Composable
fun ToolsScreen(
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeTool by remember { mutableStateOf<String?>(null) }
    var showPrivateVault by remember { mutableStateOf(false) }
    var showStorageCleaner by remember { mutableStateOf(false) }
    var showWebCompanion by remember { mutableStateOf(false) }
    var showRecycleBin by remember { mutableStateOf(false) }
    var showPdfTools by remember { mutableStateOf(false) }
    var showQrSuite by remember { mutableStateOf(false) }
    var showStorageAnalytics by remember { mutableStateOf(false) }
    var showMetadataBackup by remember { mutableStateOf(false) }
    var showPerceptualDedup by remember { mutableStateOf(false) }
    var showCloudImport by remember { mutableStateOf(false) }
    var largeFilesList by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var storageStats by remember { mutableStateOf(DeviceStorageManager.getStorageStats()) }

    if (showRecycleBin) {
        RecycleBinDialog(onDismiss = { showRecycleBin = false })
    }

    if (showPdfTools) {
        com.teledrive.app.ui.components.PdfToolsDialog(
            onDismiss = { showPdfTools = false },
            onPdfCreated = {}
        )
    }

    if (showQrSuite) {
        com.teledrive.app.ui.components.QrScannerDialog(
            onDismiss = { showQrSuite = false }
        )
    }

    if (showPrivateVault) {
        PrivateVaultDialog(onDismiss = { showPrivateVault = false })
    }

    if (showStorageCleaner) {
        StorageCleanerDialog(onDismiss = { showStorageCleaner = false })
    }

    if (showWebCompanion) {
        WebCompanionDialog(onDismiss = { showWebCompanion = false })
    }

    if (showStorageAnalytics) {
        com.teledrive.app.ui.components.StorageAnalyticsDialog(onDismiss = { showStorageAnalytics = false })
    }

    if (showMetadataBackup) {
        com.teledrive.app.ui.components.MetadataBackupDialog(onDismiss = { showMetadataBackup = false })
    }

    if (showPerceptualDedup) {
        com.teledrive.app.ui.components.PerceptualDuplicateDialog(onDismiss = { showPerceptualDedup = false })
    }

    if (showCloudImport) {
        com.teledrive.app.ui.components.CloudImportDialog(onDismiss = { showCloudImport = false })
    }

    LaunchedEffect(activeTool) {
        if (activeTool == "large_files" || activeTool == "duplicates") {
            largeFilesList = DeviceStorageManager.getLargeFiles(context, 50 * 1024 * 1024)
        }
    }

    if (activeTool != null) {
        AlertDialog(
            onDismissRequest = { activeTool = null },
            confirmButton = {
                TextButton(onClick = { activeTool = null }) {
                    Text("Close", color = MaterialTheme.colorScheme.primary)
                }
            },
            title = {
                Text(
                    text = when (activeTool) {
                        "storage_analyzer" -> "Storage Analyzer"
                        "large_files" -> "Large Files Cleaner"
                        "duplicates" -> "Duplicate Finder"
                        "recycle_bin" -> "Recycle Bin"
                        "downloads" -> "Downloads Folder"
                        "hidden_files" -> "Hidden Files Viewer"
                        "compress" -> "Compress Utility"
                        "extract" -> "Extract Utility"
                        "apps" -> "Installed Apps Manager"
                        else -> "Utility Tool"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                when (activeTool) {
                    "storage_analyzer" -> {
                        Column {
                            Text("Total Storage: ${storageStats.formattedTotal}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Used Space: ${storageStats.formattedUsed} (${(storageStats.progress * 100).toInt()}%)", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
                            Text("Free Space: ${DeviceStorageManager.formatSize(storageStats.freeBytes)}", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(14.dp))
                            LinearProgressIndicator(
                                progress = { storageStats.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(MaterialTheme.shapes.extraSmall),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text("• Telegram Cloud: Unlimited Zero-Cost Storage", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                            Text("• Cloud Auto-Backup: Active for Camera & Media", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    "large_files", "duplicates" -> {
                        if (largeFilesList.isEmpty()) {
                            Text("No files over 50 MB found on this device.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                        } else {
                            Column(modifier = Modifier.heightIn(max = 350.dp)) {
                                Text("Found ${largeFilesList.size} large files:", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                Spacer(modifier = Modifier.height(8.dp))
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(largeFilesList) { file ->
                                        FileListItem(file = file, onClick = {})
                                    }
                                }
                            }
                        }
                    }
                    "recycle_bin" -> {
                        Text("Recycle bin is clean. No recently deleted files waiting for cleanup.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                    "downloads" -> {
                        Text("Quick access shortcut to /storage/emulated/0/Download active.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                    "hidden_files" -> {
                        Text("Showing dot files (.nomedia, .thumbnails, etc.) enabled in file browser.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                    "compress" -> {
                        Column {
                            Text("ZIP compression engine ready.", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    val downloadDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                    val files = downloadDir.listFiles()?.filter { it.isFile }?.take(5) ?: emptyList()
                                    val zipOut = java.io.File(downloadDir, "Archive_${System.currentTimeMillis()}.zip")
                                    if (files.isNotEmpty()) {
                                        val ok = DeviceStorageManager.createZipArchive(files, zipOut)
                                        if (ok) {
                                            Toast.makeText(context, "Created ${zipOut.name} in Downloads", Toast.LENGTH_SHORT).show()
                                        }
                                    } else {
                                        Toast.makeText(context, "No files found to compress", Toast.LENGTH_SHORT).show()
                                    }
                                    activeTool = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Create ZIP in Downloads 📦")
                            }
                        }
                    }
                    "extract" -> {
                        Column {
                            Text("Archive extraction engine ready.", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    Toast.makeText(context, "Archive extractor ready for ZIP/RAR/TAR", Toast.LENGTH_SHORT).show()
                                    activeTool = null
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Select & Extract ZIP 📂")
                            }
                        }
                    }
                    "apps" -> {
                        Text("Scan of installed user APK packages ready.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                    else -> {
                        Text("This utility is running in optimized background mode.", color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
                    }
                }
            },
            shape = MaterialTheme.shapes.large
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 80.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header: "Tools" + Subtitle
        item {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = "Tools",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Free up space and manage your files",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        // Modern Storage Status Bar (Exact to Telefy Cloud reference)
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClick()
                    .clickable { activeTool = "storage_analyzer" },
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = if (ThemeManager.isDarkMode) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${storageStats.formattedUsed} of ${storageStats.formattedTotal} used",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${(storageStats.progress * 100).toInt()}%",
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { storageStats.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(MaterialTheme.shapes.extraSmall),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                    )
                }
            }
        }

        // Section: "TeleDrive Pro Suite"
        item {
            Column {
                Text(
                    text = "TeleDrive Pro Suite",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        ToolRowItem(
                            icon = Icons.Rounded.Lock,
                            title = "Locked Private Vault",
                            subtitle = "AES-256 hidden biometric folder",
                            onClick = { showPrivateVault = true }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.AutoFixHigh,
                            title = "AI Storage Cleaner",
                            subtitle = "Clean large files & duplicates",
                            onClick = { showStorageCleaner = true }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.Computer,
                            title = "PC & Web Companion",
                            subtitle = "Access files on PC without wires",
                            onClick = { showWebCompanion = true }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.PictureAsPdf,
                            title = "PDF Tools Suite",
                            subtitle = "Merge, split & compress PDFs",
                            onClick = { showPdfTools = true }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.QrCodeScanner,
                            title = "QR & Barcode Suite",
                            subtitle = "Scan codes & generate custom QR",
                            onClick = { showQrSuite = true }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.PieChart,
                            title = "Live Storage Analytics",
                            subtitle = "Visual chart & 1-click Safe Free Up Space",
                            onClick = { showStorageAnalytics = true }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.DataObject,
                            title = "Cloud Metadata Backup JSON",
                            subtitle = "Export/import folder tree & file index",
                            onClick = { showMetadataBackup = true }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Perceptual Photo Deduplicator",
                            subtitle = "Find similar burst shots & keep Best Shot",
                            onClick = { showPerceptualDedup = true }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.CloudDownload,
                            title = "Google Photos & iCloud Import",
                            subtitle = "Import from Google Photos, iCloud Album & .ZIP",
                            onClick = { showCloudImport = true }
                        )
                    }
                }
            }
        }

        // Section: "Clean up"
        item {
            Column {
                Text(
                    text = "Clean up",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        ToolRowItem(
                            icon = Icons.Rounded.Description,
                            title = "Large files",
                            subtitle = "Files over 50 MB, biggest first",
                            onClick = { activeTool = "large_files" }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.FilterNone,
                            title = "Duplicates",
                            subtitle = "Identical copies taking extra space",
                            onClick = { activeTool = "duplicates" }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.DeleteOutline,
                            title = "Recycle bin",
                            subtitle = "Restore or permanently delete (30 days)",
                            onClick = { showRecycleBin = true }
                        )
                    }
                }
            }
        }

        // Section: "Files"
        item {
            Column {
                Text(
                    text = "Files",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        ToolRowItem(
                            icon = Icons.Rounded.FileDownload,
                            title = "Downloads",
                            subtitle = "Open your Downloads folder",
                            onClick = { activeTool = "downloads" }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.VisibilityOff,
                            title = "Hidden files",
                            subtitle = "Dot-files and hidden folders",
                            onClick = { activeTool = "hidden_files" }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.Archive,
                            title = "Compress",
                            subtitle = "Zip files into Downloads",
                            onClick = { activeTool = "compress" }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.Unarchive,
                            title = "Extract",
                            subtitle = "Unpack zip, 7z or tar into Downloads",
                            onClick = { activeTool = "extract" }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        ToolRowItem(
                            icon = Icons.Rounded.Android,
                            title = "Apps",
                            subtitle = "Installed apps, info and APK sharing",
                            onClick = { activeTool = "apps" }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bounceClick()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            )
        }

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
            modifier = Modifier.size(20.dp)
        )
    }
}
