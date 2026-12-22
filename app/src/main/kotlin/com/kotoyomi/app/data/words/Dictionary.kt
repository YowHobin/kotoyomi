package com.kotoyomi.app.data.words

import com.kotoyomi.app.data.Http
import com.kotoyomi.app.data.HttpException
import com.kotoyomi.app.data.text
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

data class DictionaryEntry(
  val word: String,
  val phonetic: String?,
  /** A recording of the word, when there is one. */
  val audioUrl: String?,
  val meanings: List<Meaning>,
  /**
   * Other words whose meanings are mixed in. The dictionary puts some that sound alike in one entry,
   * such as "by" and "bee", without telling which meaning belongs to which.
   */
  val mixedWith: List<String> = emptyList(),
)

data class Meaning(
  val partOfSpeech: String,
  val definitions: List<Definition>,
  val synonyms: List<String>,
)

data class Definition(val text: String, val example: String?)

sealed interface Lookup {
  data class Found(val entry: DictionaryEntry) : Lookup

  data object NotFound : Lookup

  data object NoConnection : Lookup

  /** The dictionary is down, or was asked too often. */
  data object Unavailable : Lookup
}

/** Looks words up in the Free Dictionary API, which serves entries from Wiktionary. */
class Dictionary(private val http: Http) {
  private val json = Json { ignoreUnknownKeys = true }

  private val known =
    object : LinkedHashMap<String, DictionaryEntry>(16, 0.75f, true) {
      override fun removeEldestEntry(eldest: Map.Entry<String, DictionaryEntry>) = size > 100
    }

  suspend fun lookUp(text: String): Lookup {
    val word = tidy(text)
    known[word]?.let {
      return Lookup.Found(it)
    }
    for (form in wordForms(word)) {
      try {
        val entry = parse(http.text(ENTRIES + URLEncoder.encode(form, "UTF-8").replace("+", "%20")))
        if (entry != null) {
          known[word] = entry
          return Lookup.Found(entry)
        }
      } catch (e: HttpException) {
        if (e.code != HTTP_NOT_FOUND) return Lookup.Unavailable
      } catch (_: IOException) {
        return Lookup.NoConnection
      } catch (_: SerializationException) {
        return Lookup.Unavailable
      }
    }
    return Lookup.NotFound
  }

  /** The API returns one entry per origin of the word. They are shown as one. */
  private fun parse(body: String): DictionaryEntry? {
    val entries = json.decodeFromString<List<ApiEntry>>(body)
    val meanings =
      entries
        .flatMap { it.meanings }
        .groupBy { it.partOfSpeech }
        .map { (partOfSpeech, parts) ->
          Meaning(
            partOfSpeech = partOfSpeech,
            definitions =
              parts.flatMap { it.definitions }.map { Definition(it.definition, it.example) },
            synonyms =
              parts
                .flatMap { part -> part.synonyms + part.definitions.flatMap { it.synonyms } }
                .distinct(),
          )
        }
        .filter { it.definitions.isNotEmpty() }
    if (meanings.isEmpty()) return null
    val phonetics = entries.flatMap { it.phonetics }
    return DictionaryEntry(
      word = entries.first().word,
      phonetic =
        entries.firstNotNullOfOrNull { it.phonetic } ?: phonetics.firstNotNullOfOrNull { it.text },
      audioUrl = phonetics.mapNotNull { it.audio }.find { it.startsWith("https://") },
      meanings = meanings,
      mixedWith = mixedWith(entries),
    )
  }

  private fun mixedWith(entries: List<ApiEntry>): List<String> {
    val pages = entries.flatMap { it.sourceUrls }.map { URLDecoder.decode(it, "UTF-8") }
    val words = pages.map { it.substringAfterLast('/') }.distinct()
    // A single other page is the plain form, such as "mouse" for "mice".
    return if (words.size > 1) words - entries.first().word else emptyList()
  }

  @Serializable
  private data class ApiEntry(
    val word: String,
    val phonetic: String? = null,
    val phonetics: List<ApiPhonetic> = emptyList(),
    val meanings: List<ApiMeaning> = emptyList(),
    val sourceUrls: List<String> = emptyList(),
  )

  @Serializable private data class ApiPhonetic(val text: String? = null, val audio: String? = null)

  @Serializable
  private data class ApiMeaning(
    val partOfSpeech: String,
    val definitions: List<ApiDefinition> = emptyList(),
    val synonyms: List<String> = emptyList(),
  )

  @Serializable
  private data class ApiDefinition(
    val definition: String,
    val example: String? = null,
    val synonyms: List<String> = emptyList(),
  )

  private companion object {
    const val ENTRIES = "https://api.dictionaryapi.dev/api/v2/entries/en/"
  }
}
