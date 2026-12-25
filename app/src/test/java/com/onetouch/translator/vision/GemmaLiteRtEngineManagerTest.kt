package com.onetouch.translator.vision

import com.onetouch.translator.model.TranslationDirection
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class GemmaLiteRtEngineManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeConversation(
        val spec: LiteRtConversationSpec,
        private val responder: (imageFilePath: String?, userPrompt: String, responseJsonSchema: String?) -> String
    ) : LiteRtConversationHandle {
        var callCount = 0
        var cancelled = false
        var closed = false
        var lastSchema: String? = null

        override suspend fun streamMultimodalReply(
            imageFilePath: String,
            userPrompt: String,
            responseJsonSchema: String?
        ): String {
            check(!closed) { "Conversation already closed" }
            callCount += 1
            check(callCount <= 1) { "Same Conversation must never receive a second image when maxNumImages = 1" }
            if (responseJsonSchema != null) {
                require(spec.enableResponseFormat) {
                    "response_format cannot be used unless enableResponseFormat=True was passed to ConversationConfig."
                }
            }
            lastSchema = responseJsonSchema
            return responder(imageFilePath, userPrompt, responseJsonSchema)
        }

        override suspend fun streamTextReply(
            userPrompt: String,
            responseJsonSchema: String?
        ): String {
            check(!closed) { "Conversation already closed" }
            callCount += 1
            if (responseJsonSchema != null) {
                require(spec.enableResponseFormat) {
                    "response_format cannot be used unless enableResponseFormat=True was passed to ConversationConfig."
                }
            }
            lastSchema = responseJsonSchema
            return responder(null, userPrompt, responseJsonSchema)
        }

        override fun cancelProcess() {
            cancelled = true
        }

        override fun close() {
            closed = true
        }
    }

    private class FakeEngine(
        val engineSpec: LiteRtEngineSpec,
        private val onConversationReply: (
            convIndex: Int,
            convSpec: LiteRtConversationSpec,
            schema: String?
        ) -> String
    ) : LiteRtEngineHandle {
        val conversations = mutableListOf<FakeConversation>()
        var closed = false

        override fun createConversation(spec: LiteRtConversationSpec): LiteRtConversationHandle {
            val index = conversations.size
            val convo = FakeConversation(spec) { _, _, schema ->
                onConversationReply(index, spec, schema)
            }
            conversations += convo
            return convo
        }

        override fun close() {
            closed = true
        }
    }

    private fun createNonEmptyImageFile(): String {
        val file = tempFolder.newFile("crop.jpg")
        file.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        return file.absolutePath
    }

    @Test
    fun ensureLoaded_capsMaxNumTokensTo4096AndFallsBackToHybridThenCpu() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val attemptedSpecs = mutableListOf<LiteRtEngineSpec>()

        val manager = GemmaLiteRtEngineManager(
            cacheDirProvider = { tempFolder.root.absolutePath },
            onStateChanged = {},
            engineFactory = { spec ->
                attemptedSpecs += spec
                if (spec.backend == GemmaActiveBackend.GPU) {
                    throw IllegalStateException("GPU 4B text decoder buffer exceeded")
                }
                FakeEngine(spec) { _, _, _ -> "{}" }
            },
            dispatcher = dispatcher
        )

        val backend = manager.ensureLoaded("/models/gemma-4-E4B-it.litertlm")
        assertEquals(GemmaActiveBackend.HYBRID_GPU_VISION, backend)
        assertEquals(
            listOf(GemmaActiveBackend.GPU, GemmaActiveBackend.HYBRID_GPU_VISION),
            attemptedSpecs.map { it.backend }
        )
        assertTrue(attemptedSpecs.all { it.maxNumTokens == GemmaLiteRtEngineManager.DEFAULT_MAX_CONTEXT_TOKENS })
        assertTrue(attemptedSpecs.all { it.maxNumImages == 1 })
    }

    @Test
    fun analyzeProductImage_passesEnableResponseFormatAndUsesFreshConversationOnUnconstrainedRetry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val imagePath = createNonEmptyImageFile()
        val createdEngines = mutableListOf<FakeEngine>()

        val manager = GemmaLiteRtEngineManager(
            cacheDirProvider = { tempFolder.root.absolutePath },
            onStateChanged = {},
            engineFactory = { spec ->
                FakeEngine(spec) { convIndex, _, schema ->
                    if (convIndex == 0) {
                        checkNotNull(schema)
                        throw IllegalArgumentException("LLGuidance constraint compiler error")
                    }
                    """
                    <|channel>thought
                    베트남 코코넛 과자 라벨 확인
                    <channel|>{"product_name_and_type":"코코넛 크래커","key_features":"달콤하고 바삭한 과자","precautions":"땅콩 주의","original_text":"Bánh dừa"}
                    """.trimIndent()
                }.also { createdEngines += it }
            },
            dispatcher = dispatcher
        )

        val (summary, backend) = manager.analyzeProductImage(
            modelPath = "/models/gemma-4-E4B-it.litertlm",
            imageFilePath = imagePath
        )

        assertEquals(GemmaActiveBackend.GPU, backend)
        assertEquals("코코넛 크래커", summary.productNameAndType)
        assertEquals("Bánh dừa", summary.originalText)

        val gpuEngine = createdEngines.single()
        assertEquals(2, gpuEngine.conversations.size)

        val firstConvo = gpuEngine.conversations[0]
        val secondConvo = gpuEngine.conversations[1]
        assertNotSame(firstConvo, secondConvo)
        assertTrue(firstConvo.spec.enableResponseFormat)
        assertTrue(firstConvo.cancelled)
        assertTrue(firstConvo.closed)
        assertEquals(1, firstConvo.callCount)

        assertFalse(secondConvo.spec.enableResponseFormat)
        assertNull(secondConvo.lastSchema)
        assertTrue(secondConvo.closed)
        assertEquals(1, secondConvo.callCount)
    }

    @Test
    fun analyzeProductImage_fallsBackToCpuWhenGpuReturnsBlankOrThoughtOnlyOutput() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val imagePath = createNonEmptyImageFile()
        val createdEngines = mutableListOf<FakeEngine>()

        val manager = GemmaLiteRtEngineManager(
            cacheDirProvider = { tempFolder.root.absolutePath },
            onStateChanged = {},
            engineFactory = { spec ->
                FakeEngine(spec) { _, _, _ ->
                    if (spec.backend != GemmaActiveBackend.CPU_FALLBACK) {
                        // GPU produced only thought tokens / empty content -> must NOT be accepted as valid product result!
                        "<|channel>thought\nthinking...<channel|>"
                    } else {
                        """{"product_name_and_type":"비듬 샴푸","key_features":"쿨링 두피 케어","precautions":"눈에 들어가지 않게 주의","original_text":"Dầu gội"}"""
                    }
                }.also { createdEngines += it }
            },
            dispatcher = dispatcher
        )

        val (summary, backend) = manager.analyzeProductImage(
            modelPath = "/models/gemma-4-E4B-it.litertlm",
            imageFilePath = imagePath
        )

        assertEquals(GemmaActiveBackend.CPU_FALLBACK, backend)
        assertEquals("비듬 샴푸", summary.productNameAndType)
        assertEquals(2, createdEngines.size)
        assertTrue(createdEngines[0].closed)
        assertEquals(GemmaActiveBackend.GPU, createdEngines[0].engineSpec.backend)
        assertEquals(GemmaActiveBackend.CPU_FALLBACK, createdEngines[1].engineSpec.backend)
    }

    @Test
    fun extractOfflineMenuSection_acceptsValidEmptyItemsJsonWithoutCpuReload() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val imagePath = createNonEmptyImageFile()
        val createdEngines = mutableListOf<FakeEngine>()

        val manager = GemmaLiteRtEngineManager(
            cacheDirProvider = { tempFolder.root.absolutePath },
            onStateChanged = {},
            engineFactory = { spec ->
                FakeEngine(spec) { _, _, _ ->
                    """{"currency":"VND","items":[]}"""
                }.also { createdEngines += it }
            },
            dispatcher = dispatcher
        )

        val (parsed, backend) = manager.extractOfflineMenuSection(
            modelPath = "/models/gemma-4-E4B-it.litertlm",
            imageFilePath = imagePath
        )

        assertEquals(GemmaActiveBackend.GPU, backend)
        assertTrue(parsed.items.isEmpty())
        // Valid JSON should not trigger unconstrained retry or CPU engine reload
        assertEquals(1, createdEngines.size)
        assertEquals(1, createdEngines.single().conversations.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun analyzeProductImage_rejectsMissingImageFileBeforeEngineLoad() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val manager = GemmaLiteRtEngineManager(
            cacheDirProvider = { tempFolder.root.absolutePath },
            onStateChanged = {},
            engineFactory = { error("Engine must not load when image file is missing") },
            dispatcher = dispatcher
        )

        manager.analyzeProductImage(
            modelPath = "/models/gemma-4-E4B-it.litertlm",
            imageFilePath = "/nonexistent/missing_crop.jpg"
        )
    }

    @Test
    fun extractOfflineMenuSection_retriesUnconstrainedOnFreshConversationWhenConstrainedOutputIsMalformed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val imagePath = createNonEmptyImageFile()
        val createdEngines = mutableListOf<FakeEngine>()

        val manager = GemmaLiteRtEngineManager(
            cacheDirProvider = { tempFolder.root.absolutePath },
            onStateChanged = {},
            engineFactory = { spec ->
                FakeEngine(spec) { convIndex, _, _ ->
                    if (convIndex == 0) {
                        // Constrained decoding returned truncated/empty output without throwing
                        ""
                    } else {
                        """{"currency":"VND","items":[{"id":"item_1","category":"음료","original_name":"Cà phê sữa đá","translated_name":"연유 아이스 커피","price":"35k","needs_review":false}]}"""
                    }
                }.also { createdEngines += it }
            },
            dispatcher = dispatcher
        )

        val (parsed, backend) = manager.extractOfflineMenuSection(
            modelPath = "/models/gemma-4-E4B-it.litertlm",
            imageFilePath = imagePath
        )

        assertEquals(GemmaActiveBackend.GPU, backend)
        assertEquals(1, parsed.items.size)
        assertEquals(35_000L, parsed.items.single().price)
        val gpuEngine = createdEngines.single()
        assertEquals(2, gpuEngine.conversations.size)
        assertTrue(gpuEngine.conversations[0].spec.enableResponseFormat)
        assertTrue(gpuEngine.conversations[0].closed)
        assertFalse(gpuEngine.conversations[1].spec.enableResponseFormat)
        assertTrue(gpuEngine.conversations[1].closed)
    }

    @Test
    fun parseContentRangeTotal_parsesHttp416Header() {
        assertEquals(3_486_040_064L, GemmaModelFileManager.parseContentRangeTotal("bytes */3486040064"))
        assertEquals(-1L, GemmaModelFileManager.parseContentRangeTotal("bytes */*"))
        assertEquals(-1L, GemmaModelFileManager.parseContentRangeTotal(null))
    }

    @Test
    fun translateText_usesSinglePlainTextPassWithoutJsonSchema() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val createdEngines = mutableListOf<FakeEngine>()

        val manager = GemmaLiteRtEngineManager(
            cacheDirProvider = { tempFolder.root.absolutePath },
            onStateChanged = {},
            engineFactory = { spec ->
                FakeEngine(spec) { convIndex, convSpec, schema ->
                    check(schema == null) { "Fast text path must not use constrained JSON decoding" }
                    check(!convSpec.enableResponseFormat)
                    when (convIndex) {
                        0 -> "Không bỏ rau mùi nhé."
                        else -> "한국어: 얼마예요?"
                    }
                }.also { createdEngines += it }
            },
            dispatcher = dispatcher
        )

        val (koToVi, backend1) = manager.translateText(
            modelPath = "/models/gemma-4-E4B-it.litertlm",
            inputText = "고수는 빼 주세요.",
            direction = TranslationDirection.KO_TO_VI
        )
        assertEquals(GemmaActiveBackend.GPU, backend1)
        assertEquals("고수는 빼 주세요.", koToVi.ko)
        assertEquals("Không bỏ rau mùi nhé.", koToVi.vi)

        val (viToKo, backend2) = manager.translateText(
            modelPath = "/models/gemma-4-E4B-it.litertlm",
            inputText = "Bao nhiêu tiền?",
            direction = TranslationDirection.VI_TO_KO
        )
        assertEquals(GemmaActiveBackend.GPU, backend2)
        assertEquals("얼마예요?", viToKo.ko)
        assertEquals("Bao nhiêu tiền?", viToKo.vi)
        assertEquals(1, createdEngines.size)
        // Exactly one inference per translation (no constrained -> unconstrained retry).
        assertEquals(2, createdEngines.single().conversations.size)
    }

    @Test
    fun backendHint_skipsKnownFailingGpuAttemptsOnNextLaunch() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val attempts = mutableListOf<GemmaActiveBackend>()
        val factory = LiteRtEngineFactory { spec ->
            attempts += spec.backend
            if (spec.backend != GemmaActiveBackend.CPU_FALLBACK) error("GPU unavailable")
            FakeEngine(spec) { _, _, _ -> "ok" }
        }

        val first = GemmaLiteRtEngineManager(tempFolder.root.absolutePath.let { p -> { p } }, {}, factory, dispatcher)
        assertEquals(GemmaActiveBackend.CPU_FALLBACK, first.ensureLoaded("/models/m.litertlm"))
        assertEquals(
            listOf(GemmaActiveBackend.GPU, GemmaActiveBackend.HYBRID_GPU_VISION, GemmaActiveBackend.CPU_FALLBACK),
            attempts.toList()
        )

        attempts.clear()
        val second = GemmaLiteRtEngineManager(tempFolder.root.absolutePath.let { p -> { p } }, {}, factory, dispatcher)
        assertEquals(GemmaActiveBackend.CPU_FALLBACK, second.ensureLoaded("/models/m.litertlm"))
        assertEquals(listOf(GemmaActiveBackend.CPU_FALLBACK), attempts.toList())
    }
}
