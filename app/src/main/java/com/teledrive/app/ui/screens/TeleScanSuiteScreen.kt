package com.teledrive.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.NavDestination

enum class TeleScanTab {
    HOME,
    FILES,
    TOOLS,
    ME
}

/**
 * TeleScanSuiteScreen — 100% Fully Functional TeleScan Pro Suite
 * Dedicated hub containing:
 * - Home (Search, 8 Quick Actions, Recents doc list, Floating Camera)
 * - Files (Scanned documents, PDF vault, PIN protection, Expiry tracker)
 * - Tools (All 31 active tools: Scan, Import, Convert, Edit, Utilities)
 * - Me (Sajjadhossan Premium profile, Unlimited Cloud storage, VIP privileges, Education benefits)
 * - Top Navigation: Return to TeleDrive Cloud
 */
@Composable
fun TeleScanSuiteScreen(
    onBack: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    var activeTab by remember { mutableStateOf(TeleScanTab.HOME) }

    // Intercept Back button: if in sub-tab, go to TeleScan Home; if at Home, return to TeleDrive
    BackHandler {
        if (activeTab != TeleScanTab.HOME) {
            activeTab = TeleScanTab.HOME
        } else {
            onBack()
        }
    }

    val internalNavigate: (NavDestination) -> Unit = { dest ->
        when (dest) {
            NavDestination.HOME -> onBack() // Return to TeleDrive Home
            NavDestination.TOOLS -> activeTab = TeleScanTab.TOOLS
            NavDestination.DOCUMENTS -> activeTab = TeleScanTab.FILES
            NavDestination.SETTINGS -> activeTab = TeleScanTab.ME
            NavDestination.FILES -> activeTab = TeleScanTab.FILES
            NavDestination.CLOUD -> onBack()
            else -> onBack()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color(0xFF191B1F),
        topBar = {
            // Elegant TeleDrive Return Banner
            Surface(
                color = Color(0xFF121417),
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF26282E))
                            .clickable { onBack() }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Return to TeleDrive",
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "TeleDrive",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF10B981).copy(alpha = 0.18f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "TeleScan Pro",
                                color = Color(0xFF10B981),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            // Authentic TeleScan Bottom Bar (Home, Files, Tools, Me)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                color = Color(0xFF1F2228),
                tonalElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(58.dp)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // 1. Home Tab
                    val isHome = activeTab == TeleScanTab.HOME
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { activeTab = TeleScanTab.HOME }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "Home",
                            tint = if (isHome) Color(0xFF10B981) else Color(0xFF9CA3AF),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Home",
                            color = if (isHome) Color(0xFF10B981) else Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            fontWeight = if (isHome) FontWeight.Bold else FontWeight.Normal
                        )
                    }

                    // 2. Files Tab
                    val isFiles = activeTab == TeleScanTab.FILES
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { activeTab = TeleScanTab.FILES }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = "Files",
                            tint = if (isFiles) Color(0xFF10B981) else Color(0xFF9CA3AF),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Files",
                            color = if (isFiles) Color(0xFF10B981) else Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            fontWeight = if (isFiles) FontWeight.Bold else FontWeight.Normal
                        )
                    }

                    // 3. Tools Tab
                    val isTools = activeTab == TeleScanTab.TOOLS
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { activeTab = TeleScanTab.TOOLS }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = "Tools",
                            tint = if (isTools) Color(0xFF10B981) else Color(0xFF9CA3AF),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Tools",
                            color = if (isTools) Color(0xFF10B981) else Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            fontWeight = if (isTools) FontWeight.Bold else FontWeight.Normal
                        )
                    }

                    // 4. Me Tab
                    val isMe = activeTab == TeleScanTab.ME
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clickable { activeTab = TeleScanTab.ME }
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "Me",
                                tint = if (isMe) Color(0xFF10B981) else Color(0xFF9CA3AF),
                                modifier = Modifier.size(24.dp)
                            )
                            // Red EDU Badge
                            Box(
                                modifier = Modifier
                                    .offset(x = 6.dp, y = (-4).dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color(0xFFEF4444))
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                            ) {
                                Text("EDU", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Me",
                            color = if (isMe) Color(0xFF10B981) else Color(0xFF9CA3AF),
                            fontSize = 11.sp,
                            fontWeight = if (isMe) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (activeTab) {
                TeleScanTab.HOME -> {
                    TeleScanHomeScreen(
                        onNavigate = internalNavigate,
                        onOpenFile = onOpenFile
                    )
                }
                TeleScanTab.FILES -> {
                    DocumentVaultScreen(
                        onOpenFile = onOpenFile,
                        onBack = { activeTab = TeleScanTab.HOME }
                    )
                }
                TeleScanTab.TOOLS -> {
                    TeleScanToolsScreen(
                        onNavigate = internalNavigate
                    )
                }
                TeleScanTab.ME -> {
                    TeleScanMeScreen(
                        onNavigate = internalNavigate
                    )
                }
            }
        }
    }
}
