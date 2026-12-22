package com.kotoyomi.app.ui.components

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.kotoyomi.app.R

@Composable
fun BackButton(onClick: () -> Unit) {
  IconButton(onClick) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back)) }
}
