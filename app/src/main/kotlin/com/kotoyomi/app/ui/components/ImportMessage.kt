package com.kotoyomi.app.ui.components

import androidx.annotation.StringRes
import com.kotoyomi.app.R
import com.kotoyomi.app.data.library.ImportProblem

@get:StringRes
val ImportProblem.message: Int
  get() =
    when (this) {
      ImportProblem.AlreadyAdded -> R.string.problem_already_added
      ImportProblem.NotEpub -> R.string.problem_not_epub
      ImportProblem.Damaged -> R.string.problem_damaged
      ImportProblem.Locked -> R.string.problem_locked
      ImportProblem.CannotCopy -> R.string.problem_cannot_copy
    }
