package com.example.kana_pairs.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Best-effort Japanese TTS. If the device has no Japanese voice, speak() is a
 * silent no-op — the app never depends on it.
 */
class Speaker(context: Context) : TextToSpeech.OnInitListener {

    private val tts = TextToSpeech(context.applicationContext, this)

    @Volatile
    private var ready = false

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val result = runCatching { tts.setLanguage(Locale.JAPANESE) }.getOrDefault(TextToSpeech.LANG_MISSING_DATA)
        ready = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
    }

    fun speak(text: String) {
        if (!ready) return
        runCatching { tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "kana_pairs") }
    }
}
