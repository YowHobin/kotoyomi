package com.kotoyomi.app.data.library

import java.text.Collator

enum class LibrarySort {
  RecentlyAdded,
  LastRead,
  Title,
  Author,
}

/** Keeps the books whose title or author contains [query], in the order of [sort]. */
fun List<Book>.arranged(query: String, sort: LibrarySort): List<Book> {
  val wanted = query.trim()
  val alphabetical = Collator.getInstance()
  val byTitle = compareBy(alphabetical, Book::title)
  return filter {
      it.title.contains(wanted, ignoreCase = true) ||
        it.author.orEmpty().contains(wanted, ignoreCase = true)
    }
    .sortedWith(
      when (sort) {
        LibrarySort.RecentlyAdded -> compareByDescending(Book::addedAt).thenByDescending(Book::id)
        LibrarySort.LastRead ->
          compareByDescending<Book> { it.openedAt ?: 0 }.thenByDescending(Book::addedAt)
        LibrarySort.Title -> byTitle
        LibrarySort.Author ->
          compareBy<Book> { it.author == null }
            .thenBy(alphabetical) { it.author.orEmpty() }
            .then(byTitle)
      }
    )
}
