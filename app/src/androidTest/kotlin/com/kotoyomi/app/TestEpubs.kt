package com.kotoyomi.app

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes a small but valid EPUB 3 with two chapters, the first of which has a section halfway.
 *
 * With [words], each chapter gets that many numbered words: "one0 one1 …" and "two0 two1 …".
 */
fun writeEpub(
  file: File,
  title: String = "The Test Book",
  author: String? = "Ada Writer",
  withCover: Boolean = true,
  adobeLocked: Boolean = false,
  words: Int = 0,
  style: String = "",
  start: String = "",
): File {
  val cover =
    ByteArrayOutputStream().also {
      val bitmap = Bitmap.createBitmap(1000, 1500, Bitmap.Config.ARGB_8888)
      bitmap.eraseColor(Color.RED)
      bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
    }
  fun page(heading: String, word: String): String {
    val paragraphs =
      (0..<words).chunked(60).joinToString("") { numbers ->
        val middle = if (words / 2 in numbers) """<h2 id="s">Halfway</h2>""" else ""
        middle + numbers.joinToString(" ", "<p>", "</p>") { "<span>$word$it</span>" }
      }
    val body = paragraphs.ifEmpty { """<p id="s">Text.</p>""" }
    return """<html xmlns="http://www.w3.org/1999/xhtml"><head><title>$heading</title><style>$style</style></head><body><h1>$heading</h1>$start$body</body></html>"""
  }
  ZipOutputStream(file.outputStream()).use { zip ->
    fun add(name: String, bytes: ByteArray) {
      zip.putNextEntry(ZipEntry(name))
      zip.write(bytes)
      zip.closeEntry()
    }
    fun add(name: String, text: String) = add(name, text.trimIndent().toByteArray())
    add("mimetype", "application/epub+zip")
    add(
      "META-INF/container.xml",
      """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="OPS/book.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""",
    )
    if (adobeLocked) {
      add("META-INF/rights.xml", """<rights xmlns="http://ns.adobe.com/adept"/>""")
      add(
        "META-INF/encryption.xml",
        """<encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><EncryptedData xmlns="http://www.w3.org/2001/04/xmlenc#"><KeyInfo xmlns="http://www.w3.org/2000/09/xmldsig#"><resource xmlns="http://ns.adobe.com/adept">urn:uuid:1</resource></KeyInfo><CipherData><CipherReference URI="OPS/one.xhtml"/></CipherData></EncryptedData></encryption>""",
      )
    }
    add(
      "OPS/book.opf",
      """<?xml version="1.0"?>
      <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
      <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="id">$title</dc:identifier><dc:title>$title</dc:title><dc:language>en</dc:language>
      ${author?.let { "<dc:creator>$it</dc:creator>" }.orEmpty()}
      <dc:description>&lt;p&gt;A &lt;b&gt;bold&lt;/b&gt; story.&lt;/p&gt;</dc:description></metadata>
      <manifest><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
      <item id="one" href="one.xhtml" media-type="application/xhtml+xml"/><item id="two" href="two.xhtml" media-type="application/xhtml+xml"/>
      ${if (withCover) """<item id="cover" href="cover.png" media-type="image/png" properties="cover-image"/>""" else ""}</manifest>
      <spine><itemref idref="one"/><itemref idref="two"/></spine></package>""",
    )
    add(
      "OPS/nav.xhtml",
      """<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><body><nav epub:type="toc"><ol><li><a href="one.xhtml">Chapter One</a><ol><li><a href="one.xhtml#s">A Section</a></li></ol></li><li><a href="two.xhtml">Chapter Two</a></li></ol></nav></body></html>""",
    )
    add("OPS/one.xhtml", page("Chapter One", "one"))
    add("OPS/two.xhtml", page("Chapter Two", "two"))
    if (withCover) add("OPS/cover.png", cover.toByteArray())
  }
  return file
}
