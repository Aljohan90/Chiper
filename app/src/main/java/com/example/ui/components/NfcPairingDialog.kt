package com.example.ui.components

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.security.NfcHardwareKeyManager
import com.example.security.NfcTokenReadResult
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate950

@Composable
fun NfcHardwareKeyDialog(
    title: String,
    subtitle: String,
    pairingSaltB64: String,
    onTokenDetected: (NfcTokenReadResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var statusError by remember { mutableStateOf<String?>(null) }
    var isListening by remember { mutableStateOf(false) }

    DisposableEffect(activity, pairingSaltB64) {
        if (activity != null) {
            val started = NfcHardwareKeyManager.startReaderSession(
                activity = activity,
                pairingSaltB64 = pairingSaltB64,
                onTokenDetected = { result ->
                    onTokenDetected(result)
                },
                onError = { msg ->
                    statusError = msg
                }
            )
            isListening = started
        } else {
            statusError = "Active Android window unavailable for NFC reader mode."
        }
        onDispose {
            if (activity != null) {
                NfcHardwareKeyManager.stopReaderSession(activity)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Nfc, contentDescription = null, tint = Cyan400)
                Spacer(Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Slate950,
                    border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isListening && statusError == null) {
                            CircularProgressIndicator(modifier = Modifier.size(36.dp), color = Emerald400, strokeWidth = 3.dp)
                        } else {
                            Icon(Icons.Default.Nfc, contentDescription = null, tint = Cyan400, modifier = Modifier.size(40.dp))
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate200,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                statusError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = Rose500, textAlign = TextAlign.Center)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp).testTag("nfc_dialog_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
