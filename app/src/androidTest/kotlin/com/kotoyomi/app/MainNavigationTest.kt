package com.kotoyomi.app

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.core.net.toUri
import androidx.core.view.children
import androidx.test.espresso.Espresso.pressBack
import com.kotoyomi.app.data.catalog.Catalog
import com.kotoyomi.app.data.settings.AppearanceSettings
import com.kotoyomi.app.data.settings.ThemeMode
import com.kotoyomi.app.ui.reader.StartAt
import com.kotoyomi.app.ui.theme.KotoyomiTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class MainNavigationTest {
  @get:Rule(order = 0) val library = TestLibrary()
  @get:Rule(order = 1) val rule = createAndroidComposeRule<ComponentActivity>()

  private var settings by mutableStateOf(AppearanceSettings())

  private var opened: StartAt? = null

  @Before
  fun setup() {
    rule.setContent {
      KotoyomiTheme {
        MainNavigation(
          appearance = settings,
          onUpdateAppearance = { settings = it(settings) },
          graph = library.graph,
          onRead = { _, startAt -> opened = startAt },
        )
      }
    }
  }

  private fun addBook(title: String, author: String) {
    val file = writeEpub(library.newFile("$title.epub"), title, author)
    runBlocking { library.repository.import(file.toUri()) }
    waitFor(title)
  }

  private fun waitFor(text: String) =
    rule.waitUntil(15_000) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

  private fun tab(name: String) = rule.onNode(hasText(name) and isSelectable())

  @Test
  fun eachTabShowsItsScreen() {
    waitFor("Your library is empty")
    tab("History").performClick()
    rule.onNodeWithText("Nothing read yet").assertExists()
    tab("Browse").performClick()
    waitFor("Can’t load this page")
    tab("Words").performClick()
    rule.onNodeWithText("No saved words").assertExists()
    tab("More").performClick()
    rule.onNodeWithText("Appearance").assertExists()
    tab("Library").performClick()
    waitFor("Your library is empty")
  }

  @Test
  fun backReturnsToTheLibraryFromAnyTab() {
    tab("History").performClick()
    tab("Words").performClick()
    pressBack()
    tab("Library").assertIsSelected()
  }

  @Test
  fun booksCanBeSearchedAndSorted() {
    addBook("Alpha", "Zed")
    addBook("Beta", "Young")
    // Newest first, so Beta is to the left of Alpha.
    fun left(title: String) = rule.onNodeWithText(title).getUnclippedBoundsInRoot().left
    assertTrue(left("Beta") < left("Alpha"))
    rule.onNodeWithContentDescription("Sort").performClick()
    rule.onNodeWithText("Title").performClick()
    rule.waitUntil(5_000) { left("Alpha") < left("Beta") }

    rule.onNodeWithContentDescription("Search").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("zed")
    rule.waitUntil(5_000) { rule.onAllNodesWithText("Beta").fetchSemanticsNodes().isEmpty() }
    rule.onNodeWithText("Alpha").assertExists()
    rule.onNode(hasSetTextAction()).performTextReplacement("nobody")
    waitFor("No matches")
    rule.onNodeWithContentDescription("Close search").performClick()
    waitFor("Beta")
  }

  @Test
  fun aBookCanBeOpenedAndRemoved() {
    addBook("Alpha", "Zed")
    rule.onNodeWithText("Alpha").performClick()
    waitFor("Contents")
    rule.onNodeWithText("A bold story.").assertExists()
    rule.onNodeWithText("Read").performClick()
    assertEquals(StartAt.LastPlace, opened)
    rule.onNodeWithText("A Section").performClick()
    assertEquals(StartAt.Chapter("OPS/one.xhtml#s"), opened)

    rule.onNodeWithContentDescription("Remove book").performClick()
    rule.onNodeWithText("Cancel").performClick()
    rule.onNodeWithText("Contents").assertExists()
    rule.onNodeWithContentDescription("Remove book").performClick()
    rule.onNodeWithText("Remove").performClick()
    waitFor("Your library is empty")
  }

  @Test
  fun booksCanBePutInCategories() {
    addBook("Alpha", "Zed")
    addBook("Beta", "Young")
    rule.onNodeWithText("Alpha").performClick()
    waitFor("Contents")
    rule.onNodeWithContentDescription("Categories").performClick()
    rule.onNodeWithText("New category").performClick()
    rule.onNode(hasSetTextAction()).performTextInput("Favorites")
    rule.onNodeWithText("OK").performClick()
    waitFor("Favorites")
    rule.onNodeWithText("Favorites").assertIsOn()
    rule.onNodeWithText("OK").performClick()
    pressBack()
    waitFor("Favorites")
    rule.onNodeWithText("Favorites").performClick()
    rule.waitUntil(5_000) { rule.onAllNodesWithText("Beta").fetchSemanticsNodes().isEmpty() }
    rule.onNodeWithText("Alpha").assertExists()
    rule.onNodeWithText("Finished").performClick()
    waitFor("No books here")

    tab("More").performClick()
    rule.onNodeWithText("Categories").performClick()
    waitFor("Favorites")
    rule.onNodeWithContentDescription("Rename").performClick()
    rule.onNode(hasSetTextAction()).performTextReplacement("Classics")
    rule.onNodeWithText("OK").performClick()
    waitFor("Classics")
    rule.onNodeWithContentDescription("Delete").performClick()
    rule.onNodeWithText("Delete").performClick()
    waitFor("No categories")
  }

  @Test
  fun freeBooksCanBeFoundAndAdded() {
    val search = "https://www.gutenberg.org/ebooks/search.opds/?query=time+machine"
    val page = "https://www.gutenberg.org/ebooks/35.opds"
    val epub = "https://www.gutenberg.org/ebooks/35.epub3.images"
    with(library.http) {
      pages[Catalog.START] = feed(linkEntry("Popular", "Our most popular books.", "/popular"))
      pages[search] = feed(linkEntry("The Time Machine", "H. G. Wells", page), "$search&amp;p=2")
      pages["$search&p=2"] = feed(linkEntry("Indian Tales", "Rudyard Kipling", "/8649.opds"))
      pages[page] = feed(bookEntry("The Time Machine", "EPUB3" to epub))
      files[epub] = writeEpub(library.newFile("time.epub"), "The Time Machine", "H. G. Wells")
    }
    tab("Browse").performClick()
    waitFor("Popular")
    rule.onNode(hasSetTextAction()).performTextInput("time machine")
    rule.onNode(hasSetTextAction()).performImeAction()
    waitFor("Indian Tales")
    rule.onNodeWithText("The Time Machine").performClick()
    waitFor("A traveller goes far & wide.")

    library.http.offline = true
    rule.onNodeWithText("Add to library", substring = true).performClick()
    waitFor("The book couldn’t be added. Check your connection and try again.")
    library.http.offline = false
    rule.onNodeWithText("Add to library", substring = true).performClick()
    waitFor("Open in library")
    rule.onNodeWithText("Open in library").performClick()
    waitFor("Chapter One")
    val folders = library.booksDir.listFiles().orEmpty()
    assertEquals(1, folders.size)
  }

  /** Answers for a website, as there is no connection to a real one here. */
  private inner class FakeSite(private val real: WebViewClient) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
      when (request.url.path) {
        "/book.epub" -> answer("application/epub+zip", "PK")
        "/notes.pdf" -> answer("application/pdf", "%PDF")
        else -> answer("text/html", """<a id="epub" href="/book.epub">a</a><a id="pdf" href="/notes.pdf">b</a>""")
      }

    private fun answer(type: String, body: String) =
      WebResourceResponse(type, "utf-8", body.byteInputStream())

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) =
      real.onPageStarted(view, url, favicon)
  }

  private fun webView(): WebView {
    fun find(view: View): WebView? =
      view as? WebView ?: (view as? ViewGroup)?.children?.firstNotNullOfOrNull(::find)
    return checkNotNull(find(rule.activity.window.decorView))
  }

  private fun runInSite(script: String): String {
    val answer = CompletableDeferred<String>()
    rule.runOnUiThread { webView().evaluateJavascript(script, answer::complete) }
    return runBlocking { withTimeout(5_000) { answer.await() } }
  }

  @Test
  fun booksCanBeDownloadedFromTheReadersOwnSite() {
    library.http.files["https://books.example/book.epub"] =
      writeEpub(library.newFile("site.epub"), "Found Online", "Someone")
    tab("Browse").performClick()
    rule.onNodeWithText("Add a site").performClick()
    rule.onNodeWithText("Link").performTextInput("not a link")
    rule.onNodeWithText("Add").performClick()
    rule.onNodeWithText("This isn’t a web address").assertExists()
    rule.onNodeWithText("Link").performTextReplacement("books.example")
    rule.onNodeWithText("Name (optional)").performTextInput("My books")
    rule.onNodeWithText("Add").performClick()
    waitFor("My books")
    rule.waitUntil(5_000) {
      rule.onAllNodes(hasContentDescription("Remove site")).fetchSemanticsNodes().isNotEmpty()
    }
    rule.runOnUiThread {
      val view = webView()
      view.webViewClient = FakeSite(WebViewClient())
      view.loadUrl("https://books.example")
    }
    rule.waitUntil(10_000) { runInSite("!!document.getElementById('epub')") == "true" }

    runInSite("document.getElementById('pdf').click()")
    waitFor("That isn’t an EPUB, so it wasn’t added")
    library.http.offline = true
    runInSite("document.getElementById('epub').click()")
    waitFor("The book couldn’t be added. Check your connection and try again.")
    library.http.offline = false
    runInSite("document.getElementById('epub').click()")
    waitFor("Added to your library")
    rule.onNodeWithText("Open").performClick()
    waitFor("Found Online")
    waitFor("Chapter One")
    pressBack()

    waitFor("My books")
    rule.onNodeWithContentDescription("Remove site").performClick()
    rule.onNodeWithText("Remove").performClick()
    waitFor("Add a site")
    rule.waitUntil(5_000) { rule.onAllNodesWithText("My books").fetchSemanticsNodes().isEmpty() }
    assertEquals(1, runBlocking { library.repository.books.first() }.size)
  }

  @Test
  fun themeCanBeChanged() {
    tab("More").performClick()
    rule.onNodeWithText("Appearance").performClick()
    rule.onNodeWithText("Dark").performClick()
    rule.onNodeWithText("Pure black").performClick()
    assertEquals(ThemeMode.Dark, settings.themeMode)
    assertEquals(true, settings.pureBlack)
    rule.onNodeWithContentDescription("Back").performClick()
    tab("More").assertIsSelected()
  }
}
