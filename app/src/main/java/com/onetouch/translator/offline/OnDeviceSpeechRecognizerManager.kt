package com.onetouch.translator.offline

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.network.TranslationException

/**
 * Main-thread wrapper around Android [SpeechRecognizer] preferring offline speech packs.
 *
 * Ensures strict teardown via [cancelAndDestroy] so microphone ownership never collides
 * with `AudioRecorderManager` (`MediaRecorder`).
 */
class OnDeviceSpeechRecognizerManager(context: Context) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null
    private var activeSessionId: Long = 0L
    private var lastPartialText: String = ""
    private var pendingStopFallback: Runnable? = null

    fun startListening(
        direction: TranslationDirection,
        isOnline: Boolean,
        preferOffline: Boolean = true,
        onAmplitudeChanged: (normalizedLevel: Float, speechDetected: Boolean) -> Unit,
        onPartialText: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (TranslationException) -> Unit
    ) {
        runOnMain {
            cancelAndDestroyInternal()

            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                onError(
                    TranslationException(
                        message = "이 기기에서 음성 인식 서비스를 찾을 수 없습니다. 기기 음성 설정을 확인하거나 텍스트 직접 입력을 이용해 주세요.",
                        kind = TranslationErrorKind.STT_VOICE_PACK_MISSING
                    )
                )
                return@runOnMain
            }

            val sessionId = activeSessionId + 1L
            activeSessionId = sessionId
            lastPartialText = ""
            var speechDetected = false
            var delivered = false

            val recognizer = try {
                SpeechRecognizer.createSpeechRecognizer(appContext)
            } catch (t: Throwable) {
                onError(
                    TranslationException(
                        message = "온디바이스 음성 인식을 시작하지 못했습니다. 기기 음성 설정을 확인하거나 텍스트 직접 입력을 이용해 주세요.",
                        kind = TranslationErrorKind.STT_VOICE_PACK_MISSING,
                        cause = t
                    )
                )
                return@runOnMain
            }

            speechRecognizer = recognizer

            fun finishWithResult(text: String) {
                if (sessionId != activeSessionId || delivered) return
                delivered = true
                clearStopFallback()
                destroyRecognizerOnly()
                onResult(text.trim())
            }

            fun finishWithError(exception: TranslationException) {
                if (sessionId != activeSessionId || delivered) return
                delivered = true
                clearStopFallback()
                destroyRecognizerOnly()
                onError(exception)
            }

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit

                override fun onBeginningOfSpeech() {
                    if (sessionId != activeSessionId || delivered) return
                    speechDetected = true
                    onAmplitudeChanged(0.28f, true)
                }

                override fun onRmsChanged(rmsdB: Float) {
                    if (sessionId != activeSessionId || delivered) return
                    // Android RMS typically ranges from -2 dB (quiet) to ~10 dB (loud speech).
                    val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                    if (normalized > 0.42f) {
                        speechDetected = true
                    }
                    onAmplitudeChanged(normalized, speechDetected)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    if (sessionId != activeSessionId || delivered) return
                    onAmplitudeChanged(0f, speechDetected)
                }

                override fun onError(error: Int) {
                    if (sessionId != activeSessionId || delivered) return
                    if (lastPartialText.isNotBlank() &&
                        (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                    ) {
                        finishWithResult(lastPartialText)
                        return
                    }
                    finishWithError(mapRecognizerError(error, isOnline, preferOffline, direction))
                }

                override fun onResults(results: Bundle?) {
                    if (sessionId != activeSessionId || delivered) return
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull { !it.isNullOrBlank() }?.trim()
                        ?: lastPartialText.trim()

                    if (best.isBlank()) {
                        finishWithError(
                            TranslationException(
                                message = "음성을 인식하지 못했습니다. 다시 말씀하거나 텍스트 직접 입력을 이용해 주세요.",
                                kind = TranslationErrorKind.STT_NO_SPEECH
                            )
                        )
                    } else {
                        finishWithResult(best)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    if (sessionId != activeSessionId || delivered) return
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull { !it.isNullOrBlank() }
                        ?.trim()
                        .orEmpty()
                    if (partial.isNotEmpty()) {
                        speechDetected = true
                        lastPartialText = partial
                        onPartialText(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, direction.speechLocaleTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, direction.speechLocaleTag)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_LENGTH_MS)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_LENGTH_MS)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }

            try {
                recognizer.startListening(intent)
            } catch (t: Throwable) {
                finishWithError(
                    TranslationException(
                        message = "음성 인식을 시작할 수 없습니다. 마이크 권한과 기기 음성 설정을 확인해 주세요.",
                        kind = TranslationErrorKind.MIC_ERROR,
                        cause = t
                    )
                )
            }
        }
    }

    /**
     * Asks the active recognizer to stop listening and finalize results.
     * Uses a 1.5s safeguard so the UI never hangs if a vendor recognizer omits `onResults`.
     */
    fun stopListening(
        onFallbackResult: (String) -> Unit,
        onFallbackEmpty: (TranslationException) -> Unit
    ) {
        runOnMain {
            val recognizer = speechRecognizer ?: return@runOnMain
            val capturedSession = activeSessionId
            clearStopFallback()

            runCatching {
                recognizer.stopListening()
            }

            val fallbackRunnable = Runnable {
                if (capturedSession != activeSessionId || speechRecognizer == null) {
                    return@Runnable
                }
                val partial = lastPartialText.trim()
                destroyRecognizerOnly()
                if (partial.isNotEmpty()) {
                    onFallbackResult(partial)
                } else {
                    onFallbackEmpty(
                        TranslationException(
                            message = "음성 인식 응답이 지연되었습니다. 다시 말씀하거나 텍스트 직접 입력을 이용해 주세요.",
                            kind = TranslationErrorKind.STT_NO_SPEECH
                        )
                    )
                }
            }
            pendingStopFallback = fallbackRunnable
            mainHandler.postDelayed(fallbackRunnable, STOP_FALLBACK_TIMEOUT_MS)
        }
    }

    /**
     * Immediately invalidates the current session and tears down [SpeechRecognizer].
     */
    fun cancelAndDestroy() {
        runOnMain {
            cancelAndDestroyInternal()
        }
    }

    private fun cancelAndDestroyInternal() {
        activeSessionId += 1L
        lastPartialText = ""
        clearStopFallback()
        destroyRecognizerOnly()
    }

    private fun destroyRecognizerOnly() {
        val current = speechRecognizer
        speechRecognizer = null
        if (current != null) {
            runCatching { current.cancel() }
            runCatching { current.destroy() }
        }
    }

    private fun clearStopFallback() {
        pendingStopFallback?.let { runnable ->
            mainHandler.removeCallbacks(runnable)
        }
        pendingStopFallback = null
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun mapRecognizerError(
        errorCode: Int,
        isOnline: Boolean,
        preferOffline: Boolean,
        direction: TranslationDirection
    ): TranslationException {
        val langName = direction.sourceKoreanName
        return when (errorCode) {
            ERROR_LANGUAGE_NOT_SUPPORTED,
            ERROR_LANGUAGE_UNAVAILABLE -> TranslationException(
                message = "오프라인 ${langName} 음성팩이 설치되어 있지 않습니다. 기기 음성 설정에서 '${langName}' 오프라인 팩을 설치하거나 텍스트 직접 입력을 이용해 주세요.",
                kind = TranslationErrorKind.STT_VOICE_PACK_MISSING
            )

            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER,
            ERROR_SERVER_DISCONNECTED -> if (!isOnline || preferOffline) {
                TranslationException(
                    message = "오프라인 ${langName} 음성팩을 사용할 수 없습니다. 기기 음성 설정에서 오프라인 음성팩을 다운로드하거나 텍스트 직접 입력·회화집을 이용해 주세요.",
                    kind = TranslationErrorKind.STT_VOICE_PACK_MISSING
                )
            } else {
                TranslationException(
                    message = "음성 인식 서버 연결에 실패했습니다. 잠시 후 다시 시도하거나 오프라인 모드·텍스트 직접 입력을 이용해 주세요.",
                    kind = TranslationErrorKind.NETWORK_IO
                )
            }

            SpeechRecognizer.ERROR_NO_MATCH,
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> TranslationException(
                message = "음성이 감지되지 않았습니다. 조금 더 크게 말씀하거나 텍스트 직접 입력을 이용해 주세요.",
                kind = TranslationErrorKind.STT_NO_SPEECH
            )

            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> TranslationException(
                message = "마이크 권한이 필요합니다. 권한을 허용한 뒤 다시 시도해 주세요.",
                kind = TranslationErrorKind.PERMISSION_DENIED
            )

            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_CLIENT -> TranslationException(
                message = "마이크 또는 음성 인식기가 사용 중입니다. 잠시 후 다시 시도해 주세요.",
                kind = TranslationErrorKind.MIC_ERROR
            )

            else -> TranslationException(
                message = "음성 인식에 실패했습니다(코드 $errorCode). 다시 말씀하거나 텍스트 직접 입력을 이용해 주세요.",
                kind = TranslationErrorKind.STT_NO_SPEECH
            )
        }
    }

    private companion object {
        const val SILENCE_LENGTH_MS = 1_200L
        const val STOP_FALLBACK_TIMEOUT_MS = 1_500L

        // API 31+ constants kept explicitly for compile safety across SDK versions.
        const val ERROR_SERVER_DISCONNECTED = 11
        const val ERROR_LANGUAGE_NOT_SUPPORTED = 12
        const val ERROR_LANGUAGE_UNAVAILABLE = 13
    }
}
