package com.kotoyomi.app.ui.library

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.ImportProblem
import com.kotoyomi.app.data.library.ImportResult
import com.kotoyomi.app.data.library.LibrarySort
import com.kotoyomi.app.data.library.Shelf
import com.kotoyomi.app.ui.components.BookCover
import com.kotoyomi.app.ui.components.EmptyScreen
import com.kotoyomi.app.ui.components.percent
import java.io.File

/** Some file managers do not recognise EPUBs and label them as plain data. */
private val EPUB_TYPES = arrayOf("application/epub+zip", "application/octet-stream")

@Composable
fun LibraryScreen(
  viewModel: LibraryViewModel,
  onOpenBook: (Long) -> Unit,
  onResume: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val report by viewModel.report.collectAsStateWithLifecycle()
  var query by rememberSaveable { mutableStateOf<String?>(null) }
  val snackbar = remember { SnackbarHostState() }
  val resources = LocalResources.current
  val picker =
    rememberLauncherForActivityResult(
      ActivityResultContracts.OpenMultipleDocuments(),
      viewModel::import,
    )
  // A new order or search starts from the top. Coming back from a book does not.
  val gridState =
    rememberSaveable(state.sort, state.query, state.shelf, saver = LazyGridState.Saver) { LazyGridState() }
  val addBooks = { picker.launch(EPUB_TYPES) }

  LaunchedEffect(query) { viewModel.search(query.orEmpty()) }
  LaunchedEffect(report) {
    val shown = report ?: return@LaunchedEffect
    if (shown.added > 0 && state.sort == LibrarySort.RecentlyAdded) gridState.scrollToItem(0)
    if (shown.failed.isEmpty()) {
      snackbar.showSnackbar(
        resources.getQuantityString(R.plurals.books_added, shown.added, shown.added)
      )
      viewModel.reportShown()
    }
  }
  // Start-up is over once the books are on screen, which is what Android then measures.
  ReportDrawnWhen { state.books != null }
  BackHandler(enabled = query != null) { query = null }

  Scaffold(
    modifier = modifier,
    topBar = {
      LibraryBar(
        query = query,
        onQueryChange = { query = it },
        sort = state.sort,
        onSort = viewModel::sortBy,
        hasBooks = !state.libraryIsEmpty && state.books != null,
        onAdd = addBooks,
      )
    },
    snackbarHost = { SnackbarHost(snackbar) },
    floatingActionButton = {
      state.lastOpened?.takeIf { query == null }?.let { book ->
        ExtendedFloatingActionButton(
          onClick = { onResume(book.id) },
          // The text of this kind of button is not read out, only its icon.
          icon = { Icon(painterResource(R.drawable.ic_play), stringResource(R.string.resume)) },
          text = { Text(stringResource(R.string.resume)) },
        )
      }
    },
  ) { padding ->
    Column(Modifier.padding(padding).fillMaxSize()) {
      if (state.importing > 0) ImportProgress(state.importing)
      val books = state.books
      if (query == null && !state.libraryIsEmpty && books != null) {
        ShelfChips(state.shelves, state.shelf, viewModel::show)
      }
      when {
        books == null -> Unit
        state.libraryIsEmpty ->
          EmptyScreen(
            icon = R.drawable.ic_library,
            title = stringResource(R.string.library_empty_title),
            message = stringResource(R.string.library_empty_message),
          ) {
            Button(onClick = addBooks, enabled = state.importing == 0) {
              Text(stringResource(R.string.add_books))
            }
          }
        books.isEmpty() && query.isNullOrBlank() ->
          EmptyScreen(
            icon = R.drawable.ic_library,
            title = stringResource(R.string.shelf_empty_title),
            message =
              stringResource(
                if (state.shelf is Shelf.InCategory) R.string.shelf_empty_message
                else R.string.shelf_empty_message_automatic
              ),
          )
        books.isEmpty() ->
          EmptyScreen(
            icon = R.drawable.ic_search,
            title = stringResource(R.string.search_empty_title),
            message = stringResource(R.string.search_empty_message, query.orEmpty().trim()),
          )
        else -> BookGrid(books, gridState, viewModel::coverOf, onOpenBook)
      }
    }
  }

  report?.takeIf { it.failed.isNotEmpty() }?.let { ImportReportDialog(it, viewModel::reportShown) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryBar(
  query: String?,
  onQueryChange: (String?) -> Unit,
  sort: LibrarySort,
  onSort: (LibrarySort) -> Unit,
  hasBooks: Boolean,
  onAdd: () -> Unit,
) {
  TopAppBar(
    title = {
      if (query == null) Text(stringResource(R.string.tab_library))
      else SearchField(query, onQueryChange)
    },
    actions = {
      if (query != null) {
        IconButton(onClick = { onQueryChange(null) }) {
          Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close_search))
        }
      } else {
        if (hasBooks) {
          IconButton(onClick = { onQueryChange("") }) {
            Icon(painterResource(R.drawable.ic_search), stringResource(R.string.search))
          }
          SortMenu(sort, onSort)
        }
        IconButton(onClick = onAdd) {
          Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_books))
        }
      }
    },
  )
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit) {
  val focus = remember { FocusRequester() }
  LaunchedEffect(Unit) { focus.requestFocus() }
  TextField(
    value = query,
    onValueChange = onQueryChange,
    modifier = Modifier.fillMaxWidth().focusRequester(focus),
    placeholder = { Text(stringResource(R.string.search_hint)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    colors =
      TextFieldDefaults.colors(
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
      ),
  )
}

@Composable
private fun SortMenu(sort: LibrarySort, onSort: (LibrarySort) -> Unit) {
  var open by remember { mutableStateOf(false) }
  Box {
    IconButton(onClick = { open = true }) {
      Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.sort))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      LibrarySort.entries.forEach { option ->
        DropdownMenuItem(
          text = {
            Text(
              stringResource(
                when (option) {
                  LibrarySort.RecentlyAdded -> R.string.sort_recent
                  LibrarySort.LastRead -> R.string.sort_last_read
                  LibrarySort.Title -> R.string.sort_title
                  LibrarySort.Author -> R.string.sort_author
                }
              )
            )
          },
          leadingIcon = { RadioButton(selected = option == sort, onClick = null) },
          onClick = {
            open = false
            onSort(option)
          },
        )
      }
    }
  }
}

@Composable
private fun ShelfChips(shelves: List<Shelf>, chosen: Shelf, onChoose: (Shelf) -> Unit) {
  LazyRow(
    contentPadding = PaddingValues(horizontal = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(shelves) { shelf ->
      FilterChip(
        selected = shelf == chosen,
        onClick = { onChoose(shelf) },
        label = {
          Text(
            when (shelf) {
              Shelf.All -> stringResource(R.string.shelf_all)
              Shelf.Reading -> stringResource(R.string.shelf_reading)
              Shelf.Finished -> stringResource(R.string.shelf_finished)
              is Shelf.InCategory -> shelf.category.name
            }
          )
        },
      )
    }
  }
}

@Composable
private fun ImportProgress(remaining: Int) {
  Column(Modifier.fillMaxWidth()) {
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Text(
      pluralStringResource(R.plurals.importing, remaining, remaining),
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun BookGrid(
  books: List<Book>,
  state: LazyGridState,
  coverOf: (Book) -> File?,
  onOpenBook: (Long) -> Unit,
) {
  LazyVerticalGrid(
    state = state,
    columns = GridCells.Adaptive(minSize = 140.dp),
    // Leaves room to scroll the last row clear of the Resume button.
    contentPadding = PaddingValues(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 88.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    items(books, key = { it.id }) { book ->
      BookTile(
        book = book,
        cover = coverOf(book),
        onClick = { onOpenBook(book.id) },
        modifier = Modifier.animateItem(),
      )
    }
  }
}

@Composable
private fun BookTile(book: Book, cover: File?, onClick: () -> Unit, modifier: Modifier = Modifier) {
  Box(modifier.clip(MaterialTheme.shapes.small).clickable(onClick = onClick)) {
    BookCover(title = book.title, cover = cover, modifier = Modifier.fillMaxWidth())
    // Without a cover, the title is already in the middle of the tile.
    if (cover != null) {
      Text(
        book.title,
        modifier =
          Modifier.align(Alignment.BottomStart)
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xD9000000))))
            .padding(start = 10.dp, top = 36.dp, end = 10.dp, bottom = 10.dp),
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    book.progress?.let { progress ->
      Text(
        percent(progress),
        modifier =
          Modifier.padding(8.dp)
            .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onPrimary,
      )
    }
  }
}

@Composable
private fun ImportReportDialog(report: ImportReport, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    title = {
      Text(
        if (report.added == 0) stringResource(R.string.import_none)
        else pluralStringResource(R.plurals.books_added, report.added, report.added)
      )
    },
    text = {
      Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        report.failed.forEach { FailedFile(it) }
      }
    },
  )
}

@Composable
private fun FailedFile(failed: ImportResult.Failed) {
  Column {
    Text(failed.fileName, fontWeight = FontWeight.Medium)
    Text(
      stringResource(
        when (failed.reason) {
          ImportProblem.AlreadyAdded -> R.string.problem_already_added
          ImportProblem.NotEpub -> R.string.problem_not_epub
          ImportProblem.Damaged -> R.string.problem_damaged
          ImportProblem.Locked -> R.string.problem_locked
          ImportProblem.CannotCopy -> R.string.problem_cannot_copy
        }
      )
    )
  }
}
