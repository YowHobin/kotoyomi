package com.kotoyomi.app.ui.reader

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.getSystemService
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine

/** The phone's own voice, for reading aloud. [onInterrupted] is for calls and other sound. */
class Voice(private val context: Context, private val onInterrupted: () -> Unit) {
  private val audio = context.getSystemService<AudioManager>()
  private var engine: TextToSpeech? = null
  private var speaking: CancellableContinuation<Boolean>? = null

  /** Returns false when there is no voice for the language. */
  suspend fun prepare(language: Locale): Boolean {
    val ready = engine ?: start() ?: return false
    engine = ready
    return ready.setLanguage(language) >= TextToSpeech.LANG_AVAILABLE
  }

  private suspend fun start(): TextToSpeech? = suspendCancellableCoroutine { waiting ->
    var started: TextToSpeech? = null
    started =
      TextToSpeech(context) { status ->
        if (waiting.isActive) waiting.resume(started.takeIf { status == TextToSpeech.SUCCESS })
      }
    started.setOnUtteranceProgressListener(
      object : UtteranceProgressListener() {
        override fun onStart(id: String) = Unit

        override fun onDone(id: String) = finish(id, spoken = true)

        @Deprecated("Older versions of Android call this one")
        override fun onError(id: String) = finish(id, spoken = false)

        override fun onError(id: String, errorCode: Int) = finish(id, spoken = false)
      }
    )
    waiting.invokeOnCancellation { started.shutdown() }
  }

  private var lastId = 0

  /** Returns when the text was spoken, or false if that failed. */
  suspend fun speak(text: String, speed: Float): Boolean {
    val engine = engine ?: return false
    engine.setSpeechRate(speed)
    return suspendCancellableCoroutine { waiting ->
      synchronized(this) {
        speaking = waiting
        lastId++
      }
      waiting.invokeOnCancellation { engine.stop() }
      val result =
        engine.speak(
          text.take(TextToSpeech.getMaxSpeechInputLength()),
          TextToSpeech.QUEUE_FLUSH,
          null,
          lastId.toString(),
        )
      if (result != TextToSpeech.SUCCESS) finish(lastId.toString(), spoken = false)
    }
  }

  /** Called on another thread, possibly late for a sentence that was skipped. */
  private fun finish(id: String, spoken: Boolean) {
    synchronized(this) {
      if (id != lastId.toString()) return
      speaking?.takeIf { it.isActive }?.resume(spoken)
      speaking = null
    }
  }

  // Taking turns with other apps that play sound

  private val focusListener =
    AudioManager.OnAudioFocusChangeListener { change ->
      if (
        change == AudioManager.AUDIOFOCUS_LOSS ||
          change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
      ) {
        onInterrupted()
      }
    }

  private val focusRequest by lazy {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) null
    else
      AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        )
        .setOnAudioFocusChangeListener(focusListener)
        .build()
  }

  /** Pauses music in other apps. Returns false during a call. */
  @Suppress("DEPRECATION") // The only way before Android 8.
  fun requestSound(): Boolean {
    val request = focusRequest
    val result =
      if (request != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        audio?.requestAudioFocus(request)
      } else {
        audio?.requestAudioFocus(
          focusListener,
          AudioManager.STREAM_MUSIC,
          AudioManager.AUDIOFOCUS_GAIN,
        )
      }
    return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
  }

  @Suppress("DEPRECATION") // The only way before Android 8.
  fun releaseSound() {
    val request = focusRequest
    if (request != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      audio?.abandonAudioFocusRequest(request)
    } else {
      audio?.abandonAudioFocus(focusListener)
    }
  }

  fun release() {
    releaseSound()
    engine?.shutdown()
    engine = null
  }
}
