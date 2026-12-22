package com.kotoyomi.app.ui.reader

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.kotoyomi.app.R
import com.kotoyomi.app.data.settings.LookupSource
import com.kotoyomi.app.data.words.DictionaryEntry
import com.kotoyomi.app.data.words.Lookup
import com.kotoyomi.app.data.words.Meaning

/** The meaning of a held word, over the lower part of the page. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordPanel(
  held: HeldWord,
  source: LookupSource,
  onSourceChange: (LookupSource) -> Unit,
  onRetry: () -> Unit,
  onToggleSaved: () -> Unit,
  onPronounce: (audioUrl: String?) -> Unit,
  onDismiss: () -> Unit,
) {
  val height = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
  val entry = (held.lookup as? Lookup.Found)?.entry
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    // Dragging has to scroll Google's page, not the panel.
    sheetGesturesEnabled = source == LookupSource.Dictionary,
    scrimColor = Color.Transparent,
  ) {
    // Held sideways, half the screen would leave no room for the meaning.
    Column(Modifier.height(maxOf(height * 0.55f, minOf(height * 0.8f, 400.dp)))) {
      Row(
        Modifier.padding(start = 24.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text(
            held.word,
            style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          entry?.phonetic?.let {
            Text(
              it,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        IconButton({ onPronounce(entry?.audioUrl) }) {
          Icon(painterResource(R.drawable.ic_speak), stringResource(R.string.pronounce))
        }
        IconButton(onToggleSaved) {
          if (held.savedAs != null) {
            Icon(
              painterResource(R.drawable.ic_star),
              stringResource(R.string.remove_word),
              tint = MaterialTheme.colorScheme.primary,
            )
          } else {
            Icon(painterResource(R.drawable.ic_star_outline), stringResource(R.string.save_word))
          }
        }
      }
      SingleChoiceSegmentedButtonRow(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
      ) {
        LookupSource.entries.forEachIndexed { index, option ->
          SegmentedButton(
            selected = option == source,
            onClick = { onSourceChange(option) },
            shape = SegmentedButtonDefaults.itemShape(index, LookupSource.entries.size),
          ) {
            Text(
              stringResource(
                when (option) {
                  LookupSource.Dictionary -> R.string.source_dictionary
                  LookupSource.Google -> R.string.source_google
                }
              )
            )
          }
        }
      }
      when (source) {
        LookupSource.Dictionary ->
          DictionaryResult(
            held,
            onSearchGoogle = { onSourceChange(LookupSource.Google) },
            onRetry = onRetry,
          )
        LookupSource.Google -> GoogleResult(held.word)
      }
    }
  }
}

@Composable
private fun DictionaryResult(held: HeldWord, onSearchGoogle: () -> Unit, onRetry: () -> Unit) {
  when (val lookup = held.lookup) {
    null ->
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    is Lookup.Found -> Entry(lookup.entry)
    Lookup.NotFound ->
      Problem(
        stringResource(R.string.word_not_found, held.word),
        stringResource(R.string.search_google),
        onSearchGoogle,
      )
    Lookup.NoConnection ->
      Problem(stringResource(R.string.no_connection), stringResource(R.string.try_again), onRetry)
    Lookup.Unavailable ->
      Problem(
        stringResource(R.string.dictionary_unavailable),
        stringResource(R.string.search_google),
        onSearchGoogle,
      )
  }
}

@Composable
private fun Problem(message: String, action: String, onAction: () -> Unit) {
  Column(
    Modifier.fillMaxSize().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(message, style = MaterialTheme.typography.bodyLarge)
    Button(onAction) { Text(action) }
  }
}

@Composable
private fun Entry(entry: DictionaryEntry) {
  Column(
    Modifier.fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (entry.mixedWith.isNotEmpty()) {
      Text(
        stringResource(R.string.mixed_entry, entry.mixedWith.joinToString()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    entry.meanings.forEach { MeaningOf(it) }
    Text(
      stringResource(R.string.dictionary_credit),
      modifier = Modifier.padding(top = 8.dp),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun MeaningOf(meaning: Meaning) {
  Text(
    meaning.partOfSpeech,
    modifier = Modifier.padding(top = 8.dp),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
  )
  meaning.definitions.take(MOST_DEFINITIONS).forEachIndexed { index, definition ->
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("${index + 1}.", color = MaterialTheme.colorScheme.onSurfaceVariant)
      Column {
        Text(definition.text)
        definition.example?.let {
          Text(
            it,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontStyle = FontStyle.Italic,
          )
        }
      }
    }
  }
  if (meaning.synonyms.isNotEmpty()) {
    Text(
      stringResource(R.string.similar_words, meaning.synonyms.take(MOST_SYNONYMS).joinToString()),
      style = MaterialTheme.typography.bodyMedium,
    )
  }
}

private const val MOST_DEFINITIONS = 5
private const val MOST_SYNONYMS = 10

/** Google has no dictionary that apps can use, so this shows its results page. */
@SuppressLint("SetJavaScriptEnabled") // Google's results need it.
@Composable
private fun GoogleResult(word: String) {
  var loading by remember(word) { mutableStateOf(true) }
  var failed by remember(word) { mutableStateOf(false) }
  var attempt by remember(word) { mutableIntStateOf(0) }
  if (failed) {
    Problem(stringResource(R.string.no_connection), stringResource(R.string.try_again)) {
      failed = false
      loading = true
      attempt++
    }
    return
  }
  Box(Modifier.fillMaxSize()) {
    key(word, attempt) {
      AndroidView(
        factory = { context ->
          WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient =
              object : WebViewClient() {
                // Links to other apps would leave the book.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                  request.url.scheme != "https"

                override fun onPageCommitVisible(view: WebView, url: String) {
                  loading = false
                }

                override fun onReceivedError(
                  view: WebView,
                  request: WebResourceRequest,
                  error: WebResourceError,
                ) {
                  if (request.isForMainFrame) failed = true
                }
              }
            loadUrl(googleUrl(word))
          }
        },
        onRelease = WebView::destroy,
        modifier = Modifier.fillMaxSize(),
      )
    }
    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
  }
}

/** Asks Google for a definition. Longer selections are searched as they are. */
private fun googleUrl(text: String): String {
  val query = if (text.count { it == ' ' } < 3) "define $text" else text
  return Uri.Builder()
    .scheme("https")
    .authority("www.google.com")
    .path("search")
    .appendQueryParameter("q", query)
    .build()
    .toString()
}
