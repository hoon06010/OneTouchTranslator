package com.onetouch.translator.ui

import com.onetouch.translator.model.HybridModeRouter
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.model.VoicePipeline
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.vision.GemmaModelLoadState
import com.onetouch.translator.vision.MainHomeTab
import com.onetouch.translator.vision.MenuBillItem
import com.onetouch.translator.vision.ProductTranslationSummary

/**
 * Badge shown on the `메뉴 계산서` bottom navigation tab.
 * Selected order quantities take precedence over total recognized item count.
 */
data class MenuTabBadge(
    val count: Int,
    val isOrderSelection: Boolean,
    val accessibilityLabel: String
)

internal fun resolveMenuTabBadge(
    recognizedCount: Int,
    selectedOrderQuantity: Int
): MenuTabBadge? = when {
    selectedOrderQuantity > 0 -> MenuTabBadge(
        count = selectedOrderQuantity,
        isOrderSelection = true,
        accessibilityLabel = "담은 메뉴 ${selectedOrderQuantity}개"
    )
    recognizedCount > 0 -> MenuTabBadge(
        count = recognizedCount,
        isOrderSelection = false,
        accessibilityLabel = "인식된 메뉴 ${recognizedCount}개"
    )
    else -> null
}

/**
 * Guards HorizontalPager horizontal swipe gestures so they never conflict with
 * cropper drag handles, camera framing, or active voice recording.
 */
internal fun shouldEnablePagerSwipe(
    isProductCropping: Boolean,
    hasPendingMenuCrop: Boolean,
    isCameraOverlayOpen: Boolean,
    isVoiceListening: Boolean
): Boolean = !isProductCropping && !hasPendingMenuCrop && !isCameraOverlayOpen && !isVoiceListening

/**
 * Status pill descriptor displayed in the top bar for each tab's active engine.
 */
data class EngineStatusBadge(
    val label: String,
    val tone: TdsBadgeTone
)

internal fun resolveTopEngineBadge(
    activeTab: MainHomeTab,
    isOnline: Boolean,
    gemmaState: GemmaModelLoadState,
    hasGeminiApiKey: Boolean,
    mode: TranslationMode,
    solarModel: SolarModel,
    hasUpstageApiKey: Boolean
): EngineStatusBadge = when (activeTab) {
    MainHomeTab.PRODUCT_TRANSLATE -> resolveGemmaStatusBadge(gemmaState)

    MainHomeTab.MENU_CALCULATOR -> {
        if (isOnline && hasGeminiApiKey) {
            EngineStatusBadge(
                label = "Gemini Vision · 온라인 메뉴 파싱",
                tone = TdsBadgeTone.PRIMARY
            )
        } else {
            val isGemmaReady = gemmaState is GemmaModelLoadState.InstalledIdle ||
                gemmaState is GemmaModelLoadState.Ready ||
                gemmaState is GemmaModelLoadState.Inferring
            EngineStatusBadge(
                label = "Gemma 4 (온디바이스 VLM) · 크롭 분석",
                tone = if (isGemmaReady) TdsBadgeTone.SUCCESS else TdsBadgeTone.WARNING
            )
        }
    }

    MainHomeTab.VOICE_TRANSLATOR -> {
        val decision = HybridModeRouter.decideVoicePipeline(mode, isOnline, hasUpstageApiKey)
        val isGemmaReady = gemmaState is GemmaModelLoadState.InstalledIdle ||
            gemmaState is GemmaModelLoadState.Ready ||
            gemmaState is GemmaModelLoadState.Inferring
        when {
            mode == TranslationMode.OFFLINE_ON_DEVICE -> EngineStatusBadge(
                label = "Gemma 4 · 온디바이스 번역",
                tone = if (isGemmaReady) TdsBadgeTone.SUCCESS else TdsBadgeTone.WARNING
            )
            decision.pipeline == VoicePipeline.SOLAR_CLOUD_STT -> EngineStatusBadge(
                label = "Upstage Solar · ${solarModel.shortBadge}",
                tone = TdsBadgeTone.PRIMARY
            )
            else -> EngineStatusBadge(
                label = "자동 폴백 · Gemma 4 번역",
                tone = if (isGemmaReady) TdsBadgeTone.WARNING else TdsBadgeTone.DANGER
            )
        }
    }

    MainHomeTab.CHANGE_CALCULATOR -> EngineStatusBadge(
        label = "VND 지갑 · 오프라인 잔돈 계산",
        tone = TdsBadgeTone.SUCCESS
    )
}

internal fun resolveGemmaStatusBadge(state: GemmaModelLoadState): EngineStatusBadge = when (state) {
    GemmaModelLoadState.NotInstalled -> EngineStatusBadge(
        label = "Gemma 4 (온디바이스 VLM) · 미설치",
        tone = TdsBadgeTone.WARNING
    )
    is GemmaModelLoadState.Downloading -> EngineStatusBadge(
        label = "Gemma 4 (온디바이스 VLM) · ${state.progressPercent}%",
        tone = TdsBadgeTone.PRIMARY
    )
    is GemmaModelLoadState.Importing -> EngineStatusBadge(
        label = if (state.isBackupExport) {
            "Gemma 4 (온디바이스 VLM) · 백업 ${state.progressPercent}%"
        } else if (state.totalBytes > 0L) {
            "Gemma 4 (온디바이스 VLM) · 불러오기 ${state.progressPercent}%"
        } else {
            "Gemma 4 (온디바이스 VLM) · 불러오는 중"
        },
        tone = TdsBadgeTone.PRIMARY
    )
    is GemmaModelLoadState.InstalledIdle -> EngineStatusBadge(
        label = "Gemma 4 (온디바이스 VLM) · 준비됨",
        tone = TdsBadgeTone.SUCCESS
    )
    is GemmaModelLoadState.Loading -> EngineStatusBadge(
        label = "Gemma 4 (온디바이스 VLM) · ${if (state.tryingGpu) "GPU" else "CPU"} 로딩",
        tone = TdsBadgeTone.PRIMARY
    )
    is GemmaModelLoadState.Ready -> EngineStatusBadge(
        label = "Gemma 4 (온디바이스 VLM) · ${state.backend.badgeLabel}",
        tone = TdsBadgeTone.SUCCESS
    )
    is GemmaModelLoadState.Inferring -> EngineStatusBadge(
        label = "Gemma 4 (온디바이스 VLM) · 분석 중",
        tone = TdsBadgeTone.PRIMARY
    )
    is GemmaModelLoadState.Error -> EngineStatusBadge(
        label = "Gemma 4 (온디바이스 VLM) · 확인 필요",
        tone = TdsBadgeTone.DANGER
    )
}

/**
 * Payload sent from `상품 번역` or `메뉴 계산서` into the `번역` tab so it routes
 * through Upstage Solar (when online with UPSTAGE_API_KEY) or ML Kit fallback.
 */
data class CrossTabTranslationDraft(
    val text: String,
    val direction: TranslationDirection
)

internal fun buildProductTranslationDraft(
    summary: ProductTranslationSummary
): CrossTabTranslationDraft? {
    val original = summary.originalText.trim()
    if (original.isNotEmpty()) {
        return CrossTabTranslationDraft(text = original, direction = TranslationDirection.VI_TO_KO)
    }
    val productName = summary.productNameAndType.trim()
    if (productName.isNotEmpty()) {
        return CrossTabTranslationDraft(text = productName, direction = TranslationDirection.KO_TO_VI)
    }
    return null
}

internal fun buildMenuItemTranslationDraft(
    item: MenuBillItem
): CrossTabTranslationDraft? {
    val original = item.originalName.trim()
    if (original.isNotEmpty()) {
        return CrossTabTranslationDraft(text = original, direction = TranslationDirection.VI_TO_KO)
    }
    val translated = item.translatedName.trim()
    if (translated.isNotEmpty()) {
        return CrossTabTranslationDraft(text = translated, direction = TranslationDirection.KO_TO_VI)
    }
    return null
}

internal fun buildMenuOrderTranslationDraft(
    selectedItems: List<MenuBillItem>
): CrossTabTranslationDraft? {
    val validItems = selectedItems.filter { it.quantity > 0 }
    if (validItems.isEmpty()) return null

    val joined = validItems.joinToString(", ") { item ->
        val namePart = when {
            item.translatedName.isNotBlank() && item.originalName.isNotBlank() ->
                "${item.translatedName}(${item.originalName})"
            item.translatedName.isNotBlank() -> item.translatedName
            else -> item.originalName
        }
        "$namePart ${item.quantity}개"
    }
    return CrossTabTranslationDraft(
        text = "다음 메뉴를 주문하고 싶어요: $joined.",
        direction = TranslationDirection.KO_TO_VI
    )
}
