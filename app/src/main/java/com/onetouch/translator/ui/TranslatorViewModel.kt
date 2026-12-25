package com.onetouch.translator.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onetouch.translator.data.AppSettings
import com.onetouch.translator.data.SettingsRepository
import com.onetouch.translator.data.SharedPreferencesStorage
import com.onetouch.translator.data.TranslationCache
import com.onetouch.translator.data.TranslationHistoryStore
import com.onetouch.translator.model.GeminiModel
import com.onetouch.translator.model.HybridModeRouter
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.model.TranslationHistoryEntry
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.model.TravelPhrase
import com.onetouch.translator.model.TtsReadiness
import com.onetouch.translator.model.TtsSpeechRate
import com.onetouch.translator.model.VisionPipeline
import com.onetouch.translator.model.VoicePipeline
import com.onetouch.translator.network.NetworkConnectivityMonitor
import com.onetouch.translator.network.TranslationException
import com.onetouch.translator.network.UpstageSolarTranslatorClient
import com.onetouch.translator.offline.OnDeviceSpeechRecognizerManager
import com.onetouch.translator.tts.VietnameseTtsManager
import com.onetouch.translator.vision.GemmaRuntimeRepository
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

sealed interface TranslatorUiState {
    data object Idle : TranslatorUiState

    data class Listening(
        val amplitude: Float = 0f,
        val speechDetected: Boolean = false,
        val elapsedSeconds: Int = 0,
        val activePipeline: VoicePipeline = VoicePipeline.SOLAR_CLOUD_STT,
        val preferOfflineStt: Boolean = false,
        val isAutoFallback: Boolean = false,
        val partialTranscript: String = ""
    ) : TranslatorUiState

    data class Translating(
        val engine: TranslationEngine = TranslationEngine.SOLAR,
        val solarModel: SolarModel = SolarModel.SOLAR_MINI_4_5,
        val previewText: String = ""
    ) : TranslatorUiState

    data class Result(
        val sourceText: String,
        val targetText: String,
        val direction: TranslationDirection,
        val engine: TranslationEngine,
        val solarModelLabel: String? = null,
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
        val recognizedPreview: String? = null,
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
 * Coordinates 0-click voice recognition (Android SpeechRecognizer), hybrid Upstage Solar /
 * Gemma 4 E4B on-device routing with zero-respeak auto-fallback, bidirectional TTS playback,
 * persistent settings, and translation history.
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

    private val translationCache = TranslationCache(
        SharedPreferencesStorage(
            appContext.getSharedPreferences(TranslationCache.PREFS_NAME, Context.MODE_PRIVATE)
        )
    )

    private val networkMonitor = NetworkConnectivityMonitor(appContext)
    private val speechRecognizerManager = OnDeviceSpeechRecognizerManager(appContext)
    private val gemmaRuntime = GemmaRuntimeRepository.getInstance(appContext)
    private val solarClient = UpstageSolarTranslatorClient(
        apiKeyProvider = { settingsRepository.resolveEffectiveApiKey() },
        modelProvider = { settingsRepository.settings.value.solarModel }
    )
    private val ttsManager = VietnameseTtsManager(appContext)

    private val _uiState = MutableStateFlow<TranslatorUiState>(TranslatorUiState.Idle)
    val uiState: StateFlow<TranslatorUiState> = _uiState.asStateFlow()

    val settings: StateFlow<AppSettings> = settingsRepository.settings
    val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    val isWifi: StateFlow<Boolean> = networkMonitor.isWifi
    val ttsReadiness: StateFlow<TtsReadiness> = ttsManager.ttsReadiness
    val historyEntries: StateFlow<List<TranslationHistoryEntry>> = historyStore.entries
    val isSpeaking: StateFlow<Boolean> = ttsManager.isSpeaking

    private val _hapticEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val hapticEvents: SharedFlow<Unit> = _hapticEvents.asSharedFlow()

    private var lastRecognizedText: String? = null
    private var lastRecognizedDirection: TranslationDirection = settingsRepository.settings.value.direction
    private var activeListeningDirection: TranslationDirection = settingsRepository.settings.value.direction
    private var activeListeningForceOnDevice: Boolean = false
    private var activeListeningIsAutoFallback: Boolean = false
    private var translationJob: Job? = null
    private var elapsedTimerJob: Job? = null

    init {
        ttsManager.setSpeechRate(settingsRepository.settings.value.ttsSpeechRate)
        refreshExternalStatuses()

        // Pre-warm the expensive parts in the background so the first request is fast:
        // 1) TCP/TLS to Upstage whenever we (re)gain connectivity,
        // 2) the multi-GB Gemma engine (native init can take 10-30 s) shortly after launch.
        viewModelScope.launch {
            networkMonitor.isOnline.collect { online ->
                if (online) solarClient.warmUpConnection()
            }
        }
        if (settingsRepository.settings.value.preloadGemmaOnLaunch) {
            viewModelScope.launch {
                delay(GEMMA_PRELOAD_DELAY_MS)
                gemmaRuntime.preloadModelSilently()
            }
        }
    }

    fun shouldAutoRecordOnLaunch(): Boolean = settings.value.autoRecordOnLaunch

    fun hasEffectiveApiKey(): Boolean = settingsRepository.resolveEffectiveApiKey().isNotBlank()

    fun effectiveApiKey(): String = settingsRepository.resolveEffectiveApiKey()

    fun hasEffectiveGeminiApiKey(): Boolean = settingsRepository.resolveEffectiveGeminiApiKey().isNotBlank()

    fun effectiveGeminiApiKey(): String = settingsRepository.resolveEffectiveGeminiApiKey()

    fun refreshExternalStatuses() {
        networkMonitor.refresh()
        ttsManager.refreshVoiceStatus()
        gemmaRuntime.refreshModelStatus()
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
        val route = if (forceOnDeviceOnce) {
            null
        } else {
            HybridModeRouter.decideVoicePipeline(
                mode = currentSettings.translationMode,
                isOnline = isOnline.value,
                hasApiKey = hasEffectiveApiKey()
            )
        }

        val pipeline = route?.pipeline ?: VoicePipeline.ON_DEVICE_STT_GEMMA
        val preferOfflineStt = route?.preferOfflineStt ?: true
        val isAutoFallback = route?.isAutoFallback ?: true

        activeListeningDirection = direction
        activeListeningForceOnDevice = forceOnDeviceOnce
        activeListeningIsAutoFallback = isAutoFallback

        _uiState.value = TranslatorUiState.Listening(
            activePipeline = pipeline,
            preferOfflineStt = preferOfflineStt,
            isAutoFallback = isAutoFallback
        )
        startElapsedTimer()
        emitStartHaptic()

        speechRecognizerManager.startListening(
            direction = direction,
            isOnline = isOnline.value,
            preferOffline = preferOfflineStt,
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
                handleRecognizedSpeech(
                    recognizedText = recognizedText,
                    direction = direction,
                    forceOnDevice = forceOnDeviceOnce,
                    initialAutoFallback = isAutoFallback
                )
            },
            onError = { exception ->
                elapsedTimerJob?.cancel()
                elapsedTimerJob = null
                _uiState.value = mapOnDeviceError(exception, preservedText = null)
            }
        )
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

        speechRecognizerManager.stopListening(
            onFallbackResult = { text ->
                handleRecognizedSpeech(
                    recognizedText = text,
                    direction = activeListeningDirection,
                    forceOnDevice = activeListeningForceOnDevice,
                    initialAutoFallback = activeListeningIsAutoFallback
                )
            },
            onFallbackEmpty = { exception ->
                _uiState.value = mapOnDeviceError(exception, preservedText = null)
            }
        )
    }

    fun retryLastTranslation() {
        val text = lastRecognizedText
        if (text.isNullOrBlank()) {
            _uiState.value = TranslatorUiState.Error(
                message = "재전송할 음성 텍스트가 없습니다. 다시 말씀하거나 직접 입력해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION,
                canRetry = false,
                offerOnDeviceVoiceRetry = true,
                offerDirectTextInput = true
            )
            return
        }
        networkMonitor.refresh()
        translateTextInternal(
            inputText = text,
            direction = lastRecognizedDirection,
            forceOnDevice = false,
            initialAutoFallback = false
        )
    }

    fun translateDirectText(inputText: String) {
        val cleaned = inputText.trim()
        if (cleaned.isEmpty()) return

        stopAllActiveWork()
        networkMonitor.refresh()

        val direction = settings.value.direction
        lastRecognizedText = cleaned
        lastRecognizedDirection = direction
        translateTextInternal(
            inputText = cleaned,
            direction = direction,
            forceOnDevice = false,
            initialAutoFallback = false
        )
    }

    fun translateTextWithDirection(
        inputText: String,
        direction: TranslationDirection
    ) {
        val cleaned = inputText.trim()
        if (cleaned.isEmpty()) return

        stopAllActiveWork()
        networkMonitor.refresh()
        settingsRepository.setDirection(direction)

        lastRecognizedText = cleaned
        lastRecognizedDirection = direction
        translateTextInternal(
            inputText = cleaned,
            direction = direction,
            forceOnDevice = false,
            initialAutoFallback = false
        )
    }

    fun selectPhrase(phrase: TravelPhrase) {
        stopAllActiveWork()
        lastRecognizedText = null
        publishResult(
            sourceText = phrase.korean,
            targetText = phrase.vietnamese,
            direction = TranslationDirection.KO_TO_VI,
            engine = TranslationEngine.PHRASEBOOK,
            solarModelLabel = null,
            isAutoFallback = false
        )
    }

    fun speakPhrase(phrase: TravelPhrase) {
        ttsManager.speak(phrase.vietnamese, TranslationDirection.KO_TO_VI.targetCode)
    }

    fun showHistoryEntry(entry: TranslationHistoryEntry) {
        stopAllActiveWork()
        _uiState.value = TranslatorUiState.Result(
            sourceText = entry.sourceText,
            targetText = entry.targetText,
            direction = entry.direction,
            engine = entry.engine,
            solarModelLabel = null,
            isAutoFallback = false
        )
        if (settings.value.autoPlayTts) {
            ttsManager.speak(entry.targetText, entry.direction.targetCode)
        }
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

    fun toggleTtsPlayback() {
        if (ttsManager.isSpeaking.value) {
            ttsManager.stop()
            return
        }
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

    fun saveGeminiApiKey(apiKey: String) {
        settingsRepository.setGeminiApiKey(apiKey)
    }

    fun clearGeminiApiKey() {
        settingsRepository.clearGeminiApiKey()
    }

    fun setKrwPer1000Vnd(rate: Double) {
        settingsRepository.setKrwPer1000Vnd(rate)
    }

    fun speakVietnameseText(text: String) {
        val cleaned = text.trim()
        if (cleaned.isNotEmpty()) {
            ttsManager.speak(cleaned, TranslationDirection.KO_TO_VI.targetCode)
        }
    }

    fun setSolarModel(model: SolarModel) {
        settingsRepository.setSolarModel(model)
    }

    fun setGeminiModel(model: GeminiModel) {
        settingsRepository.setGeminiModel(model)
    }

    fun setVisionPipeline(pipeline: VisionPipeline) {
        settingsRepository.setVisionPipeline(pipeline)
    }

    fun setOcrPostProcessor(processor: com.onetouch.translator.model.OcrPostProcessor) {
        settingsRepository.setOcrPostProcessor(processor)
    }

    fun setPreloadGemmaOnLaunch(enabled: Boolean) {
        settingsRepository.setPreloadGemmaOnLaunch(enabled)
        if (enabled) gemmaRuntime.preloadModelSilently()
    }

    fun clearTranslationCache() {
        translationCache.clear()
    }

    fun setTranslationMode(mode: TranslationMode) {
        settingsRepository.setTranslationMode(mode)
    }

    fun setAutoRecordOnLaunch(enabled: Boolean) {
        settingsRepository.setAutoRecordOnLaunch(enabled)
    }

    fun setAutoPlayTts(enabled: Boolean) {
        settingsRepository.setAutoPlayTts(enabled)
        if (!enabled) {
            ttsManager.stop()
        }
    }

    fun setTtsSpeechRate(rate: TtsSpeechRate) {
        settingsRepository.setTtsSpeechRate(rate)
        ttsManager.setSpeechRate(rate)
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
            _uiState.value = TranslatorUiState.Error(
                message = "녹음이 중단되었습니다. 화면을 탭해 다시 말씀해 주세요.",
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
        speechRecognizerManager.cancelAndDestroy()
        ttsManager.shutdown()
        networkMonitor.unregister()
        super.onCleared()
    }

    private fun handleRecognizedSpeech(
        recognizedText: String,
        direction: TranslationDirection,
        forceOnDevice: Boolean,
        initialAutoFallback: Boolean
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

        lastRecognizedText = cleaned
        lastRecognizedDirection = direction
        translateTextInternal(
            inputText = cleaned,
            direction = direction,
            forceOnDevice = forceOnDevice,
            initialAutoFallback = initialAutoFallback
        )
    }

    private fun translateTextInternal(
        inputText: String,
        direction: TranslationDirection,
        forceOnDevice: Boolean,
        initialAutoFallback: Boolean
    ) {
        val cleaned = inputText.trim()
        if (cleaned.isEmpty()) return

        translationJob?.cancel()
        val currentSettings = settings.value
        val selectedModel = currentSettings.solarModel
        val decision = if (forceOnDevice) {
            null
        } else {
            HybridModeRouter.decideTextPipeline(
                mode = currentSettings.translationMode,
                isOnline = isOnline.value,
                hasApiKey = hasEffectiveApiKey()
            )
        }
        val primaryEngine = decision?.primaryEngine ?: TranslationEngine.ON_DEVICE
        val allowOnDeviceFallback = decision?.allowOnDeviceFallback ?: false

        // Instant path: phrasebook / previously translated sentence (< 1 ms). An on-device result
        // is not reused when Solar is available, so cloud quality can replace it.
        val cached = translationCache.get(cleaned, direction)
        if (cached != null &&
            !(primaryEngine == TranslationEngine.SOLAR && cached.engine == TranslationEngine.ON_DEVICE)
        ) {
            publishResult(
                sourceText = cached.sourceText.ifBlank { cleaned },
                targetText = cached.targetText,
                direction = direction,
                engine = cached.engine,
                solarModelLabel = listOfNotNull(cached.engineLabel, "즉시 응답").joinToString(" · "),
                isAutoFallback = false,
                cacheable = false
            )
            return
        }

        _uiState.value = TranslatorUiState.Translating(
            engine = primaryEngine,
            solarModel = selectedModel,
            previewText = cleaned
        )

        translationJob = viewModelScope.launch {
            try {
                when (primaryEngine) {
                    TranslationEngine.SOLAR -> {
                        try {
                            val result = solarClient.translateText(cleaned, direction)
                            val source = direction.extractSourceText(result.ko, result.vi).ifBlank { cleaned }
                            val target = direction.extractTargetText(result.ko, result.vi)
                            publishResult(
                                sourceText = source,
                                targetText = target,
                                direction = direction,
                                engine = TranslationEngine.SOLAR,
                                solarModelLabel = selectedModel.shortBadge,
                                isAutoFallback = false
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: TranslationException) {
                            if (allowOnDeviceFallback &&
                                HybridModeRouter.shouldFallbackTextToOnDevice(currentSettings.translationMode, e.kind)
                            ) {
                                try {
                                    _uiState.value = TranslatorUiState.Translating(
                                        engine = TranslationEngine.ON_DEVICE,
                                        solarModel = selectedModel,
                                        previewText = cleaned
                                    )
                                    val (offlineResult, backend) = gemmaRuntime.translateTextOnDevice(cleaned, direction)
                                    publishResult(
                                        sourceText = direction.extractSourceText(offlineResult.ko, offlineResult.vi)
                                            .ifBlank { cleaned },
                                        targetText = direction.extractTargetText(offlineResult.ko, offlineResult.vi),
                                        direction = direction,
                                        engine = TranslationEngine.ON_DEVICE,
                                        solarModelLabel = backend.badgeLabel,
                                        isAutoFallback = true
                                    )
                                } catch (offlineErr: CancellationException) {
                                    throw offlineErr
                                } catch (offlineErr: TranslationException) {
                                    val advice = HybridModeRouter.buildCloudFailureAdvice(
                                        mode = currentSettings.translationMode,
                                        errorKind = e.kind,
                                        hasRecognizedText = true,
                                        fallbackModelMissing = offlineErr.kind == TranslationErrorKind.MODEL_NOT_DOWNLOADED
                                    )
                                    _uiState.value = TranslatorUiState.Error(
                                        message = e.message ?: "Upstage Solar 번역에 실패했습니다.",
                                        kind = e.kind,
                                        canRetry = advice.canRetryRecognizedText,
                                        recognizedPreview = cleaned,
                                        offerOnDeviceVoiceRetry = advice.offerOnDeviceVoiceRetry,
                                        offerDirectTextInput = advice.offerDirectTextInput,
                                        offerApiKeySettings = advice.offerApiKeySettings,
                                        offerModelDownloadSettings = advice.offerModelDownloadSettings,
                                        fallbackHint = advice.bannerHint
                                    )
                                }
                            } else {
                                val advice = HybridModeRouter.buildCloudFailureAdvice(
                                    mode = currentSettings.translationMode,
                                    errorKind = e.kind,
                                    hasRecognizedText = true
                                )
                                _uiState.value = TranslatorUiState.Error(
                                    message = e.message ?: "Upstage Solar 번역에 실패했습니다.",
                                    kind = e.kind,
                                    canRetry = advice.canRetryRecognizedText,
                                    recognizedPreview = cleaned,
                                    offerOnDeviceVoiceRetry = advice.offerOnDeviceVoiceRetry,
                                    offerDirectTextInput = advice.offerDirectTextInput,
                                    offerApiKeySettings = advice.offerApiKeySettings,
                                    fallbackHint = advice.bannerHint
                                )
                            }
                        }
                    }

                    TranslationEngine.ON_DEVICE,
                    TranslationEngine.PHRASEBOOK -> {
                        val (offlineResult, backend) = gemmaRuntime.translateTextOnDevice(cleaned, direction)
                        publishResult(
                            sourceText = direction.extractSourceText(offlineResult.ko, offlineResult.vi)
                                .ifBlank { cleaned },
                            targetText = direction.extractTargetText(offlineResult.ko, offlineResult.vi),
                            direction = direction,
                            engine = TranslationEngine.ON_DEVICE,
                            solarModelLabel = backend.badgeLabel,
                            isAutoFallback = initialAutoFallback || currentSettings.translationMode == TranslationMode.AUTO
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: TranslationException) {
                _uiState.value = mapOnDeviceError(e, preservedText = cleaned)
            } catch (e: Exception) {
                _uiState.value = TranslatorUiState.Error(
                    message = e.message ?: "번역 중 오류가 발생했습니다.",
                    kind = TranslationErrorKind.NETWORK_IO,
                    canRetry = true,
                    recognizedPreview = cleaned,
                    offerOnDeviceVoiceRetry = true,
                    offerDirectTextInput = true
                )
            }
        }
    }

    private fun publishResult(
        sourceText: String,
        targetText: String,
        direction: TranslationDirection,
        engine: TranslationEngine,
        solarModelLabel: String?,
        isAutoFallback: Boolean,
        cacheable: Boolean = true
    ) {
        if (cacheable && engine != TranslationEngine.PHRASEBOOK) {
            translationCache.put(
                sourceText = sourceText,
                targetText = targetText,
                direction = direction,
                engine = engine,
                engineLabel = solarModelLabel
            )
        }
        _uiState.value = TranslatorUiState.Result(
            sourceText = sourceText,
            targetText = targetText,
            direction = direction,
            engine = engine,
            solarModelLabel = solarModelLabel,
            isAutoFallback = isAutoFallback
        )
        historyStore.add(
            sourceText = sourceText,
            targetText = targetText,
            direction = direction,
            engine = engine
        )
        if (settings.value.autoPlayTts) {
            ttsManager.speak(targetText, direction.targetCode)
        }
    }

    private fun mapOnDeviceError(
        exception: TranslationException,
        preservedText: String?
    ): TranslatorUiState.Error {
        val hasText = !preservedText.isNullOrBlank()
        return TranslatorUiState.Error(
            message = exception.message ?: "Gemma 4 온디바이스 번역 중 오류가 발생했습니다.",
            kind = exception.kind,
            canRetry = hasText,
            recognizedPreview = preservedText,
            needsPermission = exception.kind == TranslationErrorKind.PERMISSION_DENIED,
            offerOnDeviceVoiceRetry = exception.kind != TranslationErrorKind.MODEL_NOT_DOWNLOADED,
            offerDirectTextInput = true,
            offerVoicePackSettings = exception.kind == TranslationErrorKind.STT_VOICE_PACK_MISSING,
            offerModelDownloadSettings = exception.kind == TranslationErrorKind.MODEL_NOT_DOWNLOADED,
            fallbackHint = if (hasText && exception.kind == TranslationErrorKind.MODEL_NOT_DOWNLOADED) {
                "인식된 문장은 보관되어 있습니다. 설정에서 Gemma 4 E4B 모델을 다운로드하거나 불러온 뒤 '인식된 문장 다시 번역하기'를 누르면 바로 번역됩니다."
            } else {
                null
            }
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

    private companion object {
        const val START_VIBRATION_DURATION_MS = 45L
        const val GEMMA_PRELOAD_DELAY_MS = 1_500L
    }
}
