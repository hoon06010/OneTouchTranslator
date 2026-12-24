package com.onetouch.translator.vision

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Owns the single LiteRT-LM `Engine` instance for on-device `Gemma 4 E4B` multimodal inference.
 *
 * Threading & lifecycle invariants (required by LiteRT-LM):
 * - All `Engine` and `Conversation` calls execute on a dedicated single-thread executor under [mutex].
 * - `Engine.initialize()` always tries `Backend.GPU()` first and automatically falls back to `Backend.CPU()`.
 * - Never calls `close()` on an `Engine` whose `initialize()` threw.
 * - Each multimodal request creates and closes its own one-shot `Conversation` in a `finally` block
 *   so image tokens do not accumulate across scans.
 */
class GemmaLiteRtEngineManager(
    context: Context,
    private val onStateChanged: (GemmaModelLoadState) -> Unit
) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "GemmaLiteRtEngineThread").apply { isDaemon = true }
    }
    private val engineDispatcher = executor.asCoroutineDispatcher()
    private val lifecycleScope = CoroutineScope(SupervisorJob() + engineDispatcher)
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var loadedModelPath: String? = null
    private var activeBackend: GemmaActiveBackend? = null
    private var activeConversation: Conversation? = null

    suspend fun ensureLoaded(modelPath: String): GemmaActiveBackend = withContext(engineDispatcher) {
        mutex.withLock {
            val currentEngine = engine
            val currentBackend = activeBackend
            if (currentEngine != null && loadedModelPath == modelPath && currentBackend != null) {
                return@withLock currentBackend
            }

            releaseLocked()
            return@withLock initializeWithGpuFallbackLocked(modelPath)
        }
    }

    suspend fun analyzeProductImage(
        modelPath: String,
        imageFilePath: String
    ): Pair<ProductTranslationSummary, GemmaActiveBackend> = withContext(engineDispatcher) {
        mutex.withLock {
            val backendUsed = ensureLoadedLocked(modelPath)
            val rawResponse = try {
                runMultimodalPromptLocked(
                    backend = backendUsed,
                    imageFilePath = imageFilePath,
                    systemInstruction = PRODUCT_SYSTEM_INSTRUCTION,
                    userPrompt = PRODUCT_USER_PROMPT,
                    responseJsonSchema = PRODUCT_RESPONSE_JSON_SCHEMA,
                    maxOutputTokens = 640
                )
            } catch (e: CancellationException) {
                throw e
            } catch (gpuFailure: Throwable) {
                if (backendUsed == GemmaActiveBackend.GPU) {
                    Log.w(TAG, "GPU multimodal inference failed; retrying on CPU fallback", gpuFailure)
                    releaseLocked()
                    val cpuBackend = initializeCpuOnlyLocked(modelPath)
                    val retryResponse = runMultimodalPromptLocked(
                        backend = cpuBackend,
                        imageFilePath = imageFilePath,
                        systemInstruction = PRODUCT_SYSTEM_INSTRUCTION,
                        userPrompt = PRODUCT_USER_PROMPT,
                        responseJsonSchema = PRODUCT_RESPONSE_JSON_SCHEMA,
                        maxOutputTokens = 640
                    )
                    return@withLock VisionOutputParsers.parseProductSummary(retryResponse) to cpuBackend
                }
                throw gpuFailure
            }

            VisionOutputParsers.parseProductSummary(rawResponse) to (activeBackend ?: backendUsed)
        }
    }

    suspend fun extractOfflineMenuSection(
        modelPath: String,
        imageFilePath: String
    ): Pair<MenuParseResponse, GemmaActiveBackend> = withContext(engineDispatcher) {
        mutex.withLock {
            val backendUsed = ensureLoadedLocked(modelPath)
            val rawResponse = try {
                runMultimodalPromptLocked(
                    backend = backendUsed,
                    imageFilePath = imageFilePath,
                    systemInstruction = MENU_SYSTEM_INSTRUCTION,
                    userPrompt = MENU_USER_PROMPT,
                    responseJsonSchema = MENU_RESPONSE_JSON_SCHEMA,
                    maxOutputTokens = 1024
                )
            } catch (e: CancellationException) {
                throw e
            } catch (gpuFailure: Throwable) {
                if (backendUsed == GemmaActiveBackend.GPU) {
                    Log.w(TAG, "GPU menu crop inference failed; retrying on CPU fallback", gpuFailure)
                    releaseLocked()
                    val cpuBackend = initializeCpuOnlyLocked(modelPath)
                    val retryResponse = runMultimodalPromptLocked(
                        backend = cpuBackend,
                        imageFilePath = imageFilePath,
                        systemInstruction = MENU_SYSTEM_INSTRUCTION,
                        userPrompt = MENU_USER_PROMPT,
                        responseJsonSchema = MENU_RESPONSE_JSON_SCHEMA,
                        maxOutputTokens = 1024
                    )
                    return@withLock VisionOutputParsers.parseMenuResponse(retryResponse) to cpuBackend
                }
                throw gpuFailure
            }

            VisionOutputParsers.parseMenuResponse(rawResponse) to (activeBackend ?: backendUsed)
        }
    }

    suspend fun unload(installedInfo: LocalModelFileInfo?) = withContext(engineDispatcher) {
        mutex.withLock {
            releaseLocked()
            if (installedInfo != null) {
                onStateChanged(GemmaModelLoadState.InstalledIdle(installedInfo.absolutePath, installedInfo.sizeBytes))
            } else {
                onStateChanged(GemmaModelLoadState.NotInstalled)
            }
        }
    }

    /**
     * Releases LiteRT-LM native resources safely on the owning single-thread scope.
     * Safe to invoke from `ViewModel.onCleared()` because it does not depend on `viewModelScope`.
     */
    fun shutdown() {
        lifecycleScope.launch {
            mutex.withLock {
                releaseLocked()
            }
            executor.shutdown()
        }.invokeOnCompletion {
            lifecycleScope.cancel()
        }
    }

    private fun ensureLoadedLocked(modelPath: String): GemmaActiveBackend {
        val currentEngine = engine
        val currentBackend = activeBackend
        if (currentEngine != null && loadedModelPath == modelPath && currentBackend != null) {
            return currentBackend
        }
        releaseLocked()
        return initializeWithGpuFallbackLocked(modelPath)
    }

    private fun initializeWithGpuFallbackLocked(modelPath: String): GemmaActiveBackend {
        val cacheDirPath = appContext.cacheDir.absolutePath

        // 1. Primary attempt: GPU Delegate for both text and vision encoders
        onStateChanged(GemmaModelLoadState.Loading(tryingGpu = true))
        try {
            val gpuConfig = EngineConfig(
                modelPath = modelPath,
                backend = Backend.GPU(),
                visionBackend = Backend.GPU(),
                maxNumImages = 1,
                cacheDir = cacheDirPath
            )
            val candidate = Engine(gpuConfig)
            candidate.initialize()
            // Store engine only after initialize() returns cleanly so close() is never called on a failed instance.
            engine = candidate
            loadedModelPath = modelPath
            activeBackend = GemmaActiveBackend.GPU
            onStateChanged(GemmaModelLoadState.Ready(GemmaActiveBackend.GPU, modelPath))
            return GemmaActiveBackend.GPU
        } catch (gpuError: Throwable) {
            Log.w(TAG, "LiteRT-LM GPU initialization failed; falling back to CPU backend", gpuError)
        }

        // 2. Fallback: CPU backend
        return initializeCpuOnlyLocked(modelPath)
    }

    private fun initializeCpuOnlyLocked(modelPath: String): GemmaActiveBackend {
        val cacheDirPath = appContext.cacheDir.absolutePath
        onStateChanged(GemmaModelLoadState.Loading(tryingGpu = false))
        try {
            val cpuConfig = EngineConfig(
                modelPath = modelPath,
                backend = Backend.CPU(),
                visionBackend = Backend.CPU(),
                maxNumImages = 1,
                cacheDir = cacheDirPath
            )
            val candidate = Engine(cpuConfig)
            candidate.initialize()
            engine = candidate
            loadedModelPath = modelPath
            activeBackend = GemmaActiveBackend.CPU_FALLBACK
            onStateChanged(GemmaModelLoadState.Ready(GemmaActiveBackend.CPU_FALLBACK, modelPath))
            return GemmaActiveBackend.CPU_FALLBACK
        } catch (cpuError: Throwable) {
            val message = cpuError.message?.takeIf { it.isNotBlank() }
                ?: "Gemma 4 E4B 모델 초기화에 실패했습니다. 기기 메모리 여유 공간과 모델 파일을 확인해 주세요."
            onStateChanged(GemmaModelLoadState.Error(message = message, hasModelFile = true))
            throw IllegalStateException(message, cpuError)
        }
    }

    private suspend fun runMultimodalPromptLocked(
        backend: GemmaActiveBackend,
        imageFilePath: String,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String,
        maxOutputTokens: Int
    ): String {
        val liveEngine = checkNotNull(engine) { "Gemma 4 E4B 엔진이 아직 로드되지 않았습니다." }
        onStateChanged(GemmaModelLoadState.Inferring(backend))

        val conversationConfig = ConversationConfig(
            systemInstruction = Contents.of(systemInstruction),
            samplerConfig = SamplerConfig(topK = 10, topP = 0.9, temperature = 0.2),
            maxOutputToken = maxOutputTokens,
            thinkingConfig = ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0)
        )

        val conversation = liveEngine.createConversation(conversationConfig)
        activeConversation = conversation

        return try {
            val contents = Contents.of(
                Content.ImageFile(imageFilePath),
                Content.Text(userPrompt)
            )
            val replyBuilder = StringBuilder()
            try {
                conversation.sendMessageAsync(
                    contents = contents,
                    responseFormat = ResponseFormat.json(responseJsonSchema)
                ).collect { chunk ->
                    replyBuilder.append(chunk.toString())
                }
            } catch (e: CancellationException) {
                runCatching { conversation.cancelProcess() }
                throw e
            } catch (formatError: Throwable) {
                // Retry unconstrained on the same fresh conversation if JSON grammar constraint fails on this build.
                Log.w(TAG, "ResponseFormat.json failed; retrying unconstrained multimodal prompt", formatError)
                replyBuilder.clear()
                conversation.sendMessageAsync(contents = contents).collect { chunk ->
                    replyBuilder.append(chunk.toString())
                }
            }
            replyBuilder.toString()
        } finally {
            runCatching { conversation.close() }
            activeConversation = null
            val path = loadedModelPath
            val currentBackend = activeBackend
            if (path != null && currentBackend != null) {
                onStateChanged(GemmaModelLoadState.Ready(currentBackend, path))
            }
        }
    }

    private fun releaseLocked() {
        val convo = activeConversation
        activeConversation = null
        if (convo != null) {
            runCatching { convo.cancelProcess() }
            runCatching { convo.close() }
        }
        val currentEngine = engine
        engine = null
        loadedModelPath = null
        activeBackend = null
        if (currentEngine != null) {
            runCatching { currentEngine.close() }
        }
    }

    private companion object {
        const val TAG = "GemmaLiteRtEngine"

        val PRODUCT_SYSTEM_INSTRUCTION = """
            당신은 베트남 여행자를 돕는 온디바이스 상품 라벨 번역기입니다.
            반드시 이미지에 실제로 보이는 베트남어/영어 텍스트와 시각 정보만 근거로 자연스러운 한국어로 요약하세요.
            보이지 않는 성분이나 효능을 추측하거나 지어내지 마세요.
            반드시 지정된 JSON 객체만 출력하세요.
        """.trimIndent()

        val PRODUCT_USER_PROMPT = """
            첨부된 베트남 상품 사진(크롭 영역)을 읽고 아래 4개 필드를 가진 JSON으로만 응답하세요:
            - "product_name_and_type": 상품명 및 종류 (예: 코코넛 크래커 / 비듬 방지 샴푸)
            - "key_features": 핵심 특징·맛·용도 (1~2줄 간결 요약)
            - "precautions": 주의사항 (알레르기 유발 성분, 고수(rau mùi/ngò) 포함 여부, 땅콩/갑각류/매운맛, 사용법·보관법 등. 확인되지 않으면 "특이 주의 성분 표기 없음 (원문 재확인 권장)")
            - "original_text": 이미지에서 읽은 주요 베트남어 원문
        """.trimIndent()

        val PRODUCT_RESPONSE_JSON_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "product_name_and_type": { "type": "string" },
                "key_features": { "type": "string" },
                "precautions": { "type": "string" },
                "original_text": { "type": "string" }
              },
              "required": ["product_name_and_type", "key_features", "precautions", "original_text"]
            }
        """.trimIndent()

        val MENU_SYSTEM_INSTRUCTION = """
            당신은 베트남 식당 메뉴판을 추출하는 온디바이스 파서입니다.
            크롭된 영역에 보이는 메뉴 항목 3~5개만 정확히 읽고 JSON으로 반환하세요.
            보이지 않는 항목은 절대 지어내지 마세요.
            가격이 "35k" 또는 "35.000"처럼 표기된 경우 전체 정수 VND(예: 35000)로 변환하세요.
            글자나 가격이 흐리거나 애매하면 "needs_review": true 로 설정하세요.
        """.trimIndent()

        val MENU_USER_PROMPT = """
            이 메뉴판 부분 이미지에서 읽히는 메뉴(최대 5개)를 아래 JSON 스키마로만 출력하세요:
            {
              "currency": "VND",
              "items": [
                {
                  "id": "item_1",
                  "category": "음료",
                  "original_name": "Cà phê sữa đá",
                  "translated_name": "연유 아이스 커피",
                  "price": 35000,
                  "needs_review": false
                }
              ]
            }
        """.trimIndent()

        val MENU_RESPONSE_JSON_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "currency": { "type": "string" },
                "items": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "id": { "type": "string" },
                      "category": { "type": "string" },
                      "original_name": { "type": "string" },
                      "translated_name": { "type": "string" },
                      "price": { "type": "integer" },
                      "needs_review": { "type": "boolean" }
                    },
                    "required": ["id", "category", "original_name", "translated_name", "price", "needs_review"]
                  }
                }
              },
              "required": ["currency", "items"]
            }
        """.trimIndent()
    }
}
