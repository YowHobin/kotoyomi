package com.kotoyomi.app.ui.words

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.data.words.SavedWord
import com.kotoyomi.app.ui.components.EmptyScreen
import com.kotoyomi.app.ui.components.TitledScaffold
import kotlinx.coroutines.launch

/** [onOpen] shows a word in the book it was found in. */
@Composable
fun WordsScreen(
  viewModel: WordsViewModel,
  onOpen: (bookId: Long, place: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val words = viewModel.words.collectAsStateWithLifecycle().value
  val snackbar = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  val resources = LocalResources.current
  TitledScaffold(
    title = stringResource(R.string.tab_words),
    modifier = modifier,
    snackbar = snackbar,
  ) { padding ->
    when {
      words == null -> Unit
      words.isEmpty() ->
        EmptyScreen(
          icon = R.drawable.ic_words,
          title = stringResource(R.string.words_empty_title),
          message = stringResource(R.string.words_empty_message),
          modifier = Modifier.padding(padding),
        )
      else ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
          items(words, key = SavedWord::id) { word ->
            WordRow(
              word = word,
              onClick = word.bookId?.let { bookId -> { onOpen(bookId, word.place) } },
              onRemove = {
                viewModel.remove(word)
                scope.launch {
                  snackbar.currentSnackbarData?.dismiss()
                  val result =
                    snackbar.showSnackbar(
                      resources.getString(R.string.word_removed, word.word),
                      resources.getString(R.string.undo),
                    )
                  if (result == SnackbarResult.ActionPerformed) viewModel.putBack(word)
                }
              },
              modifier = Modifier.animateItem(),
            )
          }
        }
    }
  }
}

@Composable
private fun WordRow(
  word: SavedWord,
  onClick: (() -> Unit)?,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier
      .fillMaxWidth()
      .clickable(enabled = onClick != null) { onClick?.invoke() }
      .padding(start = 16.dp, end = 4.dp)
  ) {
    Column(
      Modifier.weight(1f).padding(vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        word.word,
        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FontFamily.Serif),
      )
      word.meaning?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
      Text(
        word.sentence,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontStyle = FontStyle.Italic,
      )
      Text(
        word.bookTitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    IconButton(onRemove) {
      Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove_word))
    }
  }
}
