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
import com.onetouch.translator.data.AppSettings
import com.onetouch.translator.data.SettingsRepository
import com.onetouch.translator.data.SharedPreferencesStorage
import com.onetouch.translator.data.TranslationHistoryStore
import com.onetouch.translator.model.HybridModeRouter
import com.onetouch.translator.model.MlKitModelState
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.model.TranslationHistoryEntry
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.model.TravelPhrase
import com.onetouch.translator.model.TtsReadiness
import com.onetouch.translator.model.TtsSpeechRate
import com.onetouch.translator.model.VoicePipeline
import com.onetouch.translator.network.GeminiTranslatorClient
import com.onetouch.translator.network.NetworkConnectivityMonitor
import com.onetouch.translator.network.TranslationException
import com.onetouch.translator.offline.OnDeviceSpeechRecognizerManager
import com.onetouch.translator.offline.OnDeviceTranslationManager
import com.onetouch.translator.tts.VietnameseTtsManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

sealed interface TranslatorUiState {
    data object Idle : TranslatorUiState

    data class Listening(
        val amplitude: Float = 0f,
        val speechDetected: Boolean = false,
        val elapsedSeconds: Int = 0,
        val activePipeline: VoicePipeline = VoicePipeline.GEMINI_AUDIO_1HOP,
        val isAutoFallback: Boolean = false,
        val partialTranscript: String = ""
    ) : TranslatorUiState

    data class Translating(
        val engine: TranslationEngine = TranslationEngine.GEMINI,
        val previewText: String = ""
    ) : TranslatorUiState

    data class Result(
        val sourceText: String,
        val targetText: String,
        val direction: TranslationDirection,
        val engine: TranslationEngine,
        val isAutoFallback: Boolean = false
    ) : TranslatorUiState {
        val koreanText: String
            get() = if (direction == TranslationDirection.KO_TO_VI) sourceText else targetText

        val vietnameseText: String
            get() = if (direction == TranslationDirection.KO_TO_VI) targetText else sourceText
    }

    data class Error(
        val message: String,
        val kind: TranslationErrorKind,
        val canRetry: Boolean,
        val needsPermission: Boolean = false,
        val offerOnDeviceVoiceRetry: Boolean = false,
        val offerDirectTextInput: Boolean = true,
        val offerApiKeySettings: Boolean = false,
        val offerVoicePackSettings: Boolean = false,
        val offerModelDownloadSettings: Boolean = false,
        val fallbackHint: String? = null
    ) : TranslatorUiState
}

/**
 * Coordinates 0-click voice recording, hybrid Gemini/ML Kit routing and auto-fallback,
 * strict microphone mutual exclusion between MediaRecorder and SpeechRecognizer,
 * bidirectional TTS playback, persistent settings, and translation history.
 */
class TranslatorViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext

    private val settingsRepository = SettingsRepository(
        SharedPreferencesStorage(
            appContext.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)
        )
    )
    private val historyStore = TranslationHistoryStore(
        SharedPreferencesStorage(
            appContext.getSharedPreferences(TranslationHistoryStore.PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    private val networkMonitor = NetworkConnectivityMonitor(appContext)
    private val recorderManager = AudioRecorderManager(appContext, viewModelScope)
    private val speechRecognizerManager = OnDeviceSpeechRecognizerManager(appContext)
    private val onDeviceTranslator = OnDeviceTranslationManager()
    private val geminiClient = GeminiTranslatorClient(
        apiKeyProvider = { settingsRepository.resolveEffectiveApiKey() }
    )
    private val ttsManager = VietnameseTtsManager(appContext)

    private val _uiState = MutableStateFlow<TranslatorUiState>(TranslatorUiState.Idle)
    val uiState: StateFlow<TranslatorUiState> = _uiState.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsRepository.settings
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val isWifi: StateFlow<Boolean> = networkMonitor.isWifi
    val modelState: StateFlow<MlKitModelState> = onDeviceTranslator.modelState
    val ttsReadiness: StateFlow<TtsReadiness> = ttsManager.ttsReadiness
    val historyEntries: StateFlow<List<TranslationHistoryEntry>> = historyStore.entries
    val isSpeaking: StateFlow<Boolean> = ttsManager.isSpeaking

    private val _hapticEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val hapticEvents: SharedFlow<Unit> = _hapticEvents.asSharedFlow()

    private var currentAudioFile: File? = null
    private var currentAudioDirection: TranslationDirection = settingsRepository.settings.value.direction
    private var activeVoicePipeline: VoicePipeline = VoicePipeline.GEMINI_AUDIO_1HOP
    private var activeListeningDirection: TranslationDirection = settingsRepository.settings.value.direction
    private var activeListeningIsAutoFallback: Boolean = false
    private var translationJob: Job? = null
    private var elapsedTimerJob: Job? = null

    init {
        ttsManager.setSpeechRate(settingsRepository.settings.value.ttsSpeechRate)
        refreshExternalStatuses()
    }

    fun shouldAutoRecordOnLaunch(): Boolean = settings.value.autoRecordOnLaunch

    fun hasEffectiveApiKey(): Boolean = settingsRepository.resolveEffectiveApiKey().isNotBlank()

    fun effectiveApiKey(): String = settingsRepository.resolveEffectiveApiKey()

    fun refreshExternalStatuses() {
        networkMonitor.refresh()
        ttsManager.refreshVoiceStatus()
        viewModelScope.launch {
            if (onDeviceTranslator.modelState.value !is MlKitModelState.Downloading) {
                onDeviceTranslator.refreshModelStatus()
            }
        }
    }

    fun startNewRecording(forceRestart: Boolean = false, forceOnDeviceOnce: Boolean = false) {
        val currentState = _uiState.value
        if (!forceRestart && (currentState is TranslatorUiState.Listening || currentState is TranslatorUiState.Translating)) {
            return
        }

        stopAllActiveWork()
        networkMonitor.refresh()

        val currentSettings = settings.value
        val direction = currentSettings.direction
        val decision = if (forceOnDeviceOnce) {
            Triple(VoicePipeline.ON_DEVICE_STT_MLKIT, true, currentSettings.translationMode)
        } else {
            val route = HybridModeRouter.decideVoicePipeline(
                mode = currentSettings.translationMode,
                isOnline = isOnline.value,
                hasApiKey = hasEffectiveApiKey()
            )
            Triple(route.pipeline, route.isAutoFallback, currentSettings.translationMode)
        }

        activeVoicePipeline = decision.first
        activeListeningDirection = direction
        activeListeningIsAutoFallback = decision.second

        when (activeVoicePipeline) {
            VoicePipeline.GEMINI_AUDIO_1HOP -> startGeminiAudioRecording(direction, activeListeningIsAutoFallback)
            VoicePipeline.ON_DEVICE_STT_MLKIT -> startOnDeviceSpeechListening(direction, activeListeningIsAutoFallback)
        }
    }

    fun startOnDeviceFallbackRecording() {
        startNewRecording(forceRestart = true, forceOnDeviceOnce = true)
    }

    fun cancelListeningToIdle() {
        if (_uiState.value is TranslatorUiState.Listening) {
            stopMicCaptureOnly()
            _uiState.value = TranslatorUiState.Idle
        }
    }

    fun finishRecordingAndTranslate() {
        if (_uiState.value !is TranslatorUiState.Listening) {
            return
        }
        elapsedTimerJob?.cancel()
        elapsedTimerJob = null

        when (activeVoicePipeline) {
            VoicePipeline.GEMINI_AUDIO_1HOP -> {
                val recordedFile = recorderManager.stopRecording()
                handleRecordedFile(recordedFile, activeListeningDirection)
            }

            VoicePipeline.ON_DEVICE_STT_MLKIT -> {
                speechRecognizerManager.stopListening(
                    onFallbackResult = { text ->
                        translateRecognizedSpeechOnDevice(
                            recognizedText = text,
                            direction = activeListeningDirection,
                            isAutoFallback = activeListeningIsAutoFallback
                        )
                    },
                    onFallbackEmpty = { exception ->
                        _uiState.value = mapOnDeviceError(exception)
                    }
                )
            }
        }
    }

    fun retryLastTranslation() {
        val file = currentAudioFile
        if (file == null || !file.exists() || file.length() == 0L) {
            _uiState.value = TranslatorUiState.Error(
                message = "재전송할 녹음 파일이 없습니다. 새로 녹음하거나 직접 입력해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION,
                canRetry = false,
                offerOnDeviceVoiceRetry = true,
                offerDirectTextInput = true
            )
            return
        }
        translateAudioFile(file, currentAudioDirection)
    }

    fun translateDirectText(inputText: String) {
        val cleaned = inputText.trim()
        if (cleaned.isEmpty()) return

        stopAllActiveWork()
        networkMonitor.refresh()

        val currentSettings = settings.value
        val direction = currentSettings.direction
        val decision = HybridModeRouter.decideTextPipeline(
            mode = currentSettings.translationMode,
            isOnline = isOnline.value,
            hasApiKey = hasEffectiveApiKey()
        )

        _uiState.value = TranslatorUiState.Translating(
            engine = decision.primaryEngine,
            previewText = cleaned
        )

        translationJob = viewModelScope.launch {
            try {
                when (decision.primaryEngine) {
                    TranslationEngine.GEMINI -> {
                        try {
                            val result = geminiClient.translateText(cleaned, direction)
                            val source = direction.extractSourceText(result.ko, result.vi).ifBlank { cleaned }
                            val target = direction.extractTargetText(result.ko, result.vi)
                            publishResult(
                                sourceText = source,
                                targetText = target,
                                direction = direction,
                                engine = TranslationEngine.GEMINI,
                                isAutoFallback = false
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: TranslationException) {
                            if (decision.allowOnDeviceFallback &&
                                HybridModeRouter.shouldFallbackTextToOnDevice(currentSettings.translationMode, e.kind)
                            ) {
                                _uiState.value = TranslatorUiState.Translating(
                                    engine = TranslationEngine.ON_DEVICE,
                                    previewText = cleaned
                                )
                                val offlineResult = onDeviceTranslator.translate(cleaned, direction)
                                publishResult(
                                    sourceText = direction.extractSourceText(offlineResult.ko, offlineResult.vi)
                                        .ifBlank { cleaned },
                                    targetText = direction.extractTargetText(offlineResult.ko, offlineResult.vi),
                                    direction = direction,
                                    engine = TranslationEngine.ON_DEVICE,
                                    isAutoFallback = true
                                )
                            } else {
                                _uiState.value = TranslatorUiState.Error(
                                    message = e.message ?: "텍스트 번역에 실패했습니다.",
                                    kind = e.kind,
                                    canRetry = false,
                                    offerOnDeviceVoiceRetry = true,
                                    offerDirectTextInput = true,
                                    offerApiKeySettings = e.kind == TranslationErrorKind.MISSING_API_KEY ||
                                        e.kind == TranslationErrorKind.AUTH_ERROR
                                )
                            }
                        }
                    }

                    TranslationEngine.ON_DEVICE,
                    TranslationEngine.PHRASEBOOK -> {
                        val offlineResult = onDeviceTranslator.translate(cleaned, direction)
                        publishResult(
                            sourceText = direction.extractSourceText(offlineResult.ko, offlineResult.vi)
                                .ifBlank { cleaned },
                            targetText = direction.extractTargetText(offlineResult.ko, offlineResult.vi),
                            direction = direction,
                            engine = TranslationEngine.ON_DEVICE,
                            isAutoFallback = currentSettings.translationMode == TranslationMode.AUTO
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TranslationException) {
                _uiState.value = mapOnDeviceError(e)
            } catch (e: Exception) {
                _uiState.value = TranslatorUiState.Error(
                    message = e.message ?: "번역 중 오류가 발생했습니다.",
                    kind = TranslationErrorKind.NETWORK_IO,
                    canRetry = false,
                    offerOnDeviceVoiceRetry = true,
                    offerDirectTextInput = true
                )
            }
        }
    }

    fun selectPhrase(phrase: TravelPhrase) {
        stopAllActiveWork()
        publishResult(
            sourceText = phrase.korean,
            targetText = phrase.vietnamese,
            direction = TranslationDirection.KO_TO_VI,
            engine = TranslationEngine.PHRASEBOOK,
            isAutoFallback = false
        )
    }

    fun showHistoryEntry(entry: TranslationHistoryEntry) {
        stopAllActiveWork()
        _uiState.value = TranslatorUiState.Result(
            sourceText = entry.sourceText,
            targetText = entry.targetText,
            direction = entry.direction,
            engine = entry.engine,
            isAutoFallback = false
        )
        ttsManager.speak(entry.targetText, entry.direction.targetCode)
    }

    fun speakHistoryEntry(entry: TranslationHistoryEntry) {
        ttsManager.speak(entry.targetText, entry.direction.targetCode)
    }

    fun deleteHistoryEntry(id: String) {
        historyStore.deleteById(id)
    }

    fun clearHistory() {
        historyStore.clearAll()
    }

    fun replayTts() {
        val currentState = _uiState.value
        if (currentState is TranslatorUiState.Result) {
            ttsManager.speak(currentState.targetText, currentState.direction.targetCode)
        }
    }

    fun toggleDirection() {
        val next = settingsRepository.toggleDirection()
        if (_uiState.value is TranslatorUiState.Listening) {
            activeListeningDirection = next
            startNewRecording(forceRestart = true)
        }
    }

    fun saveApiKey(apiKey: String) {
        settingsRepository.setCustomApiKey(apiKey)
    }

    fun clearApiKey() {
        settingsRepository.clearCustomApiKey()
    }

    fun setTranslationMode(mode: TranslationMode) {
        settingsRepository.setTranslationMode(mode)
    }

    fun setAutoRecordOnLaunch(enabled: Boolean) {
        settingsRepository.setAutoRecordOnLaunch(enabled)
    }

    fun setTtsSpeechRate(rate: TtsSpeechRate) {
        settingsRepository.setTtsSpeechRate(rate)
        ttsManager.setSpeechRate(rate)
    }

    fun downloadOfflineModels(requireWifi: Boolean = true) {
        if (onDeviceTranslator.modelState.value is MlKitModelState.Downloading) return
        viewModelScope.launch {
            onDeviceTranslator.downloadModels(requireWifi = requireWifi)
        }
    }

    fun deleteOfflineModels() {
        viewModelScope.launch {
            onDeviceTranslator.deleteModels()
        }
    }

    fun onPermissionDenied() {
        stopMicCaptureOnly()
        _uiState.value = TranslatorUiState.Error(
            message = "마이크 권한이 필요합니다. 권한을 허용하거나 텍스트 직접 입력·회화집을 이용해 주세요.",
            kind = TranslationErrorKind.PERMISSION_DENIED,
            canRetry = false,
            needsPermission = true,
            offerDirectTextInput = true
        )
    }

    fun onAppBackgrounded() {
        ttsManager.stop()
        if (_uiState.value is TranslatorUiState.Listening) {
            stopMicCaptureOnly()
            cleanupTempAudioFiles()
            _uiState.value = TranslatorUiState.Error(
                message = "녹음이 중단되었습니다. 화면을 탭해 다시 녹음해 주세요.",
                kind = TranslationErrorKind.MIC_ERROR,
                canRetry = false,
                offerOnDeviceVoiceRetry = true,
                offerDirectTextInput = true
            )
        }
    }

    override fun onCleared() {
        translationJob?.cancel()
        elapsedTimerJob?.cancel()
        recorderManager.cancelRecording()
        speechRecognizerManager.cancelAndDestroy()
        ttsManager.shutdown()
        networkMonitor.unregister()
        onDeviceTranslator.close()
        cleanupTempAudioFiles()
        super.onCleared()
    }

    private fun startGeminiAudioRecording(
        direction: TranslationDirection,
        isAutoFallback: Boolean
    ) {
        cleanupTempAudioFiles()
        val outputFile = File(
            appContext.cacheDir,
            "$TEMP_AUDIO_PREFIX${System.currentTimeMillis()}$TEMP_AUDIO_SUFFIX"
        )
        currentAudioFile = outputFile
        currentAudioDirection = direction

        var startFailed = false
        recorderManager.startRecording(
            targetFile = outputFile,
            onAmplitudeChanged = { level, speechDetected ->
                val current = _uiState.value
                if (current is TranslatorUiState.Listening) {
                    _uiState.value = current.copy(
                        amplitude = level,
                        speechDetected = speechDetected
                    )
                }
            },
            onAutoStop = { recordedFile ->
                elapsedTimerJob?.cancel()
                elapsedTimerJob = null
                handleRecordedFile(recordedFile, direction)
            },
            onNoSpeechDetected = {
                elapsedTimerJob?.cancel()
                elapsedTimerJob = null
                currentAudioFile = null
                _uiState.value = TranslatorUiState.Error(
                    message = "음성이 감지되지 않았습니다. 다시 눌러 말씀하거나 텍스트 직접 입력을 이용해 주세요.",
                    kind = TranslationErrorKind.STT_NO_SPEECH,
                    canRetry = false,
                    offerOnDeviceVoiceRetry = true,
                    offerDirectTextInput = true
                )
            },
            onError = {
                startFailed = true
                elapsedTimerJob?.cancel()
                elapsedTimerJob = null
                currentAudioFile = null
                _uiState.value = TranslatorUiState.Error(
                    message = "마이크 녹음을 시작할 수 없습니다. 권한과 다른 앱 사용 여부를 확인해 주세요.",
                    kind = TranslationErrorKind.MIC_ERROR,
                    canRetry = false,
                    offerDirectTextInput = true
                )
            }
        )

        if (!startFailed) {
            _uiState.value = TranslatorUiState.Listening(
                activePipeline = VoicePipeline.GEMINI_AUDIO_1HOP,
                isAutoFallback = isAutoFallback
            )
            startElapsedTimer()
            emitStartHaptic()
        }
    }

    private fun startOnDeviceSpeechListening(
        direction: TranslationDirection,
        isAutoFallback: Boolean
    ) {
        _uiState.value = TranslatorUiState.Listening(
            activePipeline = VoicePipeline.ON_DEVICE_STT_MLKIT,
            isAutoFallback = isAutoFallback
        )
        startElapsedTimer()
        emitStartHaptic()

        speechRecognizerManager.startListening(
            direction = direction,
            isOnline = isOnline.value,
            onAmplitudeChanged = { level, speechDetected ->
                val current = _uiState.value
                if (current is TranslatorUiState.Listening) {
                    _uiState.value = current.copy(
                        amplitude = level,
                        speechDetected = speechDetected
                    )
                }
            },
            onPartialText = { partial ->
                val current = _uiState.value
                if (current is TranslatorUiState.Listening) {
                    _uiState.value = current.copy(
                        speechDetected = true,
                        partialTranscript = partial
                    )
                }
            },
            onResult = { recognizedText ->
                elapsedTimerJob?.cancel()
                elapsedTimerJob = null
                translateRecognizedSpeechOnDevice(
                    recognizedText = recognizedText,
                    direction = direction,
                    isAutoFallback = isAutoFallback
                )
            },
            onError = { exception ->
                elapsedTimerJob?.cancel()
                elapsedTimerJob = null
                _uiState.value = mapOnDeviceError(exception)
            }
        )
    }

    private fun translateRecognizedSpeechOnDevice(
        recognizedText: String,
        direction: TranslationDirection,
        isAutoFallback: Boolean
    ) {
        val cleaned = recognizedText.trim()
        if (cleaned.isEmpty()) {
            _uiState.value = TranslatorUiState.Error(
                message = "음성을 인식하지 못했습니다. 다시 말씀하거나 텍스트 직접 입력을 이용해 주세요.",
                kind = TranslationErrorKind.STT_NO_SPEECH,
                canRetry = false,
                offerOnDeviceVoiceRetry = true,
                offerDirectTextInput = true
            )
            return
        }

        translationJob?.cancel()
        _uiState.value = TranslatorUiState.Translating(
            engine = TranslationEngine.ON_DEVICE,
            previewText = cleaned
        )

        translationJob = viewModelScope.launch {
            try {
                val result = onDeviceTranslator.translate(cleaned, direction)
                publishResult(
                    sourceText = direction.extractSourceText(result.ko, result.vi).ifBlank { cleaned },
                    targetText = direction.extractTargetText(result.ko, result.vi),
                    direction = direction,
                    engine = TranslationEngine.ON_DEVICE,
                    isAutoFallback = isAutoFallback
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: TranslationException) {
                _uiState.value = mapOnDeviceError(e)
            } catch (e: Exception) {
                _uiState.value = TranslatorUiState.Error(
                    message = e.message ?: "온디바이스 번역에 실패했습니다.",
                    kind = TranslationErrorKind.NETWORK_IO,
                    canRetry = false,
                    offerDirectTextInput = true
                )
            }
        }
    }

    private fun handleRecordedFile(
        recordedFile: File?,
        direction: TranslationDirection
    ) {
        if (recordedFile == null) {
            currentAudioFile = null
            _uiState.value = TranslatorUiState.Error(
                message = "녹음이 너무 짧습니다. 다시 말씀하거나 텍스트 직접 입력을 이용해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION,
                canRetry = false,
                offerOnDeviceVoiceRetry = true,
                offerDirectTextInput = true
            )
            return
        }

        currentAudioFile = recordedFile
        currentAudioDirection = direction
        translateAudioFile(recordedFile, direction)
    }

    private fun translateAudioFile(file: File, direction: TranslationDirection) {
        translationJob?.cancel()
        _uiState.value = TranslatorUiState.Translating(engine = TranslationEngine.GEMINI)

        translationJob = viewModelScope.launch {
            try {
                val result = geminiClient.translateAudio(file, direction)
                val source = direction.extractSourceText(result.ko, result.vi)
                val target = direction.extractTargetText(result.ko, result.vi)
                publishResult(
                    sourceText = source,
                    targetText = target,
                    direction = direction,
                    engine = TranslationEngine.GEMINI,
                    isAutoFallback = false
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: TranslationException) {
                // Keep the `.m4a` file intact so the user can retry immediately without re-recording.
                val hasSavedAudio = file.exists() && file.length() > 0L
                val advice = HybridModeRouter.buildAudioFailureAdvice(
                    mode = settings.value.translationMode,
                    errorKind = e.kind,
                    hasSavedAudioFile = hasSavedAudio
                )
                _uiState.value = TranslatorUiState.Error(
                    message = e.message ?: "네트워크 오류가 발생했습니다. '재전송'을 눌러 주세요.",
                    kind = e.kind,
                    canRetry = advice.canRetrySavedAudio,
                    offerOnDeviceVoiceRetry = advice.offerOnDeviceVoiceRetry,
                    offerDirectTextInput = advice.offerDirectTextInput,
                    offerApiKeySettings = advice.offerApiKeySettings,
                    fallbackHint = advice.bannerHint
                )
            } catch (e: Exception) {
                val hasSavedAudio = file.exists() && file.length() > 0L
                val advice = HybridModeRouter.buildAudioFailureAdvice(
                    mode = settings.value.translationMode,
                    errorKind = TranslationErrorKind.NETWORK_IO,
                    hasSavedAudioFile = hasSavedAudio
                )
                _uiState.value = TranslatorUiState.Error(
                    message = e.message ?: "네트워크 오류가 발생했습니다. '재전송'을 눌러 주세요.",
                    kind = TranslationErrorKind.NETWORK_IO,
                    canRetry = advice.canRetrySavedAudio,
                    offerOnDeviceVoiceRetry = advice.offerOnDeviceVoiceRetry,
                    offerDirectTextInput = advice.offerDirectTextInput,
                    fallbackHint = advice.bannerHint
                )
            }
        }
    }

    private fun publishResult(
        sourceText: String,
        targetText: String,
        direction: TranslationDirection,
        engine: TranslationEngine,
        isAutoFallback: Boolean
    ) {
        _uiState.value = TranslatorUiState.Result(
            sourceText = sourceText,
            targetText = targetText,
            direction = direction,
            engine = engine,
            isAutoFallback = isAutoFallback
        )
        historyStore.add(
            sourceText = sourceText,
            targetText = targetText,
            direction = direction,
            engine = engine
        )
        ttsManager.speak(targetText, direction.targetCode)
    }

    private fun mapOnDeviceError(exception: TranslationException): TranslatorUiState.Error {
        return TranslatorUiState.Error(
            message = exception.message ?: "온디바이스 처리 중 오류가 발생했습니다.",
            kind = exception.kind,
            canRetry = false,
            needsPermission = exception.kind == TranslationErrorKind.PERMISSION_DENIED,
            offerOnDeviceVoiceRetry = exception.kind != TranslationErrorKind.MODEL_NOT_DOWNLOADED,
            offerDirectTextInput = true,
            offerVoicePackSettings = exception.kind == TranslationErrorKind.STT_VOICE_PACK_MISSING,
            offerModelDownloadSettings = exception.kind == TranslationErrorKind.MODEL_NOT_DOWNLOADED
        )
    }

    private fun startElapsedTimer() {
        elapsedTimerJob?.cancel()
        elapsedTimerJob = viewModelScope.launch {
            var seconds = 0
            while (isActive) {
                delay(1_000L)
                seconds += 1
                val current = _uiState.value
                if (current is TranslatorUiState.Listening) {
                    _uiState.value = current.copy(elapsedSeconds = seconds)
                } else {
                    break
                }
            }
        }
    }

    private fun stopAllActiveWork() {
        translationJob?.cancel()
        translationJob = null
        ttsManager.stop()
        stopMicCaptureOnly()
    }

    private fun stopMicCaptureOnly() {
        elapsedTimerJob?.cancel()
        elapsedTimerJob = null
        speechRecognizerManager.cancelAndDestroy()
        recorderManager.cancelRecording()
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
