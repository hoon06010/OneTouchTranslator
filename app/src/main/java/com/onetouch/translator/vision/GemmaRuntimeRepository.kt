package com.onetouch.translator.vision

import android.content.Context
import android.net.Uri
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.network.TranslationException
import com.onetouch.translator.network.TranslationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Process-wide singleton coordinator sharing ONE [GemmaLiteRtEngineManager] and ONE
 * [GemmaModelFileManager] across all tabs (`상품 번역`, `메뉴 계산서`, and `번역`),
 * avoiding duplicate 3.5 GB native model loads and keeping download/import progress alive.
 */
class GemmaRuntimeRepository private constructor(context: Context) {
    private val appContext = context.applicationContext
    val modelFileManager = GemmaModelFileManager(appContext)
    val engineManager = GemmaLiteRtEngineManager(
        context = appContext,
        onStateChanged = { nextState -> _gemmaState.value = nextState }
    )

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var modelTransferJob: Job? = null

    private val _gemmaState = MutableStateFlow<GemmaModelLoadState>(GemmaModelLoadState.NotInstalled)
    val gemmaState: StateFlow<GemmaModelLoadState> = _gemmaState.asStateFlow()

    private val _partialDownloadBytes = MutableStateFlow(0L)
    val partialDownloadBytes: StateFlow<Long> = _partialDownloadBytes.asStateFlow()

    private val _recoverableDownloadModel = MutableStateFlow<RecoverableDownloadModel?>(null)
    val recoverableDownloadModel: StateFlow<RecoverableDownloadModel?> = _recoverableDownloadModel.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    init {
        refreshModelStatus()
    }

    fun emitToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun findInstalledModel(): LocalModelFileInfo? = modelFileManager.findInstalledModel()

    fun refreshModelStatus() {
        _partialDownloadBytes.value = modelFileManager.getPartialDownloadBytes()
        val current = _gemmaState.value
        if (current is GemmaModelLoadState.Downloading ||
            current is GemmaModelLoadState.Importing ||
            current is GemmaModelLoadState.Loading ||
            current is GemmaModelLoadState.Ready ||
            current is GemmaModelLoadState.Inferring
        ) {
            return
        }
        val installed = modelFileManager.findInstalledModel()
        if (installed != null) {
            _recoverableDownloadModel.value = null
            _gemmaState.value = GemmaModelLoadState.InstalledIdle(installed.absolutePath, installed.sizeBytes)
        } else {
            _recoverableDownloadModel.value = modelFileManager.findRecoverableDownloadModel()
            if (current !is GemmaModelLoadState.Error) {
                _gemmaState.value = GemmaModelLoadState.NotInstalled
            }
        }
    }

    fun startModelDownload() {
        if (modelTransferJob?.isActive == true) return
        modelTransferJob = repoScope.launch {
            try {
                val existingPart = modelFileManager.getPartialDownloadBytes()
                _gemmaState.value = GemmaModelLoadState.Downloading(existingPart, 0L)
                val info = modelFileManager.downloadModel { downloaded, total ->
                    _partialDownloadBytes.value = downloaded
                    _gemmaState.value = GemmaModelLoadState.Downloading(downloaded, total)
                }
                _partialDownloadBytes.value = 0L
                _recoverableDownloadModel.value = null
                _gemmaState.value = GemmaModelLoadState.InstalledIdle(info.absolutePath, info.sizeBytes)
                _toastEvents.tryEmit("Gemma 4 E4B 모델 다운로드가 완료되었습니다.")
            } catch (e: CancellationException) {
                _partialDownloadBytes.value = modelFileManager.getPartialDownloadBytes()
                val installed = modelFileManager.findInstalledModel()
                _gemmaState.value = if (installed != null) {
                    GemmaModelLoadState.InstalledIdle(installed.absolutePath, installed.sizeBytes)
                } else {
                    GemmaModelLoadState.NotInstalled
                }
                throw e
            } catch (e: Exception) {
                _partialDownloadBytes.value = modelFileManager.getPartialDownloadBytes()
                val installed = modelFileManager.findInstalledModel()
                _gemmaState.value = GemmaModelLoadState.Error(
                    message = e.message ?: "모델 다운로드 중 오류가 발생했습니다.",
                    hasModelFile = installed != null
                )
            }
        }
    }

    fun cancelModelTransfer() {
        modelTransferJob?.cancel()
        modelTransferJob = null
        _partialDownloadBytes.value = modelFileManager.getPartialDownloadBytes()
        val installed = modelFileManager.findInstalledModel()
        _gemmaState.value = if (installed != null) {
            GemmaModelLoadState.InstalledIdle(installed.absolutePath, installed.sizeBytes)
        } else {
            GemmaModelLoadState.NotInstalled
        }
    }

    fun importModelFromUri(uri: Uri) {
        if (modelTransferJob?.isActive == true) return
        modelTransferJob = repoScope.launch {
            try {
                _gemmaState.value = GemmaModelLoadState.Importing(0L, 0L, isBackupExport = false)
                val info = modelFileManager.importModelFromUri(uri) { copied, total ->
                    _gemmaState.value = GemmaModelLoadState.Importing(copied, total, isBackupExport = false)
                }
                _partialDownloadBytes.value = 0L
                _recoverableDownloadModel.value = null
                _gemmaState.value = GemmaModelLoadState.InstalledIdle(info.absolutePath, info.sizeBytes)
                _toastEvents.tryEmit("Gemma 4 E4B 모델 파일을 등록했습니다. 이제 사진 분석과 음성·텍스트 온디바이스 번역이 모두 가능합니다!")
            } catch (e: CancellationException) {
                val installed = modelFileManager.findInstalledModel()
                _gemmaState.value = if (installed != null) {
                    GemmaModelLoadState.InstalledIdle(installed.absolutePath, installed.sizeBytes)
                } else {
                    GemmaModelLoadState.NotInstalled
                }
                throw e
            } catch (e: Exception) {
                val installed = modelFileManager.findInstalledModel()
                _gemmaState.value = GemmaModelLoadState.Error(
                    message = e.message ?: "모델 파일 불러오기에 실패했습니다.",
                    hasModelFile = installed != null
                )
            }
        }
    }

    fun restoreRecoverableDownloadModel() {
        val candidate = _recoverableDownloadModel.value ?: return
        importModelFromUri(candidate.uri)
    }

    fun backupModelToDownloads() {
        if (modelTransferJob?.isActive == true) return
        val previousState = _gemmaState.value
        modelTransferJob = repoScope.launch {
            try {
                _gemmaState.value = GemmaModelLoadState.Importing(0L, 0L, isBackupExport = true)
                val savedLocation = modelFileManager.backupInstalledModelToDownloads { copied, total ->
                    _gemmaState.value = GemmaModelLoadState.Importing(copied, total, isBackupExport = true)
                }
                val installed = modelFileManager.findInstalledModel()
                _gemmaState.value = if (installed != null) {
                    if (previousState is GemmaModelLoadState.Ready) previousState
                    else GemmaModelLoadState.InstalledIdle(installed.absolutePath, installed.sizeBytes)
                } else {
                    GemmaModelLoadState.NotInstalled
                }
                _toastEvents.tryEmit("백업 완료: $savedLocation (앱을 삭제해도 파일이 유지됩니다)")
            } catch (e: CancellationException) {
                val installed = modelFileManager.findInstalledModel()
                _gemmaState.value = if (installed != null) {
                    if (previousState is GemmaModelLoadState.Ready) previousState
                    else GemmaModelLoadState.InstalledIdle(installed.absolutePath, installed.sizeBytes)
                } else {
                    GemmaModelLoadState.NotInstalled
                }
                throw e
            } catch (e: Exception) {
                val installed = modelFileManager.findInstalledModel()
                _gemmaState.value = if (installed != null) {
                    if (previousState is GemmaModelLoadState.Ready) previousState
                    else GemmaModelLoadState.InstalledIdle(installed.absolutePath, installed.sizeBytes)
                } else {
                    GemmaModelLoadState.Error(
                        message = e.message ?: "다운로드 폴더 백업에 실패했습니다.",
                        hasModelFile = false
                    )
                }
                _toastEvents.tryEmit(e.message ?: "다운로드 폴더 백업에 실패했습니다.")
            }
        }
    }

    fun preloadModel() {
        val installed = modelFileManager.findInstalledModel()
        if (installed == null) {
            _gemmaState.value = GemmaModelLoadState.NotInstalled
            _toastEvents.tryEmit("먼저 Gemma 4 E4B 모델(.litertlm)을 다운로드하거나 기기에서 불러와 주세요.")
            return
        }
        repoScope.launch {
            try {
                val backend = engineManager.ensureLoaded(installed.absolutePath)
                _toastEvents.tryEmit("Gemma 4 E4B 모델 로드 완료 (${backend.badgeLabel})")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _toastEvents.tryEmit(e.message ?: "Gemma 4 E4B 모델 로드에 실패했습니다.")
            }
        }
    }

    /**
     * Background warm-up without toasts: loads the engine (on the dedicated engine thread) so the
     * first offline translation / analysis does not pay the 10-30 s native initialization cost.
     */
    fun preloadModelSilently() {
        repoScope.launch {
            try {
                val installed = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    modelFileManager.findInstalledModel()
                } ?: return@launch
                engineManager.ensureLoaded(installed.absolutePath)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Lazily retried (with a visible error) on the first real request.
            }
        }
    }

    fun unloadModel() {
        repoScope.launch {
            engineManager.unload(modelFileManager.findInstalledModel())
            _toastEvents.tryEmit("온디바이스 모델을 메모리에서 해제했습니다.")
        }
    }

    fun deleteModel() {
        cancelModelTransfer()
        repoScope.launch {
            engineManager.unload(null)
            modelFileManager.deleteInstalledModels()
            _partialDownloadBytes.value = 0L
            _recoverableDownloadModel.value = modelFileManager.findRecoverableDownloadModel()
            _gemmaState.value = GemmaModelLoadState.NotInstalled
            _toastEvents.tryEmit("앱 내부의 Gemma 4 E4B 모델을 삭제했습니다.")
        }
    }

    /**
     * Translates Korean <-> Vietnamese text strictly on-device via Gemma 4 E4B (`LiteRT-LM`).
     * Throws [TranslationException] with [TranslationErrorKind.MODEL_NOT_DOWNLOADED] when not yet installed.
     */
    suspend fun translateTextOnDevice(
        text: String,
        direction: TranslationDirection
    ): Pair<TranslationResult, GemmaActiveBackend> {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) {
            throw TranslationException(
                message = "번역할 텍스트를 입력해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        }

        val installed = modelFileManager.findInstalledModel()
            ?: throw TranslationException(
                message = "온디바이스 Gemma 4 E4B 모델(.litertlm)이 아직 설치되지 않았습니다. 설정에서 다운로드하거나 기기 파일을 불러와 주세요.",
                kind = TranslationErrorKind.MODEL_NOT_DOWNLOADED
            )

        return try {
            engineManager.translateText(
                modelPath = installed.absolutePath,
                inputText = cleaned,
                direction = direction
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: TranslationException) {
            throw e
        } catch (e: Exception) {
            throw TranslationException(
                message = e.message ?: "Gemma 4 온디바이스 번역 중 오류가 발생했습니다. 설정에서 모델 상태를 확인해 주세요.",
                kind = TranslationErrorKind.NETWORK_IO,
                cause = e
            )
        }
    }

    companion object {
        @Volatile
        private var instance: GemmaRuntimeRepository? = null

        fun getInstance(context: Context): GemmaRuntimeRepository {
            return instance ?: synchronized(this) {
                instance ?: GemmaRuntimeRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
