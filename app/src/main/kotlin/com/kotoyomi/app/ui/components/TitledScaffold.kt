package com.kotoyomi.app.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A screen with a title bar. [navigationIcon] is for screens opened from another one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitledScaffold(
  title: String,
  modifier: Modifier = Modifier,
  navigationIcon: @Composable () -> Unit = {},
  actions: @Composable RowScope.() -> Unit = {},
  snackbar: SnackbarHostState? = null,
  content: @Composable (PaddingValues) -> Unit,
) {
  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(title = { Text(title) }, navigationIcon = navigationIcon, actions = actions)
    },
    snackbarHost = { snackbar?.let { SnackbarHost(it) } },
    content = content,
  )
}
