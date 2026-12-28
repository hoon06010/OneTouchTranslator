package com.onetouch.translator

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.ui.buildMenuItemTranslationDraft
import com.onetouch.translator.ui.buildMenuOrderTranslationDraft
import com.onetouch.translator.ui.buildProductTranslationDraft
import com.onetouch.translator.ui.resolveMenuTabBadge
import com.onetouch.translator.ui.resolveTopEngineBadge
import com.onetouch.translator.ui.shouldEnablePagerSwipe
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.vision.GemmaActiveBackend
import com.onetouch.translator.vision.GemmaModelLoadState
import com.onetouch.translator.vision.MainHomeTab
import com.onetouch.translator.vision.MenuBillItem
import com.onetouch.translator.vision.ProductTranslationSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TdsAndNavigationUxTest {

    @Test
    fun tdsPaletteAndButtonSpecs_matchOfficialMobileTokens() {
        assertEquals(Color(0xFF3182F6), TdsColors.blue500)
        assertEquals(Color(0xFF2272EB), TdsColors.blue600)
        assertEquals(Color(0xFF1B64DA), TdsColors.blue700)
        assertEquals(Color(0xFFE8F3FF), TdsColors.blue50)

        assertEquals(Color(0xFF191F28), TdsColors.grey900)
        assertEquals(Color(0xFF4E5968), TdsColors.grey700)
        assertEquals(Color(0xFF8B95A1), TdsColors.grey500)
        assertEquals(Color(0xFFE5E8EB), TdsColors.grey200)
        assertEquals(Color(0xFFF2F4F6), TdsColors.grey100)
        assertEquals(Color(0xFFF9FAFB), TdsColors.grey50)
        assertEquals(Color(0xFFFFFFFF), TdsColors.white)

        assertEquals(Color(0xFF03B26C), TdsColors.green500)
        assertEquals(Color(0xFFE42939), TdsColors.red600)
        assertEquals(Color(0xFFFFC342), TdsColors.yellow500)

        assertEquals(56.dp, TdsButtonSize.XLARGE.height)
        assertEquals(16.dp, TdsButtonSize.XLARGE.cornerRadius)
        assertEquals(48.dp, TdsButtonSize.LARGE.height)
        assertEquals(14.dp, TdsButtonSize.LARGE.cornerRadius)
        assertEquals(38.dp, TdsButtonSize.MEDIUM.height)
        assertEquals(10.dp, TdsButtonSize.MEDIUM.cornerRadius)
        assertEquals(32.dp, TdsButtonSize.SMALL.height)
        assertEquals(8.dp, TdsButtonSize.SMALL.cornerRadius)
    }

    @Test
    fun tdsCore11ComponentTokens_matchAppsInTossDesignSystem() {
        // Foundation Typography t1 - t7
        assertEquals(30f, com.onetouch.translator.ui.theme.TdsTypographyToken.T1.fontSize.value, 0.01f)
        assertEquals(40f, com.onetouch.translator.ui.theme.TdsTypographyToken.T1.lineHeight.value, 0.01f)
        assertEquals(26f, com.onetouch.translator.ui.theme.TdsTypographyToken.T2.fontSize.value, 0.01f)
        assertEquals(22f, com.onetouch.translator.ui.theme.TdsTypographyToken.T3.fontSize.value, 0.01f)
        assertEquals(20f, com.onetouch.translator.ui.theme.TdsTypographyToken.T4.fontSize.value, 0.01f)
        assertEquals(17f, com.onetouch.translator.ui.theme.TdsTypographyToken.T5.fontSize.value, 0.01f)
        assertEquals(15f, com.onetouch.translator.ui.theme.TdsTypographyToken.T6.fontSize.value, 0.01f)
        assertEquals(13f, com.onetouch.translator.ui.theme.TdsTypographyToken.T7.fontSize.value, 0.01f)

        // ListRow official vertical (8/12/16/24) and horizontal (20/24) padding specs
        assertEquals(8.dp, com.onetouch.translator.ui.theme.TdsListRowVerticalPadding.SMALL.dp)
        assertEquals(12.dp, com.onetouch.translator.ui.theme.TdsListRowVerticalPadding.MEDIUM.dp)
        assertEquals(16.dp, com.onetouch.translator.ui.theme.TdsListRowVerticalPadding.LARGE.dp)
        assertEquals(24.dp, com.onetouch.translator.ui.theme.TdsListRowVerticalPadding.XLARGE.dp)
        assertEquals(20.dp, com.onetouch.translator.ui.theme.TdsListRowHorizontalPadding.SMALL.dp)
        assertEquals(24.dp, com.onetouch.translator.ui.theme.TdsListRowHorizontalPadding.MEDIUM.dp)

        // Badge fill vs weak color pairs across all 6 TDS colors
        val (blueFillBg, blueFillFg, _) = com.onetouch.translator.ui.theme.resolveBadgeColors(
            com.onetouch.translator.ui.theme.TdsBadgeColor.BLUE,
            com.onetouch.translator.ui.theme.TdsBadgeVariant.FILL
        )
        assertEquals(TdsColors.blue500, blueFillBg)
        assertEquals(TdsColors.white, blueFillFg)

        val (blueWeakBg, blueWeakFg, _) = com.onetouch.translator.ui.theme.resolveBadgeColors(
            com.onetouch.translator.ui.theme.TdsBadgeColor.BLUE,
            com.onetouch.translator.ui.theme.TdsBadgeVariant.WEAK
        )
        assertEquals(TdsColors.blue50, blueWeakBg)
        assertEquals(TdsColors.blue700, blueWeakFg)

        // Apps in Toss Consumer UX Guide §3: Floating Tabbar supports 2..5 tabs
        assertTrue(MainHomeTab.entries.size in 2..5)
        assertEquals(999.dp, com.onetouch.translator.ui.theme.TdsRadius.pill)
    }

    @Test
    fun mainHomeTabs_exposeShortKoreanLabelsInOrder() {
        assertEquals(
            listOf("상품 번역", "메뉴 계산서", "번역", "잔돈 계산"),
            MainHomeTab.entries.map { it.title }
        )
    }

    @Test
    fun resolveMenuTabBadge_prioritizesSelectedOrdersOverRecognizedCount() {
        assertNull(resolveMenuTabBadge(recognizedCount = 0, selectedOrderQuantity = 0))

        val recognizedBadge = resolveMenuTabBadge(recognizedCount = 8, selectedOrderQuantity = 0)
        assertNotNull(recognizedBadge)
        assertEquals(8, recognizedBadge!!.count)
        assertFalse(recognizedBadge.isOrderSelection)
        assertEquals("인식된 메뉴 8개", recognizedBadge.accessibilityLabel)

        val orderBadge = resolveMenuTabBadge(recognizedCount = 8, selectedOrderQuantity = 3)
        assertNotNull(orderBadge)
        assertEquals(3, orderBadge!!.count)
        assertTrue(orderBadge.isOrderSelection)
        assertEquals("담은 메뉴 3개", orderBadge.accessibilityLabel)
    }

    @Test
    fun shouldEnablePagerSwipe_blocksGesturesDuringCropCameraOrListening() {
        assertTrue(
            shouldEnablePagerSwipe(
                isProductCropping = false,
                hasPendingMenuCrop = false,
                isCameraOverlayOpen = false,
                isVoiceListening = false
            )
        )
        assertFalse(
            shouldEnablePagerSwipe(
                isProductCropping = true,
                hasPendingMenuCrop = false,
                isCameraOverlayOpen = false,
                isVoiceListening = false
            )
        )
        assertFalse(
            shouldEnablePagerSwipe(
                isProductCropping = false,
                hasPendingMenuCrop = true,
                isCameraOverlayOpen = false,
                isVoiceListening = false
            )
        )
        assertFalse(
            shouldEnablePagerSwipe(
                isProductCropping = false,
                hasPendingMenuCrop = false,
                isCameraOverlayOpen = true,
                isVoiceListening = false
            )
        )
        assertFalse(
            shouldEnablePagerSwipe(
                isProductCropping = false,
                hasPendingMenuCrop = false,
                isCameraOverlayOpen = false,
                isVoiceListening = true
            )
        )
    }

    @Test
    fun resolveTopEngineBadge_clearlySeparatesUpstageGemmaAndGemini() {
        val productBadge = resolveTopEngineBadge(
            activeTab = MainHomeTab.PRODUCT_TRANSLATE,
            isOnline = true,
            gemmaState = GemmaModelLoadState.Ready(GemmaActiveBackend.GPU, "/tmp/model.litertlm"),
            hasGeminiApiKey = true,
            mode = TranslationMode.AUTO,
            solarModel = SolarModel.SOLAR_PRO_4,
            hasUpstageApiKey = true
        )
        assertTrue(productBadge.label.contains("Gemma 4 (온디바이스 VLM)"))
        assertEquals(TdsBadgeTone.SUCCESS, productBadge.tone)

        val menuOnlineBadge = resolveTopEngineBadge(
            activeTab = MainHomeTab.MENU_CALCULATOR,
            isOnline = true,
            gemmaState = GemmaModelLoadState.NotInstalled,
            hasGeminiApiKey = true,
            mode = TranslationMode.AUTO,
            solarModel = SolarModel.SOLAR_PRO_4,
            hasUpstageApiKey = true
        )
        assertTrue(menuOnlineBadge.label.contains("Gemini Vision"))
        assertEquals(TdsBadgeTone.PRIMARY, menuOnlineBadge.tone)

        val menuOfflineBadge = resolveTopEngineBadge(
            activeTab = MainHomeTab.MENU_CALCULATOR,
            isOnline = false,
            gemmaState = GemmaModelLoadState.NotInstalled,
            hasGeminiApiKey = true,
            mode = TranslationMode.AUTO,
            solarModel = SolarModel.SOLAR_PRO_4,
            hasUpstageApiKey = true
        )
        assertTrue(menuOfflineBadge.label.contains("Gemma 4 (온디바이스 VLM)"))
        assertEquals(TdsBadgeTone.WARNING, menuOfflineBadge.tone)

        val voiceSolarBadge = resolveTopEngineBadge(
            activeTab = MainHomeTab.VOICE_TRANSLATOR,
            isOnline = true,
            gemmaState = GemmaModelLoadState.NotInstalled,
            hasGeminiApiKey = false,
            mode = TranslationMode.AUTO,
            solarModel = SolarModel.SOLAR_MINI_4_5,
            hasUpstageApiKey = true
        )
        assertTrue(voiceSolarBadge.label.contains("Upstage Solar"))
        assertTrue(voiceSolarBadge.label.contains("Solar Mini 4.5"))
        assertEquals(TdsBadgeTone.PRIMARY, voiceSolarBadge.tone)

        val voiceOfflineUninstalledBadge = resolveTopEngineBadge(
            activeTab = MainHomeTab.VOICE_TRANSLATOR,
            isOnline = true,
            gemmaState = GemmaModelLoadState.NotInstalled,
            hasGeminiApiKey = true,
            mode = TranslationMode.OFFLINE_ON_DEVICE,
            solarModel = SolarModel.SOLAR_PRO_4,
            hasUpstageApiKey = true
        )
        assertTrue(voiceOfflineUninstalledBadge.label.contains("Gemma 4"))
        assertEquals(TdsBadgeTone.WARNING, voiceOfflineUninstalledBadge.tone)

        val voiceOfflineReadyBadge = resolveTopEngineBadge(
            activeTab = MainHomeTab.VOICE_TRANSLATOR,
            isOnline = false,
            gemmaState = GemmaModelLoadState.Ready(GemmaActiveBackend.GPU, "/tmp/model.litertlm"),
            hasGeminiApiKey = false,
            mode = TranslationMode.OFFLINE_ON_DEVICE,
            solarModel = SolarModel.SOLAR_PRO_4,
            hasUpstageApiKey = false
        )
        assertTrue(voiceOfflineReadyBadge.label.contains("Gemma 4"))
        assertEquals(TdsBadgeTone.SUCCESS, voiceOfflineReadyBadge.tone)

        val changeCalculatorBadge = resolveTopEngineBadge(
            activeTab = MainHomeTab.CHANGE_CALCULATOR,
            isOnline = false,
            gemmaState = GemmaModelLoadState.NotInstalled,
            hasGeminiApiKey = false,
            mode = TranslationMode.OFFLINE_ON_DEVICE,
            solarModel = SolarModel.SOLAR_PRO_4,
            hasUpstageApiKey = false
        )
        assertTrue(changeCalculatorBadge.label.contains("VND 지갑"))
        assertEquals(TdsBadgeTone.SUCCESS, changeCalculatorBadge.tone)
    }

    @Test
    fun crossTabDraftBuilders_chooseNaturalDirectionAndSkipEmptyInputs() {
        val productWithOriginal = ProductTranslationSummary(
            productNameAndType = "코코넛 크래커",
            keyFeatures = "달콤함",
            precautions = "없음",
            originalText = "Bánh dừa nướng"
        )
        val productDraft = buildProductTranslationDraft(productWithOriginal)
        assertNotNull(productDraft)
        assertEquals("Bánh dừa nướng", productDraft!!.text)
        assertEquals(TranslationDirection.VI_TO_KO, productDraft.direction)

        val productKoreanOnly = productWithOriginal.copy(originalText = "")
        val productKoDraft = buildProductTranslationDraft(productKoreanOnly)
        assertEquals("코코넛 크래커", productKoDraft!!.text)
        assertEquals(TranslationDirection.KO_TO_VI, productKoDraft.direction)

        assertNull(buildProductTranslationDraft(ProductTranslationSummary()))

        val menuItem = MenuBillItem(
            id = "item_1",
            category = "음료",
            originalName = "Cà phê sữa đá",
            translatedName = "연유 아이스 커피",
            price = 35000L,
            needsReview = false,
            quantity = 2
        )
        val itemDraft = buildMenuItemTranslationDraft(menuItem)
        assertEquals("Cà phê sữa đá", itemDraft!!.text)
        assertEquals(TranslationDirection.VI_TO_KO, itemDraft.direction)

        assertNull(buildMenuOrderTranslationDraft(listOf(menuItem.copy(quantity = 0))))
        val orderDraft = buildMenuOrderTranslationDraft(listOf(menuItem))
        assertNotNull(orderDraft)
        assertEquals(TranslationDirection.KO_TO_VI, orderDraft!!.direction)
        assertTrue(orderDraft.text.contains("연유 아이스 커피(Cà phê sữa đá) 2개"))
    }
}
