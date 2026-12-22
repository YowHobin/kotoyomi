package com.kotoyomi.app.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kotoyomi.app.R
import com.kotoyomi.app.data.settings.BookFont
import com.kotoyomi.app.data.settings.LineSpacing
import com.kotoyomi.app.data.settings.PageMargins
import com.kotoyomi.app.data.settings.PageTurn
import com.kotoyomi.app.data.settings.Paper
import com.kotoyomi.app.data.settings.ReaderSettings

/** Leaves the page visible above it, so every change can be seen at once. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
  settings: ReaderSettings,
  onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(onDismissRequest = onDismiss, scrimColor = Color.Transparent) {
    Column(
      Modifier.verticalScroll(rememberScrollState())
        .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      TextSize(settings.textSize) { size -> onUpdate { it.copy(textSize = size) } }
      Choice(
        R.string.paper,
        Paper.entries,
        settings.paper,
        {
          when (it) {
            Paper.White -> R.string.paper_white
            Paper.Sepia -> R.string.paper_sepia
            Paper.Night -> R.string.paper_night
          }
        },
      ) { paper ->
        onUpdate { it.copy(paper = paper) }
      }
      Choice(
        R.string.page_turn,
        PageTurn.entries,
        settings.pageTurn,
        {
          when (it) {
            PageTurn.Curl -> R.string.page_turn_curl
            PageTurn.Slide -> R.string.page_turn_slide
          }
        },
      ) { turn ->
        onUpdate { it.copy(pageTurn = turn) }
      }
      Choice(
        R.string.font,
        BookFont.entries,
        settings.font,
        {
          when (it) {
            BookFont.Original -> R.string.book_default
            BookFont.Serif -> R.string.font_serif
            BookFont.SansSerif -> R.string.font_sans_serif
            BookFont.OpenDyslexic -> R.string.font_open_dyslexic
          }
        },
      ) { font ->
        onUpdate { it.copy(font = font) }
      }
      Choice(
        R.string.line_spacing,
        LineSpacing.entries,
        settings.lineSpacing,
        {
          when (it) {
            LineSpacing.Original -> R.string.book_default
            LineSpacing.Tight -> R.string.spacing_tight
            LineSpacing.Normal -> R.string.spacing_normal
            LineSpacing.Loose -> R.string.spacing_loose
          }
        },
      ) { spacing ->
        onUpdate { it.copy(lineSpacing = spacing) }
      }
      Choice(
        R.string.margins,
        PageMargins.entries,
        settings.margins,
        {
          when (it) {
            PageMargins.Narrow -> R.string.margins_narrow
            PageMargins.Normal -> R.string.margins_normal
            PageMargins.Wide -> R.string.margins_wide
          }
        },
      ) { margins ->
        onUpdate { it.copy(margins = margins) }
      }
    }
  }
}

@Composable
private fun TextSize(size: Int, onChange: (Int) -> Unit) {
  val smaller = stringResource(R.string.smaller_text)
  val larger = stringResource(R.string.larger_text)
  val step = ReaderSettings.TEXT_SIZE_STEP
  Label(R.string.text_size)
  Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedButton(
      onClick = { onChange(size - step) },
      modifier = Modifier.semantics { contentDescription = smaller },
      enabled = size - step in ReaderSettings.TEXT_SIZES,
    ) {
      Text("A", style = MaterialTheme.typography.bodyMedium)
    }
    Text(
      stringResource(R.string.percent, size),
      modifier = Modifier.widthIn(min = 52.dp),
      textAlign = TextAlign.Center,
    )
    OutlinedButton(
      onClick = { onChange(size + step) },
      modifier = Modifier.semantics { contentDescription = larger },
      enabled = size + step in ReaderSettings.TEXT_SIZES,
    ) {
      Text("A", style = MaterialTheme.typography.titleLarge)
    }
  }
}

@Composable
private fun <T> Choice(
  label: Int,
  options: List<T>,
  selected: T,
  nameOf: (T) -> Int,
  onSelect: (T) -> Unit,
) {
  Label(label)
  FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { option ->
      FilterChip(
        selected = option == selected,
        onClick = { onSelect(option) },
        label = { Text(stringResource(nameOf(option))) },
      )
    }
  }
}

@Composable
private fun Label(text: Int) {
  Text(
    stringResource(text),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
  )
}
