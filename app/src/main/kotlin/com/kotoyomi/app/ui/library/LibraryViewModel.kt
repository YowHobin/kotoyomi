package com.kotoyomi.app.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.ImportResult
import com.kotoyomi.app.data.library.LibrarySort
import com.kotoyomi.app.data.library.Shelf
import com.kotoyomi.app.data.library.arranged
import com.kotoyomi.app.data.library.on
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LibraryUiState(
  /** Null while the library is loading. */
  val books: List<Book>? = null,
  val libraryIsEmpty: Boolean = false,
  /** The book that Resume opens. */
  val lastOpened: Book? = null,
  val shelves: List<Shelf> = emptyList(),
  val shelf: Shelf = Shelf.All,
  val query: String = "",
  val sort: LibrarySort = LibrarySort.RecentlyAdded,
  /** Books still waiting to be imported. */
  val importing: Int = 0,
)

/** What to tell the reader after an import. */
data class ImportReport(val added: Int, val failed: List<ImportResult.Failed>)

class LibraryViewModel(graph: AppGraph) : ViewModel() {
  private val library = graph.library
  private val settings = graph.settings
  private val query = MutableStateFlow("")
  private val shelf = MutableStateFlow<Shelf>(Shelf.All)
  private val importing = MutableStateFlow(0)

  private class Shelves(
    val all: List<Shelf>,
    val chosen: Shelf,
    val categoriesOfBooks: Map<Long, Set<Long>>,
  )

  private val shelves =
    combine(library.categories, library.categoriesOfBooks, shelf) { categories, ofBooks, chosen ->
      val all = listOf(Shelf.All, Shelf.Reading, Shelf.Finished) + categories.map(Shelf::InCategory)
      // The chosen category may have been renamed or deleted.
      val current =
        all.find { it == chosen || (it as? Shelf.InCategory)?.category?.id == chosen.categoryId }
      Shelves(all, current ?: Shelf.All, ofBooks)
    }

  private val Shelf.categoryId
    get() = (this as? Shelf.InCategory)?.category?.id ?: -1
  private val _report = MutableStateFlow<ImportReport?>(null)
  val report: StateFlow<ImportReport?> = _report

  val uiState: StateFlow<LibraryUiState> =
    combine(library.books, shelves, query, settings.librarySort, importing) {
        books,
        shelves,
        query,
        sort,
        importing ->
        // Searching looks through the whole library.
        val shelf = if (query.isBlank()) shelves.chosen else Shelf.All
        LibraryUiState(
          books = books.on(shelf, shelves.categoriesOfBooks).arranged(query, sort),
          shelves = shelves.all,
          shelf = shelves.chosen,
          libraryIsEmpty = books.isEmpty(),
          lastOpened = books.filter { it.openedAt != null }.maxByOrNull { it.openedAt ?: 0 },
          query = query,
          sort = sort,
          importing = importing,
        )
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LibraryUiState())

  fun coverOf(book: Book): File? = library.coverOf(book)

  fun show(shelf: Shelf) {
    this.shelf.value = shelf
  }

  fun search(text: String) {
    query.value = text
  }

  fun sortBy(sort: LibrarySort) {
    viewModelScope.launch { settings.setLibrarySort(sort) }
  }

  fun import(uris: List<Uri>) {
    if (uris.isEmpty()) return
    importing.update { it + uris.size }
    viewModelScope.launch {
      val results = uris.map { uri -> library.import(uri).also { importing.update { it - 1 } } }
      _report.value =
        ImportReport(
          added = results.count { it is ImportResult.Added },
          failed = results.filterIsInstance<ImportResult.Failed>(),
        )
    }
  }

  fun reportShown() {
    _report.value = null
  }
}
