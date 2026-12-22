package com.kotoyomi.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource

/** A row that opens a screen or starts something. */
@Composable
fun SettingRow(
  @DrawableRes icon: Int,
  title: String,
  summary: String,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  ListItem(
    supportingContent = { Text(summary) },
    leadingContent = {
      Icon(
        painterResource(icon),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
      )
    },
    modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
  ) {
    Text(title)
  }
}
