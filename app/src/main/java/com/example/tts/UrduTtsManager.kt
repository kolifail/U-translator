package com.example.tts

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

sealed interface TtsPlaybackState {
    data object Idle : TtsPlaybackState
    data class Speaking(val text: String) : TtsPlaybackState
    data class Unavailable(val reason: String) : TtsPlaybackState
    data class Error(val message: String) : TtsPlaybackState
}

class UrduTtsManager(private val context: Context) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private var isUrduSupported = false
    private var lastSpokenText: String? = null
    private var speechRate: Float = 0.95f

    private val _playbackState = MutableStateFlow<TtsPlaybackState>(TtsPlaybackState.Idle)
    val playbackState: StateFlow<TtsPlaybackState> = _playbackState.asStateFlow()

    private val _urduVoiceAvailable = MutableStateFlow(false)
    val urduVoiceAvailable: StateFlow<Boolean> = _urduVoiceAvailable.asStateFlow()

    private val _voiceStatusMessage = MutableStateFlow("Initializing speech engine...")
    val voiceStatusMessage: StateFlow<String> = _voiceStatusMessage.asStateFlow()

    init {
        initializeEngine()
    }

    fun initializeEngine() {
        runCatching {
            tts?.shutdown()
            tts = TextToSpeech(context.applicationContext, this)
        }.onFailure { e ->
            Log.e(TAG, "Failed to instantiate TextToSpeech", e)
            _voiceStatusMessage.value = "System TextToSpeech service unavailable on this device."
            _urduVoiceAvailable.value = false
        }
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            isInitialized = false
            isUrduSupported = false
            _urduVoiceAvailable.value = false
            _voiceStatusMessage.value = "Text-to-Speech initialization failed (code $status)."
            return
        }

        val engine = tts ?: return
        isInitialized = true
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                lastSpokenText?.let { _playbackState.value = TtsPlaybackState.Speaking(it) }
            }

            override fun onDone(utteranceId: String?) {
                _playbackState.value = TtsPlaybackState.Idle
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _playbackState.value = TtsPlaybackState.Error("Unable to speak Urdu text.")
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _playbackState.value = TtsPlaybackState.Error("TTS playback error ($errorCode).")
            }
        })

        val urduPk = Locale.forLanguageTag("ur-PK")
        val urduGeneric = Locale.forLanguageTag("ur")
        val pkAvail = engine.isLanguageAvailable(urduPk)
        val genAvail = engine.isLanguageAvailable(urduGeneric)

        val chosenLocale = when {
            pkAvail >= TextToSpeech.LANG_AVAILABLE -> urduPk
            genAvail >= TextToSpeech.LANG_AVAILABLE -> urduGeneric
            else -> null
        }

        if (chosenLocale != null) {
            engine.language = chosenLocale
            engine.setSpeechRate(speechRate)
            isUrduSupported = true
            _urduVoiceAvailable.value = true
            _voiceStatusMessage.value = "Urdu voice ready (${chosenLocale.displayName})."
        } else {
            isUrduSupported = false
            _urduVoiceAvailable.value = false
            _voiceStatusMessage.value =
                "Urdu TTS voice pack is not installed on this device. Install Google Speech Urdu voice in system TTS settings."
        }
    }

    fun setSpeechRate(rate: Float) {
        speechRate = rate.coerceIn(0.5f, 1.8f)
        tts?.setSpeechRate(speechRate)
    }

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) {
            _playbackState.value = TtsPlaybackState.Error("No Urdu translation available to read aloud.")
            return
        }
        lastSpokenText = clean

        if (!isInitialized) {
            _playbackState.value = TtsPlaybackState.Error("Text-to-Speech engine is still initializing.")
            return
        }
        if (!isUrduSupported) {
            _playbackState.value = TtsPlaybackState.Unavailable(
                "No Urdu voice pack installed. Open TTS Settings to download Urdu (Pakistan) voice."
            )
            return
        }

        val engine = tts ?: return
        engine.setSpeechRate(speechRate)
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, UUID.randomUUID().toString())
        }
        val res = engine.speak(clean, TextToSpeech.QUEUE_FLUSH, params, UUID.randomUUID().toString())
        if (res == TextToSpeech.ERROR) {
            _playbackState.value = TtsPlaybackState.Error("Failed to start Urdu speech output.")
        } else {
            _playbackState.value = TtsPlaybackState.Speaking(clean)
        }
    }

    fun repeat() {
        val text = lastSpokenText
        if (text.isNullOrBlank()) {
            _playbackState.value = TtsPlaybackState.Error("Nothing spoken yet to repeat.")
            return
        }
        speak(text)
    }

    fun stop() {
        tts?.stop()
        _playbackState.value = TtsPlaybackState.Idle
    }

    fun createInstallVoiceIntent(): Intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun createTtsSettingsIntent(): Intent = Intent("com.android.settings.TTS_SETTINGS").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun shutdown() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
    }

    companion object {
        private const val TAG = "UrduTtsManager"
    }
}
