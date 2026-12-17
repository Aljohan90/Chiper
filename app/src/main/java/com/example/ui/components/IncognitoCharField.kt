package com.example.ui.components

import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.method.PasswordTransformationMethod
import android.util.TypedValue
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.crypto.SecureMemory
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate900

/**
 * Incognito Hardware-Flagged Direct CharArray Input.
 * Sets EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | IME_FLAG_NO_EXTRACT_UI on the platform
 * EditText and maintains a mutable CharArray buffer that is zeroized in memory on clear or dispose.
 */
@Composable
fun IncognitoCharArrayField(
    label: String,
    externalResetKey: Int = 0,
    onBufferCommitted: (CharArray) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "incognito_field"
) {
    var isVisible by remember { mutableStateOf(false) }
    var charLength by remember { mutableStateOf(0) }
    val backingBuffer = remember { CharArray(256) }
    var editTextRef by remember { mutableStateOf<EditText?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            SecureMemory.zeroizeChars(backingBuffer)
            editTextRef?.text?.clear()
        }
    }

    DisposableEffect(externalResetKey) {
        if (externalResetKey > 0) {
            SecureMemory.zeroizeChars(backingBuffer)
            editTextRef?.text?.clear()
            charLength = 0
        }
        onDispose {}
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Slate900,
        border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = Emerald400, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "$label • INCOGNITO IME ($charLength chars)",
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Cyan400
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { isVisible = !isVisible },
                        modifier = Modifier.testTag("${testTagPrefix}_visibility")
                    ) {
                        Icon(
                            imageVector = if (isVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle incognito visibility",
                            tint = Slate200,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            SecureMemory.zeroizeChars(backingBuffer)
                            editTextRef?.text?.clear()
                            charLength = 0
                            onBufferCommitted(CharArray(0))
                        },
                        modifier = Modifier.testTag("${testTagPrefix}_wipe")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CleaningServices,
                            contentDescription = "Zeroize CharArray buffer",
                            tint = Rose500,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            val textColorInt = Slate50.toArgb()
            val hintColorInt = Slate400.toArgb()

            AndroidView(
                factory = { ctx ->
                    EditText(ctx).apply {
                        editTextRef = this
                        background = null
                        setTextColor(textColorInt)
                        setHintTextColor(hintColorInt)
                        hint = "Keyboard learning disabled (CharArray buffer)"
                        typeface = Typeface.MONOSPACE
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or
                            EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                            EditorInfo.IME_ACTION_DONE
                        inputType = InputType.TYPE_CLASS_TEXT or
                            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                            InputType.TYPE_TEXT_VARIATION_PASSWORD
                        transformationMethod = PasswordTransformationMethod.getInstance()
                        addTextChangedListener(object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                            override fun afterTextChanged(s: Editable?) {
                                SecureMemory.zeroizeChars(backingBuffer)
                                val len = (s?.length ?: 0).coerceAtMost(backingBuffer.size)
                                for (i in 0 until len) {
                                    backingBuffer[i] = s?.get(i) ?: '\u0000'
                                }
                                charLength = len
                                onBufferCommitted(backingBuffer.copyOfRange(0, len))
                            }
                        })
                    }
                },
                update = { et ->
                    et.imeOptions = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or
                        EditorInfo.IME_FLAG_NO_EXTRACT_UI or
                        EditorInfo.IME_ACTION_DONE
                    et.transformationMethod = if (isVisible) null else PasswordTransformationMethod.getInstance()
                    et.setSelection(et.text?.length ?: 0)
                },
                modifier = Modifier.fillMaxWidth().testTag(testTagPrefix)
            )
            Surface(color = Slate700.copy(alpha = 0.25f), shape = RoundedCornerShape(6.dp)) {
                Text(
                    text = "No personalized IME learning • Zeroized Mutable CharArray[256]",
                    style = MaterialTheme.typography.labelSmall,
                    color = Slate400,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}
