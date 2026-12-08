package com.serma.pubify.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Sort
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.serma.pubify.data.model.AnnotationColors
import com.serma.pubify.data.model.AnnotationSortMode
import com.serma.pubify.data.model.AnnotationType
import com.serma.pubify.data.model.BookBookmark
import com.serma.pubify.data.model.BookHighlight
import com.serma.pubify.data.model.BookmarkCategory
import com.serma.pubify.reader.AnnotationExporter
import com.serma.pubify.reader.ReaderTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationManagementSheet(
    bookId: Long,
    bookTitle: String,
    bookAuthor: String,
    currentChapterIndex: Int,
    currentChapterTitle: String,
    bookHighlights: List<BookHighlight>,
    allBooksHighlights: List<BookHighlight>,
    bookBookmarks: List<BookBookmark>,
    allBooksBookmarks: List<BookBookmark>,
    readerTheme: ReaderTheme,
    initialTab: Int = 0, // 0 = Highlights, 1 = Notes, 2 = Bookmarks
    onDismiss: () -> Unit,
    onJumpToHighlight: (BookHighlight) -> Unit,
    onJumpToBookmark: (BookBookmark) -> Unit,
    onEditHighlightNote: (BookHighlight) -> Unit,
    onEditBookmark: (BookBookmark) -> Unit,
    onOpenQuoteCard: (BookHighlight) -> Unit,
    onCreateStandaloneNote: () -> Unit,
    onDeleteHighlight: (Long) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onBulkDeleteHighlights: (List<Long>) -> Unit,
    onBulkRecolorHighlights: (List<Long>, Long) -> Unit,
    onBuildBackupJson: suspend () -> String,
    onRestoreBackupUri: (Uri) -> Unit
) {
    val context = LocalContext.current
    val isDark = readerTheme.isDark
    val sheetBg = if (isDark) Color(0xFF141822) else Color(0xFFFDFCFA)
    val cardBg = if (isDark) Color(0xFF1E2433) else Color(0xFFF4F0E8)
    val primaryText = if (isDark) Color(0xFFF1F5F9) else Color(0xFF1A1D24)
    val secondaryText = if (isDark) Color(0xFF94A3B8) else Color(0xFF5A6270)
    val accent = readerTheme.accentColor

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    var searchAllBooks by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(AnnotationSortMode.READING_POSITION) }
    var groupByChapter by remember { mutableStateOf(true) }
    var groupByTopicTag by remember { mutableStateOf(false) }
    var filterColorHex by remember { mutableStateOf<Long?>(null) }
    var filterTag by remember { mutableStateOf<String?>(null) }
    var filterType by remember { mutableStateOf<AnnotationType?>(null) }
    var filterBookmarkCategory by remember { mutableStateOf<BookmarkCategory?>(null) }

    // Bulk selection state
    var isBulkMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var showBulkColorPicker by remember { mutableStateOf(false) }

    // Sub-sheets
    var showExportSheet by remember { mutableStateOf(false) }
    var showFlashcards by remember { mutableStateOf(false) }
    var studyViewMode by remember { mutableStateOf<String?>(null) } // "JOURNAL" or "VOCAB"

    val sourceHighlights = if (searchAllBooks) allBooksHighlights else bookHighlights
    val sourceBookmarks = if (searchAllBooks) allBooksBookmarks else bookBookmarks

    val availableTags = remember(sourceHighlights) {
        sourceHighlights.flatMap { it.parsedTags }.distinct().sorted()
    }

    val filteredHighlights = remember(
        sourceHighlights, selectedTab, searchQuery, sortMode, filterColorHex, filterTag, filterType
    ) {
        var list = when (selectedTab) {
            1 -> sourceHighlights.filter { it.hasNote || it.parsedType == AnnotationType.NOTE }
            else -> sourceHighlights
        }
        if (filterColorHex != null) {
            list = list.filter { it.colorHex == filterColorHex }
        }
        if (filterTag != null) {
            list = list.filter { h -> h.parsedTags.any { it.equals(filterTag, ignoreCase = true) } }
        }
        if (filterType != null) {
            list = list.filter { it.parsedType == filterType }
        }
        if (searchQuery.isNotBlank()) {
            val q = searchQuery.trim()
            list = list.filter {
                it.text.contains(q, ignoreCase = true) ||
                    it.note.contains(q, ignoreCase = true) ||
                    it.noteTitle.contains(q, ignoreCase = true) ||
                    it.chapterTitle.contains(q, ignoreCase = true) ||
                    it.tags.contains(q, ignoreCase = true) ||
                    it.bookTitle.contains(q, ignoreCase = true)
            }
        }
        when (sortMode) {
            AnnotationSortMode.READING_POSITION -> list.sortedWith(
                compareBy<BookHighlight>({ it.bookId }, { it.chapterIndex }, { it.paragraphIndex }, { it.startCharOffset })
            )
            AnnotationSortMode.DATE_DESC -> list.sortedByDescending { it.updatedAtMillis.takeIf { ts -> ts > 0 } ?: it.createdAtMillis }
            AnnotationSortMode.DATE_ASC -> list.sortedBy { it.createdAtMillis }
        }
    }

    val filteredBookmarks = remember(sourceBookmarks, searchQuery, sortMode, filterBookmarkCategory) {
        var list = sourceBookmarks
        if (filterBookmarkCategory != null) {
            list = list.filter { it.parsedCategory == filterBookmarkCategory }
        }
        if (searchQuery.isNotBlank()) {
            val q = searchQuery.trim()
            list = list.filter {
                it.displayTitle.contains(q, ignoreCase = true) ||
                    it.description.contains(q, ignoreCase = true) ||
                    it.snippet.contains(q, ignoreCase = true) ||
                    it.chapterTitle.contains(q, ignoreCase = true) ||
                    it.bookTitle.contains(q, ignoreCase = true)
            }
        }
        when (sortMode) {
            AnnotationSortMode.READING_POSITION -> list.sortedWith(compareBy({ it.chapterIndex }, { it.pageNumber }))
            AnnotationSortMode.DATE_DESC -> list.sortedByDescending { it.createdAtMillis }
            AnnotationSortMode.DATE_ASC -> list.sortedBy { it.createdAtMillis }
        }
    }

    val dateFmt = remember { SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetBg,
        contentColor = primaryText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.90f)
                .padding(horizontal = 16.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Annotations Hub",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )
                    Text(
                        text = if (searchAllBooks) "All Books Library" else bookTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (selectedTab != 2) {
                        IconButton(
                            onClick = {
                                isBulkMode = !isBulkMode
                                if (!isBulkMode) selectedIds = emptySet()
                            },
                            modifier = Modifier.testTag("toggle_bulk_select_button")
                        ) {
                            Icon(
                                if (isBulkMode) Icons.Default.DoneAll else Icons.Default.Checklist,
                                contentDescription = "Bulk select",
                                tint = if (isBulkMode) accent else primaryText
                            )
                        }
                    }
                    IconButton(
                        onClick = { showExportSheet = true },
                        modifier = Modifier.testTag("open_export_sheet_button")
                    ) {
                        Icon(Icons.Default.IosShare, contentDescription = "Export and backup", tint = primaryText)
                    }
                }
            }

            // Quick Studio Action Strip (Add Note · Flashcards · Vocabulary · Journal · All Books)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AssistChip(
                    onClick = {
                        onDismiss()
                        onCreateStandaloneNote()
                    },
                    label = { Text("+ Note", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
                FilterChip(
                    selected = searchAllBooks,
                    onClick = { searchAllBooks = !searchAllBooks },
                    label = { Text("All Books", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.LibraryBooks, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
                AssistChip(
                    onClick = { showFlashcards = true },
                    label = { Text("Flashcards", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.Style, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
                AssistChip(
                    onClick = { studyViewMode = "VOCAB" },
                    label = { Text("Vocabulary", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
                AssistChip(
                    onClick = { studyViewMode = "JOURNAL" },
                    label = { Text("Journal", fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.Default.AutoStories, contentDescription = null, modifier = Modifier.size(15.dp)) }
                )
            }

            // 3 Main Tabs: Highlights · Notes · Bookmarks
            val noteCount = sourceHighlights.count { it.hasNote || it.parsedType == AnnotationType.NOTE }
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = accent
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Highlights (${sourceHighlights.size})", fontSize = 12.sp) },
                    modifier = Modifier.testTag("tab_highlights")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Notes ($noteCount)", fontSize = 12.sp) },
                    modifier = Modifier.testTag("tab_notes")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        isBulkMode = false
                        selectedIds = emptySet()
                    },
                    text = { Text("Bookmarks (${sourceBookmarks.size})", fontSize = 12.sp) },
                    modifier = Modifier.testTag("tab_bookmarks")
                )
            }

            Spacer(Modifier.height(8.dp))

            // Search Input
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search passages, notes, tags, or chapters…", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("annotation_search_input")
            )

            Spacer(Modifier.height(6.dp))

            // Sort, Group & Filter Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = true,
                    onClick = {
                        val nextIdx = (AnnotationSortMode.entries.indexOf(sortMode) + 1) % AnnotationSortMode.entries.size
                        sortMode = AnnotationSortMode.entries[nextIdx]
                    },
                    label = { Text(sortMode.displayName, fontSize = 11.sp) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null, modifier = Modifier.size(14.dp)) }
                )
                if (selectedTab != 2) {
                    FilterChip(
                        selected = groupByChapter && !groupByTopicTag,
                        onClick = {
                            groupByChapter = !groupByChapter
                            if (groupByChapter) groupByTopicTag = false
                        },
                        label = { Text("By Chapter", fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = groupByTopicTag,
                        onClick = {
                            groupByTopicTag = !groupByTopicTag
                            if (groupByTopicTag) groupByChapter = false
                        },
                        label = { Text("By Topic/Tag", fontSize = 11.sp) }
                    )
                    AnnotationType.entries.forEach { t ->
                        FilterChip(
                            selected = filterType == t,
                            onClick = { filterType = if (filterType == t) null else t },
                            label = { Text(t.displayName, fontSize = 11.sp) }
                        )
                    }
                } else {
                    BookmarkCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = filterBookmarkCategory == cat,
                            onClick = { filterBookmarkCategory = if (filterBookmarkCategory == cat) null else cat },
                            label = { Text(cat.displayName, fontSize = 11.sp) }
                        )
                    }
                }
            }

            // Color & Tag Filter Strip (for Highlights / Notes tabs)
            if (selectedTab != 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnnotationColors.presets.forEach { preset ->
                        val active = filterColorHex == preset.colorHex
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(preset.colorHex))
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) primaryText else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable {
                                    filterColorHex = if (active) null else preset.colorHex
                                }
                        )
                    }
                    availableTags.forEach { tag ->
                        val active = filterTag.equals(tag, ignoreCase = true)
                        FilterChip(
                            selected = active,
                            onClick = { filterTag = if (active) null else tag },
                            label = { Text("#$tag", fontSize = 11.sp) }
                        )
                    }
                }
            }

            // Bulk Selection Action Bar
            AnimatedVisibility(visible = isBulkMode && selectedTab != 2) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${selectedIds.size} selected",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = primaryText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = {
                                    selectedIds = if (selectedIds.size == filteredHighlights.size) {
                                        emptySet()
                                    } else {
                                        filteredHighlights.map { it.id }.toSet()
                                    }
                                }) {
                                    Text(if (selectedIds.size == filteredHighlights.size) "None" else "All", fontSize = 12.sp)
                                }
                                IconButton(
                                    onClick = { showBulkColorPicker = !showBulkColorPicker },
                                    enabled = selectedIds.isNotEmpty()
                                ) {
                                    Icon(Icons.Default.Palette, contentDescription = "Bulk recolor", tint = accent)
                                }
                                IconButton(
                                    onClick = { showExportSheet = true },
                                    enabled = selectedIds.isNotEmpty()
                                ) {
                                    Icon(Icons.Default.IosShare, contentDescription = "Bulk export", tint = primaryText)
                                }
                                IconButton(
                                    onClick = {
                                        onBulkDeleteHighlights(selectedIds.toList())
                                        selectedIds = emptySet()
                                        isBulkMode = false
                                    },
                                    enabled = selectedIds.isNotEmpty()
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Bulk delete", tint = Color(0xFFFF5252))
                                }
                            }
                        }
                        AnimatedVisibility(visible = showBulkColorPicker) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AnnotationColors.presets.forEach { preset ->
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(preset.colorHex))
                                            .clickable {
                                                onBulkRecolorHighlights(selectedIds.toList(), preset.colorHex)
                                                showBulkColorPicker = false
                                                isBulkMode = false
                                                selectedIds = emptySet()
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Main Content List
            if (selectedTab == 2) {
                if (filteredBookmarks.isEmpty()) {
                    EmptyAnnotationsPlaceholder("No bookmarks yet. Tap the bookmark ribbon in the reader toolbar to save a spot.", secondaryText)
                } else {
                    val groupedBookmarks = if (groupByChapter) {
                        filteredBookmarks.groupBy { it.chapterTitle.ifBlank { "Chapter ${it.chapterIndex + 1}" } }
                    } else {
                        mapOf("" to filteredBookmarks)
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        groupedBookmarks.forEach { (chapterLabel, list) ->
                            if (chapterLabel.isNotBlank()) {
                                item(key = "bm_hdr_$chapterLabel") {
                                    Text(
                                        text = chapterLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                            }
                            items(list, key = { "bm_${it.id}" }) { bm ->
                                BookmarkItemCard(
                                    bookmark = bm,
                                    cardBg = cardBg,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    dateText = dateFmt.format(Date(bm.createdAtMillis)),
                                    showBookTitle = searchAllBooks && bm.bookId != bookId,
                                    onJump = {
                                        onJumpToBookmark(bm)
                                        onDismiss()
                                    },
                                    onEdit = { onEditBookmark(bm) },
                                    onDelete = { onDeleteBookmark(bm.id) }
                                )
                            }
                        }
                    }
                }
            } else {
                if (filteredHighlights.isEmpty()) {
                    EmptyAnnotationsPlaceholder(
                        if (selectedTab == 1) "No personal notes yet. Attach a note to a highlight or tap + Note."
                        else "No highlights yet. Long-press any word or passage while reading to highlight.",
                        secondaryText
                    )
                } else {
                    val grouped: Map<String, List<BookHighlight>> = when {
                        groupByTopicTag -> {
                            filteredHighlights.groupBy { h ->
                                h.parsedTags.firstOrNull()?.let { "#$it" } ?: h.colorLabel.ifBlank { "General" }
                            }
                        }
                        groupByChapter -> {
                            filteredHighlights.groupBy { it.chapterTitle.ifBlank { "Chapter ${it.chapterIndex + 1}" } }
                        }
                        else -> mapOf("" to filteredHighlights)
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        grouped.forEach { (header, itemsInGroup) ->
                            if (header.isNotBlank()) {
                                item(key = "hdr_$header") {
                                    Text(
                                        text = "$header (${itemsInGroup.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = accent,
                                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                    )
                                }
                            }
                            items(itemsInGroup, key = { "hl_${it.id}" }) { hl ->
                                val isChecked = hl.id in selectedIds
                                HighlightItemCard(
                                    highlight = hl,
                                    cardBg = cardBg,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText,
                                    accent = accent,
                                    dateText = dateFmt.format(Date(hl.createdAtMillis)),
                                    showBookTitle = searchAllBooks && hl.bookId != bookId,
                                    isBulkMode = isBulkMode,
                                    isChecked = isChecked,
                                    onToggleSelect = {
                                        selectedIds = if (isChecked) selectedIds - hl.id else selectedIds + hl.id
                                    },
                                    onJump = {
                                        onJumpToHighlight(hl)
                                        onDismiss()
                                    },
                                    onEditNote = { onEditHighlightNote(hl) },
                                    onQuoteCard = { onOpenQuoteCard(hl) },
                                    onShare = {
                                        val txt = AnnotationExporter.formatSharePassage(
                                            passage = hl.text.ifBlank { hl.note },
                                            bookTitle = hl.bookTitle.ifBlank { bookTitle },
                                            bookAuthor = hl.bookAuthor.ifBlank { bookAuthor },
                                            chapterTitle = hl.chapterTitle,
                                            note = hl.note
                                        )
                                        context.startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, txt)
                                                },
                                                "Share annotation"
                                            )
                                        )
                                    },
                                    onDelete = { onDeleteHighlight(hl.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        val exportHighlights = if (isBulkMode && selectedIds.isNotEmpty()) {
            filteredHighlights.filter { it.id in selectedIds }
        } else {
            filteredHighlights
        }
        AnnotationExportBackupSheet(
            bookTitle = bookTitle,
            bookAuthor = bookAuthor,
            currentChapterIndex = currentChapterIndex,
            currentChapterTitle = currentChapterTitle,
            highlights = exportHighlights,
            bookmarks = filteredBookmarks,
            onBuildBackupJson = onBuildBackupJson,
            onRestoreBackupUri = onRestoreBackupUri,
            onDismiss = { showExportSheet = false }
        )
    }

    if (showFlashcards) {
        FlashcardDeckSheet(
            highlights = sourceHighlights,
            onDismiss = { showFlashcards = false }
        )
    }

    if (studyViewMode != null) {
        ReadingJournalAndVocabSheet(
            mode = studyViewMode!!,
            highlights = sourceHighlights,
            onJumpToHighlight = {
                onJumpToHighlight(it)
                onDismiss()
            },
            onCreateStandaloneNote = {
                studyViewMode = null
                onDismiss()
                onCreateStandaloneNote()
            },
            onDismiss = { studyViewMode = null }
        )
    }
}

@Composable
private fun EmptyAnnotationsPlaceholder(message: String, textColor: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp, horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor
        )
    }
}

@Composable
private fun HighlightItemCard(
    highlight: BookHighlight,
    cardBg: Color,
    primaryText: Color,
    secondaryText: Color,
    accent: Color,
    dateText: String,
    showBookTitle: Boolean,
    isBulkMode: Boolean,
    isChecked: Boolean,
    onToggleSelect: () -> Unit,
    onJump: () -> Unit,
    onEditNote: () -> Unit,
    onQuoteCard: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        border = if (isChecked) BorderStroke(2.dp, accent) else null,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { if (isBulkMode) onToggleSelect() else onJump() }
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            if (isBulkMode) {
                Checkbox(
                    checked = isChecked,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier.padding(end = 4.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .heightIn(min = 42.dp, max = 120.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(highlight.colorHex))
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val locPct = if (highlight.percentage > 0f) " · ${(highlight.percentage * 100).toInt()}%" else ""
                    Text(
                        text = buildString {
                            if (showBookTitle) append("${highlight.bookTitle} · ")
                            append(highlight.colorLabel.ifBlank { highlight.parsedType.displayName })
                            append(" · ")
                            append(highlight.parsedStyle.shortLabel)
                            append(locPct)
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(dateText, fontSize = 10.sp, color = secondaryText)
                }

                if (highlight.text.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "\"${highlight.text}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = primaryText,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (highlight.noteTitle.isNotBlank() || highlight.note.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accent.copy(alpha = 0.10f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            if (highlight.noteTitle.isNotBlank()) {
                                Text(highlight.noteTitle, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = primaryText)
                            }
                            if (highlight.note.isNotBlank()) {
                                Text(highlight.note, fontSize = 12.sp, color = secondaryText, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                "${highlight.noteWordCount} words",
                                fontSize = 10.sp,
                                color = secondaryText.copy(alpha = 0.8f)
                            )
                        }
                    }
                }

                if (highlight.parsedTags.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        highlight.parsedTags.forEach { tag ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accent.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "#$tag",
                                    fontSize = 10.sp,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (!isBulkMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        IconButton(onClick = onEditNote, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.EditNote, contentDescription = "Edit note", tint = secondaryText, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onQuoteCard, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Image, contentDescription = "Create quote card", tint = secondaryText, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.Share, contentDescription = "Share highlight", tint = secondaryText, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete highlight", tint = Color(0xFFFF5252), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkItemCard(
    bookmark: BookBookmark,
    cardBg: Color,
    primaryText: Color,
    secondaryText: Color,
    dateText: String,
    showBookTitle: Boolean,
    onJump: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val cat = bookmark.parsedCategory
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cardBg,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onJump)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                Icons.Default.Bookmark,
                contentDescription = cat.displayName,
                tint = Color(cat.colorHex),
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (showBookTitle) "${bookmark.bookTitle} · ${bookmark.displayTitle}" else bookmark.displayTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = primaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = Color(cat.colorHex).copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = cat.displayName,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(cat.colorHex),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (bookmark.description.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(bookmark.description, fontSize = 12.sp, color = primaryText)
                }
                if (bookmark.snippet.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "\"${bookmark.snippet}\"",
                        fontSize = 12.sp,
                        fontStyle = FontStyle.Italic,
                        color = secondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Page ${bookmark.pageNumber}/${bookmark.totalBookPages} · $dateText", fontSize = 11.sp, color = secondaryText)
                    Row {
                        IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Rename bookmark", tint = secondaryText, modifier = Modifier.size(17.dp))
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete bookmark", tint = Color(0xFFFF5252), modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
    }
}
