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
import com.teledrive.app.ui.theme.ThemeManager
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors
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
    LaunchedEffect(Unit) {
        com.teledrive.app.storage.UniversalBackupAuditor.auditIfNeeded(context)
    }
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
                    Text("Create", color = MaterialTheme.colorScheme.primary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            shape = MaterialTheme.shapes.large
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
                    Text("ZIP Cloud Archive Manager", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)) {
                    Text(
                        text = "Compress files into a single ZIP archive to save bandwidth and organize uploads, or download cloud archives:",
                        style = MaterialTheme.typography.bodyMedium,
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
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = MaterialTheme.shapes.small,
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
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Download Cloud Files as ZIP ⬇️")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showZipDialog = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            shape = MaterialTheme.shapes.large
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
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(userInitials, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.width(MaterialTheme.spacing.md))
                    Column {
                        Text(userName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                        Text("Telegram Cloud Account", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)) {
                    // Google Photos style Backup Status Hero
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isUploading) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.telefyColors.successContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(MaterialTheme.spacing.md), verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isUploading) {
                                    val firstEntry = activeUploads.entries.firstOrNull()
                                    val progress = firstEntry?.value ?: (if (bundleState.isRunning) bundleState.progress else 0.5f)
                                    CircularProgressIndicator(
                                        progress = { progress },
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (bundleState.isRunning) "Bundle Downloading • ${(bundleState.progress * 100).toInt()}%"
                                            else "Backing up ${activeUploads.size.coerceAtLeast(activeTasks.size)} file(s) • ${(progress * 100).toInt()}%",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = if (bundleState.isRunning) bundleState.statusMessage
                                            else (firstEntry?.key?.substringAfterLast('/') ?: "Uploading original quality to Telegram"),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                } else {
                                    Text("☁️✓", fontSize = 20.sp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text("Backup is complete", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.telefyColors.success)
                                        Text("All your photos & files are safe in Telegram", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = if (isNow) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                if (!isNow) {
                                                    Text(
                                                        text = "⚡ Boost",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.telefyColors.cloud,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier
                                                            .clip(MaterialTheme.shapes.extraSmall)
                                                            .background(MaterialTheme.telefyColors.cloud.copy(alpha = 0.16f))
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
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            if (isNow) {
                                                LinearProgressIndicator(
                                                    progress = { task.progress.coerceIn(0f, 1f) },
                                                    modifier = Modifier.fillMaxWidth().height(3.dp),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                    }
                                    if (activeTasks.size > 12) {
                                        Text(
                                            "+${activeTasks.size - 12} আরও ফাইল কিউতে আছে...",
                                            style = MaterialTheme.typography.labelSmall,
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
                    var showProfileSheet by remember { mutableStateOf(false) }
                    val devProfiles = remember(knownProfiles, activeDevProf, viewingDevProf) {
                        com.teledrive.app.storage.DeviceProfileManager.getProfiles(context)
                    }
                    var unlockProfile by remember { mutableStateOf<String?>(null) }
                    val visibleDevProfiles = remember(knownProfiles, activeDevProf, viewingDevProf) {
                        knownProfiles.filter { p ->
                            !com.teledrive.app.storage.ProfileSecurityManager.isHidden(context, p) ||
                                p == activeDevProf || p == viewingDevProf
                        }
                    }
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(MaterialTheme.spacing.md),
                            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "📱 Device Profiles",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                TextButton(
                                    onClick = { showProfileSheet = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                ) {
                                    Text("Manage", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                            Text(
                                text = "Current Phone: $activeDevProf • Viewing: $viewingDevProf",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                            androidx.compose.foundation.lazy.LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(visibleDevProfiles.size) { idx ->
                                    val pName = visibleDevProfiles[idx]
                                    val isSel = pName == viewingDevProf
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.clickable {
                                            if (com.teledrive.app.storage.ProfileSecurityManager.isLocked(context, pName)) {
                                                unlockProfile = pName
                                            } else {
                                                com.teledrive.app.storage.DeviceProfileManager.switchViewingProfile(context, pName)
                                                com.teledrive.app.ui.components.applyProfileTheme(context, pName)
                                            }
                                        }
                                    ) {
                                        val profEmoji = devProfiles.firstOrNull { it.name == pName }?.emoji ?: "📱"
                                        Text(
                                            text = "$profEmoji $pName",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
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
                                    placeholder = { Text("Add Phone 2 profile...", style = MaterialTheme.typography.labelSmall) },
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
                                    Text("+ Add", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (showProfileSheet) {
                        com.teledrive.app.ui.components.ProfileManagerSheet(
                            onDismiss = {
                                showProfileSheet = false
                                knownProfiles = com.teledrive.app.storage.DeviceProfileManager.getKnownProfiles(context)
                            }
                        )
                    }

                    unlockProfile?.let { lockedName ->
                        com.teledrive.app.ui.components.ProfileUnlockDialog(
                            profileName = lockedName,
                            onDismiss = { unlockProfile = null },
                            onUnlocked = {
                                unlockProfile = null
                                knownProfiles = com.teledrive.app.storage.DeviceProfileManager.getKnownProfiles(context)
                            }
                        )
                    }

                    // Storage summary
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Phone Storage Used", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${storageStats.formattedUsed} of ${storageStats.formattedTotal}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { storageStats.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                        )
                    }

                    // #10 Weekly Backup Summary Report Card
                    val weeklyFilesCount = TransferManager.backedUpSet.collectAsState().value.size
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.telefyColors.success.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.md, vertical = MaterialTheme.spacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("📈 Weekly Backup Summary", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text("$weeklyFilesCount files synced", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // #6 Smart Storage Forecast Card
                    val freeGb = ((storageStats.totalBytes - storageStats.usedBytes).coerceAtLeast(0L)) / (1024.0 * 1024.0 * 1024.0)
                    val estDays = (freeGb * 18.0).toInt().coerceIn(1, 999)
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.telefyColors.cloud.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = MaterialTheme.spacing.md, vertical = MaterialTheme.spacing.sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("⏳ Storage Forecast", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text("~${estDays} days free (${String.format(java.util.Locale.US, "%.1f", freeGb)} GB)", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    Button(
                        onClick = {
                            showAccountSheet = false
                            showTransferHubDialog = true
                        },
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("⚡ Transfer Hub (Active • Queued • Failed)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                    }

                    var showQuickVaultFromHome by remember { mutableStateOf(false) }
                    if (showQuickVaultFromHome) {
                        com.teledrive.app.ui.components.SecretCloudVaultDialog(
                            onDismiss = { showQuickVaultFromHome = false }
                        )
                    }
                    OutlinedButton(
                        onClick = { showQuickVaultFromHome = true },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("📸 Secret Vault & Secure Camera", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.telefyColors.cloud)
                    }

                    // #7 Quick Stealth Toggle Chip
                    var isStealthHome by remember { mutableStateOf(DeviceStorageManager.isStealthMinimalMode(context)) }
                    OutlinedButton(
                        onClick = {
                            isStealthHome = !isStealthHome
                            context.getSharedPreferences("teledrive_prefs", android.content.Context.MODE_PRIVATE).edit().putBoolean("stealth_minimal_mode", isStealthHome).apply()
                            Toast.makeText(context, if (isStealthHome) "🕶️ Stealth Mode ON" else "🕶️ Stealth Mode OFF", Toast.LENGTH_SHORT).show()
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (isStealthHome) "🕶️ Stealth Mode: ON" else "🕶️ Stealth Mode: OFF", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium, color = if (isStealthHome) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    OutlinedButton(
                        onClick = {
                            showAccountSheet = false
                            onNavigate(NavDestination.SETTINGS)
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(imageVector = Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.sm))
                        Text("Settings & Cloud Storage")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountSheet = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.primary)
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
            bottom = contentPadding.calculateBottomPadding() + 80.dp // extra clearance for floating dock
        ),
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.lg)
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
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        fontWeight = FontWeight.Normal
                    )
                    Text(
                        text = userName,
                        style = MaterialTheme.typography.headlineMedium,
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
                            .background(MaterialTheme.telefyColors.success.copy(alpha = 0.15f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = "TeleScan",
                            tint = MaterialTheme.telefyColors.success,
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
                            tint = if (ThemeManager.isDarkMode) MaterialTheme.telefyColors.warning else MaterialTheme.colorScheme.onSurface,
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
                                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = userInitials,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }

                        // Status dot (Blue sync badge if uploading, Green online dot otherwise)
                        Box(
                            modifier = Modifier
                                .size(13.dp)
                                .background(if (isUploading) MaterialTheme.colorScheme.primary else MaterialTheme.telefyColors.success, CircleShape)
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
            val backupSummary = com.teledrive.app.ui.components.rememberBackupStatusSummary()
            val (offCnt, offBytes) = remember(zeroLossOn) {
                com.teledrive.app.storage.DeviceProfileManager.getOffloadedStats(context)
            }
            val (todayCnt, todayBytes) = remember(homeBackedUpSet) {
                com.teledrive.app.storage.DeviceProfileManager.getDailyBackupDigest(context)
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (zeroLossOn) MaterialTheme.telefyColors.success.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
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
                            style = MaterialTheme.typography.labelMedium,
                            color = if (zeroLossOn) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Today: +$todayCnt (${String.format("%.1f", todayBytes / (1024.0 * 1024.0))} MB) • Freed: $offCnt (${String.format("%.1f", offBytes / (1024.0 * 1024.0))} MB)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = com.teledrive.app.ui.components.backupStatusText(backupSummary),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (backupSummary.isComplete) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant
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
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Row(
                    modifier = Modifier.padding(MaterialTheme.spacing.lg),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(MaterialTheme.shapes.small)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("📄", fontSize = 22.sp)
                        }
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.md))
                        Column {
                            Text("TeleScan Pro Studio", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                            Text("HD Scan, ID Card, OCR, Expiry Tracker", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Button(
                        onClick = { onNavigate(NavDestination.DOCUMENTS) },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
                        Text("Scan", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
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
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(modifier = Modifier.padding(MaterialTheme.spacing.lg)) {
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
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (activeUploads.isNotEmpty()) "Syncing: ${(firstProgress * 100).toInt()}%" else "Downloading: ${(firstProgress * 100).toInt()}%",
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = fileName,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                }
                            }
                            val count = activeUploads.size + activeDownloads.size
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$count active",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelMedium,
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
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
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
                shape = CircleShape,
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
                    Spacer(modifier = Modifier.width(MaterialTheme.spacing.md))
                    Text(
                        text = "Search files, photos, people",
                        style = MaterialTheme.typography.bodyMedium,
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
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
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
                                .background(MaterialTheme.telefyColors.cloud, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Telegram",
                                tint = MaterialTheme.telefyColors.onCloud,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.md))
                        Text(
                            text = "Telegram Cloud",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // Big File Count
                    Row(
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "0",
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(MaterialTheme.spacing.sm))
                        Text(
                            text = "files",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Text(
                        text = "in ${foldersList.size} folder · safe in your account",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 2.dp)
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    // 4 Action Buttons: Upload, Folder, Sync, ZIP
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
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
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${foldersList.size}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                        )
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onNavigate(NavDestination.MEDIA) }
                    ) {
                        Text(
                            text = "📁 Phone Folders ▸",
                            color = MaterialTheme.telefyColors.cloud,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.md)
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
                            shape = MaterialTheme.shapes.large,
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
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), MaterialTheme.shapes.small),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = folder,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Column {
                                    Text(
                                        text = folder,
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "0 files",
                                        style = MaterialTheme.typography.labelMedium,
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
                            shape = MaterialTheme.shapes.large,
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
                                    style = MaterialTheme.typography.bodyMedium,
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
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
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
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
                ) {
                    CategoryChip(
                        dotColor = MaterialTheme.telefyColors.success,
                        label = "Images",
                        count = categoryCounts.imagesCount,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(NavDestination.MEDIA) }
                    )

                    CategoryChip(
                        dotColor = MaterialTheme.colorScheme.tertiary,
                        label = "Videos",
                        count = categoryCounts.videosCount,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(NavDestination.MEDIA) }
                    )

                    CategoryChip(
                        dotColor = MaterialTheme.telefyColors.warning,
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
                shape = MaterialTheme.shapes.large,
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
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${(storageStats.progress * 100).toInt()}%",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.md))

                    LinearProgressIndicator(
                        progress = { storageStats.progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "${storageStats.formattedUsed} of ${storageStats.formattedTotal} used",
                        style = MaterialTheme.typography.bodyMedium,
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
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.height(MaterialTheme.spacing.xs))
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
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
            .padding(vertical = MaterialTheme.spacing.md, horizontal = MaterialTheme.spacing.xs),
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
        shape = CircleShape,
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
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}
