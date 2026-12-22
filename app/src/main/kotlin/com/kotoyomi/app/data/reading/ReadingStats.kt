package com.kotoyomi.app.data.reading

import java.time.LocalDate
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

fun today(): Long = LocalDate.now().toEpochDay()

data class ReadingStats(
  /** Days in a row with some reading, up to today or yesterday. */
  val streak: Int,
  val longestStreak: Int,
  val today: Duration,
  val lastSevenDays: Duration,
  val total: Duration,
)

/** A day counts towards a streak after a minute of reading, so opening a book is not enough. */
fun List<ReadingDay>.stats(today: Long): ReadingStats {
  val timePerDay =
    groupBy(ReadingDay::day).mapValues { (_, books) -> books.sumOf(ReadingDay::seconds).seconds }
  val readOn = timePerDay.filterValues { it >= 1.minutes }.keys
  fun streakUpTo(last: Long) = generateSequence(last) { it - 1 }.takeWhile { it in readOn }.count()
  return ReadingStats(
    // Today is not over yet, so a streak that reached yesterday is still alive.
    streak = streakUpTo(if (today in readOn) today else today - 1),
    longestStreak = readOn.maxOfOrNull(::streakUpTo) ?: 0,
    today = timePerDay[today] ?: Duration.ZERO,
    lastSevenDays = (today - 6..today).fold(Duration.ZERO) { sum, day -> sum + (timePerDay[day] ?: Duration.ZERO) },
    total = timePerDay.values.fold(Duration.ZERO, Duration::plus),
  )
}
