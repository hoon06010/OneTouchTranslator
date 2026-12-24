package com.onetouch.translator

import com.onetouch.translator.data.InMemoryKeyValueStorage
import com.onetouch.translator.data.TranslationHistoryStore
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationHistoryStoreTest {

    @Test
    fun addAndReload_persistsSortedNewestFirst() {
        val storage = InMemoryKeyValueStorage()
        val store = TranslationHistoryStore(storage)

        store.add("안녕하세요", "Xin chào.", TranslationDirection.KO_TO_VI, TranslationEngine.GEMINI, timestampMillis = 100L, id = "1")
        store.add("감사합니다", "Cảm ơn.", TranslationDirection.KO_TO_VI, TranslationEngine.ON_DEVICE, timestampMillis = 300L, id = "2")
        store.add("Bao nhiêu tiền?", "얼마예요?", TranslationDirection.VI_TO_KO, TranslationEngine.GEMINI, timestampMillis = 200L, id = "3")

        val reloaded = TranslationHistoryStore(storage)
        val entries = reloaded.entries.value
        assertEquals(3, entries.size)
        assertEquals(listOf("2", "3", "1"), entries.map { it.id })
        assertEquals("Bao nhiêu tiền?", entries[1].vietnameseText)
        assertEquals("얼마예요?", entries[1].koreanText)
    }

    @Test
    fun add_enforcesMax30Entries() {
        val storage = InMemoryKeyValueStorage()
        val store = TranslationHistoryStore(storage)

        for (i in 1..40) {
            store.add(
                sourceText = "문장 $i",
                targetText = "Câu $i",
                direction = TranslationDirection.KO_TO_VI,
                engine = TranslationEngine.ON_DEVICE,
                timestampMillis = i.toLong(),
                id = "id-$i"
            )
        }

        val entries = store.entries.value
        assertEquals(TranslationHistoryStore.MAX_ITEMS, entries.size)
        assertEquals("id-40", entries.first().id)
        assertEquals("id-11", entries.last().id)
    }

    @Test
    fun add_deduplicatesIdenticalEntriesAndRefreshesTimestamp() {
        val storage = InMemoryKeyValueStorage()
        val store = TranslationHistoryStore(storage)

        store.add("물 주세요", "Cho tôi nước.", TranslationDirection.KO_TO_VI, TranslationEngine.GEMINI, timestampMillis = 100L, id = "old")
        store.add("택시 불러주세요", "Gọi taxi giúp tôi.", TranslationDirection.KO_TO_VI, TranslationEngine.PHRASEBOOK, timestampMillis = 200L, id = "mid")
        store.add("물 주세요", "Cho tôi nước.", TranslationDirection.KO_TO_VI, TranslationEngine.ON_DEVICE, timestampMillis = 500L, id = "new")

        val entries = store.entries.value
        assertEquals(2, entries.size)
        assertEquals("new", entries.first().id)
        assertEquals(TranslationEngine.ON_DEVICE, entries.first().engine)
        assertEquals("mid", entries.last().id)
    }

    @Test
    fun deleteByIdAndClearAll_updatesStorage() {
        val storage = InMemoryKeyValueStorage()
        val store = TranslationHistoryStore(storage)

        store.add("A", "AA", TranslationDirection.KO_TO_VI, TranslationEngine.GEMINI, timestampMillis = 1L, id = "a")
        store.add("B", "BB", TranslationDirection.KO_TO_VI, TranslationEngine.GEMINI, timestampMillis = 2L, id = "b")

        store.deleteById("a")
        assertEquals(listOf("b"), store.entries.value.map { it.id })

        store.clearAll()
        assertTrue(TranslationHistoryStore(storage).entries.value.isEmpty())
    }

    @Test
    fun corruptedJson_recoversGracefullyToEmptyList() {
        val storage = InMemoryKeyValueStorage()
        storage.putString("history_entries_json", "{not-a-json-array")

        val store = TranslationHistoryStore(storage)
        assertTrue(store.entries.value.isEmpty())
    }
}
