package com.kotoyomi.app.ui.reader

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.Chapter
import com.kotoyomi.app.data.library.EpubOpener
import com.kotoyomi.app.data.reading.Ribbon
import com.kotoyomi.app.data.settings.AppearanceSettings
import com.kotoyomi.app.data.settings.LookupSource
import com.kotoyomi.app.data.settings.ReaderSettings
import com.kotoyomi.app.data.words.Lookup
import com.kotoyomi.app.data.words.SavedWord
import com.kotoyomi.app.data.words.sentenceAround
import com.kotoyomi.app.data.words.tidy
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positions
import org.readium.r2.shared.util.Url

/** Where to open a book. */
sealed interface StartAt {
  /** Where reading stopped, or the first page of a new book. */
  data object LastPlace : StartAt

  data class Chapter(val href: String) : StartAt

  /** A marked page, as a Readium locator in JSON. */
  data class Place(val locator: String) : StartAt

  /** A saved word, which gets highlighted. */
  data class Word(val locator: String) : StartAt
}

sealed interface ReaderState {
  data object Loading : ReaderState

  /** The book's file is missing or can no longer be opened. */
  data object Failed : ReaderState

  data class Ready(val book: Book, val chapters: List<Chapter>, val publication: Publication) :
    ReaderState
}

data class HeldWord(
  val word: String,
  val sentence: String,
  /** A Readium locator in JSON. */
  val savedPlace: String,
  /** Null while looking it up. */
  val lookup: Lookup? = null,
  val savedAs: SavedWord? = null,
)

data class ReaderLook(val appearance: AppearanceSettings, val reader: ReaderSettings)

class ReaderViewModel(
  private val bookId: Long,
  private val startAt: StartAt,
  private val graph: AppGraph,
  private val saved: SavedStateHandle,
) : ViewModel() {
  private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
  val state: StateFlow<ReaderState> = _state

  /** Null until the saved settings are read. */
  val look: StateFlow<ReaderLook?> =
    combine(graph.settings.appearance, graph.settings.reader, ::ReaderLook)
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  /** Where the reader is. Survives Android closing the app in the background. */
  var place: Locator?
    get() = saved.get<String>(PLACE)?.let(::locatorOf)
    private set(value) {
      saved[PLACE] = value?.toJSON()?.toString()
    }

  /** The places to return to after following links inside the book, latest last. */
  val trail = MutableStateFlow(emptyList<Locator>())

  val ribbons: StateFlow<List<Ribbon>> =
    graph.reading.ribbons(bookId).stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

  init {
    viewModelScope.launch { _state.value = open() }
  }

  private suspend fun open(): ReaderState {
    val book = graph.library.book(bookId).first() ?: return ReaderState.Failed
    val publication =
      when (val result = graph.library.open(book)) {
        is EpubOpener.Result.Opened -> result.publication
        else -> return ReaderState.Failed
      }
    // Counting the positions reads the whole book, so do it before the reader needs them.
    withContext(Dispatchers.IO) { publication.positions() }
    if (place == null) {
      place =
        when (startAt) {
          StartAt.LastPlace -> book.place?.let(::locatorOf)
          is StartAt.Chapter -> publication.locate(startAt.href)
          is StartAt.Place -> locatorOf(startAt.locator)
          is StartAt.Word -> locatorOf(startAt.locator)
        }
    }
    return ReaderState.Ready(book, graph.library.chapters(bookId).first(), publication)
  }

  fun updateReader(transform: (ReaderSettings) -> ReaderSettings) {
    viewModelScope.launch { graph.settings.updateReader(transform) }
  }

  // Remembering the place

  private var chapter: Chapter? = null
  private var progress = 0f

  /**
   * Looking up a marked page or saved word should not lose the place where reading stopped, so that
   * is only replaced after turning a few pages.
   */
  private var pagesBeforeSaving =
    if (startAt is StartAt.Place || startAt is StartAt.Word) PEEK_PAGES else 0

  val wordToHighlight: Locator?
    get() = (startAt as? StartAt.Word)?.let { locatorOf(it.locator) }

  /** Called for every page shown. [finished] is for the last page of the book. */
  fun onPage(locator: Locator, chapter: Chapter?, finished: Boolean) {
    val before = place
    val moved =
      before?.href != locator.href ||
        before.locations.progression != locator.locations.progression
    place = locator
    this.chapter = chapter
    progress = if (finished) 1f else locator.locations.totalProgression?.toFloat() ?: 0f
    if (moved && pagesBeforeSaving > 0) pagesBeforeSaving--
    if (pagesBeforeSaving > 0) return
    graph.reading.savePlace(bookId, locator.toJSON().toString(), chapter?.position, progress)
    countTime()
  }

  private var countedUntil: Long? = null

  fun onResume() {
    countedUntil = SystemClock.elapsedRealtime()
  }

  fun onPause() {
    countTime()
    countedUntil = null
  }

  /** Adds the time since the last page. A long pause on one page is more likely a break. */
  private fun countTime() {
    val since = countedUntil ?: return
    if (place == null || pagesBeforeSaving > 0) return
    val now = SystemClock.elapsedRealtime()
    val time = (now - since).milliseconds.coerceAtMost(LONGEST_PAGE)
    // Whole seconds are stored, so carry the rest over to the next page.
    countedUntil = now - time.inWholeMilliseconds % 1000
    graph.reading.addTime(bookId, time, chapter?.title, progress)
  }

  // Looking up words

  private val held = MutableStateFlow<HeldWord?>(null)

  /** The word whose meaning is shown, if any. */
  val heldWord: StateFlow<HeldWord?> =
    combine(held, graph.words.observeWords()) { held, saved ->
        held?.copy(
          savedAs = saved.find { it.bookId == bookId && it.place == held.savedPlace }
        )
      }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null)

  private var lookupJob: Job? = null

  /** [selection] is the place of the word, with the text around it. */
  fun hold(selection: Locator) {
    val text = selection.text
    val word = tidy(text.highlight.orEmpty())
    if (word.isEmpty()) return
    held.value =
      HeldWord(
        word = word,
        sentence =
          sentenceAround(text.before.orEmpty(), text.highlight.orEmpty(), text.after.orEmpty()),
        savedPlace = selection.toJSON().toString(),
      )
    lookUp()
  }

  /** Asks the dictionary, unless the reader prefers Google. */
  fun lookUp() {
    val word = held.value?.word ?: return
    if (look.value?.reader?.lookupSource != LookupSource.Dictionary) return
    lookupJob?.cancel()
    held.update { it?.copy(lookup = null) }
    lookupJob = viewModelScope.launch {
      val result = graph.dictionary.lookUp(word)
      held.update { if (it?.word == word) it.copy(lookup = result) else it }
    }
  }

  fun setLookupSource(source: LookupSource) {
    viewModelScope.launch {
      graph.settings.updateReader { it.copy(lookupSource = source) }
      look.first { it?.reader?.lookupSource == source }
      if (held.value?.lookup == null) lookUp()
    }
  }

  fun letGo() {
    lookupJob?.cancel()
    held.value = null
  }

  fun toggleSavedWord() {
    val word = heldWord.value ?: return
    val book = (state.value as? ReaderState.Ready)?.book ?: return
    viewModelScope.launch {
      if (word.savedAs != null) {
        graph.words.delete(word.savedAs.id)
      } else {
        val entry = (word.lookup as? Lookup.Found)?.entry
        graph.words.insert(
          SavedWord(
            word = entry?.word ?: word.word,
            // In a mixed entry the first meaning may be another word's.
            meaning =
              entry?.takeIf { it.mixedWith.isEmpty() }?.meanings?.first()?.definitions?.first()?.text,
            sentence = word.sentence,
            bookId = book.id,
            bookTitle = book.title,
            place = word.savedPlace,
            savedAt = System.currentTimeMillis(),
          )
        )
      }
    }
  }

  // Ribbons

  fun addRibbon(place: Locator, text: String, chapter: Chapter?) {
    viewModelScope.launch {
      graph.reading.add(
        Ribbon(
          bookId = bookId,
          place = place.toJSON().toString(),
          text = text,
          chapter = chapter?.title,
          progress = place.locations.totalProgression?.toFloat() ?: 0f,
          createdAt = System.currentTimeMillis(),
        )
      )
    }
  }

  fun removeRibbons(ribbons: List<Ribbon>) {
    viewModelScope.launch { graph.reading.remove(ribbons) }
  }

  override fun onCleared() {
    (state.value as? ReaderState.Ready)?.publication?.close()
  }

  private companion object {
    const val PLACE = "place"
    const val PEEK_PAGES = 3
    val LONGEST_PAGE = 5.minutes
  }
}

/** The place a chapter's [href] points to. */
fun Publication.locate(href: String): Locator? =
  Url(href)?.let { locatorFromLink(Link(href = it)) }

fun locatorOf(json: String): Locator? =
  try {
    Locator.fromJSON(JSONObject(json))
  } catch (_: JSONException) {
    null
  }
