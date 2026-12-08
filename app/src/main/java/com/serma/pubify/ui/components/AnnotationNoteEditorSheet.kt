package com.serma.pubify.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.serma.pubify.data.model.AnnotationTagHelper
import com.serma.pubify.data.model.BookHighlight
import com.serma.pubify.data.model.NoteHistoryCodec
import com.serma.pubify.reader.ReaderTheme
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SUGGESTED_NOTE_TAGS = listOf("key-idea", "quote", "character", "vocabulary", "question", "review")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationNoteEditorSheet(
    passageText: String,
    chapterTitle: String,
    existingHighlight: BookHighlight?,
    accentColorHex: Long,
    isStandaloneNote: Boolean,
    readerTheme: ReaderTheme,
    onDismiss: () -> Unit,
    onAutoSaveExisting: ((BookHighlight, String, String, String) -> Unit)? = null,
    onSave: (noteTitle: String, noteBody: String, tagsCsv: String) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val isDark = readerTheme.isDark
    val sheetBg = if (isDark) Color(0xFF151A25) else Color(0xFFFDFCFA)
    val surfaceCard = if (isDark) Color(0xFF1F2636) else Color(0xFFF3EFE8)
    val primaryText = if (isDark) Color(0xFFF1F5F9) else Color(0xFF1B1E24)
    val secondaryText = if (isDark) Color(0xFF94A3B8) else Color(0xFF5A6270)
    val accent = readerTheme.accentColor

    var noteTitle by remember(existingHighlight?.id) { mutableStateOf(existingHighlight?.noteTitle ?: "") }
    var noteBody by remember(existingHighlight?.id) { mutableStateOf(existingHighlight?.note ?: "") }
    var tagsList by remember(existingHighlight?.id) {
        mutableStateOf(AnnotationTagHelper.parseTags(existingHighlight?.tags ?: ""))
    }
    var tagInput by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    var autoSaveLabel by remember { mutableStateOf(if (existingHighlight != null) "Auto-save on" else "Draft") }

    val revisions = remember(existingHighlight?.noteHistory) {
        NoteHistoryCodec.decode(existingHighlight?.noteHistory ?: "").reversed()
    }
    val wordCount = remember(noteBody) { AnnotationTagHelper.wordCount(noteBody) }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()) }

    // Auto-save debounce for existing highlights/notes
    LaunchedEffect(noteTitle, noteBody, tagsList) {
        if (existingHighlight != null && onAutoSaveExisting != null) {
            val encoded = AnnotationTagHelper.encodeTags(tagsList)
            if (noteTitle != existingHighlight.noteTitle ||
                noteBody != existingHighlight.note ||
                encoded != existingHighlight.tags
            ) {
                autoSaveLabel = "Saving…"
                delay(850L)
                onAutoSaveExisting(existingHighlight, noteTitle.trim(), noteBody.trim(), encoded)
                autoSaveLabel = "Auto-saved"
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (noteBody.isNotBlank() || noteTitle.isNotBlank()) {
                onSave(noteTitle.trim(), noteBody.trim(), AnnotationTagHelper.encodeTags(tagsList))
            }
            onDismiss()
        },
        containerColor = sheetBg,
        contentColor = primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isStandaloneNote) "Personal Reading Note" else "Passage Note",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )
                    Text(
                        text = "$chapterTitle  ·  $wordCount words  ·  $autoSaveLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryText
                    )
                }
                if (existingHighlight != null && onDelete != null) {
                    IconButton(onClick = {
                        onDelete()
                        onDismiss()
                    }) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Delete note",
                            tint = Color(0xFFFF5252)
                        )
                    }
                }
            }

            // Original Passage Card
            if (passageText.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = surfaceCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(12.dp)) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .heightIn(min = 32.dp, max = 96.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color(accentColorHex))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "\"${passageText.trim()}\"",
                            style = MaterialTheme.typography.bodySmall,
                            fontStyle = FontStyle.Italic,
                            color = secondaryText,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // Note Title Input
            OutlinedTextField(
                value = noteTitle,
                onValueChange = { noteTitle = it },
                label = { Text("Note Title (optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_title_input"),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(Modifier.height(10.dp))

            // Multiline Note Body
            OutlinedTextField(
                value = noteBody,
                onValueChange = { noteBody = it },
                label = { Text("Write your thoughts, reflections, or summary…") },
                minLines = 4,
                maxLines = 9,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_body_input"),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(Modifier.height(12.dp))

            // Tags Section
            Text(
                text = "Tags",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = primaryText
            )
            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { tagInput = it },
                    placeholder = { Text("Add tag (e.g. philosophy)", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                )
                FilledTonalButton(
                    onClick = {
                        val cleaned = tagInput.trim().removePrefix("#")
                        if (cleaned.isNotBlank() && tagsList.none { it.equals(cleaned, ignoreCase = true) }) {
                            tagsList = tagsList + cleaned
                        }
                        tagInput = ""
                    },
                    modifier = Modifier.height(52.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add tag")
                }
            }

            Spacer(Modifier.height(8.dp))

            // Active tags + Quick Suggestions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tagsList.forEach { tag ->
                    InputChip(
                        selected = true,
                        onClick = { tagsList = tagsList.filterNot { it == tag } },
                        label = { Text("#$tag", fontSize = 12.sp) },
                        trailingIcon = {
                            Icon(Icons.Default.Close, contentDescription = "Remove tag $tag", modifier = Modifier.size(14.dp))
                        }
                    )
                }
                SUGGESTED_NOTE_TAGS.filter { sug -> tagsList.none { it.equals(sug, ignoreCase = true) } }.forEach { sug ->
                    AssistChip(
                        onClick = { tagsList = tagsList + sug },
                        label = { Text("+$sug", fontSize = 11.sp) }
                    )
                }
            }

            // Timestamps & Edit History
            if (existingHighlight != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Created: ${dateFmt.format(Date(existingHighlight.createdAtMillis))}",
                            fontSize = 11.sp,
                            color = secondaryText
                        )
                        if (existingHighlight.updatedAtMillis > existingHighlight.createdAtMillis + 2000L) {
                            Text(
                                text = "Edited: ${dateFmt.format(Date(existingHighlight.updatedAtMillis))}",
                                fontSize = 11.sp,
                                color = secondaryText
                            )
                        }
                    }
                    if (revisions.isNotEmpty()) {
                        TextButton(onClick = { showHistory = !showHistory }) {
                            Icon(Icons.Default.History, contentDescription = "Edit history", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("History (${revisions.size})", fontSize = 12.sp)
                        }
                    }
                }

                AnimatedVisibility(visible = showHistory) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        revisions.forEach { rev ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = surfaceCard,
                                border = BorderStroke(1.dp, secondaryText.copy(alpha = 0.2f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = dateFmt.format(Date(rev.timestampMillis)),
                                            fontSize = 11.sp,
                                            color = secondaryText
                                        )
                                        TextButton(
                                            onClick = {
                                                noteTitle = rev.noteTitle
                                                noteBody = rev.noteText
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                        ) {
                                            Text("Restore", fontSize = 11.sp, color = accent)
                                        }
                                    }
                                    if (rev.noteTitle.isNotBlank()) {
                                        Text(rev.noteTitle, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = primaryText)
                                    }
                                    Text(rev.noteText, fontSize = 12.sp, color = secondaryText, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Close")
                }
                Button(
                    onClick = {
                        onSave(noteTitle.trim(), noteBody.trim(), AnnotationTagHelper.encodeTags(tagsList))
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("save_note_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Note")
                }
            }
        }
    }
}
