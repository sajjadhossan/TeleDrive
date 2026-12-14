package com.teledrive.app.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.security.BiometricLockManager
import com.teledrive.app.security.CloudCryptoManager
import com.teledrive.app.storage.CloudFolderManager
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.storage.VaultLockManager
import java.io.File
import java.io.FileOutputStream

/**
 * SecretCloudVaultDialog (v12.4 Privacy & Security)
 *
 * #16 Biometric / PIN Locked "Secret Cloud Vault":
 *   - Hides secret folders & files from the main gallery, search, and cloud list until unlocked.
 *   - Allows 1-tap unhide or locking the vault.
 * #15 Per-File End-to-End AES-256-GCM Encrypted Upload:
 *   - Pick any sensitive document (NID, bank statement, passport) + enter passphrase -> encrypts locally (.tde2e) & uploads.
 */
@Composable
fun SecretCloudVaultDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    val isUnlocked by CloudCryptoManager.isSecretVaultUnlocked.collectAsState()
    val hiddenFolderIds by CloudCryptoManager.hiddenFolderIds.collectAsState()
    val hiddenFileKeys by CloudCryptoManager.hiddenFileKeys.collectAsState()
    val allFolders by CloudFolderManager.folders.collectAsState()

    var pinInput by remember { mutableStateOf("") }
    var authError by remember { mutableStateOf<String?>(null) }
    var isDecoyMode by remember { mutableStateOf(false) }

    // #15 E2E Encrypted Upload state
    var pendingEncryptUri by remember { mutableStateOf<Uri?>(null) }
    var pendingEncryptName by remember { mutableStateOf("") }
    var passphraseInput by remember { mutableStateOf(CloudCryptoManager.getDefaultE2EPassphrase(context)) }
    var vaultCamTempFile by remember { mutableStateOf<File?>(null) }

    val vaultCameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = vaultCamTempFile
        if (success && captured != null && captured.exists()) {
            val secureName = "VaultCam_${System.currentTimeMillis()}.jpg"
            val encFile = com.teledrive.app.security.PrivateVaultManager.encryptFileToVault(context, captured)
            if (encFile != null) {
                CloudCryptoManager.hideFileInVault(context, encFile.name)
                Toast.makeText(context, "📸 Captured & locked in Private Vault (hidden from Gallery)!", Toast.LENGTH_LONG).show()
            } else {
                pendingEncryptUri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", captured)
                pendingEncryptName = secureName
            }
            captured.delete()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingEncryptUri = uri
            var resolvedName = "secret_document"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    resolvedName = cursor.getString(idx) ?: resolvedName
                }
            }
            pendingEncryptName = resolvedName
        }
    }

    LaunchedEffect(Unit) {
        if (!isUnlocked && activity != null) {
            BiometricLockManager.promptBiometric(
                activity = activity,
                onSuccess = {
                    CloudCryptoManager.unlockSecretVault()
                    authError = null
                },
                onError = { msg -> authError = msg }
            )
        }
    }

    // #5 Idle Auto-Lock Timer (3 minutes) with live countdown
    var vaultCountdownSec by remember { mutableIntStateOf(180) }
    LaunchedEffect(isUnlocked) {
        if (isUnlocked) {
            vaultCountdownSec = 180
            while (vaultCountdownSec > 0) {
                kotlinx.coroutines.delay(1000L)
                vaultCountdownSec--
            }
            CloudCryptoManager.lockSecretVault()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.82f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0E121A))
                .border(1.dp, Color(0xFF242B3A), RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isUnlocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (isUnlocked) Color(0xFF22C55E) else Color(0xFFF59E0B),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "Secret Cloud Vault",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp
                                )
                                if (isUnlocked) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    val m = vaultCountdownSec / 60
                                    val s = vaultCountdownSec % 60
                                    Text(
                                        text = String.format(java.util.Locale.US, "⏱️ %d:%02d", m, s),
                                        color = Color(0xFF22C55E),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Text(
                                text = if (isUnlocked) "Unlocked • AES-256 Protected" else "Biometric / PIN Required",
                                color = Color(0xFF9CA3AF),
                                fontSize = 11.sp
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isUnlocked) {
                            TextButton(onClick = {
                                CloudCryptoManager.lockSecretVault()
                                onDismiss()
                            }) {
                                Text("Lock 🔒", color = Color(0xFFF59E0B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFF9CA3AF))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (!isUnlocked && !isDecoyMode) {
                    // Lock Screen inside Vault
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = "Unlock",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(60.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Hidden folders & thumbnails are invisible in Gallery & Cloud until unlocked.",
                            color = Color(0xFF9CA3AF),
                            fontSize = 12.sp
                        )
                        val err = authError
                        if (err != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(err, color = Color(0xFFEF4444), fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                if (activity != null) {
                                    BiometricLockManager.promptBiometric(
                                        activity = activity,
                                        onSuccess = {
                                            CloudCryptoManager.unlockSecretVault()
                                            authError = null
                                        },
                                        onError = { msg -> authError = msg }
                                    )
                                } else {
                                    CloudCryptoManager.unlockSecretVault()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                        ) {
                            Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (authError != null) "🔄 Retry Biometric" else "Unlock with Fingerprint", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }

                        if (VaultLockManager.isVaultLockEnabled(context)) {
                            Spacer(modifier = Modifier.height(18.dp))
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) pinInput = it },
                                label = { Text("Or enter Vault PIN", fontSize = 12.sp) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFF38BDF8),
                                    unfocusedBorderColor = Color(0xFF374151)
                                )
                            )
                            var lockoutUntilMs by remember { mutableLongStateOf(0L) }
                            val isLockedOut = System.currentTimeMillis() < lockoutUntilMs
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    if (System.currentTimeMillis() < lockoutUntilMs) return@OutlinedButton
                                    if (VaultLockManager.isDecoyPin(context, pinInput)) {
                                        isDecoyMode = true
                                        pinInput = ""
                                        authError = null
                                    } else if (VaultLockManager.verifyPin(context, pinInput)) {
                                        isDecoyMode = false
                                        BiometricLockManager.resetFailedAttempts(context)
                                        CloudCryptoManager.unlockSecretVault()
                                        pinInput = ""
                                        authError = null
                                    } else {
                                        val attempts = BiometricLockManager.recordFailedAttempt(context)
                                        if (attempts >= 3) {
                                            lockoutUntilMs = System.currentTimeMillis() + 30_000L
                                            val ts = java.text.SimpleDateFormat("dd MMM hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
                                            context.getSharedPreferences("teledrive_vault_intruder", android.content.Context.MODE_PRIVATE)
                                                .edit().putString("last_intruder_ts", ts).apply()
                                            authError = "🔒 3 failed attempts — locked for 30s!"
                                        } else {
                                            authError = "Incorrect Vault PIN ($attempts/3)"
                                        }
                                    }
                                },
                                enabled = pinInput.length >= 4 && !isLockedOut
                            ) {
                                Text(if (isLockedOut) "Locked (Wait 30s)" else "Unlock with PIN", color = Color.White)
                            }
                        }
                    }
                } else {
                    // Unlocked Vault Content
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Encrypt Doc", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                try {
                                    val tmp = File(context.cacheDir, "vault_cam_${System.currentTimeMillis()}.jpg")
                                    vaultCamTempFile = tmp
                                    val uri = androidx.core.content.FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        tmp
                                    )
                                    vaultCameraLauncher.launch(uri)
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Camera error: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Secure Camera", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, color = Color(0xFF021627))
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    val hiddenFolders = if (isDecoyMode) emptyList() else allFolders.filter { it.id in hiddenFolderIds }
                    val fileKeysList = if (isDecoyMode) emptyList() else hiddenFileKeys.toList()

                    var showDecoyPinDialog by remember { mutableStateOf(false) }
                    var decoyPinInput by remember { mutableStateOf("") }
                    if (!isDecoyMode) {
                        val lastIntruderTs = remember {
                            context.getSharedPreferences("teledrive_vault_intruder", android.content.Context.MODE_PRIVATE)
                                .getString("last_intruder_ts", null)
                        }
                        if (!lastIntruderTs.isNullOrBlank()) {
                            Surface(
                                color = Color(0xFFEF4444).copy(alpha = 0.18f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("🚨 Intruder attempt logged: $lastIntruderTs", color = Color(0xFFFCA5A5), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    TextButton(onClick = {
                                        context.getSharedPreferences("teledrive_vault_intruder", android.content.Context.MODE_PRIVATE).edit().clear().apply()
                                    }) { Text("Clear", color = Color.White, fontSize = 10.sp) }
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = { showDecoyPinDialog = true },
                            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("🛡️ Configure Decoy PIN (Fake Vault)", fontSize = 11.sp, color = Color(0xFFF59E0B))
                        }
                    }
                    if (showDecoyPinDialog) {
                        AlertDialog(
                            onDismissRequest = { showDecoyPinDialog = false },
                            containerColor = Color(0xFF141824),
                            title = { Text("Set Decoy Vault PIN", color = Color.White, fontWeight = FontWeight.Bold) },
                            text = {
                                OutlinedTextField(
                                    value = decoyPinInput,
                                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) decoyPinInput = it },
                                    label = { Text("4–6 digit Decoy PIN", fontSize = 12.sp) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White)
                                )
                            },
                            confirmButton = {
                                Button(onClick = {
                                    VaultLockManager.setDecoyPin(context, decoyPinInput)
                                    showDecoyPinDialog = false
                                    Toast.makeText(context, "🛡️ Decoy PIN saved!", Toast.LENGTH_SHORT).show()
                                }) { Text("Save") }
                            },
                            dismissButton = {
                                TextButton(onClick = { showDecoyPinDialog = false }) { Text("Cancel", color = Color.Gray) }
                            }
                        )
                    }

                    if (hiddenFolders.isEmpty() && fileKeysList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No hidden folders or files yet.\nTap the lock icon on any Cloud folder/file to hide it here.",
                                color = Color(0xFF9CA3AF),
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(hiddenFolders, key = { "f_${it.id}" }) { folder ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF161B26))
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = Color(0xFFF59E0B))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(folder.name, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                            Text("Hidden Secret Folder", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                                        }
                                    }
                                    TextButton(onClick = { CloudCryptoManager.unhideFolderFromVault(context, folder.id) }) {
                                        Text("Unhide", color = Color(0xFF38BDF8), fontSize = 12.sp)
                                    }
                                }
                            }
                            items(fileKeysList, key = { "k_$it" }) { fKey ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF161B26))
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color(0xFF38BDF8))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = File(fKey).name.ifBlank { fKey },
                                            color = Color.White,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(onClick = { CloudCryptoManager.unhideFileFromVault(context, fKey) }) {
                                        Text("Unhide", color = Color(0xFF38BDF8), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // #15 Per-File Passphrase Prompt Dialog
    if (pendingEncryptUri != null) {
        AlertDialog(
            onDismissRequest = { pendingEncryptUri = null },
            title = { Text("AES-256 Encrypt & Upload", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "File: $pendingEncryptName",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    OutlinedTextField(
                        value = passphraseInput,
                        onValueChange = { passphraseInput = it },
                        label = { Text("Encryption Password / Key", fontSize = 12.sp) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF10B981),
                            unfocusedBorderColor = Color(0xFF374151)
                        )
                    )
                    Text(
                        text = "Encrypted locally with PBKDF2 + AES-256-GCM (.tde2e) before Telegram upload.",
                        color = Color(0xFF9CA3AF),
                        fontSize = 11.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = passphraseInput.isNotBlank(),
                    onClick = {
                        val uri = pendingEncryptUri ?: return@Button
                        val tempFile = File(context.cacheDir, "e2e_src_${System.currentTimeMillis()}_$pendingEncryptName")
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(tempFile).use { output -> input.copyTo(output) }
                        }
                        val item = FileItem(
                            id = tempFile.absolutePath,
                            name = pendingEncryptName,
                            path = tempFile.absolutePath,
                            sizeBytes = tempFile.length(),
                            lastModified = System.currentTimeMillis(),
                            isDirectory = false,
                            type = FileType.DOCUMENT
                        )
                        val started = TransferManager.enqueueEncryptedUpload(context, item, passphraseInput)
                        tempFile.delete()
                        if (started) {
                            CloudCryptoManager.hideFileInVault(context, "${pendingEncryptName}${CloudCryptoManager.E2E_EXTENSION}")
                            Toast.makeText(context, "Encrypted & queued for Telegram upload 🔒", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Encryption failed", Toast.LENGTH_SHORT).show()
                        }
                        pendingEncryptUri = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text("Encrypt & Upload")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingEncryptUri = null }) {
                    Text("Cancel", color = Color.Gray)
                }
            },
            containerColor = Color(0xFF1A1D24)
        )
    }
}
