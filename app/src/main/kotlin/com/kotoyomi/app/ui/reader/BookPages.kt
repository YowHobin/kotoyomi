package com.kotoyomi.app.ui.reader

import android.content.Intent
import android.util.Log
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commitNow
import androidx.lifecycle.lifecycleScope
import com.kotoyomi.app.data.library.Chapter
import com.kotoyomi.app.data.reading.Ribbon
import com.kotoyomi.app.data.settings.BookFont
import com.kotoyomi.app.data.settings.LineSpacing
import com.kotoyomi.app.data.settings.PageMargins
import com.kotoyomi.app.data.settings.PageTurn
import com.kotoyomi.app.data.settings.Paper
import com.kotoyomi.app.data.settings.ReaderSettings
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.HyperlinkNavigator
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.Color
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.ReadingProgression
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.locateProgression
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.Url

val Paper.background: Int
  get() =
    when (this) {
      Paper.White -> 0xFFFFFFFF
      Paper.Sepia -> 0xFFF1E4C8
      Paper.Night -> 0xFF15181A
    }.toInt()

val Paper.text: Int
  get() =
    when (this) {
      Paper.White -> 0xFF1B1B1B
      Paper.Sepia -> 0xFF3A2C1A
      Paper.Night -> 0xFFC3C8CA
    }.toInt()

/** The space above and below the text. Readium only takes care of the sides. */
val PageMargins.topAndBottom: Dp
  get() =
    when (this) {
      PageMargins.Narrow -> 8.dp
      PageMargins.Normal -> 24.dp
      PageMargins.Wide -> 40.dp
    }

/** Connects Readium, which lays out the book, to the [PagesView] that shows and turns its pages. */
@OptIn(ExperimentalReadiumApi::class)
class BookPages(
  private val activity: FragmentActivity,
  private val viewModel: ReaderViewModel,
  private val ready: ReaderState.Ready,
  private var settings: ReaderSettings,
  private val onTapMiddle: () -> Unit,
  private val footerOf: (page: Int, pages: Int) -> String,
) {
  private val scope = activity.lifecycleScope
  val view = PagesView(activity, scope)
  lateinit var navigator: EpubNavigatorFragment
    private set

  /** Where the reader is now, or null until the first page shows. */
  var location by mutableStateOf<Locator?>(null)
    private set

  /** The chapter on screen, or null before the first one. */
  var chapter by mutableStateOf<Chapter?>(null)
    private set

  private val fileOfChapter = ready.chapters.map { chapter ->
    val file = Url(chapter.href)?.removeFragment() ?: return@map -1
    ready.publication.readingOrder.indexOfFirst { it.url().isEquivalent(file) }
  }
  private var page = 0
  private var pages = 0
  private val fixedLayout = ready.publication.metadata.layout == Layout.FIXED

  /** Adds the book's text. Call once [view] is on screen. */
  fun attach() {
    view.showPage = ::showPage
    view.awaitPage = { withTimeoutOrNull(2.seconds) { navigator.evaluateJavascript("1") } }
    view.onResized = ::keepPlace
    applyLook()
    val factory =
      EpubNavigatorFactory(ready.publication)
        .createFragmentFactory(
          initialLocator = viewModel.place,
          initialPreferences = preferences(),
          listener = Links(),
          paginationListener = PageCounter(),
          configuration =
            // PagesView already keeps the text away from the camera cutout.
            EpubNavigatorFragment.Configuration {
              shouldApplyInsetsPadding = false
              selectionActionModeCallback = WordSelection()
            },
        )
    navigator =
      factory.instantiate(activity.classLoader, EpubNavigatorFragment::class.java.name)
        as EpubNavigatorFragment
    activity.supportFragmentManager.commitNow(allowStateLoss = true) {
      add(view.content, navigator, null)
    }
    navigator.addInputListener(Taps())
    viewModel.wordToHighlight?.let { word ->
      val style = Decoration.Style.Highlight(tint = HIGHLIGHT)
      scope.launch { navigator.applyDecorations(listOf(Decoration("word", word, style)), "word") }
    }
  }

  fun detach() {
    if (!::navigator.isInitialized) return
    activity.supportFragmentManager.commitNow(allowStateLoss = true) { remove(navigator) }
  }

  /** Runs one of the [PageScript] functions in the page on screen. */
  private suspend fun run(script: String): String? =
    navigator.evaluateJavascript(PageScript.SETUP + script)?.takeIf { it != "null" }

  // Moving around

  fun turn(forward: Boolean) {
    if (view.curlsPages) {
      view.turn(forward)
    } else {
      placeJob?.cancel()
      if (forward) navigator.goForward(animated = true) else navigator.goBackward(animated = true)
    }
  }

  private suspend fun showPage(forward: Boolean): Boolean {
    placeJob?.cancel()
    if (isAtEdge(forward)) return false
    if (forward) navigator.goForward() else navigator.goBackward()
    view.hasRibbon = false
    // Readium reports the new page a moment later, so work it out until then.
    page += if (forward) 1 else -1
    showFooter()
    return true
  }

  /** Whether this is the last page of the book, or the first one when not [forward]. */
  private suspend fun isAtEdge(forward: Boolean): Boolean {
    val files = ready.publication.readingOrder
    val file = (if (forward) files.last() else files.first()).url()
    val atEdge = if (forward) PageScript.IS_AT_FILE_END else PageScript.IS_AT_FILE_START
    return run("$atEdge && ${PageScript.fileIs(file.toString())}") == "true"
  }

  fun goTo(locator: Locator) {
    placeJob?.cancel()
    navigator.go(locator)
  }

  fun goToChapter(href: String) {
    ready.publication.locate(href)?.let(::goTo)
  }

  /** [progress] is from 0 to 1 across the whole book. */
  fun goToProgress(progress: Float) {
    scope.launch { ready.publication.locateProgression(progress.toDouble())?.let(::goTo) }
  }

  /** Returns to where a link was followed. */
  fun goBack() {
    val last = viewModel.trail.value.lastOrNull() ?: return
    viewModel.trail.update { it.dropLast(1) }
    goTo(last)
  }

  private fun showFooter() {
    view.footer = if (page in 1..pages) footerOf(page, pages) else ""
  }

  private inner class PageCounter : EpubNavigatorFragment.PaginationListener {
    override fun onPageChanged(pageIndex: Int, totalPages: Int, locator: Locator) {
      page = pageIndex + 1
      pages = totalPages
      showFooter()
      location = locator
      movesSinceLink++
      if (movesSinceLink > MOVES_BEFORE_LINK_IS_OLD) viewModel.trail.value = emptyList()
      scope.launch {
        val settling = placeJob?.isActive == true
        val text = run(if (settling) PageScript.REMEMBERED_PLACE else PageScript.REMEMBER_PLACE)
        val place =
          if (text == null) locator
          else locator.copy(text = Locator.Text.fromJSON(JSONObject(text)))
        chapter = findChapter(locator)
        val file = ready.publication.readingOrder.last().url()
        val finished = pageIndex == totalPages - 1 && file.isEquivalent(locator.href)
        viewModel.onPage(place, chapter, finished)
        showRibbon()
        this@BookPages.onPageChanged()
      }
    }
  }

  /** The last chapter that starts on or before the page at [locator]. */
  private suspend fun findChapter(locator: Locator): Chapter? {
    val here = ready.publication.readingOrder.indexOfFirst { it.url().isEquivalent(locator.href) }
    val before = ready.chapters.getOrNull(fileOfChapter.indexOfLast { it in 0..<here })
    val inThisFile = ready.chapters.filterIndexed { index, _ -> fileOfChapter[index] == here }
    if (inThisFile.isEmpty()) return before
    val anchors = inThisFile.map { Url(it.href)?.fragment.orEmpty() }
    val index = run(PageScript.lastStarted(anchors))?.toIntOrNull()
    return if (index == null) inThisFile.first() else inThisFile.getOrNull(index) ?: before
  }

  // Holding a word

  private var selectionMode: ActionMode? = null

  /** Opens the word panel instead of Android's menu for selected text. */
  private inner class WordSelection : ActionMode.Callback {
    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
      selectionMode = mode
      scope.launch {
        // The selection can still grow until the finger lifts.
        while (view.isTouched) delay(30)
        delay(50)
        navigator.currentSelection()?.let { viewModel.hold(it.locator) }
      }
      return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean {
      menu.clear()
      return true
    }

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem) = false

    override fun onDestroyActionMode(mode: ActionMode) {
      selectionMode = null
    }
  }

  fun clearSelection() {
    navigator.clearSelection()
    selectionMode?.finish()
  }

  // Reading aloud

  /** Called after every page change. */
  var onPageChanged: () -> Unit = {}

  /** The first paragraph with words on this page. It may start on the page before. */
  suspend fun firstParagraph(): Locator? = navigator.firstVisibleElementLocator() ?: viewModel.place

  /** Whether the sentence starts on this page, or null when that cannot be told. */
  suspend fun isOnPage(sentence: Locator): Boolean? =
    if (location?.href?.isEquivalent(sentence.href) != true) false
    else run(PageScript.hasSentence(sentence))?.toBooleanStrictOrNull()

  /** Highlights the sentence being read aloud and turns to its page. */
  suspend fun follow(sentence: Locator?) {
    val style = Decoration.Style.Highlight(tint = HIGHLIGHT)
    val marks = sentence?.let { listOf(Decoration("sentence", it, style)) }.orEmpty()
    navigator.applyDecorations(marks, "read-aloud")
    if (sentence != null && isOnPage(sentence) != true) goTo(sentence)
  }

  // Ribbons

  private var ribbons = emptyList<Ribbon>()

  /** The ribbons on the page on screen. */
  var ribbonsHere by mutableStateOf(emptyList<Ribbon>())
    private set

  fun showRibbons(ribbons: List<Ribbon>) {
    this.ribbons = ribbons
    scope.launch { showRibbon() }
  }

  private suspend fun showRibbon() {
    val here = location ?: return
    val inThisFile =
      ribbons.mapNotNull { ribbon ->
        locatorOf(ribbon.place)?.takeIf { it.href.isEquivalent(here.href) }?.let { ribbon to it }
      }
    val (withText, withoutText) = inThisFile.partition { it.second.text.highlight != null }
    val found = run(PageScript.onThisPage(withText.map { it.second }))?.let(::JSONArray)
    ribbonsHere =
      List(found?.length() ?: 0) { withText[found!!.getInt(it)].first } +
        // A page with only a picture has no words to recognise it by.
        withoutText
          .filter { it.second.locations.progression == here.locations.progression }
          .map { it.first }
    view.hasRibbon = ribbonsHere.isNotEmpty()
  }

  /** Marks this page, or takes its ribbon off. */
  fun toggleRibbon() {
    val place = viewModel.place ?: return
    scope.launch {
      if (ribbonsHere.isNotEmpty()) {
        viewModel.removeRibbons(ribbonsHere)
      } else {
        val text = run(PageScript.PAGE_TEXT)?.let { JSONArray("[$it]").getString(0) }.orEmpty()
        viewModel.addRibbon(place, text, chapter)
      }
    }
  }

  private inner class Taps : InputListener {
    override fun onTap(event: TapEvent): Boolean {
      val x = event.point.x / view.content.width
      val leftToRight = navigator.overflow.value.readingProgression == ReadingProgression.LTR
      when {
        x < TAP_EDGE -> turn(forward = !leftToRight)
        x > 1 - TAP_EDGE -> turn(forward = leftToRight)
        else -> onTapMiddle()
      }
      return true
    }
  }

  /** After reading on for a few pages, Back should leave the book instead of undoing the link. */
  private var movesSinceLink = 0

  private inner class Links : EpubNavigatorFragment.Listener {
    override fun shouldFollowInternalLink(
      link: Link,
      context: HyperlinkNavigator.LinkContext?,
    ): Boolean {
      location?.let { from -> viewModel.trail.update { it + from } }
      movesSinceLink = 0
      return true
    }

    override fun onExternalLinkActivated(url: AbsoluteUrl) {
      try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, url.toString().toUri()))
      } catch (e: Exception) {
        Log.w("BookPages", "No app can open $url", e)
      }
    }
  }

  // Looks

  fun update(settings: ReaderSettings) {
    val before = this.settings
    this.settings = settings
    // These do not change how the page looks.
    val sameLook =
      settings.copy(lookupSource = before.lookupSource, speechSpeed = before.speechSpeed)
    if (sameLook == before) return
    applyLook()
    navigator.submitPreferences(preferences())
    keepPlace()
  }

  private fun applyLook() {
    view.setColors(settings.paper.background, settings.paper.text)
    // The curl only knows how to turn from right to left.
    view.curlsPages =
      settings.pageTurn == PageTurn.Curl &&
        !fixedLayout &&
        ready.publication.metadata.readingProgression !=
          org.readium.r2.shared.publication.ReadingProgression.RTL
  }

  private fun preferences() =
    EpubPreferences(
      theme =
        when (settings.paper) {
          Paper.White -> Theme.LIGHT
          Paper.Sepia -> Theme.SEPIA
          Paper.Night -> Theme.DARK
        },
      backgroundColor = Color(settings.paper.background),
      textColor = Color(settings.paper.text),
      fontSize = settings.textSize / 100.0,
      fontFamily =
        when (settings.font) {
          BookFont.Original -> null
          BookFont.Serif -> FontFamily.SERIF
          BookFont.SansSerif -> FontFamily.SANS_SERIF
          BookFont.OpenDyslexic -> FontFamily.OPEN_DYSLEXIC
        },
      pageMargins =
        when (settings.margins) {
          PageMargins.Narrow -> 0.6
          PageMargins.Normal -> 1.2
          PageMargins.Wide -> 2.0
        },
      lineHeight =
        when (settings.lineSpacing) {
          LineSpacing.Original -> null
          LineSpacing.Tight -> 1.2
          LineSpacing.Normal -> 1.5
          LineSpacing.Loose -> 1.9
        },
      // Readium only changes the line spacing when the book's own layout rules are off.
      publisherStyles = settings.lineSpacing == LineSpacing.Original,
      scroll = false,
    )

  private var placeJob: Job? = null

  /**
   * Stays at the same words while the text is laid out again. Readium only keeps the percentage,
   * which can be pages off in a long chapter.
   */
  private fun keepPlace() {
    if (!::navigator.isInitialized || fixedLayout) return
    placeJob?.cancel()
    placeJob = scope.launch {
      // A new font or size is not applied at once, so correct a few times until it has settled.
      repeat(8) {
        delay(70)
        run(PageScript.RETURN_TO_PLACE)
      }
    }
  }

  private companion object {
    const val TAP_EDGE = 0.3f
    const val HIGHLIGHT = 0xFFFFC107.toInt()

    const val MOVES_BEFORE_LINK_IS_OLD = 3
  }
}
