package com.kotoyomi.app.data.catalog

import android.content.Context
import androidx.core.net.toUri
import com.kotoyomi.app.data.Http
import com.kotoyomi.app.data.library.ImportResult
import com.kotoyomi.app.data.library.LibraryRepository
import com.kotoyomi.app.data.text
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParserException

/** Free books from Project Gutenberg. */
class Catalog(
  private val context: Context,
  private val http: Http,
  private val library: LibraryRepository,
) {
  /** Throws an [IOException] when the page cannot be read. */
  suspend fun open(url: String): Feed {
    val xml = http.text(url)
    return withContext(Dispatchers.Default) {
      try {
        parseFeed(xml, url)
      } catch (e: XmlPullParserException) {
        throw IOException("Not a catalog page: $url", e)
      }
    }
  }

  /** Throws an [IOException] when it cannot be loaded. */
  suspend fun cover(url: String): ByteArray = http.bytes(url)

  /** Downloads the book into the library. Throws an [IOException] when that fails. */
  suspend fun add(book: CatalogBook): ImportResult =
    withContext(Dispatchers.IO) {
      val file = File.createTempFile("download", ".epub", context.cacheDir)
      try {
        http.download(book.epub.url, file)
        library.import(file.toUri())
      } finally {
        file.delete()
      }
    }

  companion object {
    const val START = "https://www.gutenberg.org/ebooks.opds/"

    fun searchUrl(query: String): String =
      "https://www.gutenberg.org/ebooks/search.opds/?query=" + URLEncoder.encode(query, "UTF-8")
  }
}
