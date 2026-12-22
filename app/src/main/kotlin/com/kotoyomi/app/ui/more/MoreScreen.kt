package com.kotoyomi.app.ui.more

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.kotoyomi.app.About
import com.kotoyomi.app.Appearance
import com.kotoyomi.app.Backup
import com.kotoyomi.app.Categories
import com.kotoyomi.app.R
import com.kotoyomi.app.Statistics
import com.kotoyomi.app.ui.components.SettingRow
import com.kotoyomi.app.ui.components.TitledScaffold

@Composable
fun MoreScreen(onOpen: (NavKey) -> Unit, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val version =
    remember(context) {
      context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }

  TitledScaffold(title = stringResource(R.string.tab_more), modifier = modifier) { padding ->
    Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
      Icon(
        painterResource(R.drawable.ic_kotoyomi_mark),
        contentDescription = null,
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp).size(80.dp),
        tint = MaterialTheme.colorScheme.primary,
      )
      HorizontalDivider()
      SettingRow(
        icon = R.drawable.ic_palette,
        title = stringResource(R.string.appearance),
        summary = stringResource(R.string.appearance_summary),
        onClick = { onOpen(Appearance) },
      )
      SettingRow(
        icon = R.drawable.ic_category,
        title = stringResource(R.string.categories),
        summary = stringResource(R.string.categories_summary),
        onClick = { onOpen(Categories) },
      )
      SettingRow(
        icon = R.drawable.ic_statistics,
        title = stringResource(R.string.statistics),
        summary = stringResource(R.string.statistics_summary),
        onClick = { onOpen(Statistics) },
      )
      SettingRow(
        icon = R.drawable.ic_backup,
        title = stringResource(R.string.backup),
        summary = stringResource(R.string.backup_summary),
        onClick = { onOpen(Backup) },
      )
      SettingRow(
        icon = R.drawable.ic_about,
        title = stringResource(R.string.about),
        summary = stringResource(R.string.about_summary),
        onClick = { onOpen(About) },
      )
      Text(
        stringResource(R.string.version, version),
        modifier = Modifier.align(Alignment.CenterHorizontally).padding(24.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
