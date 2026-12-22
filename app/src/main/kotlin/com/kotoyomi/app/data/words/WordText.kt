package com.kotoyomi.app.data.words

import java.text.BreakIterator
import java.util.Locale

/** Selected text without the punctuation around it, and with plain apostrophes. */
fun tidy(text: String): String =
  text.trim { !it.isLetterOrDigit() }.replace('’', '\'').replace(Regex("\\s+"), " ")

/**
 * The spellings to try in a dictionary, best first. Most dictionaries know common endings, so the
 * guesses only matter for rarer words.
 */
fun wordForms(word: String): List<String> {
  val lower = word.lowercase()
  val base = lower.removeSuffix("'s")
  fun without(ending: String, vararg replacements: String): List<String> =
    if (!base.endsWith(ending) || base.length < ending.length + 3) emptyList()
    else replacements.map { base.dropLast(ending.length) + it }
  val guesses =
    without("ies", "y") +
      without("ied", "y") +
      without("es", "e", "") +
      without("s", "").filterNot { it.endsWith("s") } +
      without("ed", "e", "") +
      without("ing", "", "e") +
      without("ly", "")
  // "stopped" is "stop" with a doubled letter.
  val undoubled = guesses.filter { it.length > 3 && it.last() == it[it.length - 2] }.map { it.dropLast(1) }
  return (listOf(lower, word, base) + guesses + undoubled).distinct().take(6)
}

/** The sentence that [word] is part of, given some text on both sides. */
fun sentenceAround(before: String, word: String, after: String): String {
  val text = before + word + after
  val middle = before.length + word.length / 2
  val sentence = sentencesIn(text, Locale.getDefault()).find { middle in it } ?: text.indices
  return text.substring(sentence).trim().replace(Regex("\\s+"), " ")
}

/** Where each sentence of [text] is. Together they cover all of it. */
fun sentencesIn(text: String, language: Locale): List<IntRange> {
  val breaks = BreakIterator.getSentenceInstance(language).apply { setText(text) }
  val sentences = mutableListOf<IntRange>()
  var start = 0
  while (true) {
    val end = breaks.next()
    if (end == BreakIterator.DONE) break
    // "Dr. Yueh" is not the end of a sentence.
    if (end < text.length && TITLE.containsMatchIn(text.substring(start, end))) continue
    sentences += start..<end
    start = end
  }
  return sentences
}

private val TITLE = Regex("""\b(Mr|Mrs|Ms|Dr|Prof|St|Capt|Col|Gen|Lt|Sgt|Rev|Hon|Jr|Sr)\.\s+$""")
