package com.onetouch.translator.network

import com.onetouch.translator.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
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
    cause: Throwable? = null
) : Exception(message, cause)

/**
 * Direct REST client for Gemini 2.5 Flash 1-Hop audio transcription (ko) and translation (vi).
 */
class GeminiTranslatorClient(
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
        explicitNulls = false
    }

    suspend fun translateAudio(audioFile: File): TranslationResult = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY.trim()
        if (apiKey.isBlank()) {
            throw TranslationException(
                "GEMINI_API_KEY가 설정되지 않았습니다. local.properties 파일을 확인해 주세요."
            )
        }

        if (!audioFile.exists() || audioFile.length() == 0L) {
            throw TranslationException("전송할 녹음 파일을 찾을 수 없습니다. 다시 녹음해 주세요.")
        }

        val base64Audio = try {
            Base64.getEncoder().encodeToString(audioFile.readBytes())
        } catch (e: IOException) {
            throw TranslationException("녹음 파일을 읽지 못했습니다. 다시 녹음해 주세요.", e)
        }

        val payload = GeminiRequest(
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = SYSTEM_PROMPT))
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
                        GeminiPart(text = USER_INSTRUCTION)
                    )
                )
            ),
            generationConfig = GeminiGenerationConfig(
                responseMimeType = "application/json",
                temperature = 0.2,
                thinkingConfig = GeminiThinkingConfig(thinkingBudget = 0)
            )
        )

        val requestBody = json.encodeToString(payload).toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder()
            .url(GEMINI_ENDPOINT)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json; charset=utf-8")
            .post(requestBody)
            .build()

        val responseText = executeCall(httpClient.newCall(request))
        parseTranslationResponse(responseText)
    }

    private suspend fun executeCall(call: Call): String = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation {
            call.cancel()
        }

        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (!cont.isActive) return
                val message = when (e) {
                    is SocketTimeoutException ->
                        "응답 시간이 초과되었습니다. 네트워크를 확인한 뒤 '재전송'을 눌러 주세요."
                    is UnknownHostException ->
                        "인터넷에 연결할 수 없습니다. 연결 확인 후 '재전송'을 눌러 주세요."
                    else ->
                        "네트워크 오류가 발생했습니다. 잠시 후 '재전송'을 눌러 주세요."
                }
                cont.resumeWithException(TranslationException(message, e))
            }

            override fun onResponse(call: Call, response: Response) {
                response.use { res ->
                    val bodyString = try {
                        res.body?.string().orEmpty()
                    } catch (e: IOException) {
                        if (cont.isActive) {
                            cont.resumeWithException(
                                TranslationException(
                                    "응답 데이터를 읽는 중 오류가 발생했습니다. '재전송'을 눌러 주세요.",
                                    e
                                )
                            )
                        }
                        return
                    }

                    if (!res.isSuccessful) {
                        if (cont.isActive) {
                            cont.resumeWithException(
                                TranslationException(mapHttpErrorMessage(res.code))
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

    private fun parseTranslationResponse(rawBody: String): TranslationResult {
        val geminiResponse = try {
            json.decodeFromString<GeminiResponse>(rawBody)
        } catch (e: Exception) {
            throw TranslationException(
                "번역 응답 형식을 해석하지 못했습니다. '재전송'을 눌러 주세요.",
                e
            )
        }

        val textPart = geminiResponse.candidates
            ?.firstOrNull()
            ?.content
            ?.parts
            ?.firstOrNull { part -> part.thought != true && !part.text.isNullOrBlank() }
            ?.text
            ?: throw TranslationException(
                "번역 결과를 받지 못했습니다. '재전송'을 눌러 다시 시도해 주세요."
            )

        val cleanedJson = stripCodeFences(textPart)
        val result = try {
            json.decodeFromString<TranslationResult>(cleanedJson)
        } catch (e: Exception) {
            throw TranslationException(
                "번역 JSON 파싱에 실패했습니다. '재전송'을 눌러 주세요.",
                e
            )
        }

        if (result.ko.isBlank() && result.vi.isBlank()) {
            throw TranslationException("음성을 인식하지 못했습니다. 다시 말씀해 주세요.")
        }

        return TranslationResult(
            ko = result.ko.trim(),
            vi = result.vi.trim()
        )
    }

    private fun stripCodeFences(raw: String): String {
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

    private fun mapHttpErrorMessage(statusCode: Int): String = when (statusCode) {
        400 -> "요청 형식 오류(400)가 발생했습니다. API 키와 설정을 확인한 뒤 '재전송'을 눌러 주세요."
        401, 403 -> "API 키 인증에 실패했습니다($statusCode). GEMINI_API_KEY를 확인해 주세요."
        429 -> "요청 한도를 초과했습니다(429). 잠시 후 '재전송'을 눌러 주세요."
        in 500..599 -> "번역 서버 일시 오류($statusCode)입니다. 잠시 후 '재전송'을 눌러 주세요."
        else -> "번역 요청에 실패했습니다(HTTP $statusCode). '재전송'을 눌러 주세요."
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
        private const val USER_INSTRUCTION =
            "입력된 한국어 음성을 받아적고 베트남어로 번역해 JSON으로 응답해."
        private const val SYSTEM_PROMPT =
            "너는 베트남 현지 여행 통역사야. 입력된 한국어 음성을 정확히 받아적고(ko), " +
                "식당·택시·쇼핑·호텔 등 여행 상황에서 현지인이 바로 이해할 수 있는 자연스러운 " +
                "베트남어 구어체(vi)로 번역해. 반드시 {\"ko\": \"...\", \"vi\": \"...\"} JSON 형식으로만 응답해."

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private const val CONNECT_TIMEOUT_SEC = 5L
        private const val READ_TIMEOUT_SEC = 10L
        private const val WRITE_TIMEOUT_SEC = 10L

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }
}
