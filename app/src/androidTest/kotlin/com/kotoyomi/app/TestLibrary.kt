package com.kotoyomi.app

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room3.Room
import androidx.test.core.app.ApplicationProvider
import com.kotoyomi.app.data.library.LibraryDatabase
import com.kotoyomi.app.data.settings.SettingsRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.rules.ExternalResource
import org.junit.rules.TemporaryFolder

/** An empty library and default settings, apart from those in the installed app. */
class TestLibrary : ExternalResource() {
  private val context = ApplicationProvider.getApplicationContext<KotoyomiApplication>()
  private val folder = TemporaryFolder(context.cacheDir)
  private lateinit var database: LibraryDatabase
  private val storeScope = CoroutineScope(Dispatchers.IO)
  val http = FakeHttp()
  lateinit var graph: AppGraph
    private set

  val repository
    get() = graph.library

  val settings
    get() = graph.settings

  val booksDir
    get() = File(folder.root, "books")

  fun newFile(name: String) = File(folder.root, name)

  override fun before() {
    folder.create()
    database = Room.inMemoryDatabaseBuilder<LibraryDatabase>(context).build()
    val store =
      PreferenceDataStoreFactory.create(scope = storeScope) { newFile("test.preferences_pb") }
    graph = AppGraph(context, database, booksDir, SettingsRepository(store), http)
  }

  /** Makes activities started by the test use this library and these settings. */
  fun useInApp() {
    context.testGraph = graph
  }

  override fun after() {
    context.testGraph = null
    storeScope.cancel()
    database.close()
    folder.delete()
  }
}
