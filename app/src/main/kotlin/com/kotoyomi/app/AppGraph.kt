package com.kotoyomi.app

import android.content.Context
import com.kotoyomi.app.data.Http
import com.kotoyomi.app.data.WebHttp
import com.kotoyomi.app.data.backup.BackupRepository
import com.kotoyomi.app.data.catalog.Catalog
import com.kotoyomi.app.data.library.LibraryDatabase
import com.kotoyomi.app.data.library.LibraryRepository
import com.kotoyomi.app.data.reading.ReadingRepository
import com.kotoyomi.app.data.settings.SettingsRepository
import com.kotoyomi.app.data.words.Dictionary
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Everything that stores or fetches data, shared by all screens. */
class AppGraph(
  context: Context,
  database: LibraryDatabase,
  booksDir: File,
  val settings: SettingsRepository,
  http: Http = WebHttp,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  val library = LibraryRepository(context, database.bookDao(), booksDir)
  val reading = ReadingRepository(database.readingDao(), scope)
  val words = database.wordDao()
  val dictionary = Dictionary(http)
  val catalog = Catalog(context, http, library)
  val backup = BackupRepository(context, database.backupDao(), booksDir, settings, scope)
}
