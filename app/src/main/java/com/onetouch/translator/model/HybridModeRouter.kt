package com.onetouch.translator.model

/**
 * Voice capture/translation pipeline selected before listening begins.
 */
enum class VoicePipeline {
    GEMINI_AUDIO_1HOP,
    ON_DEVICE_STT_MLKIT
}

/**
 * Reason why an automatic fallback was chosen instead of Gemini.
 */
enum class FallbackReason {
    NONE,
    OFFLINE,
    MISSING_API_KEY,
    GEMINI_RUNTIME_FAILURE
}

data class VoiceRouteDecision(
    val pipeline: VoicePipeline,
    val isAutoFallback: Boolean,
    val reason: FallbackReason
)

data class TextRouteDecision(
    val primaryEngine: TranslationEngine,
    val allowOnDeviceFallback: Boolean,
    val fallbackReason: FallbackReason
)

data class AudioFailureAdvice(
    val canRetrySavedAudio: Boolean,
    val offerOnDeviceVoiceRetry: Boolean,
    val offerDirectTextInput: Boolean,
    val offerApiKeySettings: Boolean,
    val bannerHint: String?
)

/**
 * Pure routing and fallback policy shared by ViewModel and JVM unit tests.
 */
object HybridModeRouter {
    fun decideVoicePipeline(
        mode: TranslationMode,
        isOnline: Boolean,
        hasApiKey: Boolean
    ): VoiceRouteDecision {
        return when (mode) {
            TranslationMode.ONLINE_GEMINI -> VoiceRouteDecision(
                pipeline = VoicePipeline.GEMINI_AUDIO_1HOP,
                isAutoFallback = false,
                reason = FallbackReason.NONE
            )

            TranslationMode.OFFLINE_ON_DEVICE -> VoiceRouteDecision(
                pipeline = VoicePipeline.ON_DEVICE_STT_MLKIT,
                isAutoFallback = false,
                reason = FallbackReason.NONE
            )

            TranslationMode.AUTO -> when {
                isOnline && hasApiKey -> VoiceRouteDecision(
                    pipeline = VoicePipeline.GEMINI_AUDIO_1HOP,
                    isAutoFallback = false,
                    reason = FallbackReason.NONE
                )

                !isOnline -> VoiceRouteDecision(
                    pipeline = VoicePipeline.ON_DEVICE_STT_MLKIT,
                    isAutoFallback = true,
                    reason = FallbackReason.OFFLINE
                )

                else -> VoiceRouteDecision(
                    pipeline = VoicePipeline.ON_DEVICE_STT_MLKIT,
                    isAutoFallback = true,
                    reason = FallbackReason.MISSING_API_KEY
                )
            }
        }
    }

    fun decideTextPipeline(
        mode: TranslationMode,
        isOnline: Boolean,
        hasApiKey: Boolean
    ): TextRouteDecision {
        return when (mode) {
            TranslationMode.ONLINE_GEMINI -> TextRouteDecision(
                primaryEngine = TranslationEngine.GEMINI,
                allowOnDeviceFallback = false,
                fallbackReason = FallbackReason.NONE
            )

            TranslationMode.OFFLINE_ON_DEVICE -> TextRouteDecision(
                primaryEngine = TranslationEngine.ON_DEVICE,
                allowOnDeviceFallback = false,
                fallbackReason = FallbackReason.NONE
            )

            TranslationMode.AUTO -> when {
                isOnline && hasApiKey -> TextRouteDecision(
                    primaryEngine = TranslationEngine.GEMINI,
                    allowOnDeviceFallback = true,
                    fallbackReason = FallbackReason.NONE
                )

                !isOnline -> TextRouteDecision(
                    primaryEngine = TranslationEngine.ON_DEVICE,
                    allowOnDeviceFallback = false,
                    fallbackReason = FallbackReason.OFFLINE
                )

                else -> TextRouteDecision(
                    primaryEngine = TranslationEngine.ON_DEVICE,
                    allowOnDeviceFallback = false,
                    fallbackReason = FallbackReason.MISSING_API_KEY
                )
            }
        }
    }

    fun shouldFallbackTextToOnDevice(
        mode: TranslationMode,
        errorKind: TranslationErrorKind
    ): Boolean {
        if (mode != TranslationMode.AUTO) {
            return false
        }
        return when (errorKind) {
            TranslationErrorKind.MISSING_API_KEY,
            TranslationErrorKind.AUTH_ERROR,
            TranslationErrorKind.RATE_LIMITED,
            TranslationErrorKind.TIMEOUT,
            TranslationErrorKind.OFFLINE,
            TranslationErrorKind.SERVER_ERROR,
            TranslationErrorKind.NETWORK_IO,
            TranslationErrorKind.BAD_REQUEST,
            TranslationErrorKind.PARSE_ERROR -> true

            TranslationErrorKind.EMPTY_TRANSCRIPTION,
            TranslationErrorKind.MODEL_NOT_DOWNLOADED,
            TranslationErrorKind.STT_VOICE_PACK_MISSING,
            TranslationErrorKind.STT_NO_SPEECH,
            TranslationErrorKind.MIC_ERROR,
            TranslationErrorKind.PERMISSION_DENIED -> false
        }
    }

    fun buildAudioFailureAdvice(
        mode: TranslationMode,
        errorKind: TranslationErrorKind,
        hasSavedAudioFile: Boolean
    ): AudioFailureAdvice {
        val offerApiKeySettings = errorKind == TranslationErrorKind.MISSING_API_KEY ||
            errorKind == TranslationErrorKind.AUTH_ERROR

        val bannerHint = when {
            mode == TranslationMode.AUTO && hasSavedAudioFile && (
                errorKind == TranslationErrorKind.OFFLINE ||
                    errorKind == TranslationErrorKind.TIMEOUT ||
                    errorKind == TranslationErrorKind.NETWORK_IO ||
                    errorKind == TranslationErrorKind.RATE_LIMITED ||
                    errorKind == TranslationErrorKind.SERVER_ERROR
                ) -> "방금 녹음한 파일은 안전하게 보관되어 있습니다. 다시 말하지 않고 '재전송'하거나, 아래에서 온디바이스 음성·직접 입력으로 바로 번역할 수 있습니다."

            mode == TranslationMode.AUTO && offerApiKeySettings ->
                "API 키를 확인하기 전에도 온디바이스 음성 또는 텍스트 직접 입력으로 바로 통역할 수 있습니다."

            hasSavedAudioFile ->
                "녹음 파일이 보관 중입니다. 네트워크 복구 후 '재전송'을 누르면 다시 말할 필요가 없습니다."

            else -> null
        }

        return AudioFailureAdvice(
            canRetrySavedAudio = hasSavedAudioFile,
            offerOnDeviceVoiceRetry = true,
            offerDirectTextInput = true,
            offerApiKeySettings = offerApiKeySettings,
            bannerHint = bannerHint
        )
    }

    fun resolveEffectiveApiKey(customApiKey: String, buildConfigApiKey: String): String {
        val custom = customApiKey.trim()
        return if (custom.isNotEmpty()) custom else buildConfigApiKey.trim()
    }

    fun maskApiKey(apiKey: String): String {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) return "미설정"
        if (trimmed.length <= 8) return "••••••••"
        return "${trimmed.take(4)}••••••••${trimmed.takeLast(4)}"
    }
}
