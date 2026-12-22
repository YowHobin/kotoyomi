package com.kotoyomi.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.reading.ReadingDay
import java.io.File
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HistoryEntry(val book: Book, val cover: File?, val reading: ReadingDay)

class HistoryViewModel(graph: AppGraph) : ViewModel() {
  /** What was read on each day, newest first. Null while loading. */
  val days: StateFlow<Map<Long, List<HistoryEntry>>?> =
    combine(graph.reading.days, graph.library.books) { days, books ->
        val byId = books.associateBy(Book::id)
        days
          .mapNotNull { reading ->
            byId[reading.bookId]?.let { HistoryEntry(it, graph.library.coverOf(it), reading) }
          }
          .groupBy { it.reading.day }
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}
