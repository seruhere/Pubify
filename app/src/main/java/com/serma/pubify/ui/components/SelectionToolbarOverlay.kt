package com.serma.pubify.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import java.net.URLEncoder
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.serma.pubify.data.model.AnnotationAnchorResolver
import com.serma.pubify.data.model.AnnotationColors
import com.serma.pubify.data.model.AnnotationType
import com.serma.pubify.data.model.BookHighlight
import com.serma.pubify.data.model.HighlightStyle
import com.serma.pubify.reader.AnnotationExporter
import com.serma.pubify.reader.ParsedEpubBook
import com.serma.pubify.reader.ReaderTheme
import kotlin.math.roundToInt

data class SelectionPayload(
    val text: String,
    val scope: String,
    val colorHex: Long,
    val colorLabel: String,
    val style: HighlightStyle,
    val annotationType: AnnotationType,
    val startCharOffset: Int,
    val endCharOffset: Int,
    val endChapterIndex: Int,
    val endParagraphIndex: Int,
    val prefixContext: String,
    val suffixContext: String
)

private enum class SmartBoundaryMode(val label: String) {
    WORD("Word"),
    SENTENCE("Sentence"),
    PARAGRAPH("Paragraph"),
    CUSTOM("Adjust")
}

private data class IndexedToken(val text: String, val start: Int, val end: Int)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionToolbarSheet(
    book: ParsedEpubBook,
    bookTitle: String,
    bookAuthor: String,
    chapterIndex: Int,
    chapterTitle: String,
    paragraphIndex: Int,
    rawParagraph: String,
    initialWord: String,
    initialCharOffset: Int,
    existingHighlight: BookHighlight?,
    defaultColorHex: Long,
    defaultStyle: HighlightStyle,
    preferredTranslateLang: String,
    readerTheme: ReaderTheme,
    onDismiss: () -> Unit,
    onSaveHighlight: (SelectionPayload) -> Unit,
    onUpdateExisting: (BookHighlight, SelectionPayload) -> Unit,
    onDeleteExisting: (Long) -> Unit,
    onOpenNoteEditor: (SelectionPayload, BookHighlight?) -> Unit,
    onOpenQuoteCard: (String) -> Unit,
    onBookmarkParagraph: (String) -> Unit,
    onSearchInBook: (String) -> Unit,
    onReadAloudFromHere: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onUpdateTranslateLanguage: (String) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val isDark = readerTheme.isDark
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val cleanParagraph = remember(rawParagraph) {
        rawParagraph.removePrefix("[[CENTER]]").replace(Regex("^#{1,4}\\s+"), "").trim()
    }
    val tokens = remember(cleanParagraph) {
        Regex("\\S+").findAll(cleanParagraph).map { IndexedToken(it.value, it.range.first, it.range.last + 1) }.toList()
    }

    // Determine initial token range
    val initialRange = remember(cleanParagraph, initialWord, initialCharOffset, existingHighlight) {
        if (existingHighlight != null) {
            val resolved = AnnotationAnchorResolver.resolveRangeInParagraph(cleanParagraph, existingHighlight)
            if (resolved != null && tokens.isNotEmpty()) {
                val sIdx = tokens.indexOfFirst { it.end > resolved.first }.coerceAtLeast(0)
                val eIdx = tokens.indexOfLast { it.start < resolved.last }.coerceAtLeast(sIdx)
                sIdx to eIdx
            } else 0 to (tokens.lastIndex.coerceAtLeast(0))
        } else if (tokens.isNotEmpty()) {
            val idxByOffset = if (initialCharOffset >= 0) {
                tokens.indexOfFirst { initialCharOffset in it.start..it.end }
            } else -1
            val idxByWord = if (idxByOffset >= 0) idxByOffset else {
                val cleanedTarget = initialWord.trim().trim { !it.isLetterOrDigit() }
                tokens.indexOfFirst { it.text.trim { c -> !c.isLetterOrDigit() }.equals(cleanedTarget, ignoreCase = true) }
            }
            val safeIdx = idxByWord.coerceIn(0, tokens.lastIndex)
            safeIdx to safeIdx
        } else 0 to 0
    }

    var boundaryMode by remember {
        mutableStateOf(
            when {
                existingHighlight != null && existingHighlight.scope == "PASSAGE" -> SmartBoundaryMode.PARAGRAPH
                existingHighlight != null && existingHighlight.scope == "SENTENCE" -> SmartBoundaryMode.SENTENCE
                existingHighlight != null -> SmartBoundaryMode.CUSTOM
                else -> SmartBoundaryMode.WORD
            }
        )
    }
    var showRangeAdjuster by remember { mutableStateOf(existingHighlight != null) }
    var startTokenIdx by remember { mutableIntStateOf(initialRange.first) }
    var endTokenIdx by remember { mutableIntStateOf(initialRange.second) }
    // Cross-paragraph / cross-chapter extension count
    var extraParagraphCount by remember { mutableIntStateOf(0) }

    var selectedColorHex by remember { mutableLongStateOf(existingHighlight?.colorHex ?: defaultColorHex) }
    var selectedStyle by remember {
        mutableStateOf(existingHighlight?.parsedStyle ?: defaultStyle)
    }
    var showCustomColorPicker by remember { mutableStateOf(false) }

    // Helper: compute sentence token bounds containing anchor token
    fun sentenceBoundsFor(anchorIdx: Int): Pair<Int, Int> {
        if (tokens.isEmpty()) return 0 to 0
        val safe = anchorIdx.coerceIn(0, tokens.lastIndex)
        var s = safe
        while (s > 0 && !tokens[s - 1].text.any { it == '.' || it == '!' || it == '?' }) {
            s--
        }
        var e = safe
        while (e < tokens.lastIndex && !tokens[e].text.any { it == '.' || it == '!' || it == '?' }) {
            e++
        }
        return s to e
    }

    // Collect extended paragraphs (even across chapter boundary!)
    val extendedParagraphs = remember(book, chapterIndex, paragraphIndex, extraParagraphCount) {
        if (extraParagraphCount <= 0) {
            Triple(emptyList<String>(), chapterIndex, paragraphIndex)
        } else {
            val collected = mutableListOf<String>()
            var cIdx = chapterIndex
            var pIdx = paragraphIndex + 1
            var lastC = chapterIndex
            var lastP = paragraphIndex
            var remaining = extraParagraphCount
            while (remaining > 0 && cIdx < book.chapters.size) {
                val chapter = book.chapters[cIdx]
                if (pIdx < chapter.paragraphs.size) {
                    val candidate = chapter.paragraphs[pIdx].removePrefix("[[CENTER]]").replace(Regex("^#{1,4}\\s+"), "").trim()
                    if (candidate.isNotBlank() && !candidate.startsWith("[[IMG:")) {
                        collected.add(candidate)
                        lastC = cIdx
                        lastP = pIdx
                        remaining--
                    }
                    pIdx++
                } else {
                    cIdx++
                    pIdx = 0
                }
            }
            Triple(collected, lastC, lastP)
        }
    }

    val charStart = if (tokens.isNotEmpty()) tokens[startTokenIdx.coerceIn(0, tokens.lastIndex)].start else 0
    val charEnd = if (tokens.isNotEmpty()) tokens[endTokenIdx.coerceIn(0, tokens.lastIndex)].end else cleanParagraph.length

    val activeText = remember(cleanParagraph, charStart, charEnd, extendedParagraphs) {
        val base = if (cleanParagraph.isNotEmpty()) {
            cleanParagraph.substring(
                charStart.coerceIn(0, cleanParagraph.length),
                charEnd.coerceIn(charStart, cleanParagraph.length)
            ).trim()
        } else initialWord
        if (extendedParagraphs.first.isEmpty()) {
            base
        } else {
            (listOf(base) + extendedParagraphs.first).joinToString("\n\n")
        }
    }

    fun buildPayload(type: AnnotationType = AnnotationType.HIGHLIGHT, colorOverride: Long? = null): SelectionPayload {
        val finalColor = colorOverride ?: selectedColorHex
        val (prefix, suffix) = AnnotationAnchorResolver.extractSurroundingContext(cleanParagraph, charStart, charEnd)
        val scope = when {
            extendedParagraphs.second > chapterIndex -> "CROSS_CHAPTER"
            extraParagraphCount > 0 -> "PASSAGE"
            boundaryMode == SmartBoundaryMode.WORD -> "WORD"
            boundaryMode == SmartBoundaryMode.SENTENCE -> "SENTENCE"
            boundaryMode == SmartBoundaryMode.PARAGRAPH -> "PASSAGE"
            else -> "LINE"
        }
        return SelectionPayload(
            text = activeText.ifBlank { initialWord },
            scope = scope,
            colorHex = finalColor,
            colorLabel = if (type == AnnotationType.VOCABULARY) "Vocabulary" else AnnotationColors.labelForColor(finalColor),
            style = selectedStyle,
            annotationType = type,
            startCharOffset = charStart,
            endCharOffset = charEnd,
            endChapterIndex = extendedParagraphs.second,
            endParagraphIndex = extendedParagraphs.third,
            prefixContext = prefix,
            suffixContext = suffix
        )
    }

    val sheetBg = if (isDark) Color(0xFF161B26) else Color(0xFFFDFCFA)
    val cardBg = if (isDark) Color(0xFF1F2636) else Color(0xFFF2EDE4)
    val subtleBorder = if (isDark) Color(0xFF334155) else Color(0xFFD9D0C3)
    val primaryText = if (isDark) Color(0xFFF1F5F9) else Color(0xFF1B1E24)
    val secondaryText = if (isDark) Color(0xFF94A3B8) else Color(0xFF5A6270)
    val accent = readerTheme.accentColor
    val selectedColor = Color(selectedColorHex)
    val onHighlightBtnText = if (selectedColor.luminance() > 0.45f) Color(0xFF111827) else Color.White

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = primaryText,
        dragHandle = { BottomSheetDefaults.DragHandle(color = secondaryText.copy(alpha = 0.45f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            // 1. Compact Selected Passage Preview + Smart Boundary Selector
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cardBg,
                border = BorderStroke(1.dp, subtleBorder.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    val previewAnnotated = remember(cleanParagraph, charStart, charEnd, selectedColorHex, isDark, extraParagraphCount, extendedParagraphs) {
                        val fill = AnnotationColors.resolveFillColor(selectedColorHex, isDark)
                        buildAnnotatedString {
                            if (cleanParagraph.isNotEmpty()) {
                                val s = charStart.coerceIn(0, cleanParagraph.length)
                                val e = charEnd.coerceIn(s, cleanParagraph.length)
                                val leadStart = (s - 24).coerceAtLeast(0)
                                val trailEnd = (e + 24).coerceAtMost(cleanParagraph.length)
                                if (leadStart > 0) append("…")
                                withStyle(SpanStyle(color = secondaryText)) {
                                    append(cleanParagraph.substring(leadStart, s))
                                }
                                withStyle(SpanStyle(background = fill, color = primaryText, fontWeight = FontWeight.Medium)) {
                                    append(cleanParagraph.substring(s, e))
                                }
                                if (extendedParagraphs.first.isNotEmpty()) {
                                    withStyle(SpanStyle(background = fill, color = primaryText, fontWeight = FontWeight.Medium)) {
                                        append("\n" + extendedParagraphs.first.joinToString("\n"))
                                    }
                                } else {
                                    withStyle(SpanStyle(color = secondaryText)) {
                                        append(cleanParagraph.substring(e, trailEnd))
                                    }
                                    if (trailEnd < cleanParagraph.length) append("…")
                                }
                            } else {
                                append(activeText)
                            }
                        }
                    }

                    Text(
                        text = previewAnnotated,
                        style = MaterialTheme.typography.bodyMedium,
                        lineHeight = 20.sp,
                        maxLines = if (showRangeAdjuster) 5 else 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.height(10.dp))

                    // Full-width even smart boundary pills (Word · Sentence · Paragraph · Adjust)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SmartBoundaryMode.entries.forEach { mode ->
                            val selected = if (mode == SmartBoundaryMode.CUSTOM) {
                                showRangeAdjuster || boundaryMode == SmartBoundaryMode.CUSTOM
                            } else {
                                boundaryMode == mode
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) accent else sheetBg,
                                border = BorderStroke(1.dp, if (selected) accent else subtleBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (mode == SmartBoundaryMode.CUSTOM) {
                                            showRangeAdjuster = !showRangeAdjuster
                                            if (showRangeAdjuster) boundaryMode = SmartBoundaryMode.CUSTOM
                                        } else {
                                            boundaryMode = mode
                                            extraParagraphCount = 0
                                            when (mode) {
                                                SmartBoundaryMode.WORD -> {
                                                    startTokenIdx = initialRange.first
                                                    endTokenIdx = initialRange.first
                                                }
                                                SmartBoundaryMode.SENTENCE -> {
                                                    val (s, e) = sentenceBoundsFor(initialRange.first)
                                                    startTokenIdx = s
                                                    endTokenIdx = e
                                                }
                                                SmartBoundaryMode.PARAGRAPH -> {
                                                    startTokenIdx = 0
                                                    endTokenIdx = tokens.lastIndex.coerceAtLeast(0)
                                                }
                                                SmartBoundaryMode.CUSTOM -> Unit
                                            }
                                        }
                                    }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = mode.label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) Color.White else primaryText,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // Expandable fine range handles & cross-paragraph/chapter extender
                    AnimatedVisibility(
                        visible = showRangeAdjuster || extraParagraphCount > 0,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column(modifier = Modifier.padding(top = 8.dp)) {
                            if (tokens.size > 1) {
                                Text(
                                    text = "Drag handles to adjust selection (${endTokenIdx - startTokenIdx + 1} words)",
                                    fontSize = 11.sp,
                                    color = secondaryText
                                )
                                RangeSlider(
                                    value = startTokenIdx.toFloat()..endTokenIdx.toFloat(),
                                    onValueChange = { range ->
                                        boundaryMode = SmartBoundaryMode.CUSTOM
                                        startTokenIdx = range.start.roundToInt().coerceIn(0, tokens.lastIndex)
                                        endTokenIdx = range.endInclusive.roundToInt().coerceIn(startTokenIdx, tokens.lastIndex)
                                    },
                                    valueRange = 0f..tokens.lastIndex.toFloat(),
                                    colors = SliderDefaults.colors(
                                        thumbColor = accent,
                                        activeTrackColor = selectedColor
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val crossLabel = when {
                                    extendedParagraphs.second > chapterIndex -> "Extended into Ch. ${extendedParagraphs.second + 1}"
                                    extraParagraphCount > 0 -> "+$extraParagraphCount next paragraph(s)"
                                    else -> "Extend across page/chapter"
                                }
                                Text(
                                    text = crossLabel,
                                    fontSize = 11.sp,
                                    color = secondaryText
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (extraParagraphCount > 0) {
                                        OutlinedButton(
                                            onClick = { extraParagraphCount = (extraParagraphCount - 1).coerceAtLeast(0) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText),
                                            border = BorderStroke(1.dp, subtleBorder),
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Text("−", fontSize = 13.sp, color = primaryText)
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            boundaryMode = SmartBoundaryMode.PARAGRAPH
                                            endTokenIdx = tokens.lastIndex.coerceAtLeast(0)
                                            extraParagraphCount++
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText),
                                        border = BorderStroke(1.dp, subtleBorder),
                                        modifier = Modifier.height(34.dp)
                                    ) {
                                        Text("+ Next Para", fontSize = 11.sp, color = primaryText)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 2. Highlight Color Swatches (Full-width, zero scroll) + Style Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Highlight · ${AnnotationColors.labelForColor(selectedColorHex)}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryText
                )
                TextButton(
                    onClick = { showCustomColorPicker = !showCustomColorPicker },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Icon(Icons.Default.Palette, contentDescription = "Custom colors", modifier = Modifier.size(16.dp), tint = accent)
                    Spacer(Modifier.width(4.dp))
                    Text(if (showCustomColorPicker) "Hide" else "Custom", fontSize = 12.sp, color = accent)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnnotationColors.presets.forEach { preset ->
                    val isSelected = selectedColorHex == preset.colorHex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedColorHex = preset.colorHex
                                if (existingHighlight != null) {
                                    onUpdateExisting(existingHighlight, buildPayload(colorOverride = preset.colorHex))
                                }
                            }
                            .padding(vertical = 4.dp)
                            .semantics { contentDescription = "Highlight color ${preset.label}" }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(preset.colorHex))
                                .border(
                                    width = if (isSelected) 3.dp else 1.dp,
                                    color = if (isSelected) primaryText else secondaryText.copy(alpha = 0.35f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color(0xFF111827),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = preset.label,
                            fontSize = 10.sp,
                            color = if (isSelected) primaryText else secondaryText,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showCustomColorPicker) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AnnotationColors.customPalette.forEach { hex ->
                        val isSelected = selectedColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) primaryText else Color.Transparent,
                                    shape = CircleShape
                                )
                                .clickable {
                                    selectedColorHex = hex
                                    if (existingHighlight != null) {
                                        onUpdateExisting(existingHighlight, buildPayload(colorOverride = hex))
                                    }
                                }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Highlight Styles (Fill / Underline / Wavy / Strike)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HighlightStyle.entries.forEach { style ->
                    val active = selectedStyle == style
                    FilterChip(
                        selected = active,
                        onClick = {
                            selectedStyle = style
                            if (existingHighlight != null) {
                                onUpdateExisting(existingHighlight, buildPayload())
                            }
                        },
                        label = {
                            Text(
                                text = style.shortLabel,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier.fillMaxWidth()
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = cardBg,
                            labelColor = primaryText,
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = primaryText
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = active,
                            borderColor = subtleBorder,
                            selectedBorderColor = accent
                        )
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // 3. Thumb-Zone Primary Action Row (Highlight · Add Note · Delete)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val payload = buildPayload()
                        if (existingHighlight != null) {
                            onUpdateExisting(existingHighlight, payload)
                        } else {
                            onSaveHighlight(payload)
                        }
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = selectedColor,
                        contentColor = onHighlightBtnText
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("toolbar_highlight_button")
                ) {
                    Icon(
                        imageVector = if (existingHighlight != null) Icons.Default.Check else Icons.Default.BorderColor,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (existingHighlight != null) "Update" else "Highlight",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = {
                        val payload = buildPayload()
                        onOpenNoteEditor(payload, existingHighlight)
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = cardBg,
                        contentColor = primaryText
                    ),
                    border = BorderStroke(1.dp, subtleBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("toolbar_note_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.EditNote,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (existingHighlight?.hasNote == true) "Edit Note" else "Add Note",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        maxLines = 1
                    )
                }

                if (existingHighlight != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFF5252).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.35f)),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .testTag("toolbar_delete_highlight_button")
                            .clickable {
                                onDeleteExisting(existingHighlight.id)
                                onDismiss()
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete highlight",
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 4. All Secondary Actions in a Clean 4×2 Thumb Grid (Every button visible at once, zero horizontal scrolling!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionGridTile(
                    icon = Icons.Default.ContentCopy,
                    label = "Copy",
                    tint = primaryText,
                    bgColor = cardBg,
                    borderColor = subtleBorder,
                    contentColor = primaryText,
                    testTag = "toolbar_copy_button",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Selected Text", activeText))
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                )
                ActionGridTile(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    label = "Dictionary",
                    tint = if (isDark) Color(0xFF40C4FF) else Color(0xFF0284C7),
                    bgColor = cardBg,
                    borderColor = subtleBorder,
                    contentColor = primaryText,
                    testTag = "toolbar_dictionary_button",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val lookupTerm = activeText.ifBlank { initialWord }.trim()
                        openDictionaryInDefaultBrowser(context, lookupTerm)
                        onDismiss()
                    }
                )
                ActionGridTile(
                    icon = Icons.Default.Translate,
                    label = "Translate",
                    tint = if (isDark) Color(0xFF69F0AE) else Color(0xFF15803D),
                    bgColor = cardBg,
                    borderColor = subtleBorder,
                    contentColor = primaryText,
                    testTag = "toolbar_translate_button",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val url = "https://translate.google.com/?sl=auto&tl=${Uri.encode(preferredTranslateLang)}&text=${Uri.encode(activeText)}&op=translate"
                        openUriInDefaultBrowser(context, Uri.parse(url))
                        onDismiss()
                    }
                )
                ActionGridTile(
                    icon = Icons.Default.Share,
                    label = "Share",
                    tint = primaryText,
                    bgColor = cardBg,
                    borderColor = subtleBorder,
                    contentColor = primaryText,
                    testTag = "toolbar_share_button",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val attributed = AnnotationExporter.formatSharePassage(
                            passage = activeText,
                            bookTitle = bookTitle,
                            bookAuthor = bookAuthor,
                            chapterTitle = chapterTitle,
                            note = existingHighlight?.note ?: ""
                        )
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, attributed)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share passage"))
                    }
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionGridTile(
                    icon = Icons.Default.BookmarkAdd,
                    label = "Bookmark",
                    tint = if (isDark) Color(0xFFFFB300) else Color(0xFFB45309),
                    bgColor = cardBg,
                    borderColor = subtleBorder,
                    contentColor = primaryText,
                    testTag = "toolbar_bookmark_button",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onBookmarkParagraph(activeText.take(140))
                        onDismiss()
                    }
                )
                ActionGridTile(
                    icon = Icons.AutoMirrored.Filled.VolumeUp,
                    label = "Read Aloud",
                    tint = accent,
                    bgColor = cardBg,
                    borderColor = subtleBorder,
                    contentColor = primaryText,
                    testTag = "toolbar_read_aloud_button",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onReadAloudFromHere()
                        onDismiss()
                    }
                )
                ActionGridTile(
                    icon = Icons.Default.Search,
                    label = "In Book",
                    tint = primaryText,
                    bgColor = cardBg,
                    borderColor = subtleBorder,
                    contentColor = primaryText,
                    testTag = "toolbar_search_book_button",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onSearchInBook(activeText.take(48))
                        onDismiss()
                    }
                )
                ActionGridTile(
                    icon = Icons.Default.Image,
                    label = "Quote Card",
                    tint = if (isDark) Color(0xFFCE93D8) else Color(0xFF7E22CE),
                    bgColor = cardBg,
                    borderColor = subtleBorder,
                    contentColor = primaryText,
                    testTag = "toolbar_quote_card_button",
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenQuoteCard(activeText) }
                )
            }

            Spacer(Modifier.height(10.dp))

            // 5. Bottom Lookup Row (Web Search & Ask AI -> Gemini App, high-contrast in both Light & Dark reader themes)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        openWebSearchInDefaultBrowser(context, activeText.ifBlank { initialWord }.take(140))
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = cardBg,
                        contentColor = primaryText
                    ),
                    border = BorderStroke(1.dp, subtleBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("toolbar_web_search_chip")
                ) {
                    Icon(
                        imageVector = Icons.Default.TravelExplore,
                        contentDescription = "Web Search",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Web Search",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = {
                        val queryText = activeText.ifBlank { initialWord }.trim().take(600)
                        launchGeminiAppWithText(context, queryText)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = accent.copy(alpha = if (isDark) 0.18f else 0.12f),
                        contentColor = primaryText
                    ),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("toolbar_ask_ai_chip")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Ask Gemini AI",
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Ask AI",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ActionGridTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    bgColor: Color,
    borderColor: Color,
    contentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor.copy(alpha = 0.65f)),
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .testTag(testTag)
            .clickable(onClick = onClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

private const val SELECTION_PKG_GEMINI = "com.google.android.apps.bard"
private const val SELECTION_PKG_GOOGLE_APP = "com.google.android.googlequicksearchbox"

private fun openDictionaryInDefaultBrowser(context: Context, rawText: String) {
    val cleanWord = rawText.trim { !it.isLetterOrDigit() }.ifBlank { rawText.trim() }
    if (cleanWord.isBlank()) return
    val encoded = URLEncoder.encode("define $cleanWord", "UTF-8")
    openUriInDefaultBrowser(context, Uri.parse("https://www.google.com/search?q=$encoded"))
}

private fun openWebSearchInDefaultBrowser(context: Context, query: String) {
    val cleanQuery = query.trim().ifBlank { return }
    val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
    openUriInDefaultBrowser(context, Uri.parse("https://www.google.com/search?q=$encoded"))
}

private fun openUriInDefaultBrowser(context: Context, targetUri: Uri) {
    try {
        val browserProbe = Intent(Intent.ACTION_VIEW, Uri.parse("https://")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val defaultBrowserPkg = context.packageManager
            .resolveActivity(browserProbe, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo
            ?.packageName
            ?.takeUnless { it == "android" || it == context.packageName }

        val intent = Intent(Intent.ACTION_VIEW, targetUri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!defaultBrowserPkg.isNullOrBlank()) {
                setPackage(defaultBrowserPkg)
            }
        }
        context.startActivity(intent)
    } catch (_: Throwable) {
        try {
            val fallback = Intent(Intent.ACTION_VIEW, targetUri).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Throwable) {
            Toast.makeText(context, "No web browser found on this device", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun launchGeminiAppWithText(context: Context, rawText: String) {
    val text = rawText.trim().ifBlank { return }
    val pm = context.packageManager

    // 1. Standalone Google Gemini app via ACTION_PROCESS_TEXT or ACTION_SEND (pre-fills prompt pill)
    val geminiIntents = listOf(
        Intent(Intent.ACTION_PROCESS_TEXT).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            setPackage(SELECTION_PKG_GEMINI)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            setPackage(SELECTION_PKG_GEMINI)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
    for (intent in geminiIntents) {
        val matches = pm.queryIntentActivities(intent, 0)
        if (matches.isNotEmpty()) {
            val target = matches.first().activityInfo
            intent.component = ComponentName(target.packageName, target.name)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
    }

    // 2. Gemini hosted inside Google App (activities matching gemini / bard / robin)
    val googleAppIntents = listOf(
        Intent(Intent.ACTION_PROCESS_TEXT).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_PROCESS_TEXT, text)
            putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)
            setPackage(SELECTION_PKG_GOOGLE_APP)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        },
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            setPackage(SELECTION_PKG_GOOGLE_APP)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    )
    for (intent in googleAppIntents) {
        val match = pm.queryIntentActivities(intent, 0).firstOrNull { resolveInfo ->
            val actName = resolveInfo.activityInfo.name.lowercase()
            val label = resolveInfo.loadLabel(pm).toString().lowercase()
            actName.contains("gemini") || actName.contains("bard") || actName.contains("robin") || label.contains("gemini")
        }
        if (match != null) {
            intent.component = ComponentName(match.activityInfo.packageName, match.activityInfo.name)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
    }

    // 3. Copy text and launch standalone Gemini app if installed
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Gemini Prompt", text))
    val launchIntent = pm.getLaunchIntentForPackage(SELECTION_PKG_GEMINI)
    if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(launchIntent) }.isSuccess) {
            Toast.makeText(context, "Copied for Gemini", Toast.LENGTH_SHORT).show()
            return
        }
    }

    // 4. Fallback to Gemini web in default browser with text copied
    Toast.makeText(context, "Copied — opening Gemini", Toast.LENGTH_SHORT).show()
    openUriInDefaultBrowser(context, Uri.parse("https://gemini.google.com/app"))
}
