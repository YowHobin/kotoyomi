package com.kotoyomi.app

import com.kotoyomi.app.data.Http
import com.kotoyomi.app.data.HttpException
import java.io.File
import java.io.IOException

/** Answers from memory, so tests need no connection. */
class FakeHttp : Http {
  val pages = mutableMapOf<String, String>()
  val files = mutableMapOf<String, File>()
  @Volatile var offline = false

  override suspend fun bytes(url: String): ByteArray {
    if (offline) throw IOException("offline")
    return pages[url]?.encodeToByteArray() ?: throw HttpException(404)
  }

  override suspend fun download(
    url: String,
    file: File,
    headersFor: (url: String) -> Map<String, String>,
  ) {
    if (offline) throw IOException("offline")
    (files[url] ?: throw HttpException(404)).copyTo(file, overwrite = true)
  }
}

private const val CATALOG = "application/atom+xml;profile=opds-catalog"

/** The way Project Gutenberg writes its catalog, cut down to the parts that matter. */
fun feed(entries: String, next: String? = null) =
  """<?xml version="1.0" encoding="utf-8"?>
  <feed xmlns="http://www.w3.org/2005/Atom" xmlns:dcterms="http://purl.org/dc/terms/">
  <title>A feed</title><author><name>Project Gutenberg</name></author>
  <link rel="self" type="$CATALOG" href="/ebooks.opds/"/>
  ${next?.let { """<link rel="next" type="$CATALOG" href="$it"/>""" }.orEmpty()}
  $entries</feed>"""

fun linkEntry(title: String, about: String, href: String) =
  """<entry><title>$title</title><content type="text">$about</content>
  <link type="$CATALOG" rel="subsection" href="$href"/>
  <link type="image/png" rel="http://opds-spec.org/image/thumbnail" href="data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="/></entry>"""

fun bookEntry(title: String, vararg epubs: Pair<String, String>) =
  """<entry><title>$title</title><content type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml">
  <p>This edition has images.</p><p>
  Summary:
  A traveller goes
  far &amp; wide.
  </p><p>Language: English</p></div></content>
  <rights>Public domain in the USA.</rights><author><name>Wells, H. G.</name></author>
  ${epubs.joinToString("") { (name, href) -> """<link type="application/epub+zip" rel="http://opds-spec.org/acquisition" title="$name" length="305802" href="$href"/>""" }}
  <link type="application/x-mobipocket-ebook" rel="http://opds-spec.org/acquisition" title="Kindle" href="https://www.gutenberg.org/35.kindle"/>
  <link type="image/jpeg" rel="http://opds-spec.org/image" href="/35.jpg"/>
  <link type="$CATALOG" rel="related" href="/ebooks/author/30.opds" title="By Wells"/></entry>"""
