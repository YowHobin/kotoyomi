package com.kotoyomi.app.data.backup

import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.BookCategory
import com.kotoyomi.app.data.library.Category
import com.kotoyomi.app.data.library.Chapter
import com.kotoyomi.app.data.reading.ReadingDay
import com.kotoyomi.app.data.reading.Ribbon
import com.kotoyomi.app.data.words.SavedWord
import kotlinx.serialization.Serializable

/** Everything in a backup except the book files. */
@Serializable
data class BackupContents(
  /** Raise this when older versions of the app can no longer read the backup. */
  val version: Int,
  val books: List<Book>,
  val chapters: List<Chapter>,
  val categories: List<Category>,
  val bookCategories: List<BookCategory>,
  val ribbons: List<Ribbon>,
  val days: List<ReadingDay>,
  val words: List<SavedWord>,
) {
  companion object {
    const val VERSION = 1
  }
}
