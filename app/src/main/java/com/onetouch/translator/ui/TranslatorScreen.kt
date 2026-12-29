package com.onetouch.translator.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onetouch.translator.R
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.VoicePipeline
import com.onetouch.translator.ui.theme.TdsAssetIcon
import com.onetouch.translator.ui.theme.TdsAssetSize
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeColor
import com.onetouch.translator.ui.theme.TdsBadgeSize
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsBadgeVariant
import com.onetouch.translator.ui.theme.TdsBorder
import com.onetouch.translator.ui.theme.TdsBorderVariant
import com.onetouch.translator.ui.theme.TdsBottomCTADouble
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonColor
import com.onetouch.translator.ui.theme.TdsButtonDisplay
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonStyle
import com.onetouch.translator.ui.theme.TdsCard
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsFloatingTabBar
import com.onetouch.translator.ui.theme.TdsFloatingTabItem
import com.onetouch.translator.ui.theme.TdsNavigation
import com.onetouch.translator.ui.theme.TdsNavigationIconButton
import com.onetouch.translator.ui.theme.TdsParagraph
import com.onetouch.translator.ui.theme.TdsRadius
import com.onetouch.translator.ui.theme.TdsTop
import com.onetouch.translator.ui.theme.TdsTypographyToken
import com.onetouch.translator.vision.MainHomeTab
import com.onetouch.translator.vision.NormalizedRect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.sin

private enum class ActiveSheet {
    NONE,
    TEXT_INPUT,
    PHRASEBOOK,
    HISTORY,
    SETTINGS
}

enum class CameraCaptureRequest {
    PRODUCT_SINGLE,
    MENU_HYBRID,
    MENU_OFFLINE_CROP
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OneTouchTranslatorScreen(
    viewModel: TranslatorViewModel,
    visionViewModel: VisionViewModel,
    isCameraOverlayOpen: Boolean = false,
    onRequestPermission: () -> Unit,
    onRequestCameraCapture: (CameraCaptureRequest) -> Unit,
    onPickProductGallery: () -> Unit,
    onPickMenuGallery: () -> Unit,
    onImportGemmaModelFile: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isWifi by viewModel.isWifi.collectAsStateWithLifecycle()
    val ttsReadiness by viewModel.ttsReadiness.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()

    val activeTab by visionViewModel.activeTab.collectAsStateWithLifecycle()
    val gemmaState by visionViewModel.gemmaState.collectAsStateWithLifecycle()
    val partialGemmaBytes by visionViewModel.partialDownloadBytes.collectAsStateWithLifecycle()
    val recoverableGemmaModel by visionViewModel.recoverableDownloadModel.collectAsStateWithLifecycle()
    val productState by visionViewModel.productState.collectAsStateWithLifecycle()
    val menuState by visionViewModel.menuState.collectAsStateWithLifecycle()
    val changeState by visionViewModel.changeState.collectAsStateWithLifecycle()

    val hapticFeedback = LocalHapticFeedback.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var textInputSeed by remember { mutableStateOf("") }

    val hasApiKey = remember(settings.customApiKey) { viewModel.hasEffectiveApiKey() }
    val effectiveGeminiKey = remember(settings.geminiApiKey) { viewModel.effectiveGeminiApiKey() }
    val hasGeminiApiKey = effectiveGeminiKey.isNotBlank()

    val tabs = MainHomeTab.entries
    val pagerState = rememberPagerState(initialPage = activeTab.ordinal) { tabs.size }
    var programmaticTargetTab by remember { mutableStateOf<MainHomeTab?>(null) }

    val menuBadge = remember(menuState.items.size, menuState.billSummary.totalQuantity) {
        resolveMenuTabBadge(
            recognizedCount = menuState.items.size,
            selectedOrderQuantity = menuState.billSummary.totalQuantity
        )
    }

    val topEngineBadge = remember(
        activeTab,
        isOnline,
        gemmaState,
        hasGeminiApiKey,
        settings.translationMode,
        settings.solarModel,
        hasApiKey
    ) {
        resolveTopEngineBadge(
            activeTab = activeTab,
            isOnline = isOnline,
            gemmaState = gemmaState,
            hasGeminiApiKey = hasGeminiApiKey,
            mode = settings.translationMode,
            solarModel = settings.solarModel,
            hasUpstageApiKey = hasApiKey
        )
    }

    val swipeEnabled = shouldEnablePagerSwipe(
        isProductCropping = productState is ProductUiState.Cropping,
        hasPendingMenuCrop = menuState.pendingCropBitmap != null,
        isCameraOverlayOpen = isCameraOverlayOpen,
        isVoiceListening = uiState is TranslatorUiState.Listening
    )

    LaunchedEffect(
        effectiveGeminiKey,
        settings.krwPer1000Vnd,
        settings.customApiKey,
        settings.solarModel,
        settings.geminiModel,
        settings.visionPipeline,
        settings.ocrPostProcessor,
        isOnline
    ) {
        visionViewModel.syncSettings(
            effectiveGeminiApiKey = effectiveGeminiKey,
            krwPer1000Vnd = settings.krwPer1000Vnd,
            effectiveUpstageApiKey = viewModel.effectiveApiKey(),
            solarModel = settings.solarModel,
            geminiModel = settings.geminiModel,
            visionPipeline = settings.visionPipeline,
            ocrPostProcessor = settings.ocrPostProcessor,
            isOnline = isOnline
        )
    }

    LaunchedEffect(viewModel) {
        viewModel.hapticEvents.collect {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    fun openSheet(sheet: ActiveSheet, seedText: String = "") {
        viewModel.cancelListeningToIdle()
        textInputSeed = if (sheet == ActiveSheet.TEXT_INPUT) seedText else ""
        activeSheet = sheet
    }

    fun switchTab(tab: MainHomeTab) {
        if (tab != MainHomeTab.VOICE_TRANSLATOR) {
            viewModel.cancelListeningToIdle()
        }
        if (tab != activeTab) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        programmaticTargetTab = tab
        visionViewModel.selectTab(tab)
        coroutineScope.launch {
            try {
                if (pagerState.currentPage != tab.ordinal) {
                    pagerState.animateScrollToPage(tab.ordinal)
                }
            } finally {
                if (programmaticTargetTab == tab) {
                    programmaticTargetTab = null
                }
            }
        }
    }

    fun sendDraftToTranslator(draft: CrossTabTranslationDraft) {
        switchTab(MainHomeTab.VOICE_TRANSLATOR)
        viewModel.translateTextWithDirection(draft.text, draft.direction)
    }

    LaunchedEffect(activeTab) {
        if (programmaticTargetTab == null && pagerState.currentPage != activeTab.ordinal) {
            if (activeTab != MainHomeTab.VOICE_TRANSLATOR) {
                viewModel.cancelListeningToIdle()
            }
            programmaticTargetTab = activeTab
            try {
                pagerState.animateScrollToPage(activeTab.ordinal)
            } finally {
                if (programmaticTargetTab == activeTab) {
                    programmaticTargetTab = null
                }
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settledPage ->
                if (programmaticTargetTab != null) return@collect
                val settledTab = tabs.getOrNull(settledPage) ?: return@collect
                if (settledTab != visionViewModel.activeTab.value) {
                    if (settledTab != MainHomeTab.VOICE_TRANSLATOR) {
                        viewModel.cancelListeningToIdle()
                    }
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    visionViewModel.selectTab(settledTab)
                }
            }
    }

    val floatingTabs = remember(menuBadge) {
        tabs.map { tab ->
            val icon = when (tab) {
                MainHomeTab.PRODUCT_TRANSLATE -> ProductBoxVector
                MainHomeTab.MENU_CALCULATOR -> ReceiptVector
                MainHomeTab.VOICE_TRANSLATOR -> MicVector
                MainHomeTab.CHANGE_CALCULATOR -> WalletVector
            }
            val badge = if (tab == MainHomeTab.MENU_CALCULATOR) menuBadge else null
            TdsFloatingTabItem(
                icon = icon,
                label = tab.title,
                badgeCount = badge?.count,
                badgeIsPrimaryOrder = badge?.isOrderSelection == true,
                badgeAccessibilityLabel = badge?.accessibilityLabel
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = TdsColors.canvasWhite
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Core TDS #8: Top fixed Navigation Bar (Korean service title + single accessory button)
                TdsNavigation(
                    title = stringResource(id = R.string.app_name),
                    showBrandLogo = true,
                    subtitleBadge = {
                        TdsBadge(
                            text = if (isOnline) "온라인" else "오프라인",
                            color = if (isOnline) TdsBadgeColor.GREEN else TdsBadgeColor.YELLOW,
                            variant = TdsBadgeVariant.WEAK,
                            size = TdsBadgeSize.XSMALL,
                            showDot = true,
                            contentDescription = if (isOnline) "네트워크 온라인 상태" else "네트워크 오프라인 상태"
                        )
                    },
                    rightAccessory = {
                        TdsNavigationIconButton(
                            icon = SettingsVector,
                            contentDescription = "통역 및 AI 모델 설정",
                            onClick = { openSheet(ActiveSheet.SETTINGS) }
                        )
                    }
                )

                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = 2,
                    userScrollEnabled = swipeEnabled,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) { pageIndex ->
                    when (tabs[pageIndex]) {
                        MainHomeTab.PRODUCT_TRANSLATE -> {
                            ProductTranslatorContent(
                                state = productState,
                                gemmaState = gemmaState,
                                isOnline = isOnline,
                                hasGeminiApiKey = hasGeminiApiKey,
                                onCaptureCamera = { onRequestCameraCapture(CameraCaptureRequest.PRODUCT_SINGLE) },
                                onPickGallery = onPickProductGallery,
                                onRecrop = visionViewModel::recropLastProduct,
                                onResetIdle = visionViewModel::resetProductToIdle,
                                onCloudFallback = {
                                    visionViewModel.retryProductWithCloudFallback(effectiveGeminiKey)
                                },
                                onSendToTranslator = ::sendDraftToTranslator,
                                onOpenModelSettings = { openSheet(ActiveSheet.SETTINGS) }
                            )
                        }

                        MainHomeTab.MENU_CALCULATOR -> {
                            MenuCalculatorContent(
                                state = menuState,
                                isOnline = isOnline,
                                hasGeminiApiKey = hasGeminiApiKey,
                                onAddMenuCamera = { onRequestCameraCapture(CameraCaptureRequest.MENU_HYBRID) },
                                onAddMenuGallery = onPickMenuGallery,
                                onForceOfflineCropCamera = {
                                    onRequestCameraCapture(CameraCaptureRequest.MENU_OFFLINE_CROP)
                                },
                                onSelectCategory = visionViewModel::selectCategory,
                                onToggleSelectedOnly = visionViewModel::toggleShowSelectedOnly,
                                onIncrement = visionViewModel::incrementItemQuantity,
                                onDecrement = visionViewModel::decrementItemQuantity,
                                onEditItem = visionViewModel::updateMenuItem,
                                onDeleteItem = visionViewModel::deleteMenuItem,
                                onSpeakOriginal = viewModel::speakVietnameseText,
                                onSendToTranslator = ::sendDraftToTranslator,
                                onResetQuantities = visionViewModel::resetQuantities,
                                onClearAll = visionViewModel::clearAllMenuItems,
                                onSetSplitCount = visionViewModel::setSplitCount,
                                onDismissError = visionViewModel::dismissMenuError,
                                onOpenSettings = { openSheet(ActiveSheet.SETTINGS) },
                                onOpenChangeCalculator = { amountVnd ->
                                    viewModel.cancelListeningToIdle()
                                    visionViewModel.openChangeCalculatorWithAmount(amountVnd)
                                }
                            )
                        }

                        MainHomeTab.CHANGE_CALCULATOR -> {
                            ChangeCalculatorContent(
                                state = changeState,
                                onSelectSubTab = visionViewModel::selectChangeSubTab,
                                onCalculatorDigit = visionViewModel::onCalculatorDigit,
                                onCalculatorTripleZero = visionViewModel::onCalculatorTripleZero,
                                onCalculatorDecimal = visionViewModel::onCalculatorDecimal,
                                onCalculatorOperator = visionViewModel::onCalculatorOperator,
                                onCalculatorParenthesis = visionViewModel::onCalculatorParenthesis,
                                onCalculatorBackspace = visionViewModel::onCalculatorBackspace,
                                onCalculatorClear = visionViewModel::onCalculatorClear,
                                onCalculatorEquals = visionViewModel::onCalculatorEquals,
                                onTransferCalculatorToPayment = visionViewModel::transferCalculatorToPayment,
                                onApplyCalculatorPayment = visionViewModel::applyCalculatorPaymentDirectly,
                                onAmountInputChange = visionViewModel::setPaymentAmountInput,
                                onAppendZeros = visionViewModel::appendPaymentZeros,
                                onAddQuickAmount = visionViewModel::addQuickPaymentAmount,
                                onClearAmount = visionViewModel::clearPaymentAmount,
                                onSelectGoal = visionViewModel::setPaymentGoal,
                                onApplyRecommendation = visionViewModel::applyRecommendedPayment,
                                onUndoWallet = visionViewModel::undoWalletChange,
                                onSetBillCount = visionViewModel::setWalletBillCount,
                                onAdjustBillCount = visionViewModel::adjustWalletBillCount,
                                onClearWallet = visionViewModel::clearWallet
                            )
                        }

                        MainHomeTab.VOICE_TRANSLATOR -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                VoiceTranslatorHeaderBar(
                                    direction = settings.direction,
                                    engineBadge = topEngineBadge,
                                    historyCount = historyEntries.size,
                                    onToggleDirection = viewModel::toggleDirection,
                                    onOpenTextInput = { openSheet(ActiveSheet.TEXT_INPUT) },
                                    onOpenPhrasebook = { openSheet(ActiveSheet.PHRASEBOOK) },
                                    onOpenHistory = { openSheet(ActiveSheet.HISTORY) }
                                )

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                ) {
                                    when (val state = uiState) {
                                        is TranslatorUiState.Idle -> {
                                            IdleContent(
                                                direction = settings.direction,
                                                engineBadge = topEngineBadge,
                                                onStartRecording = { viewModel.startNewRecording(forceRestart = true) }
                                            )
                                        }

                                        is TranslatorUiState.Listening -> {
                                            ListeningContent(
                                                state = state,
                                                direction = settings.direction,
                                                onStopRecording = viewModel::finishRecordingAndTranslate
                                            )
                                        }

                                        is TranslatorUiState.Translating -> {
                                            TranslatingContent(
                                                state = state,
                                                direction = settings.direction
                                            )
                                        }

                                        is TranslatorUiState.Result -> {
                                            ResultContent(
                                                state = state,
                                                isSpeaking = isSpeaking,
                                                onToggleTts = viewModel::toggleTtsPlayback,
                                                onEditSource = { sourceText ->
                                                    openSheet(ActiveSheet.TEXT_INPUT, seedText = sourceText)
                                                },
                                                onStartNewRecording = { viewModel.startNewRecording(forceRestart = true) }
                                            )
                                        }

                                        is TranslatorUiState.Error -> {
                                            ErrorContent(
                                                state = state,
                                                onRetry = viewModel::retryLastTranslation,
                                                onRecordAgain = { viewModel.startNewRecording(forceRestart = true) },
                                                onStartOnDeviceVoice = viewModel::startOnDeviceFallbackRecording,
                                                onOpenTextInput = {
                                                    openSheet(
                                                        ActiveSheet.TEXT_INPUT,
                                                        seedText = state.recognizedPreview.orEmpty()
                                                    )
                                                },
                                                onOpenPhrasebook = { openSheet(ActiveSheet.PHRASEBOOK) },
                                                onOpenSettings = { openSheet(ActiveSheet.SETTINGS) },
                                                onOpenOfflineSpeechSettings = {
                                                    SystemSettingsNavigator.openOfflineSpeechSettings(context)
                                                },
                                                onRequestPermission = onRequestPermission
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Mandatory Apps in Toss Floating Tabbar (`Mobile_Tabbar`)
                TdsFloatingTabBar(
                    items = floatingTabs,
                    selectedIndex = activeTab.ordinal,
                    onSelect = { index -> tabs.getOrNull(index)?.let(::switchTab) }
                )
            }
        }

        // Full-screen Compose Cropper for Mode 1 (Product Translation)
        val croppingProduct = productState as? ProductUiState.Cropping
        if (croppingProduct != null) {
            ImageCropperOverlay(
                bitmap = croppingProduct.bitmap,
                title = "상품 글자 영역 자르기",
                subtitle = "베트남어 성조가 잘 보이도록 필요한 글자 영역만 맞춰 주세요.",
                confirmLabel = "이 영역 번역하기",
                initialCrop = NormalizedRect.DEFAULT_PRODUCT,
                accentColor = TdsColors.blue500,
                onRotate90 = visionViewModel::rotateProductCropBitmap,
                onConfirmCrop = visionViewModel::confirmProductCrop,
                onCancel = visionViewModel::resetProductToIdle
            )
        }

        // Full-screen Compose Cropper for Mode 2 (Offline Menu Section 3~5 items)
        val pendingMenuCropBitmap = menuState.pendingCropBitmap
        if (pendingMenuCropBitmap != null) {
            ImageCropperOverlay(
                bitmap = pendingMenuCropBitmap,
                title = "메뉴 영역 자르기 (3~5개)",
                subtitle = "한 번에 3~5개 메뉴와 가격만 크게 맞추면 더 정확하게 읽어요.",
                confirmLabel = "이 영역 메뉴 추가하기",
                initialCrop = NormalizedRect.DEFAULT_MENU_SECTION,
                accentColor = TdsColors.blue500,
                onRotate90 = visionViewModel::rotateMenuCropBitmap,
                onConfirmCrop = visionViewModel::confirmMenuSectionCrop,
                onCancel = visionViewModel::cancelMenuCrop
            )
        }
    }

    when (activeSheet) {
        ActiveSheet.NONE -> Unit

        ActiveSheet.TEXT_INPUT -> {
            TextInputBottomSheet(
                direction = settings.direction,
                mode = settings.translationMode,
                solarModel = settings.solarModel,
                isOnline = isOnline,
                hasApiKey = hasApiKey,
                initialText = textInputSeed,
                onToggleDirection = viewModel::toggleDirection,
                onTranslate = viewModel::translateDirectText,
                onDismiss = {
                    textInputSeed = ""
                    activeSheet = ActiveSheet.NONE
                }
            )
        }

        ActiveSheet.PHRASEBOOK -> {
            PhrasebookBottomSheet(
                onSelectPhrase = viewModel::selectPhrase,
                onSpeakPhrase = viewModel::speakPhrase,
                onDismiss = { activeSheet = ActiveSheet.NONE }
            )
        }

        ActiveSheet.HISTORY -> {
            HistoryBottomSheet(
                entries = historyEntries,
                onShowEntry = viewModel::showHistoryEntry,
                onSpeakEntry = viewModel::speakHistoryEntry,
                onDeleteEntry = viewModel::deleteHistoryEntry,
                onClearAll = viewModel::clearHistory,
                onDismiss = { activeSheet = ActiveSheet.NONE }
            )
        }

        ActiveSheet.SETTINGS -> {
            SettingsBottomSheet(
                settings = settings,
                isOnline = isOnline,
                isWifi = isWifi,
                gemmaState = gemmaState,
                partialGemmaBytes = partialGemmaBytes,
                recoverableGemmaModel = recoverableGemmaModel,
                ttsReadiness = ttsReadiness,
                onSaveApiKey = viewModel::saveApiKey,
                onClearApiKey = viewModel::clearApiKey,
                onSaveGeminiApiKey = viewModel::saveGeminiApiKey,
                onClearGeminiApiKey = viewModel::clearGeminiApiKey,
                onSetExchangeRate = viewModel::setKrwPer1000Vnd,
                onDownloadGemmaModel = visionViewModel::startGemmaModelDownload,
                onCancelGemmaDownload = visionViewModel::cancelGemmaModelDownload,
                onImportGemmaModel = onImportGemmaModelFile,
                onRestoreRecoverableGemmaModel = visionViewModel::restoreRecoverableDownloadModel,
                onBackupGemmaModel = visionViewModel::backupGemmaModelToDownloads,
                onPreloadGemmaModel = visionViewModel::preloadGemmaModel,
                onUnloadGemmaModel = visionViewModel::unloadGemmaModel,
                onDeleteGemmaModel = visionViewModel::deleteGemmaModel,
                onSelectSolarModel = viewModel::setSolarModel,
                onSelectGeminiModel = viewModel::setGeminiModel,
                onSelectVisionPipeline = viewModel::setVisionPipeline,
                onSelectOcrPostProcessor = viewModel::setOcrPostProcessor,
                onTogglePreloadGemma = viewModel::setPreloadGemmaOnLaunch,
                onClearTranslationCache = viewModel::clearTranslationCache,
                onSelectMode = viewModel::setTranslationMode,
                onToggleAutoRecord = viewModel::setAutoRecordOnLaunch,
                onToggleAutoPlayTts = viewModel::setAutoPlayTts,
                onSelectTtsRate = viewModel::setTtsSpeechRate,
                onRefreshStatuses = {
                    viewModel.refreshExternalStatuses()
                    visionViewModel.refreshGemmaModelStatus()
                },
                onDismiss = { activeSheet = ActiveSheet.NONE }
            )
        }
    }
}

@Composable
private fun VoiceTranslatorHeaderBar(
    direction: TranslationDirection,
    engineBadge: EngineStatusBadge,
    historyCount: Int,
    onToggleDirection: () -> Unit,
    onOpenTextInput: () -> Unit,
    onOpenPhrasebook: () -> Unit,
    onOpenHistory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TdsColors.white)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Soft borderless grey100 language swap bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(TdsRadius.lg))
                    .background(TdsColors.grey100)
                    .semantics {
                        role = Role.Button
                        contentDescription = "번역 방향 바꾸기, 현재 ${direction.fullLabel}"
                    }
                    .clickable(onClick = onToggleDirection)
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${direction.sourceFlag} ${direction.sourceKoreanName}",
                    color = TdsColors.grey900,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(TdsColors.white),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = SwapHorizVector,
                        contentDescription = null,
                        tint = TdsColors.blue500,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "${direction.targetFlag} ${direction.targetKoreanName}",
                    color = TdsColors.grey900,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceQuickActionButton(
                    icon = KeyboardVector,
                    label = "직접 입력",
                    onClick = onOpenTextInput,
                    modifier = Modifier.weight(1f)
                )
                VoiceQuickActionButton(
                    icon = BookVector,
                    label = "회화집",
                    onClick = onOpenPhrasebook,
                    modifier = Modifier.weight(1f)
                )
                VoiceQuickActionButton(
                    icon = HistoryVector,
                    label = if (historyCount > 0) "기록 $historyCount" else "기록",
                    onClick = onOpenHistory,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        TdsBorder(variant = TdsBorderVariant.FULL)
    }
}

@Composable
private fun VoiceQuickActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    TdsButton(
        text = label,
        onClick = onClick,
        size = TdsButtonSize.MEDIUM,
        color = TdsButtonColor.DARK,
        style = TdsButtonStyle.WEAK,
        leadingIcon = icon,
        modifier = modifier
    )
}

@Composable
private fun IdleContent(
    direction: TranslationDirection,
    engineBadge: EngineStatusBadge,
    onStartRecording: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val micScale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = tween(durationMillis = 110),
        label = "idleMicScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onStartRecording
            )
    ) {
        TdsTop(
            title = "${direction.sourceKoreanName}로 말하면\n${direction.targetKoreanName}로 바로 번역해요",
            titleTypography = TdsTypographyToken.T3,
            upperGap = 20.dp,
            lowerGap = 8.dp,
            subtitleTopBadges = {
                TdsBadge(
                    text = engineBadge.label,
                    tone = engineBadge.tone,
                    variant = TdsBadgeVariant.WEAK,
                    size = TdsBadgeSize.SMALL
                )
            },
            subtitleBottom = "아래 마이크 버튼이나 빈 화면을 탭해 바로 말해보세요."
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = micScale
                            scaleY = micScale
                        }
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(TdsColors.blue50),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(TdsColors.blue500),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = MicVector,
                            contentDescription = "마이크 탭하여 통역 시작",
                            tint = TdsColors.white,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                TdsParagraph(
                    text = "탭해서 말하기",
                    typography = TdsTypographyToken.T5,
                    fontWeight = FontWeight.Bold,
                    color = TdsColors.blue600
                )
            }
        }
    }
}

@Composable
private fun ListeningContent(
    state: TranslatorUiState.Listening,
    direction: TranslationDirection,
    onStopRecording: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val infiniteTransition = rememberInfiniteTransition(label = "listeningPulse")

    val breathingScale by infiniteTransition.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathingScale"
    )

    val outerPulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "outerPulse"
    )

    val smoothedAmplitude by animateFloatAsState(
        targetValue = state.amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 110),
        label = "smoothedAmplitude"
    )

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )

    val accentColor = when {
        state.speechDetected -> TdsColors.blue500
        state.activePipeline == VoicePipeline.ON_DEVICE_STT_GEMMA -> TdsColors.teal500
        else -> TdsColors.blue500
    }
    val statusTone = when {
        state.speechDetected -> TdsBadgeTone.PRIMARY
        state.activePipeline == VoicePipeline.ON_DEVICE_STT_GEMMA -> TdsBadgeTone.WARNING
        else -> TdsBadgeTone.PRIMARY
    }

    val pipelineBadge = when (state.activePipeline) {
        VoicePipeline.SOLAR_CLOUD_STT -> "Upstage Solar 온라인 통역"
        VoicePipeline.ON_DEVICE_STT_GEMMA ->
            if (state.isAutoFallback) "Gemma 4 온디바이스 자동 폴백" else "Gemma 4 온디바이스 음성 통역"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onStopRecording
            )
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TdsBadge(
                text = if (state.speechDetected) "음성 듣고 있어요" else "${direction.sourceKoreanName} 듣는 중",
                tone = statusTone,
                showDot = true
            )
            TdsBadge(
                text = formatElapsedSeconds(state.elapsedSeconds),
                tone = TdsBadgeTone.NEUTRAL
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        TdsParagraph(
            text = pipelineBadge,
            typography = TdsTypographyToken.T7,
            fontWeight = FontWeight.Medium,
            color = TdsColors.grey600
        )

        Spacer(modifier = Modifier.height(22.dp))

        Box(
            modifier = Modifier.size(176.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .scale(0.75f + outerPulse * 0.42f)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = (1f - outerPulse) * 0.14f))
            )
            Box(
                modifier = Modifier
                    .size(126.dp)
                    .scale(breathingScale + smoothedAmplitude * 0.2f)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.12f))
            )
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MicVector,
                    contentDescription = "녹음 중, 탭하여 완료",
                    tint = TdsColors.white,
                    modifier = Modifier.size(38.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.height(42.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val weights = listOf(0.55f, 0.78f, 0.92f, 1.0f, 0.92f, 0.78f, 0.55f)
            weights.forEachIndexed { index, weight ->
                val motion = ((sin(wavePhase + index * 0.85f) + 1f) / 2f)
                val heightFraction = (0.18f + smoothedAmplitude * 0.82f * weight) *
                    (0.72f + motion * 0.28f)
                val barHeight = (8f + 32f * heightFraction.coerceIn(0f, 1f)).dp
                Box(
                    modifier = Modifier
                        .width(7.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentColor)
                )
            }
        }

        if (state.partialTranscript.isNotBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = TdsColors.grey50,
                cornerRadius = TdsRadius.lg,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                TdsParagraph(
                    text = state.partialTranscript,
                    typography = TdsTypographyToken.T6,
                    color = TdsColors.grey900,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        TdsParagraph(
            text = "편하게 말씀해 주세요",
            typography = TdsTypographyToken.T4,
            fontWeight = FontWeight.Bold,
            color = TdsColors.grey900,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(4.dp))

        TdsParagraph(
            text = "말을 멈추면 1.2초 뒤 자동으로 번역해요 · 탭하면 바로 끝나요",
            typography = TdsTypographyToken.T7,
            color = TdsColors.grey600,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun TranslatingContent(
    state: TranslatorUiState.Translating,
    direction: TranslationDirection
) {
    val engineTone = engineBadgeTone(state.engine)
    val badgeText = if (state.engine == TranslationEngine.SOLAR) {
        "Upstage Solar · ${state.solarModel.shortBadge}"
    } else {
        "Gemma 4 E4B · 온디바이스 번역 중"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(44.dp),
            color = TdsColors.blue500,
            trackColor = TdsColors.grey100,
            strokeWidth = 4.dp
        )
        Spacer(modifier = Modifier.height(16.dp))
        TdsBadge(text = badgeText, tone = engineTone)
        Spacer(modifier = Modifier.height(10.dp))
        TdsParagraph(
            text = "${direction.targetKoreanName}로 번역하고 있어요",
            typography = TdsTypographyToken.T3,
            fontWeight = FontWeight.Bold,
            color = TdsColors.grey900,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        TdsParagraph(
            text = if (state.previewText.isNotBlank()) "\"${state.previewText}\"" else "잠시만 기다려 주세요",
            typography = TdsTypographyToken.T6,
            color = TdsColors.grey600,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ResultContent(
    state: TranslatorUiState.Result,
    isSpeaking: Boolean,
    onToggleTts: () -> Unit,
    onEditSource: (String) -> Unit,
    onStartNewRecording: () -> Unit
) {
    val backgroundInteraction = remember { MutableInteractionSource() }
    val scrollState = rememberScrollState()
    val clipboard = LocalClipboardManager.current
    var isFlipped by remember(state) { mutableStateOf(false) }
    var showCopied by remember(state) { mutableStateOf(false) }

    LaunchedEffect(showCopied) {
        if (showCopied) {
            delay(1_800L)
            showCopied = false
        }
    }

    val engineTone = engineBadgeTone(state.engine)
    val rotationAngle by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "cardFlip"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
            .clickable(
                interactionSource = backgroundInteraction,
                indication = null,
                onClick = onStartNewRecording
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val engineBadgeText = when {
                state.engine == TranslationEngine.SOLAR && !state.solarModelLabel.isNullOrBlank() ->
                    "Upstage Solar · ${state.solarModelLabel}"
                state.engine == TranslationEngine.ON_DEVICE && !state.solarModelLabel.isNullOrBlank() ->
                    if (state.isAutoFallback) "Gemma 4 · ${state.solarModelLabel} (자동 폴백)"
                    else "Gemma 4 · ${state.solarModelLabel}"
                state.isAutoFallback -> "${state.engine.badgeLabel} (자동 폴백)"
                else -> state.engine.badgeLabel
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TdsBadge(text = engineBadgeText, tone = engineTone, size = TdsBadgeSize.XSMALL)
                TdsBadge(
                    text = "${state.direction.targetFlag} ${state.direction.targetKoreanName}",
                    color = TdsBadgeColor.ELEPHANT,
                    size = TdsBadgeSize.XSMALL
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TdsButton(
                    text = if (showCopied) "복사했어요" else "복사",
                    onClick = {
                        clipboard.setText(AnnotatedString(state.targetText))
                        showCopied = true
                    },
                    size = TdsButtonSize.SMALL,
                    color = if (showCopied) TdsButtonColor.PRIMARY else TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    leadingIcon = if (showCopied) CheckVector else CopyVector
                )
                TdsButton(
                    text = if (isFlipped) "원래대로" else "180°",
                    onClick = { isFlipped = !isFlipped },
                    size = TdsButtonSize.SMALL,
                    color = if (isFlipped) TdsButtonColor.PRIMARY else TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    leadingIcon = FlipVector
                )
            }
        }

        // Only the target translation card flips 180 degrees so user controls stay upright.
        TdsCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp)
                .graphicsLayer { rotationZ = rotationAngle },
            containerColor = TdsColors.grey50,
            cornerRadius = TdsRadius.xl,
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = state.targetText,
                    color = TdsColors.grey900,
                    fontSize = 31.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 42.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        TdsBottomCTADouble(
            topAccessory = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (state.sourceText.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TdsRadius.md))
                                .background(TdsColors.grey100)
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            TdsParagraph(
                                text = state.sourceText,
                                typography = TdsTypographyToken.T7,
                                color = TdsColors.grey700,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    TdsParagraph(
                        text = "빈 화면을 탭하면 새로 말할 수 있어요",
                        typography = TdsTypographyToken.T7,
                        color = TdsColors.grey500,
                        textAlign = TextAlign.Center
                    )
                }
            },
            leftButton = { mod ->
                TdsButton(
                    text = "문장 수정",
                    onClick = { onEditSource(state.sourceText) },
                    size = TdsButtonSize.LARGE,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    leadingIcon = EditVector,
                    modifier = mod
                )
            },
            rightButton = { mod ->
                TdsButton(
                    text = if (isSpeaking) "음성 멈추기" else "음성 듣기",
                    onClick = onToggleTts,
                    size = TdsButtonSize.LARGE,
                    color = if (isSpeaking) TdsButtonColor.DARK else TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.FILL,
                    leadingIcon = VolumeUpVector,
                    modifier = mod
                )
            }
        )
    }
}

@Composable
private fun ErrorContent(
    state: TranslatorUiState.Error,
    onRetry: () -> Unit,
    onRecordAgain: () -> Unit,
    onStartOnDeviceVoice: () -> Unit,
    onOpenTextInput: () -> Unit,
    onOpenPhrasebook: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOfflineSpeechSettings: () -> Unit,
    onRequestPermission: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
            .verticalScroll(rememberScrollState())
    ) {
        TdsTop(
            title = state.message,
            titleTypography = TdsTypographyToken.T3,
            upperGap = 20.dp,
            lowerGap = 12.dp,
            upper = {
                TdsAssetIcon(
                    icon = WarningVector,
                    tint = if (state.needsPermission) TdsColors.orange600 else TdsColors.red600,
                    backgroundColor = if (state.needsPermission) TdsColors.yellow50 else TdsColors.red50,
                    size = TdsAssetSize.LARGE
                )
            },
            subtitleTopBadges = {
                TdsBadge(
                    text = if (state.needsPermission) "권한 확인" else "통역 안내",
                    tone = if (state.needsPermission) TdsBadgeTone.WARNING else TdsBadgeTone.DANGER
                )
            },
            subtitleBottom = state.fallbackHint
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!state.recognizedPreview.isNullOrBlank()) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = TdsColors.blue50,
                    cornerRadius = TdsRadius.md,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    TdsParagraph(
                        text = "인식한 문장",
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.SemiBold,
                        color = TdsColors.blue700
                    )
                    TdsParagraph(
                        text = state.recognizedPreview,
                        typography = TdsTypographyToken.T6,
                        fontWeight = FontWeight.SemiBold,
                        color = TdsColors.grey900
                    )
                }
            }

            if (state.needsPermission) {
                TdsButton(
                    text = "마이크 권한 허용하기",
                    onClick = onRequestPermission,
                    size = TdsButtonSize.XLARGE,
                    color = TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.FILL,
                    display = TdsButtonDisplay.FULL,
                    leadingIcon = MicVector
                )
            }

            if (state.canRetry) {
                TdsButton(
                    text = "인식한 문장 다시 번역하기",
                    onClick = onRetry,
                    size = TdsButtonSize.XLARGE,
                    color = TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.FILL,
                    display = TdsButtonDisplay.FULL,
                    leadingIcon = RefreshVector
                )
            }

            if (state.offerOnDeviceVoiceRetry && !state.needsPermission) {
                TdsButton(
                    text = "Gemma 4 온디바이스 음성으로 다시 말하기",
                    onClick = onStartOnDeviceVoice,
                    size = TdsButtonSize.LARGE,
                    color = TdsButtonColor.PRIMARY,
                    style = if (state.canRetry) TdsButtonStyle.WEAK else TdsButtonStyle.FILL,
                    display = TdsButtonDisplay.FULL,
                    leadingIcon = MicVector
                )
            }

            if (state.offerDirectTextInput) {
                TdsButton(
                    text = "텍스트로 직접 입력하기",
                    onClick = onOpenTextInput,
                    size = TdsButtonSize.LARGE,
                    color = TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.WEAK,
                    display = TdsButtonDisplay.FULL,
                    leadingIcon = KeyboardVector
                )
            }

            if (state.offerVoicePackSettings) {
                TdsButton(
                    text = "기기 오프라인 음성팩 설정 열기",
                    onClick = onOpenOfflineSpeechSettings,
                    size = TdsButtonSize.LARGE,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    display = TdsButtonDisplay.FULL
                )
            }

            if (state.offerModelDownloadSettings || state.offerApiKeySettings) {
                TdsButton(
                    text = if (state.offerModelDownloadSettings) "설정에서 Gemma 4 모델 준비하기" else "설정에서 API 키 확인하기",
                    onClick = onOpenSettings,
                    size = TdsButtonSize.LARGE,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    display = TdsButtonDisplay.FULL,
                    leadingIcon = SettingsVector
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!state.needsPermission) {
                    TdsButton(
                        text = "다시 말하기",
                        onClick = onRecordAgain,
                        size = TdsButtonSize.MEDIUM,
                        color = TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK,
                        modifier = Modifier.weight(1f)
                    )
                }
                TdsButton(
                    text = "오프라인 회화집 보기",
                    onClick = onOpenPhrasebook,
                    size = TdsButtonSize.MEDIUM,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun formatElapsedSeconds(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
