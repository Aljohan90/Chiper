package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.OfflineBreachChecker
import com.example.crypto.PasswordStrength
import com.example.security.SecuritySettings
import com.example.ui.KeygenUiState
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate950
import kotlinx.coroutines.delay

@Composable
fun PassphraseScreen(
    state: KeygenUiState,
    securitySettings: SecuritySettings = SecuritySettings(),
    isBenchmarkingArgon2: Boolean = false,
    onRunArgon2Benchmark: () -> Unit = {},
    onRegenerateDiceware: () -> Unit,
    onDicewareWordsChanged: (Int) -> Unit,
    onRegenerateComplexKey: () -> Unit,
    onComplexLengthChanged: (Int) -> Unit,
    onIncludeSymbolsToggled: (Boolean) -> Unit,
    onCopySecret: (String, String) -> Unit,
    onApplyToEncrypt: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var copiedKeyType by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(copiedKeyType) {
        if (copiedKeyType != null) {
            delay(2000)
            copiedKeyType = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Header
            Column {
                Text(
                    text = "Key & Passphrase Generator",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "EFF ${state.wordlistSize}-word Diceware & CSPRNG tokens resistant to GPU cracking.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 1. Diceware Section (Snowden-Recommended)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "EFF Diceware Passphrase",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Cyan400.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "${state.wordlistSize} words",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMono,
                                        color = Cyan400,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "~12.9 true bits of entropy per word (EFF Large Wordlist).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onRegenerateDiceware,
                            modifier = Modifier.testTag("regenerate_diceware_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Regenerate words",
                                tint = Cyan400
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Passphrase display box
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Slate950),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Cyan400.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = state.dicewarePassphrase,
                            fontFamily = JetBrainsMono,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 22.sp,
                            color = Cyan400,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .testTag("diceware_output_text")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Slider for word count
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Word Count: ${state.dicewareWords}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val strength = PasswordStrength.evaluate(state.dicewarePassphrase)
                        val diceBreach = remember(state.dicewarePassphrase) {
                            OfflineBreachChecker.checkString(state.dicewarePassphrase, context)
                        }
                        Text(
                            text = "${strength.entropyBits} bits • ${if (diceBreach.isCompromised) "Breach Hit!" else "Bloom Clear"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = if (diceBreach.isCompromised) Rose500 else strength.level.color,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Slider(
                        value = state.dicewareWords.toFloat(),
                        onValueChange = { onDicewareWordsChanged(it.toInt()) },
                        valueRange = 4f..8f,
                        steps = 3,
                        colors = SliderDefaults.colors(
                            thumbColor = Cyan400,
                            activeTrackColor = Cyan400
                        ),
                        modifier = Modifier.testTag("diceware_slider")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onCopySecret(state.dicewarePassphrase, "Diceware passphrase copied")
                                copiedKeyType = "diceware"
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (copiedKeyType == "diceware") Emerald400 else MaterialTheme.colorScheme.surface,
                                contentColor = if (copiedKeyType == "diceware") Color.Black else MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f).testTag("copy_diceware_button")
                        ) {
                            Icon(
                                imageVector = if (copiedKeyType == "diceware") Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedKeyType == "diceware") "Copied!" else "Copy")
                        }

                        Button(
                            onClick = { onApplyToEncrypt(state.dicewarePassphrase) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Cyan400.copy(alpha = 0.2f),
                                contentColor = Cyan400
                            ),
                            modifier = Modifier.weight(1.3f).testTag("use_diceware_encrypt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Use in Encrypt")
                        }
                    }
                }
            }

            // 2. Complex Key Generator
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Military Cryptographic Token",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Randomized symbols, digits, and mixed-case entropy pool.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = onRegenerateComplexKey,
                            modifier = Modifier.testTag("regenerate_complex_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Regenerate token",
                                tint = Emerald400
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Token display box
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Slate950),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = state.complexKey,
                            fontFamily = JetBrainsMono,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 20.sp,
                            color = Emerald400,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .testTag("complex_key_output_text")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Slider for key length
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Length: ${state.complexLength} chars",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val strength = PasswordStrength.evaluate(state.complexKey)
                        val complexBreach = remember(state.complexKey) {
                            OfflineBreachChecker.checkString(state.complexKey, context)
                        }
                        Text(
                            text = "${strength.entropyBits} bits • ${if (complexBreach.isCompromised) "Breach Hit!" else "Bloom Clear"}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = if (complexBreach.isCompromised) Rose500 else strength.level.color,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Slider(
                        value = state.complexLength.toFloat(),
                        onValueChange = { onComplexLengthChanged(it.toInt()) },
                        valueRange = 16f..36f,
                        steps = 19,
                        colors = SliderDefaults.colors(
                            thumbColor = Emerald400,
                            activeTrackColor = Emerald400
                        ),
                        modifier = Modifier.testTag("complex_length_slider")
                    )

                    // Symbols toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Include Special Symbols (!@#$%)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Switch(
                            checked = state.includeSymbols,
                            onCheckedChange = onIncludeSymbolsToggled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Emerald400,
                                checkedTrackColor = Emerald400.copy(alpha = 0.3f)
                            ),
                            modifier = Modifier.testTag("include_symbols_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                onCopySecret(state.complexKey, "Cryptographic token copied")
                                copiedKeyType = "complex"
                            },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (copiedKeyType == "complex") Emerald400 else MaterialTheme.colorScheme.surface,
                                contentColor = if (copiedKeyType == "complex") Color.Black else MaterialTheme.colorScheme.onSurface
                            ),
                            modifier = Modifier.weight(1f).testTag("copy_complex_button")
                        ) {
                            Icon(
                                imageVector = if (copiedKeyType == "complex") Icons.Default.Check else Icons.Default.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (copiedKeyType == "complex") "Copied!" else "Copy")
                        }

                        Button(
                            onClick = { onApplyToEncrypt(state.complexKey) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Emerald400.copy(alpha = 0.2f),
                                contentColor = Emerald400
                            ),
                            modifier = Modifier.weight(1.3f).testTag("use_complex_encrypt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Use in Encrypt")
                        }
                    }
                }
            }

            // 3. Adaptive Argon2id Hardware Calibration Quick Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Speed, contentDescription = null, tint = Emerald400, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Adaptive Argon2id Key Tuning", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Active Profile: ${securitySettings.argon2MemoryKb / 1024} MiB • ${securitySettings.argon2Iterations} iterations (${securitySettings.argon2ProfileName})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onRunArgon2Benchmark,
                        enabled = !isBenchmarkingArgon2,
                        modifier = Modifier.fillMaxWidth().testTag("keygen_run_argon2_benchmark_button")
                    ) {
                        if (isBenchmarkingArgon2) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Benchmarking CPU/RAM...")
                        } else {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = Emerald400, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Calibrate Argon2id (~0.5–1.0s Target)")
                        }
                    }
                }
            }

            // Cryptographic Advice Card
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = null,
                        tint = Emerald400,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Zero-Knowledge Architecture",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Never send your secret passphrase in the same channel as your encrypted ciphertext. Share the ciphertext via messaging/email, and verify the passphrase via an out-of-band channel or agreed shared secret.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 16.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
