package com.kotoyomi.app.ui.browse

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.catalog.CatalogBook
import com.kotoyomi.app.data.catalog.FeedLink
import com.kotoyomi.app.data.library.ImportProblem
import com.kotoyomi.app.data.library.ImportResult
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BrowseUiState(
  val links: List<FeedLink> = emptyList(),
  /** Set on the page of a single book. */
  val book: CatalogBook? = null,
  val cover: ByteArray? = null,
  val nextUrl: String? = null,
  val loading: Boolean = true,
  val failed: Boolean = false,
  val download: DownloadState = DownloadState.None,
)

sealed interface DownloadState {
  data object None : DownloadState

  data object Running : DownloadState

  data class Added(val bookId: Long) : DownloadState

  data object AlreadyAdded : DownloadState

  data object Failed : DownloadState
}

/** One page of the catalog, which grows while scrolling down. */
class BrowseViewModel(private val url: String, private val graph: AppGraph) : ViewModel() {
  private val _uiState = MutableStateFlow(BrowseUiState())
  val uiState: StateFlow<BrowseUiState> = _uiState

  init {
    load(url)
  }

  fun loadMore() {
    val state = _uiState.value
    if (!state.loading && !state.failed) state.nextUrl?.let(::load)
  }

  fun retry() = load(_uiState.value.nextUrl ?: url)

  private fun load(url: String) {
    _uiState.update { it.copy(loading = true, failed = false) }
    viewModelScope.launch {
      try {
        val feed = graph.catalog.open(url)
        _uiState.update { state ->
          state.copy(
            // A list that changes while paging can repeat books.
            links = (state.links + feed.links).distinctBy(FeedLink::url),
            book = feed.book,
            nextUrl = feed.nextUrl.takeIf { it != url },
            loading = false,
          )
        }
        feed.book?.coverUrl?.let { loadCover(it) }
      } catch (_: IOException) {
        _uiState.update { it.copy(loading = false, failed = true) }
      }
    }
  }

  private suspend fun loadCover(url: String) {
    try {
      val cover = graph.catalog.cover(url)
      _uiState.update { it.copy(cover = cover) }
    } catch (_: IOException) {
      // The plain cover with the title stays.
    }
  }

  fun addToLibrary(book: CatalogBook) {
    if (_uiState.value.download == DownloadState.Running) return
    _uiState.update { it.copy(download = DownloadState.Running) }
    viewModelScope.launch {
      val result =
        try {
          when (val result = graph.catalog.add(book)) {
            is ImportResult.Added -> DownloadState.Added(result.bookId)
            is ImportResult.Failed ->
              if (result.reason == ImportProblem.AlreadyAdded) DownloadState.AlreadyAdded
              else DownloadState.Failed
          }
        } catch (_: IOException) {
          DownloadState.Failed
        }
      _uiState.update { it.copy(download = result) }
    }
  }
}
