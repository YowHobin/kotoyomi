package com.kotoyomi.app.data.library

/** A part of the library to show on its own. */
sealed interface Shelf {
  data object All : Shelf

  /** Books that were started but not finished. */
  data object Reading : Shelf

  data object Finished : Shelf

  data class InCategory(val category: Category) : Shelf
}

fun List<Book>.on(shelf: Shelf, categoriesOfBooks: Map<Long, Set<Long>>): List<Book> =
  when (shelf) {
    Shelf.All -> this
    Shelf.Reading -> filter { it.progress != null && it.progress < 1f }
    Shelf.Finished -> filter { it.progress != null && it.progress >= 1f }
    is Shelf.InCategory -> filter { shelf.category.id in categoriesOfBooks[it.id].orEmpty() }
  }
