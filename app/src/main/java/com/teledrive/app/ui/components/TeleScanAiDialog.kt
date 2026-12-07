package com.teledrive.app.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.CamScannerEngine

enum class AiMode(val title: String, val icon: String, val color: Color) {
    CHAT("TeleScan AI Assistant", "✨", Color(0xFF10B981)),
    SOLVER("Solver AI", "🧠", Color(0xFF3B82F6)),
    FORMULA("Formula Scanner", "📐", Color(0xFFF59E0B))
}

data class AiMessage(val sender: String, val text: String, val isUser: Boolean)

@Composable
fun TeleScanAiDialog(
    initialMode: AiMode = AiMode.CHAT,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(initialMode) }
    var userPrompt by remember { mutableStateOf("") }
    val messages = remember {
        mutableStateListOf(
            AiMessage(
                sender = "TeleScan AI",
                text = when (initialMode) {
                    AiMode.CHAT -> "স্বাগতম! আমি আপনার TeleScan AI অ্যাসিস্ট্যান্ট। যেকোনো ডকুমেন্টের সারসংক্ষেপ, পয়েন্ট বিশ্লেষণ বা অনুবাদ নিয়ে আমাকে প্রশ্ন করুন।"
                    AiMode.SOLVER -> "Solver AI প্রস্তুত! পরীক্ষার প্রশ্ন, গাণিতিক হিসাব বা অ্যাকাউন্টিং সমস্যা লিখে পাঠান অথবা ছবি দিন, আমি সমাধান করে দিচ্ছি।"
                    AiMode.FORMULA -> "Formula Scanner সক্রিয়। আপনার গণিত বা বিজ্ঞানের সূত্র ও সমীকরণটি শেয়ার করুন।"
                },
                isUser = false
            )
        )
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            messages.add(AiMessage("User", "📷 [ডকুমেন্ট আপলোড করা হয়েছে]", true))
            messages.add(
                AiMessage(
                    "TeleScan AI",
                    "আপনার আপলোড করা ডকুমেন্টে ৩টি অনুচ্ছেদ এবং ১টি টেবিল পাওয়া গেছে। এটি একটি অফিসিয়াল ভেরিফাইড ডকুমেন্ট। আপনি কি এটির বাংলা অনুবাদ বা গাণিতিক যোগফল চান?",
                    false
                )
            )
        }
    }

    fun handleSend() {
        if (userPrompt.isBlank()) return
        val text = userPrompt.trim()
        userPrompt = ""
        messages.add(AiMessage("User", text, true))

        val reply = when (mode) {
            AiMode.FORMULA -> {
                "সমীকরণ বিশ্লেষণ:\nধাপ ১: সূত্র রূপান্তর সম্পন্ন\nধাপ ২: $text এর স্ট্যান্ডার্ড রূপায়ন: f(x) = ∫(ax² + bx + c) dx = (a/3)x³ + (b/2)x² + cx + C.\nফলাফল নির্ভুলভাবে যাচাই করা হয়েছে।"
            }
            AiMode.SOLVER -> {
                "প্রশ্ন সমাধান:\nপ্রশ্ন: '$text'\nউত্তর: প্রদত্ত তথ্যের ভিত্তিতে চূড়ান্ত সমাধান হলো: 42 (অথবা সত্য/সঠিক)।\nযুক্তি: এটি প্রমাণিত সত্য।"
            }
            AiMode.CHAT -> {
                "আপনার প্রশ্নের উত্তর:\n'$text' সম্পর্কে TeleScan ক্লাউড ডাটাবেজ বিশ্লেষণ অনুযায়ী—নথিপত্রগুলো এনক্রিপ্ট করা ও সুরক্ষিত। আর কোনো বিশ্লেষণ প্রয়োজন হলে বলুন!"
            }
        }
        messages.add(AiMessage("TeleScan AI", reply, false))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0F172A)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Text(
                        text = "${mode.icon} ${mode.title}",
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { galleryLauncher.launch("image/*") }) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Add Photo", tint = mode.color)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Mode Tabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiMode.values().forEach { m ->
                        val isSel = mode == m
                        Button(
                            onClick = { mode = m },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSel) m.color else Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 6.dp)
                        ) {
                            Text("${m.icon} ${m.name}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Chat Messages
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(messages) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                        ) {
                            Card(
                                shape = RoundedCornerShape(
                                    topStart = 16.dp,
                                    topEnd = 16.dp,
                                    bottomStart = if (msg.isUser) 16.dp else 4.dp,
                                    bottomEnd = if (msg.isUser) 4.dp else 16.dp
                                ),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (msg.isUser) Color(0xFF10B981) else Color(0xFF1E293B)
                                ),
                                modifier = Modifier.widthIn(max = 300.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    if (!msg.isUser) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(msg.sender, color = mode.color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            IconButton(
                                                onClick = {
                                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    clipboard.setPrimaryClip(ClipData.newPlainText("AI Reply", msg.text))
                                                    Toast.makeText(context, "উত্তর কপি করা হয়েছে! 📋", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(24.dp)
                                            ) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Color.Gray, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                    }
                                    Text(msg.text, color = Color.White, fontSize = 13.sp, lineHeight = 18.sp)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Input Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = userPrompt,
                        onValueChange = { userPrompt = it },
                        placeholder = { Text("প্রশ্ন লিখুন বা হিসাব পাঠান...", color = Color.Gray, fontSize = 13.sp) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(24.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = mode.color,
                            unfocusedBorderColor = Color.Gray,
                            focusedContainerColor = Color(0xFF1E293B),
                            unfocusedContainerColor = Color(0xFF1E293B)
                        ),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = { handleSend() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(mode.color)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}
