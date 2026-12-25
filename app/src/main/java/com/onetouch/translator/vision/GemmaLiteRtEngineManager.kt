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
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.network.TranslationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

internal data class LiteRtEngineSpec(
    val modelPath: String,
    val backend: GemmaActiveBackend,
    val maxNumTokens: Int,
    val maxNumImages: Int,
    val cacheDir: String
)

internal data class LiteRtConversationSpec(
    val systemInstruction: String,
    val maxOutputTokens: Int,
    val enableResponseFormat: Boolean
)

internal interface LiteRtConversationHandle {
    suspend fun streamMultimodalReply(
        imageFilePath: String,
        userPrompt: String,
        responseJsonSchema: String?
    ): String

    suspend fun streamTextReply(
        userPrompt: String,
        responseJsonSchema: String?
    ): String {
        throw UnsupportedOperationException("streamTextReply not implemented")
    }

    fun cancelProcess()
    fun close()
}

internal interface LiteRtEngineHandle {
    fun createConversation(spec: LiteRtConversationSpec): LiteRtConversationHandle
    fun close()
}

internal fun interface LiteRtEngineFactory {
    fun createAndInitialize(spec: LiteRtEngineSpec): LiteRtEngineHandle
}

private class RealLiteRtConversationHandle(
    private val conversation: Conversation
) : LiteRtConversationHandle {

    override suspend fun streamMultimodalReply(
        imageFilePath: String,
        userPrompt: String,
        responseJsonSchema: String?
    ): String {
        val contents = Contents.of(
            Content.ImageFile(imageFilePath),
            Content.Text(userPrompt)
        )
        val format = responseJsonSchema?.let { schema -> ResponseFormat.json(schema) }
        val replyBuilder = StringBuilder()
        conversation.sendMessageStream(
            contents = contents,
            responseFormat = format
        ).collect { chunk ->
            replyBuilder.append(GemmaLiteRtEngineManager.extractTextFromMessage(chunk))
        }
        return replyBuilder.toString()
    }

    override suspend fun streamTextReply(
        userPrompt: String,
        responseJsonSchema: String?
    ): String {
        val contents = Contents.of(Content.Text(userPrompt))
        val format = responseJsonSchema?.let { schema -> ResponseFormat.json(schema) }
        val replyBuilder = StringBuilder()
        conversation.sendMessageStream(
            contents = contents,
            responseFormat = format
        ).collect { chunk ->
            replyBuilder.append(GemmaLiteRtEngineManager.extractTextFromMessage(chunk))
        }
        return replyBuilder.toString()
    }

    override fun cancelProcess() {
        conversation.cancelProcess()
    }

    override fun close() {
        conversation.close()
    }
}

private class RealLiteRtEngineHandle(
    private val engine: Engine
) : LiteRtEngineHandle {

    override fun createConversation(spec: LiteRtConversationSpec): LiteRtConversationHandle {
        val config = ConversationConfig(
            systemInstruction = Contents.of(spec.systemInstruction),
            samplerConfig = SamplerConfig(topK = 10, topP = 0.9, temperature = 0.2),
            maxOutputToken = spec.maxOutputTokens,
            thinkingConfig = ThinkingConfig(enableThinking = false, thinkingTokenBudget = 0),
            enableResponseFormat = spec.enableResponseFormat
        )
        return RealLiteRtConversationHandle(engine.createConversation(config))
    }

    override fun close() {
        engine.close()
    }
}

private object RealLiteRtEngineFactory : LiteRtEngineFactory {
    override fun createAndInitialize(spec: LiteRtEngineSpec): LiteRtEngineHandle {
        val (textBackend, visionBackend) = when (spec.backend) {
            GemmaActiveBackend.GPU -> Backend.GPU() to Backend.GPU()
            GemmaActiveBackend.HYBRID_GPU_VISION -> Backend.CPU() to Backend.GPU()
            GemmaActiveBackend.CPU_FALLBACK -> Backend.CPU() to Backend.CPU()
        }
        val config = EngineConfig(
            modelPath = spec.modelPath,
            backend = textBackend,
            visionBackend = visionBackend,
            maxNumTokens = spec.maxNumTokens,
            maxNumImages = spec.maxNumImages,
            cacheDir = spec.cacheDir
        )
        val candidate = Engine(config)
        // Store handle only after initialize() succeeds so close() is never invoked on a failed Engine.
        candidate.initialize()
        return RealLiteRtEngineHandle(candidate)
    }
}

/**
 * Owns the single LiteRT-LM `Engine` instance for on-device `Gemma 4 E4B` multimodal inference.
 *
 * Threading & lifecycle invariants (required by LiteRT-LM):
 * - All `Engine` and `Conversation` calls execute on a dedicated single-thread executor under [mutex].
 * - `Engine.initialize()` tries `GPU (text+vision)` -> `HYBRID_GPU_VISION (CPU text + GPU vision)` -> `CPU_FALLBACK`,
 *   with an explicit `maxNumTokens = 4096` cap to avoid 32K KV-cache OOM on mobile devices.
 * - Never calls `close()` on an `Engine` whose `initialize()` threw.
 * - Each multimodal attempt creates and closes its own fresh one-shot `Conversation` in a `finally` block
 *   (with `enableResponseFormat = true` when using `ResponseFormat.json`, and a brand-new unconstrained
 *   `Conversation` on retry) so failed turns never leave a dangling image in conversation history.
 */
class GemmaLiteRtEngineManager internal constructor(
    private val cacheDirProvider: () -> String,
    private val onStateChanged: (GemmaModelLoadState) -> Unit,
    private val engineFactory: LiteRtEngineFactory,
    dispatcher: CoroutineDispatcher? = null
) {
    constructor(
        context: Context,
        onStateChanged: (GemmaModelLoadState) -> Unit
    ) : this(
        cacheDirProvider = { context.applicationContext.cacheDir.absolutePath },
        onStateChanged = onStateChanged,
        engineFactory = RealLiteRtEngineFactory,
        dispatcher = null
    )

    private val ownedExecutor: ExecutorService? = if (dispatcher == null) {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "GemmaLiteRtEngineThread").apply { isDaemon = true }
        }
    } else {
        null
    }
    private val engineDispatcher: CoroutineDispatcher =
        dispatcher ?: checkNotNull(ownedExecutor).asCoroutineDispatcher()
    private val lifecycleScope = CoroutineScope(SupervisorJob() + engineDispatcher)
    private val mutex = Mutex()

    private var engine: LiteRtEngineHandle? = null
    private var loadedModelPath: String? = null
    private var activeBackend: GemmaActiveBackend? = null
    private var activeConversation: LiteRtConversationHandle? = null

    suspend fun ensureLoaded(modelPath: String): GemmaActiveBackend = withContext(engineDispatcher) {
        mutex.withLock {
            ensureLoadedLocked(modelPath)
        }
    }

    suspend fun analyzeProductImage(
        modelPath: String,
        imageFilePath: String
    ): Pair<ProductTranslationSummary, GemmaActiveBackend> = withContext(engineDispatcher) {
        validateInputImageFile(imageFilePath)
        mutex.withLock {
            executeWithCpuFallbackLocked(
                modelPath = modelPath,
                imageFilePath = imageFilePath,
                systemInstruction = PRODUCT_SYSTEM_INSTRUCTION,
                userPrompt = PRODUCT_USER_PROMPT,
                responseJsonSchema = PRODUCT_RESPONSE_JSON_SCHEMA,
                maxOutputTokens = PRODUCT_MAX_OUTPUT_TOKENS,
                emptyOutputErrorMessage = "온디바이스 모델이 상품 정보를 추출하지 못했습니다. 글자가 선명하게 보이도록 영역을 다시 크롭해 주세요.",
                parseAndValidate = { raw -> VisionOutputParsers.parseProductSummaryOrNull(raw) }
            )
        }
    }

    suspend fun extractOfflineMenuSection(
        modelPath: String,
        imageFilePath: String
    ): Pair<MenuParseResponse, GemmaActiveBackend> = withContext(engineDispatcher) {
        validateInputImageFile(imageFilePath)
        mutex.withLock {
            executeWithCpuFallbackLocked(
                modelPath = modelPath,
                imageFilePath = imageFilePath,
                systemInstruction = MENU_SYSTEM_INSTRUCTION,
                userPrompt = MENU_USER_PROMPT,
                responseJsonSchema = MENU_RESPONSE_JSON_SCHEMA,
                maxOutputTokens = MENU_MAX_OUTPUT_TOKENS,
                emptyOutputErrorMessage = "온디바이스 모델이 메뉴 응답을 생성하지 못했습니다. 3~5개 메뉴만 확대해 다시 크롭해 주세요.",
                parseAndValidate = { raw ->
                    if (VisionOutputParsers.isValidMenuJsonPayload(raw)) {
                        VisionOutputParsers.parseMenuResponse(raw)
                    } else {
                        null
                    }
                }
            )
        }
    }

    suspend fun translateText(
        modelPath: String,
        inputText: String,
        direction: TranslationDirection
    ): Pair<TranslationResult, GemmaActiveBackend> = withContext(engineDispatcher) {
        val cleaned = inputText.trim()
        require(cleaned.isNotEmpty()) { "번역할 텍스트를 입력해 주세요." }

        // Fast path: ask ONLY for the translated sentence (plain text). Echoing the source inside a
        // JSON object roughly doubled the decoded tokens, and constrained decoding forced a second
        // full inference whenever it failed.
        val userPrompt = cleaned

        mutex.withLock {
            executeWithCpuFallbackLocked(
                modelPath = modelPath,
                imageFilePath = null,
                systemInstruction = textTranslationSystemInstruction(direction),
                userPrompt = userPrompt,
                responseJsonSchema = null,
                maxOutputTokens = TEXT_TRANSLATION_MAX_OUTPUT_TOKENS,
                emptyOutputErrorMessage = "온디바이스 Gemma 4 모델이 번역 결과를 생성하지 못했습니다. 문장을 다시 입력해 주세요.",
                parseAndValidate = { raw ->
                    VisionOutputParsers.parseTextTranslationOrNull(
                        rawOutput = raw,
                        sourceInput = cleaned,
                        direction = direction
                    )
                }
            )
        }
    }

    /**
     * Generic single-pass, text-only generation (no image, no constrained decoding).
     * Used by the fast OCR -> text LLM pipeline for product summaries and batched menu-name translation.
     */
    suspend fun generateText(
        modelPath: String,
        systemInstruction: String,
        userPrompt: String,
        maxOutputTokens: Int
    ): Pair<String, GemmaActiveBackend> = withContext(engineDispatcher) {
        mutex.withLock {
            executeWithCpuFallbackLocked(
                modelPath = modelPath,
                imageFilePath = null,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt,
                responseJsonSchema = null,
                maxOutputTokens = maxOutputTokens,
                emptyOutputErrorMessage = "온디바이스 Gemma 4 모델이 응답을 생성하지 못했습니다.",
                parseAndValidate = { raw ->
                    VisionOutputParsers.sanitizeModelOutput(raw).takeIf { it.isNotBlank() }
                }
            )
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
            ownedExecutor?.shutdown()
        }.invokeOnCompletion {
            lifecycleScope.cancel()
        }
    }

    private suspend fun <T : Any> executeWithCpuFallbackLocked(
        modelPath: String,
        imageFilePath: String?,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String?,
        maxOutputTokens: Int,
        emptyOutputErrorMessage: String,
        parseAndValidate: (String) -> T?
    ): Pair<T, GemmaActiveBackend> {
        val backendUsed = ensureLoadedLocked(modelPath)
        return try {
            val result = runValidatedMultimodalPromptLocked(
                backend = backendUsed,
                imageFilePath = imageFilePath,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt,
                responseJsonSchema = responseJsonSchema,
                maxOutputTokens = maxOutputTokens,
                emptyOutputErrorMessage = emptyOutputErrorMessage,
                parseAndValidate = parseAndValidate
            )
            result to (activeBackend ?: backendUsed)
        } catch (e: CancellationException) {
            throw e
        } catch (gpuFailure: Throwable) {
            if (backendUsed != GemmaActiveBackend.CPU_FALLBACK) {
                Log.w(TAG, "Gemma inference on $backendUsed failed; retrying on CPU_FALLBACK", gpuFailure)
                releaseLocked()
                val cpuBackend = initializeCpuOnlyLocked(modelPath)
                val retryResult = runValidatedMultimodalPromptLocked(
                    backend = cpuBackend,
                    imageFilePath = imageFilePath,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    responseJsonSchema = responseJsonSchema,
                    maxOutputTokens = maxOutputTokens,
                    emptyOutputErrorMessage = emptyOutputErrorMessage,
                    parseAndValidate = parseAndValidate
                )
                return retryResult to cpuBackend
            }
            throw gpuFailure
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
        val cacheDirPath = cacheDirProvider()
        val hint = readBackendHint(cacheDirPath, modelPath)

        // 0. Skip attempts that previously failed on this device (stored hint, refreshed periodically).
        if (hint == GemmaActiveBackend.CPU_FALLBACK) {
            return initializeCpuOnlyLocked(modelPath)
        }

        // 1. Primary attempt: GPU Delegate for both text decoder and vision encoder.
        if (hint != GemmaActiveBackend.HYBRID_GPU_VISION) {
            onStateChanged(GemmaModelLoadState.Loading(tryingGpu = true))
            try {
                return initializeBackendLocked(
                    modelPath = modelPath,
                    cacheDirPath = cacheDirPath,
                    backend = GemmaActiveBackend.GPU
                )
            } catch (gpuError: Throwable) {
                Log.w(TAG, "LiteRT-LM full GPU initialization failed; trying CPU text + GPU vision hybrid", gpuError)
            }
        }

        // 2. Secondary attempt: CPU text decoder + GPU vision encoder (avoids 4B decoder GPU buffer limits).
        onStateChanged(GemmaModelLoadState.Loading(tryingGpu = true))
        try {
            return initializeBackendLocked(
                modelPath = modelPath,
                cacheDirPath = cacheDirPath,
                backend = GemmaActiveBackend.HYBRID_GPU_VISION
            )
        } catch (hybridError: Throwable) {
            Log.w(TAG, "LiteRT-LM hybrid GPU vision initialization failed; falling back to CPU backend", hybridError)
        }

        // 3. Universal fallback: CPU backend for both text and vision.
        return initializeCpuOnlyLocked(modelPath)
    }

    private fun backendHintFile(cacheDirPath: String): File = File(cacheDirPath, BACKEND_HINT_FILE_NAME)

    private fun readBackendHint(cacheDirPath: String, modelPath: String): GemmaActiveBackend? = runCatching {
        val file = backendHintFile(cacheDirPath)
        if (!file.isFile) return@runCatching null
        val parts = file.readText().split('\n')
        if (parts.size < 3 || parts[0] != modelPath) return@runCatching null
        val savedAt = parts[2].trim().toLongOrNull() ?: return@runCatching null
        if (System.currentTimeMillis() - savedAt > BACKEND_HINT_TTL_MS) return@runCatching null
        GemmaActiveBackend.entries.firstOrNull { it.name == parts[1].trim() }
    }.getOrNull()

    private fun writeBackendHint(modelPath: String, backend: GemmaActiveBackend) {
        runCatching {
            backendHintFile(cacheDirProvider())
                .writeText("$modelPath\n${backend.name}\n${System.currentTimeMillis()}")
        }
    }

    private fun initializeCpuOnlyLocked(modelPath: String): GemmaActiveBackend {
        val cacheDirPath = cacheDirProvider()
        onStateChanged(GemmaModelLoadState.Loading(tryingGpu = false))
        try {
            return initializeBackendLocked(
                modelPath = modelPath,
                cacheDirPath = cacheDirPath,
                backend = GemmaActiveBackend.CPU_FALLBACK
            )
        } catch (cpuError: Throwable) {
            val message = cpuError.message?.takeIf { it.isNotBlank() }
                ?: "Gemma 4 E4B 모델 초기화에 실패했습니다. 기기 메모리 여유 공간과 모델 파일을 확인해 주세요."
            onStateChanged(GemmaModelLoadState.Error(message = message, hasModelFile = true))
            throw IllegalStateException(message, cpuError)
        }
    }

    private fun initializeBackendLocked(
        modelPath: String,
        cacheDirPath: String,
        backend: GemmaActiveBackend
    ): GemmaActiveBackend {
        val candidate = engineFactory.createAndInitialize(
            LiteRtEngineSpec(
                modelPath = modelPath,
                backend = backend,
                maxNumTokens = DEFAULT_MAX_CONTEXT_TOKENS,
                maxNumImages = MAX_IMAGES_PER_CONVERSATION,
                cacheDir = cacheDirPath
            )
        )
        engine = candidate
        loadedModelPath = modelPath
        activeBackend = backend
        writeBackendHint(modelPath, backend)
        onStateChanged(GemmaModelLoadState.Ready(backend, modelPath))
        return backend
    }

    /**
     * Runs a one-shot multimodal request:
     * 1. First opens a fresh `Conversation(enableResponseFormat = true)` with `ResponseFormat.json(...)`.
     * 2. If constrained decoding throws OR produces output that fails [parseAndValidate], closes that
     *    conversation completely and opens a **new** `Conversation(enableResponseFormat = false)` so
     *    the retry never exceeds `maxNumImages = 1` or reuses a polluted native conversation history.
     */
    private suspend fun <T : Any> runValidatedMultimodalPromptLocked(
        backend: GemmaActiveBackend,
        imageFilePath: String?,
        systemInstruction: String,
        userPrompt: String,
        responseJsonSchema: String?,
        maxOutputTokens: Int,
        emptyOutputErrorMessage: String,
        parseAndValidate: (String) -> T?
    ): T {
        val liveEngine = checkNotNull(engine) { "Gemma 4 E4B 엔진이 아직 로드되지 않았습니다." }
        onStateChanged(GemmaModelLoadState.Inferring(backend))

        try {
            if (responseJsonSchema == null) {
                // Plain-text fast path: exactly ONE inference, no constrained-decoding retry.
                val raw = executeSingleConversationAttemptLocked(
                    liveEngine = liveEngine,
                    imageFilePath = imageFilePath,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    maxOutputTokens = maxOutputTokens,
                    responseJsonSchema = null
                )
                return parseAndValidate(raw) ?: throw IllegalStateException(emptyOutputErrorMessage)
            }

            var constrainedFailure: Throwable? = null
            val constrainedParsed = try {
                val constrainedRaw = executeSingleConversationAttemptLocked(
                    liveEngine = liveEngine,
                    imageFilePath = imageFilePath,
                    systemInstruction = systemInstruction,
                    userPrompt = userPrompt,
                    maxOutputTokens = maxOutputTokens,
                    responseJsonSchema = responseJsonSchema
                )
                parseAndValidate(constrainedRaw)
            } catch (e: CancellationException) {
                throw e
            } catch (formatError: Throwable) {
                constrainedFailure = formatError
                Log.w(TAG, "Constrained ResponseFormat.json attempt failed; retrying unconstrained on fresh Conversation", formatError)
                null
            }

            if (constrainedParsed != null) {
                return constrainedParsed
            }

            if (constrainedFailure == null) {
                Log.w(TAG, "Constrained ResponseFormat.json returned empty/unparseable payload; retrying unconstrained on fresh Conversation")
            }

            val unconstrainedRaw = executeSingleConversationAttemptLocked(
                liveEngine = liveEngine,
                imageFilePath = imageFilePath,
                systemInstruction = systemInstruction,
                userPrompt = userPrompt,
                maxOutputTokens = maxOutputTokens,
                responseJsonSchema = null
            )
            return parseAndValidate(unconstrainedRaw)
                ?: throw IllegalStateException(emptyOutputErrorMessage, constrainedFailure)
        } finally {
            val path = loadedModelPath
            val currentBackend = activeBackend
            if (path != null && currentBackend != null) {
                onStateChanged(GemmaModelLoadState.Ready(currentBackend, path))
            }
        }
    }

    private suspend fun executeSingleConversationAttemptLocked(
        liveEngine: LiteRtEngineHandle,
        imageFilePath: String?,
        systemInstruction: String,
        userPrompt: String,
        maxOutputTokens: Int,
        responseJsonSchema: String?
    ): String {
        val conversation = liveEngine.createConversation(
            LiteRtConversationSpec(
                systemInstruction = systemInstruction,
                maxOutputTokens = maxOutputTokens,
                enableResponseFormat = responseJsonSchema != null
            )
        )
        activeConversation = conversation
        return try {
            if (imageFilePath != null) {
                conversation.streamMultimodalReply(
                    imageFilePath = imageFilePath,
                    userPrompt = userPrompt,
                    responseJsonSchema = responseJsonSchema
                )
            } else {
                conversation.streamTextReply(
                    userPrompt = userPrompt,
                    responseJsonSchema = responseJsonSchema
                )
            }
        } catch (t: Throwable) {
            runCatching { conversation.cancelProcess() }
            throw t
        } finally {
            runCatching { conversation.close() }
            if (activeConversation === conversation) {
                activeConversation = null
            }
        }
    }

    private fun validateInputImageFile(imageFilePath: String) {
        val file = File(imageFilePath)
        require(file.exists() && file.isFile && file.length() > 0L) {
            "분석할 크롭 이미지 파일을 찾을 수 없습니다. 영역을 다시 선택해 주세요."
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

    internal companion object {
        const val TAG = "GemmaLiteRtEngine"

        // Cap context window to 4096 tokens (1 image <= 1120 tokens + prompt + <= 1024 output tokens)
        // so CPU and Artisan GPU backends never allocate Gemma 4's default 32,768-token KV cache on mobile RAM.
        const val DEFAULT_MAX_CONTEXT_TOKENS = 4096
        const val MAX_IMAGES_PER_CONVERSATION = 1
        const val PRODUCT_MAX_OUTPUT_TOKENS = 640
        const val MENU_MAX_OUTPUT_TOKENS = 1024
        const val TEXT_TRANSLATION_MAX_OUTPUT_TOKENS = 256
        internal const val BACKEND_HINT_FILE_NAME = "gemma_backend_hint.txt"
        private const val BACKEND_HINT_TTL_MS = 3L * 24L * 60L * 60L * 1000L

        internal fun extractTextFromMessage(message: Message): String {
            val items = message.contents.contents
            if (items.isEmpty()) return ""
            return buildString {
                for (item in items) {
                    if (item is Content.Text) {
                        append(item.text)
                    }
                }
            }
        }

        internal fun textTranslationSystemInstruction(direction: TranslationDirection): String = when (direction) {
            TranslationDirection.KO_TO_VI -> """
                당신은 베트남 여행자를 위한 한국어→베트남어 통역사입니다.
                입력된 한국어를 현지인이 바로 이해하는 정중하고 자연스러운 베트남어 구어체(성조 정확 유지)로 번역하세요.
                설명·따옴표·원문 반복 없이 베트남어 번역문 한 줄만 출력하세요.
            """.trimIndent()

            TranslationDirection.VI_TO_KO -> """
                당신은 베트남 여행자를 위한 베트남어→한국어 통역사입니다.
                입력된 베트남어를 한국인 여행객이 즉시 이해하는 자연스럽고 예의 바른 한국어로 번역하세요.
                설명·따옴표·원문 반복 없이 한국어 번역문 한 줄만 출력하세요.
            """.trimIndent()
        }

        val TRANSLATION_RESPONSE_JSON_SCHEMA = """
            {
              "type": "object",
              "properties": {
                "ko": { "type": "string" },
                "vi": { "type": "string" }
              },
              "required": ["ko", "vi"]
            }
        """.trimIndent()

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
