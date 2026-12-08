package com.serma.pubify.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "book_bookmarks")
data class BookBookmark(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val bookId: Long,
    val bookTitle: String = "",
    val bookFingerprint: String = "",
    val chapterIndex: Int,
    val chapterTitle: String = "",
    val paragraphIndex: Int = -1,
    val pageNumber: Int,
    val totalBookPages: Int,
    val scrollOffsetFraction: Float = 0f,
    val percentage: Float = 0f,
    val title: String = "",
    val description: String = "",
    val category: String = "GENERAL", // GENERAL, FAVORITE, STUDY, REVIEW, QUOTE
    val snippet: String = "",
    val epubCfi: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val deletedAtMillis: Long = 0L
) {
    val parsedCategory: BookmarkCategory
        get() = BookmarkCategory.fromString(category)

    val displayTitle: String
        get() = title.ifBlank {
            val pct = if (percentage > 0f) {
                "${(percentage * 100).toInt()}%"
            } else if (totalBookPages > 0) {
                "${((pageNumber.toFloat() / totalBookPages.coerceAtLeast(1)) * 100).toInt()}%"
            } else {
                ""
            }
            buildString {
                append(chapterTitle.ifBlank { "Chapter ${chapterIndex + 1}" })
                append(" · p.$pageNumber")
                if (pct.isNotBlank()) append(" ($pct)")
            }
        }
}
