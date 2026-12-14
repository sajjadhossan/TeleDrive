package com.teledrive.app.ui.screens

import com.teledrive.app.ui.theme.telefyColors
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teledrive.app.TeleDriveApp
import com.teledrive.app.security.BiometricLockManager
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.telegram.TelegramAuthState
import com.teledrive.app.telegram.TelegramManager
import com.teledrive.app.ui.components.bounceClick
import com.teledrive.app.ui.theme.DangerRed
import com.teledrive.app.ui.theme.ThemeManager
import com.teledrive.app.ui.theme.ThemePreset

@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { com.teledrive.app.storage.UniversalBackupAuditor.auditIfNeeded(context) }
    val telegramManager = remember { TelegramManager.getInstance(context) }
    val authState by telegramManager.authState.collectAsState()
    var masterVaultId by remember { mutableStateOf(telegramManager.masterVaultChatId) }
    LaunchedEffect(authState) { masterVaultId = telegramManager.masterVaultChatId }
    val separateVaults = remember { telegramManager.isSeparateVaultsEnabled() }

    var phoneInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showAutoBackupDialog by remember { mutableStateOf(false) }
    var showCleanupDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var showAdvancedDialog by remember { mutableStateOf(false) }
    var showSupportDialog by remember { mutableStateOf(false) }
    var showProDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        telegramManager.initialize()
    }

    val isConnected = authState is TelegramAuthState.Authenticated
    val authUser = (authState as? TelegramAuthState.Authenticated)?.user
    val savedName = context.getSharedPreferences("teledrive_secure_prefs", android.content.Context.MODE_PRIVATE)
        .getString("my_name", "")?.ifBlank { null }
    val savedPhone = context.getSharedPreferences("teledrive_secure_prefs", android.content.Context.MODE_PRIVATE)
        .getString("my_phone", "") ?: ""

    val userDisplayName = if (isConnected) {
        listOfNotNull(authUser?.firstName, authUser?.lastName).joinToString(" ").ifBlank {
            savedName ?: "Telegram User"
        }
    } else {
        "Not Logged In"
    }

    val userPhone = if (isConnected) {
        val phone = authUser?.phoneNumber
        if (!phone.isNullOrBlank()) {
            val p = phone
            if (p.startsWith("+")) p else "+$p"
        } else {
            savedPhone
        }
    } else {
        ""
    }

    val formattedPhone = if (userPhone.length >= 10) {
        val start = userPhone.take(4)
        val end = userPhone.takeLast(4)
        "$start ••• ••• $end"
    } else if (userPhone.isNotBlank()) {
        userPhone
    } else {
        ""
    }

    val avatarLetter = if (isConnected) {
        userDisplayName.trim().firstOrNull()?.uppercase() ?: "S"
    } else {
        "?"
    }

    // Colors matching TDrive aesthetic
    val darkCardBg = MaterialTheme.colorScheme.surfaceContainerHigh
    val dividerColor = MaterialTheme.telefyColors.glassBorder

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 8.dp,
                bottom = contentPadding.calculateBottomPadding() + 32.dp
            )
    ) {
        // Top Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 12.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .bounceClick()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Settings",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Profile Avatar & Name Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = avatarLetter,
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val isStealth = remember { DeviceStorageManager.isStealthMinimalMode(context) }
            Text(
                text = if (isStealth) "TeleDrive User" else userDisplayName,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (isConnected) "${if (isStealth) "•••• ••••" else formattedPhone} • Telegram connected" else "Telegram not connected",
                color = if (isConnected) MaterialTheme.colorScheme.onSurfaceVariant else DangerRed,
                style = MaterialTheme.typography.bodyMedium
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "☁️ Cloud Vault: " + (if (masterVaultId != 0L) "গ্রুপ #${masterVaultId}" else "এখনো তৈরি হয়নি") +
                    " • " + (if (separateVaults) "প্রতি ফোল্ডারে আলাদা Vault" else "একটি গ্রুপে সব ব্যাকআপ"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )

            // #6 Backup Health Score & Telegram Diagnostics Card
            Spacer(modifier = Modifier.height(14.dp))
            val cacheMb = remember { com.teledrive.app.TeleDriveApp.getCacheSizeBytes() / (1024.0 * 1024.0) }
            val backupSummary = com.teledrive.app.ui.components.rememberBackupStatusSummary()
            val e2eOn = remember { com.teledrive.app.security.CloudCryptoManager.isE2EEncryptionEnabled(context) }
            val wifiOnlyOn = remember { DeviceStorageManager.isWifiOnlyBackup(context) }
            val healthScore = remember(isConnected, backupSummary, e2eOn, wifiOnlyOn) {
                var s = 10
                if (isConnected) s += 30
                if (backupSummary.isComplete) s += 40 else if (backupSummary.auditReady) s += 10
                if (e2eOn) s += 10
                if (wifiOnlyOn) s += 10
                s.coerceIn(0, 100)
            }
            val scoreColor = when {
                healthScore >= 80 -> MaterialTheme.telefyColors.success
                healthScore >= 50 -> MaterialTheme.telefyColors.warning
                else -> DangerRed
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = androidx.compose.foundation.BorderStroke(1.dp, scoreColor.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🩺 Backup Health & Diagnostics",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "$healthScore%",
                            color = scoreColor,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { healthScore / 100f },
                        color = scoreColor,
                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(MaterialTheme.shapes.extraSmall)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Telegram: ${if (isConnected) "Online" else "Offline"} • ${com.teledrive.app.ui.components.backupStatusText(backupSummary)} • Cache: ${String.format(java.util.Locale.US, "%.1f", cacheMb)} MB",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall
                    )
                    // #8 Telegram Latency Ping Test
                    var pingResultMs by remember { mutableStateOf<String?>(null) }
                    var triggerPing by remember { mutableStateOf(false) }
                    LaunchedEffect(triggerPing) {
                        if (triggerPing) {
                            pingResultMs = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                try {
                                    val t0 = System.currentTimeMillis()
                                    val ok = java.net.InetAddress.getByName("api.telegram.org").isReachable(2000)
                                    val dt = System.currentTimeMillis() - t0
                                    if (ok) "${dt} ms" else "Timeout"
                                } catch (_: Exception) { "Offline" }
                            }
                            triggerPing = false
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (pingResultMs != null) "📡 Telegram Ping: $pingResultMs" else "📡 Run Ping Test",
                        color = MaterialTheme.telefyColors.cloud,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { triggerPing = true }
                    )
                    if (healthScore < 100) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!wifiOnlyOn) {
                                Text(
                                    text = "⚡ Enable Wi-Fi Only",
                                    color = MaterialTheme.telefyColors.cloud,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(MaterialTheme.telefyColors.cloud.copy(alpha = 0.16f))
                                        .clickable {
                                            DeviceStorageManager.setWifiOnlyBackup(context, true)
                                            Toast.makeText(context, "✅ Wi-Fi Only Backup enabled!", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (!e2eOn) {
                                Text(
                                    text = "🔐 Enable E2E",
                                    color = MaterialTheme.telefyColors.success,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(MaterialTheme.telefyColors.success.copy(alpha = 0.16f))
                                        .clickable {
                                            com.teledrive.app.security.CloudCryptoManager.setE2EEncryptionEnabled(context, true)
                                            Toast.makeText(context, "🔐 E2E Encryption enabled!", Toast.LENGTH_SHORT).show()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Login Card if NOT Authenticated or Error
        if (!isConnected) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.CloudQueue,
                                contentDescription = null,
                                tint = MaterialTheme.telefyColors.cloud,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Telegram Cloud Login",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        
                        // Status badge pill
                        val badgeText = when (authState) {
                            is TelegramAuthState.Initializing -> "Connecting..."
                            is TelegramAuthState.EnterCode -> "Code Sent"
                            is TelegramAuthState.EnterPassword -> "2FA Required"
                            is TelegramAuthState.Error -> "Attention"
                            else -> "Action Required"
                        }
                        val badgeColor = when (authState) {
                            is TelegramAuthState.Initializing -> MaterialTheme.telefyColors.cloud
                            is TelegramAuthState.EnterCode -> MaterialTheme.telefyColors.success
                            is TelegramAuthState.EnterPassword -> MaterialTheme.telefyColors.warning
                            is TelegramAuthState.Error -> DangerRed
                            else -> MaterialTheme.telefyColors.warning
                        }
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = badgeColor.copy(alpha = 0.15f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                if (authState is TelegramAuthState.Initializing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(10.dp),
                                        strokeWidth = 1.5.dp,
                                        color = badgeColor
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                                Text(
                                    text = badgeText,
                                    color = badgeColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // If error exists, display it clearly in an alert banner without blocking user input
                    if (authState is TelegramAuthState.Error) {
                        val errMsg = (authState as TelegramAuthState.Error).message
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = DangerRed.copy(alpha = 0.15f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = DangerRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = errMsg,
                                    color = MaterialTheme.telefyColors.onDangerContainer,
                                    style = MaterialTheme.typography.labelMedium,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    when (authState) {
                        is TelegramAuthState.EnterCode -> {
                            Text(
                                text = "আপনার Telegram অ্যাপে অথবা SMS-এ পাঠানো ভেরিফিকেশন কোডটি দিন:",
                                color = Color.LightGray,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = { codeInput = it },
                                placeholder = { Text("5-digit Telegram Code", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    if (codeInput.isNotBlank()) {
                                        telegramManager.submitCode(codeInput.trim())
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.telefyColors.success),
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text("Verify & Connect", fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    telegramManager.cancelLoginAndReturnToPhone()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Change Phone Number / Resend", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        is TelegramAuthState.EnterPassword -> {
                            Text(
                                text = "টু-স্টেপ ভেরিফিকেশন (2FA) ক্লাউড পাসওয়ার্ড প্রয়োজন:",
                                color = Color.LightGray,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                placeholder = { Text("Telegram 2FA Password", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    if (passwordInput.isNotBlank()) {
                                        telegramManager.submitPassword(passwordInput.trim())
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text("Unlock Telegram Vault", fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(
                                onClick = {
                                    telegramManager.cancelLoginAndReturnToPhone()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Back to Phone Login", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        else -> {
                            // In all states (Initializing, Initial, EnterPhoneNumber, Error)
                            // Phone input is ALWAYS fully accessible and interactive
                            Text(
                                text = "টেলিগ্রাম ফোন নম্বর লিখুন (দেশের কোড সহ, যেমন +88017xxxxxxxx) আনলিমিটেড ক্লাউড স্টোরেজ ব্যবহারের জন্য:",
                                color = Color.LightGray,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                placeholder = { Text("+8801xxxxxxxxx", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    if (phoneInput.isNotBlank()) {
                                        telegramManager.submitPhoneNumber(phoneInput.trim())
                                    }
                                },
                                enabled = phoneInput.trim().length >= 8,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text("Send Login Code", fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                TextButton(
                                    onClick = {
                                        telegramManager.resetAndCleanDatabase()
                                        Toast.makeText(context, "TDLib ইঞ্জিন ক্যাশ রিসেট করা হয়েছে", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        tint = MaterialTheme.telefyColors.cloud,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset & Clean Engine Cache", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 1: TDrive Pro Card (Golden Highlight)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .bounceClick()
                .clickable { showProDialog = true },
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = darkCardBg)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.telefyColors.warning),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = "Pro",
                        tint = MaterialTheme.telefyColors.onWarning,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TDrive Pro",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Video, cleanup, files over 2 GB",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 2: Core Pro Features Group (Auto-backup, Cleanup center, Rules)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = darkCardBg)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Item: Auto-backup
                TDriveSettingsRow(
                    icon = Icons.Rounded.CloudUpload,
                    iconBgColor = MaterialTheme.colorScheme.primary,
                    title = "Auto-backup",
                    proBadge = true,
                    subtitleValue = "Off",
                    onClick = { showAutoBackupDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Item: Cleanup center
                TDriveSettingsRow(
                    icon = Icons.Rounded.CleaningServices,
                    iconBgColor = MaterialTheme.telefyColors.warning,
                    title = "Cleanup center",
                    proBadge = true,
                    onClick = { showCleanupDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Item: Rules
                TDriveSettingsRow(
                    icon = Icons.AutoMirrored.Rounded.Rule,
                    iconBgColor = MaterialTheme.colorScheme.primary,
                    title = "Rules",
                    proBadge = true,
                    onClick = { showRulesDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 3: App Controls Group (Security, Language, Appearance, Advanced)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = darkCardBg)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Security
                TDriveSettingsRow(
                    icon = Icons.Rounded.Shield,
                    iconBgColor = MaterialTheme.telefyColors.success,
                    title = "Security",
                    onClick = { showSecurityDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Language
                TDriveSettingsRow(
                    icon = Icons.Rounded.Language,
                    iconBgColor = MaterialTheme.colorScheme.tertiary,
                    title = "Language",
                    subtitleValue = "System language",
                    onClick = { showLanguageDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Appearance
                TDriveSettingsRow(
                    icon = Icons.Rounded.DarkMode,
                    iconBgColor = MaterialTheme.telefyColors.info,
                    title = "Appearance",
                    subtitleValue = ThemeManager.currentPreset.displayName,
                    onClick = { showThemeDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Advanced
                TDriveSettingsRow(
                    icon = Icons.Rounded.Tune,
                    iconBgColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "Advanced",
                    onClick = { showAdvancedDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 4: Support & Logout
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = darkCardBg)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TDriveSettingsRow(
                    icon = Icons.Rounded.SupportAgent,
                    iconBgColor = MaterialTheme.telefyColors.danger,
                    title = "Contact support",
                    onClick = { showSupportDialog = true }
                )

                if (isConnected) {
                    HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))
                    TDriveSettingsRow(
                        icon = Icons.Rounded.SwapHoriz,
                        iconBgColor = MaterialTheme.telefyColors.cloud,
                        title = "Switch Telegram Account",
                        onClick = {
                            telegramManager.logOut()
                            Toast.makeText(context, "🔄 নতুন টেলিগ্রাম অ্যাকাউন্টে সাইন ইন করতে নম্বর দিন", Toast.LENGTH_LONG).show()
                        }
                    )
                    HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))
                    TDriveSettingsRow(
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        iconBgColor = DangerRed,
                        title = "Log Out from Telegram",
                        titleColor = DangerRed,
                        onClick = {
                            telegramManager.logOut()
                            Toast.makeText(context, "টেলিগ্রাম অ্যাকাউন্ট লগআউট হয়েছে", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    // --- POPUP DIALOGS ---

    // Appearance / Theme Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("Appearance & Theme", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // #6 Custom Accent Color Picker
                    Text("Accent Color", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(
                            null to MaterialTheme.colorScheme.primary,
                            MaterialTheme.telefyColors.cloud to MaterialTheme.telefyColors.cloud,
                            MaterialTheme.telefyColors.success to MaterialTheme.telefyColors.success,
                            MaterialTheme.colorScheme.tertiary to MaterialTheme.colorScheme.tertiary,
                            MaterialTheme.telefyColors.warning to MaterialTheme.telefyColors.warning
                        ).forEach { (accentVal, swatchCol) ->
                            val isSel = ThemeManager.customAccentColor == accentVal
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(swatchCol)
                                    .border(if (isSel) 2.5.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    .clickable { ThemeManager.saveCustomAccent(context, accentVal) }
                            )
                        }
                    }
                    ThemePreset.values().forEach { preset ->
                        val isSelected = ThemeManager.currentPreset == preset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .background(if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable {
                                    ThemeManager.savePreset(context, preset)
                                    showThemeDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(preset.icon, style = MaterialTheme.typography.titleLarge)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    preset.displayName,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                                Text(preset.description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                            // #10 Theme Live Preview Swatches
                            val previewScheme = ThemeManager.getColorScheme(preset)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(end = 6.dp)) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(previewScheme.background))
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(previewScheme.surface))
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(previewScheme.primary))
                            }
                            if (isSelected) {
                                Text("✓", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Auto-backup Dialog
    if (showAutoBackupDialog) {
        val autoFolders = remember { mutableStateMapOf<String, Boolean>() }
        var isBackingUpNow by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            DeviceStorageManager.getAutoBackupFolders(context).forEach { (f, enabled) ->
                autoFolders[f] = enabled
            }
        }

        AlertDialog(
            onDismissRequest = { showAutoBackupDialog = false },
            title = { Text("Auto-backup Folders", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val folderIcons = mapOf(
                        "Camera" to "📸",
                        "Screenshots" to "📱",
                        "WhatsApp Images" to "💬",
                        "Telegram" to "✈️",
                        "Downloads" to "📥"
                    )

                    folderIcons.keys.forEach { folderName ->
                        val isChecked = autoFolders[folderName] ?: false
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(folderIcons[folderName] ?: "📁", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(folderName, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            }
                            Switch(
                                checked = isChecked,
                                onCheckedChange = { newState ->
                                    autoFolders[folderName] = newState
                                    DeviceStorageManager.setAutoBackupFolder(context, folderName, newState)
                                }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    HorizontalDivider(color = dividerColor)
                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = {
                            isBackingUpNow = true
                            val queued = TransferManager.backupAllPendingFiles(context)
                            Toast.makeText(context, "$queued টি পেন্ডিং ফাইল ব্যাকআপ কিউতে যুক্ত হয়েছে! ☁️⚡", Toast.LENGTH_SHORT).show()
                            showAutoBackupDialog = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Trigger Auto-Backup Now ⚡", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAutoBackupDialog = false }) {
                    Text("Done", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Cleanup Center Dialog
    if (showCleanupDialog) {
        var cacheSizeBytes by remember { mutableLongStateOf(TeleDriveApp.getCacheSizeBytes()) }
        AlertDialog(
            onDismissRequest = { showCleanupDialog = false },
            title = { Text("Cleanup Center", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Temporary disk & memory cache:", color = Color.LightGray, style = MaterialTheme.typography.bodyMedium)
                    Text("${(cacheSizeBytes / (1024 * 1024)).coerceAtLeast(0)} MB used", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            TeleDriveApp.clearAppCache()
                            cacheSizeBytes = TeleDriveApp.getCacheSizeBytes()
                            Toast.makeText(context, "ক্যাশ খালি করা হয়েছে! 🧹", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Cache Now", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCleanupDialog = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Security Dialog (v12.4 Privacy & Security)
    if (showSecurityDialog) {
        var isBiometricEnabled by remember {
            mutableStateOf(BiometricLockManager.isLockEnabled(context))
        }
        var isPrivacyBlurEnabled by remember {
            mutableStateOf(com.teledrive.app.security.CloudCryptoManager.isAppSwitchPrivacyEnabled(context))
        }
        var isE2EEnabled by remember {
            mutableStateOf(com.teledrive.app.security.CloudCryptoManager.isE2EEncryptionEnabled(context))
        }
        var e2ePassphrase by remember {
            mutableStateOf(com.teledrive.app.security.CloudCryptoManager.getDefaultE2EPassphrase(context))
        }
        var isVaultPinSet by remember {
            mutableStateOf(com.teledrive.app.storage.VaultLockManager.isVaultLockEnabled(context))
        }
        var vaultPinInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showSecurityDialog = false },
            title = { Text("Privacy & Security", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric App Lock", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Require Fingerprint/Face Unlock", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = isBiometricEnabled,
                            onCheckedChange = { newState ->
                                isBiometricEnabled = newState
                                BiometricLockManager.setLockEnabled(context, newState)
                            }
                        )
                    }
                    if (isBiometricEnabled) {
                        var lockTimeoutSec by remember { mutableIntStateOf(BiometricLockManager.getAutoLockTimeoutSec(context)) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-Lock:", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            listOf(0 to "Now", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (sec, lbl) ->
                                val isSel = lockTimeoutSec == sec
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = if (isSel) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable {
                                        lockTimeoutSec = sec
                                        BiometricLockManager.setAutoLockTimeoutSec(context, sec)
                                    }
                                ) {
                                    Text(
                                        text = lbl,
                                        color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = dividerColor)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("App-Switch Privacy Blur", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("FLAG_SECURE + blur screen in Recents", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = isPrivacyBlurEnabled,
                            onCheckedChange = { newState ->
                                isPrivacyBlurEnabled = newState
                                com.teledrive.app.security.CloudCryptoManager.setAppSwitchPrivacyEnabled(context, newState)
                            }
                        )
                    }
                    HorizontalDivider(color = dividerColor)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("E2E AES-256 Upload Mode", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Encrypt files locally before Telegram upload", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = isE2EEnabled,
                            onCheckedChange = { newState ->
                                isE2EEnabled = newState
                                com.teledrive.app.security.CloudCryptoManager.setE2EEncryptionEnabled(context, newState)
                            }
                        )
                    }
                    OutlinedTextField(
                        value = e2ePassphrase,
                        onValueChange = {
                            e2ePassphrase = it
                            com.teledrive.app.security.CloudCryptoManager.setDefaultE2EPassphrase(context, it)
                        },
                        label = { Text("E2E Encryption Key / Password", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.telefyColors.cloud,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    HorizontalDivider(color = dividerColor)
                    Text(
                        text = if (isVaultPinSet) "Secret Cloud Vault PIN: Enabled 🔒" else "Set Secret Cloud Vault PIN",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = vaultPinInput,
                            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) vaultPinInput = it },
                            placeholder = { Text("4-6 digit PIN", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedBorderColor = MaterialTheme.telefyColors.cloud,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline
                            )
                        )
                        Button(
                            onClick = {
                                if (vaultPinInput.length >= 4) {
                                    com.teledrive.app.storage.VaultLockManager.setVaultPin(context, vaultPinInput)
                                    isVaultPinSet = true
                                    vaultPinInput = ""
                                }
                            },
                            enabled = vaultPinInput.length >= 4,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(if (isVaultPinSet) "Update" else "Set PIN", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Text("Encryption: PBKDF2 + AES-256-GCM Engine Active 🔒", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showSecurityDialog = false }) {
                    Text("Done", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Rules Dialog
    if (showRulesDialog) {
        var isWifiOnly by remember { mutableStateOf(DeviceStorageManager.isWifiOnlyBackup(context)) }
        var isChargingOnly by remember { mutableStateOf(DeviceStorageManager.isChargingOnlyBackup(context)) }
        var dedupEnabled by remember { mutableStateOf(DeviceStorageManager.isDuplicatePreventionEnabled(context)) }
        var nightScheduleEnabled by remember { mutableStateOf(com.teledrive.app.storage.NightOwlScheduler.isNightOwlEnabled(context)) }
        var startHour by remember { mutableIntStateOf(com.teledrive.app.storage.NightOwlScheduler.getScheduleStartHour(context)) }
        var endHour by remember { mutableIntStateOf(com.teledrive.app.storage.NightOwlScheduler.getScheduleEndHour(context)) }
        var separateVaults by remember { mutableStateOf(telegramManager.isSeparateVaultsEnabled()) }
        var realtimeWatcher by remember { mutableStateOf(com.teledrive.app.storage.RealtimeFolderWatcher.isEnabled(context)) }
        var channelPoolCsv by remember { mutableStateOf(telegramManager.getBalancedChannelPoolCsv()) }
        var allowedWifiSsid by remember { mutableStateOf(DeviceStorageManager.getAllowedWifiSsid(context)) }
        var deviceProfileName by remember { mutableStateOf(com.teledrive.app.storage.DeviceProfileManager.getProfileName(context)) }
        var autoOffloadEnabled by remember { mutableStateOf(com.teledrive.app.storage.DeviceProfileManager.isAutoOffloadEnabled(context)) }
        var strictIsolation by remember { mutableStateOf(com.teledrive.app.storage.DeviceProfileManager.isStrictIsolationEnabled(context)) }
        var graceHours by remember { mutableIntStateOf(com.teledrive.app.storage.DeviceProfileManager.getOffloadGraceHours(context)) }
        val (offloadedCount, offloadedBytes) = remember(autoOffloadEnabled) {
            com.teledrive.app.storage.DeviceProfileManager.getOffloadedStats(context)
        }

        AlertDialog(
            onDismissRequest = { showRulesDialog = false },
            title = { Text("Backup Rules & Device Profile", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = deviceProfileName,
                        onValueChange = {
                            deviceProfileName = it
                            com.teledrive.app.storage.DeviceProfileManager.setProfileName(context, it)
                        },
                        label = { Text("This Phone Profile Name (e.g. Phone 1)", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.telefyColors.success,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Zero Local Storage (Auto-Offload) 🗑️", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Auto-delete from phone after verified cloud upload", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = autoOffloadEnabled,
                            onCheckedChange = {
                                autoOffloadEnabled = it
                                com.teledrive.app.storage.DeviceProfileManager.setZeroFileLossConfirmed(context, it)
                                com.teledrive.app.storage.DeviceProfileManager.setAutoOffloadEnabled(context, it)
                                if (it) realtimeWatcher = true
                            }
                        )
                    }
                    if (autoOffloadEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (graceHours == 0) "Offload Timing: Instant (0h)" else "Offload Timing: After 24h",
                                color = MaterialTheme.telefyColors.success,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(
                                onClick = {
                                    val next = if (graceHours == 0) 24 else 0
                                    graceHours = next
                                    com.teledrive.app.storage.DeviceProfileManager.setOffloadGraceHours(context, next)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Switch", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    if (offloadedCount > 0) {
                        Text(
                            text = "Freed: $offloadedCount files (${String.format("%.1f", offloadedBytes / (1024.0 * 1024.0))} MB) ✓",
                            color = MaterialTheme.telefyColors.cloud,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Isolate Device Profile Data", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Keep each phone's folders separate in Cloud", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = strictIsolation,
                            onCheckedChange = {
                                strictIsolation = it
                                com.teledrive.app.storage.DeviceProfileManager.setStrictIsolationEnabled(context, it)
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            val count = com.teledrive.app.storage.DeviceProfileManager.applyRecommendedSpaceSaverPreset(context)
                            android.widget.Toast.makeText(
                                context,
                                "⚡ Space Saver Preset applied to $count folders (Camera stays Keep Both)!",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text("⚡ Apply Recommended Space Saver Preset", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider(color = dividerColor)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Real-Time Folder Sync Watcher ⚡", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Instant upload via FileObserver on new photos", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = realtimeWatcher,
                            onCheckedChange = {
                                realtimeWatcher = it
                                com.teledrive.app.storage.RealtimeFolderWatcher.setEnabled(context, it)
                            }
                        )
                    }
                    OutlinedTextField(
                        value = channelPoolCsv,
                        onValueChange = {
                            channelPoolCsv = it
                            telegramManager.setBalancedChannelPoolCsv(it)
                        },
                        label = { Text("Load-Balance Channel Pool IDs (comma)", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.telefyColors.cloud,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    OutlinedTextField(
                        value = allowedWifiSsid,
                        onValueChange = {
                            allowedWifiSsid = it
                            DeviceStorageManager.setAllowedWifiSsid(context, it)
                        },
                        label = { Text("Home Wi-Fi SSID Whitelist (optional)", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.telefyColors.success,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    // #10 Profile & Rules JSON Export / Import Transfer + #1 QR Card
                    var showTransferJson by remember { mutableStateOf(false) }
                    var showQrMatrixDialog by remember { mutableStateOf(false) }
                    var importJsonText by remember { mutableStateOf("") }
                    var uploadLimitKbps by remember { mutableIntStateOf(DeviceStorageManager.getUploadSpeedLimitKbps(context)) }
                    var dupReminder by remember { mutableStateOf(DeviceStorageManager.isDuplicateReminderEnabled(context)) }
                    var backupReminder by remember { mutableStateOf(DeviceStorageManager.isBackupReminderEnabled(context)) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Upload Speed Limit:", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        listOf(0 to "Max", 512 to "512K", 1024 to "1M", 2048 to "2M").forEach { (kbps, lbl) ->
                            val active = uploadLimitKbps == kbps
                            Text(
                                text = lbl,
                                color = if (active) MaterialTheme.telefyColors.onCloud else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(if (active) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        uploadLimitKbps = kbps
                                        DeviceStorageManager.setUploadSpeedLimitKbps(context, kbps)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Weekly Duplicate Clean Reminder", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                        Switch(checked = dupReminder, onCheckedChange = {
                            dupReminder = it
                            DeviceStorageManager.setDuplicateReminderEnabled(context, it)
                        })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Scheduled Cloud Backup Reminder", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                        Switch(checked = backupReminder, onCheckedChange = {
                            backupReminder = it
                            DeviceStorageManager.setBackupReminderEnabled(context, it)
                        })
                    }
                    var stealthMode by remember {
                        mutableStateOf(context.getSharedPreferences("teledrive_prefs", android.content.Context.MODE_PRIVATE).getBoolean("stealth_minimal_mode", false))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🕶️ Stealth Minimal Mode", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                        Switch(checked = stealthMode, onCheckedChange = {
                            stealthMode = it
                            context.getSharedPreferences("teledrive_prefs", android.content.Context.MODE_PRIVATE).edit().putBoolean("stealth_minimal_mode", it).apply()
                        })
                    }
                    var uploadChime by remember { mutableStateOf(DeviceStorageManager.isUploadChimeEnabled(context)) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🔔 Upload Completion Chime", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                        Switch(checked = uploadChime, onCheckedChange = {
                            uploadChime = it
                            DeviceStorageManager.setUploadChimeEnabled(context, it)
                        })
                    }
                    var excludedFoldersCsv by remember { mutableStateOf(DeviceStorageManager.getExcludedFoldersCsv(context)) }
                    OutlinedTextField(
                        value = excludedFoldersCsv,
                        onValueChange = {
                            excludedFoldersCsv = it
                            DeviceStorageManager.setExcludedFoldersCsv(context, it)
                        },
                        label = { Text("Excluded Folders (comma separated)", style = MaterialTheme.typography.labelSmall) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            focusedBorderColor = MaterialTheme.telefyColors.warning,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    var autoCleanSs7d by remember { mutableStateOf(DeviceStorageManager.isAutoCleanScreenshots7dEnabled(context)) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Clean Screenshots (7 Days)", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelMedium)
                        Switch(checked = autoCleanSs7d, onCheckedChange = {
                            autoCleanSs7d = it
                            DeviceStorageManager.setAutoCleanScreenshots7dEnabled(context, it)
                        })
                    }
                    // #10 Scheduled Daily Backup Window
                    var backupWinPreset by remember { mutableIntStateOf(DeviceStorageManager.getBackupWindowPreset(context)) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Schedule:", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                        listOf(0 to "Anytime", 1 to "Night", 2 to "Morning").forEach { (idx, lbl) ->
                            val active = backupWinPreset == idx
                            Text(
                                text = lbl,
                                color = if (active) MaterialTheme.telefyColors.onCloud else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .background(if (active) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        backupWinPreset = idx
                                        DeviceStorageManager.setBackupWindowPreset(context, idx)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    var glassAlphaVal by remember { mutableFloatStateOf(com.teledrive.app.ui.theme.ThemeManager.glassAlpha) }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("Glass Card Opacity (${(glassAlphaVal * 100).toInt()}%)", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                        Slider(
                            value = glassAlphaVal,
                            onValueChange = {
                                glassAlphaVal = it
                                com.teledrive.app.ui.theme.ThemeManager.saveGlassAlpha(context, it)
                            },
                            valueRange = 0.55f..0.95f
                        )
                    }
                    var showChangelog by remember { mutableStateOf(false) }
                    OutlinedButton(
                        onClick = { showChangelog = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text("📜 What's New (v12.31 Changelog)", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                val fullJson = org.json.JSONObject().apply {
                                    put("profileName", deviceProfileName)
                                    put("autoOffload", autoOffloadEnabled)
                                    put("graceHours", graceHours)
                                    put("strictIsolation", strictIsolation)
                                    put("allowedWifiSsid", allowedWifiSsid)
                                    put("folderMirror", com.teledrive.app.storage.CloudFolderManager.exportMirrorJson(context))
                                }.toString(2)
                                val dir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
                                dir.mkdirs()
                                val outFile = java.io.File(dir, "TeleDrive_FullBackup_${System.currentTimeMillis()}.json")
                                outFile.writeText(fullJson)
                                android.widget.Toast.makeText(context, "📦 Saved Full Backup: ${outFile.name}", android.widget.Toast.LENGTH_LONG).show()
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(context, "Export error: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text("📦 Export Full App Settings Backup", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    if (showChangelog) {
                        AlertDialog(
                            onDismissRequest = { showChangelog = false },
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            title = { Text("TeleDrive v12.28 Changelog", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold) },
                            text = {
                                Text(
                                    "• v12.28: Video Duration Overlay, File SHA-256 Verifier, Audio Speed, Export Failed Log, Glass Opacity Slider\n" +
                                    "• v12.27: Stealth Mode Masking, Upload Chime, Duplicate Size Filter, Vault Intruder Log\n" +
                                    "• v12.26: Cloud Gallery Zoom + Swipe Fix, Audio Sleep Timer, Video Frame Capture, Queue Search\n" +
                                    "• v12.22–25: iPhone Liquid Glass Theme, Cloud Trash (30d), Photo Collage, Decoy PIN",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = { showChangelog = false }) { Text("Close", color = MaterialTheme.telefyColors.cloud) }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showQrMatrixDialog = !showQrMatrixDialog },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text("📲 QR", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.telefyColors.cloud, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val json = org.json.JSONObject().apply {
                                    put("profileName", deviceProfileName)
                                    put("autoOffload", autoOffloadEnabled)
                                    put("graceHours", graceHours)
                                    put("strictIsolation", strictIsolation)
                                    put("allowedWifiSsid", allowedWifiSsid)
                                    put("wifiOnly", isWifiOnly)
                                }.toString()
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("TeleDriveProfile", json))
                                android.widget.Toast.makeText(context, "📋 Profile & Rules JSON copied to clipboard!", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text("📤 Export Rules", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.telefyColors.cloud, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showTransferJson = !showTransferJson },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text("📥 Import", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.telefyColors.success, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                val json = org.json.JSONObject().apply {
                                    put("profileName", deviceProfileName)
                                    put("autoOffload", autoOffloadEnabled)
                                    put("graceHours", graceHours)
                                    put("strictIsolation", strictIsolation)
                                    put("allowedWifiSsid", allowedWifiSsid)
                                    put("wifiOnly", isWifiOnly)
                                }.toString()
                                val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_TEXT, json)
                                }
                                context.startActivity(android.content.Intent.createChooser(shareIntent, "Share TeleDrive Profile Rules"))
                            },
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text("📲 Share", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.telefyColors.warning, maxLines = 1)
                        }
                    }
                    if (showQrMatrixDialog) {
                        val qrSeed = "${deviceProfileName}|${autoOffloadEnabled}|${graceHours}|${allowedWifiSsid}".hashCode()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White, MaterialTheme.shapes.small)
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            androidx.compose.foundation.Canvas(modifier = Modifier.size(110.dp)) {
                                val grid = 11
                                val cell = size.width / grid
                                for (r in 0 until grid) {
                                    for (c in 0 until grid) {
                                        val isFinder = (r < 3 && c < 3) || (r < 3 && c >= grid - 3) || (r >= grid - 3 && c < 3)
                                        val bit = isFinder || (((qrSeed xor (r * 31 + c * 17)) and 1) == 0)
                                        if (bit) {
                                            drawRect(
                                                // QR modules must stay dark on the white card for scannability.
                                                color = Color(0xFF0F172A),
                                                topLeft = androidx.compose.ui.geometry.Offset(c * cell, r * cell),
                                                size = androidx.compose.ui.geometry.Size(cell, cell)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Profile: $deviceProfileName", color = MaterialTheme.colorScheme.surfaceContainerHigh, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (showTransferJson) {
                        OutlinedTextField(
                            value = importJsonText,
                            onValueChange = { importJsonText = it },
                            label = { Text("Paste Profile Rules JSON", style = MaterialTheme.typography.labelSmall) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                        Button(
                            onClick = {
                                try {
                                    val obj = org.json.JSONObject(importJsonText.trim())
                                    if (obj.has("profileName")) {
                                        deviceProfileName = obj.getString("profileName")
                                        com.teledrive.app.storage.DeviceProfileManager.setProfileName(context, deviceProfileName)
                                    }
                                    if (obj.has("autoOffload")) {
                                        autoOffloadEnabled = obj.getBoolean("autoOffload")
                                        com.teledrive.app.storage.DeviceProfileManager.setAutoOffloadEnabled(context, autoOffloadEnabled)
                                    }
                                    if (obj.has("graceHours")) {
                                        graceHours = obj.getInt("graceHours")
                                        com.teledrive.app.storage.DeviceProfileManager.setOffloadGraceHours(context, graceHours)
                                    }
                                    if (obj.has("strictIsolation")) {
                                        strictIsolation = obj.getBoolean("strictIsolation")
                                        com.teledrive.app.storage.DeviceProfileManager.setStrictIsolationEnabled(context, strictIsolation)
                                    }
                                    if (obj.has("allowedWifiSsid")) {
                                        allowedWifiSsid = obj.getString("allowedWifiSsid")
                                        DeviceStorageManager.setAllowedWifiSsid(context, allowedWifiSsid)
                                    }
                                    showTransferJson = false
                                    android.widget.Toast.makeText(context, "✅ Profile & Rules imported!", android.widget.Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    android.widget.Toast.makeText(context, "Invalid JSON: ${e.message}", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.telefyColors.success)
                        ) {
                            Text("Apply Imported Rules", color = MaterialTheme.telefyColors.onSuccess, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider(color = dividerColor)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi Only Backup", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Save cellular mobile data", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = isWifiOnly,
                            onCheckedChange = {
                                isWifiOnly = it
                                DeviceStorageManager.setWifiOnlyBackup(context, it)
                            }
                        )
                    }

                    HorizontalDivider(color = dividerColor)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Charging Only Backup", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Save battery power", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = isChargingOnly,
                            onCheckedChange = {
                                isChargingOnly = it
                                DeviceStorageManager.setChargingOnlyBackup(context, it)
                            }
                        )
                    }

                    HorizontalDivider(color = dividerColor)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SHA-256 Duplicate Prevention", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Skip identical files already in cloud", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = dedupEnabled,
                            onCheckedChange = {
                                dedupEnabled = it
                                DeviceStorageManager.setDuplicatePreventionEnabled(context, it)
                            }
                        )
                    }

                    HorizontalDivider(color = dividerColor)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Multi-Channel Category Vaults", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Separate Telegram channels for Photos/Videos/Docs", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = separateVaults,
                            onCheckedChange = {
                                separateVaults = it
                                telegramManager.setSeparateVaultsEnabled(it)
                            }
                        )
                    }

                    HorizontalDivider(color = dividerColor)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scheduled Backup Window", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Run only at ${startHour}:00 – ${endHour}:00 (Charging + Wi-Fi)", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = nightScheduleEnabled,
                            onCheckedChange = {
                                nightScheduleEnabled = it
                                com.teledrive.app.storage.NightOwlScheduler.setNightOwlEnabled(context, it)
                            }
                        )
                    }
                    if (nightScheduleEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                Triple("12AM–6AM", 0, 6),
                                Triple("2AM–7AM", 2, 7),
                                Triple("11PM–5AM", 23, 5)
                            ).forEach { (lbl, s, e) ->
                                FilterChip(
                                    selected = startHour == s && endHour == e,
                                    onClick = {
                                        startHour = s
                                        endHour = e
                                        com.teledrive.app.storage.NightOwlScheduler.setScheduleWindow(context, s, e)
                                    },
                                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRulesDialog = false }) {
                    Text("Done", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Advanced Dialog
    if (showAdvancedDialog) {
        var deleteAfterBackup by remember {
            mutableStateOf(DeviceStorageManager.isDeleteAfterBackupEnabled(context))
        }
        var isReindexing by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAdvancedDialog = false },
            title = { Text("Advanced Cloud Options", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Delete local file after backup", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Free up phone space automatically", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = deleteAfterBackup,
                            onCheckedChange = {
                                deleteAfterBackup = it
                                DeviceStorageManager.setDeleteAfterBackupEnabled(context, it)
                            }
                        )
                    }

                    HorizontalDivider(color = dividerColor)

                    // Re-index Full Vault Button
                    OutlinedButton(
                        onClick = {
                            isReindexing = true
                            telegramManager.syncBackedUpFilesFromTelegram(context) { totalIndexed ->
                                isReindexing = false
                                Toast.makeText(context, "$totalIndexed টি ক্লাউড ফাইল রি-ইনডেক্স ও সিঙ্ক সম্পন্ন হয়েছে! ☁️✓", Toast.LENGTH_LONG).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        if (isReindexing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.telefyColors.cloud, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Re-indexing Telegram Vault...", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelMedium)
                        } else {
                            Icon(Icons.Rounded.Sync, contentDescription = null, tint = MaterialTheme.telefyColors.cloud, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Re-index Full Cloud Vault (Fix Counts)", color = MaterialTheme.telefyColors.cloud, style = MaterialTheme.typography.labelMedium)
                        }
                    }

                    // Reset Cache Button
                    OutlinedButton(
                        onClick = {
                            telegramManager.resetAndCleanDatabase()
                            Toast.makeText(context, "ইঞ্জিন ক্যাশ ক্লিন ও রিসেট করা হয়েছে! 🧹", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = MaterialTheme.telefyColors.warning, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reset TDLib Engine Database", color = MaterialTheme.telefyColors.warning, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdvancedDialog = false }) {
                    Text("Done", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Pro Dialog
    if (showProDialog) {
        val proPrefs = context.getSharedPreferences("teledrive_pro_prefs", android.content.Context.MODE_PRIVATE)
        var filesOver2Gb by remember { mutableStateOf(proPrefs.getBoolean("files_over_2gb", true)) }
        var turboUpload by remember { mutableStateOf(proPrefs.getBoolean("turbo_upload", true)) }

        AlertDialog(
            onDismissRequest = { showProDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("👑", style = MaterialTheme.typography.headlineSmall)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("TeleDrive Pro Active", color = MaterialTheme.telefyColors.warning, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Lifetime VIP Cloud Status Enabled • Unlimited Storage (2000+ GB)",
                        color = Color.LightGray,
                        style = MaterialTheme.typography.labelMedium
                    )
                    HorizontalDivider(color = dividerColor)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Files over 2 GB Support", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Upload up to 4GB files per item", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = filesOver2Gb,
                            onCheckedChange = {
                                filesOver2Gb = it
                                proPrefs.edit().putBoolean("files_over_2gb", it).apply()
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Turbo Parallel Uploads (4x Streams)", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Maximum bandwidth utilization", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = turboUpload,
                            onCheckedChange = {
                                turboUpload = it
                                proPrefs.edit().putBoolean("turbo_upload", it).apply()
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProDialog = false }) {
                    Text("Save & Close", color = MaterialTheme.telefyColors.warning)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Support Dialog
    if (showSupportDialog) {
        AlertDialog(
            onDismissRequest = { showSupportDialog = false },
            title = { Text("Contact Support", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    text = "TeleDrive Support Team\nTelegram: @teledrive_support\nVersion: 8.7 Enterprise Edition",
                    color = Color.LightGray,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showSupportDialog = false }) {
                    Text("Close", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }

    // Language Dialog
    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Language Selection", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("✓ System default (English / Bengali)", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text("Done", color = MaterialTheme.colorScheme.primary)
                }
            },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    }
}

@Composable
private fun TDriveSettingsRow(
    icon: ImageVector,
    iconBgColor: Color,
    title: String,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    proBadge: Boolean = false,
    subtitleValue: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(MaterialTheme.shapes.small)
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = title,
            color = titleColor,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )

        if (proBadge) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = "PRO",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        if (subtitleValue != null) {
            Text(
                text = subtitleValue,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
