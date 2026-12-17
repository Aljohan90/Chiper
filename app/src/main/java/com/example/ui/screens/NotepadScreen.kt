package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.NoteType
import com.example.ui.NoteSortOrder
import com.example.ui.NoteTemplate
import com.example.ui.NotepadDelegate
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.Emerald500
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate900

private val notepadFolders = listOf("All", "Starred", "General", "Passwords", "Work", "Finance", "Journal", "Trash")

@Composable
fun NotepadScreen(
    delegate: NotepadDelegate,
    onCopySecret: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val notes by delegate.notes.collectAsStateWithLifecycle()
    val searchQuery by delegate.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by delegate.selectedCategory.collectAsStateWithLifecycle()
    val selectedType by delegate.selectedTypeFilter.collectAsStateWithLifecycle()
    val isGridView by delegate.isGridView.collectAsStateWithLifecycle()
    val sortOrder by delegate.sortOrder.collectAsStateWithLifecycle()
    val selectedIds by delegate.selectedNoteIds.collectAsStateWithLifecycle()
    val editorState by delegate.editorState.collectAsStateWithLifecycle()
    val unlockTarget by delegate.unlockPromptNote.collectAsStateWithLifecycle()
    val unlockError by delegate.unlockError.collectAsStateWithLifecycle()

    var fabMenuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var showTemplatesDialog by remember { mutableStateOf(false) }

    if (editorState.isEditorOpen) {
        NotepadEditorDialog(
            state = editorState,
            delegate = delegate,
            onCopySecret = onCopySecret
        )
        return
    }

    val isSelectionMode = selectedIds.isNotEmpty()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 780.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isSelectionMode) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Emerald500.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, Emerald400.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = delegate::clearSelection) {
                                Icon(Icons.Default.Close, contentDescription = "Clear selection")
                            }
                            Text("${selectedIds.size} selected", fontWeight = FontWeight.Bold)
                        }
                        Row {
                            IconButton(onClick = { delegate.bulkPinSelected(true) }) {
                                Icon(Icons.Default.PushPin, contentDescription = "Pin selected", tint = Emerald400)
                            }
                            IconButton(onClick = delegate::bulkTrashSelected) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = "Trash selected", tint = Rose500)
                            }
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedCategory == "Trash") "Recycle Bin" else "Encrypted Notes",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${notes.size} encrypted item(s) • Canvas, Markdown, Checklists & Passwords",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                fabMenuOpen = false
                                delegate.openNewNote(NoteType.MARKDOWN)
                            },
                            modifier = Modifier.testTag("notepad_header_plus_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Create note", tint = Emerald400)
                        }
                        IconButton(
                            onClick = delegate::toggleGridView,
                            modifier = Modifier.testTag("notepad_toggle_grid_button")
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.Default.ViewAgenda else Icons.Default.GridView,
                                contentDescription = if (isGridView) "Switch to List" else "Switch to Grid"
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { sortMenuOpen = true },
                                modifier = Modifier.testTag("notepad_sort_button")
                            ) {
                                Icon(Icons.Default.Sort, contentDescription = "Sort notes")
                            }
                            DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                                NoteSortOrder.entries.forEach { order ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (order == sortOrder) "✓ ${order.label}" else order.label,
                                                fontWeight = if (order == sortOrder) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            delegate.setSortOrder(order)
                                            sortMenuOpen = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = delegate::onSearchChanged,
                placeholder = { Text("Search notes, checklists, #tags, passwords...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { delegate.onSearchChanged("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("notepad_search_input")
            )

            // Notebook Folders Row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                notepadFolders.forEach { folder ->
                    FilterChip(
                        selected = selectedCategory == folder,
                        onClick = { delegate.onCategorySelected(folder) },
                        label = { Text(folder) }
                    )
                }
            }

            // Note Type Chips + Empty Trash Action
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = selectedType == null,
                    onClick = { delegate.onTypeFilterSelected(null) },
                    label = { Text("All Types") }
                )
                NoteType.entries.forEach { t ->
                    FilterChip(
                        selected = selectedType == t,
                        onClick = { delegate.onTypeFilterSelected(t) },
                        label = { Text(t.label) }
                    )
                }
                if (selectedCategory == "Trash" && notes.isNotEmpty()) {
                    OutlinedButton(onClick = delegate::emptyTrash) {
                        Text("Empty Trash", color = Rose500, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (notes.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(68.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = Emerald400, modifier = Modifier.size(34.dp))
                        }
                        Text(
                            text = if (selectedCategory == "Trash") "Trash is Empty" else "Create Your First Encrypted Note",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (selectedCategory == "Trash") {
                                "Deleted notes stay here safely until you permanently shred them."
                            } else {
                                "Tap + to write rich Markdown, sketch diagrams on ruled/grid paper, check off tasks, or store passwords."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (selectedCategory != "Trash") {
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { delegate.openNewNote(NoteType.MARKDOWN) },
                                colors = ButtonDefaults.buttonColors(containerColor = Emerald500, contentColor = Color.Black),
                                modifier = Modifier.height(48.dp).testTag("notepad_empty_create_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New Note", fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = { showTemplatesDialog = true }) {
                                Text("Browse Samsung-Style Templates", color = Cyan400)
                            }
                        }
                    }
                }
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(notes, key = { it.entity.id }) { noteView ->
                        NotepadItemCard(
                            noteView = noteView,
                            isGridMode = true,
                            isSelectionMode = isSelectionMode,
                            isSelected = noteView.entity.id in selectedIds,
                            onOpen = {
                                if (isSelectionMode) delegate.toggleSelection(noteView.entity.id)
                                else delegate.openExistingNote(noteView)
                            },
                            onLongPress = { delegate.toggleSelection(noteView.entity.id) },
                            onTogglePin = { delegate.togglePinNote(noteView) },
                            onToggleStar = { delegate.toggleStarNote(noteView) },
                            onToggleChecklistItem = { itemId -> delegate.toggleChecklistInListView(noteView, itemId) },
                            onCopySecret = onCopySecret,
                            onTrashOrDelete = { delegate.deleteNote(noteView) },
                            onRestore = { delegate.restoreFromTrash(noteView) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentPadding = PaddingValues(bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(notes, key = { it.entity.id }) { noteView ->
                        NotepadItemCard(
                            noteView = noteView,
                            isGridMode = false,
                            isSelectionMode = isSelectionMode,
                            isSelected = noteView.entity.id in selectedIds,
                            onOpen = {
                                if (isSelectionMode) delegate.toggleSelection(noteView.entity.id)
                                else delegate.openExistingNote(noteView)
                            },
                            onLongPress = { delegate.toggleSelection(noteView.entity.id) },
                            onTogglePin = { delegate.togglePinNote(noteView) },
                            onToggleStar = { delegate.toggleStarNote(noteView) },
                            onToggleChecklistItem = { itemId -> delegate.toggleChecklistInListView(noteView, itemId) },
                            onCopySecret = onCopySecret,
                            onTrashOrDelete = { delegate.deleteNote(noteView) },
                            onRestore = { delegate.restoreFromTrash(noteView) }
                        )
                    }
                }
            }
        }

        // Scrim when FAB speed-dial is open
        if (fabMenuOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable { fabMenuOpen = false }
            )
        }

        // Bottom-Right '+' Floating Action Button + Speed Dial (Samsung Notes Iconic UX)
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
        ) {
            AnimatedVisibility(
                visible = fabMenuOpen,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SpeedDialRow(
                        label = "Templates",
                        icon = Icons.Default.Description,
                        accent = Slate50,
                        testTag = "notepad_fab_templates",
                        onClick = {
                            fabMenuOpen = false
                            showTemplatesDialog = true
                        }
                    )
                    SpeedDialRow(
                        label = "Password Entry",
                        icon = Icons.Default.Key,
                        accent = Amber400,
                        testTag = "notepad_fab_password",
                        onClick = {
                            fabMenuOpen = false
                            delegate.openNewNote(NoteType.PASSWORD)
                        }
                    )
                    SpeedDialRow(
                        label = "Handwriting Sketch",
                        icon = Icons.Default.Draw,
                        accent = Color(0xFFA78BFA),
                        testTag = "notepad_fab_sketch",
                        onClick = {
                            fabMenuOpen = false
                            delegate.openNewNote(NoteType.SKETCH)
                        }
                    )
                    SpeedDialRow(
                        label = "Checklist",
                        icon = Icons.Default.CheckBox,
                        accent = Cyan400,
                        testTag = "notepad_fab_checklist",
                        onClick = {
                            fabMenuOpen = false
                            delegate.openNewNote(NoteType.CHECKLIST)
                        }
                    )
                    SpeedDialRow(
                        label = "Rich Note",
                        icon = Icons.Default.EditNote,
                        accent = Emerald400,
                        testTag = "notepad_fab_rich_note",
                        onClick = {
                            fabMenuOpen = false
                            delegate.openNewNote(NoteType.MARKDOWN)
                        }
                    )
                }
            }

            FloatingActionButton(
                onClick = { fabMenuOpen = !fabMenuOpen },
                containerColor = Emerald500,
                contentColor = Color.Black,
                shape = CircleShape,
                modifier = Modifier.size(60.dp).testTag("notepad_fab_add")
            ) {
                Icon(
                    imageVector = if (fabMenuOpen) Icons.Default.Close else Icons.Default.Add,
                    contentDescription = "Create note",
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }

    if (showTemplatesDialog) {
        AlertDialog(
            onDismissRequest = { showTemplatesDialog = false },
            title = { Text("Note Templates", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoteTemplate.entries.forEach { tpl ->
                        Surface(
                            onClick = {
                                showTemplatesDialog = false
                                delegate.openFromTemplate(tpl)
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Slate900,
                            border = BorderStroke(1.dp, Color(tpl.colorTag.hex).copy(alpha = 0.8f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(tpl.title, fontWeight = FontWeight.Bold, color = Slate50)
                                Text(
                                    "${tpl.noteType.label} • ${tpl.pageStyle.label} • ${tpl.category}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = Emerald400
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTemplatesDialog = false }) { Text("Close") }
            }
        )
    }

    unlockTarget?.let { locked ->
        var passInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = delegate::dismissUnlockPrompt,
            title = { Text("Unlock '${locked.title}'", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This note is doubly locked with a custom Argon2id passphrase.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = passInput,
                        onValueChange = { passInput = it },
                        label = { Text("Note Lock Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("locked_note_pass_input")
                    )
                    unlockError?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = Rose500)
                    }
                }
            },
            confirmButton = {
                Button(onClick = { delegate.unlockAndOpenLockedNote(passInput) }) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(onClick = delegate::dismissUnlockPrompt) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SpeedDialRow(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Slate900,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
            onClick = onClick
        ) {
            Text(
                text = label,
                color = Slate50,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
            )
        }
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = Slate900,
            contentColor = accent,
            shape = CircleShape,
            modifier = Modifier.size(48.dp).testTag(testTag)
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
        }
    }
}
