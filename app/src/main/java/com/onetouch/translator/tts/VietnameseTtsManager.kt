package com.onetouch.translator.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

/**
 * Manages Vietnamese TextToSpeech playback and ensures media volume is at least 70%
 * before speaking so locals can hear the translation in noisy street environments.
 */
class VietnameseTtsManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val lock = Any()
    private var textToSpeech: TextToSpeech? = null
    private var isInitialized = false
    private var isShutdown = false
    private var pendingText: String? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    init {
        textToSpeech = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        val textToSpeakImmediately: String?
        synchronized(lock) {
            if (isShutdown || status != TextToSpeech.SUCCESS) {
                isInitialized = false
                pendingText = null
                return
            }

            val tts = textToSpeech ?: return
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )

            @Suppress("DEPRECATION")
            val primaryLocale = Locale("vi", "VN")
            val primaryResult = tts.setLanguage(primaryLocale)
            if (primaryResult == TextToSpeech.LANG_MISSING_DATA ||
                primaryResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                @Suppress("DEPRECATION")
                tts.setLanguage(Locale("vi"))
            }

            tts.setSpeechRate(DEFAULT_SPEECH_RATE)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    _isSpeaking.value = false
                }
            })

            isInitialized = true
            textToSpeakImmediately = pendingText
            pendingText = null
        }

        if (!textToSpeakImmediately.isNullOrBlank()) {
            speakNow(textToSpeakImmediately)
        }
    }

    fun speak(text: String) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        val readyToSpeak = synchronized(lock) {
            if (isShutdown) {
                false
            } else if (!isInitialized) {
                pendingText = cleaned
                false
            } else {
                true
            }
        }

        if (readyToSpeak) {
            speakNow(cleaned)
        }
    }

    fun stop() {
        synchronized(lock) {
            pendingText = null
            textToSpeech?.stop()
        }
        _isSpeaking.value = false
    }

    fun shutdown() {
        val ttsToShutdown = synchronized(lock) {
            if (isShutdown) return
            isShutdown = true
            isInitialized = false
            pendingText = null
            val current = textToSpeech
            textToSpeech = null
            current
        }
        _isSpeaking.value = false
        ttsToShutdown?.stop()
        ttsToShutdown?.shutdown()
    }

    private fun speakNow(text: String) {
        ensureMinimumMediaVolume()
        val tts = synchronized(lock) {
            if (isShutdown || !isInitialized) null else textToSpeech
        } ?: return

        val utteranceId = UUID.randomUUID().toString()
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            _isSpeaking.value = false
        }
    }

    private fun ensureMinimumMediaVolume() {
        try {
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (maxVolume <= 0) return

            val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val targetMinVolume = ceil(maxVolume * MIN_MEDIA_VOLUME_RATIO)
                .toInt()
                .coerceAtMost(maxVolume)

            if (currentVolume < targetMinVolume) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetMinVolume, 0)
            }
        } catch (_: SecurityException) {
            // Do Not Disturb policy may deny volume changes on some devices; continue playback anyway.
        }
    }

    private companion object {
        const val MIN_MEDIA_VOLUME_RATIO = 0.70
        const val DEFAULT_SPEECH_RATE = 0.95f
    }
}
