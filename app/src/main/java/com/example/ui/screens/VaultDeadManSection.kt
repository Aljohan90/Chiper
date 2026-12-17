package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.DeadManConfig
import com.example.crypto.DeadManSwitchEngine
import com.example.ui.AdvancedToolkitDelegate
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay

@Composable
fun VaultDeadManSection(
    config: DeadManConfig,
    delegate: AdvancedToolkitDelegate,
    onCopySecret: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(config.isEnabled, config.lastCheckInMs) {
        while (config.isEnabled) {
            nowMs = System.currentTimeMillis()
            delay(30_000L)
        }
    }

    val status = remember(config, nowMs) { DeadManSwitchEngine.evaluateStatus(config, nowMs) }
    var secretInput by remember { mutableStateOf("") }
    var recipientInput by remember { mutableStateOf(config.recipientLabel) }
    var releasePass by remember { mutableStateOf("") }
    var daysInput by remember { mutableIntStateOf(config.inactivityDays.coerceIn(1, 90)) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Slate950),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                1.dp,
                when {
                    status.isTriggered -> Rose500
                    status.isConfigured -> Amber400.copy(alpha = 0.65f)
                    else -> Cyan400.copy(alpha = 0.35f)
                }
            )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = when {
                            status.isTriggered -> Icons.Default.Warning
                            status.isConfigured -> Icons.Default.CheckCircle
                            else -> Icons.Default.LockClock
                        },
                        contentDescription = null,
                        tint = if (status.isTriggered) Rose500 else if (status.isConfigured) Emerald400 else Cyan400
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = when {
                                status.isTriggered -> "DEAD MAN'S SWITCH TRIGGERED"
                                status.isConfigured -> "DEAD MAN'S SWITCH ARMED"
                                else -> "DEAD MAN'S SWITCH / TIMED KEY RELEASE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (status.isTriggered) Rose500 else if (status.isConfigured) Emerald400 else Cyan400
                        )
                        Text(
                            text = "Packages a recovery secret or Shamir share under Argon2id with a live inactivity check-in deadline.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate400,
                            fontSize = 11.sp
                        )
                    }
                }

                if (status.isConfigured) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (status.isTriggered) Rose500.copy(alpha = 0.14f) else Emerald400.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, if (status.isTriggered) Rose500.copy(alpha = 0.5f) else Emerald400.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Recipient: ${config.recipientLabel}", style = MaterialTheme.typography.labelMedium, color = Slate50, fontWeight = FontWeight.Bold)
                            Text("Window: ${config.inactivityDays} days • Deadline: ${status.deadlineUtc}", style = MaterialTheme.typography.bodySmall, color = Slate200)
                            Text(
                                text = DeadManSwitchEngine.formatRemainingDuration(status.remainingMillis),
                                fontFamily = JetBrainsMono,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (status.isTriggered) Rose500 else Emerald400
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { delegate.checkInDeadManSwitch() },
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                            modifier = Modifier.weight(1.3f).heightIn(min = 48.dp).testTag("deadman_checkin_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Check In (Reset)", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { delegate.disarmDeadManSwitch() },
                            border = BorderStroke(1.dp, Rose500.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(0.9f).heightIn(min = 48.dp).testTag("deadman_disarm_button")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Rose500, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Disarm", color = Rose500)
                        }
                    }

                    if (config.sealedPackage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF060A12),
                            border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Sealed Argon2id Recovery Package:", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                                Text(config.sealedPackage, fontFamily = JetBrainsMono, fontSize = 10.sp, color = Slate200, maxLines = 6)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onCopySecret(config.sealedPackage, "Sealed recovery package copied") },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Emerald400, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Copy", color = Emerald400)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val send = Intent(Intent.ACTION_SEND).apply {
                                                putExtra(Intent.EXTRA_TEXT, config.sealedPackage)
                                                type = "application/json"
                                            }
                                            context.startActivity(Intent.createChooser(send, "Share Dead Man's Recovery Bundle"))
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, tint = Cyan400, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Export", color = Cyan400)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (status.isConfigured) "RECONFIGURE / UPDATE SWITCH" else "ARM TIMED KEY RELEASE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Amber400,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = recipientInput,
                    onValueChange = { recipientInput = it },
                    label = { Text("Trusted Recipient Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("deadman_recipient_input")
                )
                OutlinedTextField(
                    value = secretInput,
                    onValueChange = { secretInput = it },
                    label = { Text("Recovery Key / Shamir Share / Instructions") },
                    modifier = Modifier.fillMaxWidth().testTag("deadman_secret_input")
                )
                OutlinedTextField(
                    value = releasePass,
                    onValueChange = { releasePass = it },
                    label = { Text("Recipient Release Passphrase (Argon2id)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("deadman_passphrase_input")
                )
                Text("Inactivity Deadline: $daysInput days", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = daysInput.toFloat(),
                    onValueChange = { daysInput = it.toInt() },
                    valueRange = 1f..90f,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        delegate.armDeadManSwitch(secretInput, releasePass, recipientInput, daysInput)
                        secretInput = ""
                        releasePass = ""
                    },
                    enabled = secretInput.isNotBlank() && releasePass.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = Amber400, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("arm_deadman_button")
                ) {
                    Text("Seal & Arm Dead Man's Switch", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
