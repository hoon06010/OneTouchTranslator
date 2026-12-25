package com.onetouch.translator.data

import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.TravelPhrasebook
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class CachedTranslation(
    val key: String,
    val sourceText: String,
    val targetText: String,
    val engine: TranslationEngine,
    val engineLabel: String? = null
)

/**
 * Persistent LRU translation cache + built-in phrasebook index.
 *
 * Repeated sentences ("계산서 주세요", "얼마예요?") are extremely common while travelling; a hit
 * returns in < 1 ms instead of a 0.5-2 s cloud round trip or multi-second on-device generation.
 */
class TranslationCache(
    private val storage: KeyValueStorage,
    private val maxEntries: Int = MAX_ENTRIES
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** Access-ordered LinkedHashMap = O(1) LRU. */
    private val entries = object : LinkedHashMap<String, CachedTranslation>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedTranslation>?): Boolean =
            size > maxEntries
    }

    init {
        val raw = storage.getString(KEY_CACHE_JSON, null)
        if (!raw.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<CachedTranslation>>(raw) }
                .getOrNull()
                ?.forEach { entries[it.key] = it }
        }
    }

    @Synchronized
    fun get(text: String, direction: TranslationDirection): CachedTranslation? {
        val key = keyOf(text, direction)
        entries[key]?.let { return it }
        return phrasebookLookup(key, direction)
    }

    @Synchronized
    fun put(
        sourceText: String,
        targetText: String,
        direction: TranslationDirection,
        engine: TranslationEngine,
        engineLabel: String?
    ) {
        if (sourceText.isBlank() || targetText.isBlank()) return
        val key = keyOf(sourceText, direction)
        entries[key] = CachedTranslation(key, sourceText.trim(), targetText.trim(), engine, engineLabel)
        storage.putString(KEY_CACHE_JSON, json.encodeToString(entries.values.toList()))
    }

    @Synchronized
    fun clear() {
        entries.clear()
        storage.remove(KEY_CACHE_JSON)
    }

    private fun phrasebookLookup(key: String, direction: TranslationDirection): CachedTranslation? {
        val index = when (direction) {
            TranslationDirection.KO_TO_VI -> koIndex
            TranslationDirection.VI_TO_KO -> viIndex
        }
        return index[key]
    }

    companion object {
        const val PREFS_NAME = "translation_cache"
        private const val KEY_CACHE_JSON = "cache_json"
        const val MAX_ENTRIES = 300

        /** Normalizes whitespace, case, and trailing punctuation so "얼마예요?" == "얼마예요". */
        fun normalize(text: String): String = text
            .trim()
            .lowercase()
            .replace(Regex("[\\s]+"), " ")
            .trimEnd('.', '!', '?', '。', '？', '！', ' ', ',')

        fun keyOf(text: String, direction: TranslationDirection): String =
            "${direction.name}|${normalize(text)}"

        private val koIndex: Map<String, CachedTranslation> by lazy {
            TravelPhrasebook.allPhrases.associate { phrase ->
                val key = keyOf(phrase.korean, TranslationDirection.KO_TO_VI)
                key to CachedTranslation(key, phrase.korean, phrase.vietnamese, TranslationEngine.PHRASEBOOK)
            }
        }

        private val viIndex: Map<String, CachedTranslation> by lazy {
            TravelPhrasebook.allPhrases.associate { phrase ->
                val key = keyOf(phrase.vietnamese, TranslationDirection.VI_TO_KO)
                key to CachedTranslation(key, phrase.vietnamese, phrase.korean, TranslationEngine.PHRASEBOOK)
            }
        }
    }
}
