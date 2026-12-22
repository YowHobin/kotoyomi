package com.kotoyomi.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.io.File

/** The book's own cover, or a plain one with its title when it has none. */
@Composable
fun BookCover(title: String, cover: File?, modifier: Modifier = Modifier) {
  Box(
    modifier =
      modifier
        .aspectRatio(2f / 3f)
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.secondaryContainer),
    contentAlignment = Alignment.Center,
  ) {
    if (cover != null) {
      AsyncImage(
        model = cover,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = ContentScale.Crop,
      )
    } else {
      Text(
        title,
        modifier = Modifier.padding(12.dp),
        style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Serif),
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        textAlign = TextAlign.Center,
        maxLines = 5,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
