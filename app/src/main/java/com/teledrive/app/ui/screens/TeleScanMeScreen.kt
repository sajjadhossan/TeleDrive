package com.teledrive.app.ui.screens

import android.util.Log
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teledrive.app.model.NavDestination
import com.teledrive.app.storage.CamScannerEngine
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.VaultLockManager
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors
import java.io.File

/**
 * TeleScanMeScreen — High-Utility CamScanner & Cloud Control Center
 */
@Composable
fun TeleScanMeScreen(
    onNavigate: (NavDestination) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Real Live Metrics
    var docCount by remember { mutableIntStateOf(0) }
    var pdfCount by remember { mutableIntStateOf(0) }
    var cacheSizeMb by remember { mutableFloatStateOf(0f) }
    var isVaultLocked by remember { mutableStateOf(VaultLockManager.isVaultLockEnabled(context)) }
    var selectedDefaultFilter by remember { mutableStateOf("Magic Color") }
    var isAutoSaveToGallery by remember { mutableStateOf(true) }

    fun refreshMetrics() {
        val root = CamScannerEngine.getScannerRootDir(context)
        val allFiles = root.walkTopDown().filter { it.isFile }.toList()
        pdfCount = allFiles.count { it.name.endsWith(".pdf", ignoreCase = true) }
        docCount = allFiles.size

        val cacheDir = context.cacheDir
        val cacheBytes = cacheDir.walkTopDown().filter { it.isFile }.map { it.length() }.sum()
        cacheSizeMb = cacheBytes / (1024f * 1024f)
    }

    LaunchedEffect(Unit) {
        refreshMetrics()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
        ) {
            // 1. VIP Header & Real-Time Sync Status
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.surfaceContainerHigh,
                                MaterialTheme.colorScheme.background
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 20.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.telefyColors.cloud),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("📱", fontSize = 28.sp)
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "TeleScan Pro Suite",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.extraSmall)
                                        .background(MaterialTheme.telefyColors.success.copy(alpha = 0.25f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("🟢 Active", color = MaterialTheme.telefyColors.success, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Unlimited Telegram Cloud Storage • No Watermark",
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // 3 Real Metric Cards (Docs, PDFs, Cloud)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricCard(
                            title = "Scanned",
                            value = "$docCount",
                            subtitle = "Items",
                            icon = Icons.Rounded.DocumentScanner,
                            color = MaterialTheme.telefyColors.cloud,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "PDF Books",
                            value = "$pdfCount",
                            subtitle = "Compiled",
                            icon = Icons.Rounded.PictureAsPdf,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "Cloud Vault",
                            value = "∞",
                            subtitle = "Unlimited",
                            icon = Icons.Rounded.CloudDone,
                            color = MaterialTheme.telefyColors.success,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Scan Engine Preferences Card
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.lg, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(MaterialTheme.spacing.lg)) {
                    Text(
                        text = "⚙️ স্ক্যানার ইঞ্জিন কনফিগারেশন",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.md))

                    // Default Filter Selector
                    Text("ডিফল্ট স্ক্যান ফিল্টার:", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
                    ) {
                        listOf("Magic Color", "B&W", "Lighten").forEach { filter ->
                            val isSelected = selectedDefaultFilter == filter
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedDefaultFilter = filter
                                    Toast.makeText(context, "ডিফল্ট ফিল্টার: $filter সেট হয়েছে", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text(filter, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                )
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.telefyColors.glassBorder, modifier = Modifier.padding(vertical = 10.dp))

                    // Auto Save to Gallery Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("গ্যালারিতে অটো-সেভ", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                            Text("স্ক্যান করার সাথে সাথে ফোনের গ্যালারিতে কপি সেভ হবে", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                        }
                        Switch(
                            checked = isAutoSaveToGallery,
                            onCheckedChange = { isAutoSaveToGallery = it }
                        )
                    }
                }
            }

            // 3. Vault & Privacy Security Card
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.lg, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(MaterialTheme.spacing.lg)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("🔒 ডকুমেন্ট ভল্ট সিকিউরিটি", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = if (isVaultLocked) "পিন কোড সক্রিয় রয়েছে (সুরক্ষিত)" else "ভল্ট লক বন্ধ আছে",
                                color = if (isVaultLocked) MaterialTheme.telefyColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Switch(
                            checked = isVaultLocked,
                            onCheckedChange = {
                                if (it) {
                                    VaultLockManager.setVaultPin(context, "1234")
                                    isVaultLocked = true
                                    Toast.makeText(context, "ভল্ট পিন (ডিফল্ট: 1234) সক্রিয় হয়েছে", Toast.LENGTH_SHORT).show()
                                } else {
                                    VaultLockManager.disableVaultPin(context)
                                    isVaultLocked = false
                                    Toast.makeText(context, "ভল্ট লক বন্ধ করা হয়েছে", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }

            // 4. Cache & Storage Cleaner Utility Card
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.lg, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(MaterialTheme.spacing.lg)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("🧹 স্ক্যান ক্যাশে ও ড্রাফট মেমোরি", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "বর্তমানে ব্যবহৃত: ${String.format("%.1f", cacheSizeMb)} MB",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Button(
                            onClick = {
                                try {
                                    context.cacheDir.deleteRecursively()
                                    refreshMetrics()
                                    Toast.makeText(context, "ক্যাশে মেমোরি সম্পূর্ণ পরিষ্কার করা হয়েছে! 🚀", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) { Log.w("TeleScanMeScreen", "Ignored exception: ${e.message}", e) }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.telefyColors.danger),
                            shape = MaterialTheme.shapes.extraSmall,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(MaterialTheme.spacing.xs))
                            Text("ক্লিন করুন", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 5. Quick Navigation Utilities
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MaterialTheme.spacing.lg, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MeUtilityItem(Icons.Rounded.CloudUpload, "ক্লাউড ড্রাইভ ও ব্যাকআপ সেটিংস") {
                        onNavigate(NavDestination.CLOUD)
                    }
                    HorizontalDivider(color = MaterialTheme.telefyColors.glassBorder)
                    MeUtilityItem(Icons.Rounded.FolderSpecial, "ডকুমেন্ট ভল্ট ও স্ক্যান ফোল্ডার") {
                        onNavigate(NavDestination.DOCUMENTS)
                    }
                    HorizontalDivider(color = MaterialTheme.telefyColors.glassBorder)
                    MeUtilityItem(Icons.Rounded.Share, "TeleScan বন্ধু ও সহকর্মীদের সাথে শেয়ার") {
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, "TeleScan Pro — আনলিমিটেড ক্লাউড এবং এআই ডকুমেন্ট স্ক্যানার!")
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share TeleScan"))
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = MaterialTheme.shapes.small,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(MaterialTheme.spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MeUtilityItem(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = MaterialTheme.spacing.lg, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.telefyColors.cloud, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
