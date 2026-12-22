package com.kotoyomi.app.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.kotoyomi.app.R
import kotlin.math.floor

/** Rounds down, so that 100% always means finished. */
@Composable
fun percent(progress: Float): String =
  stringResource(R.string.percent, floor(progress * 100).toInt())

/** Where in a book something is, such as "Chapter 7, 62%". */
@Composable
fun whereabouts(chapter: String?, progress: Float): String =
  if (chapter == null) percent(progress)
  else stringResource(R.string.whereabouts, chapter, percent(progress))
