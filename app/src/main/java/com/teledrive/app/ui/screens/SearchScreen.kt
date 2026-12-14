package com.teledrive.app.ui.screens

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.teledrive.app.model.FileItem
import com.teledrive.app.model.FileType
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.ui.components.FileListItem
import com.teledrive.app.ui.components.bounceClick
import com.teledrive.app.ui.theme.spacing
import com.teledrive.app.ui.theme.telefyColors

enum class SearchFilter(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    DOCS("Docs"),
    LARGE_100MB(">100 MB"),
    LAST_7_DAYS("Last 7 Days"),
    APKS("APKs"),
    ZIPS("ZIPs")
}

@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenFile: (FileItem) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(SearchFilter.ALL) }

    var allFiles by remember { mutableStateOf<List<FileItem>>(emptyList()) }

    LaunchedEffect(Unit) {
        val largeFiles = DeviceStorageManager.getLargeFiles(context, 1024 * 1024)
        val directoryFiles = DeviceStorageManager.listDirectory()
        allFiles = (largeFiles + directoryFiles).distinctBy { it.path }
    }

    val isVaultUnlocked by com.teledrive.app.security.CloudCryptoManager.isSecretVaultUnlocked.collectAsState()
    val hiddenKeys by com.teledrive.app.security.CloudCryptoManager.hiddenFileKeys.collectAsState()

    val filteredResults = remember(searchQuery, selectedFilter, allFiles, isVaultUnlocked, hiddenKeys) {
        if (searchQuery.isBlank() && selectedFilter == SearchFilter.ALL) {
            emptyList()
        } else {
            allFiles.filter { file ->
                val visibleInVault = isVaultUnlocked || !com.teledrive.app.security.CloudCryptoManager.isFileHidden(file)
                val matchesQuery = searchQuery.isBlank() ||
                    file.name.contains(searchQuery, ignoreCase = true) ||
                    (searchQuery.startsWith("#") && com.teledrive.app.storage.DeviceProfileManager.inferSmartTag(file.name).equals(searchQuery.removePrefix("#"), ignoreCase = true))
                val matchesFilter = when (selectedFilter) {
                    SearchFilter.ALL -> true
                    SearchFilter.IMAGES -> file.type == FileType.IMAGE
                    SearchFilter.VIDEOS -> file.type == FileType.VIDEO
                    SearchFilter.AUDIO -> file.type == FileType.AUDIO
                    SearchFilter.DOCS -> file.type == FileType.DOCUMENT
                    SearchFilter.LARGE_100MB -> file.sizeBytes >= 100L * 1024L * 1024L
                    SearchFilter.LAST_7_DAYS -> file.lastModified >= (System.currentTimeMillis() - 7L * 24L * 60L * 60L * 1000L)
                    SearchFilter.APKS -> file.type == FileType.APK
                    SearchFilter.ZIPS -> file.type == FileType.ARCHIVE
                }
                visibleInVault && matchesQuery && matchesFilter
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + 80.dp
            )
    ) {
        // Top Search Header with Back Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(42.dp)
                    .bounceClick()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.width(MaterialTheme.spacing.sm))

            // Search Bar Input
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                "Search files, photos, people",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            cursorColor = MaterialTheme.colorScheme.primary
                        ),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )

                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Clear",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        val voiceLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                            contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
                        ) { res ->
                            val spoken = res.data
                                ?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)
                                ?.firstOrNull()
                            if (!spoken.isNullOrBlank()) searchQuery = spoken
                        }
                        IconButton(
                            onClick = {
                                try {
                                    val intent = android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                        putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak file name...")
                                    }
                                    voiceLauncher.launch(intent)
                                } catch (e: Exception) { Log.w("SearchScreen", "Ignored exception: ${e.message}", e) }
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Voice Search",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Category Filter Chips
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
        ) {
            items(SearchFilter.values()) { filter ->
                val isSelected = selectedFilter == filter
                Surface(
                    modifier = Modifier
                        .bounceClick()
                        .clickable { selectedFilter = filter },
                    shape = MaterialTheme.shapes.large,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = filter.label,
                        modifier = Modifier.padding(horizontal = MaterialTheme.spacing.lg, vertical = MaterialTheme.spacing.sm),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // #4 Smart Auto-Tag Quick Chips
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = MaterialTheme.spacing.lg, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.xs)
        ) {
            items(listOf("#ID_Card", "#Receipt", "#Screenshot", "#Document")) { tag ->
                val active = searchQuery.equals(tag, ignoreCase = true)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = if (active) MaterialTheme.telefyColors.cloud else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.clickable { searchQuery = if (active) "" else tag }
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (active) MaterialTheme.telefyColors.onCloud else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = MaterialTheme.spacing.xs)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(MaterialTheme.spacing.md))

        // Content: Results or Empty Illustration
        if (searchQuery.isBlank() && filteredResults.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(MaterialTheme.spacing.xxl),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(100.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                            modifier = Modifier.size(54.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "Search your files",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(MaterialTheme.spacing.sm))

                    Text(
                        text = "Find photos, videos, music, documents, and cloud backups across your device and Telegram Cloud",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        } else if (filteredResults.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(MaterialTheme.spacing.xxl),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No matching files found for '$searchQuery'",
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = MaterialTheme.spacing.lg),
                verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.sm)
            ) {
                items(filteredResults) { file ->
                    FileListItem(file = file, onClick = { onOpenFile(file) })
                }
            }
        }
    }
}
