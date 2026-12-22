package com.kotoyomi.app.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.ui.components.BackButton
import com.kotoyomi.app.ui.components.TitledScaffold
import kotlin.time.Duration

@Composable
fun StatisticsScreen(
  viewModel: StatisticsViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val statistics = viewModel.statistics.collectAsStateWithLifecycle().value
  TitledScaffold(
    title = stringResource(R.string.statistics),
    modifier = modifier,
    navigationIcon = { BackButton(onBack) },
  ) { padding ->
    if (statistics == null) return@TitledScaffold
    val reading = statistics.reading
    Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
      Heading(stringResource(R.string.streak))
      Line(stringResource(R.string.streak_now), days(reading.streak))
      Line(stringResource(R.string.streak_longest), days(reading.longestStreak))
      Text(
        stringResource(R.string.streak_explained),
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Heading(stringResource(R.string.time_read))
      Line(stringResource(R.string.today), time(reading.today))
      Line(stringResource(R.string.last_seven_days), time(reading.lastSevenDays))
      Line(stringResource(R.string.in_total), time(reading.total))
      Heading(stringResource(R.string.books))
      Line(stringResource(R.string.books_finished), statistics.booksFinished.toString())
    }
  }
}

@Composable
private fun days(count: Int) = pluralStringResource(R.plurals.days, count, count)

@Composable
private fun time(duration: Duration): String {
  val hours = duration.inWholeHours.toInt()
  val minutes = (duration.inWholeMinutes % 60).toInt()
  return if (hours == 0) stringResource(R.string.minutes, minutes)
  else stringResource(R.string.hours_minutes, hours, minutes)
}

@Composable
private fun Heading(text: String) {
  Text(
    text,
    modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 4.dp),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
  )
}

@Composable
private fun Line(label: String, value: String) {
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(label)
    Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
