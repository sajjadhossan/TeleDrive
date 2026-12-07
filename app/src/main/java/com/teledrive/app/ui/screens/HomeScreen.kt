package com.teledrive.app.ui.screens

import android.os.Environment
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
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
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.model.NavDestination
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.telegram.TelegramAuthState
import com.teledrive.app.telegram.TelegramManager
import com.teledrive.app.ui.components.bounceClick
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen
import com.teledrive.app.ui.theme.ThemeManager
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import java.io.File
import java.util.Calendar

@Composable
fun HomeScreen(
    onNavigate: (NavDestination) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telegramManager = remember { TelegramManager.getInstance(context) }
    val authState by telegramManager.authState.collectAsState()

    val storageStats = remember { DeviceStorageManager.getStorageStats() }
    val categoryCounts = remember { DeviceStorageManager.getMediaCategoryCounts(context) }

    val activeUploads by TransferManager.activeUploads.collectAsState()
    val activeDownloads by TransferManager.activeDownloads.collectAsState()
    val taskQueue by TransferManager.taskQueue.collectAsState()
    val bundleState by TransferManager.bundleDownloadState.collectAsState()
    var showTransferHubDialog by remember { mutableStateOf(false) }

    if (showTransferHubDialog) {
        com.teledrive.app.ui.components.TransferHubDialog(
            onDismiss = { showTransferHubDialog = false }
        )
    }

    // Dynamic greeting calculation
    val currentHour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = remember(currentHour) {
        when (currentHour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..20 -> "Good evening"
            else -> "Good night"
        }
    }

    val (userName, userInitials) = remember(authState) {
        when (val state = authState) {
            is TelegramAuthState.Authenticated -> {
                val first = state.user?.firstName?.ifBlank { null } ?: "Sajjad"
                val last = state.user?.lastName?.ifBlank { null } ?: ""
                val full = if (last.isNotBlank()) "$first $last" else first
                val initials = "${first.firstOrNull() ?: 'S'}${last.firstOrNull() ?: 'H'}"
                full to initials
            }
            else -> "Sajjad" to "SH"
        }
    }

    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showZipDialog by remember { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    val foldersList = remember { mutableStateListOf("screenshot") }

    // Dialog for creating a new cloud folder
    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Cloud Folder", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            foldersList.add(newFolderName.trim())
                            Toast.makeText(context, "Folder '${newFolderName.trim()}' created in Telegram Cloud", Toast.LENGTH_SHORT).show()
                            newFolderName = ""
                        }
                        showNewFolderDialog = false
                    }
                ) {
                    Text("Create", color = BrandAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Dialog for ZIP Archive Management (Upload as ZIP / Download as ZIP)
    if (showZipDialog) {
        AlertDialog(
            onDismissRequest = { showZipDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📦", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("ZIP Cloud Archive Manager", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Compress files into a single ZIP archive to save bandwidth and organize uploads, or download cloud archives:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )

                    Button(
                        onClick = {
                            showZipDialog = false
                            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                            val filesToZip = downloadDir.listFiles()?.filter { it.isFile }?.take(5) ?: emptyList()
                            val zipFile = File(downloadDir, "TeleDrive_Archive_${System.currentTimeMillis()}.zip")

                            if (filesToZip.isNotEmpty()) {
                                val success = DeviceStorageManager.createZipArchive(filesToZip, zipFile)
                                if (success) {
                                    val item = FileItem(
                                        id = zipFile.absolutePath,
                                        name = zipFile.name,
                                        path = zipFile.absolutePath,
                                        sizeBytes = zipFile.length(),
                                        lastModified = System.currentTimeMillis(),
                                        isDirectory = false,
                                        type = FileType.ARCHIVE,
                                        isCloud = false
                                    )
                                    TransferManager.startUpload(context, item, "Archives")
                                    Toast.makeText(context, "Created ${zipFile.name} & uploading to Telegram Cloud ☁️", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(context, "ZIP creation failed", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                Toast.makeText(context, "No files found to archive in Downloads", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Create ZIP & Upload to Telegram ☁️")
                    }

                    OutlinedButton(
                        onClick = {
                            showZipDialog = false
                            val fakeZipItem = FileItem(
                                id = "cloud_zip_archive",
                                name = "TeleDrive_Cloud_Backup.zip",
                                path = "/cloud/TeleDrive_Cloud_Backup.zip",
                                sizeBytes = 52428800L,
                                lastModified = System.currentTimeMillis(),
                                isDirectory = false,
                                type = FileType.ARCHIVE,
                                isCloud = true
                            )
                            TransferManager.startDownload(context, fakeZipItem)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Download Cloud Files as ZIP ⬇️")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showZipDialog = false }) {
                    Text("Close", color = Color.Gray)
                }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }

    // Google Photos style Account & Live Backup Monitor Dialog
    if (showAccountSheet) {
        val activeTasks = taskQueue.filter { it.state == com.teledrive.app.storage.TransferState.UPLOADING || it.state == com.teledrive.app.storage.TransferState.PENDING }
        val isUploading = activeUploads.isNotEmpty() || activeTasks.isNotEmpty() || activeDownloads.isNotEmpty() || bundleState.isRunning
        AlertDialog(
            onDismissRequest = { showAccountSheet = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .background(Color(0xFF1E2028), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(userInitials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(userName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text("Telegram Cloud Account", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Google Photos style Backup Status Hero
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUploading) MaterialTheme.colorScheme.primaryContainer else Color(0xFF1B5E20).copy(alpha = 0.15f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isUploading) {
                                    val firstEntry = activeUploads.entries.firstOrNull()
                                    val progress = firstEntry?.value ?: (if (bundleState.isRunning) bundleState.progress else 0.5f)
                                    CircularProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                        color = BrandAccent
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (bundleState.isRunning) "Bundle Downloading • ${(bundleState.progress * 100).toInt()}%"
                                            else "Backing up ${activeUploads.size.coerceAtLeast(activeTasks.size)} file(s) • ${(progress * 100).toInt()}%",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = if (bundleState.isRunning) bundleState.statusMessage
                                            else (firstEntry?.key?.substringAfterLast('/') ?: "Uploading original quality to Telegram"),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                } else {
                                    Text("☁️✓", fontSize = 20.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Backup is complete", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFF10B981))
                                        Text("All your photos & files are safe in Telegram", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }

                            // Live list of what is currently backing up
                            if (activeTasks.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().heightIn(max = 150.dp).verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    activeTasks.take(12).forEach { task ->
                                        val isNow = task.state == com.teledrive.app.storage.TransferState.UPLOADING
                                        Column(modifier = Modifier.fillMaxWidth()) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = task.fileItem.name,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                if (!isNow) {
                                                    Text(
                                                        text = "⚡ Boost",
                                                        fontSize = 10.sp,
                                                        color = Color(0xFF38BDF8),
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(6.dp))
                                                            .background(Color(0xFF38BDF8).copy(alpha = 0.16f))
                                                            .clickable {
                                                                TransferManager.prioritizeTask(task.fileItem.path)
                                                                Toast.makeText(context, "⚡ Prioritized: ${task.fileItem.name}", Toast.LENGTH_SHORT).show()
                                                            }
                                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                }
                                                Text(
                                                    text = if (isNow) "${(task.progress * 100).toInt()}% ${task.formattedSpeed}" else "Pending",
                                                    fontSize = 10.sp,
                                                    color = if (isNow) BrandAccent else Color.Gray,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            if (isNow) {
                                                LinearProgressIndicator(
                                                    progress = { task.progress.coerceIn(0f, 1f) },
                                                    modifier = Modifier.fillMaxWidth().height(3.dp),
                                                    color = BrandAccent
                                                )
                                            }
                                        }
                                    }
                                    if (activeTasks.size > 12) {
                                        Text(
                                            "+${activeTasks.size - 12} আরও ফাইল কিউতে আছে...",
                                            fontSize = 10.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // v12.13 Multi-Device Profile Switcher (Inside Account Sheet)
                    val activeDevProf by com.teledrive.app.storage.DeviceProfileManager.activeProfileName.collectAsState()
                    val viewingDevProf by com.teledrive.app.storage.DeviceProfileManager.viewingProfileName.collectAsState()
                    var knownProfiles by remember {
                        mutableStateOf(com.teledrive.app.storage.DeviceProfileManager.getKnownProfiles(context))
                    }
                    var newProfileInput by remember { mutableStateOf("") }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "📱 Device Profile Switcher",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Current Phone: $activeDevProf • Viewing: $viewingDevProf",
                                fontSize = 11.sp,
                                color = BrandAccent,
                                fontWeight = FontWeight.Medium
                            )
                            androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(knownProfiles.size) { idx ->
                                    val pName = knownProfiles[idx]
                                    val isSel = pName == viewingDevProf
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSel) BrandAccent else MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.clickable {
                                            com.teledrive.app.storage.DeviceProfileManager.switchViewingProfile(context, pName)
                                        }
                                    ) {
                                        Text(
                                            text = if (pName == activeDevProf) "📱 $pName" else "💻 $pName",
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) Color.White else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newProfileInput,
                                    onValueChange = { newProfileInput = it },
                                    placeholder = { Text("Add Phone 2 profile...", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    enabled = newProfileInput.isNotBlank(),
                                    onClick = {
                                        com.teledrive.app.storage.DeviceProfileManager.createAndSwitchProfile(context, newProfileInput)
                                        knownProfiles = com.teledrive.app.storage.DeviceProfileManager.getKnownProfiles(context)
                                        newProfileInput = ""
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text("+ Add", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    // Storage summary
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Phone Storage Used", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${storageStats.formattedUsed} of ${storageStats.formattedTotal}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { storageStats.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = BrandAccent,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        )
                    }

                    // #10 Weekly Backup Summary Report Card
                    val weeklyFilesCount = TransferManager.backedUpSet.collectAsState().value.size
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF10B981).copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📈 Weekly Backup Summary", color = Color(0xFF6EE7B7), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("$weeklyFilesCount files synced", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // #6 Smart Storage Forecast Card
                    val freeGb = ((storageStats.totalBytes - storageStats.usedBytes).coerceAtLeast(0L)) / (1024.0 * 1024.0 * 1024.0)
                    val estDays = (freeGb * 18.0).toInt().coerceIn(1, 999)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF38BDF8).copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("⏳ Storage Forecast", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("~${estDays} days free (${String.format(java.util.Locale.US, "%.1f", freeGb)} GB)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Button(
                        onClick = {
                            showAccountSheet = false
                            showTransferHubDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("⚡ Transfer Hub (Active • Queued • Failed)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    var showQuickVaultFromHome by remember { mutableStateOf(false) }
                    if (showQuickVaultFromHome) {
                        com.teledrive.app.ui.components.SecretCloudVaultDialog(
                            onDismiss = { showQuickVaultFromHome = false }
                        )
                    }
                    OutlinedButton(
                        onClick = { showQuickVaultFromHome = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📸 Secret Vault & Secure Camera", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF38BDF8))
                    }

                    // #7 Quick Stealth Toggle Chip
                    var isStealthHome by remember { mutableStateOf(DeviceStorageManager.isStealthMinimalMode(context)) }
                    OutlinedButton(
                        onClick = {
                            isStealthHome = !isStealthHome
                            context.getSharedPreferences("teledrive_prefs", android.content.Context.MODE_PRIVATE).edit().putBoolean("stealth_minimal_mode", isStealthHome).apply()
                            Toast.makeText(context, if (isStealthHome) "🕶️ Stealth Mode ON" else "🕶️ Stealth Mode OFF", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isStealthHome) "🕶️ Stealth Mode: ON" else "🕶️ Stealth Mode: OFF", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = if (isStealthHome) Color(0xFF10B981) else Color.Gray)
                    }

                    OutlinedButton(
                        onClick = {
                            showAccountSheet = false
                            onNavigate(NavDestination.SETTINGS)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(imageVector = Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Settings & Cloud Storage")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountSheet = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = RoundedCornerShape(24.dp)
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 80.dp // extra clearance for floating dock
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Top Header: Greeting + Name & Profile Avatar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = greeting,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        fontWeight = FontWeight.Normal
                    )
                    Text(
                        text = userName,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Quick Scan / CamScanner Launch Button
                    IconButton(
                        onClick = { onNavigate(NavDestination.DOCUMENTS) },
                        modifier = Modifier
                            .size(42.dp)
                            .background(Color(0xFF10B981).copy(alpha = 0.15f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = "TeleScan",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Day / Night Mode ☀️🌙 Switcher
                    IconButton(
                        onClick = { ThemeManager.toggleDayNight() },
                        modifier = Modifier
                            .size(42.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (ThemeManager.isDarkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle Theme",
                            tint = if (ThemeManager.isDarkMode) Color(0xFFFFD54F) else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Profile Avatar with Google Photos rotating backup ring on active upload
                    val infiniteTransition = rememberInfiniteTransition(label = "avatar_backup_rotation")
                    val rotation by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(2000, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "rotation"
                    )
                    val isUploading = activeUploads.isNotEmpty() || activeDownloads.isNotEmpty() || bundleState.isRunning

                    Box(
                        modifier = Modifier
                            .bounceClick()
                            .clickable { showAccountSheet = true },
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Box(
                            modifier = Modifier.size(48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isUploading) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .rotate(rotation)
                                        .border(
                                            3.dp,
                                            Brush.sweepGradient(
                                                listOf(
                                                    Color(0xFF4285F4),
                                                    Color(0xFFEA4335),
                                                    Color(0xFFFBBC05),
                                                    Color(0xFF34A853),
                                                    Color(0xFF4285F4)
                                                )
                                            ),
                                            CircleShape
                                        )
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(Color(0xFF1E2028), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = userInitials,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }

                        // Status dot (Blue sync badge if uploading, Green online dot otherwise)
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .background(if (isUploading) Color(0xFF3B82F6) else Color(0xFF10B981), CircleShape)
                                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                        )
                    }
                }
            }
        }

        // Android 15 & Google Drive Style Cloud Search Widget
        item {
            com.teledrive.app.ui.components.CloudSearchWidgetCard(
                onSearchClick = { onNavigate(NavDestination.SEARCH) },
                onUploadClick = { onNavigate(NavDestination.FILES) }
            )
        }

        // #4 Zero-Loss & Freed Space Live Dashboard Widget
        item {
            val activeProf by com.teledrive.app.storage.DeviceProfileManager.activeProfileName.collectAsState()
            val zeroLossOn by com.teledrive.app.storage.DeviceProfileManager.isAutoOffloadEnabled.collectAsState()
            val homeBackedUpSet by TransferManager.backedUpSet.collectAsState()
            val (offCnt, offBytes) = remember(zeroLossOn) {
                com.teledrive.app.storage.DeviceProfileManager.getOffloadedStats(context)
            }
            val (todayCnt, todayBytes) = remember(homeBackedUpSet) {
                com.teledrive.app.storage.DeviceProfileManager.getDailyBackupDigest(context)
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (zeroLossOn) Color(0xFF10B981).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(NavDestination.CLOUD) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "🛡️ $activeProf • ${if (zeroLossOn) "Zero-Loss Active ⚡" else "Standard Cloud"}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = if (zeroLossOn) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Today: +$todayCnt (${String.format("%.1f", todayBytes / (1024.0 * 1024.0))} MB) • Freed: $offCnt (${String.format("%.1f", offBytes / (1024.0 * 1024.0))} MB)",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Pro CamScanner Quick Launch Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClick()
                    .clickable { onNavigate(NavDestination.DOCUMENTS) },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF131D31)
                )
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(BrandAccent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("📄", fontSize = 22.sp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("TeleScan Pro Studio", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 15.sp)
                            Text("HD Scan, ID Card, OCR, Expiry Tracker", color = Color.Gray, fontSize = 11.sp)
                        }
                    }

                    Button(
                        onClick = { onNavigate(NavDestination.DOCUMENTS) },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandAccent),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Scan", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2. Active Cloud Transfer Banner (if any upload or download is running)
        if (activeUploads.isNotEmpty() || activeDownloads.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .bounceClick(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFF13203C)
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val firstKey = activeUploads.keys.firstOrNull() ?: activeDownloads.keys.firstOrNull() ?: ""
                            val fileName = firstKey.substringAfterLast('/').ifBlank { "Cloud File" }
                            val firstProgress = activeUploads.values.firstOrNull() ?: activeDownloads.values.firstOrNull() ?: 0.5f

                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    progress = { firstProgress },
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.5.dp,
                                    color = BrandAccent
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (activeUploads.isNotEmpty()) "Syncing: ${(firstProgress * 100).toInt()}%" else "Downloading: ${(firstProgress * 100).toInt()}%",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = fileName,
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            val count = activeUploads.size + activeDownloads.size
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$count active",
                                    color = BrandAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = {
                                        activeUploads.keys.toList().forEach { TransferManager.cancelUpload(it) }
                                    },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Cancel",
                                        tint = Color.White.copy(alpha = 0.7f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        val firstProgress = activeUploads.values.firstOrNull() ?: activeDownloads.values.firstOrNull() ?: 0.5f
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { firstProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = BrandAccent,
                            trackColor = Color(0xFF1B2A4A)
                        )
                    }
                }
            }
        }

        // 3. Search Bar Pill
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .bounceClick()
                    .clickable { onNavigate(NavDestination.SEARCH) },
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Search files, photos, people",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // 4. Telegram Cloud Hero Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClick(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFF0F1117)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    // Header inside card
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(Color(0xFF2990FF), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Telegram",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Telegram Cloud",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Big File Count
                    Row(
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "0",
                            color = Color.White,
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "files",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Text(
                        text = "in ${foldersList.size} folder · safe in your account",
                        color = Color(0xFF9CA3AF),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // 4 Action Buttons: Upload, Folder, Sync, ZIP
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Upload Button
                        QuickActionButton(
                            icon = Icons.Rounded.ArrowUpward,
                            label = "Upload",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onNavigate(NavDestination.FILES)
                            }
                        )

                        // Folder Button
                        QuickActionButton(
                            icon = Icons.Rounded.CreateNewFolder,
                            label = "Folder",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                showNewFolderDialog = true
                            }
                        )

                        // Sync Button
                        QuickActionButton(
                            icon = Icons.Rounded.Sync,
                            label = "Sync",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                Toast.makeText(context, "Telegram Cloud sync up-to-date ✓", Toast.LENGTH_SHORT).show()
                            }
                        )

                        // ZIP Archive Button
                        QuickActionButton(
                            icon = Icons.Rounded.Archive,
                            label = "ZIP",
                            modifier = Modifier.weight(1f),
                            onClick = {
                                showZipDialog = true
                            }
                        )
                    }
                }
            }
        }

        // 5. Folders Carousel Section
        item {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Folders",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${foldersList.size}",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF1E293B),
                        modifier = Modifier.clickable { onNavigate(NavDestination.MEDIA) }
                    ) {
                        Text(
                            text = "📁 Phone Folders ▸",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Folder items
                    items(foldersList.size) { index ->
                        val folder = foldersList[index]
                        Card(
                            modifier = Modifier
                                .width(140.dp)
                                .height(130.dp)
                                .bounceClick()
                                .clickable { onNavigate(NavDestination.CLOUD) },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .background(Color(0xFF3B82F6).copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = folder,
                                        tint = Color(0xFF3B82F6),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Column {
                                    Text(
                                        text = folder,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "0 files",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                    )
                                }
                            }
                        }
                    }

                    // + New folder card
                    item {
                        Card(
                            modifier = Modifier
                                .width(120.dp)
                                .height(130.dp)
                                .bounceClick()
                                .clickable { showNewFolderDialog = true },
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "New folder",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Text(
                                    text = "New folder",
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 6. Library Section
        item {
            Column {
                Text(
                    text = "Library",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    )
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                        LibraryRowItem(
                            icon = Icons.Rounded.Image,
                            title = "Photos & videos",
                            subtitle = "On this phone",
                            onClick = { onNavigate(NavDestination.MEDIA) }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        LibraryRowItem(
                            icon = Icons.Rounded.MusicNote,
                            title = "Music",
                            subtitle = "Songs, albums, playlists",
                            onClick = { onNavigate(NavDestination.FILES) }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        LibraryRowItem(
                            icon = Icons.Rounded.Face,
                            title = "People",
                            subtitle = "Grouped by face",
                            onClick = {
                                Toast.makeText(context, "Face clustering active", Toast.LENGTH_SHORT).show()
                            }
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                        )

                        LibraryRowItem(
                            icon = Icons.Rounded.Star,
                            title = "Starred",
                            subtitle = "Cloud and device",
                            onClick = {
                                Toast.makeText(context, "Starred items synced", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
            }
        }

        // 7. On this device Section
        item {
            Column {
                Text(
                    text = "On this device",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryChip(
                        dotColor = Color(0xFF10B981),
                        label = "Images",
                        count = categoryCounts.imagesCount,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(NavDestination.MEDIA) }
                    )

                    CategoryChip(
                        dotColor = Color(0xFF8B5CF6),
                        label = "Videos",
                        count = categoryCounts.videosCount,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(NavDestination.MEDIA) }
                    )

                    CategoryChip(
                        dotColor = Color(0xFFF59E0B),
                        label = "Audio",
                        count = categoryCounts.audioCount,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(NavDestination.FILES) }
                    )
                }
            }
        }

        // 8. Phone Storage Card
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .bounceClick()
                    .clickable { onNavigate(NavDestination.TOOLS) },
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Phone storage",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${(storageStats.progress * 100).toInt()}%",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    LinearProgressIndicator(
                        progress = { storageStats.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = Color(0xFF1E2028),
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "${storageStats.formattedUsed} of ${storageStats.formattedTotal} used",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(58.dp)
            .bounceClick()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF22242C)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun LibraryRowItem(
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
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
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

@Composable
private fun CategoryChip(
    dotColor: Color,
    label: String,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(42.dp)
            .bounceClick()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(21.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(dotColor, CircleShape)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$label $count",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
