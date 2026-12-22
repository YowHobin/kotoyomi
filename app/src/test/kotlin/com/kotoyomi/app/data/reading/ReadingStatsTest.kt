package com.kotoyomi.app.data.reading

import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingStatsTest {
  private fun read(day: Long, seconds: Long = 600, bookId: Long = 1) =
    ReadingDay(bookId, day, seconds, lastReadAt = 0, chapter = null, progress = 0f)

  @Test
  fun `nothing read yet`() {
    val stats = emptyList<ReadingDay>().stats(today = 100)
    assertEquals(0, stats.streak)
    assertEquals(0, stats.longestStreak)
    assertEquals(0.seconds, stats.total)
  }

  @Test
  fun `a streak lasts until a whole day is missed`() {
    val days = listOf(read(97), read(98), read(99))
    assertEquals(3, days.stats(today = 99).streak)
    assertEquals(3, days.stats(today = 100).streak)
    assertEquals(0, days.stats(today = 101).streak)
    assertEquals(3, days.stats(today = 101).longestStreak)
  }

  @Test
  fun `a day needs a minute of reading, over all books`() {
    assertEquals(1, listOf(read(99, seconds = 59), read(100)).stats(today = 100).streak)
    val twoBooks = listOf(read(99, 30, bookId = 1), read(99, 30, bookId = 2), read(100))
    assertEquals(2, twoBooks.stats(today = 100).streak)
  }

  @Test
  fun `adds up time per period`() {
    val stats = listOf(read(100), read(94), read(93), read(100, bookId = 2)).stats(today = 100)
    assertEquals(20.minutes, stats.today)
    assertEquals(30.minutes, stats.lastSevenDays)
    assertEquals(40.minutes, stats.total)
  }
}
