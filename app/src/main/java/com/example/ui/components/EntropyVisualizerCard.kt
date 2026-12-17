package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.AdversaryCrackEstimate
import com.example.crypto.CharSpectrumClass
import com.example.crypto.CrackKdfMode
import com.example.crypto.EntropyAnalyzer
import com.example.crypto.NsaClassification
import com.example.crypto.PassphraseGenerator
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate850
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EntropyVisualizerCard(
    initiallyExpanded: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    var probeInput by remember { mutableStateOf("") }
    var revealSecret by remember { mutableStateOf(false) }
    var selectedKdfMode by remember { mutableStateOf(CrackKdfMode.ARGON2ID) }

    // Clear volatile probe buffer when composable leaves composition
    DisposableEffect(Unit) {
        onDispose {
            probeInput = ""
        }
    }

    val report = remember(probeInput) {
        EntropyAnalyzer.analyzeString(probeInput)
    }

    val animatedProgress by animateFloatAsState(
        targetValue = report.classification.progress,
        animationSpec = spring(stiffness = 380f),
        label = "nsa_entropy_progress"
    )

    Card(
        colors = CardDefaults.cardColors(containerColor = Slate950),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (probeInput.isEmpty()) Slate700 else report.classification.color.copy(alpha = 0.55f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("vault_entropy_visualizer_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Interactive Header Row (Always >= 48dp touch target)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .testTag("entropy_visualizer_toggle"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(
                                        Emerald500.copy(alpha = 0.25f),
                                        Cyan400.copy(alpha = 0.18f)
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Analytics,
                            contentDescription = null,
                            tint = Emerald400,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "NSA Entropy Visualizer",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Slate50,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = report.classification.color.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, report.classification.color.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = if (probeInput.isEmpty()) "LIVE" else report.classification.badge,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (probeInput.isEmpty()) Emerald400 else report.classification.color,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = if (probeInput.isEmpty()) {
                                "Real-time keyspace & brute-force crack-time lab (zero disk storage)"
                            } else {
                                "${report.effectiveEntropyBits.roundToInt()} effective bits • ${report.classification.label}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate400,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse entropy visualizer" else "Expand entropy visualizer",
                    tint = Slate200,
                    modifier = Modifier.size(22.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Input Field
                    OutlinedTextField(
                        value = probeInput,
                        onValueChange = { probeInput = it },
                        label = { Text("Test Password or Diceware Passphrase", color = Slate400) },
                        placeholder = {
                            Text(
                                "Type or use quick presets below...",
                                color = Slate400.copy(alpha = 0.7f)
                            )
                        },
                        visualTransformation = if (revealSecret) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                            autoCorrectEnabled = false
                        ),
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                Icons.Default.Key,
                                contentDescription = null,
                                tint = Emerald400
                            )
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { revealSecret = !revealSecret },
                                    modifier = Modifier.testTag("entropy_toggle_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (revealSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (revealSecret) "Mask secret" else "Reveal secret",
                                        tint = Slate200
                                    )
                                }
                                if (probeInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = { probeInput = "" },
                                        modifier = Modifier.testTag("entropy_clear_input")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteSweep,
                                            contentDescription = "Clear and zeroize test input",
                                            tint = Rose500
                                        )
                                    }
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Slate50,
                            unfocusedTextColor = Slate50,
                            focusedBorderColor = Emerald400,
                            unfocusedBorderColor = Slate700,
                            cursorColor = Emerald400,
                            focusedContainerColor = Slate900,
                            unfocusedContainerColor = Slate900
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("entropy_probe_input")
                    )

                    // Quick Test Presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetChip(
                            label = "Test Weak (P@ssw0rd123)",
                            accent = Rose500,
                            onClick = {
                                probeInput = "P@ssw0rd123"
                                revealSecret = true
                            },
                            testTag = "entropy_preset_weak"
                        )
                        PresetChip(
                            label = "EFF Diceware (6 words)",
                            accent = Cyan400,
                            onClick = {
                                probeInput = PassphraseGenerator.generateDiceware(6, context)
                                revealSecret = true
                            },
                            testTag = "entropy_preset_diceware"
                        )
                        PresetChip(
                            label = "CSPRNG 24-Char",
                            accent = Emerald400,
                            onClick = {
                                probeInput = PassphraseGenerator.generateComplexKey(24, includeSymbols = true)
                                revealSecret = true
                            },
                            testTag = "entropy_preset_csprng"
                        )
                    }

                    // Segmented NSA Entropy Meter Canvas
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Slate900)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = report.classification.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (report.classification == NsaClassification.EMPTY) Slate200 else report.classification.color
                            )
                            Text(
                                text = "${String.format("%.1f", report.effectiveEntropyBits)} bits",
                                fontFamily = JetBrainsMono,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Slate50,
                                modifier = Modifier.testTag("entropy_bits_readout")
                            )
                        }

                        // Custom 6-segment NSA threat meter
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                        ) {
                            val segments = 6
                            val gap = 4.dp.toPx()
                            val segWidth = (size.width - gap * (segments - 1)) / segments
                            val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                            val activeFloat = animatedProgress * segments

                            for (i in 0 until segments) {
                                val x = i * (segWidth + gap)
                                drawRoundRect(
                                    color = Slate800,
                                    topLeft = Offset(x, 0f),
                                    size = Size(segWidth, size.height),
                                    cornerRadius = corner
                                )
                                val fillFraction = (activeFloat - i).coerceIn(0f, 1f)
                                if (fillFraction > 0f) {
                                    val segColor = when {
                                        i <= 1 && report.effectiveEntropyBits < 45.0 -> Rose500
                                        i <= 2 && report.effectiveEntropyBits < 64.0 -> Amber400
                                        i <= 3 && report.effectiveEntropyBits < 80.0 -> Cyan400
                                        else -> report.classification.color
                                    }
                                    drawRoundRect(
                                        color = segColor,
                                        topLeft = Offset(x, 0f),
                                        size = Size(segWidth * fillFraction, size.height),
                                        cornerRadius = corner
                                    )
                                }
                            }
                        }

                        Text(
                            text = report.classification.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate400
                        )

                        if (probeInput.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MetricBadge("Search Space", report.keyspaceSciNotation)
                                MetricBadge("Grover PQ Bound", "${String.format("%.0f", report.quantumGroverBits)} bits")
                                MetricBadge("Shannon H", "${String.format("%.1f", report.shannonEntropyBits)} b")
                                MetricBadge("Pool", "${report.poolSize} syms (${report.charClassesUsed}/4)")
                                if (report.isDicewareDetected) {
                                    MetricBadge("Diceware", "${report.dicewareWordCount} words", highlight = Cyan400)
                                }
                                if (report.penaltyBits > 0.5) {
                                    MetricBadge("Pattern Penalty", "-${String.format("%.0f", report.penaltyBits)} b", highlight = Rose500)
                                }
                            }
                        }
                    }

                    // Real-Time Character Entropy Spectrum Strip
                    if (report.spectrumTokens.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "CHARACTER ENTROPY SPECTRUM",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = Slate400,
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = "${report.uniqueChars}/${report.length} unique",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = Slate400
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                report.spectrumTokens.take(64).forEach { (ch, cls) ->
                                    Box(
                                        modifier = Modifier
                                            .width(if (revealSecret) 20.dp else 10.dp)
                                            .height(20.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(cls.color.copy(alpha = 0.24f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (revealSecret) {
                                            Text(
                                                text = if (ch == ' ') "␣" else ch.toString(),
                                                fontFamily = JetBrainsMono,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = cls.color
                                            )
                                        }
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                CharSpectrumClass.entries.forEach { cls ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(cls.color)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = cls.label,
                                            fontSize = 10.sp,
                                            color = Slate400
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Pattern Warnings
                    if (report.warnings.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Rose500.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Rose500.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                report.warnings.forEach { warning ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = Amber400,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = warning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Slate200
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // KDF Threat Model Selector + Brute-Force Matrix
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Slate900)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = Cyan400,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "BRUTE-FORCE TIME TO CRACK (50% SPACE)",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate200
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CrackKdfMode.entries.forEach { mode ->
                                val selected = selectedKdfMode == mode
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) Emerald500.copy(alpha = 0.2f) else Slate850,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) Emerald400 else Slate700
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedKdfMode = mode }
                                        .testTag("entropy_kdf_${mode.name.lowercase()}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = mode.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) Emerald400 else Slate200,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = mode.subtitle,
                                            fontSize = 10.sp,
                                            color = Slate400,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        val estimates = if (selectedKdfMode == CrackKdfMode.ARGON2ID) {
                            report.argon2Estimates
                        } else {
                            report.fastHashEstimates
                        }

                        estimates.forEach { estimate ->
                            AdversaryEstimateRow(
                                estimate = estimate,
                                hasInput = probeInput.isNotEmpty()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetChip(
    label: String,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Slate850,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MetricBadge(
    title: String,
    value: String,
    highlight: androidx.compose.ui.graphics.Color = Slate50
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Slate850,
        border = BorderStroke(1.dp, Slate700)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
            Text(
                text = title.uppercase(),
                fontFamily = JetBrainsMono,
                fontSize = 9.sp,
                color = Slate400
            )
            Text(
                text = value,
                fontFamily = JetBrainsMono,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = highlight
            )
        }
    }
}

@Composable
private fun AdversaryEstimateRow(
    estimate: AdversaryCrackEstimate,
    hasInput: Boolean
) {
    val barColor = when {
        !hasInput -> Slate700
        estimate.log10Seconds < 3.5 -> Rose500
        estimate.log10Seconds < 7.5 -> Amber400
        estimate.log10Seconds < 11.0 -> Cyan400
        else -> Emerald400
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Slate850)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = estimate.tierName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Slate50
                )
                Text(
                    text = "${estimate.hardwareSpec} • ${estimate.rateLabel}",
                    fontSize = 10.sp,
                    color = Slate400
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (hasInput) estimate.timeToCrack else "—",
                fontFamily = JetBrainsMono,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = barColor
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Slate950)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (hasInput) estimate.defenseRatio else 0f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            )
        }
    }
}
