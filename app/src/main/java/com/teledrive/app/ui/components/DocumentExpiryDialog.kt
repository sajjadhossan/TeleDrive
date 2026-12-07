package com.teledrive.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.teledrive.app.storage.DocumentExpiryManager
import com.teledrive.app.ui.theme.BrandAccent
import com.teledrive.app.ui.theme.SuccessGreen
import java.io.File
import java.util.Calendar

@Composable
fun DocumentExpiryDialog(
    docFile: File,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val context = LocalContext.current
    var docType by remember { mutableStateOf("Passport") }
    var selectedYears by remember { mutableStateOf(5) } // default 5 years for passport/license

    val expiryCalendar = remember(selectedYears) {
        Calendar.getInstance().apply {
            add(Calendar.YEAR, selectedYears)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0F172A),
            modifier = Modifier.fillMaxWidth().padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("⏳ Document Expiry Tracker", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(docFile.name, fontSize = 12.sp, color = BrandAccent, maxLines = 1)

                Spacer(modifier = Modifier.height(14.dp))

                Text("Select Document Category:", fontSize = 12.sp, color = Color.Gray)
                Spacer(modifier = Modifier.height(6.dp))

                // Document Types
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Passport", "License", "Visa", "NID", "Trade").forEach { type ->
                        val isSelected = docType == type
                        Button(
                            onClick = { docType = type },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) BrandAccent else Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(2.dp)
                        ) {
                            Text(type, fontSize = 10.sp, color = Color.White)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text("Validity Duration:", fontSize = 12.sp, color = Color.Gray)
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1 to "1 Year", 2 to "2 Years", 5 to "5 Years", 10 to "10 Years").forEach { (yr, label) ->
                        val isSelected = selectedYears == yr
                        Button(
                            onClick = { selectedYears = yr },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) SuccessGreen else Color(0xFF1E293B)
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            Text(label, fontSize = 11.sp, color = if (isSelected) Color.Black else Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF131D31)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Event, contentDescription = null, tint = BrandAccent)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Calculated Expiry Date:", color = Color.Gray, fontSize = 11.sp)
                            Text(
                                DocumentExpiryManager.formatExpiryDate(expiryCalendar.timeInMillis),
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 15.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = {
                        DocumentExpiryManager.setDocumentExpiry(
                            context,
                            docFile.absolutePath,
                            expiryCalendar.timeInMillis,
                            docType
                        )
                        Toast.makeText(context, "Expiry Tracker & Notification Alert Set! ⏳✓", Toast.LENGTH_SHORT).show()
                        onSaved()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save Expiry Reminder Alert", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
