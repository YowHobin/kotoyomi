package com.kotoyomi.app.ui.words

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.words.SavedWord
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WordsViewModel(private val graph: AppGraph) : ViewModel() {
  /** Null while loading. */
  val words: StateFlow<List<SavedWord>?> =
    graph.words.observeWords().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  fun remove(word: SavedWord) {
    viewModelScope.launch { graph.words.delete(word.id) }
  }

  fun putBack(word: SavedWord) {
    viewModelScope.launch { graph.words.insert(word) }
  }
}
