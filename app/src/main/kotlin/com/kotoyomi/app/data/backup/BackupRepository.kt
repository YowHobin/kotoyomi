package com.kotoyomi.app.data.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.BookImporter.Companion.COVER_NAME
import com.kotoyomi.app.data.library.BookImporter.Companion.EPUB_NAME
import com.kotoyomi.app.data.settings.SettingsRepository
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface BackupState {
  data object Idle : BackupState

  data class Working(val restoring: Boolean) : BackupState

  data class Created(val books: Int) : BackupState

  /** [missing] counts the books that were damaged in the backup. */
  data class Restored(val added: Int, val missing: Int) : BackupState

  data class Failed(val problem: BackupProblem) : BackupState
}

enum class BackupProblem {
  CannotWrite,
  CannotRead,
  NotABackup,
  /** Made by a later version of the app. */
  TooNew,
}

/**
 * Saves books, places, ribbons, words and reading times to one zip file, and brings them back. The
 * work goes on when the reader leaves the screen.
 */
class BackupRepository(
  private val context: Context,
  private val dao: BackupDao,
  private val booksDir: File,
  private val settings: SettingsRepository,
  private val appScope: CoroutineScope,
) {
  private val json = Json { ignoreUnknownKeys = true }

  private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
  val state: StateFlow<BackupState> = _state

  fun resultShown() {
    if (_state.value !is BackupState.Working) _state.value = BackupState.Idle
  }

  fun create(target: Uri) =
    run(restoring = false) {
      try {
        val contents = dao.read().copy(sites = settings.sites.first())
        val output =
          context.contentResolver.openOutputStream(target, "wt") ?: throw IOException("No file")
        ZipOutputStream(output.buffered()).use { write(contents, it) }
        BackupState.Created(contents.books.size)
      } catch (e: Exception) {
        Log.w(TAG, "Backup failed", e)
        deleteUnfinished(target)
        BackupState.Failed(BackupProblem.CannotWrite)
      }
    }

  fun restore(source: Uri) =
    run(restoring = true) {
      try {
        val input = context.contentResolver.openInputStream(source) ?: throw IOException("No file")
        ZipInputStream(input.buffered()).use { read(it) }
      } catch (e: SerializationException) {
        Log.w(TAG, "Not a backup", e)
        BackupState.Failed(BackupProblem.NotABackup)
      } catch (e: Exception) {
        Log.w(TAG, "Restore failed", e)
        BackupState.Failed(BackupProblem.CannotRead)
      }
    }

  private fun run(restoring: Boolean, work: suspend () -> BackupState) {
    if (_state.value is BackupState.Working) return
    _state.value = BackupState.Working(restoring)
    appScope.launch(Dispatchers.IO) { _state.value = work() }
  }

  private fun write(contents: BackupContents, zip: ZipOutputStream) {
    // Books and covers are compressed already.
    zip.setLevel(Deflater.BEST_SPEED)
    zip.putNextEntry(ZipEntry(CONTENTS))
    zip.write(json.encodeToString(contents).encodeToByteArray())
    for (book in contents.books) {
      val folder = File(booksDir, book.folder)
      for (name in listOf(EPUB_NAME, COVER_NAME)) {
        val file = File(folder, name)
        if (!file.exists()) continue
        zip.putNextEntry(ZipEntry("books/${book.id}/$name"))
        file.inputStream().use { it.copyTo(zip) }
      }
    }
  }

  private suspend fun read(zip: ZipInputStream): BackupState {
    if (zip.nextEntry?.name != CONTENTS) return BackupState.Failed(BackupProblem.NotABackup)
    val contents = json.decodeFromString<BackupContents>(zip.readBytes().decodeToString())
    if (contents.version > BackupContents.VERSION) return BackupState.Failed(BackupProblem.TooNew)

    val hashesHere = dao.read().books.map(Book::contentHash).toSet()
    val wanted = contents.books.filter { it.contentHash !in hashesHere }.associateBy(Book::id)
    val folders = mutableMapOf<Long, File>()
    val complete = mutableSetOf<Long>()
    var added = emptySet<Long>()
    try {
      while (true) {
        val name = zip.nextEntry?.name ?: break
        val (_, id, file) = name.split('/').takeIf { it.size == 3 } ?: continue
        val book = wanted[id.toLongOrNull()] ?: continue
        // The names in the zip only choose between two known files, never where they are written.
        if (file != EPUB_NAME && file != COVER_NAME) continue
        val folder =
          folders.getOrPut(book.id) {
            File(booksDir, UUID.randomUUID().toString()).also {
              if (!it.mkdirs()) throw IOException("Cannot create the book folder")
            }
          }
        val hash = copy(zip, File(folder, file))
        if (file == EPUB_NAME && hash == book.contentHash) complete += book.id
      }
      val files =
        folders
          .filterKeys { it in complete }
          .mapValues { (_, folder) ->
            RestoredFiles(folder.name, hasCover = File(folder, COVER_NAME).exists())
          }
      val merged = dao.merge(contents, files)
      added = merged.added
      settings.addSites(contents.sites)
      return BackupState.Restored(merged.added.size, merged.missing)
    } finally {
      folders.filterKeys { it !in added }.values.forEach { it.deleteRecursively() }
    }
  }

  /** Returns the SHA-256 of the copied file. */
  private fun copy(input: InputStream, target: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    DigestOutputStream(target.outputStream(), digest).use { input.copyTo(it) }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  /** Half a backup looks like a good one in a file manager, so do not leave it there. */
  private fun deleteUnfinished(target: Uri) {
    try {
      DocumentsContract.deleteDocument(context.contentResolver, target)
    } catch (e: Exception) {
      Log.w(TAG, "Cannot delete the unfinished backup", e)
    }
  }

  private companion object {
    const val TAG = "BackupRepository"
    const val CONTENTS = "kotoyomi.json"
  }
}
