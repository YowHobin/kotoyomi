package com.kotoyomi.app.data.words

import com.kotoyomi.app.data.Http
import com.kotoyomi.app.data.HttpException
import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DictionaryTest {
  private val asked = mutableListOf<String>()

  private fun dictionary(answer: (word: String) -> String) =
    Dictionary(
      object : Http {
        override suspend fun bytes(url: String): ByteArray {
          val word = url.substringAfterLast('/')
          asked += word
          return answer(word).encodeToByteArray()
        }

        override suspend fun download(
          url: String,
          file: File,
          headersFor: (url: String) -> Map<String, String>,
        ) = error("not used")
      }
    )

  private val stop =
    """[{"word":"stop","phonetic":"/stɒp/","unknown":1,
      "phonetics":[{"text":"/stɒp/","audio":""},{"audio":"https://a.example/stop.mp3"}],
      "meanings":[{"partOfSpeech":"verb","definitions":[{"definition":"To cease moving.","example":"I stopped at the lights.","synonyms":["halt"]}],"synonyms":["cease"]}]},
      {"word":"stop","meanings":[{"partOfSpeech":"verb","definitions":[{"definition":"To fill a hole."}]},{"partOfSpeech":"noun","definitions":[{"definition":"A place to wait."}]}]}]"""

  @Test
  fun `reads an entry and joins its origins`() = runTest {
    val entry = (dictionary { stop }.lookUp("“Stop,”") as Lookup.Found).entry
    assertEquals(listOf("stop"), asked)
    assertEquals("/stɒp/", entry.phonetic)
    assertEquals("https://a.example/stop.mp3", entry.audioUrl)
    assertEquals(listOf("verb", "noun"), entry.meanings.map { it.partOfSpeech })
    assertEquals(
      listOf(Definition("To cease moving.", "I stopped at the lights."), Definition("To fill a hole.", null)),
      entry.meanings.first().definitions,
    )
    assertEquals(listOf("cease", "halt"), entry.meanings.first().synonyms)
  }

  @Test
  fun `tries the word without its ending, then remembers it`() = runTest {
    val dictionary = dictionary { if (it == "stop") stop else throw HttpException(404) }
    assertTrue(dictionary.lookUp("stopped") is Lookup.Found)
    val count = asked.size
    assertTrue(dictionary.lookUp("stopped") is Lookup.Found)
    assertEquals(count, asked.size)
  }

  @Test
  fun `tells when other words are mixed in`() = runTest {
    fun entry(word: String, vararg pages: String) =
      """[{"word":"$word","meanings":[{"partOfSpeech":"noun","definitions":[{"definition":"A."}]}],
        "sourceUrls":[${pages.joinToString { "\"https://en.wiktionary.org/wiki/$it\"" }}]}]"""
    val dictionary = dictionary {
      if (it == "by") entry("by", "bee", "by", "bye") else entry("mice", "mouse")
    }
    suspend fun mixedWith(word: String) =
      (dictionary.lookUp(word) as Lookup.Found).entry.mixedWith
    assertEquals(listOf("bee", "bye"), mixedWith("by"))
    assertEquals(emptyList<String>(), mixedWith("mice"))
  }

  @Test
  fun `tells apart why there is no meaning`() = runTest {
    assertEquals(Lookup.NotFound, dictionary { throw HttpException(404) }.lookUp("qwxz"))
    assertEquals(Lookup.Unavailable, dictionary { throw HttpException(429) }.lookUp("word"))
    assertEquals(Lookup.Unavailable, dictionary { "<html>" }.lookUp("word"))
    assertEquals(Lookup.NoConnection, dictionary { throw IOException() }.lookUp("word"))
  }

  @Test
  fun `guesses word forms`() {
    assertTrue("city" in wordForms("cities"))
    assertTrue("glide" in wordForms("gliding"))
    assertTrue("walk" in wordForms("walked"))
    assertTrue("baron" in wordForms("Baron's"))
    assertEquals(listOf("glass"), wordForms("glass"))
  }

  @Test
  fun `finds the sentence around a word`() {
    assertEquals(
      "“I must not fear.",
      sentenceAround("He sat down. “I must not ", "fear", ". Fear is the mind-killer."),
    )
    assertEquals(
      "He saw Dr. Yueh and Mrs. Hall.",
      sentenceAround("It rained. He saw Dr. Yueh ", "and", " Mrs. Hall. They left."),
    )
    assertEquals("Only word", sentenceAround("Only ", "word", ""))
    assertEquals("First one here.", sentenceAround("", "First", " one\n  here. Then more."))
  }
}
