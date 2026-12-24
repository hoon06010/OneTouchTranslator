package com.onetouch.translator

import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.network.GeminiTranslatorClient
import com.onetouch.translator.network.TranslationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GeminiResponseParserTest {

    private val client = GeminiTranslatorClient(apiKeyProvider = { "test-key" })

    @Test
    fun defaultHttpClient_usesUpgradedTravelTimeouts() {
        val okHttp = GeminiTranslatorClient.defaultHttpClient()
        assertEquals(10_000, okHttp.connectTimeoutMillis)
        assertEquals(25_000, okHttp.readTimeoutMillis)
        assertEquals(20_000, okHttp.writeTimeoutMillis)
        assertEquals(10L, GeminiTranslatorClient.CONNECT_TIMEOUT_SEC)
        assertEquals(25L, GeminiTranslatorClient.READ_TIMEOUT_SEC)
        assertEquals(20L, GeminiTranslatorClient.WRITE_TIMEOUT_SEC)
    }

    @Test
    fun parseTranslationResponse_parsesPlainJsonAndSkipsThoughtParts() {
        val raw = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "thought": true, "text": "thinking..." },
                      { "text": "{\"ko\": \"계산서 주세요\", \"vi\": \"Cho tôi tính tiền.\"}" }
                    ]
                  }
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
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "```JSON\n{\"ko\": \"고수 빼주세요\", \"vi\": \"Không bỏ rau mùi.\"}\n```" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val result = client.parseTranslationResponse(raw)
        assertEquals("고수 빼주세요", result.ko)
        assertEquals("Không bỏ rau mùi.", result.vi)
    }

    @Test
    fun parseTranslationResponse_throwsEmptyTranscriptionWhenBothBlank() {
        val raw = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "{\"ko\": \"   \", \"vi\": \"\"}" }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        try {
            client.parseTranslationResponse(raw)
            fail("Expected TranslationException for empty result")
        } catch (e: TranslationException) {
            assertEquals(TranslationErrorKind.EMPTY_TRANSCRIPTION, e.kind)
        }
    }

    @Test
    fun parseTranslationResponse_throwsEmptyTranscriptionWhenCandidatesMissing() {
        try {
            client.parseTranslationResponse("""{"candidates": []}""")
            fail("Expected TranslationException for missing candidates")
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
              "candidates": [
                {
                  "content": {
                    "parts": [
                      { "text": "{broken" }
                    ]
                  }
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
    fun mapHttpError_classifiesStatusCodesProperly() {
        assertEquals(TranslationErrorKind.BAD_REQUEST, client.mapHttpError(400).first)
        assertEquals(TranslationErrorKind.AUTH_ERROR, client.mapHttpError(401).first)
        assertEquals(TranslationErrorKind.AUTH_ERROR, client.mapHttpError(403).first)
        assertEquals(TranslationErrorKind.RATE_LIMITED, client.mapHttpError(429).first)
        assertEquals(TranslationErrorKind.SERVER_ERROR, client.mapHttpError(500).first)
        assertEquals(TranslationErrorKind.SERVER_ERROR, client.mapHttpError(503).first)
        assertTrue(client.mapHttpError(401).second.contains("401"))
        assertTrue(client.mapHttpError(429).second.contains("429"))
    }

    @Test
    fun mapIoException_classifiesNetworkExceptionsProperly() {
        assertEquals(TranslationErrorKind.TIMEOUT, client.mapIoException(SocketTimeoutException("timeout")).first)
        assertEquals(TranslationErrorKind.OFFLINE, client.mapIoException(UnknownHostException("no host")).first)
        assertEquals(TranslationErrorKind.OFFLINE, client.mapIoException(ConnectException("refused")).first)
        assertEquals(TranslationErrorKind.NETWORK_IO, client.mapIoException(IOException("reset")).first)
    }
}
