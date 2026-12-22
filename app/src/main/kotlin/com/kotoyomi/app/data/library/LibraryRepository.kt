package com.kotoyomi.app.data.library

import android.content.Context
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class LibraryRepository(private val context: Context, private val dao: BookDao, private val booksDir: File) {
  private val importer = BookImporter(context, dao, booksDir) { opener }

  val books: Flow<List<Book>> = dao.observeBooks()

  /** Emits null once the book is removed. */
  fun book(id: Long): Flow<Book?> = dao.observeBook(id)

  fun chapters(bookId: Long): Flow<List<Chapter>> = dao.observeChapters(bookId)

  fun coverOf(book: Book): File? =
    if (book.hasCover) File(File(booksDir, book.folder), BookImporter.COVER_NAME) else null

  val categories: Flow<List<Category>> = dao.observeCategories()

  /** The categories of each book, by book id. Books without any are left out. */
  val categoriesOfBooks: Flow<Map<Long, Set<Long>>> =
    dao.observeBookCategories().map { entries ->
      entries.groupBy({ it.bookId }, { it.categoryId }).mapValues { it.value.toSet() }
    }

  /** Returns the category, which may have existed already. */
  suspend fun addCategory(name: String): Category? {
    dao.insertCategory(Category(name = name.trim()))
    return dao.categoryNamed(name.trim())
  }

  suspend fun renameCategory(category: Category, name: String) =
    dao.renameCategory(category.id, name.trim())

  /** The books in it stay in the library. */
  suspend fun deleteCategory(category: Category) = dao.deleteCategory(category.id)

  suspend fun setCategory(bookId: Long, category: Category, chosen: Boolean) {
    if (chosen) dao.addToCategory(BookCategory(bookId, category.id))
    else dao.removeFromCategory(bookId, category.id)
  }

  suspend fun import(uri: Uri): ImportResult = importer.import(uri)

  private val opener by lazy { EpubOpener(context) }

  /** Opens the book for reading. The caller must close the publication. */
  suspend fun open(book: Book): EpubOpener.Result =
    withContext(Dispatchers.IO) {
      val file = File(File(booksDir, book.folder), BookImporter.EPUB_NAME)
      if (file.exists()) opener.open(file) else EpubOpener.Result.Damaged
    }

  /** Deletes the app's copy. The file the book was imported from is not touched. */
  suspend fun remove(book: Book) {
    // Leaving the screen must not stop this halfway and leave the file behind.
    withContext(NonCancellable + Dispatchers.IO) {
      dao.delete(book.id)
      File(booksDir, book.folder).deleteRecursively()
    }
  }
}
