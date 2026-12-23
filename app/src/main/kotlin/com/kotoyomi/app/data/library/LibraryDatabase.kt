package com.kotoyomi.app.data.library

import androidx.room3.AutoMigration
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Transaction
import com.kotoyomi.app.data.backup.BackupDao
import com.kotoyomi.app.data.reading.ReadingDao
import com.kotoyomi.app.data.reading.ReadingDay
import com.kotoyomi.app.data.reading.Ribbon
import com.kotoyomi.app.data.words.SavedWord
import com.kotoyomi.app.data.words.WordDao
import kotlinx.coroutines.flow.Flow

/**
 * After any change to the tables, raise the version and add a migration, or people lose their books
 * and places. Never use fallbackToDestructiveMigration, which deletes them. UpgradeTest checks this.
 */
@Database(
  entities =
    [
      Book::class,
      Chapter::class,
      Category::class,
      BookCategory::class,
      Ribbon::class,
      ReadingDay::class,
      SavedWord::class,
    ],
  version = 2,
  autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class LibraryDatabase : RoomDatabase() {
  abstract fun bookDao(): BookDao

  abstract fun readingDao(): ReadingDao

  abstract fun wordDao(): WordDao

  abstract fun backupDao(): BackupDao
}

@Dao
abstract class BookDao {
  @Query("SELECT * FROM books") abstract fun observeBooks(): Flow<List<Book>>

  @Query("SELECT * FROM books WHERE id = :id") abstract fun observeBook(id: Long): Flow<Book?>

  @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY position")
  abstract fun observeChapters(bookId: Long): Flow<List<Chapter>>

  @Query("SELECT EXISTS(SELECT 1 FROM books WHERE contentHash = :contentHash)")
  abstract suspend fun contains(contentHash: String): Boolean

  /** [chapters] get the new book's id, so theirs is ignored. */
  @Transaction
  open suspend fun insert(book: Book, chapters: List<Chapter>): Long {
    val id = insertBook(book)
    insertChapters(chapters.map { it.copy(bookId = id) })
    return id
  }

  @Insert protected abstract suspend fun insertBook(book: Book): Long

  @Insert protected abstract suspend fun insertChapters(chapters: List<Chapter>)

  @Query("DELETE FROM books WHERE id = :id") abstract suspend fun delete(id: Long)

  @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
  abstract fun observeCategories(): Flow<List<Category>>

  @Query("SELECT * FROM book_categories") abstract fun observeBookCategories(): Flow<List<BookCategory>>

  @Query("SELECT * FROM categories WHERE name = :name")
  abstract suspend fun categoryNamed(name: String): Category?

  /** Does nothing when the name is already taken. */
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  abstract suspend fun insertCategory(category: Category)

  @Query("UPDATE OR IGNORE categories SET name = :name WHERE id = :id")
  abstract suspend fun renameCategory(id: Long, name: String)

  @Query("DELETE FROM categories WHERE id = :id") abstract suspend fun deleteCategory(id: Long)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  abstract suspend fun addToCategory(entry: BookCategory)

  @Query("DELETE FROM book_categories WHERE bookId = :bookId AND categoryId = :categoryId")
  abstract suspend fun removeFromCategory(bookId: Long, categoryId: Long)
}
