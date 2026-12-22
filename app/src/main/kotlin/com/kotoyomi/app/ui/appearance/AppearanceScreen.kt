package com.kotoyomi.app.ui.appearance

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kotoyomi.app.R
import com.kotoyomi.app.data.settings.AppearanceSettings
import com.kotoyomi.app.data.settings.FrameRate
import com.kotoyomi.app.data.settings.ThemeMode
import com.kotoyomi.app.ui.components.TitledScaffold
import com.kotoyomi.app.ui.theme.KotoyomiTheme
import com.kotoyomi.app.ui.theme.ScreenRates
import com.kotoyomi.app.ui.theme.screenRates
import com.kotoyomi.app.ui.theme.supportsDynamicColor

private val ThemeMode.label: Int
  get() =
    when (this) {
      ThemeMode.System -> R.string.theme_system
      ThemeMode.Light -> R.string.theme_light
      ThemeMode.Dark -> R.string.theme_dark
    }

@Composable
fun AppearanceScreen(
  settings: AppearanceSettings,
  onUpdate: ((AppearanceSettings) -> AppearanceSettings) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  screenRates: ScreenRates = LocalContext.current.screenRates(),
) {
  TitledScaffold(
    title = stringResource(R.string.appearance),
    modifier = modifier,
    navigationIcon = {
      IconButton(onClick = onBack) {
        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
      }
    },
  ) { padding ->
    Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
      Heading(stringResource(R.string.theme))
      Choice(
        options = ThemeMode.entries,
        chosen = settings.themeMode,
        labelOf = { stringResource(it.label) },
        onChoose = { mode -> onUpdate { it.copy(themeMode = mode) } },
      )
      SwitchRow(
        title = stringResource(R.string.pure_black),
        summary = stringResource(R.string.pure_black_summary),
        checked = settings.pureBlack,
        onCheckedChange = { checked -> onUpdate { it.copy(pureBlack = checked) } },
      )
      if (supportsDynamicColor) {
        SwitchRow(
          title = stringResource(R.string.dynamic_color),
          summary = stringResource(R.string.dynamic_color_summary),
          checked = settings.dynamicColor,
          onCheckedChange = { checked -> onUpdate { it.copy(dynamicColor = checked) } },
        )
      }
      Heading(stringResource(R.string.frame_rate))
      if (screenRates.canChoose) {
        Choice(
          options = listOf(FrameRate.Standard, FrameRate.Highest),
          chosen = settings.frameRate,
          labelOf = { stringResource(R.string.fps, screenRates.modeFor(it).fps) },
          onChoose = { rate -> onUpdate { it.copy(frameRate = rate) } },
        )
      }
      Text(
        if (screenRates.canChoose) stringResource(R.string.frame_rate_summary)
        else stringResource(R.string.frame_rate_fixed, screenRates.highest.fps),
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun Heading(text: String) {
  Text(
    text,
    modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 12.dp),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.primary,
  )
}

@Composable
private fun <T> Choice(
  options: List<T>,
  chosen: T,
  labelOf: @Composable (T) -> String,
  onChoose: (T) -> Unit,
) {
  SingleChoiceSegmentedButtonRow(
    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
  ) {
    options.forEachIndexed { index, option ->
      SegmentedButton(
        selected = option == chosen,
        onClick = { onChoose(option) },
        shape = SegmentedButtonDefaults.itemShape(index, options.size),
      ) {
        Text(labelOf(option))
      }
    }
  }
}

@Composable
private fun SwitchRow(
  title: String,
  summary: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  ListItem(
    supportingContent = { Text(summary) },
    trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    modifier =
      Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
  ) {
    Text(title)
  }
}

@Preview
@Composable
private fun AppearanceScreenPreview() {
  KotoyomiTheme { AppearanceScreen(AppearanceSettings(), onUpdate = {}, onBack = {}) }
}
