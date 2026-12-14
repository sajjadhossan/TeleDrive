package com.teledrive.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.NavDestination
import com.teledrive.app.security.BiometricLockManager
import com.teledrive.app.security.CloudCryptoManager
import com.teledrive.app.storage.TransferManager
import com.teledrive.app.ui.components.InAppMediaViewerDialog
import com.teledrive.app.ui.components.bounceClick
import com.teledrive.app.ui.screens.*
import com.teledrive.app.ui.theme.TelefyTheme
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Custom exit animation: smooth zoom & fade out
        splashScreen.setOnExitAnimationListener { splashScreenViewProvider ->
            val iconView = splashScreenViewProvider.iconView
            val splashView = splashScreenViewProvider.view

            iconView.animate()
                .scaleX(1.15f)
                .scaleY(1.15f)
                .alpha(0f)
                .setDuration(350L)
                .setInterpolator(android.view.animation.AccelerateInterpolator())
                .withEndAction {
                    splashView.animate()
                        .alpha(0f)
                        .setDuration(200L)
                        .withEndAction {
                            splashScreenViewProvider.remove()
                        }
                        .start()
                }
                .start()
        }

        // 100% Immersive Edge-to-Edge with transparent system bars
        WindowCompat.setDecorFitsSystemWindows(window, false)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )

        setContent {
            TelefyTheme {
                TelefyMainApp()
            }
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun TelefyMainApp() {
    val context = LocalContext.current
    val activity = context as? ComponentActivity
    var isUnlocked by remember {
        mutableStateOf(!BiometricLockManager.isLockEnabled(context))
    }
    var isMediaFullscreen by remember { mutableStateOf(false) }
    var viewingFile by remember { mutableStateOf<FileItem?>(null) }
    var isPrivacyShieldActive by remember { mutableStateOf(false) }
    val isAppSwitchPrivacyEnabled by CloudCryptoManager.isAppSwitchPrivacyEnabled.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    // #9: Vault group creation feedback
    val vaultStatusMessage by com.teledrive.app.telegram.TelegramManager.getInstance(context).vaultStatusMessage.collectAsState()
    LaunchedEffect(vaultStatusMessage) {
        val msg = vaultStatusMessage
        if (msg != null) {
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
            com.teledrive.app.telegram.TelegramManager.getInstance(context).consumeVaultStatusMessage()
        }
    }

    // #17 App-Switch Privacy Blur: FLAG_SECURE + Recents Shield + auto-lock Secret Vault
    LaunchedEffect(isAppSwitchPrivacyEnabled) {
        val window = activity?.window ?: return@LaunchedEffect
        if (isAppSwitchPrivacyEnabled) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    var lastBackgroundMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    if (CloudCryptoManager.isAppSwitchPrivacyEnabled(context)) {
                        isPrivacyShieldActive = true
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    lastBackgroundMs = System.currentTimeMillis()
                    if (CloudCryptoManager.isAppSwitchPrivacyEnabled(context)) {
                        isPrivacyShieldActive = true
                    }
                    CloudCryptoManager.lockSecretVault()
                }
                Lifecycle.Event.ON_RESUME -> {
                    isPrivacyShieldActive = false
                    if (BiometricLockManager.isLockEnabled(context) && lastBackgroundMs > 0L) {
                        val timeoutMs = BiometricLockManager.getAutoLockTimeoutSec(context) * 1000L
                        if (System.currentTimeMillis() - lastBackgroundMs >= timeoutMs) {
                            isUnlocked = false
                            if (activity != null) {
                                BiometricLockManager.promptBiometric(
                                    activity = activity,
                                    onSuccess = { isUnlocked = true },
                                    onError = {}
                                )
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentScreen by remember { mutableStateOf(NavDestination.HOME) }
    val hazeState = remember { HazeState() }

    var showPermissionSetupGate by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val hasAllFiles = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
        if (!hasAllFiles) {
            showPermissionSetupGate = true
        } else {
            showPermissionSetupGate = false
        }
    }

    val manageStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val hasAllFiles = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
        if (hasAllFiles) {
            showPermissionSetupGate = false
            com.teledrive.app.storage.RealtimeFolderWatcher.refreshWatchers(context)
            com.teledrive.app.storage.AutoSyncEngine.triggerImmediateSync(context)
        }
    }

    // Prompt biometric lock if enabled
    LaunchedEffect(Unit) {
        if (BiometricLockManager.isLockEnabled(context) && activity != null) {
            BiometricLockManager.promptBiometric(
                activity = activity,
                onSuccess = { isUnlocked = true },
                onError = { /* stays locked */ }
            )
        }
    }

    // Auto-request all permissions immediately on launch & start auto-sync
    LaunchedEffect(Unit) {
        CloudCryptoManager.init(context)
        com.teledrive.app.ui.theme.ThemeManager.init(context)
        com.teledrive.app.storage.DeviceProfileManager.init(context)
        TransferManager.init(context)
        com.teledrive.app.storage.AutoSyncEngine.startAutoSync(context)
        // #9 Cold-Launch Optimization: defer heavy background checks so first frame renders <0.5s
        kotlinx.coroutines.delay(400L)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.teledrive.app.storage.LowStorageMonitor.checkAndNotifyIfLow(context)
            com.teledrive.app.storage.CloudFolderManager.pullSyncIndexFromTelegram(context)
        }
        if (com.teledrive.app.storage.RealtimeFolderWatcher.isEnabled(context)) {
            com.teledrive.app.storage.RealtimeFolderWatcher.start(context)
        }

        // #12 Handle "Share to TeleDrive" (ACTION_SEND / ACTION_SEND_MULTIPLE)
        activity?.intent?.let { incoming ->
            val sharedUris = mutableListOf<Uri>()
            when (incoming.action) {
                Intent.ACTION_SEND -> {
                    @Suppress("DEPRECATION")
                    incoming.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { sharedUris.add(it) }
                }
                Intent.ACTION_SEND_MULTIPLE -> {
                    @Suppress("DEPRECATION")
                    incoming.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { sharedUris.addAll(it) }
                }
            }
            if (sharedUris.isNotEmpty()) {
                val shareDir = java.io.File(context.cacheDir, "shared_to_teledrive").apply { mkdirs() }
                val itemsToUpload = sharedUris.mapIndexedNotNull { idx, uri ->
                    try {
                        var dispName = "shared_${System.currentTimeMillis()}_$idx"
                        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                            val col = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (col >= 0 && c.moveToFirst()) dispName = c.getString(col) ?: dispName
                        }
                        val outFile = java.io.File(shareDir, dispName)
                        context.contentResolver.openInputStream(uri)?.use { input ->
                            java.io.FileOutputStream(outFile).use { output -> input.copyTo(output) }
                        }
                        FileItem(
                            id = outFile.absolutePath,
                            name = outFile.name,
                            path = outFile.absolutePath,
                            sizeBytes = outFile.length(),
                            lastModified = System.currentTimeMillis(),
                            isDirectory = false,
                            type = com.teledrive.app.storage.DeviceStorageManager.detectFileType(outFile.name)
                        )
                    } catch (_: Exception) { null }
                }
                if (itemsToUpload.isNotEmpty()) {
                    TransferManager.enqueueBatchUpload(context, itemsToUpload, "Shared_To_TeleDrive")
                    android.widget.Toast.makeText(
                        context,
                        "☁️ Uploading ${itemsToUpload.size} shared file(s) to TeleDrive!",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                incoming.action = null
            }
        }

        val hasAllFiles = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
        val hasMediaPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_MEDIA_IMAGES) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (!hasAllFiles || !hasMediaPerm) {
            showPermissionSetupGate = true
        }
    }

    if (showPermissionSetupGate) {
        val hasAllFilesNow = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()
        val hasMediaNow = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_MEDIA_IMAGES) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        AlertDialog(
            onDismissRequest = { showPermissionSetupGate = false },
            containerColor = Color(0xFF0F172A),
            title = {
                Text(
                    "🔐 ফোল্ডার ব্যাকআপ ও অটো-ডিলিট সেটআপ",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "অ্যাপ ইনস্টল/আপডেটের পর ফোনের সব ফোল্ডার পড়া, অটো-ব্যাকআপ ও ব্যাকআপ শেষে ফোন থেকে ফাইল ডিলিট করার জন্য নিচের পারমিশনগুলো প্রয়োজন:",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                    Text(
                        text = if (hasMediaNow) "✅ Media & Photos পারমিশন: চালু" else "❌ Media & Photos পারমিশন: বাকি",
                        color = if (hasMediaNow) Color(0xFF10B981) else Color(0xFFFBBF24),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (hasAllFilesNow) "✅ All Files Access (অটো-ডিলিট): চালু" else "❌ All Files Access (অটো-ডিলিট): বাকি",
                        color = if (hasAllFilesNow) Color(0xFF10B981) else Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (!hasMediaNow) {
                            val permissions = mutableListOf<String>()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                permissions.add(android.Manifest.permission.READ_MEDIA_IMAGES)
                                permissions.add(android.Manifest.permission.READ_MEDIA_VIDEO)
                                permissions.add(android.Manifest.permission.READ_MEDIA_AUDIO)
                                permissions.add(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                permissions.add(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                                permissions.add(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            }
                            permissionLauncher.launch(permissions.toTypedArray())
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                            try {
                                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                manageStorageLauncher.launch(intent)
                            } catch (_: Exception) {
                                manageStorageLauncher.launch(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                            }
                        } else {
                            showPermissionSetupGate = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text(
                        if (!hasMediaNow) "১. Media পারমিশন দিন" else "২. All Files Access দিন",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionSetupGate = false }) {
                    Text("পরে", color = Color.Gray)
                }
            }
        )
    }

    BackHandler(enabled = currentScreen != NavDestination.HOME) {
        currentScreen = NavDestination.HOME
    }

    if (!isUnlocked && activity != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF070B18)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(32.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .background(Color(0xFF1E284A), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🔒", fontSize = 36.sp)
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "TeleDrive is Locked",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Use your device fingerprint or face recognition to unlock your cloud storage.",
                    fontSize = 13.sp,
                    color = Color.Gray,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        BiometricLockManager.promptBiometric(
                            activity = activity,
                            onSuccess = { isUnlocked = true },
                            onError = { /* retry */ }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Text("Unlock with Biometrics 👆", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }

                // #8 Custom 4/6-Digit PIN Fallback
                if (com.teledrive.app.storage.VaultLockManager.isVaultLockEnabled(context)) {
                    var appPinInput by remember { mutableStateOf("") }
                    var pinErr by remember { mutableStateOf(false) }
                    Spacer(modifier = Modifier.height(20.dp))
                    OutlinedTextField(
                        value = appPinInput,
                        onValueChange = {
                            if (it.length <= 6 && it.all { c -> c.isDigit() }) {
                                appPinInput = it
                                pinErr = false
                            }
                        },
                        placeholder = { Text("Or enter 4-6 digit PIN", fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color(0xFF374151)
                        )
                    )
                    if (pinErr) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Incorrect PIN", color = Color(0xFFEF4444), style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        enabled = appPinInput.length >= 4,
                        onClick = {
                            if (com.teledrive.app.storage.VaultLockManager.verifyPin(context, appPinInput)) {
                                isUnlocked = true
                            } else {
                                pinErr = true
                            }
                        }
                    ) {
                        Text("Unlock with PIN", color = Color.White)
                    }
                }
            }
        }
        return
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // Floating Pill Bottom Navigation Dock (Hidden during CamScanner suite or fullscreen media)
            Column(modifier = Modifier.fillMaxWidth()) {
                val activeUploads by TransferManager.activeUploads.collectAsState()
                val uploadCount = activeUploads.size
                val avgProgress = if (uploadCount > 0) activeUploads.values.average().toFloat() else 0f
                var showTransferHub by remember { mutableStateOf(false) }

                if (showTransferHub) {
                    com.teledrive.app.ui.components.TransferHubDialog(
                        onDismiss = { showTransferHub = false }
                    )
                }

                // Live Floating Cloud Transfer Bar (Tap to open Transfer Hub)
                AnimatedVisibility(
                    visible = uploadCount > 0 && !isMediaFullscreen,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.padding(horizontal = MaterialTheme.spacing.xl, vertical = MaterialTheme.spacing.xs)
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        shadowElevation = 8.dp,
                        modifier = Modifier.fillMaxWidth().height(44.dp).clickable { showTransferHub = true }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = MaterialTheme.spacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    progress = { avgProgress },
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(MaterialTheme.spacing.sm))
                                Text(
                                    text = "Uploading $uploadCount files to Telegram (${(avgProgress * 100).toInt()}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Text(
                                text = "☁️ Syncing",
                                color = MaterialTheme.telefyColors.cloud,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Floating Pill Bottom Navigation Dock
                AnimatedVisibility(
                    visible = currentScreen != NavDestination.DOCUMENTS && currentScreen != NavDestination.SETTINGS && !isMediaFullscreen,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    FloatingBottomBar(
                        currentDestination = currentScreen,
                        onNavigate = { currentScreen = it },
                        hazeState = hazeState
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (MaterialTheme.colorScheme.background == Color(0xFF070D1A)) {
                        Modifier.background(
                            androidx.compose.ui.graphics.Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF0EA5E9).copy(alpha = 0.22f),
                                    Color(0xFF6366F1).copy(alpha = 0.14f),
                                    Color(0xFF070D1A)
                                )
                            )
                        )
                    } else Modifier
                )
                .hazeSource(state = hazeState)
                .statusBarsPadding()
        ) {
            when (currentScreen) {
                NavDestination.HOME -> HomeScreen(
                    onNavigate = { currentScreen = it },
                    contentPadding = innerPadding
                )
                NavDestination.FILES -> LocalFilesScreen(
                    onOpenFile = { viewingFile = it },
                    contentPadding = innerPadding
                )
                NavDestination.CLOUD -> CloudDriveScreen(
                    onOpenFile = { viewingFile = it },
                    contentPadding = innerPadding
                )
                NavDestination.SEARCH -> SearchScreen(
                    onBack = { currentScreen = NavDestination.HOME },
                    onOpenFile = { viewingFile = it },
                    contentPadding = innerPadding
                )
                NavDestination.TOOLS -> ToolsScreen(
                    contentPadding = innerPadding
                )
                NavDestination.SETTINGS -> SettingsScreen(
                    onBack = { currentScreen = NavDestination.HOME },
                    contentPadding = innerPadding
                )
                NavDestination.MEDIA -> MediaGalleryScreen(
                    onFullscreenChanged = { isMediaFullscreen = it },
                    contentPadding = innerPadding
                )
                NavDestination.DOCUMENTS -> TeleScanSuiteScreen(
                    onBack = { currentScreen = NavDestination.HOME },
                    onOpenFile = { viewingFile = it },
                    contentPadding = innerPadding
                )
            }

            val currentViewing = viewingFile
            if (currentViewing != null) {
                val context = LocalContext.current
                val siblingFiles: List<com.teledrive.app.model.FileItem> = remember(currentViewing.path) {
                    val parent = java.io.File(currentViewing.path).parentFile
                    if (parent != null && parent.exists() && parent.isDirectory) {
                        parent.listFiles()?.filter { it.isFile }?.sortedBy { it.name.lowercase() }?.map { f ->
                            com.teledrive.app.model.FileItem(
                                id = f.absolutePath,
                                name = f.name,
                                path = f.absolutePath,
                                sizeBytes = f.length(),
                                lastModified = f.lastModified(),
                                isDirectory = false,
                                type = currentViewing.type
                            )
                        } ?: emptyList()
                    } else {
                        com.teledrive.app.storage.DeviceStorageManager.getBackedUpFiles(context)
                            .filter { it.type == currentViewing.type }
                    }
                }
                val currentIdx = siblingFiles.indexOfFirst { it.path == currentViewing.path || it.name == currentViewing.name }
                InAppMediaViewerDialog(
                    file = currentViewing,
                    onDismiss = { viewingFile = null },
                    onPrev = if (currentIdx > 0) { { viewingFile = siblingFiles[currentIdx - 1] } } else null,
                    onNext = if (currentIdx >= 0 && currentIdx < siblingFiles.lastIndex) { { viewingFile = siblingFiles[currentIdx + 1] } } else null
                )
            }

            // #17 App-Switch Privacy Blur Shield Overlay
            if (isPrivacyShieldActive && isAppSwitchPrivacyEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.97f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = "Privacy Shield",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(MaterialTheme.spacing.md))
                        Text(
                            text = "TeleDrive Privacy Shield",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(MaterialTheme.spacing.xs))
                        Text(
                            text = "Sensitive media & documents protected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun FloatingBottomBar(
    currentDestination: NavDestination,
    onNavigate: (NavDestination) -> Unit,
    hazeState: HazeState
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.md),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = MaterialTheme.shapes.extraLarge,
                    spotColor = Color.Black.copy(alpha = 0.25f)
                )
                .hazeEffect(
                    state = hazeState,
                    style = HazeMaterials.ultraThin()
                ),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
            tonalElevation = 8.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Home
                val isHome = currentDestination == NavDestination.HOME
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { onNavigate(NavDestination.HOME) }
                        .padding(horizontal = MaterialTheme.spacing.sm, vertical = MaterialTheme.spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = "Home",
                        tint = if (isHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.xxs))
                    Text(
                        text = "Home",
                        color = if (isHome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isHome) FontWeight.Bold else FontWeight.Normal
                    )
                }

                // 2. Files
                val isFiles = currentDestination == NavDestination.FILES
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { onNavigate(NavDestination.FILES) }
                        .padding(horizontal = MaterialTheme.spacing.sm, vertical = MaterialTheme.spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Folder,
                        contentDescription = "Files",
                        tint = if (isFiles) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.xxs))
                    Text(
                        text = "Phone",
                        color = if (isFiles) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isFiles) FontWeight.Bold else FontWeight.Normal
                    )
                }

                // 3. Scan (Direct Launch to CamScanner Suite)
                val isScan = currentDestination == NavDestination.DOCUMENTS
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { onNavigate(NavDestination.DOCUMENTS) }
                        .padding(horizontal = MaterialTheme.spacing.sm, vertical = MaterialTheme.spacing.xs)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(if (isScan) MaterialTheme.telefyColors.success else MaterialTheme.telefyColors.success.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DocumentScanner,
                            contentDescription = "Scan",
                            tint = if (isScan) MaterialTheme.telefyColors.onSuccess else MaterialTheme.telefyColors.success,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.xxs))
                    Text(
                        text = "Scan",
                        color = if (isScan) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isScan) FontWeight.Bold else FontWeight.Normal
                    )
                }

                // 4. Cloud
                val isCloud = currentDestination == NavDestination.CLOUD
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { onNavigate(NavDestination.CLOUD) }
                        .padding(horizontal = MaterialTheme.spacing.sm, vertical = MaterialTheme.spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cloud,
                        contentDescription = "Cloud",
                        tint = if (isCloud) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.xxs))
                    Text(
                        text = "Cloud",
                        color = if (isCloud) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isCloud) FontWeight.Bold else FontWeight.Normal
                    )
                }

                // 5. Media
                val isMedia = currentDestination == NavDestination.MEDIA
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clickable { onNavigate(NavDestination.MEDIA) }
                        .padding(horizontal = MaterialTheme.spacing.sm, vertical = MaterialTheme.spacing.xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Collections,
                        contentDescription = "Media",
                        tint = if (isMedia) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.xxs))
                    Text(
                        text = "Gallery",
                        color = if (isMedia) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isMedia) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
