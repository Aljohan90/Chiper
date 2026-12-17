package com.example.ui

import android.app.Application
import android.net.Uri
import com.example.crypto.BreachCheckResult
import com.example.crypto.CipherMode
import com.example.crypto.CryptoEngine
import com.example.crypto.FileCryptoEngine
import com.example.crypto.KdfType
import com.example.crypto.OfflineBreachChecker
import com.example.crypto.PassphraseGenerator
import com.example.crypto.SecureMemory
import com.example.data.NoteColorTag
import com.example.data.NotePageStyle
import com.example.data.NoteType
import com.example.data.SecureNoteEntity
import com.example.data.VaultRepository
import com.example.security.NotepadCryptoHelper
import com.example.ui.components.SketchSerializer
import com.example.ui.components.SketchStroke
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.hypot

data class ChecklistItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val checked: Boolean = false
)

data class PasswordCredential(
    val site: String = "",
    val username: String = "",
    val password: String = "",
    val url: String = "",
    val notes: String = ""
)

data class NoteAttachment(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String = "",
    val encryptedFilePath: String = "",
    val sizeBytes: Long = 0L
)

enum class NoteSortOrder(val label: String) {
    UPDATED_DESC("Last Modified"),
    CREATED_DESC("Date Created"),
    TITLE_ASC("Title A–Z")
}

enum class NoteTemplate(
    val title: String,
    val noteType: NoteType,
    val category: String,
    val colorTag: NoteColorTag,
    val pageStyle: NotePageStyle,
    val body: String,
    val checklist: List<ChecklistItem> = emptyList()
) {
    MEETING_NOTES(
        title = "Meeting Briefing",
        noteType = NoteType.MARKDOWN,
        category = "Work",
        colorTag = NoteColorTag.CYAN,
        pageStyle = NotePageStyle.RULED,
        body = "# Meeting Briefing\n**Date:** \n**Attendees:** \n\n## Agenda\n- \n\n## Action Items\n- "
    ),
    DAILY_JOURNAL(
        title = "Private Journal Entry",
        noteType = NoteType.MARKDOWN,
        category = "Journal",
        colorTag = NoteColorTag.PAPER,
        pageStyle = NotePageStyle.RULED,
        body = "# Daily Reflection\n> Capture thoughts securely off-grid.\n\n## Key Moments\n- \n\n## Tomorrow's Priority\n- "
    ),
    GO_BAG_CHECKLIST(
        title = "Field Readiness Checklist",
        noteType = NoteType.CHECKLIST,
        category = "General",
        colorTag = NoteColorTag.EMERALD,
        pageStyle = NotePageStyle.DOTS,
        body = "",
        checklist = listOf(
            ChecklistItem(text = "Verify encrypted backups"),
            ChecklistItem(text = "Hardware FIDO2 security key packed"),
            ChecklistItem(text = "Clean metadata on outgoing files")
        )
    ),
    WHITEBOARD_SKETCH(
        title = "Architecture Sketch",
        noteType = NoteType.SKETCH,
        category = "Work",
        colorTag = NoteColorTag.INDIGO,
        pageStyle = NotePageStyle.GRID,
        body = ""
    )
}

data class DecryptedNoteView(
    val entity: SecureNoteEntity,
    val decryptedBody: String,
    val checklistItems: List<ChecklistItem>,
    val sketchStrokes: List<SketchStroke>,
    val credential: PasswordCredential?,
    val attachments: List<NoteAttachment>
)

data class NotepadEditorState(
    val editingId: Long = 0L,
    val existingCreatedAt: Long = 0L,
    val isEditorOpen: Boolean = false,
    val isReadingMode: Boolean = false,
    val isSaving: Boolean = false,
    val title: String = "",
    val noteType: NoteType = NoteType.MARKDOWN,
    val category: String = "General",
    val tags: String = "",
    val colorTag: NoteColorTag = NoteColorTag.DEFAULT,
    val pageStyle: NotePageStyle = NotePageStyle.PLAIN,
    val isPinned: Boolean = false,
    val isStarred: Boolean = false,
    val markdownBody: String = "",
    val textUndoStack: List<String> = emptyList(),
    val textRedoStack: List<String> = emptyList(),
    val showSketchPadInTextNote: Boolean = false,
    val sketchStrokes: List<SketchStroke> = emptyList(),
    val sketchRedoStack: List<SketchStroke> = emptyList(),
    val checklistItems: List<ChecklistItem> = listOf(ChecklistItem(text = "")),
    val credential: PasswordCredential = PasswordCredential(),
    val credentialBreachResult: BreachCheckResult? = null,
    val attachments: List<NoteAttachment> = emptyList(),
    val lockWithPassphrase: Boolean = false,
    val customLockPassphrase: String = "",
    val error: String? = null
)

class NotepadDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: VaultRepository,
    private val onStatus: (String) -> Unit
) {
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow("All")
    val selectedCategory: StateFlow<String> = _selectedCategory.asStateFlow()

    private val _selectedTypeFilter = MutableStateFlow<NoteType?>(null)
    val selectedTypeFilter: StateFlow<NoteType?> = _selectedTypeFilter.asStateFlow()

    private val _isGridView = MutableStateFlow(true)
    val isGridView: StateFlow<Boolean> = _isGridView.asStateFlow()

    private val _sortOrder = MutableStateFlow(NoteSortOrder.UPDATED_DESC)
    val sortOrder: StateFlow<NoteSortOrder> = _sortOrder.asStateFlow()

    private val _selectedNoteIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedNoteIds: StateFlow<Set<Long>> = _selectedNoteIds.asStateFlow()

    private val _editorState = MutableStateFlow(NotepadEditorState())
    val editorState: StateFlow<NotepadEditorState> = _editorState.asStateFlow()

    private val _unlockPromptNote = MutableStateFlow<SecureNoteEntity?>(null)
    val unlockPromptNote: StateFlow<SecureNoteEntity?> = _unlockPromptNote.asStateFlow()

    private val _unlockError = MutableStateFlow<String?>(null)
    val unlockError: StateFlow<String?> = _unlockError.asStateFlow()

    val notes: StateFlow<List<DecryptedNoteView>> = combine(
        repository.allNotes,
        _searchQuery,
        _selectedCategory,
        _selectedTypeFilter,
        _sortOrder
    ) { entities, query, category, typeFilter, sort ->
        val q = query.trim().lowercase()
        val mapped = entities.mapNotNull { entity ->
            val inTrashCategory = category == "Trash"
            if (inTrashCategory && !entity.isTrashed) return@mapNotNull null
            if (!inTrashCategory && entity.isTrashed) return@mapNotNull null
            if (category == "Starred" && !entity.isStarred) return@mapNotNull null
            if (category !in setOf("All", "Starred", "Trash") && !entity.category.equals(category, ignoreCase = true)) {
                return@mapNotNull null
            }

            val type = runCatching { NoteType.valueOf(entity.noteType) }.getOrDefault(NoteType.MARKDOWN)
            if (typeFilter != null && type != typeFilter) return@mapNotNull null

            val attachments = decodeAttachments(entity.encryptedAttachmentsJson)
            if (entity.isLockedWithPassphrase) {
                if (q.isNotEmpty() && !entity.title.lowercase().contains(q) && !entity.tags.lowercase().contains(q)) {
                    return@mapNotNull null
                }
                return@mapNotNull DecryptedNoteView(
                    entity = entity,
                    decryptedBody = "",
                    checklistItems = emptyList(),
                    sketchStrokes = emptyList(),
                    credential = null,
                    attachments = attachments
                )
            }

            val body = runCatching {
                NotepadCryptoHelper.decryptText(application, entity.encryptedBody)
            }.getOrDefault("")
            val sketchRaw = runCatching {
                if (entity.sketchJson.isNotEmpty()) NotepadCryptoHelper.decryptText(application, entity.sketchJson) else ""
            }.getOrDefault("")

            val checklist = if (type == NoteType.CHECKLIST) decodeChecklist(body) else emptyList()
            val strokes = when {
                type == NoteType.SKETCH -> SketchSerializer.decode(body)
                sketchRaw.isNotEmpty() -> SketchSerializer.decode(sketchRaw)
                else -> emptyList()
            }
            val cred = if (type == NoteType.PASSWORD) decodeCredential(body) else null

            val matchesSearch = q.isEmpty() ||
                entity.title.lowercase().contains(q) ||
                entity.tags.lowercase().contains(q) ||
                body.lowercase().contains(q) ||
                checklist.any { it.text.lowercase().contains(q) } ||
                (cred?.site?.lowercase()?.contains(q) == true) ||
                (cred?.username?.lowercase()?.contains(q) == true)

            if (!matchesSearch) return@mapNotNull null

            DecryptedNoteView(
                entity = entity,
                decryptedBody = if (type == NoteType.SKETCH) "" else body,
                checklistItems = checklist,
                sketchStrokes = strokes,
                credential = cred,
                attachments = attachments
            )
        }

        val comparator = when (sort) {
            NoteSortOrder.UPDATED_DESC -> compareByDescending<DecryptedNoteView> { it.entity.isPinned }.thenByDescending { it.entity.updatedAt }
            NoteSortOrder.CREATED_DESC -> compareByDescending<DecryptedNoteView> { it.entity.isPinned }.thenByDescending { it.entity.createdAt }
            NoteSortOrder.TITLE_ASC -> compareByDescending<DecryptedNoteView> { it.entity.isPinned }.thenBy { it.entity.title.lowercase() }
        }
        mapped.sortedWith(comparator)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun onSearchChanged(q: String) {
        _searchQuery.value = q
    }

    fun onCategorySelected(category: String) {
        _selectedCategory.value = category
        _selectedNoteIds.value = emptySet()
    }

    fun onTypeFilterSelected(type: NoteType?) {
        _selectedTypeFilter.value = type
    }

    fun toggleGridView() {
        _isGridView.value = !_isGridView.value
    }

    fun setSortOrder(order: NoteSortOrder) {
        _sortOrder.value = order
    }

    fun toggleSelection(noteId: Long) {
        _selectedNoteIds.update { set ->
            if (noteId in set) set - noteId else set + noteId
        }
    }

    fun clearSelection() {
        _selectedNoteIds.value = emptySet()
    }

    fun bulkTrashSelected() {
        val ids = _selectedNoteIds.value.toList()
        if (ids.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) {
                ids.forEach { repository.setNoteTrashed(it, true) }
            }
            _selectedNoteIds.value = emptySet()
            onStatus("Moved ${ids.size} note(s) to Trash.")
        }
    }

    fun bulkPinSelected(pin: Boolean) {
        val ids = _selectedNoteIds.value
        val targets = notes.value.filter { it.entity.id in ids }
        if (targets.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) {
                targets.forEach {
                    repository.upsertNote(it.entity.copy(isPinned = pin, updatedAt = System.currentTimeMillis()))
                }
            }
            _selectedNoteIds.value = emptySet()
            onStatus(if (pin) "Pinned ${targets.size} note(s)." else "Unpinned ${targets.size} note(s).")
        }
    }

    fun openNewNote(defaultType: NoteType = NoteType.MARKDOWN) {
        val defaultCategory = when {
            _selectedCategory.value !in setOf("All", "Starred", "Trash") -> _selectedCategory.value
            defaultType == NoteType.PASSWORD -> "Passwords"
            else -> "General"
        }
        _editorState.value = NotepadEditorState(
            isEditorOpen = true,
            isReadingMode = false,
            noteType = defaultType,
            category = defaultCategory,
            colorTag = when (defaultType) {
                NoteType.SKETCH -> NoteColorTag.INDIGO
                NoteType.CHECKLIST -> NoteColorTag.EMERALD
                NoteType.PASSWORD -> NoteColorTag.AMBER
                NoteType.MARKDOWN -> NoteColorTag.DEFAULT
            },
            pageStyle = when (defaultType) {
                NoteType.SKETCH -> NotePageStyle.GRID
                NoteType.CHECKLIST -> NotePageStyle.DOTS
                else -> NotePageStyle.PLAIN
            }
        )
    }

    fun openFromTemplate(template: NoteTemplate) {
        _editorState.value = NotepadEditorState(
            isEditorOpen = true,
            isReadingMode = false,
            title = template.title,
            noteType = template.noteType,
            category = template.category,
            colorTag = template.colorTag,
            pageStyle = template.pageStyle,
            markdownBody = template.body,
            checklistItems = template.checklist.ifEmpty { listOf(ChecklistItem(text = "")) }
        )
    }

    fun openExistingNote(noteView: DecryptedNoteView) {
        val entity = noteView.entity
        if (entity.isTrashed) {
            onStatus("Restore note from Trash before editing.")
            return
        }
        if (entity.isLockedWithPassphrase) {
            _unlockError.value = null
            _unlockPromptNote.value = entity
            return
        }
        val type = runCatching { NoteType.valueOf(entity.noteType) }.getOrDefault(NoteType.MARKDOWN)
        val breach = noteView.credential?.password?.takeIf { it.isNotEmpty() }?.let {
            OfflineBreachChecker.checkString(it, application)
        }
        _editorState.value = NotepadEditorState(
            editingId = entity.id,
            existingCreatedAt = entity.createdAt,
            isEditorOpen = true,
            isReadingMode = type == NoteType.MARKDOWN && noteView.decryptedBody.isNotBlank(),
            title = entity.title,
            noteType = type,
            category = entity.category,
            tags = entity.tags,
            colorTag = NoteColorTag.fromKey(entity.colorTag),
            pageStyle = NotePageStyle.fromKey(entity.pageStyle),
            isPinned = entity.isPinned,
            isStarred = entity.isStarred,
            markdownBody = if (type == NoteType.MARKDOWN) noteView.decryptedBody else "",
            showSketchPadInTextNote = type == NoteType.MARKDOWN && noteView.sketchStrokes.isNotEmpty(),
            sketchStrokes = noteView.sketchStrokes,
            checklistItems = noteView.checklistItems.ifEmpty { listOf(ChecklistItem(text = "")) },
            credential = noteView.credential ?: PasswordCredential(),
            credentialBreachResult = breach,
            attachments = noteView.attachments,
            lockWithPassphrase = false,
            customLockPassphrase = ""
        )
    }

    fun unlockAndOpenLockedNote(passphrase: String) {
        val target = _unlockPromptNote.value ?: return
        if (passphrase.isEmpty()) {
            _unlockError.value = "Enter note lock passphrase."
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.Default) {
                val chars = passphrase.toCharArray()
                runCatching {
                    val outerPlain = NotepadCryptoHelper.decryptText(application, target.encryptedBody)
                    val inner = if (outerPlain.startsWith("EMPTY_LOCKED_SENTINEL")) "" else CryptoEngine.decryptDetailed(outerPlain, chars).plaintext
                    val sketchPlain = if (target.sketchJson.isNotEmpty()) {
                        val encSketch = NotepadCryptoHelper.decryptText(application, target.sketchJson)
                        runCatching { CryptoEngine.decryptDetailed(encSketch, chars).plaintext }.getOrDefault("")
                    } else ""
                    Pair(inner, sketchPlain)
                }.also {
                    SecureMemory.zeroizeChars(chars)
                }
            }
            result.onSuccess { (decrypted, sketchDecrypted) ->
                val type = runCatching { NoteType.valueOf(target.noteType) }.getOrDefault(NoteType.MARKDOWN)
                val attachments = decodeAttachments(target.encryptedAttachmentsJson)
                val checklist = if (type == NoteType.CHECKLIST) decodeChecklist(decrypted) else emptyList()
                val strokes = when {
                    type == NoteType.SKETCH -> SketchSerializer.decode(decrypted)
                    sketchDecrypted.isNotEmpty() -> SketchSerializer.decode(sketchDecrypted)
                    else -> emptyList()
                }
                val cred = if (type == NoteType.PASSWORD) decodeCredential(decrypted) else null
                _unlockPromptNote.value = null
                _unlockError.value = null
                _editorState.value = NotepadEditorState(
                    editingId = target.id,
                    existingCreatedAt = target.createdAt,
                    isEditorOpen = true,
                    isReadingMode = false,
                    title = target.title,
                    noteType = type,
                    category = target.category,
                    tags = target.tags,
                    colorTag = NoteColorTag.fromKey(target.colorTag),
                    pageStyle = NotePageStyle.fromKey(target.pageStyle),
                    isPinned = target.isPinned,
                    isStarred = target.isStarred,
                    markdownBody = if (type == NoteType.MARKDOWN) decrypted else "",
                    showSketchPadInTextNote = type == NoteType.MARKDOWN && strokes.isNotEmpty(),
                    sketchStrokes = strokes,
                    checklistItems = checklist.ifEmpty { listOf(ChecklistItem(text = "")) },
                    credential = cred ?: PasswordCredential(),
                    attachments = attachments,
                    lockWithPassphrase = true,
                    customLockPassphrase = passphrase
                )
            }.onFailure {
                _unlockError.value = "Wrong passphrase for locked note."
            }
        }
    }

    fun dismissUnlockPrompt() {
        _unlockPromptNote.value = null
        _unlockError.value = null
    }

    fun updateEditor(transform: (NotepadEditorState) -> NotepadEditorState) {
        _editorState.update { current ->
            val updated = transform(current)
            if (updated.noteType == NoteType.PASSWORD && updated.credential.password != current.credential.password) {
                val breach = if (updated.credential.password.isEmpty()) null
                else OfflineBreachChecker.checkString(updated.credential.password, application)
                updated.copy(credentialBreachResult = breach, error = null)
            } else {
                updated.copy(error = null)
            }
        }
    }

    fun updateMarkdownBodyWithUndo(newBody: String) {
        _editorState.update { st ->
            if (newBody == st.markdownBody) return@update st
            val nextUndo = (st.textUndoStack + st.markdownBody).takeLast(35)
            st.copy(
                markdownBody = newBody,
                textUndoStack = nextUndo,
                textRedoStack = emptyList(),
                error = null
            )
        }
    }

    fun undoText() {
        _editorState.update { st ->
            if (st.textUndoStack.isEmpty()) return@update st
            val prev = st.textUndoStack.last()
            st.copy(
                markdownBody = prev,
                textUndoStack = st.textUndoStack.dropLast(1),
                textRedoStack = st.textRedoStack + st.markdownBody
            )
        }
    }

    fun redoText() {
        _editorState.update { st ->
            if (st.textRedoStack.isEmpty()) return@update st
            val next = st.textRedoStack.last()
            st.copy(
                markdownBody = next,
                textUndoStack = st.textUndoStack + st.markdownBody,
                textRedoStack = st.textRedoStack.dropLast(1)
            )
        }
    }

    fun addSketchStroke(stroke: SketchStroke) {
        _editorState.update { st ->
            st.copy(sketchStrokes = st.sketchStrokes + stroke, sketchRedoStack = emptyList(), error = null)
        }
    }

    fun eraseSketchNearPoint(nx: Float, ny: Float) {
        _editorState.update { st ->
            val remaining = st.sketchStrokes.filterNot { stroke ->
                stroke.points.any { pt -> hypot((pt.x - nx).toDouble(), (pt.y - ny).toDouble()) < 0.045 }
            }
            if (remaining.size == st.sketchStrokes.size) st else st.copy(sketchStrokes = remaining)
        }
    }

    fun undoSketch() {
        _editorState.update { st ->
            if (st.sketchStrokes.isEmpty()) return@update st
            st.copy(
                sketchStrokes = st.sketchStrokes.dropLast(1),
                sketchRedoStack = st.sketchRedoStack + st.sketchStrokes.last()
            )
        }
    }

    fun redoSketch() {
        _editorState.update { st ->
            if (st.sketchRedoStack.isEmpty()) return@update st
            st.copy(
                sketchStrokes = st.sketchStrokes + st.sketchRedoStack.last(),
                sketchRedoStack = st.sketchRedoStack.dropLast(1)
            )
        }
    }

    fun clearSketch() {
        _editorState.update { st ->
            st.copy(sketchStrokes = emptyList(), sketchRedoStack = emptyList())
        }
    }

    fun generateStrongPasswordForCredential() {
        val pwd = PassphraseGenerator.generateComplexKey(22, includeSymbols = true)
        updateEditor {
            it.copy(credential = it.credential.copy(password = pwd))
        }
    }

    fun addChecklistItem() {
        updateEditor {
            it.copy(checklistItems = it.checklistItems + ChecklistItem(text = ""))
        }
    }

    fun updateChecklistItem(id: String, text: String? = null, checked: Boolean? = null) {
        updateEditor { state ->
            state.copy(
                checklistItems = state.checklistItems.map { item ->
                    if (item.id == id) {
                        item.copy(
                            text = text ?: item.text,
                            checked = checked ?: item.checked
                        )
                    } else item
                }
            )
        }
    }

    fun moveChecklistItem(id: String, delta: Int) {
        updateEditor { state ->
            val list = state.checklistItems.toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val newIdx = (idx + delta).coerceIn(0, list.lastIndex)
                if (idx != newIdx) {
                    val item = list.removeAt(idx)
                    list.add(newIdx, item)
                    state.copy(checklistItems = list)
                } else state
            } else state
        }
    }

    fun removeChecklistItem(id: String) {
        updateEditor { state ->
            val next = state.checklistItems.filterNot { it.id == id }
            state.copy(checklistItems = next.ifEmpty { listOf(ChecklistItem(text = "")) })
        }
    }

    fun clearCompletedChecklistItems() {
        updateEditor { state ->
            val remaining = state.checklistItems.filterNot { it.checked }
            state.copy(checklistItems = remaining.ifEmpty { listOf(ChecklistItem(text = "")) })
        }
    }

    fun toggleChecklistInListView(noteView: DecryptedNoteView, itemId: String) {
        val updatedItems = noteView.checklistItems.map {
            if (it.id == itemId) it.copy(checked = !it.checked) else it
        }
        scope.launch {
            withContext(Dispatchers.IO) {
                val bodyJson = encodeChecklist(updatedItems)
                val encrypted = NotepadCryptoHelper.encryptText(application, bodyJson)
                repository.upsertNote(
                    noteView.entity.copy(
                        encryptedBody = encrypted,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun togglePinNote(noteView: DecryptedNoteView) {
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.upsertNote(
                    noteView.entity.copy(
                        isPinned = !noteView.entity.isPinned,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun toggleStarNote(noteView: DecryptedNoteView) {
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.setNoteStarred(noteView.entity.id, !noteView.entity.isStarred)
            }
        }
    }

    fun moveToTrash(noteView: DecryptedNoteView) {
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.setNoteTrashed(noteView.entity.id, true)
            }
            onStatus("Moved '${noteView.entity.title}' to Trash.")
        }
    }

    fun restoreFromTrash(noteView: DecryptedNoteView) {
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.setNoteTrashed(noteView.entity.id, false)
            }
            onStatus("Restored '${noteView.entity.title}'.")
        }
    }

    fun emptyTrash() {
        scope.launch {
            withContext(Dispatchers.IO) {
                repository.allNotes.let { /* cleanup attachments on currently listed trashed notes */ }
                notes.value.filter { it.entity.isTrashed }.forEach { nv ->
                    nv.attachments.forEach { att -> runCatching { File(att.encryptedFilePath).delete() } }
                }
                repository.emptyNoteTrash()
            }
            onStatus("Trash emptied permanently.")
        }
    }

    fun attachEncryptedFile(uri: Uri) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = FileCryptoEngine.resolveDisplayName(application, uri)
                    val rawBytes = application.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Unable to read selected attachment.")
                    try {
                        val encryptedBlob = NotepadCryptoHelper.encryptBytes(application, rawBytes)
                        val attachDir = File(application.filesDir, "note_attachments").apply { mkdirs() }
                        val id = UUID.randomUUID().toString()
                        val outFile = File(attachDir, "$id.cvatt")
                        outFile.writeBytes(encryptedBlob)
                        NoteAttachment(
                            id = id,
                            fileName = fileName,
                            encryptedFilePath = outFile.absolutePath,
                            sizeBytes = rawBytes.size.toLong()
                        )
                    } finally {
                        SecureMemory.zeroize(rawBytes)
                    }
                }
            }
            result.onSuccess { attachment ->
                _editorState.update { it.copy(attachments = it.attachments + attachment) }
                onStatus("Encrypted attachment added: ${attachment.fileName}")
            }.onFailure { err ->
                onStatus("Attachment error: ${err.message}")
            }
        }
    }

    fun exportDecryptedAttachment(attachment: NoteAttachment, destUri: Uri) {
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val blob = File(attachment.encryptedFilePath).readBytes()
                    val plain = NotepadCryptoHelper.decryptBytes(application, blob)
                    try {
                        application.contentResolver.openOutputStream(destUri)?.use { out ->
                            out.write(plain)
                        } ?: error("Unable to open output stream.")
                    } finally {
                        SecureMemory.zeroize(plain)
                    }
                }
            }
            res.onSuccess { onStatus("Decrypted attachment exported: ${attachment.fileName}") }
                .onFailure { onStatus("Export failed: ${it.message}") }
        }
    }

    fun exportNoteMarkdownToUri(destUri: Uri) {
        val st = _editorState.value
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val content = buildString {
                        appendLine("# ${st.title.ifBlank { "Untitled Note" }}")
                        if (st.tags.isNotBlank()) appendLine("Tags: ${st.tags}")
                        appendLine()
                        when (st.noteType) {
                            NoteType.MARKDOWN -> append(st.markdownBody)
                            NoteType.CHECKLIST -> st.checklistItems.filter { it.text.isNotBlank() }.forEach {
                                appendLine("- [${if (it.checked) "x" else " "}] ${it.text}")
                            }
                            NoteType.SKETCH -> append("[Handwriting sketch (${st.sketchStrokes.size} strokes)]")
                            NoteType.PASSWORD -> append("Service: ${st.credential.site}\nUser: ${st.credential.username}\nURL: ${st.credential.url}")
                        }
                    }
                    application.contentResolver.openOutputStream(destUri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open export file.")
                }
            }
            res.onSuccess { onStatus("Note exported to Markdown file.") }
                .onFailure { onStatus("Export failed: ${it.message}") }
        }
    }

    fun removeAttachment(attachment: NoteAttachment) {
        runCatching { File(attachment.encryptedFilePath).delete() }
        _editorState.update { st ->
            st.copy(attachments = st.attachments.filterNot { it.id == attachment.id })
        }
    }

    fun hasMeaningfulContent(st: NotepadEditorState = _editorState.value): Boolean {
        return st.title.isNotBlank() ||
            st.markdownBody.isNotBlank() ||
            st.sketchStrokes.isNotEmpty() ||
            st.checklistItems.any { it.text.isNotBlank() } ||
            st.credential.site.isNotBlank() ||
            st.credential.username.isNotBlank() ||
            st.credential.password.isNotBlank() ||
            st.attachments.isNotEmpty()
    }

    fun handleEditorBack() {
        val st = _editorState.value
        if (st.isSaving) return
        // Samsung Notes UX: auto-save unlocked notes that have content when navigating back; discard empty new drafts
        if (hasMeaningfulContent(st) && !st.lockWithPassphrase) {
            saveCurrentNote(closeAfter = true)
        } else {
            zeroizeOpenEditor()
        }
    }

    fun saveCurrentNote(closeAfter: Boolean = true) {
        val st = _editorState.value
        if (st.isSaving) return

        val cleanedTitle = st.title.trim().ifBlank {
            when (st.noteType) {
                NoteType.PASSWORD -> st.credential.site.trim().ifBlank { "Saved Credential" }
                NoteType.CHECKLIST -> st.checklistItems.firstOrNull { it.text.isNotBlank() }?.text?.take(36) ?: "Checklist"
                NoteType.SKETCH -> "Handwriting Sketch"
                NoteType.MARKDOWN -> st.markdownBody.trim().lines().firstOrNull { it.isNotBlank() }
                    ?.removePrefix("#")?.trim()?.take(40)?.ifBlank { "Untitled Note" } ?: "Untitled Note"
            }
        }

        if (st.lockWithPassphrase && st.customLockPassphrase.length < 4) {
            _editorState.update { it.copy(error = "Locked notes require a passphrase of at least 4 characters.") }
            return
        }

        _editorState.update { it.copy(isSaving = true, error = null) }

        scope.launch {
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val sketchEncoded = SketchSerializer.encode(st.sketchStrokes)
                    val rawBody = when (st.noteType) {
                        NoteType.MARKDOWN -> st.markdownBody
                        NoteType.CHECKLIST -> encodeChecklist(st.checklistItems.filter { it.text.isNotBlank() })
                        NoteType.SKETCH -> sketchEncoded
                        NoteType.PASSWORD -> encodeCredential(st.credential)
                    }
                    val finalInner = if (st.lockWithPassphrase) {
                        val chars = st.customLockPassphrase.toCharArray()
                        try {
                            if (rawBody.isEmpty()) "EMPTY_LOCKED_SENTINEL"
                            else CryptoEngine.encrypt(rawBody, chars, CipherMode.AES_256_GCM, KdfType.ARGON2ID)
                        } finally {
                            SecureMemory.zeroizeChars(chars)
                        }
                    } else {
                        rawBody
                    }

                    val encryptedBody = NotepadCryptoHelper.encryptText(application, finalInner)
                    val extraSketchPlain = if (st.noteType != NoteType.SKETCH && sketchEncoded.isNotEmpty()) {
                        if (st.lockWithPassphrase) {
                            val chars = st.customLockPassphrase.toCharArray()
                            try {
                                CryptoEngine.encrypt(sketchEncoded, chars, CipherMode.AES_256_GCM, KdfType.ARGON2ID)
                            } finally {
                                SecureMemory.zeroizeChars(chars)
                            }
                        } else sketchEncoded
                    } else ""
                    val encryptedExtraSketch = if (extraSketchPlain.isNotEmpty()) {
                        NotepadCryptoHelper.encryptText(application, extraSketchPlain)
                    } else ""

                    val attachmentsJson = encodeAttachments(st.attachments)
                    val now = System.currentTimeMillis()
                    val createdTs = if (st.existingCreatedAt > 0L) st.existingCreatedAt else now

                    repository.upsertNote(
                        SecureNoteEntity(
                            id = st.editingId,
                            title = cleanedTitle,
                            noteType = st.noteType.name,
                            category = st.category.ifBlank { "General" },
                            tags = st.tags.trim(),
                            encryptedBody = encryptedBody,
                            encryptedAttachmentsJson = attachmentsJson,
                            isPinned = st.isPinned,
                            isLockedWithPassphrase = st.lockWithPassphrase,
                            updatedAt = now,
                            createdAt = createdTs,
                            colorTag = st.colorTag.name,
                            pageStyle = st.pageStyle.name,
                            isStarred = st.isStarred,
                            isTrashed = false,
                            trashedAt = null,
                            sketchJson = encryptedExtraSketch
                        )
                    )
                }
            }
            res.onSuccess { insertedId ->
                if (closeAfter) {
                    zeroizeOpenEditor()
                } else {
                    _editorState.update { it.copy(editingId = insertedId, isSaving = false, error = null) }
                }
                onStatus("Encrypted note saved: $cleanedTitle")
            }.onFailure { err ->
                _editorState.update {
                    it.copy(
                        isSaving = false,
                        error = err.message ?: "Failed to save note. Please retry."
                    )
                }
            }
        }
    }

    fun deleteNote(noteView: DecryptedNoteView) {
        if (!noteView.entity.isTrashed) {
            moveToTrash(noteView)
            return
        }
        scope.launch {
            withContext(Dispatchers.IO) {
                noteView.attachments.forEach { att ->
                    runCatching { File(att.encryptedFilePath).delete() }
                }
                repository.deleteNote(noteView.entity.id)
            }
            onStatus("Encrypted note permanently deleted.")
        }
    }

    fun zeroizeLockedOrClearTempSecretsOnly() {
        val st = _editorState.value
        if (!st.isEditorOpen) return
        if (st.lockWithPassphrase || st.noteType == NoteType.PASSWORD) {
            zeroizeOpenEditor()
        }
    }

    fun zeroizeOpenEditor() {
        _unlockPromptNote.value = null
        _unlockError.value = null
        _editorState.value = NotepadEditorState(isEditorOpen = false)
    }

    private fun encodeChecklist(items: List<ChecklistItem>): String {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("text", item.text)
                put("checked", item.checked)
            })
        }
        return arr.toString()
    }

    private fun decodeChecklist(raw: String): List<ChecklistItem> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { idx ->
            val o = arr.getJSONObject(idx)
            ChecklistItem(
                id = o.optString("id", UUID.randomUUID().toString()),
                text = o.optString("text", ""),
                checked = o.optBoolean("checked", false)
            )
        }
    }.getOrDefault(emptyList())

    private fun encodeCredential(c: PasswordCredential): String = JSONObject().apply {
        put("site", c.site)
        put("username", c.username)
        put("password", c.password)
        put("url", c.url)
        put("notes", c.notes)
    }.toString()

    private fun decodeCredential(raw: String): PasswordCredential? = runCatching {
        val o = JSONObject(raw)
        PasswordCredential(
            site = o.optString("site", ""),
            username = o.optString("username", ""),
            password = o.optString("password", ""),
            url = o.optString("url", ""),
            notes = o.optString("notes", "")
        )
    }.getOrNull()

    private fun encodeAttachments(list: List<NoteAttachment>): String {
        if (list.isEmpty()) return ""
        val arr = JSONArray()
        list.forEach { att ->
            arr.put(JSONObject().apply {
                put("id", att.id)
                put("fileName", att.fileName)
                put("path", att.encryptedFilePath)
                put("sizeBytes", att.sizeBytes)
            })
        }
        return arr.toString()
    }

    private fun decodeAttachments(raw: String): List<NoteAttachment> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                NoteAttachment(
                    id = o.optString("id", ""),
                    fileName = o.optString("fileName", "file"),
                    encryptedFilePath = o.optString("path", ""),
                    sizeBytes = o.optLong("sizeBytes", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }
}
