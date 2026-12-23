package com.kotoyomi.app.ui.browse

import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.kotoyomi.app.R
import com.kotoyomi.app.data.catalog.CatalogBook
import com.kotoyomi.app.data.catalog.FeedLink
import com.kotoyomi.app.ui.components.BackButton
import com.kotoyomi.app.ui.components.BookCover
import com.kotoyomi.app.ui.components.EmptyScreen
import com.kotoyomi.app.ui.components.TitledScaffold

/**
 * A page of the catalog. The first one has no [onBack], but a search field and the
 * reader's own [sites]. [onOpen] goes to another
 * page, and [onOpenBook] to a book that was added to the library.
 */
@Composable
fun BrowseScreen(
  title: String,
  viewModel: BrowseViewModel,
  onOpen: (title: String, url: String) -> Unit,
  onOpenBook: (Long) -> Unit,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
  onSearch: ((String) -> Unit)? = null,
  sites: @Composable () -> Unit = {},
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  TitledScaffold(
    title = title,
    modifier = modifier,
    navigationIcon = { onBack?.let { BackButton(it) } },
  ) { padding ->
    Column(Modifier.padding(padding).fillMaxSize()) {
      sites()
      onSearch?.let { SearchField(it) }
      val book = state.book
      when {
        book != null ->
          BookDetails(
            book = book,
            cover = state.cover,
            download = state.download,
            onAdd = { viewModel.addToLibrary(book) },
            onOpenBook = onOpenBook,
          )
        state.links.isNotEmpty() -> Links(state, viewModel::loadMore, viewModel::retry, onOpen)
        state.loading ->
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        state.failed ->
          EmptyScreen(
            icon = R.drawable.ic_browse,
            title = stringResource(R.string.browse_failed_title),
            message = stringResource(R.string.no_connection),
          ) {
            Button(viewModel::retry) { Text(stringResource(R.string.try_again)) }
          }
        else ->
          EmptyScreen(
            icon = R.drawable.ic_search,
            title = stringResource(R.string.shelf_empty_title),
            message = stringResource(R.string.browse_empty_message),
          )
      }
    }
  }
}

@Composable
private fun SearchField(onSearch: (String) -> Unit) {
  var query by rememberSaveable { mutableStateOf("") }
  val focus = LocalFocusManager.current
  OutlinedTextField(
    value = query,
    onValueChange = { query = it },
    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    placeholder = { Text(stringResource(R.string.browse_search_hint)) },
    leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions =
      KeyboardActions(
        onSearch = {
          if (query.isNotBlank()) {
            focus.clearFocus()
            onSearch(query.trim())
          }
        }
      ),
  )
}

@Composable
private fun Links(
  state: BrowseUiState,
  onMore: () -> Unit,
  onRetry: () -> Unit,
  onOpen: (title: String, url: String) -> Unit,
) {
  LazyColumn(Modifier.fillMaxSize()) {
    items(state.links, key = FeedLink::url) { link ->
      ListItem(
        supportingContent = link.subtitle?.let { { Text(it, maxLines = 1) } },
        leadingContent =
          link.image?.let {
            { AsyncImage(it, contentDescription = null, modifier = Modifier.size(40.dp)) }
          },
        modifier = Modifier.clickable { onOpen(link.title, link.url) },
      ) {
        Text(link.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
    }
    if (state.nextUrl != null) {
      item {
        LaunchedEffect(state.links.size) { onMore() }
        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
          if (state.failed) Button(onRetry) { Text(stringResource(R.string.try_again)) }
          else CircularProgressIndicator()
        }
      }
    }
  }
}

@Composable
private fun BookDetails(
  book: CatalogBook,
  cover: ByteArray?,
  download: DownloadState,
  onAdd: () -> Unit,
  onOpenBook: (Long) -> Unit,
) {
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (cover == null) {
        BookCover(book.title, cover = null, modifier = Modifier.width(120.dp))
      } else {
        AsyncImage(
          cover,
          contentDescription = null,
          modifier = Modifier.width(120.dp),
          contentScale = ContentScale.FillWidth,
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(book.title, style = MaterialTheme.typography.titleLarge)
        Text(
          book.author ?: stringResource(R.string.unknown_author),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    AddButton(book, download, onAdd, onOpenBook)
    when (download) {
      DownloadState.AlreadyAdded -> Text(stringResource(R.string.problem_already_added))
      DownloadState.Failed ->
        Text(
          stringResource(R.string.download_failed),
          color = MaterialTheme.colorScheme.error,
        )
      else -> Unit
    }
    book.summary?.let { Text(it) }
    Text(
      listOfNotNull(book.rights, stringResource(R.string.browse_source)).joinToString("\n"),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun AddButton(
  book: CatalogBook,
  download: DownloadState,
  onAdd: () -> Unit,
  onOpenBook: (Long) -> Unit,
) {
  val context = LocalContext.current
  Button(
    onClick = { if (download is DownloadState.Added) onOpenBook(download.bookId) else onAdd() },
    modifier = Modifier.fillMaxWidth(),
    enabled = download != DownloadState.Running && download != DownloadState.AlreadyAdded,
  ) {
    val size = book.epub.size
    Text(
      when {
        download is DownloadState.Added -> stringResource(R.string.open_in_library)
        download == DownloadState.Running -> stringResource(R.string.downloading)
        size == null -> stringResource(R.string.add_to_library)
        else ->
          stringResource(
            R.string.add_to_library_size,
            Formatter.formatShortFileSize(context, size),
          )
      }
    )
  }
}
