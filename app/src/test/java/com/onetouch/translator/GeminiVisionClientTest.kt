package com.onetouch.translator

import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.network.GeminiVisionClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

class GeminiVisionClientTest {

    private val client = GeminiVisionClient(apiKeyProvider = { "AIza_test_key" })

    @Test
    fun buildMenuRequestPayload_setsJsonResponseMimeTypeSchemaAndInlineImages() {
        val payload = client.buildMenuRequestPayload(listOf("BASE64_PAGE_1", "BASE64_PAGE_2"))
        val obj = Json.parseToJsonElement(payload).jsonObject

        val genConfig = obj["generationConfig"]!!.jsonObject
        assertEquals("application/json", genConfig["responseMimeType"]!!.jsonPrimitive.content)

        val schema = genConfig["responseSchema"]!!.jsonObject
        val requiredRoot = schema["required"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("currency", "items"), requiredRoot)

        val itemRequired = schema["properties"]!!
            .jsonObject["items"]!!
            .jsonObject["items"]!!
            .jsonObject["required"]!!
            .jsonArray
            .map { it.jsonPrimitive.content }
        assertEquals(
            listOf("id", "category", "original_name", "translated_name", "price", "needs_review"),
            itemRequired
        )

        val parts = obj["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray
        assertEquals(3, parts.size) // 2 inlineData JPEG parts + 1 text instruction part
        assertEquals("image/jpeg", parts[0].jsonObject["inlineData"]!!.jsonObject["mimeType"]!!.jsonPrimitive.content)
        assertEquals("BASE64_PAGE_1", parts[0].jsonObject["inlineData"]!!.jsonObject["data"]!!.jsonPrimitive.content)
        assertEquals("BASE64_PAGE_2", parts[1].jsonObject["inlineData"]!!.jsonObject["data"]!!.jsonPrimitive.content)
    }

    @Test
    fun parseMenuGenerateResponse_extractsCandidateTextIntoMenuSchema() {
        val rawBody = """
            {
              "candidates": [
                {
                  "content": {
                    "parts": [
                      {
                        "text": "{\"currency\":\"VND\",\"items\":[{\"id\":\"item_1\",\"category\":\"음료\",\"original_name\":\"Cà phê sữa đá\",\"translated_name\":\"연유 아이스 커피\",\"price\":35000,\"needs_review\":false}]}"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val parsed = client.parseMenuGenerateResponse(rawBody)
        assertEquals("VND", parsed.currency)
        assertEquals(1, parsed.items.size)
        assertEquals("Cà phê sữa đá", parsed.items[0].originalName)
        assertEquals(35000L, parsed.items[0].price)
    }

    @Test
    fun mapHttpErrorAndIoException_classifyProperly() {
        assertEquals(TranslationErrorKind.BAD_REQUEST, client.mapHttpError(400).first)
        assertEquals(TranslationErrorKind.AUTH_ERROR, client.mapHttpError(401).first)
        assertEquals(TranslationErrorKind.AUTH_ERROR, client.mapHttpError(403).first)
        assertTrue(client.mapHttpError(403).second.contains("GEMINI_API_KEY"))
        assertEquals(TranslationErrorKind.RATE_LIMITED, client.mapHttpError(429).first)
        assertEquals(TranslationErrorKind.SERVER_ERROR, client.mapHttpError(500).first)
        assertEquals(TranslationErrorKind.TIMEOUT, client.mapIoException(SocketTimeoutException("timeout")).first)
        assertEquals(TranslationErrorKind.OFFLINE, client.mapIoException(UnknownHostException("offline")).first)
        assertEquals(TranslationErrorKind.NETWORK_IO, client.mapIoException(IOException("reset")).first)
    }
}
