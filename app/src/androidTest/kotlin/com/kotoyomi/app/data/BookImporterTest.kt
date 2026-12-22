package com.kotoyomi.app.data

import android.graphics.BitmapFactory
import androidx.core.net.toUri
import com.kotoyomi.app.TestLibrary
import com.kotoyomi.app.data.library.ImportProblem
import com.kotoyomi.app.data.library.ImportResult
import com.kotoyomi.app.writeEpub
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BookImporterTest {
  @get:Rule val library = TestLibrary()

  private val repository
    get() = library.repository

  private suspend fun import(file: File) = repository.import(file.toUri())

  private fun assertRejected(file: File, reason: ImportProblem) = runBlocking {
    assertEquals(ImportResult.Failed(file.name, reason), import(file))
    assertEquals(emptyList<Any>(), repository.books.first())
    assertEquals("leftover files", emptyList<File>(), library.booksDir.listFiles().orEmpty().toList())
  }

  @Test
  fun readsTheBookItsCoverAndChapters() = runBlocking {
    val file = writeEpub(library.newFile("a.epub"))
    val id = (import(file) as ImportResult.Added).bookId
    file.delete() // The library must not depend on the original.

    val book = repository.book(id).first()!!
    assertEquals("The Test Book", book.title)
    assertEquals("Ada Writer", book.author)
    assertEquals("A bold story.", book.description)
    val cover = BitmapFactory.decodeFile(repository.coverOf(book)!!.path)
    assertEquals(800 to 1200, cover.width to cover.height)
    assertEquals(
      listOf("Chapter One" to 0, "A Section" to 1, "Chapter Two" to 0),
      repository.chapters(id).first().map { it.title to it.depth },
    )
  }

  @Test
  fun acceptsABookWithoutCoverOrAuthor() = runBlocking {
    import(writeEpub(library.newFile("a.epub"), author = null, withCover = false))
    val book = repository.books.first().single()
    assertNull(book.author)
    assertNull(repository.coverOf(book))
  }

  @Test
  fun refusesTheSameBookTwice() = runBlocking {
    val file = writeEpub(library.newFile("a.epub"))
    import(file)
    assertEquals(ImportResult.Failed("a.epub", ImportProblem.AlreadyAdded), import(file))
    assertEquals(1, repository.books.first().size)
    assertEquals(1, library.booksDir.listFiles()!!.size)
  }

  @Test
  fun reportsADamagedBook() {
    val whole = writeEpub(library.newFile("whole.epub")).readBytes()
    val cut = library.newFile("cut.epub").apply { writeBytes(whole.copyOf(whole.size / 2)) }
    assertRejected(cut, ImportProblem.Damaged)
  }

  @Test
  fun reportsFilesThatAreNotBooks() {
    val text = library.newFile("notes.epub").apply { writeText("Just some notes") }
    assertRejected(text, ImportProblem.NotEpub)
    assertRejected(library.newFile("empty.epub").apply { createNewFile() }, ImportProblem.NotEpub)
    val zip = library.newFile("photos.zip")
    ZipOutputStream(zip.outputStream()).use {
      it.putNextEntry(ZipEntry("readme.txt"))
      it.write(1)
    }
    assertRejected(zip, ImportProblem.NotEpub)
  }

  @Test
  fun reportsACopyProtectedBook() =
    assertRejected(
      writeEpub(library.newFile("shop.epub"), adobeLocked = true),
      ImportProblem.Locked,
    )

  @Test
  fun reportsAFileThatIsGone() =
    assertRejected(library.newFile("gone.epub"), ImportProblem.CannotCopy)

  @Test
  fun removingABookDeletesItsFiles() = runBlocking {
    val id = (import(writeEpub(library.newFile("a.epub"))) as ImportResult.Added).bookId
    repository.remove(repository.book(id).first()!!)
    assertNull(repository.book(id).first())
    assertTrue(repository.chapters(id).first().isEmpty())
    assertTrue(library.booksDir.listFiles()!!.isEmpty())
  }
}
