package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class NoteType(val label: String) {
    MARKDOWN("Rich Note"),
    CHECKLIST("Checklist"),
    SKETCH("Handwriting"),
    PASSWORD("Password")
}

enum class NoteColorTag(val label: String, val hex: Long) {
    DEFAULT("Obsidian", 0xFF0F172A),
    EMERALD("Emerald", 0xFF064E3B),
    CYAN("Deep Ocean", 0xFF0C4A6E),
    AMBER("Warm Amber", 0xFF78350F),
    ROSE("Crimson", 0xFF881337),
    INDIGO("Royal Ink", 0xFF312E81),
    SLATE("Graphite", 0xFF1E293B),
    PAPER("Ivory Paper", 0xFFFEF3C7);

    val isLightPaper: Boolean get() = this == PAPER

    companion object {
        fun fromKey(key: String?): NoteColorTag =
            entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: DEFAULT
    }
}

enum class NotePageStyle(val label: String) {
    PLAIN("Blank"),
    RULED("Ruled"),
    GRID("Square Grid"),
    DOTS("Dotted Grid");

    companion object {
        fun fromKey(key: String?): NotePageStyle =
            entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: PLAIN
    }
}

@Entity(tableName = "secure_notes")
data class SecureNoteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val noteType: String = NoteType.MARKDOWN.name,
    val category: String = "General",
    val tags: String = "",
    val encryptedBody: String, // Keystore AES-256-GCM encrypted Markdown, Checklist JSON, Sketch JSON, or Credential JSON
    val encryptedAttachmentsJson: String = "",
    val isPinned: Boolean = false,
    val isLockedWithPassphrase: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val colorTag: String = NoteColorTag.DEFAULT.name,
    val pageStyle: String = NotePageStyle.PLAIN.name,
    val isStarred: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val sketchJson: String = "" // Encrypted optional canvas ink strokes for mixed notes
)
