package com.kotoyomi.app.ui.site

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Bundle
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.data.catalog.Site
import com.kotoyomi.app.data.catalog.hostOf
import com.kotoyomi.app.ui.components.BackButton
import com.kotoyomi.app.ui.components.EmptyScreen
import com.kotoyomi.app.ui.components.message

/** A website inside the app. EPUBs downloaded from it go to the library. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteScreen(
  site: Site,
  viewModel: SiteViewModel,
  onBack: () -> Unit,
  onOpenBook: (Long) -> Unit,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val page = remember { PageState(site.url) }
  var removing by remember { mutableStateOf(false) }
  val snackbar = remember { SnackbarHostState() }
  val resources = LocalResources.current

  BackHandler(enabled = page.canGoBack) { page.goBack() }
  LaunchedEffect(state.result) {
    val result = state.result ?: return@LaunchedEffect
    val message =
      when (result) {
        is SiteDownload.Added -> R.string.site_book_added
        SiteDownload.NotEpub -> R.string.site_not_epub
        is SiteDownload.CannotAdd -> result.reason.message
        SiteDownload.Failed -> R.string.download_failed
      }
    val tapped =
      snackbar.showSnackbar(
        resources.getString(message),
        actionLabel =
          if (result is SiteDownload.Added) resources.getString(R.string.open) else null,
        duration = SnackbarDuration.Long,
      )
    viewModel.resultShown()
    if (tapped == SnackbarResult.ActionPerformed && result is SiteDownload.Added) {
      onOpenBook(result.bookId)
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(site.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Links can lead to other sites, so always say which one this is.
            Text(
              hostOf(page.url),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.StartEllipsis,
            )
          }
        },
        navigationIcon = { BackButton(onBack) },
        actions = {
          IconButton(onClick = page::reload) {
            Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.reload))
          }
          IconButton(onClick = { removing = true }) {
            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.remove_site))
          }
        },
      )
    },
    snackbarHost = { SnackbarHost(snackbar) },
  ) { padding ->
    Column(Modifier.padding(padding).fillMaxSize()) {
      if (state.downloading > 0) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        Text(
          stringResource(R.string.downloading),
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
          style = MaterialTheme.typography.bodyMedium,
        )
      } else if (page.progress < 100 && !page.failed) {
        LinearProgressIndicator(
          progress = { page.progress / 100f },
          modifier = Modifier.fillMaxWidth(),
        )
      }
      Box(Modifier.fillMaxSize()) {
        // After a crash of the page, only a new web view works.
        key(page.generation) { WebPage(page, viewModel) }
        if (page.failed) {
          EmptyScreen(
            icon = R.drawable.ic_browse,
            title = stringResource(R.string.browse_failed_title),
            message = stringResource(R.string.site_failed_message),
          ) {
            Button(page::reload) { Text(stringResource(R.string.try_again)) }
          }
        }
      }
    }
  }

  if (removing) {
    AlertDialog(
      onDismissRequest = { removing = false },
      title = { Text(stringResource(R.string.remove_site_title, site.name)) },
      text = { Text(stringResource(R.string.remove_site_message)) },
      confirmButton = {
        TextButton({
          removing = false
          viewModel.remove(onRemoved = onBack)
        }) {
          Text(stringResource(R.string.remove))
        }
      },
      dismissButton = {
        TextButton({ removing = false }) { Text(stringResource(R.string.cancel)) }
      },
    )
  }
}

/** What the screen needs to know about the web view. */
private class PageState(start: String) {
  var webView: WebView? = null
  var url by mutableStateOf(start)
  var progress by mutableIntStateOf(0)
  var failed by mutableStateOf(false)
  var canGoBack by mutableStateOf(false)
  var generation by mutableIntStateOf(0)

  fun goBack() {
    failed = false
    webView?.goBack()
  }

  fun reload() {
    failed = false
    webView?.reload()
  }
}

@SuppressLint("SetJavaScriptEnabled") // Most sites do not work without it.
@Composable
private fun WebPage(page: PageState, viewModel: SiteViewModel) {
  AndroidView(
    factory = { context ->
      WebView(context).apply {
        page.webView = this
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.allowContentAccess = false
        settings.allowFileAccess = false
        webChromeClient =
          object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
              page.progress = newProgress
            }
          }
        webViewClient = PageClient(page)
        setDownloadListener { url, userAgent, contentDisposition, type, _ ->
          viewModel.download(url, this.url, userAgent, contentDisposition, type)
        }
        if (viewModel.pages?.let(::restoreState) == null) loadUrl(page.url)
      }
    },
    onRelease = { view ->
      viewModel.pages = Bundle().also(view::saveState)
      page.webView = null
      view.destroy()
    },
    modifier = Modifier.fillMaxSize(),
  )
}

private class PageClient(private val page: PageState) : WebViewClient() {
  override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
    when (request.url.scheme) {
      "https" -> false
      // Android blocks unencrypted pages. Most links to one also work encrypted.
      "http" -> {
        if (request.isForMainFrame) {
          view.loadUrl(request.url.buildUpon().scheme("https").build().toString())
        }
        true
      }
      // Other apps are not opened from here.
      else -> true
    }

  override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
    page.url = url
    page.failed = false
  }

  override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
    page.url = url
    page.canGoBack = view.canGoBack()
  }

  override fun onReceivedError(
    view: WebView,
    request: WebResourceRequest,
    error: WebResourceError,
  ) {
    if (request.isForMainFrame) page.failed = true
  }

  /** Without this, a page that runs out of memory would close the whole app. */
  override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
    page.generation++
    return true
  }
}
