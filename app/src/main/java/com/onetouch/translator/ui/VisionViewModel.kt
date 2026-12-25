package com.onetouch.translator.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onetouch.translator.network.GeminiVisionClient
import com.onetouch.translator.network.TranslationException
import com.onetouch.translator.vision.GemmaLiteRtEngineManager
import com.onetouch.translator.vision.GemmaModelFileManager
import com.onetouch.translator.vision.GemmaModelLoadState
import com.onetouch.translator.vision.ImageCropMath
import com.onetouch.translator.vision.MainHomeTab
import com.onetouch.translator.vision.MenuBillItem
import com.onetouch.translator.vision.MenuBillSummary
import com.onetouch.translator.vision.NormalizedRect
import com.onetouch.translator.vision.ProductTranslationSummary
import com.onetouch.translator.vision.RecoverableDownloadModel
import com.onetouch.translator.vision.VisionImageProcessor
import com.onetouch.translator.vision.VisionOutputParsers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ProductUiState {
    data object Idle : ProductUiState

    data class Cropping(
        val sourceUri: Uri,
        val bitmap: Bitmap
    ) : ProductUiState

    data class Analyzing(
        val croppedPreview: Bitmap,
        val engineLabel: String
    ) : ProductUiState

    data class Result(
        val croppedPreview: Bitmap,
        val summary: ProductTranslationSummary,
        val sourceUri: Uri,
        val bitmapForRecrop: Bitmap?,
        val engineLabel: String
    ) : ProductUiState

    data class Error(
        val message: String,
        val sourceUri: Uri?,
        val croppedPreview: Bitmap?,
        val croppedJpegBytes: ByteArray?,
        val bitmapForRecrop: Bitmap?,
        val canUseCloudFallback: Boolean,
        val offerModelSetup: Boolean
    ) : ProductUiState
}

data class MenuCalculatorUiState(
    val items: List<MenuBillItem> = emptyList(),
    val currency: String = "VND",
    val selectedCategory: String = CATEGORY_ALL,
    val showSelectedOnly: Boolean = false,
    val splitCount: Int = 1,
    val krwPer1000Vnd: Double = 55.0,
    val isParsing: Boolean = false,
    val parsingStatusText: String = "",
    val errorBanner: String? = null,
    val lastRouteLabel: String = "",
    val pendingCropBitmap: Bitmap? = null,
    val pendingCropSourceUri: Uri? = null
) {
    val billSummary: MenuBillSummary
        get() = VisionOutputParsers.calculateBillSummary(
            items = items,
            currency = currency,
            krwPer1000Vnd = krwPer1000Vnd,
            splitCount = splitCount
        )

    val categories: List<String>
        get() = listOf(CATEGORY_ALL) + items.map { it.category }.filter { it.isNotBlank() }.distinct()

    val filteredItems: List<MenuBillItem>
        get() = items.filter { item ->
            val matchesCategory = selectedCategory == CATEGORY_ALL || item.category == selectedCategory
            val matchesSelected = !showSelectedOnly || item.quantity > 0
            matchesCategory && matchesSelected
        }

    companion object {
        const val CATEGORY_ALL = "전체"
    }
}

/**
 * MVVM coordinator for:
 * - Main home mode tabs (`상품 번역` / `메뉴 계산서` / `음성 통역`)
 * - Local `Gemma 4 E4B` (`LiteRT-LM`) model discovery, download, import, GPU->CPU initialization
 * - Mode 1: Product Quick Translation (crop -> 1024px -> on-device Gemma 4 E4B)
 * - Mode 2: Menu Auto-Calculator (online Gemini 2.5 Flash JSON / offline toast + crop + cumulative Gemma 4)
 */
class VisionViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val modelFileManager = GemmaModelFileManager(appContext)
    private val engineManager = GemmaLiteRtEngineManager(
        context = appContext,
        onStateChanged = { nextState -> _gemmaState.value = nextState }
    )

    private var cachedGeminiKey: String = ""
    private val geminiClient = GeminiVisionClient(
        apiKeyProvider = { cachedGeminiKey }
    )

    private val _activeTab = MutableStateFlow(MainHomeTab.PRODUCT_TRANSLATE)
    val activeTab: StateFlow<MainHomeTab> = _activeTab.asStateFlow()

    private val _gemmaState = MutableStateFlow<GemmaModelLoadState>(GemmaModelLoadState.NotInstalled)
    val gemmaState: StateFlow<GemmaModelLoadState> = _gemmaState.asStateFlow()

    private val _partialDownloadBytes = MutableStateFlow(0L)
    val partialDownloadBytes: StateFlow<Long> = _partialDownloadBytes.asStateFlow()

    private val _recoverableDownloadModel = MutableStateFlow<RecoverableDownloadModel?>(null)
    val recoverableDownloadModel: StateFlow<RecoverableDownloadModel?> = _recoverableDownloadModel.asStateFlow()

    private val _productState = MutableStateFlow<ProductUiState>(ProductUiState.Idle)
    val productState: StateFlow<ProductUiState> = _productState.asStateFlow()

    private val _menuState = MutableStateFlow(MenuCalculatorUiState())
    val menuState: StateFlow<MenuCalculatorUiState> = _menuState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private var modelDownloadJob: Job? = null
    private var visionTaskJob: Job? = null
    private var lastProductSourceUri: Uri? = null
    private var lastProductSourceBitmap: Bitmap? = null
    private var lastProductPreparedBytes: ByteArray? = null
    private var lastProductPreparedPreview: Bitmap? = null

    init {
        refreshGemmaModelStatus()
    }

    fun selectTab(tab: MainHomeTab) {
        _activeTab.value = tab
    }

    fun syncSettings(effectiveGeminiApiKey: String, krwPer1000Vnd: Double) {
        cachedGeminiKey = effectiveGeminiApiKey
        _menuState.update { it.copy(krwPer1000Vnd = krwPer1000Vnd) }
    }

    fun refreshGemmaModelStatus() {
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

    fun startGemmaModelDownload() {
        if (modelDownloadJob?.isActive == true) return
        modelDownloadJob = viewModelScope.launch {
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

    fun cancelGemmaModelDownload() {
        modelDownloadJob?.cancel()
        modelDownloadJob = null
        _partialDownloadBytes.value = modelFileManager.getPartialDownloadBytes()
        val installed = modelFileManager.findInstalledModel()
        _gemmaState.value = if (installed != null) {
            GemmaModelLoadState.InstalledIdle(installed.absolutePath, installed.sizeBytes)
        } else {
            GemmaModelLoadState.NotInstalled
        }
    }

    fun importGemmaModelFromUri(uri: Uri) {
        if (modelDownloadJob?.isActive == true) return
        modelDownloadJob = viewModelScope.launch {
            try {
                _gemmaState.value = GemmaModelLoadState.Importing(0L, 0L, isBackupExport = false)
                val info = modelFileManager.importModelFromUri(uri) { copied, total ->
                    _gemmaState.value = GemmaModelLoadState.Importing(copied, total, isBackupExport = false)
                }
                _partialDownloadBytes.value = 0L
                _recoverableDownloadModel.value = null
                _gemmaState.value = GemmaModelLoadState.InstalledIdle(info.absolutePath, info.sizeBytes)
                _toastEvents.tryEmit("Gemma 4 E4B 모델 파일을 등록했습니다. 이제 인터넷 없이 사진 분석이 가능합니다!")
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
        importGemmaModelFromUri(candidate.uri)
    }

    fun backupGemmaModelToDownloads() {
        if (modelDownloadJob?.isActive == true) return
        val previousState = _gemmaState.value
        modelDownloadJob = viewModelScope.launch {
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

    fun preloadGemmaModel() {
        val installed = modelFileManager.findInstalledModel()
        if (installed == null) {
            _gemmaState.value = GemmaModelLoadState.NotInstalled
            _toastEvents.tryEmit("먼저 Gemma 4 E4B 모델(.litertlm)을 다운로드하거나 기기에서 불러와 주세요.")
            return
        }
        viewModelScope.launch {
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

    fun unloadGemmaModel() {
        viewModelScope.launch {
            engineManager.unload(modelFileManager.findInstalledModel())
            _toastEvents.tryEmit("온디바이스 모델을 메모리에서 해제했습니다.")
        }
    }

    fun deleteGemmaModel() {
        cancelGemmaModelDownload()
        viewModelScope.launch {
            engineManager.unload(null)
            modelFileManager.deleteInstalledModels()
            _partialDownloadBytes.value = 0L
            _recoverableDownloadModel.value = modelFileManager.findRecoverableDownloadModel()
            _gemmaState.value = GemmaModelLoadState.NotInstalled
            _toastEvents.tryEmit("앱 내부의 Gemma 4 E4B 모델을 삭제했습니다.")
        }
    }

    // -------------------------------------------------------------------------
    // Mode 1: Product Quick Translation (Offline-First Gemma 4 E4B)
    // -------------------------------------------------------------------------

    fun onProductImageSelected(uri: Uri) {
        visionTaskJob?.cancel()
        visionTaskJob = viewModelScope.launch {
            try {
                val upright = VisionImageProcessor.loadUprightBitmap(appContext, uri)
                lastProductSourceUri = uri
                lastProductSourceBitmap = upright
                _productState.value = ProductUiState.Cropping(sourceUri = uri, bitmap = upright)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _productState.value = ProductUiState.Error(
                    message = e.message ?: "이미지를 불러오지 못했습니다.",
                    sourceUri = uri,
                    croppedPreview = null,
                    croppedJpegBytes = null,
                    bitmapForRecrop = null,
                    canUseCloudFallback = false,
                    offerModelSetup = false
                )
            }
        }
    }

    fun rotateProductCropBitmap() {
        val current = _productState.value
        if (current is ProductUiState.Cropping) {
            val rotated = VisionImageProcessor.rotateBitmap90(current.bitmap)
            lastProductSourceBitmap = rotated
            _productState.value = current.copy(bitmap = rotated)
        }
    }

    fun confirmProductCrop(cropRect: NormalizedRect) {
        val current = _productState.value
        if (current !is ProductUiState.Cropping) return

        visionTaskJob?.cancel()
        visionTaskJob = viewModelScope.launch {
            try {
                val prepared = VisionImageProcessor.cropAndPrepareForOnDeviceVlm(
                    context = appContext,
                    source = current.bitmap,
                    cropRect = cropRect,
                    maxLongEdge = ImageCropMath.ON_DEVICE_MAX_LONG_EDGE
                )
                lastProductPreparedPreview = prepared.previewBitmap
                lastProductPreparedBytes = prepared.jpegBytes

                val installed = modelFileManager.findInstalledModel()
                if (installed == null) {
                    _productState.value = ProductUiState.Error(
                        message = "온디바이스 Gemma 4 E4B 모델(.litertlm)이 아직 설치되지 않았습니다. 설정에서 다운로드하거나 기기 파일을 불러와 주세요.",
                        sourceUri = current.sourceUri,
                        croppedPreview = prepared.previewBitmap,
                        croppedJpegBytes = prepared.jpegBytes,
                        bitmapForRecrop = current.bitmap,
                        canUseCloudFallback = true,
                        offerModelSetup = true
                    )
                    return@launch
                }

                _productState.value = ProductUiState.Analyzing(
                    croppedPreview = prepared.previewBitmap,
                    engineLabel = "Gemma 4 E4B 온디바이스 분석 중"
                )

                val (summary, backend) = engineManager.analyzeProductImage(
                    modelPath = installed.absolutePath,
                    imageFilePath = prepared.tempFilePath
                )

                _productState.value = ProductUiState.Result(
                    croppedPreview = prepared.previewBitmap,
                    summary = summary,
                    sourceUri = current.sourceUri,
                    bitmapForRecrop = current.bitmap,
                    engineLabel = "Gemma 4 E4B · ${backend.badgeLabel}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _productState.value = ProductUiState.Error(
                    message = e.message ?: "온디바이스 상품 분석 중 오류가 발생했습니다.",
                    sourceUri = current.sourceUri,
                    croppedPreview = lastProductPreparedPreview,
                    croppedJpegBytes = lastProductPreparedBytes,
                    bitmapForRecrop = current.bitmap,
                    canUseCloudFallback = lastProductPreparedBytes != null,
                    offerModelSetup = true
                )
            }
        }
    }

    fun retryProductWithCloudFallback(effectiveGeminiApiKey: String) {
        val bytes = lastProductPreparedBytes ?: return
        val preview = lastProductPreparedPreview ?: return
        val sourceUri = lastProductSourceUri ?: return
        cachedGeminiKey = effectiveGeminiApiKey

        if (effectiveGeminiApiKey.isBlank()) {
            _toastEvents.tryEmit("설정에서 GEMINI_API_KEY를 먼저 입력해 주세요.")
            return
        }

        visionTaskJob?.cancel()
        visionTaskJob = viewModelScope.launch {
            _productState.value = ProductUiState.Analyzing(
                croppedPreview = preview,
                engineLabel = "Gemini 2.5 Flash 클라우드 임시 번역"
            )
            try {
                val summary = geminiClient.analyzeProductImageCloudFallback(bytes)
                _productState.value = ProductUiState.Result(
                    croppedPreview = preview,
                    summary = summary,
                    sourceUri = sourceUri,
                    bitmapForRecrop = lastProductSourceBitmap,
                    engineLabel = "Gemini 2.5 Flash (임시 온라인)"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _productState.value = ProductUiState.Error(
                    message = e.message ?: "클라우드 상품 번역에 실패했습니다.",
                    sourceUri = sourceUri,
                    croppedPreview = preview,
                    croppedJpegBytes = bytes,
                    bitmapForRecrop = lastProductSourceBitmap,
                    canUseCloudFallback = true,
                    offerModelSetup = true
                )
            }
        }
    }

    fun recropLastProduct() {
        val uri = lastProductSourceUri ?: return
        val bmp = lastProductSourceBitmap
        if (bmp != null) {
            _productState.value = ProductUiState.Cropping(sourceUri = uri, bitmap = bmp)
        } else {
            onProductImageSelected(uri)
        }
    }

    fun resetProductToIdle() {
        visionTaskJob?.cancel()
        _productState.value = ProductUiState.Idle
    }

    // -------------------------------------------------------------------------
    // Mode 2: Menu Auto-Calculator (Hybrid Online Gemini / Offline Crop+Gemma 4)
    // -------------------------------------------------------------------------

    fun onMenuImagesSelected(
        uris: List<Uri>,
        isOnline: Boolean,
        effectiveGeminiApiKey: String,
        forceOfflineCrop: Boolean = false
    ) {
        if (uris.isEmpty()) return
        cachedGeminiKey = effectiveGeminiApiKey
        visionTaskJob?.cancel()

        // Explicit offline state -> required Toast + crop flow for 3~5 items on Gemma 4 E4B.
        if (forceOfflineCrop || !isOnline) {
            if (!isOnline) {
                _toastEvents.tryEmit("오프라인 상태입니다. 메뉴 영역을 크롭해 3~5개씩 온디바이스 VLM으로 부분 추출합니다.")
            } else {
                _toastEvents.tryEmit("영역을 크롭해 온디바이스 Gemma 4로 3~5개 항목을 부분 추출합니다.")
            }
            openMenuCropper(uris.first())
            return
        }

        // Online without Gemini API key -> route directly to Gemma 4 E4B on-device crop extraction (no API key needed).
        if (effectiveGeminiApiKey.isBlank()) {
            val installed = modelFileManager.findInstalledModel()
            if (installed != null) {
                _toastEvents.tryEmit("API 키 없이 Gemma 4 온디바이스 크롭 모드로 메뉴를 추출합니다.")
                openMenuCropper(uris.first())
            } else {
                _menuState.update {
                    it.copy(
                        errorBanner = "설정에서 Gemma 4 E4B 온디바이스 모델(.litertlm)만 설치하면 API 키·인터넷 없이도 메뉴판 분석이 가능합니다. (온라인 전체 자동 파싱은 GEMINI_API_KEY 사용)"
                    )
                }
            }
            return
        }

        // Online + Gemini API key -> compress (1536px, JPEG 80%) and extract full menu JSON in one shot.
        visionTaskJob = viewModelScope.launch {
            _menuState.update {
                it.copy(
                    isParsing = true,
                    parsingStatusText = "메뉴판 ${uris.size}장 최적화(1536px · JPEG 80%) 및 Gemini 2.5 Flash 분석 중...",
                    errorBanner = null
                )
            }
            try {
                val compressedJpegs = uris.map { uri ->
                    VisionImageProcessor.prepareMenuPageForOnlineGemini(
                        context = appContext,
                        uri = uri,
                        maxLongEdge = ImageCropMath.ONLINE_MENU_MAX_LONG_EDGE,
                        jpegQuality = ImageCropMath.ONLINE_MENU_JPEG_QUALITY
                    ).jpegBytes
                }

                val response = geminiClient.parseMenuImages(compressedJpegs)
                if (response.items.isEmpty()) {
                    _menuState.update {
                        it.copy(
                            isParsing = false,
                            parsingStatusText = "",
                            errorBanner = "메뉴 항목을 찾지 못했습니다. 메뉴 글자와 가격이 선명하게 보이도록 다시 촬영해 주세요."
                        )
                    }
                    return@launch
                }

                _menuState.update { current ->
                    val merged = VisionOutputParsers.mergeMenuItems(
                        existing = current.items,
                        incoming = response.items,
                        sourceBadge = "Gemini 2.5 Flash"
                    )
                    val addedCount = merged.size - current.items.size
                    _toastEvents.tryEmit(
                        if (addedCount > 0) "메뉴 ${addedCount}개 항목을 추가했습니다." else "중복 항목을 제외했습니다."
                    )
                    current.copy(
                        items = merged,
                        currency = response.currency.ifBlank { current.currency },
                        isParsing = false,
                        parsingStatusText = "",
                        lastRouteLabel = "Gemini 2.5 Flash",
                        errorBanner = null
                    )
                }
            } catch (e: CancellationException) {
                _menuState.update { it.copy(isParsing = false, parsingStatusText = "") }
                throw e
            } catch (e: TranslationException) {
                _menuState.update { it.copy(isParsing = false, parsingStatusText = "") }
                _toastEvents.tryEmit("온라인 분석 실패(${e.message?.take(40)}). 오프라인 크롭 모드로 전환합니다.")
                openMenuCropper(uris.first(), fallbackNotice = e.message)
            } catch (e: Exception) {
                _menuState.update {
                    it.copy(
                        isParsing = false,
                        parsingStatusText = "",
                        errorBanner = e.message ?: "메뉴판 분석 중 오류가 발생했습니다."
                    )
                }
            }
        }
    }

    private fun openMenuCropper(uri: Uri, fallbackNotice: String? = null) {
        visionTaskJob = viewModelScope.launch {
            try {
                val upright = VisionImageProcessor.loadUprightBitmap(appContext, uri)
                _menuState.update {
                    it.copy(
                        pendingCropBitmap = upright,
                        pendingCropSourceUri = uri,
                        errorBanner = fallbackNotice
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _menuState.update {
                    it.copy(errorBanner = e.message ?: "메뉴판 이미지를 불러오지 못했습니다.")
                }
            }
        }
    }

    fun rotateMenuCropBitmap() {
        val currentBmp = _menuState.value.pendingCropBitmap ?: return
        val rotated = VisionImageProcessor.rotateBitmap90(currentBmp)
        _menuState.update { it.copy(pendingCropBitmap = rotated) }
    }

    fun cancelMenuCrop() {
        _menuState.update { it.copy(pendingCropBitmap = null, pendingCropSourceUri = null) }
    }

    fun confirmMenuSectionCrop(cropRect: NormalizedRect) {
        val sourceBitmap = _menuState.value.pendingCropBitmap ?: return
        val installed = modelFileManager.findInstalledModel()
        if (installed == null) {
            _menuState.update {
                it.copy(
                    pendingCropBitmap = null,
                    pendingCropSourceUri = null,
                    errorBanner = "오프라인 메뉴 추출을 위해 설정에서 Gemma 4 E4B 모델(.litertlm)을 먼저 다운로드하거나 기기에서 불러와 주세요."
                )
            }
            return
        }

        _menuState.update {
            it.copy(
                pendingCropBitmap = null,
                pendingCropSourceUri = null,
                isParsing = true,
                parsingStatusText = "크롭된 메뉴 영역(3~5개) 온디바이스 Gemma 4 E4B 분석 중...",
                errorBanner = null
            )
        }

        visionTaskJob?.cancel()
        visionTaskJob = viewModelScope.launch {
            try {
                val prepared = VisionImageProcessor.cropAndPrepareForOnDeviceVlm(
                    context = appContext,
                    source = sourceBitmap,
                    cropRect = cropRect,
                    maxLongEdge = ImageCropMath.ON_DEVICE_MAX_LONG_EDGE
                )

                val (parsed, backend) = engineManager.extractOfflineMenuSection(
                    modelPath = installed.absolutePath,
                    imageFilePath = prepared.tempFilePath
                )

                if (parsed.items.isEmpty()) {
                    _menuState.update {
                        it.copy(
                            isParsing = false,
                            parsingStatusText = "",
                            errorBanner = "크롭된 영역에서 메뉴를 읽지 못했습니다. 3~5개 항목만 더 크게 확대해 다시 시도해 주세요."
                        )
                    }
                    return@launch
                }

                _menuState.update { current ->
                    val badge = "Gemma 4 E4B · ${backend.badgeLabel}"
                    val merged = VisionOutputParsers.mergeMenuItems(
                        existing = current.items,
                        incoming = parsed.items,
                        sourceBadge = badge
                    )
                    val added = merged.size - current.items.size
                    _toastEvents.tryEmit(
                        if (added > 0) "오프라인 추출 ${added}개 항목 누적 완료! '+ 메뉴 더 찍기'로 계속 추가할 수 있습니다."
                        else "중복 항목을 제외했습니다."
                    )
                    current.copy(
                        items = merged,
                        currency = parsed.currency.ifBlank { current.currency },
                        isParsing = false,
                        parsingStatusText = "",
                        lastRouteLabel = badge,
                        errorBanner = null
                    )
                }
            } catch (e: CancellationException) {
                _menuState.update { it.copy(isParsing = false, parsingStatusText = "") }
                throw e
            } catch (e: Exception) {
                _menuState.update {
                    it.copy(
                        isParsing = false,
                        parsingStatusText = "",
                        errorBanner = e.message ?: "온디바이스 메뉴 추출에 실패했습니다."
                    )
                }
            }
        }
    }

    fun incrementItemQuantity(itemId: String) {
        _menuState.update { state ->
            state.copy(
                items = state.items.map { item ->
                    if (item.id == itemId) item.copy(quantity = (item.quantity + 1).coerceAtMost(99)) else item
                }
            )
        }
    }

    fun decrementItemQuantity(itemId: String) {
        _menuState.update { state ->
            state.copy(
                items = state.items.map { item ->
                    if (item.id == itemId) item.copy(quantity = (item.quantity - 1).coerceAtLeast(0)) else item
                }
            )
        }
    }

    fun updateMenuItem(itemId: String, translatedName: String, price: Long) {
        val cleanName = translatedName.trim()
        val cleanPrice = price.coerceAtLeast(0L)
        _menuState.update { state ->
            state.copy(
                items = state.items.map { item ->
                    if (item.id == itemId) {
                        item.copy(
                            translatedName = cleanName.ifBlank { item.translatedName },
                            price = cleanPrice,
                            needsReview = cleanPrice <= 0L
                        )
                    } else {
                        item
                    }
                }
            )
        }
    }

    fun deleteMenuItem(itemId: String) {
        _menuState.update { state ->
            state.copy(items = state.items.filterNot { it.id == itemId })
        }
    }

    fun resetQuantities() {
        _menuState.update { state ->
            state.copy(items = state.items.map { it.copy(quantity = 0) })
        }
    }

    fun clearAllMenuItems() {
        _menuState.update { state ->
            state.copy(
                items = emptyList(),
                selectedCategory = MenuCalculatorUiState.CATEGORY_ALL,
                showSelectedOnly = false,
                splitCount = 1,
                errorBanner = null,
                lastRouteLabel = ""
            )
        }
    }

    fun selectCategory(category: String) {
        _menuState.update { it.copy(selectedCategory = category, showSelectedOnly = false) }
    }

    fun toggleShowSelectedOnly() {
        _menuState.update { it.copy(showSelectedOnly = !it.showSelectedOnly) }
    }

    fun setSplitCount(count: Int) {
        _menuState.update { it.copy(splitCount = count.coerceIn(1, 20)) }
    }

    fun dismissMenuError() {
        _menuState.update { it.copy(errorBanner = null) }
    }

    override fun onCleared() {
        modelDownloadJob?.cancel()
        visionTaskJob?.cancel()
        engineManager.shutdown()
        super.onCleared()
    }
}
