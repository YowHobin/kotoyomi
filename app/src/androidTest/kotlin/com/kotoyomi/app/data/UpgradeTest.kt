package com.kotoyomi.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.kotoyomi.app.data.library.LibraryDatabase
import com.kotoyomi.app.data.reading.ReadingDay
import com.kotoyomi.app.data.reading.Ribbon
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Opens libraries made by older versions of the app, as an update does. */
class UpgradeTest {
  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val assets = InstrumentationRegistry.getInstrumentation().context.assets
  private val schemas = LibraryDatabase::class.java.name

  @Before
  @After
  fun removeTestLibrary() {
    context.deleteDatabase(NAME)
  }

  @Test
  fun theFirstVersionKeepsItsBooks() = runBlocking {
    createLibrary(version = 1) {
      execSQL(
        "INSERT INTO books (id, title, author, folder, hasCover, contentHash, addedAt, progress) " +
          "VALUES (5, 'Dune', 'Frank Herbert', 'folder', 1, 'hash', 1000, 0.25)"
      )
      execSQL("INSERT INTO chapters VALUES (5, 0, 'Chapter 01', 'one.xhtml', 0)")
    }
    open { library ->
      val book = library.bookDao().observeBooks().first().single()
      assertEquals(5L, book.id)
      assertEquals("Dune", book.title)
      assertEquals("folder", book.folder)
      assertTrue(book.hasCover)
      assertEquals(0.25f, book.progress)
      assertNull(book.place)
      assertEquals("one.xhtml", library.bookDao().observeChapters(5).first().single().href)

      // What later versions added works on the old book.
      library.readingDao().savePlace(5, "{}", 0, 0.5f, 2000)
      library.readingDao().insertRibbon(Ribbon(0, 5, "{}", "Arrakis", null, 0.5f, 2000))
      library.readingDao().addReading(ReadingDay(5, 1, 60, 2000, null, 0.5f))
      assertEquals(0.5f, library.bookDao().observeBook(5).first()?.progress)
      assertEquals("Arrakis", library.readingDao().observeRibbons(5).first().single().text)
    }
  }

  /** Fails when a new version of the tables has no migration from an older one. */
  @Test
  fun everyOlderVersionOpens() = runBlocking {
    val versions = assets.list(schemas).orEmpty().map { it.removeSuffix(".json").toInt() }
    assertTrue(versions.containsAll(listOf(1, 2)))
    for (version in versions) {
      removeTestLibrary()
      createLibrary(version) {
        execSQL(
          "INSERT INTO books (id, title, folder, hasCover, contentHash, addedAt) " +
            "VALUES (1, 'From version $version', 'folder', 0, 'hash', 1000)"
        )
      }
      open { library ->
        assertEquals(
          "From version $version",
          library.bookDao().observeBooks().first().single().title,
        )
      }
    }
  }

  private fun createLibrary(version: Int, fill: SQLiteDatabase.() -> Unit) {
    val json = assets.open("$schemas/$version.json").bufferedReader().use { it.readText() }
    val schema = JSONObject(json).getJSONObject("database")
    context.openOrCreateDatabase(NAME, Context.MODE_PRIVATE, null).use { database ->
      for (table in schema.getJSONArray("entities").objects()) {
        val name = table.getString("tableName")
        val indices = table.optJSONArray("indices")?.objects().orEmpty()
        for (made in listOf(table) + indices) {
          database.execSQL(made.getString("createSql").replace("\${TABLE_NAME}", name))
        }
      }
      val setup = schema.getJSONArray("setupQueries")
      for (i in 0 until setup.length()) database.execSQL(setup.getString(i))
      database.version = version
      database.fill()
    }
  }

  /** The same way the app opens its library. */
  private suspend fun open(check: suspend (LibraryDatabase) -> Unit) {
    val library = Room.databaseBuilder<LibraryDatabase>(context, NAME).build()
    try {
      check(library)
    } finally {
      library.close()
    }
  }

  private fun JSONArray.objects() = List(length()) { getJSONObject(it) }

  private companion object {
    const val NAME = "upgrade-test.db"
  }
}
