package com.kscho.way.auto.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale

class SpeechAnnouncer(context: Context) : TextToSpeech.OnInitListener {
  private val audio = context.getSystemService(AudioManager::class.java)
  private val attributes =
    AudioAttributes.Builder()
      .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
      .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
      .build()
  private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
  private val tts = TextToSpeech(context.applicationContext, this)
  private val waiting = mutableListOf<String>()
  private var ready = false
  private var next = 0

  @Synchronized
  override fun onInit(status: Int) {
    if (status != TextToSpeech.SUCCESS) {
      Log.w(TAG, "TTS 를 켜지 못함 $status")
      waiting.clear()
      return
    }
    tts.language = Locale.KOREA
    tts.setAudioAttributes(attributes)
    tts.setOnUtteranceProgressListener(
      object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) = Unit

        override fun onDone(utteranceId: String?) = release()

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) = release()
      }
    )
    ready = true
    waiting.forEach(::speak)
    waiting.clear()
  }

  @Synchronized
  fun say(text: String) {
    if (!ready) {
      waiting += text
      return
    }
    speak(text)
  }

  fun shutdown() {
    tts.shutdown()
    audio.abandonAudioFocusRequest(focus)
  }

  private fun speak(text: String) {
    audio.requestAudioFocus(focus)
    tts.speak(text, TextToSpeech.QUEUE_ADD, null, "way-${next++}")
  }

  private fun release() {
    if (!tts.isSpeaking) audio.abandonAudioFocusRequest(focus)
  }

  private companion object {
    const val TAG = "WayVoice"
  }
}
