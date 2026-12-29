package com.onetouch.translator.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.onetouch.translator.cash.CalculatorOperator
import com.onetouch.translator.cash.ChangeCalculationResult
import com.onetouch.translator.cash.PaymentGoal
import com.onetouch.translator.cash.PaymentRecommendation
import com.onetouch.translator.cash.VndAmountCalculator
import com.onetouch.translator.cash.VndCalculatorState
import com.onetouch.translator.cash.VndChangeCalculator
import com.onetouch.translator.cash.VndDenomination
import com.onetouch.translator.cash.VndWallet
import com.onetouch.translator.data.SharedPreferencesStorage
import com.onetouch.translator.data.WalletRepository
import com.onetouch.translator.model.GeminiModel
import com.onetouch.translator.model.OcrPostProcessor
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.VisionPipeline
import com.onetouch.translator.network.GeminiVisionClient
import com.onetouch.translator.network.TranslationException
import com.onetouch.translator.network.UpstageSolarTranslatorClient
import com.onetouch.translator.vision.GemmaLiteRtEngineManager
import com.onetouch.translator.vision.GemmaModelFileManager
import com.onetouch.translator.vision.GemmaModelLoadState
import com.onetouch.translator.vision.GemmaRuntimeRepository
import com.onetouch.translator.vision.ImageCropMath
import com.onetouch.translator.vision.MainHomeTab
import com.onetouch.translator.vision.MenuBillItem
import com.onetouch.translator.vision.MenuBillSummary
import com.onetouch.translator.vision.MenuOcrParser
import com.onetouch.translator.vision.NormalizedRect
import com.onetouch.translator.vision.OcrMenuRow
import com.onetouch.translator.vision.OcrTextRecognizer
import com.onetouch.translator.vision.ParsedMenuItemDto
import com.onetouch.translator.vision.ProductTranslationSummary
import com.onetouch.translator.vision.RecoverableDownloadModel
import com.onetouch.translator.vision.VisionImageProcessor
import com.onetouch.translator.vision.VietnameseMenuGlossary
import com.onetouch.translator.vision.VisionOutputParsers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

enum class ChangeSubTab {
    CALCULATOR,
    PAYMENT,
    WALLET
}

data class ChangeCalculatorUiState(
    val selectedSubTab: ChangeSubTab = ChangeSubTab.CALCULATOR,
    val calculator: VndCalculatorState = VndCalculatorState(),
    val calculatorPreviewResult: ChangeCalculationResult = ChangeCalculationResult.EmptyAmount,
    val wallet: VndWallet = VndWallet.EMPTY,
    val goal: PaymentGoal = PaymentGoal.CLEANEST,
    val amountInput: String = "",
    val parsedAmountVnd: Long = 0L,
    val krwPer1000Vnd: Double = 55.0,
    val canUndo: Boolean = false,
    val lastAppliedNotice: String? = null,
    val result: ChangeCalculationResult = ChangeCalculationResult.EmptyAmount
)

/**
 * MVVM coordinator for:
 * - Main home mode tabs (`상품 번역` / `메뉴 계산서` / `번역` / `잔돈 계산`)
 * - Local `Gemma 4 E4B` (`LiteRT-LM`) model discovery, download, import, GPU->CPU initialization
 * - Mode 1: Product Quick Translation (crop -> 1024px -> on-device Gemma 4 E4B)
 * - Mode 2: Menu Auto-Calculator (online Gemini 2.5 Flash JSON / offline toast + crop + cumulative Gemma 4)
 * - Mode 4: VND Wallet & Optimal Change/Payment Calculator
 */
class VisionViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val gemmaRuntime = GemmaRuntimeRepository.getInstance(appContext)
    private val walletRepository = WalletRepository(
        SharedPreferencesStorage(
            appContext.getSharedPreferences(WalletRepository.PREFS_NAME, Context.MODE_PRIVATE)
        )
    )
    private val modelFileManager: GemmaModelFileManager
        get() = gemmaRuntime.modelFileManager
    private val engineManager: GemmaLiteRtEngineManager
        get() = gemmaRuntime.engineManager

    private var cachedGeminiKey: String = ""
    private var cachedUpstageKey: String = ""
    private var cachedSolarModel: SolarModel = SolarModel.SOLAR_MINI_4_5
    private var cachedGeminiModel: GeminiModel = GeminiModel.FLASH_2_5
    private var cachedPipeline: VisionPipeline = VisionPipeline.FAST_OCR
    private var cachedOcrPostProcessor: OcrPostProcessor = OcrPostProcessor.AUTO
    private var cachedIsOnline: Boolean = true

    private val geminiClient = GeminiVisionClient(
        apiKeyProvider = { cachedGeminiKey },
        modelProvider = { cachedGeminiModel }
    )
    private val solarClient = UpstageSolarTranslatorClient(
        apiKeyProvider = { cachedUpstageKey },
        modelProvider = { cachedSolarModel }
    )

    private val _activeTab = MutableStateFlow(MainHomeTab.PRODUCT_TRANSLATE)
    val activeTab: StateFlow<MainHomeTab> = _activeTab.asStateFlow()

    val gemmaState: StateFlow<GemmaModelLoadState> = gemmaRuntime.gemmaState
    val partialDownloadBytes: StateFlow<Long> = gemmaRuntime.partialDownloadBytes
    val recoverableDownloadModel: StateFlow<RecoverableDownloadModel?> = gemmaRuntime.recoverableDownloadModel

    private val _productState = MutableStateFlow<ProductUiState>(ProductUiState.Idle)
    val productState: StateFlow<ProductUiState> = _productState.asStateFlow()

    private val _menuState = MutableStateFlow(MenuCalculatorUiState())
    val menuState: StateFlow<MenuCalculatorUiState> = _menuState.asStateFlow()

    private val _changeState = MutableStateFlow(
        ChangeCalculatorUiState(
            wallet = walletRepository.wallet.value,
            goal = walletRepository.selectedGoal.value,
            canUndo = walletRepository.canUndo.value
        )
    )
    val changeState: StateFlow<ChangeCalculatorUiState> = _changeState.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private var visionTaskJob: Job? = null
    private var lastProductSourceUri: Uri? = null
    private var lastProductSourceBitmap: Bitmap? = null
    private var lastProductPreparedBytes: ByteArray? = null
    private var lastProductPreparedPreview: Bitmap? = null

    init {
        gemmaRuntime.refreshModelStatus()
        viewModelScope.launch {
            gemmaRuntime.toastEvents.collect { msg ->
                _toastEvents.tryEmit(msg)
            }
        }
        // Load the bundled OCR model off the main thread so the first photo is instant.
        viewModelScope.launch(Dispatchers.Default) { OcrTextRecognizer.warmUp() }
    }

    fun selectTab(tab: MainHomeTab) {
        _activeTab.value = tab
    }

    fun syncSettings(
        effectiveGeminiApiKey: String,
        krwPer1000Vnd: Double,
        effectiveUpstageApiKey: String = cachedUpstageKey,
        solarModel: SolarModel = cachedSolarModel,
        geminiModel: GeminiModel = cachedGeminiModel,
        visionPipeline: VisionPipeline = cachedPipeline,
        ocrPostProcessor: OcrPostProcessor = cachedOcrPostProcessor,
        isOnline: Boolean = cachedIsOnline
    ) {
        val becameOnline = isOnline && !cachedIsOnline
        cachedGeminiKey = effectiveGeminiApiKey
        cachedUpstageKey = effectiveUpstageApiKey
        cachedSolarModel = solarModel
        cachedGeminiModel = geminiModel
        cachedPipeline = visionPipeline
        cachedOcrPostProcessor = ocrPostProcessor
        cachedIsOnline = isOnline
        _menuState.update { it.copy(krwPer1000Vnd = krwPer1000Vnd) }
        _changeState.update { it.copy(krwPer1000Vnd = krwPer1000Vnd) }
        if (isOnline && (becameOnline || effectiveGeminiApiKey.isNotBlank())) {
            if (effectiveGeminiApiKey.isNotBlank() &&
                (visionPipeline == VisionPipeline.VLM_PRECISE || ocrPostProcessor == OcrPostProcessor.GEMINI)
            ) {
                GeminiVisionClient.warmUpConnection()
            }
            solarClient.warmUpConnection()
        }
    }

    // -------------------------------------------------------------------------
    // Fast pipeline helpers: OCR -> (glossary) -> text LLM (Solar online / Gemma text offline)
    // -------------------------------------------------------------------------

    private data class LlmReply(val text: String, val engineLabel: String)

    /**
     * Text-only completion routed by the user's "OCR 후 번역·정리 모델" choice:
     * - AUTO: Upstage Solar when online with a key, otherwise on-device Gemma.
     * - SOLAR / GEMINI: that cloud model (text only, no image tokens), falling back to Gemma.
     * - GEMMA: on-device Gemma only (no network, no API cost).
     * Gemma runs in text mode (no vision encoder, no image prefill). Returns `null` when no
     * engine is available.
     */
    private suspend fun completeWithTextLlm(
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int
    ): LlmReply? {
        val useSolar = cachedOcrPostProcessor == OcrPostProcessor.AUTO || cachedOcrPostProcessor == OcrPostProcessor.SOLAR
        if (cachedIsOnline && useSolar && cachedUpstageKey.isNotBlank()) {
            try {
                val text = solarClient.completePlainText(systemPrompt, userPrompt, maxTokens)
                return LlmReply(text, cachedSolarModel.shortBadge)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fall through to on-device Gemma.
            }
        }
        if (cachedIsOnline && cachedOcrPostProcessor == OcrPostProcessor.GEMINI && cachedGeminiKey.isNotBlank()) {
            try {
                val text = geminiClient.completePlainText(systemPrompt, userPrompt, maxTokens)
                return LlmReply(text, cachedGeminiModel.shortBadge)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fall through to on-device Gemma.
            }
        }
        val installed = withContext(Dispatchers.IO) { modelFileManager.findInstalledModel() } ?: return null
        val (text, backend) = engineManager.generateText(
            modelPath = installed.absolutePath,
            systemInstruction = systemPrompt,
            userPrompt = userPrompt,
            maxOutputTokens = maxTokens
        )
        return LlmReply(text, "Gemma 4 · ${backend.badgeLabel}")
    }

    private suspend fun ocrMenuRowsFromBitmap(bitmap: Bitmap): List<OcrMenuRow> {
        val ocr = OcrTextRecognizer.recognize(bitmap)
        return withContext(Dispatchers.Default) { MenuOcrParser.parse(ocr.lines) }
    }

    /**
     * Instant first pass: glossary translation + category. Returns DTOs plus the names that
     * still need an LLM translation.
     */
    private fun provisionalMenuItems(rows: List<OcrMenuRow>): Pair<List<ParsedMenuItemDto>, List<String>> {
        val pending = linkedSetOf<String>()
        val items = rows.mapIndexed { index, row ->
            val hit = VietnameseMenuGlossary.lookup(row.originalName)
            if (hit == null || !hit.complete) pending += row.originalName
            ParsedMenuItemDto(
                id = "item_${index + 1}",
                category = VietnameseMenuGlossary.inferCategory(row.originalName),
                originalName = row.originalName,
                translatedName = hit?.korean ?: row.originalName,
                price = row.price,
                needsReview = row.needsReview
            )
        }
        return items to pending.toList()
    }

    /** Translates all unknown names in as few LLM calls as possible (numbered-line batches). */
    private suspend fun translateMenuNamesBatched(names: List<String>): Pair<Map<String, String>, String?> {
        if (names.isEmpty()) return emptyMap<String, String>() to null
        val chunks = names.chunked(MENU_NAME_BATCH_SIZE)
        val replies = coroutineScope {
            chunks.map { chunk ->
                async {
                    val prompt = chunk.mapIndexed { i, name -> "${i + 1}. $name" }.joinToString("\n")
                    val reply = completeWithTextLlm(
                        systemPrompt = MENU_NAMES_SYSTEM_PROMPT,
                        userPrompt = prompt,
                        maxTokens = (chunk.size * 28 + 32).coerceAtMost(1024)
                    )
                    chunk to reply
                }
            }.awaitAll()
        }
        val result = mutableMapOf<String, String>()
        var label: String? = null
        val lineRegex = Regex("""^\s*(\d+)\s*[.)\]:\-]\s*(.+)$""")
        for ((chunk, reply) in replies) {
            reply ?: continue
            label = reply.engineLabel
            VisionOutputParsers.sanitizeModelOutput(reply.text).lines().forEach { line ->
                val m = lineRegex.find(line) ?: return@forEach
                val idx = m.groupValues[1].toIntOrNull()?.minus(1) ?: return@forEach
                val translated = m.groupValues[2].trim().trim('"', '*').trim()
                if (idx in chunk.indices && translated.isNotBlank()) {
                    result[chunk[idx]] = translated
                }
            }
        }
        return result to label
    }

    /**
     * Shows OCR rows immediately (glossary names), then fills in LLM translations progressively.
     * Returns the number of newly added items.
     */
    private suspend fun publishFastMenuRows(rows: List<OcrMenuRow>): Int {
        val (provisional, pendingNames) = provisionalMenuItems(rows)
        val baseBadge = VisionPipeline.FAST_OCR.shortBadge
        var addedIds: List<String> = emptyList()

        _menuState.update { current ->
            val merged = VisionOutputParsers.mergeMenuItems(
                existing = current.items,
                incoming = provisional,
                sourceBadge = if (pendingNames.isEmpty()) "$baseBadge · 내장 사전" else baseBadge
            )
            addedIds = merged.drop(current.items.size).map { it.id }
            current.copy(
                items = merged,
                isParsing = pendingNames.isNotEmpty(),
                parsingStatusText = if (pendingNames.isNotEmpty()) {
                    "메뉴 ${merged.size - current.items.size}개 인식 완료 · 메뉴명 ${pendingNames.size}개 번역 중..."
                } else {
                    ""
                },
                lastRouteLabel = baseBadge,
                errorBanner = null
            )
        }
        if (pendingNames.isEmpty()) return addedIds.size

        val (translations, engineLabel) = try {
            translateMenuNamesBatched(pendingNames)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyMap<String, String>() to null
        }
        val badge = if (engineLabel != null) "$baseBadge · $engineLabel" else "$baseBadge · 내장 사전"
        val idSet = addedIds.toSet()
        _menuState.update { current ->
            current.copy(
                items = current.items.map { item ->
                    if (item.id !in idSet) return@map item
                    val translated = translations[item.originalName]
                    item.copy(
                        translatedName = translated ?: item.translatedName,
                        sourceBadge = badge
                    )
                },
                isParsing = false,
                parsingStatusText = "",
                lastRouteLabel = badge,
                errorBanner = if (engineLabel == null && translations.isEmpty()) {
                    "메뉴와 가격은 읽었지만 번역 엔진(Upstage 키 또는 Gemma 4 모델)이 없어 일부 메뉴명은 원문으로 표시돼요."
                } else {
                    null
                }
            )
        }
        return addedIds.size
    }

    fun refreshGemmaModelStatus() {
        gemmaRuntime.refreshModelStatus()
    }

    fun startGemmaModelDownload() {
        gemmaRuntime.startModelDownload()
    }

    fun cancelGemmaModelDownload() {
        gemmaRuntime.cancelModelTransfer()
    }

    fun importGemmaModelFromUri(uri: Uri) {
        gemmaRuntime.importModelFromUri(uri)
    }

    fun restoreRecoverableDownloadModel() {
        gemmaRuntime.restoreRecoverableDownloadModel()
    }

    fun backupGemmaModelToDownloads() {
        gemmaRuntime.backupModelToDownloads()
    }

    fun preloadGemmaModel() {
        gemmaRuntime.preloadModel()
    }

    fun unloadGemmaModel() {
        gemmaRuntime.unloadModel()
    }

    fun deleteGemmaModel() {
        gemmaRuntime.deleteModel()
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

                if (cachedPipeline == VisionPipeline.FAST_OCR) {
                    _productState.value = ProductUiState.Analyzing(
                        croppedPreview = prepared.previewBitmap,
                        engineLabel = "온디바이스 OCR로 글자 읽는 중"
                    )
                    val fastResult = runFastProductPipeline(prepared.previewBitmap)
                    if (fastResult != null) {
                        _productState.value = ProductUiState.Result(
                            croppedPreview = prepared.previewBitmap,
                            summary = fastResult.first,
                            sourceUri = current.sourceUri,
                            bitmapForRecrop = current.bitmap,
                            engineLabel = fastResult.second
                        )
                        return@launch
                    }
                    // No readable text (or no text engine) -> fall back to the image VLM below.
                }

                val installed = withContext(Dispatchers.IO) { modelFileManager.findInstalledModel() }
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

    /**
     * OCR -> text LLM product summary. Returns `null` if OCR found too little text or no text
     * engine is available, so the caller can fall back to the full VLM path.
     */
    private suspend fun runFastProductPipeline(bitmap: Bitmap): Pair<ProductTranslationSummary, String>? {
        val ocr = try {
            OcrTextRecognizer.recognize(bitmap)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        if (ocr.letterCount < MIN_PRODUCT_OCR_LETTERS) return null

        val current = _productState.value
        if (current is ProductUiState.Analyzing) {
            _productState.value = current.copy(engineLabel = "읽은 글자 ${ocr.letterCount}자 번역 중")
        }
        val ocrText = ocr.fullText.take(MAX_PRODUCT_OCR_CHARS)
        val reply = try {
            completeWithTextLlm(
                systemPrompt = PRODUCT_FROM_TEXT_SYSTEM_PROMPT,
                userPrompt = "라벨 OCR 텍스트:\n$ocrText",
                maxTokens = PRODUCT_FROM_TEXT_MAX_TOKENS
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null

        val summary = VisionOutputParsers.parseProductSummaryOrNull(reply.text) ?: return null
        val withOriginal = if (summary.originalText.isBlank()) summary.copy(originalText = ocrText) else summary
        return withOriginal to "${VisionPipeline.FAST_OCR.shortBadge} → ${reply.engineLabel}"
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
                engineLabel = "${cachedGeminiModel.shortBadge} 클라우드 임시 번역"
            )
            try {
                val summary = geminiClient.analyzeProductImageCloudFallback(bytes)
                _productState.value = ProductUiState.Result(
                    croppedPreview = preview,
                    summary = summary,
                    sourceUri = sourceUri,
                    bitmapForRecrop = lastProductSourceBitmap,
                    engineLabel = "${cachedGeminiModel.shortBadge} (임시 온라인)"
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
        cachedIsOnline = isOnline
        visionTaskJob?.cancel()

        // Fast pipeline: whole pages, no cropping, OCR in parallel -> deterministic price parsing
        // -> glossary -> one batched text-LLM call. Falls back to the original flow if nothing parses.
        if (cachedPipeline == VisionPipeline.FAST_OCR && !forceOfflineCrop) {
            visionTaskJob = viewModelScope.launch {
                _menuState.update {
                    it.copy(
                        isParsing = true,
                        parsingStatusText = "메뉴판 ${uris.size}장 온디바이스 OCR 판독 중...",
                        errorBanner = null
                    )
                }
                val rows = try {
                    coroutineScope {
                        uris.map { uri ->
                            async {
                                val bitmap = VisionImageProcessor.loadUprightBitmap(
                                    appContext,
                                    uri,
                                    decodeMaxLongEdge = FAST_MENU_DECODE_LONG_EDGE
                                )
                                try {
                                    ocrMenuRowsFromBitmap(bitmap)
                                } finally {
                                    bitmap.recycle()
                                }
                            }
                        }.awaitAll().flatten()
                    }
                } catch (e: CancellationException) {
                    _menuState.update { it.copy(isParsing = false, parsingStatusText = "") }
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }

                if (rows.isEmpty()) {
                    _menuState.update { it.copy(isParsing = false, parsingStatusText = "") }
                    // Only spend Gemini image credits when the user explicitly chose Gemini;
                    // otherwise fall back to crop + on-device Gemma.
                    val allowGeminiImage = cachedOcrPostProcessor == OcrPostProcessor.GEMINI
                    _toastEvents.tryEmit("OCR로 메뉴·가격을 찾지 못해 정밀 분석으로 전환합니다.")
                    runLegacyMenuFlow(uris, isOnline, effectiveGeminiApiKey, forceOfflineCrop = !allowGeminiImage)
                    return@launch
                }

                try {
                    val added = publishFastMenuRows(rows)
                    _toastEvents.tryEmit(
                        if (added > 0) "메뉴 ${added}개 항목을 추가했습니다." else "중복 항목을 제외했습니다."
                    )
                } catch (e: CancellationException) {
                    _menuState.update { it.copy(isParsing = false, parsingStatusText = "") }
                    throw e
                }
            }
            return
        }

        runLegacyMenuFlow(uris, isOnline, effectiveGeminiApiKey, forceOfflineCrop)
    }

    /** Original (precise) flow: Gemini Vision online, or crop + on-device Gemma VLM offline. */
    private fun runLegacyMenuFlow(
        uris: List<Uri>,
        isOnline: Boolean,
        effectiveGeminiApiKey: String,
        forceOfflineCrop: Boolean
    ) {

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
                    parsingStatusText = "메뉴판 ${uris.size}장 최적화(1536px · JPEG 80%) 및 ${cachedGeminiModel.shortBadge} 분석 중...",
                    errorBanner = null
                )
            }
            try {
                // Prepare all pages in parallel (decode + resize + JPEG) instead of one by one.
                val compressedJpegs = coroutineScope {
                    uris.map { uri ->
                        async {
                            VisionImageProcessor.prepareMenuPageForOnlineGemini(
                                context = appContext,
                                uri = uri,
                                maxLongEdge = ImageCropMath.ONLINE_MENU_MAX_LONG_EDGE,
                                jpegQuality = ImageCropMath.ONLINE_MENU_JPEG_QUALITY
                            ).jpegBytes
                        }
                    }.awaitAll()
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
                        sourceBadge = cachedGeminiModel.shortBadge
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
                        lastRouteLabel = cachedGeminiModel.shortBadge,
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

        if (cachedPipeline == VisionPipeline.FAST_OCR) {
            _menuState.update {
                it.copy(
                    pendingCropBitmap = null,
                    pendingCropSourceUri = null,
                    isParsing = true,
                    parsingStatusText = "크롭 영역 온디바이스 OCR 판독 중...",
                    errorBanner = null
                )
            }
            visionTaskJob?.cancel()
            visionTaskJob = viewModelScope.launch {
                val rows = try {
                    val bounds = ImageCropMath.mapNormalizedToPixels(cropRect, sourceBitmap.width, sourceBitmap.height)
                    val cropped = withContext(Dispatchers.Default) {
                        Bitmap.createBitmap(sourceBitmap, bounds.left, bounds.top, bounds.width, bounds.height)
                    }
                    ocrMenuRowsFromBitmap(cropped)
                } catch (e: CancellationException) {
                    _menuState.update { it.copy(isParsing = false, parsingStatusText = "") }
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                if (rows.isNotEmpty()) {
                    val added = publishFastMenuRows(rows)
                    _toastEvents.tryEmit(
                        if (added > 0) "${added}개 항목 누적 완료! '+ 메뉴 더 찍기'로 계속 추가할 수 있습니다."
                        else "중복 항목을 제외했습니다."
                    )
                } else {
                    _menuState.update { it.copy(isParsing = false, parsingStatusText = "") }
                    runVlmMenuSectionCrop(sourceBitmap, cropRect)
                }
            }
            return
        }
        runVlmMenuSectionCrop(sourceBitmap, cropRect)
    }

    private fun runVlmMenuSectionCrop(sourceBitmap: Bitmap, cropRect: NormalizedRect) {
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

    // -------------------------------------------------------------------------
    // Mode 4: VND Arithmetic Calculator, Wallet & Optimal Change/Payment Calculator
    // -------------------------------------------------------------------------

    fun selectChangeSubTab(subTab: ChangeSubTab) {
        _changeState.update { it.copy(selectedSubTab = subTab) }
    }

    fun onCalculatorDigit(digit: Char) {
        val nextCalc = VndAmountCalculator.appendDigit(_changeState.value.calculator, digit)
        syncChangeState(calculator = nextCalc, lastAppliedNotice = null)
    }

    fun onCalculatorTripleZero() {
        val nextCalc = VndAmountCalculator.appendTripleZero(_changeState.value.calculator)
        syncChangeState(calculator = nextCalc, lastAppliedNotice = null)
    }

    fun onCalculatorDecimal() {
        val nextCalc = VndAmountCalculator.appendDecimal(_changeState.value.calculator)
        syncChangeState(calculator = nextCalc, lastAppliedNotice = null)
    }

    fun onCalculatorOperator(operator: CalculatorOperator) {
        val nextCalc = VndAmountCalculator.appendOperator(_changeState.value.calculator, operator)
        syncChangeState(calculator = nextCalc, lastAppliedNotice = null)
    }

    fun onCalculatorParenthesis() {
        val nextCalc = VndAmountCalculator.appendSmartParenthesis(_changeState.value.calculator)
        syncChangeState(calculator = nextCalc, lastAppliedNotice = null)
    }

    fun onCalculatorBackspace() {
        val nextCalc = VndAmountCalculator.backspace(_changeState.value.calculator)
        syncChangeState(calculator = nextCalc, lastAppliedNotice = null)
    }

    fun onCalculatorClear() {
        syncChangeState(calculator = VndAmountCalculator.clear(), lastAppliedNotice = null)
    }

    fun onCalculatorEquals() {
        val committed = VndAmountCalculator.evaluateCommit(_changeState.value.calculator)
        syncChangeState(calculator = committed, lastAppliedNotice = null)
    }

    fun transferCalculatorToPayment() {
        val committed = VndAmountCalculator.evaluateCommit(_changeState.value.calculator)
        val payable = committed.payableAmountVnd
        if (payable <= 0L) {
            syncChangeState(calculator = committed, lastAppliedNotice = null)
            return
        }
        syncChangeState(
            selectedSubTab = ChangeSubTab.PAYMENT,
            calculator = committed,
            amountInput = payable.toString(),
            lastAppliedNotice = null
        )
    }

    fun applyCalculatorPaymentDirectly(recommendation: PaymentRecommendation) {
        walletRepository.applyPayment(recommendation)
        val notice = buildPaymentAppliedNotice(recommendation)
        syncChangeState(
            calculator = VndAmountCalculator.clear(),
            amountInput = "",
            lastAppliedNotice = notice
        )
        _toastEvents.tryEmit(notice)
    }

    fun setWalletBillCount(denom: VndDenomination, count: Int) {
        walletRepository.setBillCount(denom, count)
        syncChangeState(lastAppliedNotice = null)
    }

    fun adjustWalletBillCount(denom: VndDenomination, delta: Int) {
        walletRepository.adjustBillCount(denom, delta)
        syncChangeState(lastAppliedNotice = null)
    }

    fun setPaymentGoal(goal: PaymentGoal) {
        walletRepository.setSelectedGoal(goal)
        syncChangeState(goal = goal, lastAppliedNotice = _changeState.value.lastAppliedNotice)
    }

    fun setPaymentAmountInput(rawInput: String) {
        // Keep raw digits in state so OutlinedTextField cursor never jumps;
        // support pasting formatted strings like "35k" or "120.000".
        val hasShorthandOrFormat = rawInput.any { it == 'k' || it == 'K' || it == ',' || it == '.' || it == ' ' || it == '₫' || it == 'đ' }
        val normalizedInput = if (hasShorthandOrFormat) {
            val parsed = VndChangeCalculator.parseAmountInput(rawInput)
            if (parsed > 0L) parsed.toString() else ""
        } else {
            rawInput.filter { it.isDigit() }.take(9)
        }
        syncChangeState(amountInput = normalizedInput, lastAppliedNotice = null)
    }

    fun appendPaymentZeros() {
        val current = _changeState.value.parsedAmountVnd
        if (current <= 0L) return
        val next = (current * 1000L).coerceAtMost(VndChangeCalculator.MAX_SUPPORTED_AMOUNT_VND)
        syncChangeState(amountInput = next.toString(), lastAppliedNotice = null)
    }

    fun addQuickPaymentAmount(deltaVnd: Long) {
        val current = _changeState.value.parsedAmountVnd
        val next = (current + deltaVnd).coerceIn(0L, VndChangeCalculator.MAX_SUPPORTED_AMOUNT_VND)
        syncChangeState(amountInput = if (next > 0L) next.toString() else "", lastAppliedNotice = null)
    }

    fun clearPaymentAmount() {
        syncChangeState(amountInput = "", lastAppliedNotice = null)
    }

    fun applyRecommendedPayment(recommendation: PaymentRecommendation) {
        walletRepository.applyPayment(recommendation)
        val notice = buildPaymentAppliedNotice(recommendation)
        val currentCalc = _changeState.value.calculator
        val nextCalc = if (currentCalc.payableAmountVnd == recommendation.requestedAmountVnd) {
            VndAmountCalculator.clear()
        } else {
            currentCalc
        }
        syncChangeState(
            calculator = nextCalc,
            amountInput = "",
            lastAppliedNotice = notice
        )
        _toastEvents.tryEmit(notice)
    }

    fun undoWalletChange() {
        if (walletRepository.undoLastPayment()) {
            syncChangeState(lastAppliedNotice = null)
            _toastEvents.tryEmit("직전 지갑 상태로 되돌렸어요.")
        }
    }

    fun clearWallet() {
        val wasEmpty = walletRepository.wallet.value.isEmpty
        walletRepository.clearWallet()
        syncChangeState(lastAppliedNotice = if (wasEmpty) null else "지갑을 비웠어요.")
    }

    fun openChangeCalculatorWithAmount(amountVnd: Long) {
        val sanitized = amountVnd.coerceIn(0L, VndChangeCalculator.MAX_SUPPORTED_AMOUNT_VND)
        syncChangeState(
            selectedSubTab = ChangeSubTab.PAYMENT,
            calculator = if (sanitized > 0L) VndAmountCalculator.seedAmount(sanitized) else _changeState.value.calculator,
            amountInput = if (sanitized > 0L) sanitized.toString() else "",
            lastAppliedNotice = null
        )
        _activeTab.value = MainHomeTab.CHANGE_CALCULATOR
    }

    private fun buildPaymentAppliedNotice(recommendation: PaymentRecommendation): String =
        if (recommendation.isExactPayment) {
            "지갑에서 ${formatVndForToast(recommendation.paidAmountVnd)}동을 차감했어요."
        } else {
            "결제 반영 완료 · 거스름돈 ${formatVndForToast(recommendation.changeAmountVnd)}동을 지갑에 더했어요."
        }

    private fun syncChangeState(
        selectedSubTab: ChangeSubTab = _changeState.value.selectedSubTab,
        calculator: VndCalculatorState = _changeState.value.calculator,
        goal: PaymentGoal = walletRepository.selectedGoal.value,
        amountInput: String = _changeState.value.amountInput,
        lastAppliedNotice: String? = _changeState.value.lastAppliedNotice
    ) {
        val wallet = walletRepository.wallet.value
        val parsedAmount = VndChangeCalculator.parseAmountInput(amountInput)
        val result = VndChangeCalculator.calculate(
            wallet = wallet,
            amountToPayVnd = parsedAmount,
            goal = goal
        )
        val calcPreview = VndChangeCalculator.calculate(
            wallet = wallet,
            amountToPayVnd = calculator.payableAmountVnd,
            goal = goal
        )
        _changeState.update { current ->
            current.copy(
                selectedSubTab = selectedSubTab,
                calculator = calculator,
                calculatorPreviewResult = calcPreview,
                wallet = wallet,
                goal = goal,
                amountInput = amountInput,
                parsedAmountVnd = parsedAmount,
                canUndo = walletRepository.canUndo.value,
                lastAppliedNotice = lastAppliedNotice,
                result = result
            )
        }
    }

    private fun formatVndForToast(value: Long): String =
        java.text.NumberFormat.getNumberInstance(java.util.Locale.US).format(value)

    override fun onCleared() {
        visionTaskJob?.cancel()
        super.onCleared()
    }

    private companion object {
        const val MIN_PRODUCT_OCR_LETTERS = 6
        const val MAX_PRODUCT_OCR_CHARS = 1500
        const val PRODUCT_FROM_TEXT_MAX_TOKENS = 320
        const val MENU_NAME_BATCH_SIZE = 30
        const val FAST_MENU_DECODE_LONG_EDGE = 2048

        val PRODUCT_FROM_TEXT_SYSTEM_PROMPT = """
            너는 베트남 여행자를 돕는 상품 라벨 번역기야. 입력은 상품 포장에서 OCR로 읽은 베트남어/영어 텍스트야(오타가 있을 수 있음).
            텍스트에 근거한 정보만 사용하고 추측하지 마.
            아래 3개 키를 가진 JSON 객체 하나만 한국어로 출력해:
            {"product_name_and_type":"상품명 및 종류","key_features":"핵심 특징·맛·용도 1~2줄","precautions":"알레르기 성분·고수(rau mùi/ngò)·땅콩·갑각류·매운맛·사용법 등. 없으면 '특이 주의 성분 표기 없음 (원문 재확인 권장)'"}
        """.trimIndent()

        val MENU_NAMES_SYSTEM_PROMPT = """
            너는 베트남 식당 메뉴 번역기야. 번호가 붙은 베트남어 메뉴명을 한국인 여행객이 바로 이해하는 짧고 자연스러운 한국어 메뉴명으로 번역해.
            입력과 같은 번호를 유지해 '번호. 한국어 메뉴명' 형식으로 한 줄씩만 출력하고, 다른 설명은 쓰지 마.
        """.trimIndent()
    }
}
