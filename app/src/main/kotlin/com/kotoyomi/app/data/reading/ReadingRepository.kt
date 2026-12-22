package com.kotoyomi.app.data.reading

import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Remembers where, when and for how long each book was read. */
class ReadingRepository(private val dao: ReadingDao, private val appScope: CoroutineScope) {
  // Keeps quick page turns in order, so an older place never overwrites a newer one.
  private val oneAtATime = Dispatchers.IO.limitedParallelism(1)

  val days: Flow<List<ReadingDay>> = dao.observeDays()

  fun ribbons(bookId: Long): Flow<List<Ribbon>> = dao.observeRibbons(bookId)

  /** Returns at once. The save finishes even when the reader is closed right after. */
  fun savePlace(bookId: Long, place: String, chapter: Int?, progress: Float) {
    appScope.launch(oneAtATime) {
      dao.savePlace(bookId, place, chapter, progress, System.currentTimeMillis())
    }
  }

  fun addTime(bookId: Long, time: Duration, chapter: String?, progress: Float) {
    val now = System.currentTimeMillis()
    val reading =
      ReadingDay(bookId, today(), time.inWholeSeconds, now, chapter, progress)
    appScope.launch(oneAtATime) { dao.addReading(reading) }
  }

  suspend fun add(ribbon: Ribbon) = dao.insertRibbon(ribbon)

  suspend fun remove(ribbons: List<Ribbon>) = dao.deleteRibbons(ribbons.map { it.id })
}
