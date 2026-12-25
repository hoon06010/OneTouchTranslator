package com.onetouch.translator.data

import com.onetouch.translator.BuildConfig
import com.onetouch.translator.model.GeminiModel
import com.onetouch.translator.model.HybridModeRouter
import com.onetouch.translator.model.OcrPostProcessor
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.model.TtsSpeechRate
import com.onetouch.translator.model.VisionPipeline
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val customApiKey: String = "",
    val geminiApiKey: String = "",
    val krwPer1000Vnd: Double = SettingsRepository.DEFAULT_KRW_PER_1000_VND,
    val solarModel: SolarModel = SolarModel.SOLAR_MINI_4_5,
    val geminiModel: GeminiModel = GeminiModel.FLASH_2_5,
    val visionPipeline: VisionPipeline = VisionPipeline.FAST_OCR,
    val ocrPostProcessor: OcrPostProcessor = OcrPostProcessor.AUTO,
    val preloadGemmaOnLaunch: Boolean = true,
    val translationMode: TranslationMode = TranslationMode.AUTO,
    val direction: TranslationDirection = TranslationDirection.KO_TO_VI,
    val autoRecordOnLaunch: Boolean = true,
    val autoPlayTts: Boolean = false,
    val ttsSpeechRate: TtsSpeechRate = TtsSpeechRate.NORMAL
)

/**
 * Persists user settings (Upstage API key, Gemini API key, VND exchange rate, Solar model,
 * hybrid mode, direction, auto-record, auto-play TTS, TTS rate).
 */
class SettingsRepository(
    private val storage: KeyValueStorage
) {
    private val _settings = MutableStateFlow(loadInitial())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun loadInitial(): AppSettings {
        val customApiKey = storage.getString(KEY_CUSTOM_API_KEY, "").orEmpty().trim()
        val geminiApiKey = storage.getString(KEY_GEMINI_API_KEY, "").orEmpty().trim()
        val exchangeRateRaw = storage.getString(KEY_KRW_PER_1000_VND, DEFAULT_KRW_PER_1000_VND.toString())
        val exchangeRate = exchangeRateRaw?.toDoubleOrNull()
            ?.takeIf { it in MIN_EXCHANGE_RATE..MAX_EXCHANGE_RATE }
            ?: DEFAULT_KRW_PER_1000_VND
        val solarModelName = storage.getString(KEY_SOLAR_MODEL, SolarModel.SOLAR_MINI_4_5.name)
        val geminiModelName = storage.getString(KEY_GEMINI_MODEL, GeminiModel.FLASH_2_5.name)
        val visionPipelineName = storage.getString(KEY_VISION_PIPELINE, VisionPipeline.FAST_OCR.name)
        val ocrPostProcessorName = storage.getString(KEY_OCR_POST_PROCESSOR, OcrPostProcessor.AUTO.name)
        val preloadGemma = storage.getBoolean(KEY_PRELOAD_GEMMA_ON_LAUNCH, true)
        val modeName = storage.getString(KEY_TRANSLATION_MODE, TranslationMode.AUTO.name)
        val directionName = storage.getString(KEY_DIRECTION, TranslationDirection.KO_TO_VI.name)
        val autoRecord = storage.getBoolean(KEY_AUTO_RECORD_ON_LAUNCH, true)
        val autoPlayTts = storage.getBoolean(KEY_AUTO_PLAY_TTS, false)
        val rateName = storage.getString(KEY_TTS_SPEECH_RATE, TtsSpeechRate.NORMAL.name)

        return AppSettings(
            customApiKey = customApiKey,
            geminiApiKey = geminiApiKey,
            krwPer1000Vnd = exchangeRate,
            solarModel = SolarModel.fromNameOrDefault(solarModelName),
            geminiModel = GeminiModel.fromNameOrDefault(geminiModelName),
            visionPipeline = VisionPipeline.fromNameOrDefault(visionPipelineName),
            ocrPostProcessor = OcrPostProcessor.fromNameOrDefault(ocrPostProcessorName),
            preloadGemmaOnLaunch = preloadGemma,
            translationMode = TranslationMode.entries.firstOrNull { it.name == modeName }
                ?: TranslationMode.AUTO,
            direction = TranslationDirection.entries.firstOrNull { it.name == directionName }
                ?: TranslationDirection.KO_TO_VI,
            autoRecordOnLaunch = autoRecord,
            autoPlayTts = autoPlayTts,
            ttsSpeechRate = TtsSpeechRate.fromNameOrDefault(rateName)
        )
    }

    fun setCustomApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        if (cleaned.isEmpty()) {
            clearCustomApiKey()
            return
        }
        storage.putString(KEY_CUSTOM_API_KEY, cleaned)
        _settings.value = _settings.value.copy(customApiKey = cleaned)
    }

    fun clearCustomApiKey() {
        storage.remove(KEY_CUSTOM_API_KEY)
        _settings.value = _settings.value.copy(customApiKey = "")
    }

    fun setGeminiApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        if (cleaned.isEmpty()) {
            clearGeminiApiKey()
            return
        }
        storage.putString(KEY_GEMINI_API_KEY, cleaned)
        _settings.value = _settings.value.copy(geminiApiKey = cleaned)
    }

    fun clearGeminiApiKey() {
        storage.remove(KEY_GEMINI_API_KEY)
        _settings.value = _settings.value.copy(geminiApiKey = "")
    }

    fun setKrwPer1000Vnd(rate: Double) {
        val clamped = rate.coerceIn(MIN_EXCHANGE_RATE, MAX_EXCHANGE_RATE)
        storage.putString(KEY_KRW_PER_1000_VND, clamped.toString())
        _settings.value = _settings.value.copy(krwPer1000Vnd = clamped)
    }

    fun setSolarModel(model: SolarModel) {
        storage.putString(KEY_SOLAR_MODEL, model.name)
        _settings.value = _settings.value.copy(solarModel = model)
    }

    fun setGeminiModel(model: GeminiModel) {
        storage.putString(KEY_GEMINI_MODEL, model.name)
        _settings.value = _settings.value.copy(geminiModel = model)
    }

    fun setVisionPipeline(pipeline: VisionPipeline) {
        storage.putString(KEY_VISION_PIPELINE, pipeline.name)
        _settings.value = _settings.value.copy(visionPipeline = pipeline)
    }

    fun setOcrPostProcessor(processor: OcrPostProcessor) {
        storage.putString(KEY_OCR_POST_PROCESSOR, processor.name)
        _settings.value = _settings.value.copy(ocrPostProcessor = processor)
    }

    fun setPreloadGemmaOnLaunch(enabled: Boolean) {
        storage.putBoolean(KEY_PRELOAD_GEMMA_ON_LAUNCH, enabled)
        _settings.value = _settings.value.copy(preloadGemmaOnLaunch = enabled)
    }

    fun setTranslationMode(mode: TranslationMode) {
        storage.putString(KEY_TRANSLATION_MODE, mode.name)
        _settings.value = _settings.value.copy(translationMode = mode)
    }

    fun setDirection(direction: TranslationDirection) {
        storage.putString(KEY_DIRECTION, direction.name)
        _settings.value = _settings.value.copy(direction = direction)
    }

    fun toggleDirection(): TranslationDirection {
        val next = _settings.value.direction.flip()
        setDirection(next)
        return next
    }

    fun setAutoRecordOnLaunch(enabled: Boolean) {
        storage.putBoolean(KEY_AUTO_RECORD_ON_LAUNCH, enabled)
        _settings.value = _settings.value.copy(autoRecordOnLaunch = enabled)
    }

    fun setAutoPlayTts(enabled: Boolean) {
        storage.putBoolean(KEY_AUTO_PLAY_TTS, enabled)
        _settings.value = _settings.value.copy(autoPlayTts = enabled)
    }

    fun setTtsSpeechRate(rate: TtsSpeechRate) {
        storage.putString(KEY_TTS_SPEECH_RATE, rate.name)
        _settings.value = _settings.value.copy(ttsSpeechRate = rate)
    }

    fun resolveEffectiveApiKey(buildConfigApiKey: String = BuildConfig.UPSTAGE_API_KEY): String {
        return HybridModeRouter.resolveEffectiveApiKey(_settings.value.customApiKey, buildConfigApiKey)
    }

    fun resolveEffectiveGeminiApiKey(buildConfigKey: String = BuildConfig.GEMINI_API_KEY): String {
        return HybridModeRouter.resolveEffectiveApiKey(_settings.value.geminiApiKey, buildConfigKey)
    }

    companion object {
        const val PREFS_NAME = "translator_settings"
        const val DEFAULT_KRW_PER_1000_VND = 55.0
        const val MIN_EXCHANGE_RATE = 10.0
        const val MAX_EXCHANGE_RATE = 200.0
        private const val KEY_CUSTOM_API_KEY = "upstage_api_key"
        private const val KEY_GEMINI_API_KEY = "gemini_api_key"
        private const val KEY_KRW_PER_1000_VND = "krw_per_1000_vnd"
        private const val KEY_SOLAR_MODEL = "solar_model"
        private const val KEY_GEMINI_MODEL = "gemini_model"
        private const val KEY_VISION_PIPELINE = "vision_pipeline"
        private const val KEY_OCR_POST_PROCESSOR = "ocr_post_processor"
        private const val KEY_PRELOAD_GEMMA_ON_LAUNCH = "preload_gemma_on_launch"
        private const val KEY_TRANSLATION_MODE = "translation_mode"
        private const val KEY_DIRECTION = "translation_direction"
        private const val KEY_AUTO_RECORD_ON_LAUNCH = "auto_record_on_launch"
        private const val KEY_AUTO_PLAY_TTS = "auto_play_tts"
        private const val KEY_TTS_SPEECH_RATE = "tts_speech_rate"
    }
}
