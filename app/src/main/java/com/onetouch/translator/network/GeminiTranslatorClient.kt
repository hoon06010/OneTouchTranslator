package com.onetouch.translator.network

import com.onetouch.translator.BuildConfig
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Base64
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
 * Direct REST client for Gemini 2.5 Flash supporting bidirectional 1-Hop audio translation
 * and direct text translation with structured error classification.
 */
class GeminiTranslatorClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val apiKeyProvider: () -> String = { BuildConfig.GEMINI_API_KEY }
) {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    suspend fun translateAudio(
        audioFile: File,
        direction: TranslationDirection = TranslationDirection.KO_TO_VI
    ): TranslationResult = withContext(Dispatchers.IO) {
        val apiKey = requireApiKey()

        if (!audioFile.exists() || audioFile.length() == 0L) {
            throw TranslationException(
                message = "전송할 녹음 파일을 찾을 수 없습니다. 다시 녹음해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        }

        val base64Audio = try {
            Base64.getEncoder().encodeToString(audioFile.readBytes())
        } catch (e: IOException) {
            throw TranslationException(
                message = "녹음 파일을 읽지 못했습니다. 다시 녹음해 주세요.",
                kind = TranslationErrorKind.NETWORK_IO,
                cause = e
            )
        }

        val userInstruction = when (direction) {
            TranslationDirection.KO_TO_VI ->
                "입력된 한국어 음성을 받아적고(ko) 자연스러운 베트남어 구어체로 번역(vi)해 JSON으로 응답해."
            TranslationDirection.VI_TO_KO ->
                "입력된 베트남어 음성을 받아적고(vi) 자연스러운 한국어로 번역(ko)해 JSON으로 응답해."
        }

        val payload = GeminiRequest(
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = systemPromptFor(direction)))
            ),
            contents = listOf(
                GeminiContent(
                    role = "user",
                    parts = listOf(
                        GeminiPart(
                            inlineData = GeminiInlineData(
                                mimeType = AUDIO_MIME_TYPE,
                                data = base64Audio
                            )
                        ),
                        GeminiPart(text = userInstruction)
                    )
                )
            ),
            generationConfig = GeminiGenerationConfig(
                responseMimeType = "application/json",
                temperature = 0.2,
                thinkingConfig = GeminiThinkingConfig(thinkingBudget = 0)
            )
        )

        val responseText = sendGeminiRequest(apiKey, payload)
        parseTranslationResponse(responseText)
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

        val userInstruction = when (direction) {
            TranslationDirection.KO_TO_VI ->
                "다음 한국어 문장을 원문(ko)으로 유지하고 자연스러운 베트남어 구어체로 번역(vi)해 JSON으로 응답해:\n$cleaned"
            TranslationDirection.VI_TO_KO ->
                "다음 베트남어 문장을 원문(vi)으로 유지하고 자연스러운 한국어로 번역(ko)해 JSON으로 응답해:\n$cleaned"
        }

        val payload = GeminiRequest(
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = systemPromptFor(direction)))
            ),
            contents = listOf(
                GeminiContent(
                    role = "user",
                    parts = listOf(GeminiPart(text = userInstruction))
                )
            ),
            generationConfig = GeminiGenerationConfig(
                responseMimeType = "application/json",
                temperature = 0.2,
                thinkingConfig = GeminiThinkingConfig(thinkingBudget = 0)
            )
        )

        val responseText = sendGeminiRequest(apiKey, payload)
        parseTranslationResponse(responseText)
    }

    private fun requireApiKey(): String {
        val apiKey = apiKeyProvider().trim()
        if (apiKey.isBlank()) {
            throw TranslationException(
                message = "GEMINI_API_KEY가 설정되지 않았습니다. 우측 하단 '설정'에서 API 키를 입력하거나 온디바이스 모드를 사용해 주세요.",
                kind = TranslationErrorKind.MISSING_API_KEY
            )
        }
        return apiKey
    }

    private suspend fun sendGeminiRequest(apiKey: String, payload: GeminiRequest): String {
        val requestBody = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(GEMINI_ENDPOINT)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json; charset=utf-8")
            .post(requestBody)
            .build()

        return executeCall(httpClient.newCall(request))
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
        val geminiResponse = try {
            json.decodeFromString<GeminiResponse>(rawBody)
        } catch (e: Exception) {
            throw TranslationException(
                message = "번역 응답 형식을 해석하지 못했습니다. '재전송'을 눌러 주세요.",
                kind = TranslationErrorKind.PARSE_ERROR,
                cause = e
            )
        }

        val textPart = geminiResponse.candidates
            ?.firstOrNull()
            ?.content
            ?.parts
            ?.firstOrNull { part -> part.thought != true && !part.text.isNullOrBlank() }
            ?.text
            ?: throw TranslationException(
                message = "번역 결과를 받지 못했습니다. '재전송'을 눌러 다시 시도해 주세요.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )

        val cleanedJson = stripCodeFences(textPart)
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
                message = "음성을 인식하지 못했습니다. 다시 말씀해 주세요.",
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
            "요청 형식 오류(400)가 발생했습니다. API 키와 설정을 확인한 뒤 '재전송'을 눌러 주세요."
        401, 403 -> TranslationErrorKind.AUTH_ERROR to
            "API 키 인증에 실패했습니다($statusCode). 설정에서 GEMINI_API_KEY를 확인해 주세요."
        429 -> TranslationErrorKind.RATE_LIMITED to
            "Gemini 요청 한도를 초과했습니다(429). 잠시 후 재전송하거나 온디바이스 모드를 이용해 주세요."
        in 500..599 -> TranslationErrorKind.SERVER_ERROR to
            "번역 서버 일시 오류($statusCode)입니다. 잠시 후 재전송하거나 온디바이스 모드를 이용해 주세요."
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
            "너는 베트남 현지 여행 통역사야. 입력된 한국어 음성 또는 텍스트를 정확히 기록하고(ko), " +
                "식당·택시·쇼핑·호텔 등 여행 상황에서 현지인이 바로 이해할 수 있는 자연스러운 " +
                "베트남어 구어체(vi)로 번역해. 반드시 {\"ko\": \"...\", \"vi\": \"...\"} JSON 형식으로만 응답해."
        TranslationDirection.VI_TO_KO ->
            "너는 베트남 현지 여행 통역사야. 입력된 베트남어 음성 또는 텍스트를 정확히 기록하고(vi), " +
                "한국인 여행객이 즉시 이해할 수 있는 자연스러운 한국어(ko)로 번역해. " +
                "반드시 {\"ko\": \"...\", \"vi\": \"...\"} JSON 형식으로만 응답해."
    }

    @Serializable
    private data class GeminiRequest(
        @SerialName("systemInstruction") val systemInstruction: GeminiContent,
        @SerialName("contents") val contents: List<GeminiContent>,
        @SerialName("generationConfig") val generationConfig: GeminiGenerationConfig
    )

    @Serializable
    private data class GeminiContent(
        @SerialName("role") val role: String? = null,
        @SerialName("parts") val parts: List<GeminiPart>
    )

    @Serializable
    private data class GeminiPart(
        @SerialName("text") val text: String? = null,
        @SerialName("inlineData") val inlineData: GeminiInlineData? = null,
        @SerialName("thought") val thought: Boolean? = null
    )

    @Serializable
    private data class GeminiInlineData(
        @SerialName("mimeType") val mimeType: String,
        @SerialName("data") val data: String
    )

    @Serializable
    private data class GeminiGenerationConfig(
        @SerialName("responseMimeType") val responseMimeType: String,
        @SerialName("temperature") val temperature: Double,
        @SerialName("thinkingConfig") val thinkingConfig: GeminiThinkingConfig
    )

    @Serializable
    private data class GeminiThinkingConfig(
        @SerialName("thinkingBudget") val thinkingBudget: Int
    )

    @Serializable
    private data class GeminiResponse(
        @SerialName("candidates") val candidates: List<GeminiCandidate>? = null
    )

    @Serializable
    private data class GeminiCandidate(
        @SerialName("content") val content: GeminiContent? = null
    )

    companion object {
        private const val GEMINI_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"
        private const val AUDIO_MIME_TYPE = "audio/mp4"

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal const val CONNECT_TIMEOUT_SEC = 10L
        internal const val READ_TIMEOUT_SEC = 25L
        internal const val WRITE_TIMEOUT_SEC = 20L

        internal fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }
}
