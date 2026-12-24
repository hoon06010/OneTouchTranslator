package com.onetouch.translator.data

import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.TranslationHistoryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Persists up to [MAX_ITEMS] recent translations as JSON ordered newest-first.
 */
class TranslationHistoryStore(
    private val storage: KeyValueStorage
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _entries = MutableStateFlow(loadEntries())
    val entries: StateFlow<List<TranslationHistoryEntry>> = _entries.asStateFlow()

    fun add(
        sourceText: String,
        targetText: String,
        direction: TranslationDirection,
        engine: TranslationEngine,
        timestampMillis: Long = System.currentTimeMillis(),
        id: String = UUID.randomUUID().toString()
    ) {
        val cleanSource = sourceText.trim()
        val cleanTarget = targetText.trim()
        if (cleanTarget.isEmpty()) return

        val newEntry = TranslationHistoryEntry(
            id = id,
            sourceText = cleanSource,
            targetText = cleanTarget,
            direction = direction,
            engine = engine,
            timestampMillis = timestampMillis
        )

        val updated = (_entries.value
            .filterNot { existing ->
                existing.sourceText == cleanSource &&
                    existing.targetText == cleanTarget &&
                    existing.direction == direction
            } + newEntry)
            .sortedByDescending { it.timestampMillis }
            .take(MAX_ITEMS)

        persist(updated)
    }

    fun deleteById(id: String) {
        val updated = _entries.value.filterNot { it.id == id }
        persist(updated)
    }

    fun clearAll() {
        storage.remove(KEY_HISTORY_JSON)
        _entries.value = emptyList()
    }

    private fun loadEntries(): List<TranslationHistoryEntry> {
        val raw = storage.getString(KEY_HISTORY_JSON, null)
        if (raw.isNullOrBlank()) return emptyList()

        return try {
            json.decodeFromString<List<TranslationHistoryEntry>>(raw)
                .sortedByDescending { it.timestampMillis }
                .take(MAX_ITEMS)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persist(list: List<TranslationHistoryEntry>) {
        val encoded = json.encodeToString(list)
        storage.putString(KEY_HISTORY_JSON, encoded)
        _entries.value = list
    }

    companion object {
        const val PREFS_NAME = "translator_history"
        const val MAX_ITEMS = 30
        private const val KEY_HISTORY_JSON = "history_entries_json"
    }
}
