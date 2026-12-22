package com.kotoyomi.app.ui.book

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.kotoyomi.app.R
import com.kotoyomi.app.data.library.Category
import com.kotoyomi.app.ui.categories.NameDialog

/** Changes apply at once. [onAdd] makes a new category with this book in it. */
@Composable
fun BookCategoriesDialog(
  categories: List<Category>,
  chosen: Set<Long>,
  onChoose: (Category, Boolean) -> Unit,
  onAdd: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var adding by rememberSaveable { mutableStateOf(false) }
  if (adding) {
    NameDialog(
      title = stringResource(R.string.new_category),
      onConfirm = {
        onAdd(it)
        adding = false
      },
      onDismiss = { adding = false },
    )
    return
  }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.categories)) },
    text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        if (categories.isEmpty()) Text(stringResource(R.string.categories_empty_message))
        categories.forEach { category ->
          val isChosen = category.id in chosen
          Row(
            Modifier.fillMaxWidth()
              .toggleable(isChosen, role = Role.Checkbox) { onChoose(category, it) }
              .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(isChosen, onCheckedChange = null)
            Text(category.name)
          }
        }
      }
    },
    confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } },
    dismissButton = {
      TextButton({ adding = true }) { Text(stringResource(R.string.new_category)) }
    },
  )
}
