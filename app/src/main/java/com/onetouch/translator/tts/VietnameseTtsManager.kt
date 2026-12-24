package com.onetouch.translator.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.onetouch.translator.model.TtsReadiness
import com.onetouch.translator.model.TtsSpeechRate
import com.onetouch.translator.model.VoicePackStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

/**
 * Manages bidirectional (Vietnamese / Korean) TextToSpeech playback, prefers installed offline
 * voices, applies configurable speech rates, and ensures >= 70% media volume in noisy environments.
 */
class VietnameseTtsManager(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val lock = Any()
    private var textToSpeech: TextToSpeech? = null
    private var isInitialized = false
    private var isShutdown = false
    private var pendingText: String? = null
    private var pendingLanguageCode: String = LANG_VI
    private var currentSpeechRate: TtsSpeechRate = TtsSpeechRate.NORMAL

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _ttsReadiness = MutableStateFlow(TtsReadiness())
    val ttsReadiness: StateFlow<TtsReadiness> = _ttsReadiness.asStateFlow()

    init {
        textToSpeech = TextToSpeech(appContext, this)
    }

    override fun onInit(status: Int) {
        val textToSpeakImmediately: String?
        val langToSpeakImmediately: String
        synchronized(lock) {
            if (isShutdown || status != TextToSpeech.SUCCESS) {
                isInitialized = false
                pendingText = null
                _ttsReadiness.value = TtsReadiness(
                    vietnamese = VoicePackStatus.MISSING,
                    korean = VoicePackStatus.MISSING
                )
                return
            }

            val tts = textToSpeech ?: return
            tts.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            tts.setSpeechRate(currentSpeechRate.rate)
            applyLanguageAndOfflineVoiceLocked(tts, LANG_VI)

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
            langToSpeakImmediately = pendingLanguageCode
            pendingText = null
        }

        refreshVoiceStatus()

        if (!textToSpeakImmediately.isNullOrBlank()) {
            speakNow(textToSpeakImmediately, langToSpeakImmediately)
        }
    }

    fun setSpeechRate(speechRate: TtsSpeechRate) {
        synchronized(lock) {
            currentSpeechRate = speechRate
            if (isInitialized && !isShutdown) {
                textToSpeech?.setSpeechRate(speechRate.rate)
            }
        }
    }

    fun refreshVoiceStatus() {
        val tts = synchronized(lock) {
            if (isShutdown || !isInitialized) null else textToSpeech
        } ?: return

        val viStatus = inspectLanguageStatus(tts, LANG_VI, LOCALE_VI_VN, LOCALE_VI)
        val koStatus = inspectLanguageStatus(tts, LANG_KO, LOCALE_KO_KR, Locale.KOREAN)
        _ttsReadiness.value = TtsReadiness(vietnamese = viStatus, korean = koStatus)
    }

    fun speak(text: String, languageCode: String = LANG_VI) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return

        val readyToSpeak = synchronized(lock) {
            if (isShutdown) {
                false
            } else if (!isInitialized) {
                pendingText = cleaned
                pendingLanguageCode = languageCode
                false
            } else {
                true
            }
        }

        if (readyToSpeak) {
            speakNow(cleaned, languageCode)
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

    private fun speakNow(text: String, languageCode: String) {
        ensureMinimumMediaVolume()
        val tts = synchronized(lock) {
            if (isShutdown || !isInitialized) return
            val engine = textToSpeech ?: return
            applyLanguageAndOfflineVoiceLocked(engine, languageCode)
            engine.setSpeechRate(currentSpeechRate.rate)
            engine
        }

        val utteranceId = UUID.randomUUID().toString()
        val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
        if (result == TextToSpeech.ERROR) {
            _isSpeaking.value = false
        }
    }

    private fun applyLanguageAndOfflineVoiceLocked(tts: TextToSpeech, languageCode: String) {
        val normalizedLang = if (languageCode.startsWith(LANG_KO, ignoreCase = true)) LANG_KO else LANG_VI
        val bestOfflineVoice = findBestInstalledOfflineVoice(tts, normalizedLang)
        if (bestOfflineVoice != null) {
            runCatching { tts.voice = bestOfflineVoice }
            return
        }

        val primaryLocale = if (normalizedLang == LANG_KO) LOCALE_KO_KR else LOCALE_VI_VN
        val fallbackLocale = if (normalizedLang == LANG_KO) Locale.KOREAN else LOCALE_VI
        val primaryResult = tts.setLanguage(primaryLocale)
        if (primaryResult == TextToSpeech.LANG_MISSING_DATA ||
            primaryResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            tts.setLanguage(fallbackLocale)
        }
    }

    private fun findBestInstalledOfflineVoice(tts: TextToSpeech, languageCode: String): Voice? {
        return try {
            tts.voices
                ?.filter { voice ->
                    voice.locale?.language.equals(languageCode, ignoreCase = true) &&
                        !voice.isNetworkConnectionRequired &&
                        !voice.features.orEmpty().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                }
                ?.maxByOrNull { voice -> voice.quality }
        } catch (_: Exception) {
            null
        }
    }

    private fun inspectLanguageStatus(
        tts: TextToSpeech,
        languageCode: String,
        primaryLocale: Locale,
        fallbackLocale: Locale
    ): VoicePackStatus {
        return try {
            if (findBestInstalledOfflineVoice(tts, languageCode) != null) {
                return VoicePackStatus.READY_OFFLINE
            }
            val primaryAvail = tts.isLanguageAvailable(primaryLocale)
            val fallbackAvail = tts.isLanguageAvailable(fallbackLocale)
            val bestAvail = maxOf(primaryAvail, fallbackAvail)
            when {
                bestAvail >= TextToSpeech.LANG_AVAILABLE -> VoicePackStatus.ONLINE_OR_DEFAULT
                else -> VoicePackStatus.MISSING
            }
        } catch (_: Exception) {
            VoicePackStatus.MISSING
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

    companion object {
        const val LANG_VI = "vi"
        const val LANG_KO = "ko"
        private const val MIN_MEDIA_VOLUME_RATIO = 0.70

        @Suppress("DEPRECATION")
        private val LOCALE_VI_VN = Locale("vi", "VN")

        @Suppress("DEPRECATION")
        private val LOCALE_VI = Locale("vi")

        @Suppress("DEPRECATION")
        private val LOCALE_KO_KR = Locale("ko", "KR")
    }
}
