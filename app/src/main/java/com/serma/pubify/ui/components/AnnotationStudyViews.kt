package com.serma.pubify.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.serma.pubify.data.model.AnnotationType
import com.serma.pubify.data.model.BookBookmark
import com.serma.pubify.data.model.BookHighlight
import com.serma.pubify.reader.AnnotationExportFormat
import com.serma.pubify.reader.AnnotationExporter
import com.serma.pubify.reader.DictionaryHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationExportBackupSheet(
    bookTitle: String,
    bookAuthor: String,
    currentChapterIndex: Int,
    currentChapterTitle: String,
    highlights: List<BookHighlight>,
    bookmarks: List<BookBookmark>,
    onBuildBackupJson: suspend () -> String,
    onRestoreBackupUri: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onRestoreBackupUri(uri)
            onDismiss()
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Export, Copy & Backup",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${highlights.size} highlights & notes · ${bookmarks.size} bookmarks",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Quick Copy All (Chapter / Entire Book) + AI Chapter Summary Handoff
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val chItems = highlights.filter { it.chapterIndex == currentChapterIndex }
                        if (chItems.isEmpty()) {
                            Toast.makeText(context, "No highlights in this chapter yet", Toast.LENGTH_SHORT).show()
                        } else {
                            val txt = AnnotationExporter.buildTextExport(
                                "$bookTitle — $currentChapterTitle",
                                bookAuthor,
                                chItems,
                                emptyList()
                            )
                            copyText(context, txt, "Copied ${chItems.size} chapter highlights")
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy Chapter", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        val txt = AnnotationExporter.buildTextExport(bookTitle, bookAuthor, highlights, bookmarks)
                        copyText(context, txt, "Copied all book highlights")
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.LibraryBooks, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy Book", fontSize = 12.sp)
                }
            }

            // AI Chapter Summary handoff (launches external AI with chapter highlights prefilled)
            FilledTonalButton(
                onClick = {
                    val chItems = highlights.filter { it.chapterIndex == currentChapterIndex }.ifEmpty { highlights }
                    val joined = chItems.take(15).joinToString("\n- ") { it.text.take(180) }
                    val prompt = "Summarize these highlights from \"$bookTitle\" ($currentChapterTitle):\n\n- $joined"
                    copyText(context, prompt, "Summary prompt copied — opening AI")
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://chatgpt.com/?q=${Uri.encode(prompt)}")))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Summarize Chapter Highlights with AI")
            }

            HorizontalDivider()
            Text(
                text = "Export File Format",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            AnnotationExportFormat.entries.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pair.forEach { format ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    AnnotationExporter.exportAndShareFile(
                                        context = context,
                                        format = format,
                                        bookTitle = bookTitle,
                                        bookAuthor = bookAuthor,
                                        highlights = highlights,
                                        bookmarks = bookmarks
                                    ).onFailure {
                                        Toast.makeText(context, "Export failed: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .testTag("export_format_${format.name.lowercase()}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(format.displayName, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    format.subtitle,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()
            Text(
                text = "Full Library Backup & Restore (Offline JSON)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            val json = onBuildBackupJson()
                            AnnotationExporter.shareBackupJson(context, json)
                                .onFailure {
                                    Toast.makeText(context, "Backup failed: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
                                }
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("backup_annotations_button")
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Backup JSON")
                }
                OutlinedButton(
                    onClick = { restoreLauncher.launch(arrayOf("application/json", "text/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("restore_annotations_button")
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore JSON")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FlashcardDeckSheet(
    highlights: List<BookHighlight>,
    onDismiss: () -> Unit
) {
    val cards = remember(highlights) {
        highlights.filter { it.text.isNotBlank() }
    }
    var currentIndex by remember { mutableIntStateOf(0) }
    var isFlipped by remember { mutableStateOf(false) }
    var masteredIds by remember { mutableStateOf(setOf<Long>()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Flashcard Study Deck", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${masteredIds.size}/${cards.size} mastered",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(14.dp))

            if (cards.isEmpty()) {
                Text(
                    "Highlight passages or save vocabulary words to auto-generate study flashcards.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp)
                )
            } else {
                val safeIndex = currentIndex.coerceIn(0, cards.lastIndex)
                val card = cards[safeIndex]
                val isVocab = card.parsedType == AnnotationType.VOCABULARY || card.scope == "WORD"
                val dictDef = remember(card.id) {
                    if (isVocab) DictionaryHelper.lookup(card.text) else null
                }

                LinearProgressIndicator(
                    progress = { (safeIndex + 1).toFloat() / cards.size.coerceAtLeast(1) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.5.dp, Color(card.colorHex).copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 230.dp)
                        .animateContentSize()
                        .clickable { isFlipped = !isFlipped }
                        .testTag("flashcard_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = if (!isFlipped) "FRONT · TAP TO FLIP" else "BACK · ANSWER & CONTEXT",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(14.dp))
                        if (!isFlipped) {
                            Text(
                                text = if (isVocab) card.text else card.noteTitle.ifBlank { card.chapterTitle.ifBlank { "Passage Recall" } },
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = if (isVocab) {
                                    "What does this word mean in ${card.chapterTitle.ifBlank { "this book" }}?"
                                } else {
                                    "\"${card.text.take(120)}${if (card.text.length > 120) "…" else ""}\""
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = FontStyle.Italic,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            if (dictDef != null) {
                                Text(
                                    text = "${dictDef.phonetic} · ${dictDef.partOfSpeech}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = dictDef.definition,
                                    style = MaterialTheme.typography.bodyLarge,
                                    textAlign = TextAlign.Center
                                )
                            } else {
                                Text(
                                    text = "\"${card.text}\"",
                                    style = MaterialTheme.typography.bodyLarge,
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (card.note.isNotBlank()) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Note: ${card.note}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center
                                )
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
                        onClick = {
                            isFlipped = false
                            currentIndex = if (safeIndex > 0) safeIndex - 1 else cards.lastIndex
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Previous")
                    }
                    FilledTonalButton(
                        onClick = {
                            masteredIds = masteredIds + card.id
                            isFlipped = false
                            currentIndex = (safeIndex + 1) % cards.size
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Got It")
                    }
                    Button(
                        onClick = {
                            isFlipped = false
                            currentIndex = (safeIndex + 1) % cards.size
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Next")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingJournalAndVocabSheet(
    mode: String, // "JOURNAL" or "VOCAB"
    highlights: List<BookHighlight>,
    onJumpToHighlight: (BookHighlight) -> Unit,
    onCreateStandaloneNote: () -> Unit,
    onDismiss: () -> Unit
) {
    val isVocabMode = mode == "VOCAB"
    val items = remember(highlights, isVocabMode) {
        if (isVocabMode) {
            highlights.filter {
                it.parsedType == AnnotationType.VOCABULARY ||
                    it.colorLabel.equals("Vocabulary", ignoreCase = true) ||
                    it.scope == "WORD"
            }.sortedByDescending { it.createdAtMillis }
        } else {
            highlights.filter { it.hasNote || it.parsedType == AnnotationType.NOTE }
                .sortedByDescending { it.updatedAtMillis }
        }
    }
    val totalNoteWords = remember(items) { items.sumOf { it.noteWordCount } }
    val dateFmt = remember { SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .padding(horizontal = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isVocabMode) "Vocabulary Collection" else "Personal Reading Journal",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isVocabMode) {
                            "${items.size} saved words"
                        } else {
                            "${items.size} entries · $totalNoteWords total words written"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!isVocabMode) {
                    FilledTonalButton(onClick = {
                        onDismiss()
                        onCreateStandaloneNote()
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Entry", fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isVocabMode) {
                            "Look up any word in the reader and tap \"Save Vocab\" to build your vocabulary deck."
                        } else {
                            "No personal reading notes yet. Tap \"New Entry\" or attach a note to any highlight."
                        },
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    items(items, key = { it.id }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onJumpToHighlight(item)
                                    onDismiss()
                                }
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                if (isVocabMode) {
                                    val def = remember(item.text) { DictionaryHelper.lookup(item.text) }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(def.word, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                        Text(def.partOfSpeech, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Text(def.phonetic, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(4.dp))
                                    Text(def.definition, style = MaterialTheme.typography.bodyMedium)
                                } else {
                                    Text(
                                        text = dateFmt.format(Date(item.updatedAtMillis.takeIf { it > 0 } ?: item.createdAtMillis)),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (item.noteTitle.isNotBlank()) {
                                        Text(item.noteTitle, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
                                    if (item.note.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(item.note, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (item.text.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = "\"${item.text}\"",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontStyle = FontStyle.Italic,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "${item.bookTitle} · ${item.chapterTitle} · ${item.noteWordCount} words",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun copyText(context: Context, text: String, toastMessage: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Pubify Annotations", text))
    Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}
