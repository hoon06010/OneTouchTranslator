package com.onetouch.translator.network

import android.util.Base64
import com.onetouch.translator.BuildConfig
import com.onetouch.translator.model.GeminiModel
import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.vision.MenuParseResponse
import com.onetouch.translator.vision.ProductTranslationSummary
import com.onetouch.translator.vision.VisionOutputParsers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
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

/**
 * REST client for Gemini 2.5 Flash (`generateContent`) using Structured Output
 * (`responseMimeType = "application/json"` + `responseSchema`) for online menu parsing
 * and optional user-triggered cloud fallback for product translation.
 */
class GeminiVisionClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val apiKeyProvider: () -> String = { BuildConfig.GEMINI_API_KEY },
    private val modelProvider: () -> GeminiModel = { GeminiModel.FLASH_2_5 }
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun parseMenuImages(jpegImages: List<ByteArray>): MenuParseResponse = withContext(Dispatchers.IO) {
        val apiKey = requireApiKey()
        if (jpegImages.isEmpty()) {
            throw TranslationException(
                message = "분석할 메뉴판 이미지가 없습니다.",
                kind = TranslationErrorKind.BAD_REQUEST
            )
        }

        val encodedImages = jpegImages.map { bytes ->
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
        val payload = buildMenuRequestPayload(encodedImages)
        val responseBody = executePost(payload, apiKey)
        parseMenuGenerateResponse(responseBody)
    }

    suspend fun analyzeProductImageCloudFallback(jpegBytes: ByteArray): ProductTranslationSummary =
        withContext(Dispatchers.IO) {
            val apiKey = requireApiKey()
            val encoded = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
            val payload = buildProductRequestPayload(encoded)
            val responseBody = executePost(payload, apiKey)
            parseProductGenerateResponse(responseBody)
        }

    /**
     * Text-only completion used to post-process OCR output. No image tokens are sent, so a
     * request costs a small fraction of an image-based `parseMenuImages` call.
     */
    suspend fun completePlainText(systemInstruction: String, userPrompt: String, maxOutputTokens: Int): String =
        withContext(Dispatchers.IO) {
            val apiKey = requireApiKey()
            val payload = buildPlainTextRequestPayload(systemInstruction, userPrompt, maxOutputTokens)
            extractCandidateText(executePost(payload, apiKey))
        }

    internal fun buildPlainTextRequestPayload(
        systemInstruction: String,
        userPrompt: String,
        maxOutputTokens: Int
    ): String = buildJsonObject {
        put("systemInstruction", buildJsonObject {
            put("parts", buildJsonArray { add(buildJsonObject { put("text", systemInstruction) }) })
        })
        put("contents", buildJsonArray {
            add(buildJsonObject {
                put("role", "user")
                put("parts", buildJsonArray { add(buildJsonObject { put("text", userPrompt) }) })
            })
        })
        put("generationConfig", buildJsonObject {
            put("temperature", 0.1)
            put("maxOutputTokens", maxOutputTokens)
            put("thinkingConfig", buildJsonObject { put("thinkingBudget", 0) })
        })
    }.toString()

    internal fun buildMenuRequestPayload(base64JpegImages: List<String>): String {
        val root = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject {
                        put("text", MENU_SYSTEM_INSTRUCTION)
                    })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        base64JpegImages.forEach { encoded ->
                            add(buildJsonObject {
                                put("inlineData", buildJsonObject {
                                    put("mimeType", "image/jpeg")
                                    put("data", encoded)
                                })
                            })
                        }
                        add(buildJsonObject {
                            put(
                                "text",
                                "첨부한 베트남 메뉴판 사진 ${base64JpegImages.size}장에서 모든 메뉴 항목을 중복 없이 추출해 지정된 JSON 스키마로 반환하세요."
                            )
                        })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.1)
                // Gemini 2.5 "thinking" adds several seconds of hidden reasoning tokens before the
                // first output token; structured OCR-style extraction does not benefit from it.
                put("thinkingConfig", buildJsonObject { put("thinkingBudget", 0) })
                put("responseMimeType", "application/json")
                put("responseSchema", menuResponseSchema())
            })
        }
        return root.toString()
    }

    internal fun buildProductRequestPayload(base64JpegImage: String): String {
        val root = buildJsonObject {
            put("systemInstruction", buildJsonObject {
                put("parts", buildJsonArray {
                    add(buildJsonObject {
                        put("text", PRODUCT_SYSTEM_INSTRUCTION)
                    })
                })
            })
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", buildJsonArray {
                        add(buildJsonObject {
                            put("inlineData", buildJsonObject {
                                put("mimeType", "image/jpeg")
                                put("data", base64JpegImage)
                            })
                        })
                        add(buildJsonObject {
                            put(
                                "text",
                                "첨부된 베트남 상품 라벨/패키지 이미지를 읽고 상품명 및 종류, 핵심 특징·맛·용도, 주의사항(알레르기·고수 포함 여부·사용법), 원문 텍스트를 JSON으로 요약하세요."
                            )
                        })
                    })
                })
            })
            put("generationConfig", buildJsonObject {
                put("temperature", 0.15)
                // Gemini 2.5 "thinking" adds several seconds of hidden reasoning tokens before the
                // first output token; structured OCR-style extraction does not benefit from it.
                put("thinkingConfig", buildJsonObject { put("thinkingBudget", 0) })
                put("responseMimeType", "application/json")
                put("responseSchema", productResponseSchema())
            })
        }
        return root.toString()
    }

    internal fun parseMenuGenerateResponse(rawBody: String): MenuParseResponse {
        val text = extractCandidateText(rawBody)
        return VisionOutputParsers.parseMenuResponse(text)
    }

    internal fun parseProductGenerateResponse(rawBody: String): ProductTranslationSummary {
        val text = extractCandidateText(rawBody)
        return VisionOutputParsers.parseProductSummary(text)
    }

    private fun extractCandidateText(rawBody: String): String {
        val root = try {
            json.parseToJsonElement(rawBody).jsonObject
        } catch (e: Exception) {
            throw TranslationException(
                message = "Gemini 응답 형식을 해석하지 못했습니다.",
                kind = TranslationErrorKind.PARSE_ERROR,
                cause = e
            )
        }

        val candidates = root["candidates"] as? JsonArray
            ?: throw TranslationException(
                message = "Gemini 분석 결과를 받지 못했습니다.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        val firstCandidate = candidates.firstOrNull() as? JsonObject
            ?: throw TranslationException(
                message = "Gemini 분석 결과가 비어 있습니다.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )

        val parts = (firstCandidate["content"] as? JsonObject)?.get("parts") as? JsonArray
            ?: throw TranslationException(
                message = "Gemini 응답 본문이 비어 있습니다.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )

        val combined = buildString {
            parts.forEach { part ->
                val obj = part as? JsonObject ?: return@forEach
                val text = (obj["text"] as? JsonPrimitive)?.contentOrNull
                if (!text.isNullOrBlank()) {
                    append(text)
                }
            }
        }.trim()

        if (combined.isBlank()) {
            throw TranslationException(
                message = "Gemini 텍스트 결과가 비어 있습니다.",
                kind = TranslationErrorKind.EMPTY_TRANSCRIPTION
            )
        }
        return combined
    }

    private fun requireApiKey(): String {
        val key = apiKeyProvider().trim()
        if (key.isBlank()) {
            throw TranslationException(
                message = "GEMINI_API_KEY가 설정되지 않았습니다. 설정에서 Gemini API 키를 입력하거나 오프라인 크롭 모드를 사용해 주세요.",
                kind = TranslationErrorKind.MISSING_API_KEY
            )
        }
        return key
    }

    private suspend fun executePost(payloadJson: String, apiKey: String): String {
        val request = Request.Builder()
            .url(endpointFor(modelProvider()))
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json; charset=utf-8")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return suspendCancellableCoroutine { cont ->
            val call = httpClient.newCall(request)
            cont.invokeOnCancellation { call.cancel() }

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
                                        message = "Gemini 응답 데이터를 읽는 중 오류가 발생했습니다.",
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
    }

    internal fun mapHttpError(statusCode: Int): Pair<TranslationErrorKind, String> = when (statusCode) {
        400 -> TranslationErrorKind.BAD_REQUEST to
            "Gemini 요청 형식 오류(400)가 발생했습니다. 이미지나 API 설정을 확인해 주세요."
        401, 403 -> TranslationErrorKind.AUTH_ERROR to
            "Gemini API 키 인증에 실패했습니다($statusCode). 설정에서 GEMINI_API_KEY를 확인해 주세요."
        429 -> TranslationErrorKind.RATE_LIMITED to
            "Gemini 요청 한도를 초과했습니다(429). 잠시 후 다시 시도하거나 오프라인 크롭 모드를 사용해 주세요."
        in 500..599 -> TranslationErrorKind.SERVER_ERROR to
            "Gemini 서버 일시 오류($statusCode)입니다. 오프라인 크롭 모드로 전환할 수 있습니다."
        else -> TranslationErrorKind.SERVER_ERROR to
            "Gemini 메뉴 분석 요청에 실패했습니다(HTTP $statusCode)."
    }

    internal fun mapIoException(e: IOException): Pair<TranslationErrorKind, String> = when (e) {
        is SocketTimeoutException -> TranslationErrorKind.TIMEOUT to
            "Gemini 응답 시간이 초과되었습니다. 오프라인 크롭 모드로 이어서 추출할 수 있습니다."
        is UnknownHostException,
        is ConnectException,
        is NoRouteToHostException -> TranslationErrorKind.OFFLINE to
            "인터넷에 연결할 수 없어 오프라인 크롭 모드로 전환합니다."
        else -> TranslationErrorKind.NETWORK_IO to
            "네트워크 오류가 발생했습니다. 오프라인 크롭 모드로 이어서 추출할 수 있습니다."
    }

    private fun menuResponseSchema(): JsonObject = buildJsonObject {
        put("type", "OBJECT")
        put("properties", buildJsonObject {
            put("currency", buildJsonObject {
                put("type", "STRING")
                put("description", "Currency code such as VND")
            })
            put("items", buildJsonObject {
                put("type", "ARRAY")
                put("items", buildJsonObject {
                    put("type", "OBJECT")
                    put("properties", buildJsonObject {
                        put("id", buildJsonObject {
                            put("type", "STRING")
                            put("description", "Sequential item id such as item_1")
                        })
                        put("category", buildJsonObject {
                            put("type", "STRING")
                            put("description", "Korean category label e.g. 음료, 쌀국수/면, 밥/볶음, 구이/고기, 해산물, 사이드/디저트")
                        })
                        put("original_name", buildJsonObject {
                            put("type", "STRING")
                            put("description", "Original Vietnamese menu name preserving diacritics")
                        })
                        put("translated_name", buildJsonObject {
                            put("type", "STRING")
                            put("description", "Natural Korean menu name for travelers")
                        })
                        put("price", buildJsonObject {
                            put("type", "INTEGER")
                            put("description", "Full integer price in VND (e.g., 35k -> 35000). Use 0 if unreadable.")
                        })
                        put("needs_review", buildJsonObject {
                            put("type", "BOOLEAN")
                            put("description", "True when price or text is blurry, ambiguous, market-priced, or has multiple sizes")
                        })
                    })
                    put("required", buildJsonArray {
                        add(JsonPrimitive("id"))
                        add(JsonPrimitive("category"))
                        add(JsonPrimitive("original_name"))
                        add(JsonPrimitive("translated_name"))
                        add(JsonPrimitive("price"))
                        add(JsonPrimitive("needs_review"))
                    })
                })
            })
        })
        put("required", buildJsonArray {
            add(JsonPrimitive("currency"))
            add(JsonPrimitive("items"))
        })
    }

    private fun productResponseSchema(): JsonObject = buildJsonObject {
        put("type", "OBJECT")
        put("properties", buildJsonObject {
            put("product_name_and_type", buildJsonObject { put("type", "STRING") })
            put("key_features", buildJsonObject { put("type", "STRING") })
            put("precautions", buildJsonObject { put("type", "STRING") })
            put("original_text", buildJsonObject { put("type", "STRING") })
        })
        put("required", buildJsonArray {
            add(JsonPrimitive("product_name_and_type"))
            add(JsonPrimitive("key_features"))
            add(JsonPrimitive("precautions"))
            add(JsonPrimitive("original_text"))
        })
    }

    companion object {
        internal const val GEMINI_2_5_FLASH_ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"

        internal fun endpointFor(model: GeminiModel): String =
            "https://generativelanguage.googleapis.com/v1beta/models/${model.modelId}:generateContent"

        /**
         * Pre-opens TCP+TLS to the Gemini host so the first menu upload skips the handshake.
         */
        fun warmUpConnection(client: OkHttpClient = defaultHttpClient()) {
            val request = Request.Builder().url("https://generativelanguage.googleapis.com/").head().build()
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = Unit
                override fun onResponse(call: Call, response: Response) {
                    response.close()
                }
            })
        }
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal const val CONNECT_TIMEOUT_SEC = 15L
        internal const val READ_TIMEOUT_SEC = 45L
        internal const val WRITE_TIMEOUT_SEC = 30L

        private val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
                .writeTimeout(WRITE_TIMEOUT_SEC, TimeUnit.SECONDS)
                .build()
        }

        internal fun defaultHttpClient(): OkHttpClient = sharedClient

        private val MENU_SYSTEM_INSTRUCTION = """
            당신은 베트남 식당 메뉴판 분석 전문가입니다.
            모든 메뉴 항목을 정확히 읽어 JSON 스키마로 반환하세요.
            규칙:
            1. original_name: 베트남어 성조(dấu)를 정확히 유지하세요 (예: Cà phê sữa đá).
            2. translated_name: 한국인 여행객이 직관적으로 이해할 수 있는 자연스러운 한국어 메뉴명으로 번역하세요 (예: 연유 아이스 커피).
            3. category: 한국어 짧은 분류명 사용 ("음료", "쌀국수/면", "밥/볶음", "구이/고기", "해산물", "사이드/디저트", "기타").
            4. price: 베트남 메뉴판의 "35k", "35K", "35.000", "35,000đ" 표기를 전체 정수 VND(예: 35000)로 변환하세요. 읽기 어렵거나 시가이면 0을 넣고 needs_review=true로 설정하세요.
            5. needs_review: 글씨가 흐리거나 손글씨라 불확실하거나 사이즈별 가격이 여러 개이거나 0원(시가)이면 true로 설정하세요.
            6. currency: 기본 "VND".
            7. id: "item_1", "item_2" 순서로 부여하세요.
        """.trimIndent()

        private val PRODUCT_SYSTEM_INSTRUCTION = """
            당신은 베트남 여행용 상품 라벨 번역기입니다.
            이미지에 실제로 보이는 정보만 바탕으로 환각 없이 아래 4개 필드를 한국어로 요약하세요:
            - product_name_and_type: 상품명 및 종류 (예: 코코넛 크래커 / 샴푸)
            - key_features: 핵심 특징·맛·용도 (1~2줄)
            - precautions: 주의사항 (알레르기 유발 성분, 고수 포함 여부, 사용법, 보관법 등)
            - original_text: 읽힌 주요 베트남어 원문
        """.trimIndent()
    }
}
