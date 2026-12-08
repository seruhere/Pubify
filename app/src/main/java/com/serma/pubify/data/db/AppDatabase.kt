package com.serma.pubify.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.serma.pubify.data.model.BookBookmark
import com.serma.pubify.data.model.BookHighlight
import com.serma.pubify.data.model.ConvertedBook
import com.serma.pubify.data.model.ReadingSession

@Database(
    entities = [ConvertedBook::class, BookHighlight::class, BookBookmark::class, ReadingSession::class],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun bookDao(): BookDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            db.query("PRAGMA table_info($table)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx).equals(column, ignoreCase = true)) {
                        return true
                    }
                }
            }
            return false
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            definition: String
        ) {
            if (!hasColumn(db, table, column)) {
                db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "book_highlights", "scope", "TEXT NOT NULL DEFAULT 'PASSAGE'")
                addColumnIfMissing(db, "converted_books", "deviceSavedPath", "TEXT")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // BookHighlight annotation system columns
                addColumnIfMissing(db, "book_highlights", "uuid", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "bookAuthor", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "bookFingerprint", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "endChapterIndex", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "book_highlights", "endParagraphIndex", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "book_highlights", "colorLabel", "TEXT NOT NULL DEFAULT 'Important'")
                addColumnIfMissing(db, "book_highlights", "style", "TEXT NOT NULL DEFAULT 'BACKGROUND'")
                addColumnIfMissing(db, "book_highlights", "annotationType", "TEXT NOT NULL DEFAULT 'HIGHLIGHT'")
                addColumnIfMissing(db, "book_highlights", "noteTitle", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "tags", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "noteHistory", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "epubCfi", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "startCharOffset", "INTEGER NOT NULL DEFAULT -1")
                addColumnIfMissing(db, "book_highlights", "endCharOffset", "INTEGER NOT NULL DEFAULT -1")
                addColumnIfMissing(db, "book_highlights", "prefixContext", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "suffixContext", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_highlights", "percentage", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "book_highlights", "updatedAtMillis", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "book_highlights", "isDeleted", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "book_highlights", "deletedAtMillis", "INTEGER NOT NULL DEFAULT 0")

                // Backfill endChapterIndex/endParagraphIndex/updatedAtMillis for legacy rows
                db.execSQL("UPDATE book_highlights SET endChapterIndex = chapterIndex, endParagraphIndex = paragraphIndex WHERE endChapterIndex = 0 AND chapterIndex > 0")
                db.execSQL("UPDATE book_highlights SET updatedAtMillis = createdAtMillis WHERE updatedAtMillis = 0")

                // BookBookmark annotation system columns
                addColumnIfMissing(db, "book_bookmarks", "uuid", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_bookmarks", "bookFingerprint", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_bookmarks", "paragraphIndex", "INTEGER NOT NULL DEFAULT -1")
                addColumnIfMissing(db, "book_bookmarks", "percentage", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "book_bookmarks", "title", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_bookmarks", "description", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_bookmarks", "category", "TEXT NOT NULL DEFAULT 'GENERAL'")
                addColumnIfMissing(db, "book_bookmarks", "epubCfi", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "book_bookmarks", "updatedAtMillis", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "book_bookmarks", "isDeleted", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "book_bookmarks", "deletedAtMillis", "INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE book_bookmarks SET updatedAtMillis = createdAtMillis WHERE updatedAtMillis = 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "pdf_epub_database"
                )
                    .addMigrations(MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
