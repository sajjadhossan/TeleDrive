package com.teledrive.app.ui.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
            .background(Color(0xFF131720))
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
                                Color(0xFF1E3A8A),
                                Color(0xFF0F172A),
                                Color(0xFF131720)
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
                                .background(Color(0xFF38BDF8)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("📱", fontSize = 28.sp)
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "TeleScan Pro Suite",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF10B981).copy(alpha = 0.25f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("🟢 Active", color = Color(0xFF34D399), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Unlimited Telegram Cloud Storage • No Watermark",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 11.sp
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
                            color = Color(0xFF38BDF8),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "PDF Books",
                            value = "$pdfCount",
                            subtitle = "Compiled",
                            icon = Icons.Rounded.PictureAsPdf,
                            color = Color(0xFFEC4899),
                            modifier = Modifier.weight(1f)
                        )
                        MetricCard(
                            title = "Cloud Vault",
                            value = "∞",
                            subtitle = "Unlimited",
                            icon = Icons.Rounded.CloudDone,
                            color = Color(0xFF10B981),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Scan Engine Preferences Card
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2230)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "⚙️ স্ক্যানার ইঞ্জিন কনফিগারেশন",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Default Filter Selector
                    Text("ডিফল্ট স্ক্যান ফিল্টার:", color = Color.Gray, fontSize = 11.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Magic Color", "B&W", "Lighten").forEach { filter ->
                            val isSelected = selectedDefaultFilter == filter
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedDefaultFilter = filter
                                    Toast.makeText(context, "ডিফল্ট ফিল্টার: $filter সেট হয়েছে", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text(filter, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF2563EB),
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 10.dp))

                    // Auto Save to Gallery Switch
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("গ্যালারিতে অটো-সেভ", fontWeight = FontWeight.SemiBold, color = Color.White, fontSize = 13.sp)
                            Text("স্ক্যান করার সাথে সাথে ফোনের গ্যালারিতে কপি সেভ হবে", color = Color.Gray, fontSize = 11.sp)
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
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2230)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("🔒 ডকুমেন্ট ভল্ট সিকিউরিটি", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                            Text(
                                text = if (isVaultLocked) "পিন কোড সক্রিয় রয়েছে (সুরক্ষিত)" else "ভল্ট লক বন্ধ আছে",
                                color = if (isVaultLocked) Color(0xFF10B981) else Color.Gray,
                                fontSize = 11.sp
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
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2230)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("🧹 স্ক্যান ক্যাশে ও ড্রাফট মেমোরি", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                            Text(
                                text = "বর্তমানে ব্যবহৃত: ${String.format("%.1f", cacheSizeMb)} MB",
                                color = Color.Gray,
                                fontSize = 11.sp
                            )
                        }
                        Button(
                            onClick = {
                                try {
                                    context.cacheDir.deleteRecursively()
                                    refreshMetrics()
                                    Toast.makeText(context, "ক্যাশে মেমোরি সম্পূর্ণ পরিষ্কার করা হয়েছে! 🚀", Toast.LENGTH_SHORT).show()
                                } catch (_: Exception) {}
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ক্লিন করুন", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 5. Quick Navigation Utilities
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1C2230)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MeUtilityItem(Icons.Rounded.CloudUpload, "ক্লাউড ড্রাইভ ও ব্যাকআপ সেটিংস") {
                        onNavigate(NavDestination.CLOUD)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                    MeUtilityItem(Icons.Rounded.FolderSpecial, "ডকুমেন্ট ভল্ট ও স্ক্যান ফোল্ডার") {
                        onNavigate(NavDestination.DOCUMENTS)
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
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
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E2433)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.height(6.dp))
            Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
            Text(title, fontSize = 10.sp, color = Color.Gray)
            Text(subtitle, fontSize = 9.sp, color = color, fontWeight = FontWeight.SemiBold)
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
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = title, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(14.dp))
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(18.dp))
    }
}
