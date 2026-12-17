package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate850
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950

/**
 * Working utilitarian Calculator Cover screen used when Camouflage Cover Mode is enabled.
 * Entering [secretPin] followed by '=' unlocks CipherVault discreetly.
 */
@Composable
fun CalculatorCoverScreen(
    secretPin: String,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var display by remember { mutableStateOf("0") }
    var operand1 by remember { mutableStateOf<Double?>(null) }
    var pendingOp by remember { mutableStateOf<String?>(null) }
    var clearOnNextDigit by remember { mutableStateOf(false) }
    var rawEnteredDigits by remember { mutableStateOf("") }

    fun appendDigit(d: String) {
        rawEnteredDigits = (rawEnteredDigits + d).takeLast(12)
        if (clearOnNextDigit || display == "0" || display == "Error") {
            display = if (d == ".") "0." else d
            clearOnNextDigit = false
        } else {
            if (d == "." && display.contains(".")) return
            display = (display + d).take(14)
        }
    }

    fun applyOp(op: String) {
        val current = display.toDoubleOrNull() ?: 0.0
        val prev = operand1
        val existingOp = pendingOp
        val nextVal = if (prev != null && existingOp != null && !clearOnNextDigit) {
            evalMath(prev, current, existingOp)
        } else current
        operand1 = nextVal
        pendingOp = op
        display = formatCalcNumber(nextVal)
        clearOnNextDigit = true
        rawEnteredDigits = ""
    }

    fun pressEquals() {
        val cleanSecret = secretPin.filter { it.isDigit() }
        if (cleanSecret.isNotEmpty() &&
            (rawEnteredDigits == cleanSecret || display == cleanSecret) &&
            pendingOp == null
        ) {
            rawEnteredDigits = ""
            display = "0"
            onUnlock()
            return
        }
        val prev = operand1
        val op = pendingOp
        val rhs = display.toDoubleOrNull()
        if (prev != null && op != null && rhs != null) {
            val res = evalMath(prev, rhs, op)
            display = formatCalcNumber(res)
            operand1 = null
            pendingOp = null
            clearOnNextDigit = true
        }
        rawEnteredDigits = ""
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Slate950)
            .padding(18.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .fillMaxSize(),
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(
                text = "Standard Calculator",
                style = MaterialTheme.typography.labelMedium,
                color = Slate400,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Slate900,
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = operand1?.let { "${formatCalcNumber(it)} ${pendingOp.orEmpty()}" } ?: "",
                        fontFamily = JetBrainsMono,
                        fontSize = 14.sp,
                        color = Slate400
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = display,
                        fontFamily = JetBrainsMono,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold,
                        color = Slate50,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth().testTag("calculator_cover_display")
                    )
                }
            }

            val rows = listOf(
                listOf("AC", "+/-", "%", "/"),
                listOf("7", "8", "9", "*"),
                listOf("4", "5", "6", "-"),
                listOf("1", "2", "3", "+"),
                listOf("0", ".", "DEL", "=")
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { key ->
                            val isEquals = key == "="
                            val isOp = key in listOf("/", "*", "-", "+")
                            val isFunc = key in listOf("AC", "+/-", "%", "DEL")
                            val bg = when {
                                isEquals -> Emerald500
                                isOp -> Cyan400.copy(alpha = 0.22f)
                                isFunc -> Slate850
                                else -> Slate900
                            }
                            val fg = when {
                                isEquals -> Color.Black
                                isOp -> Cyan400
                                isFunc -> Amber400
                                else -> Slate200
                            }
                            Button(
                                onClick = {
                                    when (key) {
                                        "AC" -> {
                                            display = "0"
                                            operand1 = null
                                            pendingOp = null
                                            clearOnNextDigit = false
                                            rawEnteredDigits = ""
                                        }
                                        "DEL" -> {
                                            rawEnteredDigits = rawEnteredDigits.dropLast(1)
                                            display = if (display.length <= 1) "0" else display.dropLast(1)
                                        }
                                        "+/-" -> {
                                            val v = display.toDoubleOrNull() ?: 0.0
                                            display = formatCalcNumber(-v)
                                        }
                                        "%" -> {
                                            val v = display.toDoubleOrNull() ?: 0.0
                                            display = formatCalcNumber(v / 100.0)
                                        }
                                        "/", "*", "-", "+" -> applyOp(key)
                                        "=" -> pressEquals()
                                        else -> appendDigit(key)
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 64.dp)
                                    .testTag("calc_key_$key")
                            ) {
                                Text(key, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

private fun evalMath(a: Double, b: Double, op: String): Double = when (op) {
    "+" -> a + b
    "-" -> a - b
    "*" -> a * b
    "/" -> if (b == 0.0) Double.NaN else a / b
    else -> b
}

private fun formatCalcNumber(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return "Error"
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) asLong.toString() else "%.6f".format(value).trimEnd('0').trimEnd('.')
}
