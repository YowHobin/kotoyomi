package com.kotoyomi.app.data.backup

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import androidx.room3.Upsert
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.BookCategory
import com.kotoyomi.app.data.library.Category
import com.kotoyomi.app.data.library.Chapter
import com.kotoyomi.app.data.reading.ReadingDay
import com.kotoyomi.app.data.reading.Ribbon
import com.kotoyomi.app.data.words.SavedWord
import kotlin.math.abs

@Dao
abstract class BackupDao {
  @Query("SELECT * FROM books") protected abstract suspend fun books(): List<Book>

  @Query("SELECT * FROM chapters") protected abstract suspend fun chapters(): List<Chapter>

  @Query("SELECT * FROM categories") protected abstract suspend fun categories(): List<Category>

  @Query("SELECT * FROM book_categories")
  protected abstract suspend fun bookCategories(): List<BookCategory>

  @Query("SELECT * FROM ribbons") protected abstract suspend fun ribbons(): List<Ribbon>

  @Query("SELECT * FROM reading_days") protected abstract suspend fun days(): List<ReadingDay>

  @Query("SELECT * FROM reading_days WHERE day = :day")
  protected abstract suspend fun daysOn(day: Long): List<ReadingDay>

  @Query("SELECT * FROM saved_words") protected abstract suspend fun words(): List<SavedWord>

  @Insert protected abstract suspend fun insert(book: Book): Long

  @Update protected abstract suspend fun update(book: Book)

  @Insert protected abstract suspend fun insertChapters(chapters: List<Chapter>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  protected abstract suspend fun insertCategories(categories: List<Category>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  protected abstract suspend fun insertBookCategories(entries: List<BookCategory>)

  @Insert protected abstract suspend fun insertRibbons(ribbons: List<Ribbon>)

  @Insert protected abstract suspend fun insertWords(words: List<SavedWord>)

  @Upsert protected abstract suspend fun save(day: ReadingDay)

  @Query("DELETE FROM reading_days WHERE bookId = :bookId AND day = :day")
  protected abstract suspend fun deleteDay(bookId: Long, day: Long)

  /** Reads everything at one moment, so that the parts fit together. */
  @Transaction
  open suspend fun read() =
    BackupContents(
      version = BackupContents.VERSION,
      books = books(),
      chapters = chapters(),
      categories = categories(),
      bookCategories = bookCategories(),
      ribbons = ribbons(),
      days = days(),
      words = words(),
    )

  /**
   * Adds what is in [backup] to what is already here. Restoring the same backup twice changes
   * nothing. [folders] holds the restored files of new books, by their id in the backup. Books
   * without files are left out.
   */
  @Transaction
  open suspend fun merge(backup: BackupContents, folders: Map<Long, RestoredFiles>): Merged {
    val present = books().associateBy(Book::contentHash)
    val newIds = mutableMapOf<Long, Long>()
    val used = mutableSetOf<Long>()
    for (book in backup.books) {
      val here = present[book.contentHash]
      if (here != null) {
        newIds[book.id] = here.id
        if ((book.openedAt ?: 0) > (here.openedAt ?: 0)) {
          update(
            here.copy(
              place = book.place,
              chapter = book.chapter,
              progress = book.progress,
              openedAt = book.openedAt,
            )
          )
        }
      } else {
        val files = folders[book.id] ?: continue
        newIds[book.id] =
          insert(book.copy(id = 0, folder = files.folder, hasCover = files.hasCover))
        used += book.id
      }
    }
    insertChapters(
      backup.chapters
        .filter { it.bookId in used }
        .map { it.copy(bookId = newIds.getValue(it.bookId)) }
    )
    mergeCategories(backup, newIds)

    val ribbonsHere = ribbons().map { it.bookId to it.place }.toSet()
    insertRibbons(
      backup.ribbons
        .mapNotNull { ribbon -> newIds[ribbon.bookId]?.let { ribbon.copy(id = 0, bookId = it) } }
        .filter { it.bookId to it.place !in ribbonsHere }
    )
    val wordsHere = words().map { it.word to it.savedAt }.toSet()
    insertWords(
      backup.words
        .filter { it.word to it.savedAt !in wordsHere }
        .map { it.copy(id = 0, bookId = newIds[it.bookId]) }
    )
    mergeDays(backup.days, newIds)
    return Merged(added = used, missing = backup.books.count { it.id !in newIds })
  }

  private suspend fun mergeCategories(backup: BackupContents, newBookIds: Map<Long, Long>) {
    insertCategories(backup.categories.map { it.copy(id = 0) })
    val byName = categories().associateBy(Category::name)
    val newIds = backup.categories.associate { it.id to byName[it.name]?.id }
    insertBookCategories(
      backup.bookCategories.mapNotNull { entry ->
        val book = newBookIds[entry.bookId]
        val category = newIds[entry.categoryId]
        if (book == null || category == null) null else BookCategory(book, category)
      }
    )
  }

  private suspend fun mergeDays(days: List<ReadingDay>, newIds: Map<Long, Long>) {
    val booksHere = books().map(Book::id).toSet()
    for (day in days) {
      // Days of removed books only count for statistics. A negative id never gets in the way of a
      // real book.
      val id = newIds[day.bookId] ?: -abs(day.bookId)
      val sameDay = daysOn(day.day)
      // The book may have been removed here after the backup was made. Its days stayed behind.
      val leftBehind =
        sameDay.find { it.lastReadAt == day.lastReadAt && it.bookId !in booksHere }
      if (leftBehind != null) deleteDay(leftBehind.bookId, leftBehind.day)
      val here = sameDay.find { it.bookId == id }
      val latest = if (here != null && here.lastReadAt > day.lastReadAt) here else day
      save(latest.copy(bookId = id, seconds = maxOf(day.seconds, here?.seconds ?: 0)))
    }
  }
}

data class RestoredFiles(val folder: String, val hasCover: Boolean)

/** [added] are ids in the backup. [missing] counts the books whose files could not be restored. */
data class Merged(val added: Set<Long>, val missing: Int)
