package com.kotoyomi.app.ui.history

import android.text.format.DateUtils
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.ui.components.BookCover
import com.kotoyomi.app.ui.components.EmptyScreen
import com.kotoyomi.app.ui.components.TitledScaffold
import com.kotoyomi.app.ui.components.whereabouts
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HistoryScreen(
  viewModel: HistoryViewModel,
  onRead: (bookId: Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val days = viewModel.days.collectAsStateWithLifecycle().value
  TitledScaffold(title = stringResource(R.string.tab_history), modifier = modifier) { padding ->
    when {
      days == null -> Unit
      days.isEmpty() ->
        EmptyScreen(
          icon = R.drawable.ic_history,
          title = stringResource(R.string.history_empty_title),
          message = stringResource(R.string.history_empty_message),
          modifier = Modifier.padding(padding),
        )
      else ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
          days.forEach { (day, entries) ->
            item(key = day) {
              Text(
                dayName(day),
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
            items(entries, key = { "$day/${it.book.id}" }) { entry ->
              HistoryRow(entry, onClick = { onRead(entry.book.id) })
            }
          }
        }
    }
  }
}

/** "Today", "Yesterday", or a date. */
private fun dayName(day: Long): String {
  val start = LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).toInstant()
  return DateUtils.getRelativeTimeSpanString(
      start.toEpochMilli(),
      System.currentTimeMillis(),
      DateUtils.DAY_IN_MILLIS,
    )
    .toString()
}

@Composable
private fun HistoryRow(entry: HistoryEntry, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    BookCover(title = entry.book.title, cover = entry.cover, modifier = Modifier.width(48.dp))
    Column(Modifier.weight(1f)) {
      Text(
        entry.book.title,
        style = MaterialTheme.typography.bodyLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        whereabouts(entry.reading.chapter, entry.reading.progress),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
