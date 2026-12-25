package com.onetouch.translator

import com.onetouch.translator.data.InMemoryKeyValueStorage
import com.onetouch.translator.data.SettingsRepository
import com.onetouch.translator.model.PhraseCategory
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.model.TravelPhrasebook
import com.onetouch.translator.model.TtsSpeechRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationDirectionAndPhrasebookTest {

    @Test
    fun directionFlip_andLocaleTags_areBidirectional() {
        val koToVi = TranslationDirection.KO_TO_VI
        val viToKo = koToVi.flip()

        assertEquals(TranslationDirection.VI_TO_KO, viToKo)
        assertEquals(TranslationDirection.KO_TO_VI, viToKo.flip())

        assertEquals("ko-KR", koToVi.speechLocaleTag)
        assertEquals("vi-VN", viToKo.speechLocaleTag)
        assertEquals("KO → VI", koToVi.shortLabel)
        assertEquals("VI → KO", viToKo.shortLabel)
    }

    @Test
    fun direction_extractsSourceAndTargetCorrectly() {
        assertEquals("안녕하세요", TranslationDirection.KO_TO_VI.extractSourceText("안녕하세요", "Xin chào"))
        assertEquals("Xin chào", TranslationDirection.KO_TO_VI.extractTargetText("안녕하세요", "Xin chào"))
        assertEquals("Xin chào", TranslationDirection.VI_TO_KO.extractSourceText("안녕하세요", "Xin chào"))
        assertEquals("안녕하세요", TranslationDirection.VI_TO_KO.extractTargetText("안녕하세요", "Xin chào"))
    }

    @Test
    fun settingsRepository_persistsDirectionModeSolarModelKeyRateAndAutoRecord() {
        val storage = InMemoryKeyValueStorage()
        val repo = SettingsRepository(storage)

        assertEquals(TranslationMode.AUTO, repo.settings.value.translationMode)
        assertEquals(SolarModel.SOLAR_MINI_4_5, repo.settings.value.solarModel)
        assertEquals(TranslationDirection.KO_TO_VI, repo.settings.value.direction)
        assertTrue(repo.settings.value.autoRecordOnLaunch)
        assertFalse(repo.settings.value.autoPlayTts)
        assertEquals(TtsSpeechRate.NORMAL, repo.settings.value.ttsSpeechRate)

        val toggled = repo.toggleDirection()
        assertEquals(TranslationDirection.VI_TO_KO, toggled)
        repo.setTranslationMode(TranslationMode.OFFLINE_ON_DEVICE)
        repo.setSolarModel(SolarModel.SOLAR_MINI_4_5)
        repo.setAutoRecordOnLaunch(false)
        repo.setAutoPlayTts(true)
        repo.setTtsSpeechRate(TtsSpeechRate.SLOW)
        repo.setCustomApiKey("  up_secret_key  ")

        val reloaded = SettingsRepository(storage)
        assertEquals(TranslationDirection.VI_TO_KO, reloaded.settings.value.direction)
        assertEquals(TranslationMode.OFFLINE_ON_DEVICE, reloaded.settings.value.translationMode)
        assertEquals(SolarModel.SOLAR_MINI_4_5, reloaded.settings.value.solarModel)
        assertFalse(reloaded.settings.value.autoRecordOnLaunch)
        assertTrue(reloaded.settings.value.autoPlayTts)
        assertEquals(TtsSpeechRate.SLOW, reloaded.settings.value.ttsSpeechRate)
        assertEquals("up_secret_key", reloaded.settings.value.customApiKey)
        assertEquals("up_secret_key", reloaded.resolveEffectiveApiKey("up_fallback_key"))

        reloaded.setAutoPlayTts(false)
        assertFalse(SettingsRepository(storage).settings.value.autoPlayTts)

        reloaded.clearCustomApiKey()
        assertEquals("up_fallback_key", reloaded.resolveEffectiveApiKey("up_fallback_key"))
    }

    @Test
    fun travelPhrasebook_coversAllFourCategoriesWithNonBlankContent() {
        val expectedCategories = listOf(
            PhraseCategory.DINING,
            PhraseCategory.TRANSPORT,
            PhraseCategory.SHOPPING,
            PhraseCategory.HOTEL_EMERGENCY
        )

        expectedCategories.forEach { category ->
            val phrases = TravelPhrasebook.phrasesFor(category)
            assertTrue("Category ${category.name} should have at least 5 phrases", phrases.size >= 5)
            phrases.forEach { phrase ->
                assertTrue(phrase.korean.isNotBlank())
                assertTrue(phrase.vietnamese.isNotBlank())
                assertTrue(phrase.pronunciation.isNotBlank())
            }
        }

        val uniqueIds = TravelPhrasebook.allPhrases.map { it.id }.toSet()
        assertEquals(TravelPhrasebook.allPhrases.size, uniqueIds.size)
    }
}
