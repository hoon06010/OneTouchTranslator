package com.onetouch.translator

import com.onetouch.translator.data.InMemoryKeyValueStorage
import com.onetouch.translator.data.SettingsRepository
import com.onetouch.translator.model.OcrPostProcessor
import com.onetouch.translator.network.GeminiVisionClient
import com.onetouch.translator.data.TranslationCache
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.network.UpstageSolarTranslatorClient
import com.onetouch.translator.vision.MenuOcrParser
import com.onetouch.translator.vision.OcrLine
import com.onetouch.translator.vision.VietnameseMenuGlossary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastPipelineTest {

    private fun line(text: String, left: Int, top: Int, right: Int, bottom: Int = top + 30) =
        OcrLine(text, left, top, right, bottom)

    @Test
    fun menuOcr_parsesSameLinePricesInVariousFormats() {
        val rows = MenuOcrParser.parse(
            listOf(
                line("THỰC ĐƠN", 100, 0, 400),
                line("1. Phở bò tái ........ 45.000đ", 10, 50, 600),
                line("Bún chả 35k", 10, 100, 400),
                line("Cà phê sữa đá 25,000", 10, 150, 400),
                line("Hotline: 0901 234 567", 10, 200, 400)
            )
        )
        assertEquals(3, rows.size)
        assertEquals("Phở bò tái", rows[0].originalName)
        assertEquals(45_000L, rows[0].price)
        assertEquals("Bún chả", rows[1].originalName)
        assertEquals(35_000L, rows[1].price)
        assertEquals(25_000L, rows[2].price)
    }

    @Test
    fun menuOcr_pairsTwoColumnAndStackedLayouts() {
        val rows = MenuOcrParser.parse(
            listOf(
                line("Cơm tấm sườn", 10, 50, 300),
                line("50.000", 500, 52, 600),
                line("Bánh mì thịt", 10, 120, 300),
                line("30.000đ", 20, 155, 120)
            )
        )
        assertEquals(2, rows.size)
        assertEquals("Cơm tấm sườn", rows[0].originalName)
        assertEquals(50_000L, rows[0].price)
        assertEquals("Bánh mì thịt", rows[1].originalName)
        assertEquals(30_000L, rows[1].price)
    }

    @Test
    fun menuOcr_findPriceIgnoresOutOfRangeNumbers() {
        assertNull(MenuOcrParser.findPrice("Bàn số 5"))
        assertNotNull(MenuOcrParser.findPrice("Trà đá 5.000"))
    }

    @Test
    fun glossary_translatesKnownDishesInstantly() {
        val hit = VietnameseMenuGlossary.lookup("Phở Bò")
        assertNotNull(hit)
        assertEquals("소고기 쌀국수", hit!!.korean)
        assertTrue(hit.complete)
        assertNull(VietnameseMenuGlossary.lookup("xyzzy qwerty"))
    }

    @Test
    fun translationCache_returnsPhrasebookAndStoredResultsWithNormalization() {
        val storage = InMemoryKeyValueStorage()
        val cache = TranslationCache(storage, maxEntries = 2)

        val phrase = cache.get("  계산서 주세요 ", TranslationDirection.KO_TO_VI)
        assertEquals("Cho tôi tính tiền.", phrase?.targetText)
        assertEquals(TranslationEngine.PHRASEBOOK, phrase?.engine)

        cache.put("안녕하세요!", "Xin chào", TranslationDirection.KO_TO_VI, TranslationEngine.SOLAR, "Solar")
        assertEquals("Xin chào", cache.get("안녕하세요", TranslationDirection.KO_TO_VI)?.targetText)
        assertNull(cache.get("안녕하세요", TranslationDirection.VI_TO_KO))

        // Persisted and reloaded.
        val reloaded = TranslationCache(storage, maxEntries = 2)
        assertEquals("Xin chào", reloaded.get("안녕하세요", TranslationDirection.KO_TO_VI)?.targetText)

        // LRU eviction.
        reloaded.put("a1", "b1", TranslationDirection.KO_TO_VI, TranslationEngine.SOLAR, null)
        reloaded.put("a2", "b2", TranslationDirection.KO_TO_VI, TranslationEngine.SOLAR, null)
        assertNull(reloaded.get("안녕하세요", TranslationDirection.KO_TO_VI))

        reloaded.clear()
        assertNull(reloaded.get("a2", TranslationDirection.KO_TO_VI))
    }

    @Test
    fun solarFastPath_usesPlainTextPayloadAndParsesPlainResponse() {
        val client = UpstageSolarTranslatorClient(
            apiKeyProvider = { "up_test_key" },
            modelProvider = { SolarModel.SOLAR_MINI_4_5 }
        )
        val payload = client.buildFastChatRequestPayload("안녕하세요", TranslationDirection.KO_TO_VI)
        assertFalse(payload.contains("json_schema"))
        assertTrue(payload.contains(SolarModel.SOLAR_MINI_4_5.modelId))

        val body = """{"choices":[{"message":{"role":"assistant","content":"베트남어: Xin chào"}}]}"""
        val result = client.parseFastTranslationResponse(body, "안녕하세요", TranslationDirection.KO_TO_VI)
        assertEquals("안녕하세요", result.ko)
        assertEquals("Xin chào", result.vi)
    }

    @Test
    fun ocrPostProcessor_defaultsToAutoAndPersistsSelection() {
        val storage = InMemoryKeyValueStorage()
        val repo = SettingsRepository(storage)
        assertEquals(OcrPostProcessor.AUTO, repo.settings.value.ocrPostProcessor)
        repo.setOcrPostProcessor(OcrPostProcessor.GEMMA)
        assertEquals(OcrPostProcessor.GEMMA, SettingsRepository(storage).settings.value.ocrPostProcessor)
        assertEquals(OcrPostProcessor.AUTO, OcrPostProcessor.fromNameOrDefault("unknown"))
    }

    @Test
    fun geminiPlainText_sendsTextOnlyWithoutImagesOrThinking() {
        val payload = GeminiVisionClient(apiKeyProvider = { "k" })
            .buildPlainTextRequestPayload("sys", "1. Phở bò", 128)
        assertFalse(payload.contains("inlineData"))
        assertFalse(payload.contains("responseSchema"))
        assertTrue(payload.contains("\"thinkingBudget\":0"))
        assertTrue(payload.contains("\"maxOutputTokens\":128"))
    }
}
