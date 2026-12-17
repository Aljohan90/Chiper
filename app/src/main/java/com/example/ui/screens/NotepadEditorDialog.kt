package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.crypto.PasswordStrength
import com.example.data.NoteColorTag
import com.example.data.NotePageStyle
import com.example.data.NoteType
import com.example.ui.NoteAttachment
import com.example.ui.NotepadDelegate
import com.example.ui.NotepadEditorState
import com.example.ui.components.NoteSketchCanvas
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate900
import com.example.ui.theme.Slate950
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val editorCategories = listOf("General", "Passwords", "Work", "Finance", "Journal")

@Composable
fun NotepadEditorDialog(
    state: NotepadEditorState,
    delegate: NotepadDelegate,
    onCopySecret: (String, String) -> Unit
) {
    BackHandler { delegate.handleEditorBack() }

    var pendingExportAttachment by remember { mutableStateOf<NoteAttachment?>(null) }
    var showCredPass by remember { mutableStateOf(false) }
    var showMetaTray by remember { mutableStateOf(state.editingId == 0L || state.lockWithPassphrase) }
    var showStyleSheet by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }

    val attachPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) delegate.attachEncryptedFile(uri)
    }
    val photoAttachPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) delegate.attachEncryptedFile(uri)
    }
    val exportAttachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { dest ->
        val att = pendingExportAttachment
        if (dest != null && att != null) delegate.exportDecryptedAttachment(att, dest)
        pendingExportAttachment = null
    }
    val exportNoteMdLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { dest ->
        if (dest != null) delegate.exportNoteMarkdownToUri(dest)
    }

    val isLightPaper = state.colorTag.isLightPaper
    val paperBg = Color(state.colorTag.hex)
    val paperText = if (isLightPaper) Color(0xFF0F172A) else Slate50
    val paperMuted = if (isLightPaper) Color(0xFF475569) else Color(0xFF94A3B8)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(paperBg)
            .imePadding()
    ) {
        // 1. Sticky Samsung Notes Studio Top Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { delegate.handleEditorBack() },
                        modifier = Modifier.testTag("notepad_editor_back_button")
                    ) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Save & close editor")
                    }
                    if (state.noteType == NoteType.MARKDOWN && !state.isReadingMode) {
                        IconButton(onClick = delegate::undoText, enabled = state.textUndoStack.isNotEmpty()) {
                            Icon(Icons.Default.Undo, contentDescription = "Undo text")
                        }
                        IconButton(onClick = delegate::redoText, enabled = state.textRedoStack.isNotEmpty()) {
                            Icon(Icons.Default.Redo, contentDescription = "Redo text")
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (state.noteType == NoteType.MARKDOWN) {
                        IconButton(
                            onClick = { delegate.updateEditor { it.copy(isReadingMode = !it.isReadingMode) } },
                            modifier = Modifier.testTag("notepad_reading_mode_toggle")
                        ) {
                            Icon(
                                imageVector = if (state.isReadingMode) Icons.Default.Edit else Icons.Default.MenuBook,
                                contentDescription = if (state.isReadingMode) "Switch to Edit" else "Reading Mode",
                                tint = Cyan400
                            )
                        }
                    }
                    IconButton(onClick = { delegate.updateEditor { it.copy(isStarred = !it.isStarred) } }) {
                        Icon(
                            imageVector = if (state.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = "Favorite note",
                            tint = if (state.isStarred) Amber400 else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { delegate.updateEditor { it.copy(isPinned = !it.isPinned) } }) {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = "Pin note",
                            tint = if (state.isPinned) Emerald400 else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More note options")
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null) },
                                text = { Text("Paper & Page Style") },
                                onClick = { showOverflow = false; showStyleSheet = true }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null) },
                                text = { Text(if (showMetaTray) "Hide Note Info & Lock" else "Show Note Info & Lock") },
                                onClick = { showOverflow = false; showMetaTray = !showMetaTray }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                text = { Text("Attach Encrypted Photo") },
                                onClick = {
                                    showOverflow = false
                                    photoAttachPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.AttachFile, contentDescription = null) },
                                text = { Text("Attach Encrypted File") },
                                onClick = { showOverflow = false; attachPicker.launch(arrayOf("*/*")) }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.FileDownload, contentDescription = null) },
                                text = { Text("Export as Markdown (.md)") },
                                onClick = {
                                    showOverflow = false
                                    val fname = (state.title.ifBlank { "note" }.replace(Regex("[^a-zA-Z0-9._-]"), "_")) + ".md"
                                    exportNoteMdLauncher.launch(fname)
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Rose500) },
                                text = { Text("Discard Unsaved & Close", color = Rose500) },
                                onClick = { showOverflow = false; delegate.zeroizeOpenEditor() }
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = { delegate.saveCurrentNote(closeAfter = true) },
                        enabled = !state.isSaving,
                        colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp).testTag("notepad_save_button")
                    ) {
                        if (state.isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.Black, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Top inline error banner (always visible)
        AnimatedVisibility(visible = state.error != null) {
            Surface(
                color = Rose500.copy(alpha = 0.2f),
                border = BorderStroke(1.dp, Rose500)
            ) {
                Text(
                    text = state.error ?: "",
                    color = Rose500,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                )
            }
        }

        // 2. Main Scrollable Canvas / Page Area
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Note Title Input
            OutlinedTextField(
                value = state.title,
                onValueChange = { txt -> delegate.updateEditor { it.copy(title = txt) } },
                placeholder = { Text("Note title", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = paperMuted) },
                textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold, color = paperText),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Emerald400,
                    unfocusedBorderColor = paperMuted.copy(alpha = 0.35f),
                    focusedTextColor = paperText,
                    unfocusedTextColor = paperText
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("notepad_title_input")
            )

            // Type Switcher + Folder Summary Row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NoteType.entries.forEach { t ->
                    FilterChip(
                        selected = state.noteType == t,
                        onClick = { delegate.updateEditor { it.copy(noteType = t, isReadingMode = false) } },
                        label = { Text(t.label) }
                    )
                }
                FilterChip(
                    selected = showStyleSheet,
                    onClick = { showStyleSheet = true },
                    leadingIcon = { Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("${state.colorTag.label} • ${state.pageStyle.label}") }
                )
            }

            // Collapsible Folder / Tags / Passphrase Lock Tray
            AnimatedVisibility(visible = showMetaTray) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Slate900.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, Slate700)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            editorCategories.forEach { cat ->
                                FilterChip(
                                    selected = state.category == cat,
                                    onClick = { delegate.updateEditor { it.copy(category = cat) } },
                                    label = { Text(cat) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = state.tags,
                            onValueChange = { txt -> delegate.updateEditor { it.copy(tags = txt) } },
                            label = { Text("Tags (#work, #recovery)") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Slate50,
                                unfocusedTextColor = Slate50,
                                focusedLabelColor = Emerald400,
                                unfocusedLabelColor = Color(0xFF94A3B8)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = Amber400, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Extra Argon2id Note Lock", color = Slate50, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Switch(
                                checked = state.lockWithPassphrase,
                                onCheckedChange = { checked -> delegate.updateEditor { it.copy(lockWithPassphrase = checked) } }
                            )
                        }

                        if (state.lockWithPassphrase) {
                            OutlinedTextField(
                                value = state.customLockPassphrase,
                                onValueChange = { txt -> delegate.updateEditor { it.copy(customLockPassphrase = txt) } },
                                label = { Text("Per-Note Lock Passphrase (min 4 chars)") },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Slate50,
                                    unfocusedTextColor = Slate50
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // Type-specific Content Editor
            when (state.noteType) {
                NoteType.MARKDOWN -> {
                    val wordCount = state.markdownBody.trim().split(Regex("\\s+")).count { it.isNotBlank() }
                    val readMin = ((wordCount + 199) / 200).coerceAtLeast(1)
                    Text(
                        text = "$wordCount words • ${state.markdownBody.length} chars • ~${readMin} min read",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = paperMuted
                    )

                    if (!state.isReadingMode) {
                        OutlinedTextField(
                            value = state.markdownBody,
                            onValueChange = { txt -> delegate.updateMarkdownBodyWithUndo(txt) },
                            placeholder = {
                                Text(
                                    "Start writing freely...\nSupports # Headings, **Bold**, ==Highlights==, - Bullets, `Code`, and attached Canvas Sketches.",
                                    color = paperMuted
                                )
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = paperText, lineHeight = 24.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Emerald400.copy(alpha = 0.7f),
                                unfocusedBorderColor = paperMuted.copy(alpha = 0.25f),
                                focusedTextColor = paperText,
                                unfocusedTextColor = paperText
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp).testTag("notepad_markdown_input")
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = paperBg,
                            border = BorderStroke(1.dp, paperMuted.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp)
                        ) {
                            Text(
                                text = renderSamsungMarkdown(state.markdownBody.ifBlank { "_Nothing written yet_" }, isLightPaper),
                                color = paperText,
                                style = MaterialTheme.typography.bodyLarge,
                                lineHeight = 24.sp,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }

                    // Embedded Samsung-Notes-style Handwriting Drawing Pad inside Rich Text Note!
                    if (state.showSketchPadInTextNote || state.sketchStrokes.isNotEmpty()) {
                        NoteSketchCanvas(
                            strokes = state.sketchStrokes,
                            redoStrokes = state.sketchRedoStack,
                            pageStyle = state.pageStyle,
                            colorTag = state.colorTag,
                            readOnly = state.isReadingMode,
                            onAddStroke = delegate::addSketchStroke,
                            onEraseNearPoint = delegate::eraseSketchNearPoint,
                            onUndo = delegate::undoSketch,
                            onRedo = delegate::redoSketch,
                            onClearAll = delegate::clearSketch
                        )
                    }
                }

                NoteType.SKETCH -> {
                    NoteSketchCanvas(
                        strokes = state.sketchStrokes,
                        redoStrokes = state.sketchRedoStack,
                        pageStyle = state.pageStyle,
                        colorTag = state.colorTag,
                        readOnly = false,
                        onAddStroke = delegate::addSketchStroke,
                        onEraseNearPoint = delegate::eraseSketchNearPoint,
                        onUndo = delegate::undoSketch,
                        onRedo = delegate::redoSketch,
                        onClearAll = delegate::clearSketch
                    )
                }

                NoteType.CHECKLIST -> {
                    val done = state.checklistItems.count { it.checked && it.text.isNotBlank() }
                    val total = state.checklistItems.count { it.text.isNotBlank() }.coerceAtLeast(1)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TASKS ($done / $total done)", style = MaterialTheme.typography.labelSmall, color = Cyan400, fontWeight = FontWeight.Bold)
                        Row {
                            if (state.checklistItems.any { it.checked }) {
                                TextButton(onClick = delegate::clearCompletedChecklistItems) {
                                    Text("Clear Checked", color = Amber400)
                                }
                            }
                            TextButton(onClick = delegate::addChecklistItem, modifier = Modifier.testTag("notepad_add_checklist_item")) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Add Item")
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { done.toFloat() / total.toFloat() },
                        modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                        color = Cyan400
                    )
                    state.checklistItems.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Checkbox(
                                checked = item.checked,
                                onCheckedChange = { chk -> delegate.updateChecklistItem(item.id, checked = chk) }
                            )
                            OutlinedTextField(
                                value = item.text,
                                onValueChange = { txt -> delegate.updateChecklistItem(item.id, text = txt) },
                                placeholder = { Text("Task item...", color = paperMuted) },
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = paperText,
                                    textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None
                                ),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            if (state.checklistItems.size > 1) {
                                IconButton(onClick = { delegate.moveChecklistItem(item.id, -1) }, enabled = idx > 0) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(16.dp), tint = paperMuted)
                                }
                                IconButton(onClick = { delegate.moveChecklistItem(item.id, 1) }, enabled = idx < state.checklistItems.lastIndex) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(16.dp), tint = paperMuted)
                                }
                            }
                            IconButton(onClick = { delegate.removeChecklistItem(item.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove item", tint = Rose500)
                            }
                        }
                    }
                }

                NoteType.PASSWORD -> {
                    val cred = state.credential
                    val strength = remember(cred.password) { PasswordStrength.evaluate(cred.password) }

                    OutlinedTextField(
                        value = cred.site,
                        onValueChange = { txt -> delegate.updateEditor { it.copy(credential = it.credential.copy(site = txt)) } },
                        label = { Text("Site / Service Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("notepad_cred_site")
                    )
                    OutlinedTextField(
                        value = cred.username,
                        onValueChange = { txt -> delegate.updateEditor { it.copy(credential = it.credential.copy(username = txt)) } },
                        label = { Text("Username or Email") },
                        trailingIcon = {
                            if (cred.username.isNotEmpty()) {
                                IconButton(onClick = { onCopySecret(cred.username, "Username copied") }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copy username", tint = Cyan400)
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("notepad_cred_user")
                    )
                    OutlinedTextField(
                        value = cred.password,
                        onValueChange = { txt -> delegate.updateEditor { it.copy(credential = it.credential.copy(password = txt)) } },
                        label = { Text("Password") },
                        visualTransformation = if (showCredPass) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = {
                                    delegate.generateStrongPasswordForCredential()
                                    showCredPass = true
                                }) {
                                    Icon(Icons.Default.Key, contentDescription = "Generate strong password", tint = Emerald400)
                                }
                                IconButton(onClick = { showCredPass = !showCredPass }) {
                                    Icon(
                                        imageVector = if (showCredPass) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle credential visibility"
                                    )
                                }
                                if (cred.password.isNotEmpty()) {
                                    IconButton(onClick = { onCopySecret(cred.password, "Password copied") }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy password", tint = Amber400)
                                    }
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("notepad_cred_pass")
                    )

                    if (cred.password.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${strength.level.label} (${strength.entropyBits} bits)",
                                style = MaterialTheme.typography.labelSmall,
                                color = strength.level.color,
                                fontWeight = FontWeight.Bold
                            )
                            state.credentialBreachResult?.let { breach ->
                                Text(
                                    text = if (breach.isCompromised) "BREACH EXPOSED!" else "Bloom Filter Clear",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (breach.isCompromised) Rose500 else Emerald400
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = cred.url,
                        onValueChange = { txt -> delegate.updateEditor { it.copy(credential = it.credential.copy(url = txt)) } },
                        label = { Text("Website URL (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cred.notes,
                        onValueChange = { txt -> delegate.updateEditor { it.copy(credential = it.credential.copy(notes = txt)) } },
                        label = { Text("Recovery Codes / Security Notes") },
                        modifier = Modifier.fillMaxWidth().height(96.dp)
                    )
                }
            }

            // Encrypted Attachments List
            if (state.attachments.isNotEmpty()) {
                HorizontalDivider()
                Text("ENCRYPTED ATTACHMENTS (${state.attachments.size})", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                state.attachments.forEach { att ->
                    Surface(shape = RoundedCornerShape(10.dp), color = Slate950, border = BorderStroke(1.dp, Slate700)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(att.fileName, color = Slate50, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${att.sizeBytes} B • AES-256-GCM", fontFamily = JetBrainsMono, fontSize = 10.sp, color = Color(0xFF94A3B8))
                            }
                            IconButton(onClick = {
                                pendingExportAttachment = att
                                exportAttachLauncher.launch(att.fileName)
                            }) {
                                Icon(Icons.Default.Download, contentDescription = "Export decrypted attachment", tint = Emerald400)
                            }
                            IconButton(onClick = { delegate.removeAttachment(att) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Remove attachment", tint = Rose500)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        // 3. Sticky Samsung Notes Formatting Toolbar Docked Above Keyboard
        if (state.noteType == NoteType.MARKDOWN && !state.isReadingMode) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 6.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val timestamp = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date()) }
                    listOf(
                        "H1" to "\n# ",
                        "H2" to "\n## ",
                        "Bold" to "**bold**",
                        "Italic" to "_italic_",
                        "Strike" to "~~strike~~",
                        "Highlight" to "==highlight==",
                        "Code" to "`code`",
                        "Bullet" to "\n- ",
                        "Quote" to "\n> ",
                        "Line" to "\n---\n",
                        "Time" to " [$timestamp] "
                    ).forEach { (label, snippet) ->
                        OutlinedButton(
                            onClick = { delegate.updateMarkdownBodyWithUndo(state.markdownBody + snippet) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            delegate.updateEditor { it.copy(showSketchPadInTextNote = !it.showSketchPadInTextNote) }
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Draw, contentDescription = null, tint = Cyan400, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (state.showSketchPadInTextNote) "Hide Pad" else "Sketch", fontSize = 12.sp)
                    }
                }
            }
        }
    }

    // Paper Color & Page Style Sheet (Samsung Notes Page Template Selector)
    if (showStyleSheet) {
        AlertDialog(
            onDismissRequest = { showStyleSheet = false },
            title = { Text("Note Paper & Grid Style", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("COVER / PAPER COLOR", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        NoteColorTag.entries.forEach { colorOption ->
                            val selected = state.colorTag == colorOption
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorOption.hex))
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) Emerald400 else Slate700,
                                        shape = CircleShape
                                    )
                                    .clickable { delegate.updateEditor { it.copy(colorTag = colorOption) } }
                            )
                        }
                    }
                    Text("PAGE TEMPLATE", style = MaterialTheme.typography.labelSmall, color = Cyan400)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NotePageStyle.entries.forEach { style ->
                            FilterChip(
                                selected = state.pageStyle == style,
                                onClick = { delegate.updateEditor { it.copy(pageStyle = style) } },
                                label = { Text(style.label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showStyleSheet = false }) { Text("Done") }
            }
        )
    }
}

private fun renderSamsungMarkdown(source: String, isLightPaper: Boolean): AnnotatedString = buildAnnotatedString {
    val h1Color = if (isLightPaper) Color(0xFF047857) else Emerald400
    val h2Color = if (isLightPaper) Color(0xFF0369A1) else Cyan400
    val quoteColor = if (isLightPaper) Color(0xFFB45309) else Amber400
    val highlightBg = if (isLightPaper) Color(0xFFFDE047) else Color(0xFF854D0E)
    val lines = source.lines()
    lines.forEachIndexed { idx, line ->
        when {
            line.trim() == "---" -> {
                pushStyle(SpanStyle(color = Color.Gray))
                append("────────────────────")
                pop()
            }
            line.startsWith("# ") -> {
                pushStyle(SpanStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = h1Color))
                append(line.removePrefix("# "))
                pop()
            }
            line.startsWith("## ") -> {
                pushStyle(SpanStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = h2Color))
                append(line.removePrefix("## "))
                pop()
            }
            line.startsWith("> ") -> {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic, color = quoteColor))
                append("│ ${line.removePrefix("> ")}")
                pop()
            }
            line.startsWith("- ") || line.startsWith("* ") -> {
                append("  • ")
                appendSamsungInlineMarkdown(line.drop(2), h2Color, highlightBg)
            }
            else -> appendSamsungInlineMarkdown(line, h2Color, highlightBg)
        }
        if (idx < lines.lastIndex) append('\n')
    }
}

private fun AnnotatedString.Builder.appendSamsungInlineMarkdown(line: String, codeColor: Color, highlightBg: Color) {
    var i = 0
    while (i < line.length) {
        if (line.startsWith("**", i)) {
            val end = line.indexOf("**", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                append(line.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }
        if (line.startsWith("~~", i)) {
            val end = line.indexOf("~~", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                append(line.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }
        if (line.startsWith("==", i)) {
            val end = line.indexOf("==", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(background = highlightBg))
                append(line.substring(i + 2, end))
                pop()
                i = end + 2
                continue
            }
        }
        if (line[i] == '`') {
            val end = line.indexOf('`', i + 1)
            if (end > i + 1) {
                pushStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = codeColor))
                append(line.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }
        if (line[i] == '_') {
            val end = line.indexOf('_', i + 1)
            if (end > i + 1) {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(line.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }
        append(line[i])
        i++
    }
}
