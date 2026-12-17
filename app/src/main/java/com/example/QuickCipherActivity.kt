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
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.res.painterResource
import com.example.ui.components.QuickSendHelper
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.CipherMode
import com.example.crypto.CryptoEngine
import com.example.crypto.KdfType
import com.example.crypto.PassphraseGenerator
import com.example.crypto.SecureMemory
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.QuickSendActionsGrid
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate950
import com.example.widget.QuickClipboardActionActivity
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
        val initialTextExtra = intent.getStringExtra("initial_text")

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
                    initialText = initialTextExtra,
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

@Composable
fun QuickCipherScreen(
    initialAction: String,
    initialText: String? = null,
    onClose: () -> Unit,
    onActionCompleted: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val sampleCipher = "CV2:GCM:ARGON2ID:KF0:0:\$2ot5hAnrewA/\nbd8bBH4sA==:mcsKl4vV+68dDoKQ:gCQ0g94f9n90T2EnXvu\nv1jGj/A=="
    var sharedText by remember { mutableStateOf(if (!initialText.isNullOrBlank()) initialText else "awd") }
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var selectedMode by remember { mutableStateOf(CipherMode.AES_256_GCM) }

    var outputText by remember { mutableStateOf(sampleCipher) }
    var isOutputCipher by remember { mutableStateOf(true) }
    var isProcessing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showQrScanner by remember { mutableStateOf(false) }
    var copiedToClipboard by remember { mutableStateOf(false) }

    // Read previous output or clipboard on launch
    LaunchedEffect(Unit) {
        val prefs = QuickClipboardActionActivity.getPrefs(context)
        val savedOutput = prefs.getString(QuickClipboardActionActivity.KEY_LAST_OUTPUT, "") ?: ""
        if (savedOutput.isNotBlank()) {
            outputText = savedOutput
            isOutputCipher = savedOutput.startsWith("CV2:") || savedOutput.contains("CIPHERVAULT")
        }

        val savedInput = prefs.getString(QuickClipboardActionActivity.KEY_LAST_INPUT, "") ?: ""
        if (savedInput.isNotBlank() && initialText.isNullOrBlank()) {
            sharedText = savedInput
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrScanned = { code ->
                sharedText = code
                showQrScanner = false
                Toast.makeText(context, "QR code payload loaded!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showQrScanner = false }
        )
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
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 336.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null
                    ) { /* absorb taps inside dialog */ },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF070E1A)),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                elevation = CardDefaults.cardElevation(defaultElevation = 16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    // Top App Header matching uploaded photo (resized 30% smaller)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Shield icon + CipherVault Full Suite
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_widget_shield),
                                contentDescription = "CipherVault",
                                tint = Cyan400,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "CipherVault Full Suite",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                fontSize = 11.sp,
                                modifier = Modifier.testTag("quick_cipher_title")
                            )
                        }

                        // Right: [1x1 v] dropdown button + ⚡ Popup + ✕ close
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            // 1x1 Dropdown button - clicking drops down to 1x1 app icon
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF063327),
                                border = BorderStroke(1.dp, Emerald400),
                                modifier = Modifier
                                    .testTag("quick_cipher_dropdown_button")
                                    .clickable { onClose() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "1x1",
                                        color = Emerald400,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        painter = painterResource(R.drawable.ic_widget_dropdown),
                                        contentDescription = "Drop down to 1x1 app icon",
                                        tint = Emerald400,
                                        modifier = Modifier.size(9.dp)
                                    )
                                }
                            }

                            // ⚡ Popup badge
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = Color(0xFFFBBF24),
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = "Popup",
                                    color = Cyan400,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // ✕ Close button
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier
                                    .size(30.dp)
                                    .testTag("quick_cipher_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close Quick Cipher",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }

                    // ==============================================================
                    // TOP CARD: SHARED INPUT FIELD (PLAINTEXT OR CIPHERTEXT)
                    // ==============================================================
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF0C1424)),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Header Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = null,
                                        tint = Emerald400,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = "SHARED INPUT FIELD (PLAINTEXT OR CIPHERTEXT)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Emerald400,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 8.sp
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(
                                        onClick = { showQrScanner = true },
                                        modifier = Modifier.size(28.dp).testTag("scan_qr_cipher_button")
                                    ) {
                                        Icon(
                                            Icons.Default.QrCodeScanner,
                                            contentDescription = "Scan QR",
                                            tint = Cyan400,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val txt = clipboard?.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                            if (txt.isNotBlank()) sharedText = txt
                                        },
                                        modifier = Modifier.size(28.dp).testTag("paste_shared_input_button")
                                    ) {
                                        Icon(
                                            Icons.Default.ContentPaste,
                                            contentDescription = "Paste Clipboard",
                                            tint = Emerald400,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            // Encryption Mode Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ENCRYPTION MODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF64748B),
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    FilterChip(
                                        selected = selectedMode == CipherMode.AES_256_GCM,
                                        onClick = { selectedMode = CipherMode.AES_256_GCM },
                                        label = { Text("AES-256", fontSize = 9.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Cyan400.copy(alpha = 0.2f),
                                            selectedLabelColor = Cyan400,
                                            containerColor = Color(0xFF0F172A),
                                            labelColor = Color(0xFF94A3B8)
                                        ),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                    FilterChip(
                                        selected = selectedMode == CipherMode.SNOWDEN_PROTOCOL,
                                        onClick = { selectedMode = CipherMode.SNOWDEN_PROTOCOL },
                                        label = { Text("Snowden PGP", fontSize = 9.sp) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = Emerald400.copy(alpha = 0.2f),
                                            selectedLabelColor = Emerald400,
                                            containerColor = Color(0xFF0F172A),
                                            labelColor = Color(0xFF94A3B8)
                                        ),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                                }
                            }

                            // Shared Text Input (resized 30% smaller: height 64dp)
                            OutlinedTextField(
                                value = sharedText,
                                onValueChange = { sharedText = it },
                                placeholder = {
                                    Text(
                                        "Type secret text or paste ciphertext...",
                                        fontSize = 10.sp,
                                        color = Color(0xFF475569)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(64.dp)
                                    .testTag("quick_cipher_input"),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Cyan400,
                                    unfocusedBorderColor = Color(0xFF1E293B),
                                    focusedContainerColor = Color(0xFF090F1C),
                                    unfocusedContainerColor = Color(0xFF090F1C),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )

                            // Passphrase Input Field with prominent green border matching photo
                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = { passphrase = it },
                                placeholder = {
                                    Text(
                                        "••••••",
                                        fontSize = 12.sp,
                                        color = Color(0xFF475569)
                                    )
                                },
                                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val gen = PassphraseGenerator.generateComplexKey(24, true)
                                                passphrase = gen
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Key,
                                                contentDescription = "Generate passphrase",
                                                tint = Emerald400,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { showPassphrase = !showPassphrase },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (showPassphrase) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = "Toggle visibility",
                                                tint = Color(0xFF94A3B8),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_cipher_passphrase_input"),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = Emerald400,
                                    unfocusedBorderColor = Emerald400.copy(alpha = 0.85f),
                                    focusedContainerColor = Color(0xFF090F1C),
                                    unfocusedContainerColor = Color(0xFF090F1C),
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )

                            // Error message if any
                            errorMessage?.let { err ->
                                Text(
                                    text = err,
                                    color = Rose500,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp
                                )
                            }

                            // Side-by-side action buttons (compact 22dp height matching 30% smaller size)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            isProcessing = true
                                            errorMessage = null
                                            try {
                                                val cipher = withContext(Dispatchers.Default) {
                                                    val chars = passphrase.toCharArray()
                                                    try {
                                                        CryptoEngine.encrypt(
                                                            plaintext = sharedText,
                                                            passphrase = chars,
                                                            mode = selectedMode,
                                                            kdfType = KdfType.ARGON2ID
                                                        )
                                                    } finally {
                                                        SecureMemory.zeroizeChars(chars)
                                                    }
                                                }
                                                outputText = cipher
                                                isOutputCipher = true
                                                QuickClipboardActionActivity.saveLastOutput(context, "Encrypted", cipher)
                                                onActionCompleted("Encrypted (${selectedMode.name})")
                                                Toast.makeText(context, "Encrypted successfully!", Toast.LENGTH_SHORT).show()
                                            } catch (e: Exception) {
                                                errorMessage = e.message ?: "Encryption failed"
                                            } finally {
                                                isProcessing = false
                                            }
                                        }
                                    },
                                    enabled = sharedText.isNotBlank() && passphrase.isNotBlank() && !isProcessing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(22.dp)
                                        .testTag("quick_cipher_process_button"),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Emerald500,
                                        contentColor = Color.Black
                                    )
                                ) {
                                    if (isProcessing && isOutputCipher) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(11.dp),
                                            color = Color.Black,
                                            strokeWidth = 1.2.dp
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text("Encrypting...", fontSize = 9.sp)
                                    } else {
                                        Icon(
                                            Icons.Default.Lock,
                                            contentDescription = null,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text("Encrypt Now", fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                                    }
                                }

                                Button(
                                    onClick = {
                                        scope.launch {
                                            isProcessing = true
                                            errorMessage = null
                                            try {
                                                val plain = withContext(Dispatchers.Default) {
                                                    val chars = passphrase.toCharArray()
                                                    try {
                                                        CryptoEngine.decryptDetailed(
                                                            payload = sharedText.trim(),
                                                            passphrase = chars
                                                        ).plaintext
                                                    } finally {
                                                        SecureMemory.zeroizeChars(chars)
                                                    }
                                                }
                                                outputText = plain
                                                isOutputCipher = false
                                                QuickClipboardActionActivity.saveLastOutput(context, "Decrypted", plain)
                                                onActionCompleted("Decrypted text")
                                                Toast.makeText(context, "Decrypted successfully!", Toast.LENGTH_SHORT).show()
                                            } catch (e: Exception) {
                                                errorMessage = e.message ?: "Decryption failed. Check passphrase."
                                            } finally {
                                                isProcessing = false
                                            }
                                        }
                                    },
                                    enabled = sharedText.isNotBlank() && passphrase.isNotBlank() && !isProcessing,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(22.dp)
                                        .testTag("quick_cipher_decrypt_button"),
                                    shape = RoundedCornerShape(6.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Cyan400,
                                        contentColor = Color.Black
                                    )
                                ) {
                                    if (isProcessing && !isOutputCipher) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(11.dp),
                                            color = Color.Black,
                                            strokeWidth = 1.2.dp
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text("Decrypting...", fontSize = 9.sp)
                                    } else {
                                        Icon(
                                            Icons.Default.LockOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text("Decrypt Now", fontWeight = FontWeight.Bold, fontSize = 9.5.sp)
                                    }
                                }
                            }
                        }
                    }

                    // ==============================================================
                    // BOTTOM CARD: ENCRYPTED CIPHER OUTPUT (MATCHING PHOTO)
                    // ==============================================================
                    AnimatedVisibility(visible = outputText.isNotBlank()) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0C1424)),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                // Header: Title + Load into Input
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isOutputCipher) {
                                            "ENCRYPTED CIPHER OUTPUT (${outputText.length} chars)"
                                        } else {
                                            "DECRYPTED PLAINTEXT (${outputText.length} chars)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOutputCipher) Emerald400 else Cyan400,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 8.sp
                                    )

                                    TextButton(
                                        onClick = { sharedText = outputText },
                                        contentPadding = PaddingValues(horizontal = 3.dp, vertical = 0.dp)
                                    ) {
                                        Text("Load into Input", color = Cyan400, fontSize = 9.sp)
                                    }
                                }

                                // Dark monospace ciphertext box
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Slate950),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = outputText,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 9.sp,
                                        color = if (isOutputCipher) Emerald400 else Color(0xFFE2E8F0),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp)
                                            .testTag("quick_cipher_output")
                                    )
                                }

                                // Quick send section with 6 green app icons matching uploaded photo
                                Text(
                                    text = "Quick send:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 9.sp
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 1.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // 1. Copy
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            clipboard?.setPrimaryClip(ClipData.newPlainText("CipherVault", outputText))
                                            copiedToClipboard = true
                                            Toast.makeText(context, "Copied to clipboard!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("quick_cipher_copy_button")
                                    ) {
                                        Icon(
                                            imageVector = if (copiedToClipboard) Icons.Default.Check else Icons.Default.ContentCopy,
                                            contentDescription = "Copy Ciphertext",
                                            tint = Emerald400,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }

                                    // 2. SMS
                                    IconButton(
                                        onClick = {
                                            QuickSendHelper.sendSms(context, outputText)
                                            Toast.makeText(context, "Opening SMS...", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("quick_send_sms")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Message,
                                            contentDescription = "Send SMS",
                                            tint = Emerald400,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }

                                    // 3. WhatsApp
                                    IconButton(
                                        onClick = {
                                            QuickSendHelper.sendViaApp(context, outputText, "com.whatsapp", "WhatsApp")
                                        },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("quick_send_whatsapp")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Chat,
                                            contentDescription = "Send via WhatsApp",
                                            tint = Emerald400,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }

                                    // 4. Telegram
                                    IconButton(
                                        onClick = {
                                            QuickSendHelper.sendViaApp(context, outputText, "org.telegram.messenger", "Telegram")
                                        },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("quick_send_telegram")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Send,
                                            contentDescription = "Send via Telegram",
                                            tint = Emerald400,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }

                                    // 5. Signal
                                    IconButton(
                                        onClick = {
                                            QuickSendHelper.sendViaApp(context, outputText, "org.thoughtcrime.securesms", "Signal")
                                        },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("quick_send_signal")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Security,
                                            contentDescription = "Send via Signal",
                                            tint = Emerald400,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }

                                    // 6. Messenger
                                    IconButton(
                                        onClick = {
                                            QuickSendHelper.sendViaApp(context, outputText, "com.facebook.orca", "Messenger")
                                        },
                                        modifier = Modifier
                                            .size(32.dp)
                                            .testTag("quick_send_messenger")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Forum,
                                            contentDescription = "Send via Messenger",
                                            tint = Emerald400,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Tap Quick Encrypt or Decrypt to process text",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B),
                        fontSize = 8.5.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 1.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}
