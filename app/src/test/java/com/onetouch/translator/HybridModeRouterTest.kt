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
    fun autoMode_onlineWithApiKey_usesSolarCloudSttWithFallback() {
        val decision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.AUTO,
            isOnline = true,
            hasApiKey = true
        )
        assertEquals(VoicePipeline.SOLAR_CLOUD_STT, decision.pipeline)
        assertEquals(TranslationEngine.SOLAR, decision.primaryEngine)
        assertFalse(decision.preferOfflineStt)
        assertTrue(decision.allowOnDeviceFallback)
        assertFalse(decision.isAutoFallback)
        assertEquals(FallbackReason.NONE, decision.reason)
    }

    @Test
    fun autoMode_offline_fallsBackToOnDeviceWithOfflineStt() {
        val decision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.AUTO,
            isOnline = false,
            hasApiKey = true
        )
        assertEquals(VoicePipeline.ON_DEVICE_STT_GEMMA, decision.pipeline)
        assertEquals(TranslationEngine.ON_DEVICE, decision.primaryEngine)
        assertTrue(decision.preferOfflineStt)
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
        assertEquals(VoicePipeline.ON_DEVICE_STT_GEMMA, decision.pipeline)
        assertEquals(TranslationEngine.ON_DEVICE, decision.primaryEngine)
        assertFalse(decision.preferOfflineStt)
        assertTrue(decision.isAutoFallback)
        assertEquals(FallbackReason.MISSING_API_KEY, decision.reason)
    }

    @Test
    fun onlineOnlyMode_alwaysRoutesToSolarWithoutAutoFallback() {
        val offlineDecision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.ONLINE_SOLAR,
            isOnline = false,
            hasApiKey = false
        )
        assertEquals(VoicePipeline.SOLAR_CLOUD_STT, offlineDecision.pipeline)
        assertTrue(offlineDecision.preferOfflineStt)
        assertFalse(offlineDecision.allowOnDeviceFallback)
        assertFalse(offlineDecision.isAutoFallback)
        assertEquals(FallbackReason.NONE, offlineDecision.reason)

        val textDecision = HybridModeRouter.decideTextPipeline(
            mode = TranslationMode.ONLINE_SOLAR,
            isOnline = false,
            hasApiKey = false
        )
        assertEquals(TranslationEngine.SOLAR, textDecision.primaryEngine)
        assertFalse(textDecision.allowOnDeviceFallback)
    }

    @Test
    fun offlineOnlyMode_alwaysRoutesToOnDeviceWithOfflineStt() {
        val onlineDecision = HybridModeRouter.decideVoicePipeline(
            mode = TranslationMode.OFFLINE_ON_DEVICE,
            isOnline = true,
            hasApiKey = true
        )
        assertEquals(VoicePipeline.ON_DEVICE_STT_GEMMA, onlineDecision.pipeline)
        assertTrue(onlineDecision.preferOfflineStt)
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
    fun textRouting_autoMode_allowsOnDeviceFallbackOnlyWhenStartingWithSolar() {
        val onlineWithKey = HybridModeRouter.decideTextPipeline(
            mode = TranslationMode.AUTO,
            isOnline = true,
            hasApiKey = true
        )
        assertEquals(TranslationEngine.SOLAR, onlineWithKey.primaryEngine)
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
        assertFalse(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.ONLINE_SOLAR, TranslationErrorKind.TIMEOUT))
        assertFalse(HybridModeRouter.shouldFallbackTextToOnDevice(TranslationMode.OFFLINE_ON_DEVICE, TranslationErrorKind.OFFLINE))
    }

    @Test
    fun buildCloudFailureAdvice_preservesRecognizedTextAndFlagsMissingModel() {
        val timeoutAdvice = HybridModeRouter.buildCloudFailureAdvice(
            mode = TranslationMode.AUTO,
            errorKind = TranslationErrorKind.TIMEOUT,
            hasRecognizedText = true,
            fallbackModelMissing = true
        )
        assertTrue(timeoutAdvice.canRetryRecognizedText)
        assertTrue(timeoutAdvice.offerOnDeviceVoiceRetry)
        assertTrue(timeoutAdvice.offerDirectTextInput)
        assertTrue(timeoutAdvice.offerModelDownloadSettings)
        assertFalse(timeoutAdvice.offerApiKeySettings)
        assertNotNull(timeoutAdvice.bannerHint)

        val authAdvice = HybridModeRouter.buildCloudFailureAdvice(
            mode = TranslationMode.AUTO,
            errorKind = TranslationErrorKind.AUTH_ERROR,
            hasRecognizedText = false
        )
        assertFalse(authAdvice.canRetryRecognizedText)
        assertTrue(authAdvice.offerApiKeySettings)
        assertTrue(authAdvice.offerOnDeviceVoiceRetry)
        assertTrue(authAdvice.offerDirectTextInput)
        assertNotNull(authAdvice.bannerHint)

        val noTextAdvice = HybridModeRouter.buildCloudFailureAdvice(
            mode = TranslationMode.ONLINE_SOLAR,
            errorKind = TranslationErrorKind.EMPTY_TRANSCRIPTION,
            hasRecognizedText = false
        )
        assertFalse(noTextAdvice.canRetryRecognizedText)
        assertNull(noTextAdvice.bannerHint)
    }

    @Test
    fun apiKeyResolutionAndMasking_prefersCustomAndMasksUpstageKeys() {
        assertEquals("up_custom_1234", HybridModeRouter.resolveEffectiveApiKey("  up_custom_1234  ", "up_build"))
        assertEquals("up_build", HybridModeRouter.resolveEffectiveApiKey("   ", "up_build"))
        assertEquals("", HybridModeRouter.resolveEffectiveApiKey("", "  "))

        assertEquals("미설정", HybridModeRouter.maskApiKey(""))
        assertEquals("••••••••", HybridModeRouter.maskApiKey("short"))
        assertEquals("up_A••••••••7890", HybridModeRouter.maskApiKey("up_ABCDEF1234567890"))
    }
}
