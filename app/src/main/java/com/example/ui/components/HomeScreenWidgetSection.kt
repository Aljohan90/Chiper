package com.example.ui.components

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.QuickCipherActivity
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Rose500
import com.example.widget.QuickCryptoWidgetProvider

@Composable
fun HomeScreenWidgetSection(
    onShowStatus: (String) -> Unit = {}
) {
    val context = LocalContext.current

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Widgets,
                contentDescription = null,
                tint = Cyan400,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Home Screen Quick Crypto Widget",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Cyan400
            )
        }

        Text(
            text = "Keep military-grade encryption and decryption at your fingertips directly from your phone\'s home screen or desktop.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp
        )

        // Interactive Live Visual Preview of Widget
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            border = BorderStroke(1.5.dp, Color(0xFF334155)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_screen_widget_preview")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Header matching photo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF131B2E),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Security,
                                    contentDescription = null,
                                    tint = Cyan400,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "CipherVault Quick Cipher",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF8FAFC),
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Desktop Home Widget Companion",
                                color = Color(0xFF64748B),
                                fontSize = 9.sp
                            )
                        }
                    }

                    Icon(
                        Icons.Default.Close,
                        contentDescription = null,
                        tint = Color(0xFF64748B),
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Tabs matching photo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Encrypt", color = Cyan400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Emerald400))
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Decrypt", color = Emerald400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(3.dp))
                        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Emerald400))
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Clip Shield", color = Color(0xFF94A3B8), fontSize = 11.sp)
                        Spacer(Modifier.height(3.dp))
                        Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF1E293B)))
                    }
                }

                // Dual Quick Encrypt & Quick Decrypt Sections
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Quick Encrypt Card (From Photo)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0B1424),
                        border = BorderStroke(1.dp, Color(0xFF1D2A42)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF0D1828), border = BorderStroke(1.dp, Color(0xFF2A3C58))) {
                                    Text("AES-256", color = Cyan400, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                }
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF064E3B)) {
                                    Text("Snowden", color = Emerald400, fontSize = 8.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                }
                            }
                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF07101E), border = BorderStroke(1.dp, Color(0xFF1D2A42)), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(5.dp)) {
                                    Text("Plaintext to Encrypt", color = Color(0xFF64748B), fontSize = 9.sp)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("0 chars", color = Color(0xFF475569), fontSize = 8.sp)
                                        Text("Paste Clip", color = Cyan400, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF1A253A), modifier = Modifier.fillMaxWidth().height(26.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = Emerald400, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Encrypt Payload", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Quick Decrypt Card (Added per user request)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0B1424),
                        border = BorderStroke(1.dp, Color(0xFF1D2A42)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF064E3B)) {
                                    Text("Auto-Detect", color = Emerald400, fontSize = 8.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                }
                                Surface(shape = RoundedCornerShape(4.dp), color = Color(0xFF0D1828)) {
                                    Text("PGP Armor", color = Cyan400, fontSize = 8.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                }
                            }
                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF07101E), border = BorderStroke(1.dp, Color(0xFF1D2A42)), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(5.dp)) {
                                    Text("Ciphertext (CV2:...)", color = Color(0xFF64748B), fontSize = 9.sp)
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Ready", color = Color(0xFF475569), fontSize = 8.sp)
                                        Text("Paste Clip", color = Emerald400, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF1A253A), modifier = Modifier.fillMaxWidth().height(26.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    Icon(Icons.Default.LockOpen, contentDescription = null, tint = Cyan400, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Decrypt Payload", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Bottom Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF1E293B), modifier = Modifier.weight(1f).height(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🔐 Clip Enc", color = Color(0xFFCBD5E1), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF1E293B), modifier = Modifier.weight(1f).height(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🔓 Clip Dec", color = Color(0xFFCBD5E1), fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF1E293B), modifier = Modifier.weight(1f).height(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("⚡ Dialog", color = Cyan400, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFF1E293B), modifier = Modifier.weight(1f).height(28.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("🗑️ Wipe", color = Rose500, fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Action Buttons: Pin to Home Screen & Test Dialog
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    pinWidgetToHomeScreen(context, onShowStatus)
                },
                modifier = Modifier
                    .weight(1.2f)
                    .height(48.dp)
                    .testTag("pin_widget_to_home_button"),
                colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pin Widget", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            OutlinedButton(
                onClick = {
                    val intent = Intent(context, QuickCipherActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("open_quick_cipher_preview_button")
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Test Dialog", fontSize = 12.sp)
            }
        }

        Text(
            text = "Manual installation: Long press any empty space on your home screen -> select 'Widgets' -> choose 'CipherVault' -> place 'Quick Crypto'.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp
        )
    }
}

private fun pinWidgetToHomeScreen(context: Context, onShowStatus: (String) -> Unit) {
    val appWidgetManager = AppWidgetManager.getInstance(context)
    val provider = ComponentName(context, QuickCryptoWidgetProvider::class.java)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        if (appWidgetManager.isRequestPinAppWidgetSupported) {
            try {
                appWidgetManager.requestPinAppWidget(provider, null, null)
                val msg = "Pinning Quick Crypto widget to home screen requested."
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                onShowStatus(msg)
            } catch (e: Exception) {
                val err = "Could not pin widget: ${e.message}"
                Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                onShowStatus(err)
            }
        } else {
            val msg = "Launcher doesn\'t support automatic pinning. Please drag it from the Widgets menu."
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            onShowStatus(msg)
        }
    } else {
        val msg = "Please add the widget from your home screen\'s Widgets menu."
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        onShowStatus(msg)
    }
}
