package com.teledrive.app.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.CloudPhotosImporter

/**
 * CloudImportDialog v2 (v12.9 — Pro Google Photos & Apple iCloud Import Center)
 */
@Composable
fun CloudImportDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val progress by CloudPhotosImporter.progress.collectAsState()
    var icloudUrlInput by remember { mutableStateOf("") }
    var webBridgeUrl by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 100)
    ) { uris ->
        if (uris.isNotEmpty()) {
            CloudPhotosImporter.startImportUrisInBackground(
                context = context,
                uris = uris,
                targetFolder = "Google_Photos_Import"
            )
        }
    }

    val multiZipPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            CloudPhotosImporter.startMultiZipImportInBackground(
                context = context,
                zipUris = uris,
                sourcePrefix = "CloudImport"
            )
        }
    }

    if (webBridgeUrl != null) {
        val activeUrl = webBridgeUrl!!
        val targetFolder = if (activeUrl.contains("icloud", ignoreCase = true)) "iCloud_Web_Import" else "Google_Photos_Web"
        var webViewRef by remember { mutableStateOf<WebView?>(null) }
        var currentPageUrl by remember { mutableStateOf(activeUrl) }

        Dialog(
            onDismissRequest = { webBridgeUrl = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E121A))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF151C28))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Reload", tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                        Text("Desktop Cloud Browser", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                        Text(
                            text = currentPageUrl,
                            color = Color(0xFF38BDF8),
                            fontSize = 10.5.sp,
                            maxLines = 1
                        )
                    }
                    IconButton(onClick = { webBridgeUrl = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        @SuppressLint("SetJavaScriptEnabled")
                        val wv = WebView(ctx).apply {
                            val cookieMgr = CookieManager.getInstance()
                            cookieMgr.setAcceptCookie(true)
                            cookieMgr.setAcceptThirdPartyCookies(this, true)

                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.setSupportMultipleWindows(false)
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            // Strip "; wv)" & present as standard Desktop Chrome so Google/iCloud login & full library work
                            settings.userAgentString =
                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onBlobDownloaded(base64Data: String, fileName: String) {
                                        CloudPhotosImporter.importFromWebBase64(
                                            context = ctx,
                                            base64DataUrl = base64Data,
                                            suggestedName = fileName,
                                            targetFolder = targetFolder
                                        )
                                    }
                                },
                                "TeleDriveWebBridge"
                            )

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val reqUrl = request?.url?.toString() ?: return false
                                    val scheme = request.url?.scheme?.lowercase() ?: ""
                                    // Keep all http/https navigation inside this WebView; block intent:// / app-switch redirects
                                    return if (scheme == "http" || scheme == "https") {
                                        currentPageUrl = reqUrl
                                        false
                                    } else {
                                        true
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    if (!url.isNullOrBlank()) currentPageUrl = url
                                    CookieManager.getInstance().flush()
                                }
                            }

                            setDownloadListener { url, _, contentDisposition, mimeType, _ ->
                                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                                if (url.startsWith("blob:", ignoreCase = true)) {
                                    val safeJsName = fileName.replace("'", "_")
                                    evaluateJavascript(
                                        """
                                        (function(){
                                          fetch('$url').then(r => r.blob()).then(b => {
                                            var reader = new FileReader();
                                            reader.onloadend = function() {
                                              TeleDriveWebBridge.onBlobDownloaded(reader.result, '$safeJsName');
                                            };
                                            reader.readAsDataURL(b);
                                          });
                                        })();
                                        """.trimIndent(),
                                        null
                                    )
                                } else {
                                    val cookies = CookieManager.getInstance().getCookie(url)
                                    CloudPhotosImporter.importFromWebDownloadUrl(
                                        context = ctx,
                                        downloadUrl = url,
                                        suggestedName = fileName,
                                        targetFolder = targetFolder,
                                        cookieHeader = cookies
                                    )
                                }
                                Toast.makeText(ctx, "Captured '$fileName' for TeleDrive Cloud ☁️", Toast.LENGTH_SHORT).show()
                            }
                            loadUrl(activeUrl)
                        }
                        webViewRef = wv
                        wv
                    }
                )
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.88f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0E121A))
                .border(1.dp, Color(0xFF242B3A), RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Google Photos & iCloud Import",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "Background-safe • Duplicate-free • EXIF Dates",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.5.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.Gray)
                    }
                }

                // Live Background Progress Bar + Cancel Button
                if (progress.isActive || progress.message.isNotBlank()) {
                    Surface(
                        color = Color(0xFF161B26),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = progress.message,
                                    color = if (progress.isActive) Color(0xFF38BDF8) else Color(0xFF10B981),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                if (progress.isActive) {
                                    TextButton(
                                        onClick = { CloudPhotosImporter.cancelImport() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text("Cancel", color = Color(0xFFEF4444), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (progress.isActive && progress.total > 0) {
                                LinearProgressIndicator(
                                    progress = { progress.fraction },
                                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                    color = Color(0xFF38BDF8)
                                )
                            }
                        }
                    }
                }

                // 1. Google Photos Direct Picker
                Surface(
                    color = Color(0xFF151C28),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. Google Photos Direct Picker", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Select photos & videos directly from Google Photos via Android Cloud Picker (up to 100 per batch).",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.5.sp
                        )
                        Button(
                            enabled = !progress.isActive,
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pick from Google Photos", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 2. Apple iCloud Shared Album URL Importer (Photos + Videos)
                Surface(
                    color = Color(0xFF151C28),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("2. Apple iCloud Shared Album (Photos & Videos)", color = Color(0xFFA855F7), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Paste icloud.com/sharedalbum/#... link. Imports full-res photos (.jpg) & videos (.mp4) and resumes safely.",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.5.sp
                        )
                        OutlinedTextField(
                            value = icloudUrlInput,
                            onValueChange = { icloudUrlInput = it },
                            placeholder = { Text("https://www.icloud.com/sharedalbum/#...", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFFA855F7),
                                unfocusedBorderColor = Color(0xFF374151)
                            )
                        )
                        Button(
                            enabled = !progress.isActive && icloudUrlInput.contains("#"),
                            onClick = {
                                CloudPhotosImporter.startIcloudSharedAlbumImportInBackground(
                                    context = context,
                                    shareUrl = icloudUrlInput
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C3AED)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Fetch & Import iCloud Album", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 3. Multi-ZIP Google Takeout / Apple Privacy Export
                Surface(
                    color = Color(0xFF151C28),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("3. Multi-ZIP Takeout / iCloud Importer", color = Color(0xFF10B981), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Select 1 or multiple .ZIP parts at once — preserves album names & original .json capture dates!",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.5.sp
                        )
                        Button(
                            enabled = !progress.isActive,
                            onClick = { multiZipPickerLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Select 1+ Takeout / iCloud .ZIP(s)", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // 4. In-App Google Photos / iCloud WebView Bridge
                Surface(
                    color = Color(0xFF151C28),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("4. In-App Web Bridge", color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Sign in inside TeleDrive WebView — any downloaded photo, video, or archive is auto-captured to Cloud.",
                            color = Color(0xFF9CA3AF),
                            fontSize = 11.5.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { webBridgeUrl = "https://photos.google.com" },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Google Photos Web", fontSize = 11.sp, color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { webBridgeUrl = "https://www.icloud.com/photos" },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("iCloud Photos Web", fontSize = 11.sp, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}
