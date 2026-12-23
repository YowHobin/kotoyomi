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
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParserException

/** Free books from Project Gutenberg, and downloads from the sites that the reader added. */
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
  suspend fun add(book: CatalogBook): ImportResult = add(book.epub.url, "${book.title}.epub")

  /** The same for any address. A book that does not say its title is called [fileName]. */
  suspend fun add(
    url: String,
    fileName: String,
    headersFor: (url: String) -> Map<String, String> = { emptyMap() },
  ): ImportResult =
    withContext(Dispatchers.IO) {
      val folder = File(context.cacheDir, "download-${UUID.randomUUID()}")
      try {
        if (!folder.mkdirs()) throw IOException("Cannot create a folder for the download")
        val name = fileName.replace(Regex("[^\\w .-]"), "_").takeLast(80).ifBlank { "book.epub" }
        val file = File(folder, name)
        http.download(url, file, headersFor)
        library.import(file.toUri())
      } finally {
        folder.deleteRecursively()
      }
    }

  companion object {
    const val START = "https://www.gutenberg.org/ebooks.opds/"

    fun searchUrl(query: String): String =
      "https://www.gutenberg.org/ebooks/search.opds/?query=" + URLEncoder.encode(query, "UTF-8")
  }
}
