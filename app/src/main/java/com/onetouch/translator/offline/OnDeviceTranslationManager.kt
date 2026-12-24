package com.onetouch.translator.offline

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.onetouch.translator.model.MlKitModelState
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.network.TranslationException
import com.onetouch.translator.network.TranslationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.EnumMap

/**
 * Manages ML Kit KO <-> VI on-device translation models and reuses directional [Translator]
 * instances to avoid repeated native allocations and memory leaks.
 */
class OnDeviceTranslationManager {
    private val modelManager = RemoteModelManager.getInstance()
    private val koModel = TranslateRemoteModel.Builder(TranslateLanguage.KOREAN).build()
    private val viModel = TranslateRemoteModel.Builder(TranslateLanguage.VIETNAMESE).build()

    private val mutex = Mutex()
    private val translators = EnumMap<TranslationDirection, Translator>(TranslationDirection::class.java)

    private val _modelState = MutableStateFlow<MlKitModelState>(MlKitModelState.Checking)
    val modelState: StateFlow<MlKitModelState> = _modelState.asStateFlow()

    suspend fun refreshModelStatus(): Boolean = withContext(Dispatchers.IO) {
        try {
            val ready = areModelsDownloaded()
            _modelState.value = if (ready) MlKitModelState.Ready else MlKitModelState.NotDownloaded
            ready
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _modelState.value = MlKitModelState.Error(
                e.localizedMessage ?: "온디바이스 모델 상태를 확인하지 못했습니다."
            )
            false
        }
    }

    suspend fun downloadModels(requireWifi: Boolean = true) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _modelState.value = MlKitModelState.Downloading(wifiOnly = requireWifi)
            try {
                val conditions = if (requireWifi) {
                    DownloadConditions.Builder().requireWifi().build()
                } else {
                    DownloadConditions.Builder().build()
                }

                // Download both directional pipelines so KO <-> VI works completely offline.
                getOrCreateTranslatorLocked(TranslationDirection.KO_TO_VI)
                    .downloadModelIfNeeded(conditions)
                    .awaitTask()
                getOrCreateTranslatorLocked(TranslationDirection.VI_TO_KO)
                    .downloadModelIfNeeded(conditions)
                    .awaitTask()

                _modelState.value = MlKitModelState.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = if (requireWifi) {
                    "Wi-Fi 모델 다운로드에 실패했습니다. Wi-Fi 연결을 확인하거나 아래 '모바일 데이터로 다운로드'를 이용해 주세요."
                } else {
                    "온디바이스 모델 다운로드에 실패했습니다. 인터넷 연결과 저장 공간을 확인해 주세요."
                }
                _modelState.value = MlKitModelState.Error(msg)
            }
        }
    }

    suspend fun deleteModels() = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeTranslatorsLocked()
            try {
                runCatching { modelManager.deleteDownloadedModel(koModel).awaitTask() }
                runCatching { modelManager.deleteDownloadedModel(viModel).awaitTask() }
                _modelState.value = MlKitModelState.NotDownloaded
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _modelState.value = MlKitModelState.Error(
                    "모델 삭제 중 오류가 발생했습니다. 잠시 후 다시 시도해 주세요."
                )
            }
        }
    }

    /**
     * Translates text offline using cached ML Kit models.
     * Fails fast with [TranslationErrorKind.MODEL_NOT_DOWNLOADED] instead of silently downloading over roaming.
     */
    suspend fun translate(
        text: String,
        direction: TranslationDirection
    ): TranslationResult = withContext(Dispatchers.IO) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            throw TranslationException(
                message = "번역할 텍스트를 입력해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        }

        val modelsReady = try {
            areModelsDownloaded()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw TranslationException(
                message = "온디바이스 번역 모델 상태를 확인하지 못했습니다.",
                kind = TranslationErrorKind.MODEL_NOT_DOWNLOADED,
                cause = e
            )
        }

        if (!modelsReady) {
            _modelState.value = MlKitModelState.NotDownloaded
            throw TranslationException(
                message = "온디바이스 번역 모델(한국어↔베트남어)이 아직 다운로드되지 않았습니다. 설정에서 모델을 미리 다운로드해 주세요.",
                kind = TranslationErrorKind.MODEL_NOT_DOWNLOADED
            )
        }

        _modelState.value = MlKitModelState.Ready

        val translated = mutex.withLock {
            try {
                val translator = getOrCreateTranslatorLocked(direction)
                // Instant local verification when models are already present; succeeds in Airplane Mode.
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build()).awaitTask()
                translator.translate(cleaned).awaitTask().trim()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw TranslationException(
                    message = "온디바이스 번역 중 오류가 발생했습니다. 설정에서 모델 상태를 확인하거나 회화집을 이용해 주세요.",
                    kind = TranslationErrorKind.NETWORK_IO,
                    cause = e
                )
            }
        }

        if (translated.isBlank()) {
            throw TranslationException(
                message = "온디바이스 번역 결과가 비어 있습니다. 문장을 조금 다르게 입력해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        }

        when (direction) {
            TranslationDirection.KO_TO_VI -> TranslationResult(ko = cleaned, vi = translated)
            TranslationDirection.VI_TO_KO -> TranslationResult(ko = translated, vi = cleaned)
        }
    }

    fun close() {
        synchronized(translators) {
            closeTranslatorsLocked()
        }
    }

    private suspend fun areModelsDownloaded(): Boolean {
        val koDownloaded = modelManager.isModelDownloaded(koModel).awaitTask()
        val viDownloaded = modelManager.isModelDownloaded(viModel).awaitTask()
        return koDownloaded && viDownloaded
    }

    private fun getOrCreateTranslatorLocked(direction: TranslationDirection): Translator {
        synchronized(translators) {
            translators[direction]?.let { return it }

            val options = when (direction) {
                TranslationDirection.KO_TO_VI -> TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.KOREAN)
                    .setTargetLanguage(TranslateLanguage.VIETNAMESE)
                    .build()
                TranslationDirection.VI_TO_KO -> TranslatorOptions.Builder()
                    .setSourceLanguage(TranslateLanguage.VIETNAMESE)
                    .setTargetLanguage(TranslateLanguage.KOREAN)
                    .build()
            }

            return Translation.getClient(options).also { created ->
                translators[direction] = created
            }
        }
    }

    private fun closeTranslatorsLocked() {
        synchronized(translators) {
            translators.values.forEach { translator ->
                runCatching { translator.close() }
            }
            translators.clear()
        }
    }
}
