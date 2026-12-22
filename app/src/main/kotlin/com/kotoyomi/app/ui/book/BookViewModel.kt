package com.kotoyomi.app.ui.book

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.Category
import com.kotoyomi.app.data.library.Chapter
import com.kotoyomi.app.data.reading.Ribbon
import java.io.File
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface BookUiState {
  data object Loading : BookUiState

  data object Removed : BookUiState

  data class Ready(
    val book: Book,
    val chapters: List<Chapter>,
    val ribbons: List<Ribbon>,
    val categories: List<Category>,
    /** Ids of the categories this book is in. */
    val chosen: Set<Long>,
  ) : BookUiState
}

class BookViewModel(private val bookId: Long, private val graph: AppGraph) : ViewModel() {
  val uiState: StateFlow<BookUiState> =
    combine(
        graph.library.book(bookId),
        graph.library.chapters(bookId),
        graph.reading.ribbons(bookId),
        graph.library.categories,
        graph.library.categoriesOfBooks,
      ) { book, chapters, ribbons, categories, ofBooks ->
        if (book == null) BookUiState.Removed
        else
          BookUiState.Ready(book, chapters, ribbons, categories, ofBooks[bookId].orEmpty())
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BookUiState.Loading)

  fun coverOf(book: Book): File? = graph.library.coverOf(book)

  fun remove(book: Book) {
    viewModelScope.launch { graph.library.remove(book) }
  }

  fun setCategory(category: Category, chosen: Boolean) {
    viewModelScope.launch { graph.library.setCategory(bookId, category, chosen) }
  }

  /** Makes a category with this book in it. */
  fun addCategory(name: String) {
    viewModelScope.launch {
      graph.library.addCategory(name)?.let { graph.library.setCategory(bookId, it, true) }
    }
  }

  fun remove(ribbon: Ribbon) {
    viewModelScope.launch { graph.reading.remove(listOf(ribbon)) }
  }
}
