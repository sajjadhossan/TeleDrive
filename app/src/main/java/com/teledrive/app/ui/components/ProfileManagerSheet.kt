package com.teledrive.app.ui.components

import android.util.Log
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.teledrive.app.storage.CloudFolderManager
import com.teledrive.app.storage.DeviceProfileManager
import com.teledrive.app.storage.ProfileSecurityManager
import com.teledrive.app.telegram.TelegramManager
import com.teledrive.app.ui.theme.ThemeManager
import com.teledrive.app.ui.theme.ThemePreset
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors
import java.text.SimpleDateFormat
import java.util.Date
import com.teledrive.app.storage.ProfileConfigManager
import java.util.Locale

private val PROFILE_EMOJIS = listOf(
    "📱", "💻", "☁️", "🔒", "🏠", "💼",
    "🎮", "📷", "🎵", "🗂️", "🚀", "⭐"
)

private val PROFILE_ACCENTS = listOf(
    0xFF3B82F6, 0xFF10B981, 0xFFF59E0B, 0xFFEF4444,
    0xFF8B5CF6, 0xFF0EA5E9, 0xFFEC4899, 0xFF64748B
)

/** Applies the theme saved for [profileName], if any. */
fun applyProfileTheme(context: Context, profileName: String) {
    val presetName = DeviceProfileManager.getProfileTheme(context, profileName)
    if (presetName.isBlank()) return
    try {
        ThemeManager.savePreset(context, ThemePreset.valueOf(presetName))
    } catch (e: Exception) { Log.w("ProfileManagerSheet", "Ignored exception: ${e.message}", e) }
}

@Composable
fun ProfileManagerSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val telegramManager = remember { TelegramManager.getInstance(context) }
    var profiles by remember { mutableStateOf(DeviceProfileManager.getProfiles(context)) }
    val folders by CloudFolderManager.folders.collectAsState()
    val folderFiles by CloudFolderManager.folderFiles.collectAsState()
    val activeName by DeviceProfileManager.activeProfileName.collectAsState()
    val viewingName by DeviceProfileManager.viewingProfileName.collectAsState()

    var renameTarget by remember { mutableStateOf<DeviceProfileManager.DeviceProfile?>(null) }
    var deleteTarget by remember { mutableStateOf<DeviceProfileManager.DeviceProfile?>(null) }
    var emojiTarget by remember { mutableStateOf<DeviceProfileManager.DeviceProfile?>(null) }
    var securityTarget by remember { mutableStateOf<DeviceProfileManager.DeviceProfile?>(null) }
    var themeTarget by remember { mutableStateOf<DeviceProfileManager.DeviceProfile?>(null) }
    var unlockTarget by remember { mutableStateOf<DeviceProfileManager.DeviceProfile?>(null) }
    var newProfileName by remember { mutableStateOf("") }
    var quotaTarget by remember { mutableStateOf("") }
    var confirmLogout by remember { mutableStateOf(false) }

    fun refresh() {
        profiles = DeviceProfileManager.getProfiles(context)
    }

    val importLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val json = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            } catch (_: Exception) {
                null
            }
            val imported = if (json.isNullOrBlank()) null else ProfileConfigManager.importProfile(context, json)
            Toast.makeText(
                context,
                if (imported != null) "Imported profile '$imported'" else "Import failed",
                Toast.LENGTH_SHORT
            ).show()
            refresh()
        }
    }

    val visibleProfiles = profiles.filter {
        !ProfileSecurityManager.isHidden(context, it.name) || it.name == activeName || it.name == viewingName
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Device Profiles", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                Text(
                    "${visibleProfiles.size} profiles • ${folders.size} cloud folders • ${folderFiles.size} files",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            val file = com.teledrive.app.storage.ProfileConfigManager.exportToDownloads(context, viewingName)
                            Toast.makeText(
                                context,
                                if (file != null) "Exported ${file.name}" else "Export failed",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("Export", style = MaterialTheme.typography.labelSmall) }
                    TextButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("Import", style = MaterialTheme.typography.labelSmall) }
                    TextButton(
                        onClick = { quotaTarget = viewingName },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) { Text("Limit", style = MaterialTheme.typography.labelSmall) }
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 400.dp),
                    verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
                ) {
                    items(visibleProfiles, key = { it.name }) { p ->
                        val isActive = p.name == activeName
                        val isViewing = p.name == viewingName
                        val locked = ProfileSecurityManager.isLocked(context, p.name)
                        val folderIds = folders.filter {
                            if (it.profileName.isBlank()) isActive else it.profileName.equals(p.name, ignoreCase = true)
                        }.map { it.id }.toSet()
                        val fileCount = folderFiles.count { it.folderId in folderIds }
                        val avatarBg = if (p.accentColor != 0L) Color(p.accentColor) else MaterialTheme.colorScheme.primary
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = if (isViewing) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (locked) {
                                        unlockTarget = p
                                    } else {
                                        DeviceProfileManager.switchViewingProfile(context, p.name)
                                        applyProfileTheme(context, p.name)
                                    }
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(MaterialTheme.spacing.md),
                                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = avatarBg.copy(alpha = 0.18f),
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clickable { emojiTarget = p }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(p.emoji, style = MaterialTheme.typography.titleMedium)
                                        }
                                    }
                                    Spacer(Modifier.width(MaterialTheme.spacing.sm))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (locked) {
                                                Icon(
                                                    Icons.Rounded.Lock,
                                                    contentDescription = "Locked",
                                                    tint = MaterialTheme.telefyColors.warning,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                            }
                                            Text(
                                                p.name,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            "${folderIds.size} folders • $fileCount files" +
                                                if (p.lastBackupAtMs > 0L) " • " + SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date(p.lastBackupAtMs)) else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val usedBytes = folderFiles.filter { it.folderId in folderIds }.sumOf { it.sizeBytes }
                                        val quotaMb = DeviceProfileManager.getProfileQuotaMb(context, p.name)
                                        if (quotaMb > 0) {
                                            val usedMb = usedBytes / (1024.0 * 1024.0)
                                            Text(
                                                "Limit: " + String.format(Locale.US, "%.1f", usedMb) + " / " + quotaMb + " MB",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (usedMb > quotaMb) MaterialTheme.telefyColors.danger else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isActive) {
                                        BadgeChip("Active", MaterialTheme.telefyColors.success, MaterialTheme.telefyColors.onSuccess)
                                    }
                                    if (isViewing) {
                                        BadgeChip("Viewing", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                                    }
                                    if (ProfileSecurityManager.isHidden(context, p.name)) {
                                        BadgeChip("Hidden", MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary)
                                    }
                                    Spacer(Modifier.weight(1f))
                                    IconButton(onClick = { securityTarget = p }, modifier = Modifier.size(30.dp)) {
                                        Icon(
                                            if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                            "Security",
                                            tint = if (locked) MaterialTheme.telefyColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(onClick = { themeTarget = p }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.Palette, "Theme", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { renameTarget = p }, modifier = Modifier.size(30.dp)) {
                                        Icon(Icons.Rounded.Edit, "Rename", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            val copy = DeviceProfileManager.duplicateProfile(context, p.name)
                                            refresh()
                                            Toast.makeText(context, if (copy != null) "Created $copy" else "Duplicate failed", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, "Duplicate", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        enabled = !isActive,
                                        onClick = { deleteTarget = p },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            "Delete",
                                            tint = if (isActive) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f) else MaterialTheme.telefyColors.danger,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
                ) {
                    OutlinedTextField(
                        value = newProfileName,
                        onValueChange = { newProfileName = it },
                        placeholder = { Text("New profile name…", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = newProfileName.isNotBlank(),
                        onClick = {
                            DeviceProfileManager.createAndSwitchProfile(context, newProfileName)
                            newProfileName = ""
                            refresh()
                        }
                    ) {
                        Text("Add", style = MaterialTheme.typography.labelSmall)
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.telefyColors.glassBorder,
                    modifier = Modifier.padding(top = MaterialTheme.spacing.xs)
                )
                TextButton(
                    onClick = { confirmLogout = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.telefyColors.danger,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
                    Text(
                        "Log Out from Telegram",
                        color = MaterialTheme.telefyColors.danger,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Log Out from Telegram?") },
            text = {
                Text(
                    "আপনি টেলিগ্রাম অ্যাকাউন্ট থেকে লগআউট হয়ে যাবেন। আবার লগইন না করা পর্যন্ত ব্যাকআপ বন্ধ থাকবে।",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    telegramManager.logOut()
                    Toast.makeText(context, "টেলিগ্রাম অ্যাকাউন্ট লগআউট হয়েছে", Toast.LENGTH_SHORT).show()
                    onDismiss()
                }) {
                    Text("Log Out", color = MaterialTheme.telefyColors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var input by remember(target.name) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Profile") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Profile name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val ok = DeviceProfileManager.renameProfile(context, target.name, input)
                    Toast.makeText(
                        context,
                        if (ok) "Profile renamed" else "Rename failed (name exists or invalid)",
                        Toast.LENGTH_SHORT
                    ).show()
                    renameTarget = null
                    refresh()
                }) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete Profile?") },
            text = { Text("'${target.name}' will be removed from this device's profile list. Cloud files are not deleted.") },
            confirmButton = {
                TextButton(onClick = {
                    DeviceProfileManager.deleteProfile(context, target.name)
                    deleteTarget = null
                    refresh()
                }) { Text("Delete", color = MaterialTheme.telefyColors.danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }

    emojiTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { emojiTarget = null },
            title = { Text("Profile Appearance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                    Text("Icon", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    PROFILE_EMOJIS.chunked(6).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                            row.forEach { emoji ->
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clickable {
                                            DeviceProfileManager.setProfileEmoji(context, target.name, emoji)
                                            refresh()
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(emoji, style = MaterialTheme.typography.titleMedium)
                                    }
                                }
                            }
                        }
                    }
                    Text("Accent", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    PROFILE_ACCENTS.chunked(8).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                            row.forEach { argb ->
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .background(Color(argb), CircleShape)
                                        .clickable {
                                            DeviceProfileManager.setProfileAccent(context, target.name, argb)
                                            refresh()
                                        }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { emojiTarget = null }) { Text("Done") }
            }
        )
    }

    securityTarget?.let { target ->
        ProfileSecurityDialog(
            profile = target,
            allProfiles = profiles,
            onDismiss = {
                securityTarget = null
                refresh()
            }
        )
    }

    themeTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { themeTarget = null },
            title = { Text("Theme for ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
                    ThemePreset.entries.forEach { preset ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (target.themePreset == preset.name) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    DeviceProfileManager.setProfileTheme(context, target.name, preset.name)
                                    ThemeManager.savePreset(context, preset)
                                    refresh()
                                    themeTarget = null
                                }
                        ) {
                            Text(
                                "${preset.icon} ${preset.displayName}",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { themeTarget = null }) { Text("Cancel") }
            }
        )
    }

    unlockTarget?.let { target ->
        ProfileUnlockDialog(
            profileName = target.name,
            onDismiss = { unlockTarget = null },
            onUnlocked = {
                unlockTarget = null
                refresh()
            }
        )
    }
    if (quotaTarget.isNotBlank()) {
        var quotaInput by remember(quotaTarget) {
            mutableStateOf(DeviceProfileManager.getProfileQuotaMb(context, quotaTarget).takeIf { it > 0 }?.toString() ?: "")
        }
        AlertDialog(
            onDismissRequest = { quotaTarget = "" },
            title = { Text("Storage Limit • $quotaTarget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                    Text(
                        "Warn when this profile's cloud index exceeds the limit. 0 = no limit.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = quotaInput,
                        onValueChange = { quotaInput = it.filter { c -> c.isDigit() } },
                        label = { Text("Limit in MB") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    DeviceProfileManager.setProfileQuotaMb(context, quotaTarget, quotaInput.toIntOrNull() ?: 0)
                    Toast.makeText(context, "Storage limit saved", Toast.LENGTH_SHORT).show()
                    quotaTarget = ""
                    refresh()
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { quotaTarget = "" }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ProfileUnlockDialog(
    profileName: String,
    onDismiss: () -> Unit,
    onUnlocked: (String) -> Unit
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🔒 Unlock $profileName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                Text(
                    "Enter the PIN for this profile.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8); error = false },
                    label = { Text("PIN") },
                    singleLine = true,
                    isError = error,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                if (error) {
                    Text("Wrong PIN", color = MaterialTheme.telefyColors.danger, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val target = ProfileSecurityManager.resolveUnlockTarget(context, profileName, pin)
                if (target != null) {
                    DeviceProfileManager.switchViewingProfile(context, target)
                    applyProfileTheme(context, target)
                    onUnlocked(target)
                } else {
                    error = true
                }
            }) { Text("Unlock") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ProfileSecurityDialog(
    profile: DeviceProfileManager.DeviceProfile,
    allProfiles: List<DeviceProfileManager.DeviceProfile>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var hide by remember { mutableStateOf(ProfileSecurityManager.isHidden(context, profile.name)) }
    var decoy by remember { mutableStateOf(ProfileSecurityManager.getDecoyProfile(context, profile.name)) }
    val locked = ProfileSecurityManager.isLocked(context, profile.name)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("🔐 Security: ${profile.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)) {
                Text(
                    if (locked) "Profile is locked. Enter a new PIN to change it, or leave empty and Save to remove the lock."
                    else "Set a PIN to lock this profile.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(8) },
                    label = { Text(if (locked) "New PIN (optional)" else "PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = hide, onCheckedChange = { hide = it })
                    Spacer(Modifier.width(MaterialTheme.spacing.sm))
                    Text("Hide from profile list", style = MaterialTheme.typography.bodyMedium)
                }
                if (allProfiles.size > 1) {
                    Text("Decoy profile (opens with its PIN)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)) {
                        items(allProfiles.filter { it.name != profile.name }) { other ->
                            FilterChip(
                                selected = decoy == other.name,
                                onClick = { decoy = if (decoy == other.name) "" else other.name },
                                label = { Text("${other.emoji} ${other.name}", style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                ProfileSecurityManager.setPin(context, profile.name, pin.ifBlank { null })
                ProfileSecurityManager.setHidden(context, profile.name, hide)
                ProfileSecurityManager.setDecoyProfile(context, profile.name, decoy)
                Toast.makeText(context, "Security settings saved", Toast.LENGTH_SHORT).show()
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )

}

@Composable
private fun BadgeChip(label: String, bg: Color, fg: Color) {
    Surface(shape = CircleShape, color = bg) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}
