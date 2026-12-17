package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.CipherMode
import com.example.crypto.CryptoEngine
import com.example.crypto.KdfType
import com.example.crypto.PassphraseGenerator
import com.example.crypto.PasswordStrength
import com.example.crypto.SecureMemory
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.Rose500
import com.example.widget.QuickCryptoWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QuickCipherActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialAction = intent.action ?: QuickCryptoWidgetProvider.ACTION_QUICK_DIALOG

        // Quick action: Wipe clipboard and close immediately if triggered
        if (initialAction == QuickCryptoWidgetProvider.ACTION_WIPE_CLIPBOARD) {
            wipeSystemClipboard(this)
            Toast.makeText(this, "Clipboard securely zeroized!", Toast.LENGTH_SHORT).show()
            QuickCryptoWidgetProvider.updateAllWidgets(this, "Clipboard Wiped • ${getFormattedTime()}")
            finish()
            return
        }

        setContent {
            MyApplicationTheme {
                QuickCipherScreen(
                    initialAction = initialAction,
                    onClose = { finish() },
                    onActionCompleted = { msg ->
                        QuickCryptoWidgetProvider.updateAllWidgets(this, "$msg • ${getFormattedTime()}")
                    }
                )
            }
        }
    }

    private fun getFormattedTime(): String {
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
    }

    companion object {
        fun wipeSystemClipboard(context: Context) {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val emptyClip = ClipData.newPlainText("", "")
            clipboard?.setPrimaryClip(emptyClip)
        }
    }
}

enum class QuickCipherTab(val label: String) {
    ENCRYPT("Encrypt"),
    DECRYPT("Decrypt"),
    CLIPBOARD("Clipboard Shield")
}

@Composable
fun QuickCipherScreen(
    initialAction: String,
    onClose: () -> Unit,
    onActionCompleted: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember {
        mutableStateOf(
            when (initialAction) {
                QuickCryptoWidgetProvider.ACTION_DECRYPT,
                QuickCryptoWidgetProvider.ACTION_DECRYPT_CLIPBOARD -> QuickCipherTab.DECRYPT
                QuickCryptoWidgetProvider.ACTION_ENCRYPT_CLIPBOARD -> QuickCipherTab.CLIPBOARD
                else -> QuickCipherTab.ENCRYPT
            }
        )
    }

    // Encrypt State
    var encryptInput by remember { mutableStateOf("") }
    var encryptPassphrase by remember { mutableStateOf("") }
    var encryptShowPass by remember { mutableStateOf(false) }
    var encryptMode by remember { mutableStateOf(CipherMode.AES_256_GCM) }
    var encryptOutput by remember { mutableStateOf("") }
    var isEncrypting by remember { mutableStateOf(false) }
    var encryptError by remember { mutableStateOf<String?>(null) }

    // Decrypt State
    var decryptInput by remember { mutableStateOf("") }
    var decryptPassphrase by remember { mutableStateOf("") }
    var decryptShowPass by remember { mutableStateOf(false) }
    var decryptOutput by remember { mutableStateOf("") }
    var isDecrypting by remember { mutableStateOf(false) }
    var decryptError by remember { mutableStateOf<String?>(null) }

    // Auto-detect clipboard on open
    LaunchedEffect(initialAction) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clipText = clipboard?.primaryClip?.getItemAt(0)?.text?.toString()?.trim() ?: ""
        if (clipText.isNotBlank()) {
            if (initialAction == QuickCryptoWidgetProvider.ACTION_DECRYPT_CLIPBOARD ||
                clipText.startsWith("CV2:") ||
                clipText.contains("CIPHERVAULT")
            ) {
                decryptInput = clipText
                selectedTab = QuickCipherTab.DECRYPT
            } else if (initialAction == QuickCryptoWidgetProvider.ACTION_ENCRYPT_CLIPBOARD) {
                encryptInput = clipText
                selectedTab = QuickCipherTab.CLIPBOARD
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(Color(0x99000000))
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null
                ) { onClose() }
                .padding(horizontal = 14.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { /* absorb taps inside dialog */ },
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF0C1322)),
                border = BorderStroke(1.5.dp, Color(0xFF26354D)),
                elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header Bar
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF26334D)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Cyan400.copy(alpha = 0.15f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Security,
                                    contentDescription = null,
                                    tint = Cyan400,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "CipherVault Quick Cipher",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.testTag("quick_cipher_title")
                            )
                            Text(
                                text = "Desktop Home Widget Companion",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                    }

                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(48.dp).testTag("quick_cipher_close_button")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close Quick Cipher",
                            tint = Color(0xFF94A3B8)
                        )
                    }
                }
            }

            // Tab Navigation
            TabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = Color(0xFF131B2E),
                contentColor = Cyan400,
                modifier = Modifier.fillMaxWidth()
            ) {
                QuickCipherTab.values().forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = {
                            Text(
                                text = tab.label,
                                fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp
                            )
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quick_cipher_tab_${tab.name.lowercase()}")
                    )
                }
            }

            // Tab Content
            when (selectedTab) {
                QuickCipherTab.ENCRYPT -> {
                    QuickEncryptContent(
                        input = encryptInput,
                        onInputChange = { encryptInput = it },
                        passphrase = encryptPassphrase,
                        onPassphraseChange = { encryptPassphrase = it },
                        showPass = encryptShowPass,
                        onToggleShowPass = { encryptShowPass = !encryptShowPass },
                        mode = encryptMode,
                        onModeChange = { encryptMode = it },
                        output = encryptOutput,
                        isProcessing = isEncrypting,
                        errorMessage = encryptError,
                        onEncrypt = {
                            scope.launch {
                                isEncrypting = true
                                encryptError = null
                                try {
                                    val cipher = withContext(Dispatchers.Default) {
                                        val chars = encryptPassphrase.toCharArray()
                                        try {
                                            CryptoEngine.encrypt(
                                                plaintext = encryptInput,
                                                passphrase = chars,
                                                mode = encryptMode,
                                                kdfType = KdfType.ARGON2ID
                                            )
                                        } finally {
                                            SecureMemory.zeroizeChars(chars)
                                        }
                                    }
                                    encryptOutput = cipher
                                    onActionCompleted("Encrypted (${encryptMode.name})")
                                    Toast.makeText(context, "Encrypted successfully!", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    encryptError = e.message ?: "Encryption failed"
                                } finally {
                                    isEncrypting = false
                                }
                            }
                        },
                        onClear = {
                            encryptInput = ""
                            encryptOutput = ""
                            encryptError = null
                        }
                    )
                }

                QuickCipherTab.DECRYPT -> {
                    QuickDecryptContent(
                        input = decryptInput,
                        onInputChange = { decryptInput = it },
                        passphrase = decryptPassphrase,
                        onPassphraseChange = { decryptPassphrase = it },
                        showPass = decryptShowPass,
                        onToggleShowPass = { decryptShowPass = !decryptShowPass },
                        output = decryptOutput,
                        isProcessing = isDecrypting,
                        errorMessage = decryptError,
                        onDecrypt = {
                            scope.launch {
                                isDecrypting = true
                                decryptError = null
                                try {
                                    val plain = withContext(Dispatchers.Default) {
                                        val chars = decryptPassphrase.toCharArray()
                                        try {
                                            CryptoEngine.decryptDetailed(
                                                payload = decryptInput.trim(),
                                                passphrase = chars
                                            ).plaintext
                                        } finally {
                                            SecureMemory.zeroizeChars(chars)
                                        }
                                    }
                                    decryptOutput = plain
                                    onActionCompleted("Decrypted text")
                                    Toast.makeText(context, "Decrypted successfully!", Toast.LENGTH_SHORT).show()
                                } catch (e: Exception) {
                                    decryptError = e.message ?: "Decryption failed. Check passphrase."
                                } finally {
                                    isDecrypting = false
                                }
                            }
                        },
                        onClear = {
                            decryptInput = ""
                            decryptOutput = ""
                            decryptError = null
                        }
                    )
                }

                QuickCipherTab.CLIPBOARD -> {
                    QuickClipboardShieldContent(
                        passphrase = encryptPassphrase,
                        onPassphraseChange = { encryptPassphrase = it },
                        showPass = encryptShowPass,
                        onToggleShowPass = { encryptShowPass = !encryptShowPass },
                        onActionCompleted = onActionCompleted
                    )
                }
            }
        }
    }
}
}
}

@Composable
private fun QuickEncryptContent(
    input: String,
    onInputChange: (String) -> Unit,
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    showPass: Boolean,
    onToggleShowPass: () -> Unit,
    mode: CipherMode,
    onModeChange: (CipherMode) -> Unit,
    output: String,
    isProcessing: Boolean,
    errorMessage: String?,
    onEncrypt: () -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    val strength = remember(passphrase) { PasswordStrength.evaluate(passphrase) }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF26334D)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = mode == CipherMode.AES_256_GCM,
                    onClick = { onModeChange(CipherMode.AES_256_GCM) },
                    label = { Text("AES-256-GCM") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Cyan400.copy(alpha = 0.2f),
                        selectedLabelColor = Cyan400
                    )
                )
                FilterChip(
                    selected = mode == CipherMode.SNOWDEN_PROTOCOL,
                    onClick = { onModeChange(CipherMode.SNOWDEN_PROTOCOL) },
                    label = { Text("Snowden PGP") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Emerald400.copy(alpha = 0.2f),
                        selectedLabelColor = Emerald400
                    )
                )
            }

            // Plaintext Input
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                label = { Text("Plaintext to Encrypt") },
                placeholder = { Text("Enter message, password, or confidential data...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .testTag("quick_cipher_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Cyan400,
                    unfocusedBorderColor = Color(0xFF334155)
                )
            )

            // Paste button row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${input.length} chars • ${input.split("\\s+".toRegex()).filter { it.isNotBlank() }.size} words",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF64748B)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val txt = clip?.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                            if (txt.isNotBlank()) onInputChange(txt)
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Paste Clip", color = Cyan400, fontSize = 12.sp)
                    }

                    if (input.isNotBlank() || output.isNotBlank()) {
                        TextButton(
                            onClick = onClear,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Clear", color = Rose500, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Passphrase Field
            OutlinedTextField(
                value = passphrase,
                onValueChange = onPassphraseChange,
                label = { Text("Encryption Passphrase") },
                placeholder = { Text("Enter master key or passphrase") },
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                val gen = PassphraseGenerator.generateDiceware(4, context)
                                onPassphraseChange(gen)
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Casino, contentDescription = "Dice passphrase", tint = Cyan400)
                        }
                        IconButton(
                            onClick = onToggleShowPass,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle visibility",
                                tint = Color(0xFF94A3B8)
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_cipher_passphrase_input"),
                shape = RoundedCornerShape(12.dp)
            )

            // Entropy strength indicator
            if (passphrase.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Entropy: ${strength.entropyBits} bits (${strength.level.name})",
                        style = MaterialTheme.typography.bodySmall,
                        color = when (strength.level.name) {
                            "VERY_STRONG", "STRONG" -> Emerald400
                            "MODERATE" -> Cyan400
                            else -> Rose500
                        },
                        fontSize = 11.sp
                    )
                    Text(
                        text = strength.advice,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
            }

            errorMessage?.let { err ->
                Text(
                    text = err,
                    color = Rose500,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Process Button
            Button(
                onClick = onEncrypt,
                enabled = input.isNotBlank() && passphrase.isNotBlank() && !isProcessing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("quick_cipher_process_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Emerald500,
                    contentColor = Color.Black
                )
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.Black,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Encrypt Payload", fontWeight = FontWeight.Bold)
                }
            }

            // Output Display
            AnimatedVisibility(visible = output.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = Color(0xFF26334D))
                    Text(
                        text = "ENCRYPTED CIPHERTEXT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Emerald400
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0B101B),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = output,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier
                                .padding(12.dp)
                                .testTag("quick_cipher_output")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clip?.setPrimaryClip(ClipData.newPlainText("CipherVault", output))
                                Toast.makeText(context, "Ciphertext copied to clipboard!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_cipher_copy_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, output)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Ciphertext"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_cipher_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickDecryptContent(
    input: String,
    onInputChange: (String) -> Unit,
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    showPass: Boolean,
    onToggleShowPass: () -> Unit,
    output: String,
    isProcessing: Boolean,
    errorMessage: String?,
    onDecrypt: () -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF26334D)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Ciphertext Input
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                label = { Text("Ciphertext (CV2:... or PGP-armored)") },
                placeholder = { Text("Paste ciphertext payload here...") },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .testTag("quick_cipher_input"),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Cyan400,
                    unfocusedBorderColor = Color(0xFF334155)
                )
            )

            // Paste button row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${input.length} chars",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF64748B)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val txt = clip?.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                            if (txt.isNotBlank()) onInputChange(txt)
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Paste Clip", color = Cyan400, fontSize = 12.sp)
                    }

                    if (input.isNotBlank() || output.isNotBlank()) {
                        TextButton(
                            onClick = onClear,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Clear", color = Rose500, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Passphrase Field
            OutlinedTextField(
                value = passphrase,
                onValueChange = onPassphraseChange,
                label = { Text("Decryption Passphrase") },
                placeholder = { Text("Enter passphrase used during encryption") },
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = onToggleShowPass,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle visibility",
                            tint = Color(0xFF94A3B8)
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quick_cipher_passphrase_input"),
                shape = RoundedCornerShape(12.dp)
            )

            errorMessage?.let { err ->
                Text(
                    text = err,
                    color = Rose500,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Decrypt Action Button
            Button(
                onClick = onDecrypt,
                enabled = input.isNotBlank() && passphrase.isNotBlank() && !isProcessing,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("quick_cipher_process_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Cyan400,
                    contentColor = Color.Black
                )
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = Color.Black,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Decrypt Payload", fontWeight = FontWeight.Bold)
                }
            }

            // Output Display
            AnimatedVisibility(visible = output.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = Color(0xFF26334D))
                    Text(
                        text = "DECRYPTED PLAINTEXT",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Cyan400
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0B101B),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = output,
                            fontSize = 13.sp,
                            color = Color.White,
                            modifier = Modifier
                                .padding(12.dp)
                                .testTag("quick_cipher_output")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clip?.setPrimaryClip(ClipData.newPlainText("Decrypted", output))
                                Toast.makeText(context, "Decrypted text copied!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("quick_cipher_copy_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copy Plaintext", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onClear,
                            modifier = Modifier
                                .weight(0.7f)
                                .height(48.dp)
                        ) {
                            Text("Zeroize", color = Rose500)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickClipboardShieldContent(
    passphrase: String,
    onPassphraseChange: (String) -> Unit,
    showPass: Boolean,
    onToggleShowPass: () -> Unit,
    onActionCompleted: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentClipPreview by remember { mutableStateOf("") }
    var statusFeedback by remember { mutableStateOf<String?>(null) }
    var isOperating by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = clipboard?.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
        currentClipPreview = text
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF26334D)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Clipboard Shield & Quick Actions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Text(
                text = "One-tap desktop encryption directly replaces clipboard text with encrypted ciphertext. Decrypt reads ciphertext in clipboard and places plaintext in memory.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )

            // Current Clipboard Snapshot
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0B101B),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "CURRENT SYSTEM CLIPBOARD",
                        style = MaterialTheme.typography.labelSmall,
                        color = Cyan400,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (currentClipPreview.isBlank()) "(Clipboard is empty)" else currentClipPreview.take(120) + (if (currentClipPreview.length > 120) "..." else ""),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (currentClipPreview.isBlank()) Color(0xFF64748B) else Color(0xFFE2E8F0)
                    )
                }
            }

            // Passphrase for clipboard crypto
            OutlinedTextField(
                value = passphrase,
                onValueChange = onPassphraseChange,
                label = { Text("Passphrase for Clipboard Operations") },
                visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = onToggleShowPass, modifier = Modifier.size(48.dp)) {
                        Icon(
                            if (showPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8)
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            statusFeedback?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = Emerald400,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Quick Actions Row
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // 1. Encrypt Clipboard
                Button(
                    onClick = {
                        if (currentClipPreview.isBlank() || passphrase.isBlank()) return@Button
                        scope.launch {
                            isOperating = true
                            try {
                                val cipher = withContext(Dispatchers.Default) {
                                    val chars = passphrase.toCharArray()
                                    try {
                                        CryptoEngine.encrypt(
                                            plaintext = currentClipPreview,
                                            passphrase = chars,
                                            mode = CipherMode.AES_256_GCM
                                        )
                                    } finally {
                                        SecureMemory.zeroizeChars(chars)
                                    }
                                }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("CipherVault", cipher))
                                currentClipPreview = cipher
                                statusFeedback = "Clipboard encrypted with AES-256-GCM!"
                                onActionCompleted("Clipboard Encrypted")
                                Toast.makeText(context, "Encrypted to clipboard!", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                statusFeedback = "Encryption error: ${e.message}"
                            } finally {
                                isOperating = false
                            }
                        }
                    },
                    enabled = currentClipPreview.isNotBlank() && passphrase.isNotBlank() && !isOperating,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black)
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Encrypt Clipboard Payload", fontWeight = FontWeight.Bold)
                }

                // 2. Decrypt Clipboard
                Button(
                    onClick = {
                        if (currentClipPreview.isBlank() || passphrase.isBlank()) return@Button
                        scope.launch {
                            isOperating = true
                            try {
                                val plain = withContext(Dispatchers.Default) {
                                    val chars = passphrase.toCharArray()
                                    try {
                                        CryptoEngine.decryptDetailed(
                                            payload = currentClipPreview.trim(),
                                            passphrase = chars
                                        ).plaintext
                                    } finally {
                                        SecureMemory.zeroizeChars(chars)
                                    }
                                }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Decrypted", plain))
                                currentClipPreview = plain
                                statusFeedback = "Clipboard decrypted successfully!"
                                onActionCompleted("Clipboard Decrypted")
                                Toast.makeText(context, "Decrypted to clipboard!", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                statusFeedback = "Decryption error: ${e.message}"
                            } finally {
                                isOperating = false
                            }
                        }
                    },
                    enabled = currentClipPreview.isNotBlank() && passphrase.isNotBlank() && !isOperating,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Color.Black)
                ) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Decrypt Clipboard Payload", fontWeight = FontWeight.Bold)
                }

                // 3. Wipe & Zeroize Clipboard
                OutlinedButton(
                    onClick = {
                        QuickCipherActivity.wipeSystemClipboard(context)
                        currentClipPreview = ""
                        statusFeedback = "System clipboard zeroized!"
                        onActionCompleted("Clipboard Wiped")
                        Toast.makeText(context, "Clipboard securely wiped!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("quick_cipher_wipe_clip_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Rose500.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = Rose500, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Zeroize & Wipe Clipboard", color = Rose500, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
