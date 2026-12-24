package com.onetouch.translator

import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.network.TranslationException
import com.onetouch.translator.network.UpstageSolarTranslatorClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class UpstageSolarClientTest {

    private val client = UpstageSolarTranslatorClient(
        apiKeyProvider = { "up_test_key" },
        modelProvider = { SolarModel.SOLAR_PRO_4 }
    )

    @Test
    fun defaultHttpClient_usesUpgradedTravelTimeoutsAndEndpoint() {
        val okHttp = UpstageSolarTranslatorClient.defaultHttpClient()
        assertEquals(10_000, okHttp.connectTimeoutMillis)
        assertEquals(25_000, okHttp.readTimeoutMillis)
        assertEquals(20_000, okHttp.writeTimeoutMillis)
        assertEquals("https://api.upstage.ai/v1/chat/completions", UpstageSolarTranslatorClient.UPSTAGE_CHAT_ENDPOINT)
    }

    @Test
    fun buildChatRequestPayload_usesActiveModelReasoningNoneAndStrictJsonSchema() {
        val proPayload = client.buildChatRequestPayload("계산서 주세요", TranslationDirection.KO_TO_VI, SolarModel.SOLAR_PRO_4)
        val proObj = Json.parseToJsonElement(proPayload).jsonObject

        assertEquals("solar-pro-4", proObj["model"]!!.jsonPrimitive.content)
        assertEquals("none", proObj["reasoning_effort"]!!.jsonPrimitive.content)
        val formatObj = proObj["response_format"]!!.jsonObject
        assertEquals("json_schema", formatObj["type"]!!.jsonPrimitive.content)
        val schemaWrapper = formatObj["json_schema"]!!.jsonObject
        assertTrue(schemaWrapper["strict"]!!.jsonPrimitive.boolean)
        val schema = schemaWrapper["schema"]!!.jsonObject
        assertFalse(schema["additionalProperties"]!!.jsonPrimitive.boolean)
        val required = schema["required"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("ko", "vi"), required)

        val miniPayload = client.buildChatRequestPayload("Xin chào", TranslationDirection.VI_TO_KO, SolarModel.SOLAR_MINI_4_5)
        val miniObj = Json.parseToJsonElement(miniPayload).jsonObject
        assertEquals("solar-mini-4-5", miniObj["model"]!!.jsonPrimitive.content)
        assertEquals("none", miniObj["reasoning_effort"]!!.jsonPrimitive.content)
    }

    @Test
    fun parseTranslationResponse_parsesOpenAiContentAndIgnoresReasoning() {
        val raw = """
            {
              "id": "chatcmpl-123",
              "object": "chat.completion",
              "model": "solar-pro-4-260806",
              "choices": [
                {
                  "index": 0,
                  "message": {
                    "role": "assistant",
                    "reasoning": "Translating politely...",
                    "content": "{\"ko\": \"계산서 주세요\", \"vi\": \"Cho tôi tính tiền.\"}"
                  },
                  "finish_reason": "stop"
                }
              ]
            }
        """.trimIndent()

        val result = client.parseTranslationResponse(raw)
        assertEquals("계산서 주세요", result.ko)
        assertEquals("Cho tôi tính tiền.", result.vi)
    }

    @Test
    fun parseTranslationResponse_stripsMarkdownCodeFences() {
        val fenced = "```json\n{\"ko\": \" 물 주세요 \", \"vi\": \" Cho tôi nước. \"}\n```"
        assertEquals("{\"ko\": \" 물 주세요 \", \"vi\": \" Cho tôi nước. \"}", client.stripCodeFences(fenced))

        val raw = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "```JSON\n{\"ko\": \"고수 빼주세요\", \"vi\": \"Không bỏ rau mùi.\"}\n```"
                  },
                  "finish_reason": "stop"
                }
              ]
            }
        """.trimIndent()

        val result = client.parseTranslationResponse(raw)
        assertEquals("고수 빼주세요", result.ko)
        assertEquals("Không bỏ rau mùi.", result.vi)
    }

    @Test
    fun parseTranslationResponse_rejectsTruncatedLengthFinishReason() {
        val raw = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "{\"ko\": \"길고 긴"
                  },
                  "finish_reason": "length"
                }
              ]
            }
        """.trimIndent()

        try {
            client.parseTranslationResponse(raw)
            fail("Expected TranslationException for truncated response")
        } catch (e: TranslationException) {
            assertEquals(TranslationErrorKind.PARSE_ERROR, e.kind)
        }
    }

    @Test
    fun parseTranslationResponse_throwsEmptyTranscriptionWhenBothBlankOrChoicesEmpty() {
        val blankContent = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "{\"ko\": \"   \", \"vi\": \"\"}"
                  },
                  "finish_reason": "stop"
                }
              ]
            }
        """.trimIndent()

        try {
            client.parseTranslationResponse(blankContent)
            fail("Expected TranslationException for blank ko/vi")
        } catch (e: TranslationException) {
            assertEquals(TranslationErrorKind.EMPTY_TRANSCRIPTION, e.kind)
        }

        try {
            client.parseTranslationResponse("""{"choices": []}""")
            fail("Expected TranslationException for empty choices")
        } catch (e: TranslationException) {
            assertEquals(TranslationErrorKind.EMPTY_TRANSCRIPTION, e.kind)
        }
    }

    @Test
    fun parseTranslationResponse_throwsParseErrorOnMalformedJson() {
        try {
            client.parseTranslationResponse("not-valid-json")
            fail("Expected TranslationException for malformed outer JSON")
        } catch (e: TranslationException) {
            assertEquals(TranslationErrorKind.PARSE_ERROR, e.kind)
        }

        val badInner = """
            {
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "{broken"
                  },
                  "finish_reason": "stop"
                }
              ]
            }
        """.trimIndent()

        try {
            client.parseTranslationResponse(badInner)
            fail("Expected TranslationException for malformed inner JSON")
        } catch (e: TranslationException) {
            assertEquals(TranslationErrorKind.PARSE_ERROR, e.kind)
        }
    }

    @Test
    fun mapHttpError_andMapIoException_classifyProperly() {
        assertEquals(TranslationErrorKind.BAD_REQUEST, client.mapHttpError(400).first)
        assertEquals(TranslationErrorKind.AUTH_ERROR, client.mapHttpError(401).first)
        assertEquals(TranslationErrorKind.AUTH_ERROR, client.mapHttpError(403).first)
        assertEquals(TranslationErrorKind.RATE_LIMITED, client.mapHttpError(429).first)
        assertEquals(TranslationErrorKind.SERVER_ERROR, client.mapHttpError(500).first)
        assertEquals(TranslationErrorKind.SERVER_ERROR, client.mapHttpError(503).first)
        assertTrue(client.mapHttpError(401).second.contains("UPSTAGE_API_KEY"))
        assertTrue(client.mapHttpError(429).second.contains("429"))

        assertEquals(TranslationErrorKind.TIMEOUT, client.mapIoException(SocketTimeoutException("timeout")).first)
        assertEquals(TranslationErrorKind.OFFLINE, client.mapIoException(UnknownHostException("no host")).first)
        assertEquals(TranslationErrorKind.OFFLINE, client.mapIoException(ConnectException("refused")).first)
        assertEquals(TranslationErrorKind.NETWORK_IO, client.mapIoException(IOException("reset")).first)
    }
}
