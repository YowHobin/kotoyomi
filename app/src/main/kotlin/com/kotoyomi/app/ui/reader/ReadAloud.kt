package com.kotoyomi.app.ui.reader

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kotoyomi.app.data.words.sentencesIn
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.TextContentTokenizer
import org.readium.r2.shared.publication.services.content.content
import org.readium.r2.shared.util.tokenizer.Tokenizer

/** Reads the book aloud from the page on screen, sentence by sentence, and follows along. */
@OptIn(ExperimentalReadiumApi::class)
class ReadAloud(
  context: Context,
  private val scope: CoroutineScope,
  private val publication: Publication,
  private val pages: BookPages,
  private val speed: () -> Float,
  private val onNoVoice: () -> Unit,
) {
  enum class State {
    Off,
    Playing,
    Paused,
  }

  var state by mutableStateOf(State.Off)
    private set

  private val voice = Voice(context, onInterrupted = { scope.launch { pause() } })
  private val language = publication.metadata.language
  private val splitter =
    TextContentTokenizer(language, overrideContentLanguage = false) { language ->
      Tokenizer { text -> sentencesIn(text, language?.locale ?: Locale.getDefault()) }
    }

  private class Sentence(val text: String, val place: Locator)

  private var iterator: Content.Iterator? = null
  private val sentences = mutableListOf<Sentence>()
  private var index = 0

  /** Whether [index] points to the sentence to read. Not yet while looking for it. */
  private var foundPlace = false

  /** Skips asked for while [index] was not known yet, such as when the voice takes long to start. */
  private var waitingSkips = 0
  private var job: Job? = null

  fun play() {
    state = State.Playing
    job?.cancel()
    job = scope.launch {
      if (!voice.prepare(language?.locale ?: Locale.getDefault())) {
        stop()
        onNoVoice()
        return@launch
      }
      if (!voice.requestSound()) {
        pause()
        return@launch
      }
      val current = sentences.getOrNull(index)
      if (!foundPlace || current == null || pages.isOnPage(current.place) == false) startFromPage()
      speakOn()
    }
  }

  private suspend fun speakOn() {
    while (true) {
      while (index >= sentences.size) if (!loadMore()) return stop()
      val sentence = sentences[index]
      pages.follow(sentence.place)
      if (!voice.speak(sentence.text, speed())) return pause()
      index++
    }
  }

  fun pause() {
    if (state == State.Playing) state = State.Paused
    job?.cancel()
    voice.releaseSound()
  }

  fun stop() {
    state = State.Off
    job?.cancel()
    followJob?.cancel()
    voice.releaseSound()
    iterator = null
    sentences.clear()
    index = 0
    foundPlace = false
    waitingSkips = 0
    scope.launch { pages.follow(null) }
  }

  /** Goes a sentence forward or back. */
  fun skip(forward: Boolean) {
    if (!foundPlace) {
      waitingSkips += if (forward) 1 else -1
      if (state == State.Paused) play()
      return
    }
    if (forward) index++ else if (index > 0) index--
    job?.cancel()
    state = State.Playing
    job = scope.launch {
      if (voice.requestSound()) speakOn() else pause()
    }
  }

  /** Repeats the sentence, such as at another speed. */
  fun restartSentence() {
    if (state != State.Playing || !foundPlace) return
    job?.cancel()
    job = scope.launch { speakOn() }
  }

  private var followJob: Job? = null

  /** When the reader turns to another page, reading goes on from there. */
  fun onPageChanged() {
    followJob?.cancel()
    if (state != State.Playing) return
    followJob = scope.launch {
      // Following the text also changes the page. Give that time to settle.
      delay(800)
      val current = sentences.getOrNull(index) ?: return@launch
      if (state == State.Playing && pages.isOnPage(current.place) == false) play()
    }
  }

  private suspend fun startFromPage() {
    findSentenceOnPage()
    index = (index + waitingSkips).coerceAtLeast(0)
    waitingSkips = 0
    foundPlace = true
  }

  private suspend fun findSentenceOnPage() {
    foundPlace = false
    sentences.clear()
    index = 0
    iterator = publication.content(pages.firstParagraph())?.iterator()
    // The first paragraph often began on the page before.
    repeat(LONGEST_SEARCH) {
      val before = sentences.size
      if (!loadMore()) return@repeat
      for (candidate in before..<sentences.size) {
        if (pages.isOnPage(sentences[candidate].place) == true) {
          index = candidate
          return
        }
      }
    }
    index = 0
  }

  /** Returns false at the end of the book. */
  private suspend fun loadMore(): Boolean {
    val element = iterator?.nextOrNull() ?: return false
    splitter.tokenize(element).filterIsInstance<Content.TextElement>().forEach { part ->
      part.segments
        .filter { segment -> segment.text.any(Char::isLetterOrDigit) }
        .mapTo(sentences) { Sentence(it.text.trim(), it.locator) }
    }
    return true
  }

  fun release() {
    job?.cancel()
    followJob?.cancel()
    voice.release()
  }

  private companion object {
    /** How many paragraphs to look through for the one on the page. */
    const val LONGEST_SEARCH = 60
  }
}
