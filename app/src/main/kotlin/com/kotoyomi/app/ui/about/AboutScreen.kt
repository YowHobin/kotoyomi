package com.kotoyomi.app.ui.about

import android.content.ActivityNotFoundException
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import com.kotoyomi.app.R
import com.kotoyomi.app.ui.components.BackButton
import com.kotoyomi.app.ui.components.TitledScaffold

private enum class Credit(
  @param:StringRes val title: Int,
  @param:StringRes val use: Int,
  val url: String,
) {
  Readium(R.string.credit_readium, R.string.credit_readium_use, "https://readium.org"),
  Wiktionary(R.string.credit_wiktionary, R.string.credit_wiktionary_use, "https://en.wiktionary.org"),
  DictionaryApi(
    R.string.credit_dictionary_api,
    R.string.credit_dictionary_api_use,
    "https://dictionaryapi.dev",
  ),
  Gutenberg(
    R.string.credit_gutenberg,
    R.string.credit_gutenberg_use,
    "https://www.gutenberg.org",
  ),
}

@Composable
fun AboutScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
  val browser = LocalUriHandler.current
  TitledScaffold(
    title = stringResource(R.string.about),
    modifier = modifier,
    navigationIcon = { BackButton(onBack) },
  ) { padding ->
    Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
      Credit.entries.forEach { credit ->
        ListItem(
          supportingContent = { Text(stringResource(credit.use)) },
          modifier =
            Modifier.clickable {
              try {
                browser.openUri(credit.url)
              } catch (_: IllegalArgumentException) {
                // Only on devices without any browser.
              } catch (_: ActivityNotFoundException) {
                // The same, on older versions.
              }
            },
        ) {
          Text(stringResource(credit.title))
        }
      }
    }
  }
}
