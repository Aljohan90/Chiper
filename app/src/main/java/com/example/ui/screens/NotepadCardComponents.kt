package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.NoteColorTag
import com.example.data.NotePageStyle
import com.example.data.NoteType
import com.example.ui.DecryptedNoteView
import com.example.ui.components.SketchThumbnailPreview
import com.example.ui.theme.Amber400
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald400
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Rose500
import com.example.ui.theme.Slate200
import com.example.ui.theme.Slate400
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate950
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotepadItemCard(
    noteView: DecryptedNoteView,
    isGridMode: Boolean,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleStar: () -> Unit,
    onToggleChecklistItem: (String) -> Unit,
    onCopySecret: (String, String) -> Unit,
    onTrashOrDelete: () -> Unit,
    onRestore: () -> Unit
) {
    val entity = noteView.entity
    val type = runCatching { NoteType.valueOf(entity.noteType) }.getOrDefault(NoteType.MARKDOWN)
    val colorTag = NoteColorTag.fromKey(entity.colorTag)
    val pageStyle = NotePageStyle.fromKey(entity.pageStyle)
    val isLight = colorTag.isLightPaper
    val cardBg = Color(colorTag.hex)
    val primaryText = if (isLight) Color(0xFF0F172A) else Slate50
    val secondaryText = if (isLight) Color(0xFF334155) else Slate200
    val mutedText = if (isLight) Color(0xFF475569) else Slate400

    val accent = when (type) {
        NoteType.MARKDOWN -> Emerald400
        NoteType.CHECKLIST -> Cyan400
        NoteType.SKETCH -> Color(0xFFA78BFA)
        NoteType.PASSWORD -> Amber400
    }
    val dateLabel = remember(entity.updatedAt) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(entity.updatedAt))
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = when {
                isSelected -> Emerald400
                entity.isPinned -> accent.copy(alpha = 0.7f)
                isLight -> Color(0xFFD97706).copy(alpha = 0.45f)
                else -> Slate700
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onOpen,
                onLongClick = onLongPress
            )
            .testTag("notepad_card_${entity.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (isSelected) {
                        Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = Emerald400, modifier = Modifier.size(16.dp))
                    }
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = if (isLight) 0.22f else 0.18f)
                    ) {
                        Text(
                            text = if (isGridMode) type.label.split(" ").first().uppercase() else type.label.uppercase(),
                            fontFamily = JetBrainsMono,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isLight) Color(0xFF0F172A) else accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (!isGridMode) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.08f)
                        ) {
                            Text(
                                text = entity.category,
                                fontSize = 10.sp,
                                color = secondaryText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (entity.isLockedWithPassphrase) {
                        Icon(Icons.Default.Lock, contentDescription = "Passphrase locked", tint = Amber400, modifier = Modifier.size(14.dp))
                    }
                }

                if (!isSelectionMode) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (!entity.isTrashed) {
                            IconButton(onClick = onToggleStar) {
                                Icon(
                                    imageVector = if (entity.isStarred) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = "Favorite note",
                                    tint = if (entity.isStarred) Amber400 else mutedText,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (!isGridMode) {
                                IconButton(onClick = onTogglePin) {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = "Pin note",
                                        tint = if (entity.isPinned) accent else mutedText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            IconButton(onClick = onRestore) {
                                Icon(
                                    Icons.Default.RestoreFromTrash,
                                    contentDescription = "Restore note",
                                    tint = Emerald400,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(onClick = onTrashOrDelete) {
                            Icon(
                                imageVector = if (entity.isTrashed) Icons.Default.DeleteForever else Icons.Default.DeleteOutline,
                                contentDescription = if (entity.isTrashed) "Delete permanently" else "Move to trash",
                                tint = Rose500,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (entity.isPinned && !entity.isTrashed) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = null,
                        tint = if (isLight) Color(0xFF047857) else accent,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (entity.isLockedWithPassphrase) {
                Text(
                    text = "Passphrase-locked entry — tap to unlock & view.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLight) Color(0xFFB45309) else Amber400
                )
            } else {
                when (type) {
                    NoteType.MARKDOWN -> {
                        if (noteView.decryptedBody.isNotBlank()) {
                            Text(
                                text = noteView.decryptedBody.replace(Regex("[#*`>_]"), "").trim(),
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryText,
                                maxLines = if (isGridMode) 4 else 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (noteView.sketchStrokes.isNotEmpty()) {
                            SketchThumbnailPreview(
                                strokes = noteView.sketchStrokes,
                                colorTag = colorTag,
                                pageStyle = pageStyle
                            )
                        }
                    }
                    NoteType.SKETCH -> {
                        if (noteView.sketchStrokes.isNotEmpty()) {
                            SketchThumbnailPreview(
                                strokes = noteView.sketchStrokes,
                                colorTag = colorTag,
                                pageStyle = pageStyle
                            )
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Draw, contentDescription = null, tint = mutedText, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Blank canvas", fontSize = 12.sp, color = mutedText)
                            }
                        }
                    }
                    NoteType.CHECKLIST -> {
                        val items = noteView.checklistItems
                        val done = items.count { it.checked }
                        if (items.isNotEmpty()) {
                            LinearProgressIndicator(
                                progress = { done.toFloat() / items.size.coerceAtLeast(1).toFloat() },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = Cyan400,
                                trackColor = Color.Black.copy(alpha = 0.25f)
                            )
                            val previewCount = if (isGridMode) 3 else 4
                            items.take(previewCount).forEach { item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 32.dp)
                                        .combinedClickable(
                                            onClick = { onToggleChecklistItem(item.id) },
                                            onLongClick = onLongPress
                                        )
                                ) {
                                    Icon(
                                        imageVector = if (item.checked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = "Toggle checklist item",
                                        tint = if (item.checked) Emerald400 else mutedText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.checked) mutedText else secondaryText,
                                        textDecoration = if (item.checked) TextDecoration.LineThrough else TextDecoration.None,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (items.size > previewCount) {
                                Text("+${items.size - previewCount} more ($done/${items.size})", fontSize = 11.sp, color = mutedText)
                            }
                        }
                    }
                    NoteType.PASSWORD -> {
                        val cred = noteView.credential
                        if (cred != null) {
                            Text(
                                text = cred.username.ifBlank { cred.url.ifBlank { "No username" } },
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!isGridMode) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onCopySecret(cred.username, "Username copied") },
                                        enabled = cred.username.isNotBlank(),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = Cyan400)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy User", color = Cyan400, fontSize = 12.sp)
                                    }
                                    Button(
                                        onClick = { onCopySecret(cred.password, "Password copied") },
                                        enabled = cred.password.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = Amber400, contentColor = Color.Black),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy Pass", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { onCopySecret(cred.password, "Password copied") },
                                    enabled = cred.password.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(14.dp), tint = Amber400)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy Key", color = if (isLight) Color(0xFF92400E) else Amber400, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (entity.tags.isNotBlank()) {
                        Text(
                            text = entity.tags,
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = if (isLight) Color(0xFF047857) else Emerald400,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (noteView.attachments.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, tint = Cyan400, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(2.dp))
                            Text("${noteView.attachments.size}", fontSize = 10.sp, color = Cyan400)
                        }
                    }
                }
                Text(dateLabel, fontFamily = JetBrainsMono, fontSize = 10.sp, color = mutedText)
            }
        }
    }
}
