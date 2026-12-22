package com.kotoyomi.app.ui.reader

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import java.io.IOException
import java.util.Locale

/** Pronounces words, with a recording if there is one and the phone's own voice otherwise. */
class Speaker(private val context: Context) {
  private var player: MediaPlayer? = null
  private var voice: TextToSpeech? = null

  fun pronounce(word: String, audioUrl: String?) {
    player?.release()
    player = null
    if (audioUrl == null) {
      say(word)
      return
    }
    player =
      MediaPlayer().apply {
        setAudioAttributes(
          AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
        )
        setOnPreparedListener { it.start() }
        setOnErrorListener { _, _, _ ->
          say(word)
          true
        }
        try {
          setDataSource(audioUrl)
          prepareAsync()
        } catch (_: IOException) {
          say(word)
        }
      }
  }

  private fun say(word: String) {
    val ready = voice
    if (ready != null) {
      ready.speak(word, TextToSpeech.QUEUE_FLUSH, null, null)
      return
    }
    voice =
      TextToSpeech(context) { status ->
        if (status == TextToSpeech.SUCCESS) {
          voice?.language = Locale.ENGLISH
          voice?.speak(word, TextToSpeech.QUEUE_FLUSH, null, null)
        }
      }
  }

  fun release() {
    player?.release()
    voice?.shutdown()
  }
}
