package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

object QuickSendHelper {
    fun copyText(context: Context, text: String, label: String = "Ciphertext") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied to clipboard!", Toast.LENGTH_SHORT).show()
    }

    fun sendSms(context: Context, payload: String) {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:")
            putExtra(Intent.EXTRA_TEXT, payload)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, payload)
            }
            context.startActivity(Intent.createChooser(fallback, "Send via SMS"))
        }
    }

    fun sendEmail(context: Context, payload: String) {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            putExtra(Intent.EXTRA_SUBJECT, "Secure Encrypted Cipher")
            putExtra(Intent.EXTRA_TEXT, payload)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, payload)
            }
            context.startActivity(Intent.createChooser(fallback, "Send via Email"))
        }
    }

    fun sendViaApp(context: Context, payload: String, packageName: String, appName: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, payload)
            if (packageName.isNotEmpty()) setPackage(packageName)
        }
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, payload)
            }
            try {
                context.startActivity(Intent.createChooser(fallback, "Send via $appName"))
            } catch (e: Exception) {
                Toast.makeText(context, "$appName not available", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickSendActionsGrid(
    payload: String,
    onStatus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "Quick send:",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickSendAppIcon(
                label = "Copy",
                icon = Icons.Default.ContentCopy,
                testTag = "quick_send_copy",
                onClick = {
                    QuickSendHelper.copyText(context, payload)
                    onStatus("Ciphertext copied")
                }
            )
            QuickSendAppIcon(
                label = "SMS",
                icon = Icons.Default.Message,
                testTag = "quick_send_sms",
                onClick = {
                    QuickSendHelper.sendSms(context, payload)
                    onStatus("Opening SMS...")
                }
            )
            QuickSendAppIcon(
                label = "WhatsApp",
                icon = Icons.Default.Chat,
                testTag = "quick_send_whatsapp",
                onClick = {
                    QuickSendHelper.sendViaApp(context, payload, "com.whatsapp", "WhatsApp")
                    onStatus("Opening WhatsApp...")
                }
            )
            QuickSendAppIcon(
                label = "Telegram",
                icon = Icons.Default.Send,
                testTag = "quick_send_telegram",
                onClick = {
                    QuickSendHelper.sendViaApp(context, payload, "org.telegram.messenger", "Telegram")
                    onStatus("Opening Telegram...")
                }
            )
            QuickSendAppIcon(
                label = "Signal",
                icon = Icons.Default.Security,
                testTag = "quick_send_signal",
                onClick = {
                    QuickSendHelper.sendViaApp(context, payload, "org.thoughtcrime.securesms", "Signal")
                    onStatus("Opening Signal...")
                }
            )
            QuickSendAppIcon(
                label = "Messenger",
                icon = Icons.Default.Forum,
                testTag = "quick_send_messenger",
                onClick = {
                    QuickSendHelper.sendViaApp(context, payload, "com.facebook.orca", "Messenger")
                    onStatus("Opening Messenger...")
                }
            )
            QuickSendAppIcon(
                label = "Email",
                icon = Icons.Default.Email,
                testTag = "quick_send_email",
                onClick = {
                    QuickSendHelper.sendEmail(context, payload)
                    onStatus("Opening Email...")
                }
            )
            QuickSendAppIcon(
                label = "Snapchat",
                icon = Icons.Default.CameraAlt,
                testTag = "quick_send_snapchat",
                onClick = {
                    QuickSendHelper.sendViaApp(context, payload, "com.snapchat.android", "Snapchat")
                    onStatus("Opening Snapchat...")
                }
            )
        }
    }
}

@Composable
private fun QuickSendAppIcon(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    FilledTonalIconButton(
        onClick = onClick,
        shape = CircleShape,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.primary
        ),
        modifier = Modifier
            .size(44.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}
