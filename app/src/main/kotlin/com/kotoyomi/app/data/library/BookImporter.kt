package com.kotoyomi.app.data.library

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.util.Size
import androidx.core.text.HtmlCompat
import java.io.File
import java.io.IOException
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.coverFitting

sealed interface ImportResult {
  data class Added(val bookId: Long) : ImportResult

  data class Failed(val fileName: String, val reason: ImportProblem) : ImportResult
}

enum class ImportProblem {
  AlreadyAdded,
  NotEpub,
  Damaged,
  Locked,
  CannotCopy,
}

/** Copies EPUB files into the app, so moving or deleting the originals breaks nothing. */
class BookImporter(
  private val context: Context,
  private val dao: BookDao,
  private val booksDir: File,
  createOpener: () -> EpubOpener,
) {
  private val opener by lazy(createOpener)

  // One at a time, so the same file picked twice is recognised the second time.
  private val mutex = Mutex()

  suspend fun import(uri: Uri): ImportResult =
    mutex.withLock {
      withContext(Dispatchers.IO) {
        val fileName = displayName(uri)
        val folder = File(booksDir, UUID.randomUUID().toString())
        var added = false
        try {
          val result = importInto(folder, uri, fileName)
          added = result is ImportResult.Added
          result
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "Import failed", e)
          val copying = e is IOException || e is SecurityException
          ImportResult.Failed(
            fileName,
            if (copying) ImportProblem.CannotCopy else ImportProblem.Damaged,
          )
        } finally {
          if (!added) folder.deleteRecursively()
        }
      }
    }

  private suspend fun importInto(folder: File, uri: Uri, fileName: String): ImportResult {
    if (!folder.mkdirs()) throw IOException("Cannot create the book folder")
    val file = File(folder, EPUB_NAME)
    val hash = copy(uri, file)
    if (dao.contains(hash)) return ImportResult.Failed(fileName, ImportProblem.AlreadyAdded)

    val publication =
      when (val result = opener.open(file)) {
        is EpubOpener.Result.Opened -> result.publication
        EpubOpener.Result.NotEpub -> return ImportResult.Failed(fileName, ImportProblem.NotEpub)
        EpubOpener.Result.Damaged -> return ImportResult.Failed(fileName, ImportProblem.Damaged)
        EpubOpener.Result.Locked -> return ImportResult.Failed(fileName, ImportProblem.Locked)
      }
    try {
      val metadata = publication.metadata
      val book =
        Book(
          title =
            metadata.title?.trim().orEmpty().ifEmpty { fileName.substringBeforeLast('.') },
          author = metadata.authors.joinToString { it.name }.trim().ifEmpty { null },
          description = metadata.description?.let(::plainText)?.ifEmpty { null },
          folder = folder.name,
          hasCover = saveCover(publication, File(folder, COVER_NAME)),
          contentHash = hash,
          addedAt = System.currentTimeMillis(),
        )
      // Once the book is saved, being cancelled must not make import() delete its folder.
      val id = withContext(NonCancellable) { dao.insert(book, chaptersOf(publication)) }
      return ImportResult.Added(id)
    } finally {
      publication.close()
    }
  }

  /** Returns the SHA-256 of the copied file. */
  private fun copy(uri: Uri, target: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
    input.use { DigestOutputStream(target.outputStream(), digest).use { out -> it.copyTo(out) } }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  /** A book without a usable cover is still worth importing. */
  private suspend fun saveCover(publication: Publication, target: File): Boolean {
    val cover = publication.coverFitting(MAX_COVER) ?: return false
    return target.outputStream().use { cover.compress(Bitmap.CompressFormat.JPEG, 90, it) }
  }

  private fun chaptersOf(publication: Publication): List<Chapter> {
    val chapters = mutableListOf<Chapter>()
    fun add(links: List<Link>, depth: Int) {
      for (link in links) {
        val title = link.title?.trim().orEmpty()
        if (title.isNotEmpty()) {
          chapters += Chapter(0, chapters.size, title, link.href.toString(), depth)
        }
        add(link.children, if (title.isEmpty()) depth else depth + 1)
      }
    }
    add(publication.tableOfContents, depth = 0)
    return chapters
  }

  private fun plainText(html: String): String =
    HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()

  private fun displayName(uri: Uri): String {
    val name =
      try {
        context.contentResolver
          .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
          ?.use { if (it.moveToFirst()) it.getString(0) else null }
      } catch (e: Exception) {
        Log.w(TAG, "Cannot read the file name", e)
        null
      }
    return name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "book.epub"
  }

  companion object {
    const val EPUB_NAME = "book.epub"
    const val COVER_NAME = "cover.jpg"
    private const val TAG = "BookImporter"
    private val MAX_COVER = Size(800, 1200)
  }
}
