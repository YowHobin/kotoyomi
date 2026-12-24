package com.kotoyomi.app.ui

import android.content.res.Resources
import android.os.ParcelFileDescriptor
import android.view.View
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.net.toUri
import androidx.core.view.children
import androidx.core.view.isVisible
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.pressBack
import androidx.test.platform.app.InstrumentationRegistry
import com.kotoyomi.app.R
import com.kotoyomi.app.TestLibrary
import com.kotoyomi.app.data.library.ImportResult
import com.kotoyomi.app.data.settings.PageTurn
import com.kotoyomi.app.ui.reader.CurlView
import com.kotoyomi.app.ui.reader.PageScript
import com.kotoyomi.app.ui.reader.PagesView
import com.kotoyomi.app.ui.reader.ReaderActivity
import com.kotoyomi.app.ui.reader.StartAt
import com.kotoyomi.app.writeEpub
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.mediatype.MediaType

/** Reads a book in which every word is numbered, so a skipped or repeated line shows up. */
class ReaderTest {
  @get:Rule(order = 0) val library = TestLibrary()
  @get:Rule(order = 1) val rule = createEmptyComposeRule()

  private lateinit var scenario: ActivityScenario<ReaderActivity>
  private var bookId = 0L

  @Before
  fun addBook() = runBlocking {
    // Android's one-time tip about full screen would cover the page on a new device.
    shell("settings put secure immersive_mode_confirmations confirmed")
    library.useInApp()
    library.repository.import(writeEpub(library.newFile("b.epub"), words = WORDS).toUri())
    bookId = library.repository.books.first().single().id
  }

  @After
  fun close() {
    if (::scenario.isInitialized) scenario.close()
  }

  private fun open(startAt: StartAt = StartAt.LastPlace) {
    scenario =
      ActivityScenario.launch(
        ReaderActivity.intent(ApplicationProvider.getApplicationContext(), bookId, startAt)
      )
    waitForPage { it.isNotEmpty() }
  }

  /** Runs JavaScript in the book's page. */
  private suspend fun runInPage(script: String): String? {
    var pages: EpubNavigatorFragment? = null
    scenario.onActivity {
      pages =
        it.supportFragmentManager.findFragmentById(R.id.reader_pages) as? EpubNavigatorFragment
    }
    return withContext(Dispatchers.Main) { pages?.evaluateJavascript(script) }
  }

  /** The numbered words on the page, in order. */
  private fun wordsOnPage(): List<String> = runBlocking {
    val json =
      runInPage(
        """[...document.querySelectorAll('span')].filter(word => {
          const box = word.getBoundingClientRect();
          const middle = (box.left + box.right) / 2;
          return middle > 0 && middle < innerWidth;
        }).map(word => word.textContent)"""
      )
    val words = if (json == null || json == "null") JSONArray() else JSONArray(json)
    List(words.length()) { words.getString(it) }
  }

  /** Waits for a page that fits [condition] and has stopped moving. */
  private fun waitForPage(
    timeoutMillis: Long = 10_000,
    condition: (List<String>) -> Boolean,
  ): List<String> {
    var last = emptyList<String>()
    try {
      rule.waitUntil(timeoutMillis) {
        val before = last
        Thread.sleep(150)
        last = wordsOnPage()
        last == before && condition(last)
      }
    } catch (e: ComposeTimeoutException) {
      throw AssertionError("Still on ${last.firstOrNull()} to ${last.lastOrNull()}", e)
    }
    return last
  }

  private fun shell(command: String) {
    val output =
      InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
  }

  private val screen = Resources.getSystem().displayMetrics

  private fun tap(across: Float) =
    shell("input tap ${(screen.widthPixels * across).toInt()} ${screen.heightPixels / 2}")

  private fun swipe(from: Float, to: Float) {
    val y = screen.heightPixels / 2
    val width = screen.widthPixels
    shell("input swipe ${(width * from).toInt()} $y ${(width * to).toInt()} $y 200")
  }

  private fun openMenu() {
    tap(0.5f)
    rule.waitUntil(5_000) {
      rule.onAllNodes(hasText("The Test Book")).fetchSemanticsNodes().isNotEmpty()
    }
  }

  private fun readToTheEnd() {
    val read = wordsOnPage().toMutableList()
    while (read.last() != "two${WORDS - 1}") {
      val page = wordsOnPage()
      tap(0.9f)
      read += waitForPage { it.isNotEmpty() && it != page }
    }
    assertEquals(List(WORDS) { "one$it" } + List(WORDS) { "two$it" }, read)
  }

  @Test
  fun readsEveryWordFromStartToEnd() {
    open()
    readToTheEnd()
    // There is nothing after the last page, so it must not turn.
    val lastPage = wordsOnPage()
    Thread.sleep(1000)
    shell("input motionevent DOWN ${screen.widthPixels * 4 / 5} 900")
    shell("input motionevent MOVE ${screen.widthPixels / 2} 900")
    shell("input motionevent MOVE ${screen.widthPixels / 4} 900")
    Thread.sleep(500)
    scenario.onActivity { activity ->
      val pages = activity.findViewById<View>(R.id.reader_pages).parent as PagesView
      assertFalse(pages.children.any { it is CurlView && it.isVisible })
    }
    shell("input motionevent UP ${screen.widthPixels / 4} 900")
    assertEquals(lastPage, wordsOnPage())
  }

  @Test
  fun readsEveryWordWithSlidingPages() {
    runBlocking { library.settings.updateReader { it.copy(pageTurn = PageTurn.Slide) } }
    open()
    readToTheEnd()
  }

  @Test
  fun everyBookGetsTheSameEvenMargins() = runBlocking {
    /** The space left and right of an element, without the page's own margins. */
    suspend fun margins(selector: String): List<Int> {
      val spaces =
        runInPage(
          """(() => {
            // Each page is a column, so only look at the first part of each box.
            const body = getComputedStyle(document.body);
            const page = document.body.getClientRects()[0];
            const box = document.querySelector('$selector').getClientRects()[0];
            return [
              Math.round(box.left - page.left - parseFloat(body.paddingLeft)),
              Math.round(page.right - parseFloat(body.paddingRight) - box.right)
            ];
          })()"""
        )
      return JSONArray(spaces).let { listOf(it.getInt(0), it.getInt(1)) }
    }

    suspend fun openWith(style: String) {
      close()
      val title = "Book ${style.hashCode()}"
      val epub =
        writeEpub(
          library.newFile("$title.epub"),
          title,
          words = WORDS,
          style = "$style blockquote { font-size: 10px }",
          start = "<blockquote>Quote</blockquote><p id='hang'>Hanging</p><p id='poem'>Poem</p>",
        )
      bookId = (library.repository.import(epub.toUri()) as ImportResult.Added).bookId
      open()
    }

    openWith(
      """p { margin: 0 0 0 3em; text-indent: 2em } h1 { text-align: center; margin: 0 0 0 1em }
      blockquote { margin: 0 2em 0 4em } #poem { margin-left: 5em; text-indent: 0 }
      #hang { margin-left: 5em; text-indent: -2em }"""
    )
    assertEquals("text on one side", listOf(0, 0), margins("p:not([id])"))
    assertEquals("centered heading", listOf(0, 0), margins("h1"))
    assertEquals("quote", listOf(40, 20), margins("blockquote"))
    assertTrue("line of a poem", margins("#poem")[0] > 50)

    openWith("p { margin: 0 2em; font-size: 10px } #hang { margin: 0; padding: 0 }")
    assertEquals("wide on both sides", listOf(0, 0), margins("p:not([id])"))
    openWith("p { margin: 0 0 0 3em; text-indent: -3em; font-size: 10px }")
    assertEquals("room for a hanging first line", listOf(30, 0), margins("p:not([id])"))
    readToTheEnd()
  }

  @Test
  fun swipesTurnThePageBothWays() {
    open()
    val first = wordsOnPage()
    swipe(0.8f, 0.3f)
    val second = waitForPage { it.isNotEmpty() && it != first }
    assertEquals(number(first.last()) + 1, number(second.first()))
    swipe(0.2f, 0.7f)
    waitForPage { it == first }

    // A short, slow swipe lets go of the page again.
    shell("input swipe ${screen.widthPixels / 2} 900 ${screen.widthPixels / 2 - 150} 900 390")
    Thread.sleep(1200)
    assertEquals(first, wordsOnPage())
  }

  @Test
  fun changingTheTextSizeStaysAtTheSameWords() {
    open(StartAt.Chapter("OPS/one.xhtml#s"))
    repeat(2) {
      val page = wordsOnPage()
      tap(0.9f)
      waitForPage { it.isNotEmpty() && it != page }
    }
    val before = wordsOnPage()
    openMenu()
    rule.onNodeWithContentDescription("Reading settings").performClick()
    repeat(5) {
      rule.onNodeWithContentDescription("Larger text").performClick()
      waitForPage { before.first() in it }
    }
    Thread.sleep(700)
    val larger = wordsOnPage()
    assertTrue("$larger", before.first() in larger && larger.size < before.size)
    repeat(5) { rule.onNodeWithContentDescription("Smaller text").performClick() }
    Thread.sleep(1500)
    waitForPage { it == before }
    assertEquals(100, runBlocking { library.settings.reader.first().textSize })
  }

  @Test
  fun menuShowsAndOpensChapters() {
    open()
    openMenu()
    rule.onNodeWithText("Chapter One").assertExists()
    rule.onNodeWithContentDescription("Contents").performClick()
    rule.onNode(hasText("A Section") and hasClickAction()).performClick()
    waitForPage { "one${WORDS / 2}" in it }
    openMenu()
    rule.onNodeWithText("A Section").assertExists()

    rule
      .onNodeWithContentDescription("Progress through the book")
      .performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
    waitForPage { it.isNotEmpty() && it.first().startsWith("two") }
    rule.waitUntil(5_000) {
      rule.onAllNodes(hasText("Chapter Two")).fetchSemanticsNodes().isNotEmpty()
    }
    pressBack()
    rule.waitUntil(5_000) {
      rule.onAllNodes(hasText("Chapter Two")).fetchSemanticsNodes().isEmpty()
    }
  }

  @Test
  fun keepsThePageWhenAndroidRestartsTheScreen() {
    open(StartAt.Chapter("OPS/two.xhtml"))
    val first = wordsOnPage()
    assertEquals("two0", first.first())
    tap(0.9f)
    val page = waitForPage { it.isNotEmpty() && it != first }
    assertNotEquals(first, page)
    Thread.sleep(500)
    scenario.recreate()
    assertEquals(page, waitForPage { it.isNotEmpty() })
  }

  @Test
  fun reopensAtTheSameWordsWithAnotherTextSize() {
    open(StartAt.Chapter("OPS/one.xhtml#s"))
    val before = wordsOnPage()
    tap(0.9f)
    val left = waitForPage { it.isNotEmpty() && it != before }
    Thread.sleep(500)
    scenario.close()
    runBlocking { library.settings.updateReader { it.copy(textSize = 150) } }
    open()
    assertTrue("${left.first()} in ${wordsOnPage()}", left.first() in wordsOnPage())
    val book = runBlocking { library.repository.books.first().single() }
    assertTrue("${book.progress}", book.progress!! in 0.2f..0.5f)
    assertEquals("A Section", runBlocking { library.graph.reading.days.first().single().chapter })
  }

  @Test
  fun ribbonsMarkPagesAndFindThemAgain() {
    open(StartAt.Chapter("OPS/one.xhtml#s"))
    val marked = wordsOnPage()
    openMenu()
    rule.onNodeWithContentDescription("Mark this page with a ribbon").performClick()
    rule.waitUntil(5_000) {
      rule.onAllNodes(hasContentDescription("Remove ribbon")).fetchSemanticsNodes().isNotEmpty()
    }
    tap(0.5f)
    // The next page is not marked.
    tap(0.9f)
    waitForPage { it.isNotEmpty() && it != marked }
    openMenu()
    rule.onNodeWithContentDescription("Mark this page with a ribbon").assertExists()
    scenario.close()

    val place = runBlocking { library.repository.books.first().single().place }
    val ribbon = runBlocking { library.graph.reading.ribbons(bookId).first().single() }
    assertTrue(ribbon.text, ribbon.text.startsWith(marked.first()))
    open(StartAt.Place(ribbon.place))
    assertEquals(marked, wordsOnPage())
    // Looking at a marked page does not lose the place where reading stopped.
    Thread.sleep(500)
    assertEquals(place, runBlocking { library.repository.books.first().single().place })
    openMenu()
    rule.onNodeWithContentDescription("Remove ribbon").performClick()
    rule.waitUntil(5_000) {
      runBlocking { library.graph.reading.ribbons(bookId).first().isEmpty() }
    }
  }

  private fun waitForText(text: String) =
    rule.waitUntil(10_000) { rule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

  @Test
  fun aHeldWordShowsItsMeaningAndCanBeSaved() {
    open(StartAt.Chapter("OPS/one.xhtml#s"))
    val before = wordsOnPage()
    library.http.offline = true
    val x = screen.widthPixels / 2
    val y = screen.heightPixels / 2
    shell("input swipe $x $y $x $y 800")
    waitForText("Can’t connect. Check your internet connection.")

    // Any word that is asked for is in this dictionary.
    val entries = "https://api.dictionaryapi.dev/api/v2/entries/en/"
    before.forEach { word ->
      library.http.pages[entries + word] =
        """[{"word":"$word","phonetic":"/$word/","meanings":[{"partOfSpeech":"noun","definitions":[{"definition":"A numbered word.","example":"Like this."}],"synonyms":["digit"]}]}]"""
    }
    library.http.offline = false
    rule.onNodeWithText("Try again").performClick()
    waitForText("A numbered word.")
    rule.onNodeWithText("noun").assertExists()
    rule.onNodeWithText("Like this.").assertExists()
    rule.onNodeWithText("Similar: digit").assertExists()
    rule.onNodeWithContentDescription("Save word").performClick()
    rule.waitUntil(5_000) {
      rule.onAllNodes(hasContentDescription("Remove saved word")).fetchSemanticsNodes().isNotEmpty()
    }
    val saved = runBlocking { library.graph.words.observeWords().first().single() }
    assertTrue(saved.word, saved.word in before)
    assertTrue(saved.sentence, saved.word in saved.sentence.split(' '))
    assertEquals("A numbered word.", saved.meaning)
    pressBack()
    // Holding a word must not turn the page.
    assertEquals(before, waitForPage { it.isNotEmpty() })
    scenario.close()

    open(StartAt.Word(saved.place))
    assertTrue(saved.word in waitForPage { it.isNotEmpty() })
  }

  /** Readium leaves out the spaces between words that are styled separately. */
  @Test
  fun findsSentencesThatLostTheirSpaces() = runBlocking {
    open(StartAt.Chapter("OPS/one.xhtml#s"))
    runInPage(PageScript.SETUP)
    suspend fun find(sentence: String, before: String = "") =
      runInPage(
        PageScript.hasSentence(
          Locator(
            href = Url("OPS/one.xhtml")!!,
            mediaType = MediaType.XHTML,
            text = Locator.Text(before = before, highlight = sentence),
          )
        )
      )
    val half = WORDS / 2
    assertEquals("true", find("one${half}one${half + 1}one${half + 2}", before = "Halfway"))
    assertEquals("true", find("one$half one${half + 1}\n one${half + 2}"))
    assertEquals("false", find("one0one1"))
    assertEquals("null", find("not in the book"))
  }

  @Test
  fun readingAloudFollowsTheText() {
    open(StartAt.Chapter("OPS/one.xhtml#s"))
    val first = wordsOnPage()
    openMenu()
    rule.onNodeWithContentDescription("Read aloud").performClick()
    rule.waitUntil(15_000) {
      rule.onAllNodes(hasContentDescription("Pause")).fetchSemanticsNodes().isNotEmpty()
    }
    // Each paragraph is one sentence, so skipping a few leaves the page. The voice may still be
    // starting, which takes long on a busy phone.
    repeat(6) { rule.onNodeWithContentDescription("Next sentence").performClick() }
    val next = waitForPage(timeoutMillis = 45_000) { it.isNotEmpty() && it != first }
    assertTrue(number(next.first()) > number(first.first()))
    rule.onNodeWithContentDescription("Stop reading aloud").performClick()
    rule.onNodeWithContentDescription("Read aloud").assertExists()
  }

  private fun number(word: String) = word.drop(3).toInt()

  private companion object {
    const val WORDS = 1200
  }
}
