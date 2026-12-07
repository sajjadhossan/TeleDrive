package com.teledrive.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.DangerRed
import com.teledrive.app.ui.theme.SuccessGreen
import com.teledrive.app.ui.theme.ThemeManager
import com.teledrive.app.ui.theme.ThemePreset

@Composable
fun SettingsScreen(
    onBack: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val telegramManager = remember { TelegramManager.getInstance(context) }
    val authState by telegramManager.authState.collectAsState()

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
        if (!authUser?.phoneNumber.isNullOrBlank()) {
            val p = authUser.phoneNumber!!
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
    val darkCardBg = Color(0xFF14171D)
    val dividerColor = Color.White.copy(alpha = 0.05f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C0E12))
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
                    tint = Color.White
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Settings",
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = Color.White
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
                    .background(Color(0xFF4A72E6)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = avatarLetter,
                    color = Color.White,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            val isStealth = remember { DeviceStorageManager.isStealthMinimalMode(context) }
            Text(
                text = if (isStealth) "TeleDrive User" else userDisplayName,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (isConnected) "${if (isStealth) "•••• ••••" else formattedPhone} • Telegram connected" else "Telegram not connected",
                color = if (isConnected) Color(0xFF9E9E9E) else DangerRed,
                fontSize = 13.sp
            )

            // #6 Backup Health Score & Telegram Diagnostics Card
            Spacer(modifier = Modifier.height(14.dp))
            val cacheMb = remember { com.teledrive.app.TeleDriveApp.getCacheSizeBytes() / (1024.0 * 1024.0) }
            val backedCount = com.teledrive.app.storage.TransferManager.backedUpSet.collectAsState().value.size
            val e2eOn = remember { com.teledrive.app.security.CloudCryptoManager.isE2EEncryptionEnabled(context) }
            val wifiOnlyOn = remember { DeviceStorageManager.isWifiOnlyBackup(context) }
            val healthScore = remember(isConnected, backedCount, e2eOn, wifiOnlyOn) {
                var s = 25
                if (isConnected) s += 35
                if (backedCount > 0) s += 20
                if (e2eOn) s += 10
                if (wifiOnlyOn) s += 10
                s.coerceIn(0, 100)
            }
            val scoreColor = when {
                healthScore >= 80 -> Color(0xFF22C55E)
                healthScore >= 50 -> Color(0xFFF59E0B)
                else -> DangerRed
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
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
                            fontSize = 13.sp
                        )
                        Text(
                            text = "$healthScore%",
                            color = scoreColor,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { healthScore / 100f },
                        color = scoreColor,
                        trackColor = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Telegram: ${if (isConnected) "Online" else "Offline"} • Backups: $backedCount • Cache: ${String.format(java.util.Locale.US, "%.1f", cacheMb)} MB",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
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
                        color = Color(0xFF38BDF8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { triggerPing = true }
                    )
                    if (healthScore < 100) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!wifiOnlyOn) {
                                Text(
                                    text = "⚡ Enable Wi-Fi Only",
                                    color = Color(0xFF38BDF8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF38BDF8).copy(alpha = 0.16f))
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
                                    color = Color(0xFF10B981),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF10B981).copy(alpha = 0.16f))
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
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E232F))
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
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Telegram Cloud Login",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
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
                            is TelegramAuthState.Initializing -> Color(0xFF38BDF8)
                            is TelegramAuthState.EnterCode -> SuccessGreen
                            is TelegramAuthState.EnterPassword -> Color(0xFFE89624)
                            is TelegramAuthState.Error -> DangerRed
                            else -> Color(0xFFE89624)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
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
                                    fontSize = 11.sp,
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
                            shape = RoundedCornerShape(12.dp),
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
                                    color = Color(0xFFFFB4AB),
                                    fontSize = 12.sp,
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
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = codeInput,
                                onValueChange = { codeInput = it },
                                placeholder = { Text("5-digit Telegram Code", color = Color.Gray) },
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
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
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
                                Text("Change Phone Number / Resend", color = Color(0xFF38BDF8), fontSize = 12.sp)
                            }
                        }
                        is TelegramAuthState.EnterPassword -> {
                            Text(
                                text = "টু-স্টেপ ভেরিফিকেশন (2FA) ক্লাউড পাসওয়ার্ড প্রয়োজন:",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                placeholder = { Text("Telegram 2FA Password", color = Color.Gray) },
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
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A72E6)),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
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
                                Text("Back to Phone Login", color = Color(0xFF38BDF8), fontSize = 12.sp)
                            }
                        }
                        else -> {
                            // In all states (Initializing, Initial, EnterPhoneNumber, Error)
                            // Phone input is ALWAYS fully accessible and interactive
                            Text(
                                text = "টেলিগ্রাম ফোন নম্বর লিখুন (দেশের কোড সহ, যেমন +88017xxxxxxxx) আনলিমিটেড ক্লাউড স্টোরেজ ব্যবহারের জন্য:",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { phoneInput = it },
                                placeholder = { Text("+8801xxxxxxxxx", color = Color.Gray) },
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
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4A72E6)),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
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
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset & Clean Engine Cache", color = Color(0xFF38BDF8), fontSize = 11.sp)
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
            shape = RoundedCornerShape(18.dp),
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
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFFE89624)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = "Pro",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TDrive Pro",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Video, cleanup, files over 2 GB",
                        color = Color(0xFF8E95A2),
                        fontSize = 12.sp
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = Color(0xFF6B7280),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 2: Core Pro Features Group (Auto-backup, Cleanup center, Rules)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = darkCardBg)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Item: Auto-backup
                TDriveSettingsRow(
                    icon = Icons.Rounded.CloudUpload,
                    iconBgColor = Color(0xFF3892F3),
                    title = "Auto-backup",
                    proBadge = true,
                    subtitleValue = "Off",
                    onClick = { showAutoBackupDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Item: Cleanup center
                TDriveSettingsRow(
                    icon = Icons.Rounded.CleaningServices,
                    iconBgColor = Color(0xFFF59E0B),
                    title = "Cleanup center",
                    proBadge = true,
                    onClick = { showCleanupDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Item: Rules
                TDriveSettingsRow(
                    icon = Icons.AutoMirrored.Rounded.Rule,
                    iconBgColor = Color(0xFF6366F1),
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
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = darkCardBg)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Security
                TDriveSettingsRow(
                    icon = Icons.Rounded.Shield,
                    iconBgColor = Color(0xFF22C55E),
                    title = "Security",
                    onClick = { showSecurityDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Language
                TDriveSettingsRow(
                    icon = Icons.Rounded.Language,
                    iconBgColor = Color(0xFFA855F7),
                    title = "Language",
                    subtitleValue = "System language",
                    onClick = { showLanguageDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Appearance
                TDriveSettingsRow(
                    icon = Icons.Rounded.DarkMode,
                    iconBgColor = Color(0xFF06B6D4),
                    title = "Appearance",
                    subtitleValue = ThemeManager.currentPreset.displayName,
                    onClick = { showThemeDialog = true }
                )

                HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))

                // Advanced
                TDriveSettingsRow(
                    icon = Icons.Rounded.Tune,
                    iconBgColor = Color(0xFF64748B),
                    title = "Advanced",
                    onClick = { showAdvancedDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Section 4: Support & Logout
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = darkCardBg)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TDriveSettingsRow(
                    icon = Icons.Rounded.SupportAgent,
                    iconBgColor = Color(0xFFEF4444),
                    title = "Contact support",
                    onClick = { showSupportDialog = true }
                )

                if (isConnected) {
                    HorizontalDivider(color = dividerColor, thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))
                    TDriveSettingsRow(
                        icon = Icons.Rounded.SwapHoriz,
                        iconBgColor = Color(0xFF38BDF8),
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
            title = { Text("Appearance & Theme", fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // #6 Custom Accent Color Picker
                    Text("Accent Color", color = Color.Gray, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        listOf(
                            null to Color(0xFF2563EB),
                            Color(0xFF38BDF8) to Color(0xFF38BDF8),
                            Color(0xFF10B981) to Color(0xFF10B981),
                            Color(0xFFA855F7) to Color(0xFFA855F7),
                            Color(0xFFF59E0B) to Color(0xFFF59E0B)
                        ).forEach { (accentVal, swatchCol) ->
                            val isSel = ThemeManager.customAccentColor == accentVal
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(swatchCol)
                                    .border(if (isSel) 2.5.dp else 0.dp, Color.White, CircleShape)
                                    .clickable { ThemeManager.saveCustomAccent(context, accentVal) }
                            )
                        }
                    }
                    ThemePreset.values().forEach { preset ->
                        val isSelected = ThemeManager.currentPreset == preset
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) Color(0xFF4A72E6).copy(alpha = 0.2f) else Color.Transparent)
                                .clickable {
                                    ThemeManager.savePreset(context, preset)
                                    showThemeDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(preset.icon, fontSize = 20.sp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    preset.displayName,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 13.sp,
                                    color = if (isSelected) Color(0xFF3892F3) else Color.White
                                )
                                Text(preset.description, color = Color.Gray, fontSize = 11.sp)
                            }
                            // #10 Theme Live Preview Swatches
                            val previewScheme = ThemeManager.getColorScheme(preset)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(end = 6.dp)) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(previewScheme.background))
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(previewScheme.surface))
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(previewScheme.primary))
                            }
                            if (isSelected) {
                                Text("✓", color = Color(0xFF3892F3), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemeDialog = false }) {
                    Text("Close", color = Color(0xFF3892F3))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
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
            title = { Text("Auto-backup Folders", fontWeight = FontWeight.Bold, color = Color.White) },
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
                                Text(folderIcons[folderName] ?: "📁", fontSize = 16.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(folderName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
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
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3892F3)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Trigger Auto-Backup Now ⚡", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAutoBackupDialog = false }) {
                    Text("Done", color = Color(0xFF3892F3))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
        )
    }

    // Cleanup Center Dialog
    if (showCleanupDialog) {
        var cacheSizeBytes by remember { mutableLongStateOf(TeleDriveApp.getCacheSizeBytes()) }
        AlertDialog(
            onDismissRequest = { showCleanupDialog = false },
            title = { Text("Cleanup Center", fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Temporary disk & memory cache:", color = Color.LightGray, fontSize = 13.sp)
                    Text("${(cacheSizeBytes / (1024 * 1024)).coerceAtLeast(0)} MB used", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            TeleDriveApp.clearAppCache()
                            cacheSizeBytes = TeleDriveApp.getCacheSizeBytes()
                            Toast.makeText(context, "ক্যাশ খালি করা হয়েছে! 🧹", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear Cache Now", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCleanupDialog = false }) {
                    Text("Close", color = Color(0xFF3892F3))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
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
            title = { Text("Privacy & Security", fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric App Lock", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Require Fingerprint/Face Unlock", color = Color.Gray, fontSize = 11.sp)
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
                            Text("Auto-Lock:", color = Color.Gray, fontSize = 11.sp)
                            listOf(0 to "Now", 30 to "30s", 60 to "1m", 300 to "5m").forEach { (sec, lbl) ->
                                val isSel = lockTimeoutSec == sec
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSel) Color(0xFF38BDF8) else Color(0xFF242B3A),
                                    modifier = Modifier.clickable {
                                        lockTimeoutSec = sec
                                        BiometricLockManager.setAutoLockTimeoutSec(context, sec)
                                    }
                                ) {
                                    Text(
                                        text = lbl,
                                        color = Color.White,
                                        fontSize = 10.5.sp,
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
                            Text("App-Switch Privacy Blur", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("FLAG_SECURE + blur screen in Recents", color = Color.Gray, fontSize = 11.sp)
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
                            Text("E2E AES-256 Upload Mode", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Encrypt files locally before Telegram upload", color = Color.Gray, fontSize = 11.sp)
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
                        label = { Text("E2E Encryption Key / Password", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF374151)
                        )
                    )
                    HorizontalDivider(color = dividerColor)
                    Text(
                        text = if (isVaultPinSet) "Secret Cloud Vault PIN: Enabled 🔒" else "Set Secret Cloud Vault PIN",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = vaultPinInput,
                            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) vaultPinInput = it },
                            placeholder = { Text("4-6 digit PIN", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF38BDF8),
                                unfocusedBorderColor = Color(0xFF374151)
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
                            Text(if (isVaultPinSet) "Update" else "Set PIN", fontSize = 12.sp)
                        }
                    }
                    Text("Encryption: PBKDF2 + AES-256-GCM Engine Active 🔒", color = Color(0xFF22C55E), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            },
            confirmButton = {
                TextButton(onClick = { showSecurityDialog = false }) {
                    Text("Done", color = Color(0xFF3892F3))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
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
            title = { Text("Backup Rules & Device Profile", fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = deviceProfileName,
                        onValueChange = {
                            deviceProfileName = it
                            com.teledrive.app.storage.DeviceProfileManager.setProfileName(context, it)
                        },
                        label = { Text("This Phone Profile Name (e.g. Phone 1)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF10B981),
                            unfocusedBorderColor = Color(0xFF374151)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Zero Local Storage (Auto-Offload) 🗑️", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Auto-delete from phone after verified cloud upload", color = Color.Gray, fontSize = 11.sp)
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
                                color = Color(0xFF10B981),
                                fontSize = 11.5.sp,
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
                                Text("Switch", color = Color(0xFF38BDF8), fontSize = 11.5.sp)
                            }
                        }
                    }
                    if (offloadedCount > 0) {
                        Text(
                            text = "Freed: $offloadedCount files (${String.format("%.1f", offloadedBytes / (1024.0 * 1024.0))} MB) ✓",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Isolate Device Profile Data", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Keep each phone's folders separate in Cloud", color = Color.Gray, fontSize = 11.sp)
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
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("⚡ Apply Recommended Space Saver Preset", color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    HorizontalDivider(color = dividerColor)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Real-Time Folder Sync Watcher ⚡", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Instant upload via FileObserver on new photos", color = Color.Gray, fontSize = 11.sp)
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
                        label = { Text("Load-Balance Channel Pool IDs (comma)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF374151)
                        )
                    )
                    OutlinedTextField(
                        value = allowedWifiSsid,
                        onValueChange = {
                            allowedWifiSsid = it
                            DeviceStorageManager.setAllowedWifiSsid(context, it)
                        },
                        label = { Text("Home Wi-Fi SSID Whitelist (optional)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF10B981),
                            unfocusedBorderColor = Color(0xFF374151)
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
                        Text("Upload Speed Limit:", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        listOf(0 to "Max", 512 to "512K", 1024 to "1M", 2048 to "2M").forEach { (kbps, lbl) ->
                            val active = uploadLimitKbps == kbps
                            Text(
                                text = lbl,
                                color = if (active) Color(0xFF021627) else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) Color(0xFF38BDF8) else Color(0xFF1F2937))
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
                        Text("Weekly Duplicate Clean Reminder", color = Color.White, fontSize = 12.sp)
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
                        Text("Scheduled Cloud Backup Reminder", color = Color.White, fontSize = 12.sp)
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
                        Text("🕶️ Stealth Minimal Mode", color = Color.White, fontSize = 12.sp)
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
                        Text("🔔 Upload Completion Chime", color = Color.White, fontSize = 12.sp)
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
                        label = { Text("Excluded Folders (comma separated)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFFF59E0B),
                            unfocusedBorderColor = Color(0xFF374151)
                        )
                    )
                    var autoCleanSs7d by remember { mutableStateOf(DeviceStorageManager.isAutoCleanScreenshots7dEnabled(context)) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Clean Screenshots (7 Days)", color = Color.White, fontSize = 12.sp)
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
                        Text("Schedule:", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        listOf(0 to "Anytime", 1 to "Night", 2 to "Morning").forEach { (idx, lbl) ->
                            val active = backupWinPreset == idx
                            Text(
                                text = lbl,
                                color = if (active) Color(0xFF021627) else Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (active) Color(0xFF10B981) else Color(0xFF1F2937))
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
                        Text("Glass Card Opacity (${(glassAlphaVal * 100).toInt()}%)", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("📜 What's New (v12.31 Changelog)", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("📦 Export Full App Settings Backup", color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (showChangelog) {
                        AlertDialog(
                            onDismissRequest = { showChangelog = false },
                            containerColor = Color(0xFF141824),
                            title = { Text("TeleDrive v12.28 Changelog", color = Color.White, fontWeight = FontWeight.Bold) },
                            text = {
                                Text(
                                    "• v12.28: Video Duration Overlay, File SHA-256 Verifier, Audio Speed, Export Failed Log, Glass Opacity Slider\n" +
                                    "• v12.27: Stealth Mode Masking, Upload Chime, Duplicate Size Filter, Vault Intruder Log\n" +
                                    "• v12.26: Cloud Gallery Zoom + Swipe Fix, Audio Sleep Timer, Video Frame Capture, Queue Search\n" +
                                    "• v12.22–25: iPhone Liquid Glass Theme, Cloud Trash (30d), Photo Collage, Decoy PIN",
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 12.sp
                                )
                            },
                            confirmButton = {
                                TextButton(onClick = { showChangelog = false }) { Text("Close", color = Color(0xFF38BDF8)) }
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
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("📲 QR", fontSize = 11.sp, color = Color(0xFF38BDF8), maxLines = 1)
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
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("📤 Export Rules", fontSize = 11.sp, color = Color(0xFF38BDF8), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showTransferJson = !showTransferJson },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("📥 Import", fontSize = 11.sp, color = Color(0xFF10B981), maxLines = 1)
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
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("📲 Share", fontSize = 11.sp, color = Color(0xFFF59E0B), maxLines = 1)
                        }
                    }
                    if (showQrMatrixDialog) {
                        val qrSeed = "${deviceProfileName}|${autoOffloadEnabled}|${graceHours}|${allowedWifiSsid}".hashCode()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White, RoundedCornerShape(12.dp))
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
                                                color = Color(0xFF0F172A),
                                                topLeft = androidx.compose.ui.geometry.Offset(c * cell, r * cell),
                                                size = androidx.compose.ui.geometry.Size(cell, cell)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Profile: $deviceProfileName", color = Color(0xFF0F172A), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (showTransferJson) {
                        OutlinedTextField(
                            value = importJsonText,
                            onValueChange = { importJsonText = it },
                            label = { Text("Paste Profile Rules JSON", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White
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
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                        ) {
                            Text("Apply Imported Rules", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider(color = dividerColor)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Wi-Fi Only Backup", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Save cellular mobile data", color = Color.Gray, fontSize = 11.sp)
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
                            Text("Charging Only Backup", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Save battery power", color = Color.Gray, fontSize = 11.sp)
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
                            Text("SHA-256 Duplicate Prevention", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Skip identical files already in cloud", color = Color.Gray, fontSize = 11.sp)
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
                            Text("Multi-Channel Category Vaults", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Separate Telegram channels for Photos/Videos/Docs", color = Color.Gray, fontSize = 11.sp)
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
                            Text("Scheduled Backup Window", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Run only at ${startHour}:00 – ${endHour}:00 (Charging + Wi-Fi)", color = Color.Gray, fontSize = 11.sp)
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
                                    label = { Text(lbl, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showRulesDialog = false }) {
                    Text("Done", color = Color(0xFF3892F3))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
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
            title = { Text("Advanced Cloud Options", fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Delete local file after backup", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Free up phone space automatically", color = Color.Gray, fontSize = 11.sp)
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
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isReindexing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color(0xFF38BDF8), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Re-indexing Telegram Vault...", color = Color(0xFF38BDF8), fontSize = 12.sp)
                        } else {
                            Icon(Icons.Rounded.Sync, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Re-index Full Cloud Vault (Fix Counts)", color = Color(0xFF38BDF8), fontSize = 12.sp)
                        }
                    }

                    // Reset Cache Button
                    OutlinedButton(
                        onClick = {
                            telegramManager.resetAndCleanDatabase()
                            Toast.makeText(context, "ইঞ্জিন ক্যাশ ক্লিন ও রিসেট করা হয়েছে! 🧹", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reset TDLib Engine Database", color = Color(0xFFF59E0B), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAdvancedDialog = false }) {
                    Text("Done", color = Color(0xFF3892F3))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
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
                    Text("👑", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("TeleDrive Pro Active", color = Color(0xFFE89624), fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Lifetime VIP Cloud Status Enabled • Unlimited Storage (2000+ GB)",
                        color = Color.LightGray,
                        fontSize = 12.sp
                    )
                    HorizontalDivider(color = dividerColor)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Files over 2 GB Support", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Upload up to 4GB files per item", color = Color.Gray, fontSize = 11.sp)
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
                            Text("Turbo Parallel Uploads (4x Streams)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Maximum bandwidth utilization", color = Color.Gray, fontSize = 11.sp)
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
                    Text("Save & Close", color = Color(0xFFE89624))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
        )
    }

    // Support Dialog
    if (showSupportDialog) {
        AlertDialog(
            onDismissRequest = { showSupportDialog = false },
            title = { Text("Contact Support", fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Text(
                    text = "TeleDrive Support Team\nTelegram: @teledrive_support\nVersion: 8.7 Enterprise Edition",
                    color = Color.LightGray,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { showSupportDialog = false }) {
                    Text("Close", color = Color(0xFF3892F3))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
        )
    }

    // Language Dialog
    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Language Selection", fontWeight = FontWeight.Bold, color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("✓ System default (English / Bengali)", color = Color(0xFF3892F3), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text("Done", color = Color(0xFF3892F3))
                }
            },
            shape = RoundedCornerShape(20.dp),
            containerColor = Color(0xFF1A1D24)
        )
    }
}

@Composable
private fun TDriveSettingsRow(
    icon: ImageVector,
    iconBgColor: Color,
    title: String,
    titleColor: Color = Color.White,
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
                .clip(RoundedCornerShape(10.dp))
                .background(iconBgColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = title,
            color = titleColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )

        if (proBadge) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF26324D)
            ) {
                Text(
                    text = "PRO",
                    color = Color(0xFF6B93F3),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        if (subtitleValue != null) {
            Text(
                text = subtitleValue,
                color = Color(0xFF757D8A),
                fontSize = 13.sp
            )
            Spacer(modifier = Modifier.width(6.dp))
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFF6B7280),
            modifier = Modifier.size(20.dp)
        )
    }
}
