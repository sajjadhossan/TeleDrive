package com.teledrive.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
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
import com.teledrive.app.storage.CloudFolderManager
import com.teledrive.app.storage.DeviceProfileManager
import com.teledrive.app.ui.theme.SuccessGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * CloudQuickActionCardsRow (v12.15 — Modular Split from CloudDriveScreen)
 */
@Composable
fun CloudQuickActionCardsRow(
    isVaultUnlocked: Boolean,
    hiddenFoldersCount: Int,
    onOpenVault: () -> Unit,
    onOpenImport: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isVaultUnlocked) SuccessGreen.copy(alpha = 0.12f) else Color(0xFF6366F1).copy(alpha = 0.12f),
            modifier = Modifier
                .weight(1f)
                .border(
                    1.dp,
                    if (isVaultUnlocked) SuccessGreen.copy(alpha = 0.35f) else Color(0xFF6366F1).copy(alpha = 0.30f),
                    RoundedCornerShape(16.dp)
                )
                .clickable { onOpenVault() }
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isVaultUnlocked) SuccessGreen.copy(alpha = 0.2f) else Color(0xFF6366F1).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVaultUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        contentDescription = "Secret Vault",
                        tint = if (isVaultUnlocked) SuccessGreen else Color(0xFF818CF8),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Secret Vault",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = if (isVaultUnlocked) "Unlocked • Tap to manage" else "$hiddenFoldersCount hidden • Biometric",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0EA5E9).copy(alpha = 0.12f),
            modifier = Modifier
                .weight(1f)
                .border(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                .clickable { onOpenImport() }
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0EA5E9).copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = "Import Media",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Import Media",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "Google Photos & iCloud",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * DeviceProfileQuickDialog (v12.15 — Modular Split from CloudDriveScreen)
 */
@Composable
fun DeviceProfileQuickDialog(
    activeProfileName: String,
    autoOffloadActive: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nameInput by remember { mutableStateOf(activeProfileName) }
    var offloadState by remember { mutableStateOf(autoOffloadActive) }
    var showZeroLossPermissionPrompt by remember { mutableStateOf(false) }
    var backupExistingToo by remember { mutableStateOf(true) }
    val (offCount, offBytes) = remember(offloadState) {
        DeviceProfileManager.getOffloadedStats(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Device Profile & Zero File Loss", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = {
                        nameInput = it
                        DeviceProfileManager.setProfileName(context, it)
                    },
                    label = { Text("Profile Name (e.g. Phone 1 / Office)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Zero File Loss + Auto-Offload ⚡", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Verified upload -> safe delete (excludes System Data)", color = Color.Gray, fontSize = 11.sp)
                    }
                    Switch(
                        checked = offloadState,
                        onCheckedChange = { wantOn ->
                            if (wantOn) {
                                showZeroLossPermissionPrompt = true
                            } else {
                                offloadState = false
                                DeviceProfileManager.setAutoOffloadEnabled(context, false)
                            }
                        }
                    )
                }
                Button(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            val queued = DeviceProfileManager.queueFullDeviceZeroLossBackup(context)
                            withContext(Dispatchers.Main) {
                                Toast.makeText(
                                    context,
                                    if (queued > 0) "☁️ Queued $queued unbacked files for Zero-Loss Backup!" else "✅ All non-system files are already backed up!",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Backup All Unbacked Files Now ☁️", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            CloudFolderManager.pushSyncIndexToTelegram(context) { ok, _ ->
                                scope.launch(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        if (ok) "⬆️ Cloud Index pushed to Telegram!" else "❌ Connect Telegram first",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("⬆️ Push Index", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = {
                            CloudFolderManager.pullSyncIndexFromTelegram(context) { fCnt, fileCnt ->
                                scope.launch(Dispatchers.Main) {
                                    Toast.makeText(
                                        context,
                                        if (fCnt + fileCnt > 0) "⬇️ Merged $fCnt folders & $fileCnt files!" else "✅ Index already up to date",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("⬇️ Pull & Merge", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text(
                    text = "Offloaded: $offCount files (${String.format("%.1f", offBytes / (1024.0 * 1024.0))} MB freed)",
                    color = Color(0xFF10B981),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Button(
                    onClick = {
                        val count = DeviceProfileManager.restoreProfileToDevice(context, activeProfileName)
                        Toast.makeText(
                            context,
                            if (count > 0) "📥 Restoring $count cloud files to Downloads/TeleDrive_Downloads!" else "✅ All profile files are already on this phone!",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("📥 Restore Profile to This Phone", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
        shape = RoundedCornerShape(20.dp)
    )

    if (showZeroLossPermissionPrompt) {
        AlertDialog(
            onDismissRequest = { showZeroLossPermissionPrompt = false },
            title = { Text("Permission: Zero File Loss Offload", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "✅ Included: DCIM, Pictures, Videos, Documents, Downloads.\n🛡️ Protected: System Data, Android/data, Android/obb & Apps will NEVER be touched.\n🔒 3-Level Verification: Local files are only deleted after Telegram confirms upload & size match.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = backupExistingToo, onCheckedChange = { backupExistingToo = it })
                        Text("Also backup & offload existing files now", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        DeviceProfileManager.setZeroFileLossConfirmed(context, true)
                        DeviceProfileManager.setAutoOffloadEnabled(context, true)
                        offloadState = true
                        showZeroLossPermissionPrompt = false
                        if (backupExistingToo) {
                            scope.launch(Dispatchers.IO) {
                                val queued = DeviceProfileManager.queueFullDeviceZeroLossBackup(context)
                                withContext(Dispatchers.Main) {
                                    Toast.makeText(context, "⚡ Zero File Loss Active! Queued $queued files.", Toast.LENGTH_LONG).show()
                                }
                            }
                        } else {
                            Toast.makeText(context, "⚡ Zero File Loss Offload Activated!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text("Grant Permission & Activate")
                }
            },
            dismissButton = {
                TextButton(onClick = { showZeroLossPermissionPrompt = false }) { Text("Cancel") }
            },
            shape = RoundedCornerShape(20.dp)
        )
    }
}
