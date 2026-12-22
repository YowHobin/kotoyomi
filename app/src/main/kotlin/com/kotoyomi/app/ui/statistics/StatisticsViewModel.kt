package com.kotoyomi.app.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.library.Shelf
import com.kotoyomi.app.data.library.on
import com.kotoyomi.app.data.reading.ReadingStats
import com.kotoyomi.app.data.reading.stats
import com.kotoyomi.app.data.reading.today
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class Statistics(val reading: ReadingStats, val booksFinished: Int)

class StatisticsViewModel(graph: AppGraph) : ViewModel() {
  /** Null while loading. */
  val statistics: StateFlow<Statistics?> =
    combine(graph.reading.days, graph.library.books) { days, books ->
        Statistics(days.stats(today()), books.on(Shelf.Finished, emptyMap()).size)
      }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}
