package com.kotoyomi.app.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsRepositoryTest {
  @get:Rule val folder = TemporaryFolder()

  private fun TestScope.dataStore(job: Job) =
    PreferenceDataStoreFactory.create(scope = CoroutineScope(coroutineContext + job)) {
      File(folder.root, "settings.preferences_pb")
    }

  @Test
  fun `starts with the defaults`() = runTest {
    val job = Job()
    assertEquals(AppearanceSettings(), SettingsRepository(dataStore(job)).appearance.first())
    job.cancelAndJoin()
  }

  @Test
  fun `saved choices survive a restart`() = runTest {
    val chosen = 
      AppearanceSettings(ThemeMode.Dark, pureBlack = true, dynamicColor = true, FrameRate.Standard)
    val firstRun = Job()
    SettingsRepository(dataStore(firstRun)).updateAppearance { chosen }
    firstRun.cancelAndJoin()

    val secondRun = Job()
    assertEquals(chosen, SettingsRepository(dataStore(secondRun)).appearance.first())
    secondRun.cancelAndJoin()
  }

  @Test
  fun `reading settings survive a restart`() = runTest {
    val chosen =
      ReaderSettings(
        paper = Paper.Night,
        pageTurn = PageTurn.Slide,
        textSize = 140,
        font = BookFont.Serif,
        margins = PageMargins.Wide,
        lineSpacing = LineSpacing.Loose,
      )
    val firstRun = Job()
    SettingsRepository(dataStore(firstRun)).updateReader { chosen }
    firstRun.cancelAndJoin()

    val secondRun = Job()
    assertEquals(chosen, SettingsRepository(dataStore(secondRun)).reader.first())
    secondRun.cancelAndJoin()
  }

  @Test
  fun `an unknown saved theme falls back to the system theme`() = runTest {
    val job = Job()
    val store = dataStore(job)
    store.edit { it[stringPreferencesKey("theme_mode")] = "Neon" }
    assertEquals(ThemeMode.System, SettingsRepository(store).appearance.first().themeMode)
    job.cancelAndJoin()
  }
}
