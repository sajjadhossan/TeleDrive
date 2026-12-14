package com.teledrive.app.ui.screens

import com.teledrive.app.ui.theme.telefyColors
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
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
import com.teledrive.app.model.FileType
import com.teledrive.app.storage.AdvancedScannerFeatures
import com.teledrive.app.storage.CamScannerEngine
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.DocumentAutoTagger
import com.teledrive.app.storage.DocumentFolder
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.VaultLockManager
import com.teledrive.app.ui.components.BatchExportDialog
import com.teledrive.app.ui.components.CamScannerStudioDialog
import com.teledrive.app.ui.components.ShareableLinkDialog
import com.teledrive.app.ui.components.TelegramDocPublisherDialog
import com.teledrive.app.ui.components.VaultLockDialog
import com.teledrive.app.ui.components.bounceClick
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.io.File

@Composable
fun DocumentVaultScreen(
    onOpenFile: (FileItem) -> Unit,
    onBack: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    var currentFolder by remember { mutableStateOf<File?>(CamScannerEngine.getScannerRootDir(context)) }
    var folderList by remember { mutableStateOf<List<File>>(emptyList()) }
    var fileList by remember { mutableStateOf<List<File>>(emptyList()) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showCamScannerStudio by remember { mutableStateOf(false) }
    var showPdfTools by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var expiryTargetFile by remember { mutableStateOf<File?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showBatchExport by remember { mutableStateOf(false) }
    var shareTargetFile by remember { mutableStateOf<File?>(null) }
    var isVaultUnlocked by remember { mutableStateOf(!VaultLockManager.isVaultLockEnabled(context)) }
    var showLockDialog by remember { mutableStateOf(false) }
    var isSettingUpPin by remember { mutableStateOf(false) }
    var telegramPublishTargetFile by remember { mutableStateOf<File?>(null) }

    fun refresh() {
        val cur = currentFolder ?: CamScannerEngine.getScannerRootDir(context)
        folderList = cur.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name } ?: emptyList()
        fileList = cur.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    LaunchedEffect(currentFolder) {
        refresh()
    }

    if (showPdfTools) {
        com.teledrive.app.ui.components.PdfToolsDialog(
            onDismiss = { showPdfTools = false },
            onPdfCreated = { refresh() }
        )
    }

    if (showQrDialog) {
        com.teledrive.app.ui.components.QrScannerDialog(
            onDismiss = { showQrDialog = false }
        )
    }

    val expiryFile = expiryTargetFile
    if (expiryFile != null) {
        com.teledrive.app.ui.components.DocumentExpiryDialog(
            docFile = expiryFile,
            onDismiss = { expiryTargetFile = null },
            onSaved = { refresh() }
        )
    }

    if (showCamScannerStudio) {
        CamScannerStudioDialog(
            targetFolderName = currentFolder?.name ?: "Documents",
            onDismiss = { showCamScannerStudio = false },
            onPdfCreated = { refresh() }
        )
    }

    if (showBatchExport) {
        BatchExportDialog(
            vaultDir = currentFolder ?: CamScannerEngine.getScannerRootDir(context),
            onDismiss = { showBatchExport = false }
        )
    }

    val shareFile = shareTargetFile
    if (shareFile != null) {
        ShareableLinkDialog(
            file = shareFile,
            onDismiss = { shareTargetFile = null }
        )
    }

    if (showLockDialog) {
        VaultLockDialog(
            isSettingUp = isSettingUpPin,
            onDismiss = { showLockDialog = false },
            onUnlocked = {
                isVaultUnlocked = true
                showLockDialog = false
                refresh()
            }
        )
    }

    val publishFile = telegramPublishTargetFile
    if (publishFile != null) {
        TelegramDocPublisherDialog(
            docFile = publishFile,
            onDismiss = { telegramPublishTargetFile = null }
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Document Sub-Folder", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    placeholder = { Text("Folder Name (e.g. Invoices, NID, Office)") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            val cur = currentFolder ?: CamScannerEngine.getScannerRootDir(context)
                            val sub = File(cur, newFolderName.trim())
                            sub.mkdirs()
                            newFolderName = ""
                            showNewFolderDialog = false
                            refresh()
                            Toast.makeText(context, "Folder created!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 80.dp
            )
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val root = CamScannerEngine.getScannerRootDir(context)
                        if (currentFolder?.absolutePath != root.absolutePath && currentFolder?.parentFile != null) {
                            currentFolder = currentFolder?.parentFile
                        } else {
                            onBack()
                        }
                    },
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("Scanner Vault", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                    Text("📂 /${currentFolder?.name ?: "Documents"}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Vault Privacy PIN Lock Toggle Button
                val isLockedMode = VaultLockManager.isVaultLockEnabled(context)
                IconButton(
                    onClick = {
                        if (isLockedMode) {
                            if (isVaultUnlocked) {
                                isVaultUnlocked = false
                                Toast.makeText(context, "ভল্ট লক করা হয়েছে! 🔒", Toast.LENGTH_SHORT).show()
                            } else {
                                isSettingUpPin = false
                                showLockDialog = true
                            }
                        } else {
                            isSettingUpPin = true
                            showLockDialog = true
                        }
                    },
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(
                        imageVector = if (isLockedMode && !isVaultUnlocked) Icons.Rounded.Lock else if (isLockedMode) Icons.Rounded.LockOpen else Icons.Rounded.Key,
                        contentDescription = "Vault Security",
                        tint = if (isLockedMode && !isVaultUnlocked) MaterialTheme.telefyColors.danger else if (isLockedMode) MaterialTheme.telefyColors.warning else Color.LightGray,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // QR & Barcode Scanner Button
                IconButton(
                    onClick = { showQrDialog = true },
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = "QR Scanner", tint = MaterialTheme.telefyColors.success, modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Batch Export (ZIP with Watermark)
                IconButton(
                    onClick = { showBatchExport = true },
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Rounded.Archive, contentDescription = "Batch ZIP Export", tint = MaterialTheme.telefyColors.warning, modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.width(6.dp))

                // One-Tap Cloud Backup for all Vault Documents
                IconButton(
                    onClick = {
                        val allPdfs = (currentFolder ?: CamScannerEngine.getScannerRootDir(context))
                            .walkTopDown().filter { it.isFile && it.name.endsWith(".pdf", ignoreCase = true) }.toList()
                        if (allPdfs.isEmpty()) {
                            Toast.makeText(context, "ব্যাকআপ করার মতো কোনো PDF নেই", Toast.LENGTH_SHORT).show()
                        } else {
                            allPdfs.forEach { f ->
                                val fileItem = FileItem(
                                    id = f.absolutePath,
                                    name = f.name,
                                    path = f.absolutePath,
                                    sizeBytes = f.length(),
                                    lastModified = f.lastModified(),
                                    isDirectory = false,
                                    type = FileType.DOCUMENT
                                )
                                TransferManager.startUpload(context, fileItem, currentFolder?.name ?: "Documents")
                            }
                            Toast.makeText(context, "☁️ ${allPdfs.size}টি ডকুমেন্ট টেলিগ্রাম ক্লাউডে সিঙ্ক হচ্ছে!", Toast.LENGTH_LONG).show()
                        }
                    },
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = "Backup to Cloud", tint = MaterialTheme.telefyColors.cloud, modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.width(6.dp))

                // PDF Tools Suite Button
                IconButton(
                    onClick = { showPdfTools = true },
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Rounded.Handyman, contentDescription = "PDF Tools", tint = MaterialTheme.telefyColors.cloud, modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.width(6.dp))

                // New Sub-Folder Button
                IconButton(
                    onClick = { showNewFolderDialog = true },
                    modifier = Modifier
                        .size(38.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Launch CamScanner Camera Studio Button
                Button(
                    onClick = { showCamScannerStudio = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = MaterialTheme.shapes.small,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scan PDF", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search Documents Box
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search documents (NID, Bill, Invoice...)", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        val filteredFolders = remember(folderList, searchQuery) {
            if (searchQuery.isBlank()) folderList else folderList.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }
        val filteredFiles = remember(fileList, searchQuery) {
            if (searchQuery.isBlank()) fileList else fileList.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }

        if (!isVaultUnlocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    modifier = Modifier.fillMaxWidth(0.9f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(MaterialTheme.telefyColors.danger.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.telefyColors.danger, modifier = Modifier.size(32.dp))
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("ডকুমেন্ট ভল্ট লক করা", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "এই ফোল্ডারের ফাইলসমূহ দেখতে আপনার ৪-সংখ্যার সিকিউরিটি পিন দিন",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = {
                                isSettingUpPin = false
                                showLockDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ভল্ট আনলক করুন 🔓", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            // Folders Section
            if (filteredFolders.isNotEmpty()) {
                item {
                    Text("Sub-Folders (${filteredFolders.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                items(filteredFolders) { subFolder ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClick()
                            .clickable { currentFolder = subFolder },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📁", style = MaterialTheme.typography.headlineMedium)
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(subFolder.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                Text("${subFolder.listFiles()?.size ?: 0} items inside", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Scanned PDF Files Section
            if (filteredFiles.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Scanned PDF Documents (${filteredFiles.size})", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                items(filteredFiles) { pdfFile ->
                    val expiryInfo = remember(pdfFile.path) {
                        com.teledrive.app.storage.DocumentExpiryManager.getDocumentExpiry(context, pdfFile.absolutePath)
                    }
                    val docCategory = remember(pdfFile.path) {
                        DocumentAutoTagger.getTag(context, pdfFile)
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .bounceClick()
                            .clickable {
                                val item = FileItem(
                                    id = pdfFile.absolutePath,
                                    name = pdfFile.name,
                                    path = pdfFile.absolutePath,
                                    sizeBytes = pdfFile.length(),
                                    lastModified = pdfFile.lastModified(),
                                    isDirectory = false,
                                    type = FileType.DOCUMENT
                                )
                                onOpenFile(item)
                            },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(MaterialTheme.shapes.small)
                                        .background(Color(docCategory.colorHex).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(docCategory.emoji, style = MaterialTheme.typography.titleLarge)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(pdfFile.name, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                    // AI Category Badge
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .background(
                                                    Color(docCategory.colorHex).copy(alpha = 0.18f),
                                                    MaterialTheme.shapes.extraSmall
                                                )
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        ) {
                                            Text(
                                                docCategory.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(docCategory.colorHex),
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val timeFmt = remember(pdfFile.lastModified()) {
                                            val cal = Calendar.getInstance().apply { timeInMillis = pdfFile.lastModified() }
                                            val today = Calendar.getInstance()
                                            val yesterday = Calendar.getInstance().apply { add(Calendar.DATE, -1) }
                                            val tStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(pdfFile.lastModified()))
                                            when {
                                                cal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                                                cal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR) -> "Today, $tStr"
                                                cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
                                                cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR) -> "Yesterday, $tStr"
                                                else -> SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(pdfFile.lastModified()))
                                            }
                                        }
                                        Text(
                                            "$timeFmt • ${DeviceStorageManager.formatSize(pdfFile.length())}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (expiryInfo != null) {
                                        Text(
                                            "⏳ ${expiryInfo.statusText}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (expiryInfo.isExpired) MaterialTheme.telefyColors.danger else if (expiryInfo.daysRemaining <= 30) MaterialTheme.telefyColors.warning else MaterialTheme.telefyColors.success
                                        )
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Expiry Reminder Button
                                IconButton(
                                    onClick = { expiryTargetFile = pdfFile },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Event,
                                        contentDescription = "Set Expiry Reminder",
                                        tint = if (expiryInfo != null) MaterialTheme.telefyColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }

                                // Shareable Link Button
                                IconButton(
                                    onClick = { shareTargetFile = pdfFile },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Link, contentDescription = "Shareable Link", tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(17.dp))
                                }

                                // Telegram Channel Publisher Button
                                IconButton(
                                    onClick = { telegramPublishTargetFile = pdfFile },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Send, contentDescription = "Publish to Telegram", tint = MaterialTheme.telefyColors.cloud, modifier = Modifier.size(17.dp))
                                }

                                // Direct Wireless Print Button (WiFi / Bluetooth)
                                IconButton(
                                    onClick = { AdvancedScannerFeatures.printPdfDocument(context, pdfFile) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Print, contentDescription = "Print PDF", tint = Color.LightGray, modifier = Modifier.size(17.dp))
                                }

                                IconButton(
                                    onClick = { CamScannerEngine.sharePdfDocument(context, pdfFile) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share PDF", tint = MaterialTheme.telefyColors.cloud, modifier = Modifier.size(17.dp))
                                }
                                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (filteredFolders.isEmpty() && filteredFiles.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📑", style = MaterialTheme.typography.displayMedium)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Folder is Empty", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                            Text("Tap 'Scan PDF' to capture documents, or create sub-folders", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
        }
    }
}
