package com.kotoyomi.app.data.library

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import kotlinx.serialization.Serializable

@Entity(tableName = "books", indices = [Index("contentHash", unique = true)])
@Serializable
data class Book(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val author: String?,
  val description: String?,
  /** Name of this book's folder, which holds the EPUB and its cover. */
  val folder: String,
  val hasCover: Boolean,
  /** SHA-256 of the file, used to spot a book that is already in the library. */
  val contentHash: String,
  val addedAt: Long,
  /** How much has been read, from 0 to 1. Null until the book is first opened. */
  val progress: Float? = null,
  /** Where reading stopped, as a Readium locator in JSON. */
  val place: String? = null,
  /** Position of the chapter that [place] is in. */
  val chapter: Int? = null,
  val openedAt: Long? = null,
)

@Entity(
  tableName = "chapters",
  primaryKeys = ["bookId", "position"],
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
data class Chapter(
  val bookId: Long,
  val position: Int,
  val title: String,
  val href: String,
  /** 0 for a top-level entry, 1 for a section inside it, and so on. */
  val depth: Int,
)

@Entity(tableName = "categories", indices = [Index("name", unique = true)])
@Serializable
data class Category(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(
  tableName = "book_categories",
  primaryKeys = ["bookId", "categoryId"],
  indices = [Index("categoryId")],
  foreignKeys =
    [
      ForeignKey(
        entity = Book::class,
        parentColumns = ["id"],
        childColumns = ["bookId"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = Category::class,
        parentColumns = ["id"],
        childColumns = ["categoryId"],
        onDelete = ForeignKey.CASCADE,
      ),
    ],
)
@Serializable
data class BookCategory(val bookId: Long, val categoryId: Long)
