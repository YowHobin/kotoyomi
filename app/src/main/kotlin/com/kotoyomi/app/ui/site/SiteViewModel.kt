package com.kotoyomi.app.ui.site

import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.URLUtil
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kotoyomi.app.AppGraph
import com.kotoyomi.app.data.catalog.Site
import com.kotoyomi.app.data.catalog.hostOf
import com.kotoyomi.app.data.library.ImportProblem
import com.kotoyomi.app.data.library.ImportResult
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SiteUiState(
  /** How many books are on their way. */
  val downloading: Int = 0,
  val result: SiteDownload? = null,
)

sealed interface SiteDownload {
  data class Added(val bookId: Long) : SiteDownload

  /** The site offered some other kind of file. */
  data object NotEpub : SiteDownload

  data class CannotAdd(val reason: ImportProblem) : SiteDownload

  data object Failed : SiteDownload
}

class SiteViewModel(private val site: Site, private val graph: AppGraph) : ViewModel() {
  private val _uiState = MutableStateFlow(SiteUiState())
  val uiState: StateFlow<SiteUiState> = _uiState

  /** The open page and those before it, kept while the web view is gone, such as after a rotation. */
  var pages: Bundle? = null

  /** Called when the site hands over a file. [page] is where the reader tapped. */
  fun download(
    url: String,
    page: String?,
    userAgent: String,
    contentDisposition: String?,
    type: String?,
  ) {
    val name = URLUtil.guessFileName(url, contentDisposition, type)
    if (!mayBeEpub(name, type)) {
      _uiState.update { it.copy(result = SiteDownload.NotEpub) }
      return
    }
    _uiState.update { it.copy(downloading = it.downloading + 1) }
    viewModelScope.launch {
      val result =
        try {
          val added = graph.catalog.add(url, name) { headers(it, page, userAgent) }
          when (added) {
            is ImportResult.Added -> SiteDownload.Added(added.bookId)
            is ImportResult.Failed ->
              if (added.reason == ImportProblem.NotEpub) SiteDownload.NotEpub
              else SiteDownload.CannotAdd(added.reason)
          }
        } catch (_: IOException) {
          SiteDownload.Failed
        }
      _uiState.update { it.copy(downloading = it.downloading - 1, result = result) }
    }
  }

  /** What the web view would send, so that sites with an account recognise the reader. */
  private fun headers(url: String, page: String?, userAgent: String): Map<String, String> =
    buildMap {
      put("User-Agent", userAgent)
      CookieManager.getInstance().getCookie(url)?.let { put("Cookie", it) }
      if (page != null && hostOf(page) == hostOf(url)) put("Referer", page)
    }

  fun resultShown() = _uiState.update { it.copy(result = null) }

  fun remove(onRemoved: () -> Unit) {
    viewModelScope.launch {
      graph.settings.removeSite(site)
      onRemoved()
    }
  }
}

/** Some sites call every file plain data, so only what is surely something else is turned away. */
fun mayBeEpub(name: String, type: String?): Boolean =
  name.endsWith(".epub", ignoreCase = true) ||
    type == "application/epub+zip" ||
    (type.isNullOrEmpty() || type == "application/octet-stream") &&
      name.substringAfterLast('.', "bin") == "bin"
