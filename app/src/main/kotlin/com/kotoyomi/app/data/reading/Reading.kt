package com.kotoyomi.app.data.reading

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.kotoyomi.app.data.library.Book
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** A page the reader marked to find again. */
@Entity(
  tableName = "ribbons",
  indices = [Index("bookId")],
  foreignKeys =
    [
      ForeignKey(
        entity = Book::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
      )
    ],
)
@Serializable
data class Ribbon(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val bookId: Long,
  /** A Readium locator in JSON. */
  val place: String,
  /** The first words on the page. */
  val text: String,
  val chapter: String?,
  val progress: Float,
  val createdAt: Long,
)

/**
 * The reading done in one book on one day. Kept when the book is removed, so that streaks and time
 * read do not shrink.
 */
@Entity(tableName = "reading_days", primaryKeys = ["bookId", "day"])
@Serializable
data class ReadingDay(
  val bookId: Long,
  /** Days since 1970 in the reader's own time zone. */
  val day: Long,
  val seconds: Long,
  val lastReadAt: Long,
  val chapter: String?,
  val progress: Float,
)

@Dao
abstract class ReadingDao {
  @Query(
    "UPDATE books SET place = :place, chapter = :chapter, progress = :progress, openedAt = :now WHERE id = :bookId"
  )
  abstract suspend fun savePlace(
    bookId: Long,
    place: String,
    chapter: Int?,
    progress: Float,
    now: Long,
  )

  /** Adds the seconds to those already read that day, and replaces the rest. */
  @Transaction
  open suspend fun addReading(reading: ReadingDay) {
    val before = readingOn(reading.bookId, reading.day)?.seconds ?: 0
    save(reading.copy(seconds = before + reading.seconds))
  }

  @Query("SELECT * FROM reading_days WHERE bookId = :bookId AND day = :day")
  abstract suspend fun readingOn(bookId: Long, day: Long): ReadingDay?

  @Upsert abstract suspend fun save(reading: ReadingDay)

  @Query("SELECT * FROM reading_days ORDER BY day DESC, lastReadAt DESC")
  abstract fun observeDays(): Flow<List<ReadingDay>>

  @Query("SELECT * FROM ribbons WHERE bookId = :bookId ORDER BY progress, id")
  abstract fun observeRibbons(bookId: Long): Flow<List<Ribbon>>

  @Insert abstract suspend fun insertRibbon(ribbon: Ribbon)

  @Query("DELETE FROM ribbons WHERE id IN (:ids)") abstract suspend fun deleteRibbons(ids: List<Long>)
}
