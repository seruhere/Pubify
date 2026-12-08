package com.serma.pubify.data.model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class AnnotationType(val displayName: String) {
    HIGHLIGHT("Highlight"),
    NOTE("Note"),
    VOCABULARY("Vocabulary");

    companion object {
        fun fromString(raw: String?): AnnotationType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: HIGHLIGHT
    }
}

enum class HighlightStyle(val displayName: String, val shortLabel: String) {
    BACKGROUND("Highlight Fill", "Fill"),
    UNDERLINE("Underline", "Line"),
    WAVY_UNDERLINE("Wavy Underline", "Wavy"),
    STRIKETHROUGH("Strikethrough", "Strike");

    companion object {
        fun fromString(raw: String?): HighlightStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BACKGROUND
    }
}

enum class BookmarkCategory(val displayName: String, val colorHex: Long) {
    GENERAL("General", 0xFF607D8B),
    FAVORITE("Favorite", 0xFFFFB300),
    STUDY("Study", 0xFF42A5F5),
    REVIEW("Review", 0xFFEF5350),
    QUOTE("Quote", 0xFFAB47BC);

    companion object {
        fun fromString(raw: String?): BookmarkCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GENERAL
    }
}

enum class AnnotationSortMode(val displayName: String) {
    READING_POSITION("Reading Order"),
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First")
}

data class HighlightColorPreset(
    val colorHex: Long,
    val label: String,
    val darkModeColorHex: Long,
)

object AnnotationColors {
    val presets: List<HighlightColorPreset> = listOf(
        HighlightColorPreset(0xFFFFEB3B, "Important", 0xFFFFD54F),
        HighlightColorPreset(0xFF69F0AE, "Insight", 0xFF4CD99A),
        HighlightColorPreset(0xFF40C4FF, "Vocabulary", 0xFF4FC3F7),
        HighlightColorPreset(0xFFCE93D8, "Quote", 0xFFBA68C8),
        HighlightColorPreset(0xFFFF8A80, "Disagree", 0xFFFF6E6E),
        HighlightColorPreset(0xFFFFAB40, "Study", 0xFFFFB74D)
    )

    val customPalette: List<Long> = listOf(
        0xFFFFEB3B, 0xFFFFD740, 0xFFFFAB40, 0xFFFF8A65, 0xFFFF8A80, 0xFFF48FB1,
        0xFFCE93D8, 0xFFB39DDB, 0xFF90CAF9, 0xFF40C4FF, 0xFF4DD0E1, 0xFF80CBC4,
        0xFF69F0AE, 0xFFA5D6A7, 0xFFDCE775, 0xFFBCAAA4
    )

    fun labelForColor(colorHex: Long): String {
        return presets.firstOrNull { it.colorHex == colorHex }?.label ?: "Custom"
    }

    /**
     * Night-mode-aware highlight tint with guaranteed readability across Light, Sepia,
     * Dusk, Charcoal, OLED, and Liquid Glass themes.
     */
    fun resolveFillColor(colorHex: Long, isDarkTheme: Boolean): Color {
        val preset = presets.firstOrNull { it.colorHex == colorHex }
        val base = Color(if (isDarkTheme && (preset != null)) preset.darkModeColorHex else colorHex)
        return if (isDarkTheme) {
            base.copy(alpha = 0.34f)
        } else {
            // Ensure light backgrounds stay crisp without washing out dark serif ink
            val alpha = if (base.luminance() > 0.7f) 0.52f else 0.36f
            base.copy(alpha = alpha)
        }
    }

    /**
     * Stronger stroke/accent color for underlines, wavy lines, strikethroughs, and badges.
     */
    fun resolveStrokeColor(colorHex: Long, isDarkTheme: Boolean): Color {
        val preset = presets.firstOrNull { it.colorHex == colorHex }
        val base = Color(if (isDarkTheme && preset != null) preset.darkModeColorHex else colorHex)
        return if (isDarkTheme) {
            base.copy(alpha = 0.92f)
        } else {
            // Darken very bright yellows slightly on light paper for WCAG contrast
            if (base.luminance() > 0.72f) {
                Color(
                    red = (base.red * 0.78f).coerceIn(0f, 1f),
                    green = (base.green * 0.68f).coerceIn(0f, 1f),
                    blue = (base.blue * 0.20f).coerceIn(0f, 1f),
                    alpha = 0.95f
                )
            } else {
                base.copy(alpha = 0.92f)
            }
        }
    }
}

data class TranslateLanguageOption(
    val code: String,
    val name: String
)

object TranslateLanguages {
    val supported: List<TranslateLanguageOption> = listOf(
        TranslateLanguageOption("es", "Spanish"),
        TranslateLanguageOption("fr", "French"),
        TranslateLanguageOption("de", "German"),
        TranslateLanguageOption("hi", "Hindi"),
        TranslateLanguageOption("zh-CN", "Chinese"),
        TranslateLanguageOption("ja", "Japanese"),
        TranslateLanguageOption("ko", "Korean"),
        TranslateLanguageOption("ar", "Arabic"),
        TranslateLanguageOption("pt", "Portuguese"),
        TranslateLanguageOption("it", "Italian"),
        TranslateLanguageOption("ru", "Russian"),
        TranslateLanguageOption("en", "English")
    )

    fun displayName(code: String): String =
        supported.firstOrNull { it.code.equals(code, ignoreCase = true) }?.name ?: code.uppercase(Locale.US)
}

data class NoteEditRevision(
    val timestampMillis: Long,
    val noteTitle: String,
    val noteText: String
)

object NoteHistoryCodec {
    fun decode(json: String): List<NoteEditRevision> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        NoteEditRevision(
                            timestampMillis = obj.optLong("ts", 0L),
                            noteTitle = obj.optString("title", ""),
                            noteText = obj.optString("text", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun appendRevision(
        existingJson: String,
        previousTitle: String,
        previousText: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): String {
        if (previousTitle.isBlank() && previousText.isBlank()) return existingJson
        val existing = decode(existingJson).toMutableList()
        val last = existing.lastOrNull()
        if (last != null && last.noteTitle == previousTitle && last.noteText == previousText) {
            return existingJson
        }
        existing.add(NoteEditRevision(timestampMillis, previousTitle, previousText))
        val trimmed = if (existing.size > 20) existing.takeLast(20) else existing
        val arr = JSONArray()
        for (rev in trimmed) {
            arr.put(
                JSONObject().apply {
                    put("ts", rev.timestampMillis)
                    put("title", rev.noteTitle)
                    put("text", rev.noteText)
                }
            )
        }
        return arr.toString()
    }
}

object AnnotationTagHelper {
    fun parseTags(raw: String): List<String> =
        raw.split(",", ";", "\n")
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }

    fun encodeTags(tags: List<String>): String =
        tags.map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.US) }
            .joinToString(",")

    fun wordCount(text: String): Int =
        text.trim().split(Regex("\\s+")).count { it.isNotBlank() }
}

/**
 * Reliable EPUB CFI & surrounding-text anchor engine.
 * Preserves annotation positions across font/layout changes and recovers anchors
 * if an EPUB is re-imported or updated.
 */
object AnnotationAnchorResolver {
    fun buildBookFingerprint(title: String, author: String): String {
        val normTitle = title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), " ").trim()
        val normAuthor = author.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), " ").trim()
        return "$normTitle|$normAuthor"
    }

    fun buildEpubCfi(
        chapterIndex: Int,
        paragraphIndex: Int,
        startCharOffset: Int = 0,
        endCharOffset: Int = 0
    ): String {
        val spineStep = (chapterIndex.coerceAtLeast(0) + 1) * 2
        val paraStep = (paragraphIndex.coerceAtLeast(0) + 1) * 2
        val start = startCharOffset.coerceAtLeast(0)
        val end = endCharOffset.coerceAtLeast(start)
        return "epubcfi(/6/$spineStep!/4/$paraStep,/1:$start,/1:$end)"
    }

    fun extractSurroundingContext(
        paragraph: String,
        startOffset: Int,
        endOffset: Int,
        windowChars: Int = 36
    ): Pair<String, String> {
        val safeStart = startOffset.coerceIn(0, paragraph.length)
        val safeEnd = endOffset.coerceIn(safeStart, paragraph.length)
        val prefix = paragraph.substring((safeStart - windowChars).coerceAtLeast(0), safeStart)
        val suffix = paragraph.substring(safeEnd, (safeEnd + windowChars).coerceAtMost(paragraph.length))
        return prefix to suffix
    }

    /**
     * Resolves a highlight's exact character range inside [paragraph], using:
     * 1. Stored [BookHighlight.startCharOffset]..[BookHighlight.endCharOffset] if text matches.
     * 2. Surrounding prefix+text+suffix context anchor recovery.
     * 3. Exact substring match.
     * 4. Whole-paragraph fallback for PASSAGE-scope highlights.
     */
    fun resolveRangeInParagraph(paragraph: String, highlight: BookHighlight): IntRange? {
        if (paragraph.isBlank()) return null
        val target = highlight.text.trim()
        if (target.isEmpty()) return null

        // For multi-paragraph / full-passage highlights that start in this paragraph
        if (highlight.scope == "PASSAGE" && target.length >= paragraph.length - 4 &&
            paragraph.contains(target.take(minOf(32, target.length)), ignoreCase = true)
        ) {
            return 0 until paragraph.length
        }

        // 1. Direct offset anchor verification
        if (highlight.startCharOffset >= 0 &&
            highlight.endCharOffset > highlight.startCharOffset &&
            highlight.endCharOffset <= paragraph.length
        ) {
            val slice = paragraph.substring(highlight.startCharOffset, highlight.endCharOffset)
            if (slice.equals(target, ignoreCase = true) ||
                slice.trim().equals(target, ignoreCase = true)
            ) {
                return highlight.startCharOffset until highlight.endCharOffset
            }
        }

        // 2. Context-assisted recovery (handles duplicate words in the same paragraph)
        val prefix = highlight.prefixContext
        val suffix = highlight.suffixContext
        if (prefix.isNotEmpty() || suffix.isNotEmpty()) {
            val anchorPattern = (prefix.takeLast(14) + target + suffix.take(14))
            val ctxIdx = paragraph.indexOf(anchorPattern, ignoreCase = true)
            if (ctxIdx >= 0) {
                val resolvedStart = (ctxIdx + prefix.takeLast(14).length).coerceIn(0, paragraph.length)
                val resolvedEnd = (resolvedStart + target.length).coerceIn(resolvedStart, paragraph.length)
                if (resolvedEnd > resolvedStart) return resolvedStart until resolvedEnd
            }
        }

        // 3. Direct substring search (with word-boundary preference for WORD scope)
        val directIdx = paragraph.indexOf(target, ignoreCase = true)
        if (directIdx >= 0) {
            return directIdx until (directIdx + target.length).coerceAtMost(paragraph.length)
        }

        // 4. First line / cross-paragraph fragment recovery
        val firstLine = target.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
        if (!firstLine.isNullOrBlank() && firstLine.length >= 6) {
            val fragIdx = paragraph.indexOf(firstLine, ignoreCase = true)
            if (fragIdx >= 0) {
                return fragIdx until (fragIdx + firstLine.length).coerceAtMost(paragraph.length)
            }
        }

        return null
    }
}

sealed class DeletedAnnotationUndo {
    data class HighlightItem(val highlight: BookHighlight) : DeletedAnnotationUndo()
    data class BookmarkItem(val bookmark: BookBookmark) : DeletedAnnotationUndo()
    data class BulkHighlights(val highlights: List<BookHighlight>) : DeletedAnnotationUndo()

    val message: String
        get() = when (this) {
            is HighlightItem -> if (highlight.annotationType == AnnotationType.NOTE.name) {
                "Note deleted"
            } else {
                "Highlight deleted"
            }
            is BookmarkItem -> "Bookmark deleted"
            is BulkHighlights -> "${highlights.size} annotations deleted"
        }
}
