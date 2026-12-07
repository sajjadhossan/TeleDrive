package com.teledrive.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.teledrive.app.storage.VaultLockManager
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.TextSecondary

/**
 * VaultLockDialog — 4-Digit Security PIN setup and unlock dialog for CamScanner Vault
 */
@Composable
fun VaultLockDialog(
    isSettingUp: Boolean = false,
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var isConfirmStep by remember { mutableStateOf(false) }
    var isError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .clip(RoundedCornerShape(24.dp))
                .background(Color(0xFF0F172A))
                .padding(24.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Icon
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(BrandAccent.copy(alpha = 0.2f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSettingUp) Icons.Rounded.EnhancedEncryption else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = BrandAccent,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when {
                        isSettingUp && !isConfirmStep -> "নতুন ৪-সংখ্যার PIN সেট করুন"
                        isSettingUp && isConfirmStep -> "PIN পুনরায় প্রবেশ করান"
                        else -> "ডকুমেন্ট ভল্ট আনলক করুন"
                    },
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = if (isSettingUp) "আপনার স্ক্যান করা গোপনীয় ফাইল সুরক্ষিত রাখুন" else "প্রবেশ করতে আপনার ৪-সংখ্যার সিকিউরিটি পিন দিন",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Spacer(modifier = Modifier.height(20.dp))

                // PIN Dots
                val activePin = if (isSettingUp && isConfirmStep) confirmPin else enteredPin
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { idx ->
                        val isFilled = idx < activePin.length
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isError -> Color(0xFFEF4444)
                                        isFilled -> BrandAccent
                                        else -> Color(0xFF334155)
                                    }
                                )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Keypad Grid (1-9, Clear, 0, Backspace)
                val keys = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("C", "0", "⌫")
                )

                keys.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        row.forEach { key ->
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1E293B))
                                    .clickable {
                                        isError = false
                                        when (key) {
                                            "C" -> {
                                                if (isSettingUp && isConfirmStep) confirmPin = "" else enteredPin = ""
                                            }
                                            "⌫" -> {
                                                if (isSettingUp && isConfirmStep) {
                                                    if (confirmPin.isNotEmpty()) confirmPin = confirmPin.dropLast(1)
                                                } else {
                                                    if (enteredPin.isNotEmpty()) enteredPin = enteredPin.dropLast(1)
                                                }
                                            }
                                            else -> {
                                                if (isSettingUp && isConfirmStep) {
                                                    if (confirmPin.length < 4) confirmPin += key
                                                    if (confirmPin.length == 4) {
                                                        if (confirmPin == enteredPin) {
                                                            VaultLockManager.setVaultPin(context, enteredPin)
                                                            Toast.makeText(context, "PIN সফলভাবে সেট হয়েছে! 🔐", Toast.LENGTH_SHORT).show()
                                                            onUnlocked()
                                                        } else {
                                                            isError = true
                                                            Toast.makeText(context, "PIN মেলেনি! আবার চেষ্টা করুন", Toast.LENGTH_SHORT).show()
                                                            confirmPin = ""
                                                        }
                                                    }
                                                } else {
                                                    if (enteredPin.length < 4) enteredPin += key
                                                    if (enteredPin.length == 4) {
                                                        if (isSettingUp) {
                                                            isConfirmStep = true
                                                        } else {
                                                            if (VaultLockManager.verifyPin(context, enteredPin)) {
                                                                Toast.makeText(context, "ভল্ট আনলক হয়েছে! 🔓", Toast.LENGTH_SHORT).show()
                                                                onUnlocked()
                                                            } else {
                                                                isError = true
                                                                Toast.makeText(context, "ভুল PIN! পুনরায় দিন", Toast.LENGTH_SHORT).show()
                                                                enteredPin = ""
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = key,
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                Spacer(modifier = Modifier.height(10.dp))

                TextButton(onClick = onDismiss) {
                    Text("বাতিল করুন", color = TextSecondary, fontSize = 13.sp)
                }
            }
        }
    }
}
