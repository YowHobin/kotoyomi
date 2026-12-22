package com.kotoyomi.app.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.library.Category
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CategoriesViewModel(private val graph: AppGraph) : ViewModel() {
  /** Null while loading. */
  val categories: StateFlow<List<Category>?> =
    graph.library.categories.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  fun add(name: String) {
    viewModelScope.launch { graph.library.addCategory(name) }
  }

  fun rename(category: Category, name: String) {
    viewModelScope.launch { graph.library.renameCategory(category, name) }
  }

  fun delete(category: Category) {
    viewModelScope.launch { graph.library.deleteCategory(category) }
  }
}
