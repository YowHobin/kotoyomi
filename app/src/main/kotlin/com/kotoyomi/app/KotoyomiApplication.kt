package com.kotoyomi.app

import android.app.Application
import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room3.Room
import com.kotoyomi.app.data.library.LibraryDatabase
import com.kotoyomi.app.data.settings.SettingsRepository
import java.io.File

private val Context.settingsDataStore by
  preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
  )

class KotoyomiApplication : Application() {
  /** Set by tests, to leave the real books and settings alone. */
  @VisibleForTesting var testGraph: AppGraph? = null

  val graph
    get() = testGraph ?: realGraph

  private val realGraph by lazy {
    AppGraph(
      context = this,
      database = Room.databaseBuilder<LibraryDatabase>(this, "library.db").build(),
      booksDir = File(filesDir, "books"),
      settings = SettingsRepository(settingsDataStore),
    )
  }
}
