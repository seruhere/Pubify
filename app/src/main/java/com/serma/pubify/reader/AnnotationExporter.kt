package com.serma.pubify.reader

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.serma.pubify.data.model.BookBookmark
import com.serma.pubify.data.model.BookHighlight
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class AnnotationExportFormat(
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val subtitle: String
) {
    TXT("Plain Text (.txt)", "txt", "text/plain", "Clean readable text list"),
    MARKDOWN("Markdown (.md)", "md", "text/markdown", "Obsidian YAML frontmatter & callouts"),
    NOTION_MD("Notion Markdown (.md)", "md", "text/markdown", "Structured callouts for Notion import"),
    PDF("Styled PDF (.pdf)", "pdf", "application/pdf", "Formatted printable reading dossier"),
    JSON("JSON (.json)", "json", "application/json", "Structured data with CFI anchors"),
    CSV("CSV Spreadsheet (.csv)", "csv", "text/csv", "Spreadsheet-ready rows & tags")
}

enum class QuoteCardTheme(
    val displayName: String,
    val topColor: Int,
    val bottomColor: Int,
    val textColor: Int,
    val accentColor: Int,
    val mutedColor: Int
) {
    MIDNIGHT_GLASS("Midnight", 0xFF0F172A.toInt(), 0xFF1E293B.toInt(), 0xFFF8FAFC.toInt(), 0xFF38BDF8.toInt(), 0xFF94A3B8.toInt()),
    WARM_PARCHMENT("Parchment", 0xFFFAF3E0.toInt(), 0xFFEDE0C8.toInt(), 0xFF2B2118.toInt(), 0xFFB45309.toInt(), 0xFF6B5B4B.toInt()),
    EMERALD_NOIR("Emerald", 0xFF062925.toInt(), 0xFF0B463F.toInt(), 0xFFECFDF5.toInt(), 0xFF34D399.toInt(), 0xFFA7F3D0.toInt()),
    ROSE_DUSK("Rose Dusk", 0xFF3B132A.toInt(), 0xFF1F0C1C.toInt(), 0xFFFFF1F2.toInt(), 0xFFFB7185.toInt(), 0xFFFDA4AF.toInt()),
    EDITORIAL_INK("Minimal", 0xFFFFFFFF.toInt(), 0xFFF3F4F6.toInt(), 0xFF111827.toInt(), 0xFF4F46E5.toInt(), 0xFF6B7280.toInt()),
    SOLAR_AMBER("Sunset", 0xFF431407.toInt(), 0xFF7C2D12.toInt(), 0xFFFFF7ED.toInt(), 0xFFFBBF24.toInt(), 0xFFFED7AA.toInt())
}

enum class QuoteCardFont(val displayName: String) {
    SERIF("Editorial Serif"),
    SANS("Modern Sans"),
    MONO("Typewriter Mono")
}

data class ParsedAnnotationBackup(
    val highlights: List<BookHighlight>,
    val bookmarks: List<BookBookmark>
)

object AnnotationExporter {

    private fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    private fun safeFileName(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]+"), "_").trim('_').ifBlank { "annotations" }.take(48)
    }

    fun formatSharePassage(
        passage: String,
        bookTitle: String,
        bookAuthor: String,
        chapterTitle: String = "",
        note: String = ""
    ): String = buildString {
        append("\"${passage.trim()}\"")
        append("\n\n— ")
        append(bookTitle.ifBlank { "Book" })
        if (bookAuthor.isNotBlank() && !bookAuthor.equals("Unknown Author", ignoreCase = true)) {
            append(", by $bookAuthor")
        }
        if (chapterTitle.isNotBlank()) {
            append(" ($chapterTitle)")
        }
        if (note.isNotBlank()) {
            append("\n\nNote: ${note.trim()}")
        }
    }

    fun buildTextExport(
        bookTitle: String,
        bookAuthor: String,
        highlights: List<BookHighlight>,
        bookmarks: List<BookBookmark>
    ): String = buildString {
        appendLine("========================================")
        appendLine(bookTitle.ifBlank { "Pubify Annotations" })
        if (bookAuthor.isNotBlank()) appendLine("Author: $bookAuthor")
        appendLine("Exported: ${formatDate(System.currentTimeMillis())}")
        appendLine("========================================")
        appendLine()

        val grouped = highlights.groupBy { it.chapterTitle.ifBlank { "Chapter ${it.chapterIndex + 1}" } }
        if (grouped.isNotEmpty()) {
            appendLine("HIGHLIGHTS & NOTES (${highlights.size})")
            appendLine()
            grouped.forEach { (chapter, items) ->
                appendLine("--- $chapter ---")
                items.forEach { item ->
                    val tagStr = item.parsedTags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" } ?: ""
                    appendLine("[${item.colorLabel} · ${item.parsedType.displayName}] (${formatDate(item.createdAtMillis)})")
                    if (item.text.isNotBlank()) appendLine("\"${item.text}\"")
                    if (item.noteTitle.isNotBlank()) appendLine("Title: ${item.noteTitle}")
                    if (item.note.isNotBlank()) appendLine("Note: ${item.note}")
                    if (tagStr.isNotBlank()) appendLine("Tags: $tagStr")
                    appendLine()
                }
            }
        }

        if (bookmarks.isNotEmpty()) {
            appendLine("BOOKMARKS (${bookmarks.size})")
            appendLine()
            bookmarks.forEach { bm ->
                appendLine("• ${bm.displayTitle} [${bm.parsedCategory.displayName}]")
                if (bm.description.isNotBlank()) appendLine("  ${bm.description}")
                if (bm.snippet.isNotBlank()) appendLine("  \"${bm.snippet}\"")
            }
        }
    }

    fun buildMarkdownExport(
        bookTitle: String,
        bookAuthor: String,
        highlights: List<BookHighlight>,
        bookmarks: List<BookBookmark>,
        forNotion: Boolean = false
    ): String = buildString {
        if (!forNotion) {
            // Obsidian YAML frontmatter
            appendLine("---")
            appendLine("title: \"${bookTitle.replace("\"", "\\\"")}\"")
            appendLine("author: \"${bookAuthor.replace("\"", "\\\"")}\"")
            appendLine("exported: ${formatDate(System.currentTimeMillis())}")
            appendLine("highlights_count: ${highlights.size}")
            appendLine("bookmarks_count: ${bookmarks.size}")
            appendLine("tags: [book-notes, epub-annotations]")
            appendLine("---")
            appendLine()
        }
        appendLine("# ${bookTitle.ifBlank { "Reading Annotations" }}")
        if (bookAuthor.isNotBlank()) appendLine("**Author:** $bookAuthor  ")
        appendLine("**Exported:** ${formatDate(System.currentTimeMillis())}")
        appendLine()

        val grouped = highlights.groupBy { it.chapterTitle.ifBlank { "Chapter ${it.chapterIndex + 1}" } }
        if (grouped.isNotEmpty()) {
            appendLine("## Highlights & Notes")
            appendLine()
            grouped.forEach { (chapter, items) ->
                appendLine("### $chapter")
                appendLine()
                items.forEach { item ->
                    if (forNotion) {
                        if (item.text.isNotBlank()) {
                            appendLine("> 💡 **${item.colorLabel}** — \"${item.text.replace("\n", " ")}\"")
                        }
                        if (item.noteTitle.isNotBlank()) appendLine("- **${item.noteTitle}**")
                        if (item.note.isNotBlank()) appendLine("- Note: ${item.note}")
                    } else {
                        val calloutType = when (item.colorLabel.lowercase(Locale.US)) {
                            "important" -> "important"
                            "disagree" -> "warning"
                            "vocabulary" -> "info"
                            "quote" -> "quote"
                            else -> "note"
                        }
                        appendLine("> [!$calloutType] ${item.colorLabel} · ${formatDate(item.createdAtMillis)}")
                        if (item.text.isNotBlank()) {
                            item.text.lines().forEach { line -> appendLine("> $line") }
                        }
                        if (item.noteTitle.isNotBlank()) appendLine("> **${item.noteTitle}**")
                        if (item.note.isNotBlank()) appendLine("> *Note:* ${item.note}")
                    }
                    if (item.parsedTags.isNotEmpty()) {
                        appendLine(item.parsedTags.joinToString(" ") { "#${it.replace(" ", "-")}" })
                    }
                    appendLine()
                }
            }
        }

        if (bookmarks.isNotEmpty()) {
            appendLine("## Bookmarks")
            appendLine()
            bookmarks.forEach { bm ->
                appendLine("- **${bm.displayTitle}** (`${bm.parsedCategory.displayName}`)")
                if (bm.description.isNotBlank()) appendLine("  - ${bm.description}")
                if (bm.snippet.isNotBlank()) appendLine("  - _\"${bm.snippet}\"_")
            }
        }
    }

    fun buildCsvExport(
        highlights: List<BookHighlight>,
        bookmarks: List<BookBookmark>
    ): String {
        fun esc(value: String): String = "\"${value.replace("\"", "\"\"")}\""
        return buildString {
            appendLine("Kind,Book,Author,Chapter,Location,CategoryOrLabel,Style,Passage,NoteTitle,Note,Tags,CFI,CreatedAt")
            highlights.forEach { h ->
                appendLine(
                    listOf(
                        esc(h.parsedType.displayName),
                        esc(h.bookTitle),
                        esc(h.bookAuthor),
                        esc(h.chapterTitle.ifBlank { "Chapter ${h.chapterIndex + 1}" }),
                        esc("Para ${h.paragraphIndex + 1} (${(h.percentage * 100).toInt()}%)"),
                        esc(h.colorLabel),
                        esc(h.parsedStyle.displayName),
                        esc(h.text),
                        esc(h.noteTitle),
                        esc(h.note),
                        esc(h.tags),
                        esc(h.epubCfi),
                        esc(formatDate(h.createdAtMillis))
                    ).joinToString(",")
                )
            }
            bookmarks.forEach { b ->
                appendLine(
                    listOf(
                        esc("Bookmark"),
                        esc(b.bookTitle),
                        esc(""),
                        esc(b.chapterTitle.ifBlank { "Chapter ${b.chapterIndex + 1}" }),
                        esc("Page ${b.pageNumber}/${b.totalBookPages}"),
                        esc(b.parsedCategory.displayName),
                        esc(""),
                        esc(b.snippet),
                        esc(b.title),
                        esc(b.description),
                        esc(""),
                        esc(b.epubCfi),
                        esc(formatDate(b.createdAtMillis))
                    ).joinToString(",")
                )
            }
        }
    }

    fun buildBackupJson(
        highlights: List<BookHighlight>,
        bookmarks: List<BookBookmark>
    ): String {
        val root = JSONObject().apply {
            put("schemaVersion", 2)
            put("exportedAtMillis", System.currentTimeMillis())
            put("app", "Pubify")
        }
        val hArray = JSONArray()
        highlights.forEach { h ->
            hArray.put(
                JSONObject().apply {
                    put("uuid", h.uuid.ifBlank { UUID.randomUUID().toString() })
                    put("bookId", h.bookId)
                    put("bookTitle", h.bookTitle)
                    put("bookAuthor", h.bookAuthor)
                    put("bookFingerprint", h.bookFingerprint)
                    put("chapterIndex", h.chapterIndex)
                    put("chapterTitle", h.chapterTitle)
                    put("paragraphIndex", h.paragraphIndex)
                    put("endChapterIndex", h.endChapterIndex)
                    put("endParagraphIndex", h.endParagraphIndex)
                    put("text", h.text)
                    put("colorHex", h.colorHex)
                    put("colorLabel", h.colorLabel)
                    put("style", h.style)
                    put("annotationType", h.annotationType)
                    put("noteTitle", h.noteTitle)
                    put("note", h.note)
                    put("tags", h.tags)
                    put("noteHistory", h.noteHistory)
                    put("scope", h.scope)
                    put("epubCfi", h.epubCfi)
                    put("startCharOffset", h.startCharOffset)
                    put("endCharOffset", h.endCharOffset)
                    put("prefixContext", h.prefixContext)
                    put("suffixContext", h.suffixContext)
                    put("percentage", h.percentage.toDouble())
                    put("createdAtMillis", h.createdAtMillis)
                    put("updatedAtMillis", h.updatedAtMillis)
                    put("isDeleted", h.isDeleted)
                    put("deletedAtMillis", h.deletedAtMillis)
                }
            )
        }
        val bArray = JSONArray()
        bookmarks.forEach { b ->
            bArray.put(
                JSONObject().apply {
                    put("uuid", b.uuid.ifBlank { UUID.randomUUID().toString() })
                    put("bookId", b.bookId)
                    put("bookTitle", b.bookTitle)
                    put("bookFingerprint", b.bookFingerprint)
                    put("chapterIndex", b.chapterIndex)
                    put("chapterTitle", b.chapterTitle)
                    put("paragraphIndex", b.paragraphIndex)
                    put("pageNumber", b.pageNumber)
                    put("totalBookPages", b.totalBookPages)
                    put("scrollOffsetFraction", b.scrollOffsetFraction.toDouble())
                    put("percentage", b.percentage.toDouble())
                    put("title", b.title)
                    put("description", b.description)
                    put("category", b.category)
                    put("snippet", b.snippet)
                    put("epubCfi", b.epubCfi)
                    put("createdAtMillis", b.createdAtMillis)
                    put("updatedAtMillis", b.updatedAtMillis)
                    put("isDeleted", b.isDeleted)
                    put("deletedAtMillis", b.deletedAtMillis)
                }
            )
        }
        root.put("highlights", hArray)
        root.put("bookmarks", bArray)
        return root.toString(2)
    }

    fun parseBackupJson(rawJson: String): ParsedAnnotationBackup {
        val root = JSONObject(rawJson)
        val highlights = mutableListOf<BookHighlight>()
        val hArr = root.optJSONArray("highlights") ?: JSONArray()
        for (i in 0 until hArr.length()) {
            val o = hArr.optJSONObject(i) ?: continue
            highlights.add(
                BookHighlight(
                    uuid = o.optString("uuid", UUID.randomUUID().toString()),
                    bookId = o.optLong("bookId", 0L),
                    bookTitle = o.optString("bookTitle", ""),
                    bookAuthor = o.optString("bookAuthor", ""),
                    bookFingerprint = o.optString("bookFingerprint", ""),
                    chapterIndex = o.optInt("chapterIndex", 0),
                    chapterTitle = o.optString("chapterTitle", ""),
                    paragraphIndex = o.optInt("paragraphIndex", 0),
                    endChapterIndex = o.optInt("endChapterIndex", o.optInt("chapterIndex", 0)),
                    endParagraphIndex = o.optInt("endParagraphIndex", o.optInt("paragraphIndex", 0)),
                    text = o.optString("text", ""),
                    colorHex = o.optLong("colorHex", 0xFFFFEB3B),
                    colorLabel = o.optString("colorLabel", "Important"),
                    style = o.optString("style", "BACKGROUND"),
                    annotationType = o.optString("annotationType", "HIGHLIGHT"),
                    noteTitle = o.optString("noteTitle", ""),
                    note = o.optString("note", ""),
                    tags = o.optString("tags", ""),
                    noteHistory = o.optString("noteHistory", ""),
                    scope = o.optString("scope", "PASSAGE"),
                    epubCfi = o.optString("epubCfi", ""),
                    startCharOffset = o.optInt("startCharOffset", -1),
                    endCharOffset = o.optInt("endCharOffset", -1),
                    prefixContext = o.optString("prefixContext", ""),
                    suffixContext = o.optString("suffixContext", ""),
                    percentage = o.optDouble("percentage", 0.0).toFloat(),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
                    isDeleted = o.optBoolean("isDeleted", false),
                    deletedAtMillis = o.optLong("deletedAtMillis", 0L)
                )
            )
        }
        val bookmarks = mutableListOf<BookBookmark>()
        val bArr = root.optJSONArray("bookmarks") ?: JSONArray()
        for (i in 0 until bArr.length()) {
            val o = bArr.optJSONObject(i) ?: continue
            bookmarks.add(
                BookBookmark(
                    uuid = o.optString("uuid", UUID.randomUUID().toString()),
                    bookId = o.optLong("bookId", 0L),
                    bookTitle = o.optString("bookTitle", ""),
                    bookFingerprint = o.optString("bookFingerprint", ""),
                    chapterIndex = o.optInt("chapterIndex", 0),
                    chapterTitle = o.optString("chapterTitle", ""),
                    paragraphIndex = o.optInt("paragraphIndex", -1),
                    pageNumber = o.optInt("pageNumber", 1),
                    totalBookPages = o.optInt("totalBookPages", 1),
                    scrollOffsetFraction = o.optDouble("scrollOffsetFraction", 0.0).toFloat(),
                    percentage = o.optDouble("percentage", 0.0).toFloat(),
                    title = o.optString("title", ""),
                    description = o.optString("description", ""),
                    category = o.optString("category", "GENERAL"),
                    snippet = o.optString("snippet", ""),
                    epubCfi = o.optString("epubCfi", ""),
                    createdAtMillis = o.optLong("createdAtMillis", System.currentTimeMillis()),
                    updatedAtMillis = o.optLong("updatedAtMillis", System.currentTimeMillis()),
                    isDeleted = o.optBoolean("isDeleted", false),
                    deletedAtMillis = o.optLong("deletedAtMillis", 0L)
                )
            )
        }
        return ParsedAnnotationBackup(highlights, bookmarks)
    }

    fun exportAndShareFile(
        context: Context,
        format: AnnotationExportFormat,
        bookTitle: String,
        bookAuthor: String,
        highlights: List<BookHighlight>,
        bookmarks: List<BookBookmark>
    ): Result<File> = runCatching {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val baseName = "${safeFileName(bookTitle)}_annotations_${System.currentTimeMillis()}.${format.extension}"
        val outFile = File(exportDir, baseName)

        when (format) {
            AnnotationExportFormat.TXT -> {
                outFile.writeText(buildTextExport(bookTitle, bookAuthor, highlights, bookmarks))
            }
            AnnotationExportFormat.MARKDOWN -> {
                outFile.writeText(buildMarkdownExport(bookTitle, bookAuthor, highlights, bookmarks, forNotion = false))
            }
            AnnotationExportFormat.NOTION_MD -> {
                outFile.writeText(buildMarkdownExport(bookTitle, bookAuthor, highlights, bookmarks, forNotion = true))
            }
            AnnotationExportFormat.JSON -> {
                outFile.writeText(buildBackupJson(highlights, bookmarks))
            }
            AnnotationExportFormat.CSV -> {
                outFile.writeText(buildCsvExport(highlights, bookmarks))
            }
            AnnotationExportFormat.PDF -> {
                writeAnnotationsPdf(outFile, bookTitle, bookAuthor, highlights, bookmarks)
            }
        }

        shareFileViaChooser(context, outFile, format.mimeType, "Export ${format.displayName}")
        outFile
    }

    fun shareBackupJson(context: Context, backupJson: String): Result<File> = runCatching {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportDir, "pubify_annotations_backup_${System.currentTimeMillis()}.json")
        outFile.writeText(backupJson)
        shareFileViaChooser(context, outFile, "application/json", "Backup Annotations JSON")
        outFile
    }

    private fun writeAnnotationsPdf(
        outFile: File,
        bookTitle: String,
        bookAuthor: String,
        highlights: List<BookHighlight>,
        bookmarks: List<BookBookmark>
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 44f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF111827.toInt()
            textSize = 20f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF4B5563.toInt()
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val chapterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1F2937.toInt()
            textSize = 13.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF1E293B.toInt()
            textSize = 11f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF374151.toInt()
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
        val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG)

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = margin

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - margin) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = margin
            }
        }

        fun drawWrapped(text: String, paint: TextPaint, xOffset: Float = 0f, width: Int = contentWidth): Float {
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, (width - xOffset.toInt()).coerceAtLeast(80))
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.18f)
                .build()
            ensureSpace(layout.height.toFloat() + 6f)
            canvas.save()
            canvas.translate(margin + xOffset, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + 6f
            return layout.height.toFloat()
        }

        drawWrapped(bookTitle.ifBlank { "Reading Annotations" }, titlePaint)
        drawWrapped("${bookAuthor.ifBlank { "Pubify Reader" }}  •  Exported ${formatDate(System.currentTimeMillis())}", subtitlePaint)
        y += 10f

        val grouped = highlights.groupBy { it.chapterTitle.ifBlank { "Chapter ${it.chapterIndex + 1}" } }
        grouped.forEach { (chapter, items) ->
            ensureSpace(44f)
            drawWrapped(chapter, chapterPaint)
            y += 2f
            items.forEach { item ->
                val startY = y
                accentBarPaint.color = item.colorHex.toInt()
                if (item.text.isNotBlank()) {
                    drawWrapped("\"${item.text}\"", bodyPaint, xOffset = 12f)
                }
                if (item.noteTitle.isNotBlank()) {
                    drawWrapped(item.noteTitle, chapterPaint, xOffset = 12f)
                }
                if (item.note.isNotBlank()) {
                    drawWrapped("Note: ${item.note}", notePaint, xOffset = 12f)
                }
                val meta = buildString {
                    append(item.colorLabel)
                    if (item.parsedTags.isNotEmpty()) {
                        append("  •  ")
                        append(item.parsedTags.joinToString(" ") { "#$it" })
                    }
                    append("  •  ${formatDate(item.createdAtMillis)}")
                }
                drawWrapped(meta, subtitlePaint, xOffset = 12f)
                if (y > startY) {
                    canvas.drawRoundRect(
                        RectF(margin, startY + 2f, margin + 4f, (y - 6f).coerceAtLeast(startY + 12f)),
                        2f, 2f, accentBarPaint
                    )
                }
                y += 8f
            }
            y += 6f
        }

        if (bookmarks.isNotEmpty()) {
            ensureSpace(40f)
            drawWrapped("Bookmarks (${bookmarks.size})", chapterPaint)
            bookmarks.forEach { bm ->
                drawWrapped("• ${bm.displayTitle} [${bm.parsedCategory.displayName}]", bodyPaint)
                if (bm.description.isNotBlank()) drawWrapped(bm.description, notePaint, xOffset = 12f)
                if (bm.snippet.isNotBlank()) drawWrapped("\"${bm.snippet}\"", subtitlePaint, xOffset = 12f)
                y += 4f
            }
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { fos -> pdf.writeTo(fos) }
        pdf.close()
    }

    /**
     * Renders a crisp 1080x1350 social-ready quote card Bitmap.
     */
    fun renderQuoteCardBitmap(
        quoteText: String,
        bookTitle: String,
        bookAuthor: String,
        chapterTitle: String,
        theme: QuoteCardTheme,
        font: QuoteCardFont,
        showAttribution: Boolean = true,
        accentHexOverride: Long? = null
    ): Bitmap {
        val width = 1080
        val height = 1350
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, width.toFloat(), height.toFloat(),
                theme.topColor, theme.bottomColor, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

        val accentColor = accentHexOverride?.toInt() ?: theme.accentColor

        // Subtle decorative outer frame
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = accentColor
            alpha = 72
        }
        canvas.drawRoundRect(RectF(56f, 56f, width - 56f, height - 56f), 42f, 42f, framePaint)

        // Opening quotation mark
        val typefaceBase = when (font) {
            QuoteCardFont.SERIF -> Typeface.SERIF
            QuoteCardFont.SANS -> Typeface.SANS_SERIF
            QuoteCardFont.MONO -> Typeface.MONOSPACE
        }
        val markPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 180f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            alpha = 180
        }
        canvas.drawText("“", 104f, 250f, markPaint)

        // Adaptive quote typography based on length
        val cleanedQuote = quoteText.trim().take(520)
        val quoteFontSize = when {
            cleanedQuote.length < 90 -> 58f
            cleanedQuote.length < 180 -> 48f
            cleanedQuote.length < 320 -> 40f
            else -> 34f
        }
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.textColor
            textSize = quoteFontSize
            typeface = Typeface.create(typefaceBase, Typeface.NORMAL)
        }
        val quoteLayout = StaticLayout.Builder.obtain(
            cleanedQuote, 0, cleanedQuote.length, quotePaint, width - 216
        )
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(10f, 1.25f)
            .build()

        val quoteTop = ((height - 320 - quoteLayout.height) / 2f).coerceIn(270f, 480f)
        canvas.save()
        canvas.translate(108f, quoteTop)
        quoteLayout.draw(canvas)
        canvas.restore()

        // Accent divider line
        val dividerY = (quoteTop + quoteLayout.height + 64f).coerceAtMost(height - 260f)
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
        }
        canvas.drawRoundRect(RectF(108f, dividerY, 224f, dividerY + 8f), 4f, 4f, barPaint)

        if (showAttribution) {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.textColor
                textSize = 34f
                typeface = Typeface.create(typefaceBase, Typeface.BOLD)
            }
            val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.mutedColor
                textSize = 26f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val titleLayout = StaticLayout.Builder.obtain(
                bookTitle.ifBlank { "Untitled Book" }, 0, bookTitle.ifBlank { "Untitled Book" }.length, titlePaint, width - 216
            ).setMaxLines(2).build()

            canvas.save()
            canvas.translate(108f, dividerY + 34f)
            titleLayout.draw(canvas)
            canvas.restore()

            val subLine = buildString {
                if (bookAuthor.isNotBlank() && !bookAuthor.equals("Unknown Author", ignoreCase = true)) {
                    append(bookAuthor)
                }
                if (chapterTitle.isNotBlank()) {
                    if (isNotEmpty()) append("  •  ")
                    append(chapterTitle)
                }
            }
            if (subLine.isNotBlank()) {
                canvas.drawText(subLine.take(56), 108f, dividerY + 34f + titleLayout.height + 38f, metaPaint)
            }
        }

        // Subtle Pubify signature footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = theme.mutedColor
            textSize = 22f
            alpha = 150
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("PUBIFY READER", 108f, height - 96f, footerPaint)

        return bmp
    }

    fun shareQuoteCardImage(context: Context, bitmap: Bitmap, bookTitle: String): Result<File> = runCatching {
        val dir = File(context.cacheDir, "quote_cards").apply { mkdirs() }
        val file = File(dir, "${safeFileName(bookTitle)}_quote_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        shareFileViaChooser(context, file, "image/png", "Share Quote Card")
        file
    }

    private fun shareFileViaChooser(context: Context, file: File, mimeType: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
