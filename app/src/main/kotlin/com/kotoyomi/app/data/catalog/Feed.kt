package com.kotoyomi.app.data.catalog

import android.util.Xml
import java.net.URI
import java.net.URISyntaxException
import org.xmlpull.v1.XmlPullParser

/** One page of an online book catalog, in the OPDS format. */
data class Feed(
  val title: String,
  /** Pages to go to: lists of books, or the page of one book. */
  val links: List<FeedLink>,
  /** Set when this is the page of a book. */
  val book: CatalogBook?,
  /** The rest of a long list. */
  val nextUrl: String?,
)

data class FeedLink(
  val title: String,
  val subtitle: String?,
  val url: String,
  /** A small picture inside the feed itself, as a data: address. */
  val image: String?,
)

data class CatalogBook(
  val title: String,
  val author: String?,
  val summary: String?,
  val rights: String?,
  val coverUrl: String?,
  val epub: Download,
)

data class Download(val url: String, val size: Long?)

/** Reads a feed that came from [url]. Throws an XmlPullParserException when it is not one. */
fun parseFeed(xml: String, url: String): Feed {
  val parser = Xml.newPullParser()
  parser.setInput(xml.reader())
  val base = URI(url)
  var title = ""
  var nextUrl: String? = null
  val entries = mutableListOf<Entry>()
  while (parser.next() != XmlPullParser.END_DOCUMENT) {
    if (parser.eventType != XmlPullParser.START_TAG) continue
    when (parser.name) {
      "entry" -> entries += parser.readEntry(base)
      "title" -> title = parser.readText()
      "link" -> if (parser.attribute("rel") == "next") nextUrl = base.at(parser.attribute("href"))
    }
  }
  return Feed(
    title = title,
    links = entries.mapNotNull(Entry::toLink),
    book = bookOf(entries.filter { it.epubs.isNotEmpty() }),
    nextUrl = nextUrl,
  )
}

private class Entry {
  var title = ""
  var author: String? = null
  var content = ""
  var summary: String? = null
  var rights: String? = null
  var page: String? = null
  var image: String? = null
  var cover: String? = null
  val epubs = mutableListOf<Epub>()

  fun toLink(): FeedLink? =
    page
      ?.takeIf { epubs.isEmpty() }
      ?.let { FeedLink(title, author ?: content.ifEmpty { null }, it, image) }
}

private class Epub(val title: String, val url: String, val size: Long?)

private fun XmlPullParser.readEntry(base: URI): Entry {
  val entry = Entry()
  val depth = depth
  while (next() != XmlPullParser.END_TAG || this.depth > depth) {
    if (eventType == XmlPullParser.END_DOCUMENT) break
    if (eventType != XmlPullParser.START_TAG) continue
    when (name) {
      "title" -> entry.title = readText()
      "name" -> entry.author = entry.author ?: readText()
      "content" -> entry.content = readText()
      "summary" -> entry.summary = readText()
      "rights" -> entry.rights = readText()
      "link" -> readLink(entry, base)
    }
  }
  return entry
}

private fun XmlPullParser.readLink(entry: Entry, base: URI) {
  val url = attribute("href") ?: return
  val type = attribute("type").orEmpty()
  when (attribute("rel")) {
    "subsection" -> if ("atom+xml" in type) entry.page = base.at(url)
    "$OPDS/image" -> entry.cover = base.at(url)
    "$OPDS/image/thumbnail" -> if (url.startsWith("data:image/")) entry.image = url
    "$OPDS/acquisition",
    "$OPDS/acquisition/open-access" ->
      if (type == "application/epub+zip") {
        base.at(url)?.let {
          entry.epubs +=
            Epub(attribute("title").orEmpty(), it, attribute("length")?.toLongOrNull())
        }
      }
  }
}

/** Catalogs list each edition of a book separately, such as one with and one without pictures. */
private fun bookOf(editions: List<Entry>): CatalogBook? {
  val best = editions.flatMap { it.epubs }.minByOrNull { rank(it) } ?: return null
  val edition = editions.first { best in it.epubs }
  return CatalogBook(
    title = edition.title,
    author = edition.author,
    summary = edition.summary ?: summaryIn(edition.content),
    rights = edition.rights,
    coverUrl = edition.cover,
    epub = Download(best.url, best.size),
  )
}

/** Newer files with pictures come first. */
private fun rank(epub: Epub): Int {
  val withoutPictures = "no images" in epub.title || "noimages" in epub.url
  val isNew = "EPUB3" in epub.title || "epub3" in epub.url
  return (if (withoutPictures) 2 else 0) + (if (isNew) 0 else 1)
}

/** Project Gutenberg puts everything about a book in one text, a paragraph for each part. */
private fun summaryIn(content: String): String? =
  content.lines().firstNotNullOfOrNull { line ->
    line.takeIf { it.startsWith("Summary:") }?.removePrefix("Summary:")?.trim()
  }

/** All the text up to the end of this element, with each paragraph on its own line. */
private fun XmlPullParser.readText(): String {
  val depth = depth
  val lines = StringBuilder()
  while (next() != XmlPullParser.END_TAG || this.depth > depth) {
    when (eventType) {
      XmlPullParser.TEXT -> lines.append(text.replace(Regex("\\s+"), " "))
      XmlPullParser.END_TAG -> if (name == "p" || name == "div") lines.append('\n')
      XmlPullParser.END_DOCUMENT -> break
    }
  }
  return lines.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
}

private fun XmlPullParser.attribute(name: String): String? = getAttributeValue(null, name)

private fun URI.at(href: String?): String? =
  try {
    href?.let { resolve(it).toString() }?.takeIf { it.startsWith("https://") }
  } catch (_: IllegalArgumentException) {
    null
  } catch (_: URISyntaxException) {
    null
  }

private const val OPDS = "http://opds-spec.org"
