package com.serma.pubify.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.serma.pubify.data.model.BookBookmark
import com.serma.pubify.data.model.BookHighlight
import com.serma.pubify.data.model.ConvertedBook
import com.serma.pubify.data.model.ReadingSession
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {
    @Query("SELECT * FROM converted_books ORDER BY convertedAtMillis DESC")
    fun getAllBooks(): Flow<List<ConvertedBook>>

    @Query("SELECT * FROM converted_books WHERE id = :id")
    fun getBookById(id: Long): Flow<ConvertedBook?>

    @Query("SELECT * FROM converted_books WHERE title LIKE '%' || :query || '%' OR author LIKE '%' || :query || '%' ORDER BY convertedAtMillis DESC")
    fun searchBooks(query: String): Flow<List<ConvertedBook>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBook(book: ConvertedBook): Long

    @Update
    suspend fun updateBook(book: ConvertedBook)

    @Delete
    suspend fun deleteBook(book: ConvertedBook)

    @Query("DELETE FROM converted_books WHERE id = :id")
    suspend fun deleteBookById(id: Long)

    @Query("UPDATE converted_books SET lastReadChapterIndex = :chapterIndex, lastReadScrollOffset = :offset WHERE id = :bookId")
    suspend fun updateReadingProgress(bookId: Long, chapterIndex: Int, offset: Int)

    @Query("UPDATE converted_books SET isFavorite = :isFavorite WHERE id = :bookId")
    suspend fun toggleFavorite(bookId: Long, isFavorite: Boolean)

    @Query("UPDATE converted_books SET isCompleted = :isCompleted WHERE id = :bookId")
    suspend fun toggleBookCompleted(bookId: Long, isCompleted: Boolean)

    // --- Highlights & Personal Notes (soft-delete aware) ---

    @Query("SELECT * FROM book_highlights WHERE bookId = :bookId AND isDeleted = 0 ORDER BY chapterIndex ASC, paragraphIndex ASC, startCharOffset ASC, createdAtMillis ASC")
    fun getHighlightsForBook(bookId: Long): Flow<List<BookHighlight>>

    @Query("SELECT * FROM book_highlights WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC, createdAtMillis DESC")
    fun getAllHighlights(): Flow<List<BookHighlight>>

    @Query("SELECT * FROM book_highlights ORDER BY updatedAtMillis DESC")
    suspend fun getAllHighlightsSnapshot(): List<BookHighlight>

    @Query("SELECT * FROM book_highlights WHERE id = :id LIMIT 1")
    suspend fun getHighlightById(id: Long): BookHighlight?

    @Query("SELECT * FROM book_highlights WHERE uuid = :uuid LIMIT 1")
    suspend fun getHighlightByUuid(uuid: String): BookHighlight?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHighlight(highlight: BookHighlight): Long

    @Delete
    suspend fun deleteHighlight(highlight: BookHighlight)

    @Query("UPDATE book_highlights SET isDeleted = 1, deletedAtMillis = :deletedAt, updatedAtMillis = :deletedAt WHERE id = :id")
    suspend fun softDeleteHighlightById(id: Long, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE book_highlights SET isDeleted = 0, deletedAtMillis = 0, updatedAtMillis = :restoredAt WHERE id = :id")
    suspend fun restoreHighlightById(id: Long, restoredAt: Long = System.currentTimeMillis())

    @Query("UPDATE book_highlights SET isDeleted = 1, deletedAtMillis = :deletedAt, updatedAtMillis = :deletedAt WHERE id IN (:ids)")
    suspend fun softDeleteHighlightsByIds(ids: List<Long>, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE book_highlights SET isDeleted = 0, deletedAtMillis = 0, updatedAtMillis = :restoredAt WHERE id IN (:ids)")
    suspend fun restoreHighlightsByIds(ids: List<Long>, restoredAt: Long = System.currentTimeMillis())

    @Query("UPDATE book_highlights SET colorHex = :colorHex, colorLabel = :colorLabel, updatedAtMillis = :updatedAt WHERE id IN (:ids)")
    suspend fun bulkUpdateHighlightColor(
        ids: List<Long>,
        colorHex: Long,
        colorLabel: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE book_highlights SET bookId = :newBookId, bookTitle = :newBookTitle, updatedAtMillis = :updatedAt WHERE bookFingerprint = :fingerprint AND bookFingerprint != '' AND bookId != :newBookId")
    suspend fun relinkHighlightsByFingerprint(
        fingerprint: String,
        newBookId: Long,
        newBookTitle: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM book_highlights WHERE id = :id")
    suspend fun deleteHighlightById(id: Long)

    // --- Bookmarks (soft-delete aware) ---

    @Query("SELECT * FROM book_bookmarks WHERE bookId = :bookId AND isDeleted = 0 ORDER BY chapterIndex ASC, pageNumber ASC, createdAtMillis ASC")
    fun getBookmarksForBook(bookId: Long): Flow<List<BookBookmark>>

    @Query("SELECT * FROM book_bookmarks WHERE isDeleted = 0 ORDER BY updatedAtMillis DESC, createdAtMillis DESC")
    fun getAllBookmarks(): Flow<List<BookBookmark>>

    @Query("SELECT * FROM book_bookmarks ORDER BY updatedAtMillis DESC")
    suspend fun getAllBookmarksSnapshot(): List<BookBookmark>

    @Query("SELECT * FROM book_bookmarks WHERE uuid = :uuid LIMIT 1")
    suspend fun getBookmarkByUuid(uuid: String): BookBookmark?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookBookmark): Long

    @Delete
    suspend fun deleteBookmark(bookmark: BookBookmark)

    @Query("UPDATE book_bookmarks SET isDeleted = 1, deletedAtMillis = :deletedAt, updatedAtMillis = :deletedAt WHERE id = :id")
    suspend fun softDeleteBookmarkById(id: Long, deletedAt: Long = System.currentTimeMillis())

    @Query("UPDATE book_bookmarks SET isDeleted = 0, deletedAtMillis = 0, updatedAtMillis = :restoredAt WHERE id = :id")
    suspend fun restoreBookmarkById(id: Long, restoredAt: Long = System.currentTimeMillis())

    @Query("UPDATE book_bookmarks SET bookId = :newBookId, bookTitle = :newBookTitle, updatedAtMillis = :updatedAt WHERE bookFingerprint = :fingerprint AND bookFingerprint != '' AND bookId != :newBookId")
    suspend fun relinkBookmarksByFingerprint(
        fingerprint: String,
        newBookId: Long,
        newBookTitle: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM book_bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("DELETE FROM book_bookmarks WHERE bookId = :bookId AND pageNumber = :pageNumber")
    suspend fun deleteBookmarkByPage(bookId: Long, pageNumber: Int)

    // --- Reading Sessions ---

    @Query("SELECT * FROM reading_sessions ORDER BY timestampMillis DESC")
    fun getAllReadingSessions(): Flow<List<ReadingSession>>

    @Query("SELECT * FROM reading_sessions WHERE bookId = :bookId ORDER BY timestampMillis DESC")
    fun getReadingSessionsForBook(bookId: Long): Flow<List<ReadingSession>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReadingSession(session: ReadingSession): Long

    @Delete
    suspend fun deleteReadingSession(session: ReadingSession)

    @Query("DELETE FROM reading_sessions WHERE id = :id")
    suspend fun deleteReadingSessionById(id: Long)

    @Query("DELETE FROM reading_sessions")
    suspend fun clearAllReadingSessions()
}
