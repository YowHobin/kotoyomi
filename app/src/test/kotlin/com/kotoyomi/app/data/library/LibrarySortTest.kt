package com.kotoyomi.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Test

class LibrarySortTest {
  private fun book(id: Long, title: String, author: String?) =
    Book(id, title, author, null, "f$id", false, "h$id", addedAt = id)

  private val books =
    listOf(
      book(1, "émile", "Rousseau"),
      book(2, "Dracula", "Bram Stoker"),
      book(3, "Beowulf", null),
      book(4, "zebra", "austen"),
    )

  private fun ids(query: String, sort: LibrarySort) = books.arranged(query, sort).map { it.id }

  @Test
  fun `newest books come first by default`() =
    assertEquals(listOf(4L, 3L, 2L, 1L), ids("", LibrarySort.RecentlyAdded))

  @Test
  fun `titles ignore case and accents`() =
    assertEquals(listOf(3L, 2L, 1L, 4L), ids("", LibrarySort.Title))

  @Test
  fun `books without an author go last`() =
    assertEquals(listOf(4L, 2L, 1L, 3L), ids("", LibrarySort.Author))

  @Test
  fun `search matches the title or the author`() {
    assertEquals(listOf(2L), ids(" STOKER ", LibrarySort.Title))
    assertEquals(listOf(3L), ids("wulf", LibrarySort.Title))
    assertEquals(emptyList<Long>(), ids("tolkien", LibrarySort.Title))
  }
}
