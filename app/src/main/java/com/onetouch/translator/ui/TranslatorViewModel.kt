package com.onetouch.translator.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onetouch.translator.audio.AudioRecorderManager
import com.onetouch.translator.network.GeminiTranslatorClient
import com.onetouch.translator.tts.VietnameseTtsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

sealed interface TranslatorUiState {
    data object Idle : TranslatorUiState

    data class Listening(
        val amplitude: Float = 0f,
        val speechDetected: Boolean = false
    ) : TranslatorUiState

    data object Translating : TranslatorUiState

    data class Result(
        val koreanText: String,
        val vietnameseText: String
    ) : TranslatorUiState

    data class Error(
        val message: String,
        val canRetry: Boolean,
        val needsPermission: Boolean = false
    ) : TranslatorUiState
}

/**
 * Coordinates the 0-click voice recording, Gemini 1-hop translation, Vietnamese TTS,
 * and temporary `.m4a` lifecycle for instant retries on network errors.
 */
class TranslatorViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val recorderManager = AudioRecorderManager(appContext, viewModelScope)
    private val geminiClient = GeminiTranslatorClient()
    private val ttsManager = VietnameseTtsManager(appContext)

    private val _uiState = MutableStateFlow<TranslatorUiState>(TranslatorUiState.Idle)
    val uiState: StateFlow<TranslatorUiState> = _uiState.asStateFlow()

    val isSpeaking: StateFlow<Boolean> = ttsManager.isSpeaking

    private val _hapticEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val hapticEvents: SharedFlow<Unit> = _hapticEvents.asSharedFlow()

    private var currentAudioFile: File? = null
    private var translationJob: Job? = null

    fun startNewRecording(forceRestart: Boolean = false) {
        val currentState = _uiState.value
        if (!forceRestart && (currentState is TranslatorUiState.Listening || currentState is TranslatorUiState.Translating)) {
            return
        }

        translationJob?.cancel()
        translationJob = null
        ttsManager.stop()
        recorderManager.cancelRecording()
        cleanupTempAudioFiles()

        val outputFile = File(
            appContext.cacheDir,
            "$TEMP_AUDIO_PREFIX${System.currentTimeMillis()}$TEMP_AUDIO_SUFFIX"
        )
        currentAudioFile = outputFile

        var startFailed = false
        recorderManager.startRecording(
            targetFile = outputFile,
            onAmplitudeChanged = { level, speechDetected ->
                if (_uiState.value is TranslatorUiState.Listening) {
                    _uiState.value = TranslatorUiState.Listening(
                        amplitude = level,
                        speechDetected = speechDetected
                    )
                }
            },
            onAutoStop = { recordedFile ->
                handleRecordedFile(recordedFile)
            },
            onNoSpeechDetected = {
                currentAudioFile = null
                _uiState.value = TranslatorUiState.Error(
                    message = "음성이 감지되지 않았습니다. 다시 눌러 말씀해 주세요.",
                    canRetry = false
                )
            },
            onError = {
                startFailed = true
                currentAudioFile = null
                _uiState.value = TranslatorUiState.Error(
                    message = "마이크 녹음을 시작할 수 없습니다. 권한과 다른 앱 사용 여부를 확인해 주세요.",
                    canRetry = false
                )
            }
        )

        if (!startFailed) {
            _uiState.value = TranslatorUiState.Listening()
            emitStartHaptic()
        }
    }

    fun finishRecordingAndTranslate() {
        if (_uiState.value !is TranslatorUiState.Listening) {
            return
        }
        val recordedFile = recorderManager.stopRecording()
        handleRecordedFile(recordedFile)
    }

    fun retryLastTranslation() {
        val file = currentAudioFile
        if (file == null || !file.exists() || file.length() == 0L) {
            _uiState.value = TranslatorUiState.Error(
                message = "재전송할 녹음 파일이 없습니다. 새로 녹음해 주세요.",
                canRetry = false
            )
            return
        }
        translateAudioFile(file)
    }

    fun replayTts() {
        val currentState = _uiState.value
        if (currentState is TranslatorUiState.Result) {
            ttsManager.speak(currentState.vietnameseText)
        }
    }

    fun onPermissionDenied() {
        recorderManager.cancelRecording()
        _uiState.value = TranslatorUiState.Error(
            message = "마이크 권한이 필요합니다. 권한을 허용한 뒤 다시 시도해 주세요.",
            canRetry = false,
            needsPermission = true
        )
    }

    fun onAppBackgrounded() {
        ttsManager.stop()
        if (_uiState.value is TranslatorUiState.Listening) {
            recorderManager.cancelRecording()
            cleanupTempAudioFiles()
            currentAudioFile = null
            _uiState.value = TranslatorUiState.Error(
                message = "녹음이 중단되었습니다. 다시 녹음해 주세요.",
                canRetry = false
            )
        }
    }

    override fun onCleared() {
        translationJob?.cancel()
        recorderManager.cancelRecording()
        ttsManager.shutdown()
        cleanupTempAudioFiles()
        super.onCleared()
    }

    private fun handleRecordedFile(recordedFile: File?) {
        if (recordedFile == null) {
            currentAudioFile = null
            _uiState.value = TranslatorUiState.Error(
                message = "녹음이 너무 짧습니다. 다시 말씀해 주세요.",
                canRetry = false
            )
            return
        }

        currentAudioFile = recordedFile
        translateAudioFile(recordedFile)
    }

    private fun translateAudioFile(file: File) {
        translationJob?.cancel()
        _uiState.value = TranslatorUiState.Translating

        translationJob = viewModelScope.launch {
            try {
                val result = geminiClient.translateAudio(file)
                _uiState.value = TranslatorUiState.Result(
                    koreanText = result.ko,
                    vietnameseText = result.vi
                )
                ttsManager.speak(result.vi)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep the `.m4a` file intact so the user can retry immediately without re-recording.
                val canRetry = file.exists() && file.length() > 0L
                _uiState.value = TranslatorUiState.Error(
                    message = e.message ?: "네트워크 오류가 발생했습니다. '재전송'을 눌러 주세요.",
                    canRetry = canRetry
                )
            }
        }
    }

    private fun emitStartHaptic() {
        _hapticEvents.tryEmit(Unit)
        triggerHardwareVibration()
    }

    private fun triggerHardwareVibration() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            if (vibrator?.hasVibrator() == true) {
                vibrator.vibrate(
                    VibrationEffect.createOneShot(
                        START_VIBRATION_DURATION_MS,
                        VibrationEffect.DEFAULT_AMPLITUDE
                    )
                )
            }
        } catch (_: SecurityException) {
            // Compose haptic event still fires as a fallback.
        }
    }

    private fun cleanupTempAudioFiles() {
        currentAudioFile?.takeIf { it.exists() }?.delete()
        currentAudioFile = null

        appContext.cacheDir
            ?.listFiles { file ->
                file.isFile &&
                    file.name.startsWith(TEMP_AUDIO_PREFIX) &&
                    file.name.endsWith(TEMP_AUDIO_SUFFIX)
            }
            ?.forEach { staleFile -> staleFile.delete() }
    }

    private companion object {
        const val TEMP_AUDIO_PREFIX = "voice_query_"
        const val TEMP_AUDIO_SUFFIX = ".m4a"
        const val START_VIBRATION_DURATION_MS = 45L
    }
}
