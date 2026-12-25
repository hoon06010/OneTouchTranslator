package com.onetouch.translator.network

import com.onetouch.translator.BuildConfig
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationErrorKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Serializable
data class TranslationResult(
    @SerialName("ko") val ko: String = "",
    @SerialName("vi") val vi: String = ""
)

class TranslationException(
    message: String,
    val kind: TranslationErrorKind = TranslationErrorKind.NETWORK_IO,
    val httpStatus: Int? = null,
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * OpenAI-compatible REST client for Upstage Solar (`/v1/chat/completions`) using
 * `reasoning_effort = "none"` for low-latency travel translation and strict `json_schema`
 * structured outputs for reliable parsing.
 */
class UpstageSolarTranslatorClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val apiKeyProvider: () -> String = { BuildConfig.UPSTAGE_API_KEY },
    private val modelProvider: () -> SolarModel = { SolarModel.SOLAR_PRO_4 }
) {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    suspend fun translateText(
        inputText: String,
        direction: TranslationDirection = TranslationDirection.KO_TO_VI
    ): TranslationResult = withContext(Dispatchers.IO) {
        val apiKey = requireApiKey()
        val cleaned = inputText.trim()
        if (cleaned.isEmpty()) {
            throw TranslationException(
                message = "번역할 텍스트를 입력해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        }

        // Fast path: plain-text output with only the translated sentence (no JSON echo of the
        // source, no strict-schema constrained decoding) -> roughly half the generated tokens.
        val payloadJson = buildFastChatRequestPayload(
            inputText = cleaned,
            direction = direction,
            model = modelProvider()
        )
        val responseText = executeCall(httpClient.newCall(buildPostRequest(payloadJson, apiKey)))
        parseFastTranslationResponse(responseText, cleaned, direction)
    }

    /**
     * Generic low-latency plain-text completion (used by the OCR -> text LLM vision pipeline).
     */
    suspend fun completePlainText(
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int
    ): String = withContext(Dispatchers.IO) {
        val apiKey = requireApiKey()
        val request = SolarPlainChatRequest(
            model = modelProvider().modelId,
            messages = listOf(
                SolarMessage(role = "system", content = systemPrompt),
                SolarMessage(role = "user", content = userPrompt)
            ),
            temperature = 0.1,
            reasoningEffort = "none",
            maxTokens = maxTokens
        )
        val responseText = executeCall(
            httpClient.newCall(buildPostRequest(json.encodeToString(request), apiKey))
        )
        extractChoiceContent(responseText)
    }

    /**
     * Pre-opens the TCP + TLS connection to Upstage so the first real request skips the
     * handshake (~150-600 ms on mobile networks). Fire-and-forget; errors are ignored.
     */
    fun warmUpConnection() {
        if (apiKeyProvider().isBlank()) return
        val request = Request.Builder().url(UPSTAGE_WARMUP_URL).head().build()
        httpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = Unit
            override fun onResponse(call: Call, response: Response) {
                response.close()
            }
        })
    }

    private fun buildPostRequest(payloadJson: String, apiKey: String): Request = Request.Builder()
        .url(UPSTAGE_CHAT_ENDPOINT)
        .addHeader("Authorization", "Bearer $apiKey")
        .addHeader("Content-Type", "application/json; charset=utf-8")
        .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
        .build()

    internal fun buildFastChatRequestPayload(
        inputText: String,
        direction: TranslationDirection,
        model: SolarModel = modelProvider()
    ): String {
        val request = SolarPlainChatRequest(
            model = model.modelId,
            messages = listOf(
                SolarMessage(role = "system", content = fastSystemPromptFor(direction)),
                SolarMessage(role = "user", content = inputText)
            ),
            temperature = 0.2,
            reasoningEffort = "none",
            maxTokens = (inputText.length * 3 + 64).coerceIn(64, 512)
        )
        return json.encodeToString(request)
    }

    /**
     * Parses the fast plain-text reply. Accepts a legacy `{"ko","vi"}` JSON reply as well.
     */
    internal fun parseFastTranslationResponse(
        rawBody: String,
        sourceText: String,
        direction: TranslationDirection
    ): TranslationResult {
        val content = extractChoiceContent(rawBody)
        val cleaned = stripCodeFences(content)
        if (cleaned.startsWith("{")) {
            val legacy = runCatching { json.decodeFromString<TranslationResult>(cleaned) }.getOrNull()
            if (legacy != null && (legacy.ko.isNotBlank() || legacy.vi.isNotBlank())) {
                return TranslationResult(ko = legacy.ko.trim(), vi = legacy.vi.trim())
            }
        }
        val target = cleaned
            .replace(
                Regex("^(?:베트남어\\s*번역|한국어\\s*번역|베트남어|한국어|번역|vietnamese|korean|translation)\\s*[:：-]\\s*", RegexOption.IGNORE_CASE),
                ""
            )
            .trim()
            .removeSurrounding("\"")
            .removeSurrounding("“", "”")
            .trim()
        if (target.isBlank()) {
            throw TranslationException(
                message = "번역 결과가 비어 있습니다. '재전송'을 눌러 다시 시도해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        }
        return when (direction) {
            TranslationDirection.KO_TO_VI -> TranslationResult(ko = sourceText, vi = target)
            TranslationDirection.VI_TO_KO -> TranslationResult(ko = target, vi = sourceText)
        }
    }

    private fun extractChoiceContent(rawBody: String): String {
        val chatResponse = try {
            json.decodeFromString<SolarChatResponse>(rawBody)
        } catch (e: Exception) {
            throw TranslationException(
                message = "Upstage Solar 응답 형식을 해석하지 못했습니다. '재전송'을 눌러 주세요.",
                kind = TranslationErrorKind.PARSE_ERROR,
                cause = e
            )
        }
        val firstChoice = chatResponse.choices?.firstOrNull()
            ?: throw TranslationException(
                message = "Upstage Solar 번역 결과를 받지 못했습니다. '재전송'을 눌러 다시 시도해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        return firstChoice.message?.content
            ?.takeIf { it.isNotBlank() }
            ?.trim()
            ?: throw TranslationException(
                message = "번역 결과가 비어 있습니다. '재전송'을 눌러 다시 시도해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
    }

    private fun fastSystemPromptFor(direction: TranslationDirection): String = when (direction) {
        TranslationDirection.KO_TO_VI ->
            "너는 베트남 여행 통역사야. 사용자가 보낸 한국어를 현지인이 바로 이해하는 자연스러운 베트남어 구어체로 번역해. " +
                "설명·따옴표·원문 없이 베트남어 번역문만 출력해."
        TranslationDirection.VI_TO_KO ->
            "너는 베트남 여행 통역사야. 사용자가 보낸 베트남어를 한국인 여행객이 즉시 이해하는 자연스러운 한국어로 번역해. " +
                "설명·따옴표·원문 없이 한국어 번역문만 출력해."
    }

    internal fun buildChatRequestPayload(
        inputText: String,
        direction: TranslationDirection,
        model: SolarModel = modelProvider()
    ): String {
        val userInstruction = when (direction) {
            TranslationDirection.KO_TO_VI ->
                "다음 한국어 문장을 원문(ko)으로 유지하고 현지인이 바로 이해할 수 있는 자연스러운 베트남어 구어체로 번역(vi)해:\n$inputText"
            TranslationDirection.VI_TO_KO ->
                "다음 베트남어 문장을 원문(vi)으로 유지하고 한국인 여행객이 즉시 이해할 수 있는 자연스러운 한국어로 번역(ko)해:\n$inputText"
        }

        val request = SolarChatRequest(
            model = model.modelId,
            messages = listOf(
                SolarMessage(role = "system", content = systemPromptFor(direction)),
                SolarMessage(role = "user", content = userInstruction)
            ),
            temperature = 0.2,
            reasoningEffort = "none",
            responseFormat = translationJsonSchemaFormat()
        )
        return json.encodeToString(request)
    }

    private fun requireApiKey(): String {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank()) {
            throw TranslationException(
                message = "UPSTAGE_API_KEY가 설정되지 않았습니다. 하단 '설정'에서 Upstage API 키를 입력하거나 온디바이스 모드를 사용해 주세요.",
                kind = TranslationErrorKind.MISSING_API_KEY
            )
        }
        return apiKey
    }

    private suspend fun executeCall(call: Call): String = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            call.cancel()
        }

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isActive) return
                val (kind, message) = mapIoException(e)
                cont.resumeWithException(
                    TranslationException(message = message, kind = kind, cause = e)
                )
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val bodyString = try {
                        res.body?.string().orEmpty()
                    } catch (e: IOException) {
                        if (cont.isActive) {
                            cont.resumeWithException(
                                TranslationException(
                                    message = "응답 데이터를 읽는 중 오류가 발생했습니다. '재전송'을 눌러 주세요.",
                                    kind = TranslationErrorKind.NETWORK_IO,
                                    cause = e
                                )
                            )
                        }
                        return
                    }

                    if (!res.isSuccessful) {
                        if (cont.isActive) {
                            val (kind, message) = mapHttpError(res.code)
                            cont.resumeWithException(
                                TranslationException(
                                    message = message,
                                    kind = kind,
                                    httpStatus = res.code
                                )
                            )
                        }
                        return
                    }

                    if (cont.isActive) {
                        cont.resume(bodyString)
                    }
                }
            }
        })
    }

    internal fun parseTranslationResponse(rawBody: String): TranslationResult {
        val chatResponse = try {
            json.decodeFromString<SolarChatResponse>(rawBody)
        } catch (e: Exception) {
            throw TranslationException(
                message = "Upstage Solar 응답 형식을 해석하지 못했습니다. '재전송'을 눌러 주세요.",
                kind = TranslationErrorKind.PARSE_ERROR,
                cause = e
            )
        }

        val firstChoice = chatResponse.choices?.firstOrNull()
            ?: throw TranslationException(
                message = "Upstage Solar 번역 결과를 받지 못했습니다. '재전송'을 눌러 다시 시도해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )

        if (firstChoice.finishReason.equals("length", ignoreCase = true)) {
            throw TranslationException(
                message = "번역 응답이 길이 제한으로 잘렸습니다. 문장을 짧게 나누어 다시 시도해 주세요.",
                kind = TranslationErrorKind.PARSE_ERROR
            )
        }

        val contentText = firstChoice.message?.content
            ?.takeIf { it.isNotBlank() }
            ?: throw TranslationException(
                message = "번역 결과가 비어 있습니다. '재전송'을 눌러 다시 시도해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )

        val cleanedJson = stripCodeFences(contentText)
        val result = try {
            json.decodeFromString<TranslationResult>(cleanedJson)
        } catch (e: Exception) {
            throw TranslationException(
                message = "번역 JSON 파싱에 실패했습니다. '재전송'을 눌러 주세요.",
                kind = TranslationErrorKind.PARSE_ERROR,
                cause = e
            )
        }

        if (result.ko.isBlank() && result.vi.isBlank()) {
            throw TranslationException(
                message = "번역할 내용을 인식하지 못했습니다. 다시 말씀하거나 입력해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        }

        return TranslationResult(
            ko = result.ko.trim(),
            vi = result.vi.trim()
        )
    }

    internal fun stripCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) {
            return trimmed
        }
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    internal fun mapHttpError(statusCode: Int): Pair<TranslationErrorKind, String> = when (statusCode) {
        400 -> TranslationErrorKind.BAD_REQUEST to
            "요청 형식 오류(400)가 발생했습니다. 모델 설정과 API 키를 확인한 뒤 '재전송'을 눌러 주세요."
        401, 403 -> TranslationErrorKind.AUTH_ERROR to
            "Upstage API 키 인증에 실패했습니다($statusCode). 설정에서 UPSTAGE_API_KEY를 확인해 주세요."
        429 -> TranslationErrorKind.RATE_LIMITED to
            "Upstage Solar 요청 한도를 초과했습니다(429). 잠시 후 재전송하거나 온디바이스 모드를 이용해 주세요."
        in 500..599 -> TranslationErrorKind.SERVER_ERROR to
            "Upstage Solar 서버 일시 오류($statusCode)입니다. 잠시 후 재전송하거나 온디바이스 모드를 이용해 주세요."
        else -> TranslationErrorKind.SERVER_ERROR to
            "번역 요청에 실패했습니다(HTTP $statusCode). '재전송'을 눌러 주세요."
    }

    internal fun mapIoException(e: IOException): Pair<TranslationErrorKind, String> = when (e) {
        is SocketTimeoutException -> TranslationErrorKind.TIMEOUT to
            "응답 시간이 초과되었습니다. 네트워크 확인 후 '재전송'하거나 온디바이스 번역을 이용해 주세요."
        is UnknownHostException,
        is ConnectException,
        is NoRouteToHostException -> TranslationErrorKind.OFFLINE to
            "인터넷에 연결할 수 없습니다. 오프라인 온디바이스 번역 또는 회화집을 이용해 주세요."
        else -> TranslationErrorKind.NETWORK_IO to
            "네트워크 오류가 발생했습니다. 잠시 후 '재전송'하거나 온디바이스 번역을 이용해 주세요."
    }

    private fun systemPromptFor(direction: TranslationDirection): String = when (direction) {
        TranslationDirection.KO_TO_VI ->
            "너는 베트남 현지 여행 통역사야. 입력된 한국어 문장을 원문(ko)으로 정확히 유지하고, " +
                "식당·택시·쇼핑·호텔 등 여행 상황에서 현지인이 바로 이해할 수 있는 자연스러운 " +
                "베트남어 구어체(vi)로 번역해. 반드시 지정된 JSON 스키마로만 응답해."
        TranslationDirection.VI_TO_KO ->
            "너는 베트남 현지 여행 통역사야. 입력된 베트남어 문장을 원문(vi)으로 정확히 유지하고, " +
                "한국인 여행객이 즉시 이해할 수 있는 자연스러운 한국어(ko)로 번역해. " +
                "반드시 지정된 JSON 스키마로만 응답해."
    }

    private fun translationJsonSchemaFormat(): SolarResponseFormat = SolarResponseFormat(
        type = "json_schema",
        jsonSchema = SolarJsonSchemaWrapper(
            name = "translation_result",
            strict = true,
            schema = SolarObjectSchema(
                type = "object",
                properties = SolarTranslationProperties(
                    ko = SolarStringProperty(
                        type = "string",
                        description = "Korean source or translated sentence"
                    ),
                    vi = SolarStringProperty(
                        type = "string",
                        description = "Natural spoken Vietnamese source or translated sentence"
                    )
                ),
                required = listOf("ko", "vi"),
                additionalProperties = false
            )
        )
    )

    @Serializable
    private data class SolarChatRequest(
        @SerialName("model") val model: String,
        @SerialName("messages") val messages: List<SolarMessage>,
        @SerialName("temperature") val temperature: Double,
        @SerialName("reasoning_effort") val reasoningEffort: String,
        @SerialName("response_format") val responseFormat: SolarResponseFormat
    )

    @Serializable
    private data class SolarPlainChatRequest(
        @SerialName("model") val model: String,
        @SerialName("messages") val messages: List<SolarMessage>,
        @SerialName("temperature") val temperature: Double,
        @SerialName("reasoning_effort") val reasoningEffort: String,
        @SerialName("max_tokens") val maxTokens: Int
    )

    @Serializable
    private data class SolarMessage(
        @SerialName("role") val role: String,
        @SerialName("content") val content: String? = null,
        @SerialName("reasoning") val reasoning: String? = null
    )

    @Serializable
    private data class SolarResponseFormat(
        @SerialName("type") val type: String,
        @SerialName("json_schema") val jsonSchema: SolarJsonSchemaWrapper
    )

    @Serializable
    private data class SolarJsonSchemaWrapper(
        @SerialName("name") val name: String,
        @SerialName("strict") val strict: Boolean,
        @SerialName("schema") val schema: SolarObjectSchema
    )

    @Serializable
    private data class SolarObjectSchema(
        @SerialName("type") val type: String,
        @SerialName("properties") val properties: SolarTranslationProperties,
        @SerialName("required") val required: List<String>,
        @SerialName("additionalProperties") val additionalProperties: Boolean
    )

    @Serializable
    private data class SolarTranslationProperties(
        @SerialName("ko") val ko: SolarStringProperty,
        @SerialName("vi") val vi: SolarStringProperty
    )

    @Serializable
    private data class SolarStringProperty(
        @SerialName("type") val type: String,
        @SerialName("description") val description: String
    )

    @Serializable
    private data class SolarChatResponse(
        @SerialName("choices") val choices: List<SolarChoice>? = null
    )

    @Serializable
    private data class SolarChoice(
        @SerialName("message") val message: SolarMessage? = null,
        @SerialName("finish_reason") val finishReason: String? = null
    )

    companion object {
        internal const val UPSTAGE_CHAT_ENDPOINT = "https://api.upstage.ai/v1/chat/completions"
        private const val UPSTAGE_WARMUP_URL = "https://api.upstage.ai/"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal const val CONNECT_TIMEOUT_SEC = 10L
        internal const val READ_TIMEOUT_SEC = 25L
        internal const val WRITE_TIMEOUT_SEC = 20L

        /** Process-wide client so every screen reuses one warm connection pool (HTTP/2 + TLS session). */
        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
                .writeTimeout(WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
                .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
                .build()
        }

        internal fun defaultHttpClient(): OkHttpClient = sharedClient
    }
}
