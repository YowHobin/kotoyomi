package com.kotoyomi.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.kotoyomi.app.data.catalog.Site
import com.kotoyomi.app.data.library.LibrarySort
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class SettingsRepository(private val dataStore: DataStore<Preferences>) {
  /** Falls back to the defaults when the settings file cannot be read. */
  private val saved: Flow<Preferences> =
    dataStore.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

  val appearance: Flow<AppearanceSettings> = saved.map { it.toAppearance() }.distinctUntilChanged()

  suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
    dataStore.edit { preferences ->
      val updated = transform(preferences.toAppearance())
      preferences[THEME_MODE] = updated.themeMode.name
      preferences[PURE_BLACK] = updated.pureBlack
      preferences[DYNAMIC_COLOR] = updated.dynamicColor
      preferences[FRAME_RATE] = updated.frameRate.name
    }
  }

  val librarySort: Flow<LibrarySort> =
    saved.map { it.enum(LIBRARY_SORT, LibrarySort.RecentlyAdded) }.distinctUntilChanged()

  suspend fun setLibrarySort(sort: LibrarySort) {
    dataStore.edit { it[LIBRARY_SORT] = sort.name }
  }

  /** Websites to look for books, oldest first. */
  val sites: Flow<List<Site>> = saved.map { it.toSites() }.distinctUntilChanged()

  /** Replaces the site with the same address. */
  suspend fun addSites(sites: List<Site>) {
    dataStore.edit { preferences ->
      val all = (preferences.toSites() + sites).associateBy(Site::url).values.toList()
      preferences[SITES] = Json.encodeToString(all)
    }
  }

  suspend fun removeSite(site: Site) {
    dataStore.edit { preferences ->
      preferences[SITES] = Json.encodeToString(preferences.toSites().filter { it.url != site.url })
    }
  }

  private fun Preferences.toSites(): List<Site> =
    this[SITES]?.let { Json.decodeFromString<List<Site>>(it) }.orEmpty()

  val reader: Flow<ReaderSettings> = saved.map { it.toReader() }.distinctUntilChanged()

  suspend fun updateReader(transform: (ReaderSettings) -> ReaderSettings) {
    dataStore.edit { preferences ->
      val updated = transform(preferences.toReader())
      preferences[PAPER] = updated.paper.name
      preferences[PAGE_TURN] = updated.pageTurn.name
      preferences[TEXT_SIZE] = updated.textSize
      preferences[FONT] = updated.font.name
      preferences[MARGINS] = updated.margins.name
      preferences[LINE_SPACING] = updated.lineSpacing.name
      preferences[LOOKUP_SOURCE] = updated.lookupSource.name
      preferences[SPEECH_SPEED] = updated.speechSpeed
    }
  }

  private fun Preferences.toAppearance(): AppearanceSettings {
    val defaults = AppearanceSettings()
    return AppearanceSettings(
      themeMode = enum(THEME_MODE, defaults.themeMode),
      pureBlack = this[PURE_BLACK] ?: defaults.pureBlack,
      dynamicColor = this[DYNAMIC_COLOR] ?: defaults.dynamicColor,
      frameRate = enum(FRAME_RATE, defaults.frameRate),
    )
  }

  private fun Preferences.toReader(): ReaderSettings {
    val defaults = ReaderSettings()
    return ReaderSettings(
      paper = enum(PAPER, defaults.paper),
      pageTurn = enum(PAGE_TURN, defaults.pageTurn),
      textSize = (this[TEXT_SIZE] ?: defaults.textSize).coerceIn(ReaderSettings.TEXT_SIZES),
      font = enum(FONT, defaults.font),
      margins = enum(MARGINS, defaults.margins),
      lineSpacing = enum(LINE_SPACING, defaults.lineSpacing),
      lookupSource = enum(LOOKUP_SOURCE, defaults.lookupSource),
      speechSpeed = this[SPEECH_SPEED] ?: defaults.speechSpeed,
    )
  }

  /** The saved choice, or [default] when there is none or this version does not know it. */
  private inline fun <reified T : Enum<T>> Preferences.enum(
    key: Preferences.Key<String>,
    default: T,
  ): T = enumValues<T>().find { it.name == this[key] } ?: default

  private companion object {
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val PURE_BLACK = booleanPreferencesKey("pure_black")
    val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    val FRAME_RATE = stringPreferencesKey("frame_rate")
    val LIBRARY_SORT = stringPreferencesKey("library_sort")
    val SITES = stringPreferencesKey("sites")
    val PAPER = stringPreferencesKey("reader_paper")
    val PAGE_TURN = stringPreferencesKey("reader_page_turn")
    val TEXT_SIZE = intPreferencesKey("reader_text_size")
    val FONT = stringPreferencesKey("reader_font")
    val MARGINS = stringPreferencesKey("reader_margins")
    val LINE_SPACING = stringPreferencesKey("reader_line_spacing")
    val LOOKUP_SOURCE = stringPreferencesKey("lookup_source")
    val SPEECH_SPEED = intPreferencesKey("speech_speed")
  }
}
