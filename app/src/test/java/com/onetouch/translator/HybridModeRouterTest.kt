package com.onetouch.translator

import com.onetouch.translator.model.FallbackReason
import com.onetouch.translator.model.HybridModeRouter
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.TranslationErrorKind
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.model.VoicePipeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridModeRouterTest {

    @Test
    fun autoMode_onlineWithApiKey_usesGeminiWithoutFallback() {
        val decision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.AUTO,
            isOnline = true,
            hasApiKey = true
        )
        assertEquals(VoicePipeline.GEMINI_AUDIO_1HOP, decision.pipeline)
        assertFalse(decision.isAutoFallback)
        assertEquals(FallbackReason.NONE, decision.reason)
    }

    @Test
    fun autoMode_offline_fallsBackToOnDevice() {
        val decision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.AUTO,
            isOnline = false,
            hasApiKey = true
        )
        assertEquals(VoicePipeline.ON_DEVICE_STT_MLKIT, decision.pipeline)
        assertTrue(decision.isAutoFallback)
        assertEquals(FallbackReason.OFFLINE, decision.reason)
    }

    @Test
    fun autoMode_missingApiKeyWhileOnline_fallsBackToOnDevice() {
        val decision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.AUTO,
            isOnline = true,
            hasApiKey = false
        )
        assertEquals(VoicePipeline.ON_DEVICE_STT_MLKIT, decision.pipeline)
        assertTrue(decision.isAutoFallback)
        assertEquals(FallbackReason.MISSING_API_KEY, decision.reason)
    }

    @Test
    fun onlineOnlyMode_alwaysRoutesToGemini() {
        val offlineDecision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.ONLINE_GEMINI,
            isOnline = false,
            hasApiKey = false
        )
        assertEquals(VoicePipeline.GEMINI_AUDIO_1HOP, offlineDecision.pipeline)
        assertFalse(offlineDecision.isAutoFallback)
        assertEquals(FallbackReason.NONE, offlineDecision.reason)

        val textDecision = HybridModeRouter.decideTextPipeline(
            mode = TranslationMode.ONLINE_GEMINI,
            isOnline = false,
            hasApiKey = false
        )
        assertEquals(TranslationEngine.GEMINI, textDecision.primaryEngine)
        assertFalse(textDecision.allowOnDeviceFallback)
    }

    @Test
    fun offlineOnlyMode_alwaysRoutesToOnDevice() {
        val onlineDecision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.OFFLINE_ON_DEVICE,
            isOnline = true,
            hasApiKey = true
        )
        assertEquals(VoicePipeline.ON_DEVICE_STT_MLKIT, onlineDecision.pipeline)
        assertFalse(onlineDecision.isAutoFallback)

        val textDecision = HybridModeRouter.decideTextPipeline(
            mode = TranslationMode.OFFLINE_ON_DEVICE,
            isOnline = true,
            hasApiKey = true
        )
        assertEquals(TranslationEngine.ON_DEVICE, textDecision.primaryEngine)
        assertFalse(textDecision.allowOnDeviceFallback)
    }

    @Test
    fun textRouting_autoMode_allowsOnDeviceFallbackOnlyWhenStartingWithGemini() {
        val onlineWithKey = HybridModeRouter.decideTextPipeline(
            mode = TranslationMode.AUTO,
            isOnline = true,
            hasApiKey = true
        )
        assertEquals(TranslationEngine.GEMINI, onlineWithKey.primaryEngine)
        assertTrue(onlineWithKey.allowOnDeviceFallback)

        val offline = HybridModeRouter.decideTextPipeline(
            mode = TranslationMode.AUTO,
            isOnline = false,
            hasApiKey = true
        )
        assertEquals(TranslationEngine.ON_DEVICE, offline.primaryEngine)
        assertFalse(offline.allowOnDeviceFallback)
        assertEquals(FallbackReason.OFFLINE, offline.fallbackReason)
    }

    @Test
    fun shouldFallbackTextToOnDevice_respectsModeAndErrorKind() {
        assertTrue(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.AUTO, TranslationErrorKind.TIMEOUT))
        assertTrue(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.AUTO, TranslationErrorKind.OFFLINE))
        assertTrue(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.AUTO, TranslationErrorKind.AUTH_ERROR))
        assertTrue(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.AUTO, TranslationErrorKind.RATE_LIMITED))
        assertTrue(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.AUTO, TranslationErrorKind.MISSING_API_KEY))
        assertFalse(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.AUTO, TranslationErrorKind.EMPTY_TRANSCRIPTION))
        assertFalse(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.AUTO, TranslationErrorKind.MODEL_NOT_DOWNLOADED))
        assertFalse(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.ONLINE_GEMINI, TranslationErrorKind.TIMEOUT))
        assertFalse(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.OFFLINE_ON_DEVICE, TranslationErrorKind.OFFLINE))
    }

    @Test
    fun buildAudioFailureAdvice_preservesSavedAudioAndOffersAlternatives() {
        val timeoutAdvice = HybridModeRouter.buildAudioFailureAdvice(
            mode = TranslationMode.AUTO,
            errorKind = TranslationErrorKind.TIMEOUT,
            hasSavedAudioFile = true
        )
        assertTrue(timeoutAdvice.canRetrySavedAudio)
        assertTrue(timeoutAdvice.offerOnDeviceVoiceRetry)
        assertTrue(timeoutAdvice.offerDirectTextInput)
        assertFalse(timeoutAdvice.offerApiKeySettings)
        assertNotNull(timeoutAdvice.bannerHint)

        val authAdvice = HybridModeRouter.buildAudioFailureAdvice(
            mode = TranslationMode.AUTO,
            errorKind = TranslationErrorKind.AUTH_ERROR,
            hasSavedAudioFile = false
        )
        assertFalse(authAdvice.canRetrySavedAudio)
        assertTrue(authAdvice.offerApiKeySettings)
        assertTrue(authAdvice.offerOnDeviceVoiceRetry)
        assertTrue(authAdvice.offerDirectTextInput)
        assertNotNull(authAdvice.bannerHint)

        val noFileEmptyAdvice = HybridModeRouter.buildAudioFailureAdvice(
            mode = TranslationMode.ONLINE_GEMINI,
            errorKind = TranslationErrorKind.EMPTY_TRANSCRIPTION,
            hasSavedAudioFile = false
        )
        assertFalse(noFileEmptyAdvice.canRetrySavedAudio)
        assertNull(noFileEmptyAdvice.bannerHint)
    }

    @Test
    fun apiKeyResolutionAndMasking_prefersCustomAndMasksSafely() {
        assertEquals("custom-key-1234", HybridModeRouter.resolveEffectiveApiKey("  custom-key-1234  ", "build-key"))
        assertEquals("build-key", HybridModeRouter.resolveEffectiveApiKey("   ", "build-key"))
        assertEquals("", HybridModeRouter.resolveEffectiveApiKey("", "  "))

        assertEquals("미설정", HybridModeRouter.maskApiKey(""))
        assertEquals("••••••••", HybridModeRouter.maskApiKey("short"))
        assertEquals("AIza••••••••7890", HybridModeRouter.maskApiKey("AIzaSyABCDEF1234567890"))
    }
}
