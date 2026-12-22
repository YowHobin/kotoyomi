package com.kotoyomi.app.data

import com.kotoyomi.app.bookEntry
import com.kotoyomi.app.data.catalog.parseFeed
import com.kotoyomi.app.feed
import com.kotoyomi.app.linkEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.xmlpull.v1.XmlPullParserException

class FeedTest {
  private val url = "https://www.gutenberg.org/ebooks/search.opds/?query=time"

  @Test
  fun readsAListOfBooks() {
    val entries =
      linkEntry("The Time Machine", "H. G. Wells", "/ebooks/35.opds") +
        linkEntry("Not safe", "", "http://example.com/a.opds")
    val feed = parseFeed(feed(entries, next = "?query=time&amp;start_index=26"), url)
    assertEquals("A feed", feed.title)
    assertNull(feed.book)
    val link = feed.links.single()
    assertEquals("The Time Machine", link.title)
    assertEquals("H. G. Wells", link.subtitle)
    assertEquals("https://www.gutenberg.org/ebooks/35.opds", link.url)
    assertTrue(link.image!!.startsWith("data:image/png"))
    assertEquals(
      "https://www.gutenberg.org/ebooks/search.opds/?query=time&start_index=26",
      feed.nextUrl,
    )
  }

  @Test
  fun choosesTheBestEditionOfABook() {
    val entries =
      bookEntry("Plain", "EPUB (older e-readers, no images)" to "https://a.example/35.epub.noimages") +
        bookEntry(
          "The Time Machine",
          "EPUB (older e-readers)" to "https://a.example/35.epub.images",
          "EPUB3 (E-readers)" to "https://a.example/35.epub3.images",
        )
    val feed = parseFeed(feed(entries), url)
    assertTrue(feed.links.isEmpty())
    val book = feed.book!!
    assertEquals("The Time Machine", book.title)
    assertEquals("Wells, H. G.", book.author)
    assertEquals("A traveller goes far & wide.", book.summary)
    assertEquals("https://www.gutenberg.org/35.jpg", book.coverUrl)
    assertEquals("https://a.example/35.epub3.images", book.epub.url)
    assertEquals(305802L, book.epub.size)
  }

  @Test
  fun refusesOtherPages() {
    assertThrows(XmlPullParserException::class.java) { parseFeed("Service unavailable", url) }
    assertThrows(XmlPullParserException::class.java) { parseFeed("<html><p>Oops</html>", url) }
  }
}
