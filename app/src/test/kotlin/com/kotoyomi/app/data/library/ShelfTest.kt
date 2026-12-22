package com.kotoyomi.app.data.library

import org.junit.Assert.assertEquals
import org.junit.Test

class ShelfTest {
  private fun book(id: Long, progress: Float?) =
    Book(id, "Book $id", null, null, "f$id", false, "h$id", 0, progress)

  private val books = listOf(book(1, null), book(2, 0f), book(3, 0.5f), book(4, 1f))

  private fun idsOn(shelf: Shelf, categories: Map<Long, Set<Long>> = emptyMap()) =
    books.on(shelf, categories).map { it.id }

  @Test
  fun `sorts books by how far they are read`() {
    assertEquals(listOf(1L, 2L, 3L, 4L), idsOn(Shelf.All))
    assertEquals(listOf(2L, 3L), idsOn(Shelf.Reading))
    assertEquals(listOf(4L), idsOn(Shelf.Finished))
  }

  @Test
  fun `a book can be in several categories`() {
    val categories = mapOf(1L to setOf(7L, 8L), 3L to setOf(8L))
    assertEquals(listOf(1L), idsOn(Shelf.InCategory(Category(7, "A")), categories))
    assertEquals(listOf(1L, 3L), idsOn(Shelf.InCategory(Category(8, "B")), categories))
  }
}
