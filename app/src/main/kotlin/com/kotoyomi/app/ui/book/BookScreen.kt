package com.kotoyomi.app.ui.book

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.data.library.Book
import com.kotoyomi.app.data.library.Chapter
import com.kotoyomi.app.ui.components.BackButton
import com.kotoyomi.app.ui.components.BookCover
import com.kotoyomi.app.ui.components.RibbonRow
import com.kotoyomi.app.ui.components.TitledScaffold
import com.kotoyomi.app.ui.components.percent
import com.kotoyomi.app.ui.reader.StartAt
import java.io.File

@Composable
fun BookScreen(
  viewModel: BookViewModel,
  onBack: () -> Unit,
  onRead: (StartAt) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val ready = state as? BookUiState.Ready
  var confirmRemove by rememberSaveable { mutableStateOf(false) }
  var editCategories by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(state) { if (state == BookUiState.Removed) onBack() }

  TitledScaffold(
    title = "",
    modifier = modifier,
    navigationIcon = { BackButton(onBack) },
    actions = {
      if (ready != null) {
        IconButton(onClick = { editCategories = true }) {
          Icon(painterResource(R.drawable.ic_category), stringResource(R.string.categories))
        }
        IconButton(onClick = { confirmRemove = true }) {
          Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.remove_book))
        }
      }
    },
  ) { padding ->
    if (ready != null) {
      LazyColumn(Modifier.padding(padding).fillMaxSize()) {
        item { BookHeader(ready.book, viewModel.coverOf(ready.book)) }
        item {
          Button(
            onClick = { onRead(StartAt.LastPlace) },
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 16.dp),
          ) {
            val progress = ready.book.progress
            Text(
              if (progress == null) stringResource(R.string.read)
              else stringResource(R.string.resume_at, percent(progress))
            )
          }
        }
        ready.book.description?.let { item { Description(it) } }
        if (ready.ribbons.isNotEmpty()) {
          item { Heading(stringResource(R.string.ribbons)) }
          items(ready.ribbons, key = { "ribbon ${it.id}" }) { ribbon ->
            RibbonRow(
              ribbon = ribbon,
              onClick = { onRead(StartAt.Place(ribbon.place)) },
              onRemove = { viewModel.remove(ribbon) },
              modifier = Modifier.animateItem(),
            )
          }
        }
        item {
          Heading(
            stringResource(
              if (ready.chapters.isEmpty()) R.string.no_contents else R.string.contents
            )
          )
        }
        items(ready.chapters, key = { it.position }) { chapter ->
          ChapterRow(
            chapter = chapter,
            isCurrent = chapter.position == ready.book.chapter,
            onClick = { onRead(StartAt.Chapter(chapter.href)) },
          )
        }
      }
      if (editCategories) {
        BookCategoriesDialog(
          categories = ready.categories,
          chosen = ready.chosen,
          onChoose = viewModel::setCategory,
          onAdd = viewModel::addCategory,
          onDismiss = { editCategories = false },
        )
      }
      if (confirmRemove) {
        RemoveDialog(
          title = ready.book.title,
          onConfirm = {
            confirmRemove = false
            viewModel.remove(ready.book)
          },
          onDismiss = { confirmRemove = false },
        )
      }
    }
  }
}

@Composable
private fun BookHeader(book: Book, cover: File?) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    BookCover(title = book.title, cover = cover, modifier = Modifier.width(120.dp))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(book.title, style = MaterialTheme.typography.titleLarge)
      Text(
        book.author ?: stringResource(R.string.unknown_author),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** Shows a few lines, and the rest after a tap. */
@Composable
private fun Description(text: String) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  Text(
    text,
    modifier =
      Modifier.fillMaxWidth()
        .clickable(
          onClickLabel = stringResource(if (expanded) R.string.show_less else R.string.show_more)
        ) {
          expanded = !expanded
        }
        .padding(horizontal = 16.dp, vertical = 16.dp)
        .animateContentSize(),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = if (expanded) Int.MAX_VALUE else 4,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
private fun Heading(text: String) {
  Text(
    text,
    modifier = Modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 8.dp),
    style = MaterialTheme.typography.titleMedium,
  )
}

@Composable
private fun ChapterRow(chapter: Chapter, isCurrent: Boolean, onClick: () -> Unit) {
  Text(
    chapter.title,
    modifier =
      Modifier.fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(
          start = 16.dp + 16.dp * chapter.depth.coerceAtMost(3),
          top = 12.dp,
          end = 16.dp,
          bottom = 12.dp,
        ),
    style = MaterialTheme.typography.bodyLarge,
    color =
      if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    fontWeight = if (isCurrent) FontWeight.Bold else null,
  )
}

@Composable
private fun RemoveDialog(title: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.remove_title, title)) },
    text = { Text(stringResource(R.string.remove_message)) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.remove)) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}
