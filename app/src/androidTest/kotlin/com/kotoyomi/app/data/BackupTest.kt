package com.kotoyomi.app.data

import androidx.core.net.toUri
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.TestLibrary
import com.kotoyomi.app.data.backup.BackupProblem
import com.kotoyomi.app.data.backup.BackupState
import com.kotoyomi.app.data.catalog.Site
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.ImportResult
import com.kotoyomi.app.data.reading.ReadingDay
import com.kotoyomi.app.data.reading.Ribbon
import com.kotoyomi.app.data.words.SavedWord
import com.kotoyomi.app.writeEpub
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class BackupTest {
  @get:Rule val old = TestLibrary()
  @get:Rule val new = TestLibrary()

  private val file
    get() = old.newFile("backup.zip")

  private fun AppGraph.waitForResult(): BackupState = runBlocking {
    withTimeout(20_000) { backup.state.first { it !is BackupState.Working } }
      .also { backup.resultShown() }
  }

  private fun create(): BackupState {
    old.graph.backup.create(file.toUri())
    return old.graph.waitForResult()
  }

  private fun restore(into: TestLibrary, from: File = file): BackupState {
    into.graph.backup.restore(from.toUri())
    return into.graph.waitForResult()
  }

  private suspend fun TestLibrary.add(title: String): Long {
    val epub = writeEpub(newFile("$title.epub"), title)
    return (repository.import(epub.toUri()) as ImportResult.Added).bookId
  }

  private suspend fun TestLibrary.book(title: String) =
    repository.books.first().single { it.title == title }

  /** Two books, the second of which was read, marked and put in a category. */
  private suspend fun fillOld(): Book {
    old.add("Alpha")
    val id = old.add("Beta")
    with(old.graph) {
      reading.savePlace(id, "{place}", 1, 0.5f)
      reading.addTime(id, 10.minutes, "A Section", 0.5f)
      reading.days.first { it.isNotEmpty() }
      reading.add(Ribbon(0, id, "{ribbon}", "Words", "Chapter One", 0.2f, 5))
      library.setCategory(id, library.addCategory("Favorites")!!, true)
      words.insert(SavedWord(0, "trammel", "A net.", "A trammel.", id, "Beta", "{word}", 7))
      words.insert(SavedWord(0, "gone", null, "It is gone.", null, "Removed", "{word}", 8))
    }
    return old.book("Beta")
  }

  private suspend fun TestLibrary.everything() =
    with(graph) {
      listOf(
        library.books.first().map { it.copy(folder = "") },
        library.categories.first().map { it.name },
        library.categoriesOfBooks.first(),
        reading.days.first(),
        library.books.first().flatMap { reading.ribbons(it.id).first() },
        library.books.first().map { library.chapters(it.id).first() },
        words.observeWords().first(),
      )
    }

  @Test
  fun movesEverythingToAnotherPhone() = runBlocking {
    fillOld()
    old.settings.addSites(listOf(Site("Shop", "https://shop.example"), Site("Mine", "https://a.b")))
    new.settings.addSites(listOf(Site("Mine", "https://a.b")))
    assertEquals(BackupState.Created(2), create())
    // The other phone has books of its own, so ids differ.
    new.add("Gamma")
    assertEquals(BackupState.Restored(added = 2, missing = 0), restore(into = new))

    val book = new.book("Beta")
    assertEquals("{place}", book.place)
    assertEquals(0.5f, book.progress)
    assertTrue(new.repository.coverOf(book)!!.length() > 0)
    assertEquals(3, new.repository.chapters(book.id).first().size)
    assertEquals("{ribbon}", new.graph.reading.ribbons(book.id).first().single().place)
    assertEquals(1, new.repository.categoriesOfBooks.first()[book.id]?.size)
    assertEquals(600L, new.graph.reading.days.first().single { it.bookId == book.id }.seconds)
    val words = new.graph.words.observeWords().first()
    assertEquals(listOf("gone" to null, "trammel" to book.id), words.map { it.word to it.bookId })
    // Not just listed, but readable.
    assertTrue(File(File(new.booksDir, book.folder), "book.epub").length() > 0)

    assertEquals(listOf("Mine", "Shop"), new.settings.sites.first().map { it.name })

    val once = new.everything()
    assertEquals(BackupState.Restored(added = 0, missing = 0), restore(into = new))
    assertEquals(once, new.everything())
    assertEquals(3, new.booksDir.listFiles()!!.size)
  }

  @Test
  fun bringsBackARemovedBookWithoutCountingItsTimeTwice() = runBlocking {
    val book = fillOld()
    create()
    old.repository.remove(book)
    assertEquals(BackupState.Restored(added = 1, missing = 0), restore(into = old))
    val day = old.graph.reading.days.first().single()
    assertEquals(old.book("Beta").id, day.bookId)
    assertEquals(600L, day.seconds)
  }

  @Test
  fun keepsNewerProgress() = runBlocking {
    val book = fillOld()
    create()
    old.graph.reading.savePlace(book.id, "{later}", 2, 0.9f)
    old.repository.book(book.id).first { it?.place == "{later}" }
    restore(into = old)
    assertEquals("{later}", old.book("Beta").place)
  }

  @Test
  fun refusesOtherAndDamagedFiles() = runBlocking {
    fillOld()
    create()
    val epub = writeEpub(new.newFile("a.epub"))
    assertEquals(BackupState.Failed(BackupProblem.NotABackup), restore(new, epub))
    val half = new.newFile("half.zip")
    half.writeBytes(file.readBytes().let { it.copyOf(it.size / 2) })
    assertEquals(BackupState.Failed(BackupProblem.CannotRead), restore(new, half))
    assertEquals(emptyList<Book>(), new.repository.books.first())
    assertEquals("leftover files", 0, new.booksDir.listFiles().orEmpty().size)
  }

  @Test
  fun leavesOutABookThatWasChangedInTheBackup() = runBlocking {
    val id = fillOld().id
    create()
    val changed = new.newFile("changed.zip")
    ZipFile(file).use { zip ->
      ZipOutputStream(changed.outputStream()).use { out ->
        for (entry in zip.entries()) {
          out.putNextEntry(ZipEntry(entry.name))
          if (entry.name == "books/$id/book.epub") out.write(1)
          else zip.getInputStream(entry).copyTo(out)
        }
        out.putNextEntry(ZipEntry("books/1/other.txt"))
      }
    }
    assertEquals(BackupState.Restored(added = 1, missing = 1), restore(new, changed))
    assertEquals(listOf("Alpha"), new.repository.books.first().map { it.title })
    assertEquals(1, new.booksDir.listFiles()!!.size)
    // The words and the time read are still worth having.
    assertEquals(2, new.graph.words.observeWords().first().size)
    val days: List<ReadingDay> = new.graph.reading.days.first()
    assertEquals(600L, days.single().seconds)
  }
}
