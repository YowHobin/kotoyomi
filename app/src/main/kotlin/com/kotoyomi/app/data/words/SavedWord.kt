package com.kotoyomi.app.data.words

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.Insert
import androidx.room3.PrimaryKey
import androidx.room3.Query
import com.kotoyomi.app.data.library.Book
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable

/** A word saved while reading. Outlives its book, but then no longer opens it. */
@Entity(
  tableName = "saved_words",
  indices = [Index("bookId")],
  foreignKeys =
    [
      ForeignKey(
        entity = Book::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.SET_NULL,
      )
    ],
)
@Serializable
data class SavedWord(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val word: String,
  /** Null when it was saved without a dictionary entry, such as from Google. */
  val meaning: String?,
  /** The sentence it was found in. */
  val sentence: String,
  val bookId: Long?,
  val bookTitle: String,
  /** A Readium locator in JSON. */
  val place: String,
  val savedAt: Long,
)

@Dao
interface WordDao {
  @Query("SELECT * FROM saved_words ORDER BY savedAt DESC, id DESC")
  fun observeWords(): Flow<List<SavedWord>>

  @Insert suspend fun insert(word: SavedWord)

  @Query("DELETE FROM saved_words WHERE id = :id") suspend fun delete(id: Long)
}
