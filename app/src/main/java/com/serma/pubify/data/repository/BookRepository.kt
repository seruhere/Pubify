package com.serma.pubify.data.repository

import com.serma.pubify.data.db.BookDao
import com.serma.pubify.data.model.BookBookmark
import com.serma.pubify.data.model.BookHighlight
import com.serma.pubify.data.model.ConvertedBook
import com.serma.pubify.data.model.ReadingSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class BookRepository(private val bookDao: BookDao) {
    val allBooks: Flow<List<ConvertedBook>> = bookDao.getAllBooks()

    fun getBookById(id: Long): Flow<ConvertedBook?> = bookDao.getBookById(id)

    fun searchBooks(query: String): Flow<List<ConvertedBook>> = bookDao.searchBooks(query)

    suspend fun saveBook(book: ConvertedBook): Long = withContext(Dispatchers.IO) {
        bookDao.insertBook(book)
    }

    suspend fun deleteBook(book: ConvertedBook) = withContext(Dispatchers.IO) {
        try {
            val epubFile = File(book.epubFilePath)
            if (epubFile.exists()) {
                epubFile.delete()
            }
        } catch (_: Exception) {}

        book.coverImagePath?.let { path ->
            try {
                val coverFile = File(path)
                if (coverFile.exists()) {
                    coverFile.delete()
                }
            } catch (_: Exception) {}
        }

        bookDao.deleteBook(book)
    }

    suspend fun updateReadingProgress(bookId: Long, chapterIndex: Int, offset: Int) = withContext(Dispatchers.IO) {
        bookDao.updateReadingProgress(bookId, chapterIndex, offset)
    }

    suspend fun toggleFavorite(bookId: Long, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        bookDao.toggleFavorite(bookId, isFavorite)
    }

    suspend fun updateBook(book: ConvertedBook) = withContext(Dispatchers.IO) {
        bookDao.updateBook(book)
    }

    // --- Highlights & Notes ---

    fun getHighlightsForBook(bookId: Long): Flow<List<BookHighlight>> =
        bookDao.getHighlightsForBook(bookId)

    fun getAllHighlights(): Flow<List<BookHighlight>> =
        bookDao.getAllHighlights()

    suspend fun getAllHighlightsSnapshot(): List<BookHighlight> = withContext(Dispatchers.IO) {
        bookDao.getAllHighlightsSnapshot()
    }

    suspend fun getHighlightByUuid(uuid: String): BookHighlight? = withContext(Dispatchers.IO) {
        bookDao.getHighlightByUuid(uuid)
    }

    suspend fun saveHighlight(highlight: BookHighlight): Long = withContext(Dispatchers.IO) {
        bookDao.insertHighlight(highlight)
    }

    suspend fun deleteHighlight(highlight: BookHighlight) = withContext(Dispatchers.IO) {
        bookDao.softDeleteHighlightById(highlight.id)
    }

    suspend fun deleteHighlightById(id: Long) = withContext(Dispatchers.IO) {
        bookDao.softDeleteHighlightById(id)
    }

    suspend fun restoreHighlightById(id: Long) = withContext(Dispatchers.IO) {
        bookDao.restoreHighlightById(id)
    }

    suspend fun softDeleteHighlightsByIds(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) bookDao.softDeleteHighlightsByIds(ids)
    }

    suspend fun restoreHighlightsByIds(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) bookDao.restoreHighlightsByIds(ids)
    }

    suspend fun bulkUpdateHighlightColor(ids: List<Long>, colorHex: Long, colorLabel: String) = withContext(Dispatchers.IO) {
        if (ids.isNotEmpty()) bookDao.bulkUpdateHighlightColor(ids, colorHex, colorLabel)
    }

    suspend fun relinkAnnotationsForBook(fingerprint: String, bookId: Long, bookTitle: String) = withContext(Dispatchers.IO) {
        if (fingerprint.isNotBlank() && bookId > 0L) {
            bookDao.relinkHighlightsByFingerprint(fingerprint, bookId, bookTitle)
            bookDao.relinkBookmarksByFingerprint(fingerprint, bookId, bookTitle)
        }
    }

    // --- Bookmarks ---

    fun getBookmarksForBook(bookId: Long): Flow<List<BookBookmark>> =
        bookDao.getBookmarksForBook(bookId)

    fun getAllBookmarks(): Flow<List<BookBookmark>> =
        bookDao.getAllBookmarks()

    suspend fun getAllBookmarksSnapshot(): List<BookBookmark> = withContext(Dispatchers.IO) {
        bookDao.getAllBookmarksSnapshot()
    }

    suspend fun getBookmarkByUuid(uuid: String): BookBookmark? = withContext(Dispatchers.IO) {
        bookDao.getBookmarkByUuid(uuid)
    }

    suspend fun saveBookmark(bookmark: BookBookmark): Long = withContext(Dispatchers.IO) {
        bookDao.insertBookmark(bookmark)
    }

    suspend fun deleteBookmark(bookmark: BookBookmark) = withContext(Dispatchers.IO) {
        bookDao.softDeleteBookmarkById(bookmark.id)
    }

    suspend fun deleteBookmarkById(id: Long) = withContext(Dispatchers.IO) {
        bookDao.softDeleteBookmarkById(id)
    }

    suspend fun restoreBookmarkById(id: Long) = withContext(Dispatchers.IO) {
        bookDao.restoreBookmarkById(id)
    }

    suspend fun deleteBookmarkByPage(bookId: Long, pageNumber: Int) = withContext(Dispatchers.IO) {
        bookDao.deleteBookmarkByPage(bookId, pageNumber)
    }

    // --- Reading Stats ---

    suspend fun toggleBookCompleted(bookId: Long, isCompleted: Boolean) = withContext(Dispatchers.IO) {
        bookDao.toggleBookCompleted(bookId, isCompleted)
    }

    val allReadingSessions: Flow<List<ReadingSession>> =
        bookDao.getAllReadingSessions()

    fun getReadingSessionsForBook(bookId: Long): Flow<List<ReadingSession>> =
        bookDao.getReadingSessionsForBook(bookId)

    suspend fun saveReadingSession(session: ReadingSession): Long = withContext(Dispatchers.IO) {
        bookDao.insertReadingSession(session)
    }

    suspend fun deleteReadingSession(session: ReadingSession) = withContext(Dispatchers.IO) {
        bookDao.deleteReadingSession(session)
    }

    suspend fun deleteReadingSessionById(id: Long) = withContext(Dispatchers.IO) {
        bookDao.deleteReadingSessionById(id)
    }

    suspend fun clearAllReadingSessions() = withContext(Dispatchers.IO) {
        bookDao.clearAllReadingSessions()
    }
}
