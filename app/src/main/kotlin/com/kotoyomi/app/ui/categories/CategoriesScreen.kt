package com.kotoyomi.app.ui.categories

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kotoyomi.app.R
import com.kotoyomi.app.data.library.Category
import com.kotoyomi.app.ui.components.BackButton
import com.kotoyomi.app.ui.components.EmptyScreen
import com.kotoyomi.app.ui.components.TitledScaffold

@Composable
fun CategoriesScreen(
  viewModel: CategoriesViewModel,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val categories = viewModel.categories.collectAsStateWithLifecycle().value
  var adding by rememberSaveable { mutableStateOf(false) }
  var renaming by remember { mutableStateOf<Category?>(null) }
  var deleting by remember { mutableStateOf<Category?>(null) }

  TitledScaffold(
    title = stringResource(R.string.categories),
    modifier = modifier,
    navigationIcon = { BackButton(onBack) },
    actions = {
      IconButton({ adding = true }) {
        Icon(painterResource(R.drawable.ic_add), stringResource(R.string.new_category))
      }
    },
  ) { padding ->
    when {
      categories == null -> Unit
      categories.isEmpty() ->
        EmptyScreen(
          icon = R.drawable.ic_category,
          title = stringResource(R.string.categories_empty_title),
          message = stringResource(R.string.categories_empty_message),
          modifier = Modifier.padding(padding),
        )
      else ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
          items(categories, key = Category::id) { category ->
            ListItem(
              trailingContent = {
                Row {
                  IconButton({ renaming = category }) {
                    Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.rename))
                  }
                  IconButton({ deleting = category }) {
                    Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete))
                  }
                }
              },
              modifier = Modifier.animateItem(),
            ) {
              Text(category.name)
            }
          }
        }
    }
  }

  if (adding) {
    NameDialog(
      title = stringResource(R.string.new_category),
      onConfirm = {
        viewModel.add(it)
        adding = false
      },
      onDismiss = { adding = false },
    )
  }
  renaming?.let { category ->
    NameDialog(
      title = stringResource(R.string.rename),
      name = category.name,
      onConfirm = {
        viewModel.rename(category, it)
        renaming = null
      },
      onDismiss = { renaming = null },
    )
  }
  deleting?.let { category ->
    AlertDialog(
      onDismissRequest = { deleting = null },
      title = { Text(stringResource(R.string.delete_category_title, category.name)) },
      text = { Text(stringResource(R.string.delete_category_message)) },
      confirmButton = {
        TextButton({
          viewModel.delete(category)
          deleting = null
        }) {
          Text(stringResource(R.string.delete))
        }
      },
      dismissButton = {
        TextButton({ deleting = null }) { Text(stringResource(R.string.cancel)) }
      },
    )
  }
}

@Composable
fun NameDialog(
  title: String,
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
  name: String = "",
) {
  var text by rememberSaveable { mutableStateOf(name) }
  val focus = remember { FocusRequester() }
  LaunchedEffect(Unit) { focus.requestFocus() }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.focusRequester(focus),
        label = { Text(stringResource(R.string.name)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
      )
    },
    confirmButton = {
      TextButton({ onConfirm(text) }, enabled = text.isNotBlank()) {
        Text(stringResource(R.string.ok))
      }
    },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
  )
}
