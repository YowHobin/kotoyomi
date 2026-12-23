package com.kotoyomi.app.ui.site

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.data.catalog.Site
import com.kotoyomi.app.data.catalog.hostOf
import com.kotoyomi.app.data.catalog.siteUrl
import com.kotoyomi.app.data.settings.SettingsRepository
import kotlinx.coroutines.launch

/** The reader's own websites, and a way to add one. */
@Composable
fun SiteChips(settings: SettingsRepository, onOpen: (Site) -> Unit) {
  val sites by settings.sites.collectAsStateWithLifecycle(emptyList())
  val scope = rememberCoroutineScope()
  var adding by rememberSaveable { mutableStateOf(false) }

  LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(sites, key = Site::url) { site ->
      AssistChip(
        onClick = { onOpen(site) },
        label = {
          Text(
            site.name,
            modifier = Modifier.widthIn(max = 200.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        },
      )
    }
    item {
      AssistChip(
        onClick = { adding = true },
        label = { Text(stringResource(R.string.add_site)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_add), contentDescription = null) },
      )
    }
  }

  if (adding) {
    AddSiteDialog(
      onAdd = { site ->
        adding = false
        scope.launch {
          settings.addSites(listOf(site))
          onOpen(site)
        }
      },
      onDismiss = { adding = false },
    )
  }
}

@Composable
private fun AddSiteDialog(onAdd: (Site) -> Unit, onDismiss: () -> Unit) {
  var link by rememberSaveable { mutableStateOf("") }
  var name by rememberSaveable { mutableStateOf("") }
  var invalid by rememberSaveable { mutableStateOf(false) }
  val focus = remember { FocusRequester() }
  LaunchedEffect(Unit) { focus.requestFocus() }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.add_site)) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = link,
          onValueChange = {
            link = it
            invalid = false
          },
          modifier = Modifier.focusRequester(focus),
          label = { Text(stringResource(R.string.site_link)) },
          placeholder = { Text(stringResource(R.string.site_link_hint)) },
          supportingText =
            if (invalid) {
              { Text(stringResource(R.string.site_link_invalid)) }
            } else null,
          isError = invalid,
          singleLine = true,
          keyboardOptions =
            KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        )
        OutlinedTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(stringResource(R.string.site_name)) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val url = siteUrl(link)
          if (url == null) invalid = true
          else onAdd(Site(name.trim().ifEmpty { hostOf(url) }, url))
        },
        enabled = link.isNotBlank(),
      ) {
        Text(stringResource(R.string.add))
      }
    },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}
