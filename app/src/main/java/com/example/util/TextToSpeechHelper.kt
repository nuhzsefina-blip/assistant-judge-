package com.example.util

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class TextToSpeechHelper(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var isInitializing = false
    private var pendingSpeech: Pair<String, String>? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _currentUtteranceId = MutableStateFlow<String?>(null)
    val currentUtteranceId: StateFlow<String?> = _currentUtteranceId.asStateFlow()

    private fun ensureInitialized() {
        if (isInitialized || isInitializing || tts != null) return
        isInitializing = true
        tts = TextToSpeech(context.applicationContext, this)
    }

    override fun onInit(status: Int) {
        isInitializing = false
        if (status == TextToSpeech.SUCCESS) {
            isInitialized = true
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                    _currentUtteranceId.value = utteranceId
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    _currentUtteranceId.value = null
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    _currentUtteranceId.value = null
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                    _currentUtteranceId.value = null
                }
            })

            // Try to set Amharic (Ethiopic) locale or default
            val amharicLocale = Locale.forLanguageTag("am-ET")
            val result = tts?.setLanguage(amharicLocale)
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                // Fallback to device default locale
                tts?.language = Locale.getDefault()
            }

            pendingSpeech?.let { (text, id) ->
                pendingSpeech = null
                speak(text, id)
            }
        } else {
            isInitialized = false
            pendingSpeech = null
        }
    }

    fun speak(text: String, utteranceId: String) {
        if (text.isBlank()) return
        val cleanText = cleanTextForSpeech(text)
        if (cleanText.isBlank()) return

        if (!isInitialized || tts == null) {
            pendingSpeech = cleanText to utteranceId
            ensureInitialized()
            return
        }

        stop()

        val params = Bundle()
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
        _isSpeaking.value = true
        _currentUtteranceId.value = utteranceId

        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
    }

    fun stop() {
        pendingSpeech = null
        tts?.stop()
        _isSpeaking.value = false
        _currentUtteranceId.value = null
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
        tts = null
        isInitialized = false
        isInitializing = false
    }

    private fun cleanTextForSpeech(input: String): String {
        return input
            .replace(Regex("[*#_`~>|\\[\\]()]"), " ")
            .replace(Regex("-{3,}"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
