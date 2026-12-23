package com.kotoyomi.app.data.catalog

import com.kotoyomi.app.ui.site.mayBeEpub
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteTest {
  @Test
  fun `a typed link becomes a secure address`() {
    assertEquals("https://example.com", siteUrl(" example.com "))
    assertEquals("https://example.com/books?q=a", siteUrl("http://example.com/books?q=a"))
    assertEquals("https://Example.com:8443/a", siteUrl("HTTPS://Example.com:8443/a")?.replace("HTTPS", "https"))
  }

  @Test
  fun `what is not a web address is turned away`() {
    listOf("", "books", "two words.com", "ftp://example.com", "file:///sdcard/a.html").forEach {
      assertNull(it, siteUrl(it))
    }
    assertNull(siteUrl("javascript:alert(1)"))
    assertNull(siteUrl("https://trusted.com@example.com"))
  }

  @Test
  fun `the host says whose site it is`() {
    assertEquals("example.com", hostOf("https://www.example.com/trusted.com"))
    assertEquals("", hostOf("about:blank"))
    assertEquals("", hostOf("not an address"))
  }

  @Test
  fun `only files that can be an EPUB are downloaded`() {
    assertTrue(mayBeEpub("Dune.EPUB", "text/plain"))
    assertTrue(mayBeEpub("download", "application/epub+zip"))
    assertTrue(mayBeEpub("35.bin", "application/octet-stream"))
    assertFalse(mayBeEpub("Dune.pdf", "application/pdf"))
    assertFalse(mayBeEpub("setup.apk", "application/octet-stream"))
    assertFalse(mayBeEpub("books.zip", "application/zip"))
  }
}
