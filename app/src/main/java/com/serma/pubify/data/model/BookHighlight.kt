package com.serma.pubify.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "book_highlights")
data class BookHighlight(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val bookId: Long,
    val bookTitle: String = "",
    val bookAuthor: String = "",
    val bookFingerprint: String = "",
    val chapterIndex: Int,
    val chapterTitle: String = "",
    val paragraphIndex: Int,
    val endChapterIndex: Int = chapterIndex,
    val endParagraphIndex: Int = paragraphIndex,
    val text: String,
    val colorHex: Long = 0xFFFFEB3B, // Default yellow (0xFFFFEB3B)
    val colorLabel: String = "Important",
    val style: String = "BACKGROUND", // BACKGROUND, UNDERLINE, WAVY_UNDERLINE, STRIKETHROUGH
    val annotationType: String = "HIGHLIGHT", // HIGHLIGHT, NOTE, VOCABULARY
    val noteTitle: String = "",
    val note: String = "",
    val tags: String = "", // Comma-separated tags
    val noteHistory: String = "", // JSON array of NoteEditRevision
    val scope: String = "PASSAGE", // WORD, SENTENCE, LINE, PASSAGE, CROSS_CHAPTER, STANDALONE
    val epubCfi: String = "",
    val startCharOffset: Int = -1,
    val endCharOffset: Int = -1,
    val prefixContext: String = "",
    val suffixContext: String = "",
    val percentage: Float = 0f,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long = 0L
) {
    val parsedTags: List<String>
        get() = AnnotationTagHelper.parseTags(tags)

    val parsedStyle: HighlightStyle
        get() = HighlightStyle.fromString(style)

    val parsedType: AnnotationType
        get() = AnnotationType.fromString(annotationType)

    val hasNote: Boolean
        get() = note.isNotBlank() || noteTitle.isNotBlank() || parsedType == AnnotationType.NOTE

    val noteWordCount: Int
        get() = AnnotationTagHelper.wordCount(note)
}
