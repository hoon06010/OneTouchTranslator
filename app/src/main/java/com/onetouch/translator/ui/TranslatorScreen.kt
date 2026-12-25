package com.onetouch.translator.ui

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.VoicePipeline
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonVariant
import com.onetouch.translator.ui.theme.TdsCard
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsRadius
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

    LaunchedEffect(effectiveGeminiKey, settings.krwPer1000Vnd) {
        visionViewModel.syncSettings(
            effectiveGeminiApiKey = effectiveGeminiKey,
            krwPer1000Vnd = settings.krwPer1000Vnd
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

    // Sync external activeTab changes (e.g., gallery picker callbacks in MainActivity) into HorizontalPager.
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

    // Sync user swipe settlements back to ViewModel while keeping mic safely released on tab exit.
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

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = TdsColors.canvasLayered
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                TdsTopStatusBar(
                    isOnline = isOnline,
                    engineBadge = topEngineBadge,
                    onOpenSettings = { openSheet(ActiveSheet.SETTINGS) }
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
                                onOpenSettings = { openSheet(ActiveSheet.SETTINGS) }
                            )
                        }

                        MainHomeTab.VOICE_TRANSLATOR -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                VoiceTranslatorHeaderBar(
                                    direction = settings.direction,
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

                TdsBottomNavigationBar(
                    activeTab = activeTab,
                    menuBadge = menuBadge,
                    onSelectTab = ::switchTab
                )
            }
        }

        // Full-screen custom Compose Cropper for Mode 1 (Product Translation)
        val croppingProduct = productState as? ProductUiState.Cropping
        if (croppingProduct != null) {
            ImageCropperOverlay(
                bitmap = croppingProduct.bitmap,
                title = "번역할 상품 영역 크롭",
                subtitle = "베트남어 성조가 잘 보이도록 글자 영역만 드래그해 주세요.",
                confirmLabel = "이 영역 상품 번역하기",
                initialCrop = NormalizedRect.DEFAULT_PRODUCT,
                accentColor = TdsColors.blue500,
                onRotate90 = visionViewModel::rotateProductCropBitmap,
                onConfirmCrop = visionViewModel::confirmProductCrop,
                onCancel = visionViewModel::resetProductToIdle
            )
        }

        // Full-screen custom Compose Cropper for Mode 2 (Offline Menu Section 3~5 items)
        val pendingMenuCropBitmap = menuState.pendingCropBitmap
        if (pendingMenuCropBitmap != null) {
            ImageCropperOverlay(
                bitmap = pendingMenuCropBitmap,
                title = "오프라인 메뉴 영역 크롭 (3~5개)",
                subtitle = "한 번에 3~5개 메뉴와 가격만 크게 잘라내면 더 정확해요.",
                confirmLabel = "이 영역 메뉴 추출하고 추가하기",
                initialCrop = NormalizedRect.DEFAULT_MENU_SECTION,
                accentColor = TdsColors.orange600,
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
private fun TdsTopStatusBar(
    isOnline: Boolean,
    engineBadge: EngineStatusBadge,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(TdsColors.canvasLayered)
            .statusBarsPadding()
            .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TdsBadge(
                text = if (isOnline) "온라인" else "오프라인",
                tone = if (isOnline) TdsBadgeTone.SUCCESS else TdsBadgeTone.WARNING,
                showDot = true,
                contentDescription = if (isOnline) "네트워크 온라인 상태" else "네트워크 오프라인 상태"
            )

            TdsBadge(
                text = engineBadge.label,
                tone = engineBadge.tone,
                onClick = onOpenSettings,
                contentDescription = "${engineBadge.label}, 탭하여 설정 열기"
            )
        }

        Spacer(modifier = Modifier.width(6.dp))

        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(40.dp)
                .clip(CircleShape)
                .background(TdsColors.white)
                .border(1.dp, TdsColors.grey200, CircleShape)
                .semantics {
                    role = Role.Button
                    contentDescription = "통역 및 AI 모델 설정"
                }
                .clickable(onClick = onOpenSettings),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = SettingsVector,
                contentDescription = null,
                tint = TdsColors.grey700,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun VoiceTranslatorHeaderBar(
    direction: TranslationDirection,
    historyCount: Int,
    onToggleDirection: () -> Unit,
    onOpenTextInput: () -> Unit,
    onOpenPhrasebook: () -> Unit,
    onOpenHistory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TdsCard(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .semantics {
                    role = Role.Button
                    contentDescription = "번역 방향 전환, 현재 ${direction.fullLabel}"
                },
            cornerRadius = TdsRadius.lg,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.Center,
            onClick = onToggleDirection
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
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
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(TdsColors.blue50),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = SwapHorizVector,
                        contentDescription = null,
                        tint = TdsColors.blue500,
                        modifier = Modifier.size(17.dp)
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
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            VoiceToolButton(
                icon = KeyboardVector,
                label = "직접 입력",
                tint = TdsColors.blue500,
                onClick = onOpenTextInput,
                modifier = Modifier.weight(1f)
            )
            VoiceToolButton(
                icon = BookVector,
                label = "회화집",
                tint = TdsColors.green500,
                onClick = onOpenPhrasebook,
                modifier = Modifier.weight(1f)
            )
            VoiceToolButton(
                icon = HistoryVector,
                label = if (historyCount > 0) "기록 $historyCount" else "기록",
                tint = TdsColors.grey700,
                onClick = onOpenHistory,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun VoiceToolButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "voiceToolScale"
    )
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(40.dp)
            .clip(RoundedCornerShape(TdsRadius.md))
            .background(TdsColors.white)
            .border(1.dp, TdsColors.grey200, RoundedCornerShape(TdsRadius.md))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = TdsColors.grey800,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TdsBottomNavigationBar(
    activeTab: MainHomeTab,
    menuBadge: MenuTabBadge?,
    onSelectTab: (MainHomeTab) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TdsColors.white)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 1.dp, color = TdsColors.grey200)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MainHomeTab.entries.forEach { tab ->
                val isSelected = tab == activeTab
                val icon = when (tab) {
                    MainHomeTab.PRODUCT_TRANSLATE -> ProductBoxVector
                    MainHomeTab.MENU_CALCULATOR -> ReceiptVector
                    MainHomeTab.VOICE_TRANSLATOR -> MicVector
                }
                val tabBadge = if (tab == MainHomeTab.MENU_CALCULATOR) menuBadge else null
                TdsBottomNavItem(
                    icon = icon,
                    label = tab.title,
                    selected = isSelected,
                    badge = tabBadge,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TdsBottomNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    badge: MenuTabBadge?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "bottomNavScale"
    )
    val pillColor by animateColorAsState(
        targetValue = if (selected) TdsColors.blue50 else Color.Transparent,
        animationSpec = tween(durationMillis = 160),
        label = "bottomNavPill"
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) TdsColors.blue500 else TdsColors.grey500,
        animationSpec = tween(durationMillis = 160),
        label = "bottomNavIcon"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) TdsColors.grey900 else TdsColors.grey500,
        animationSpec = tween(durationMillis = 160),
        label = "bottomNavLabel"
    )
    val a11yLabel = if (badge != null) "$label, ${badge.accessibilityLabel}" else label

    Column(
        modifier = modifier
            .heightIn(min = 60.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(TdsRadius.md))
            .semantics(mergeDescendants = true) {
                this.selected = selected
                this.role = Role.Tab
                this.contentDescription = a11yLabel
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(TdsRadius.pill))
                    .background(pillColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            if (badge != null) {
                val badgeBg = if (badge.isOrderSelection) TdsColors.green500 else TdsColors.blue500
                val displayText = if (badge.count > 99) "99+" else badge.count.toString()
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-3).dp)
                        .heightIn(min = 18.dp)
                        .clip(RoundedCornerShape(TdsRadius.pill))
                        .background(badgeBg)
                        .border(1.5.dp, TdsColors.white, RoundedCornerShape(TdsRadius.pill))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayText,
                        color = TdsColors.white,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = labelColor,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun IdleContent(
    direction: TranslationDirection,
    onStartRecording: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val micScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "idleMicScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onStartRecording
            )
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = micScale
                        scaleY = micScale
                    }
                    .size(112.dp)
                    .clip(CircleShape)
                    .background(TdsColors.blue50)
                    .border(2.dp, TdsColors.blue100, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .background(TdsColors.blue500),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MicVector,
                        contentDescription = "마이크 탭하여 통역 시작",
                        tint = TdsColors.white,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "화면을 탭해 통역을 시작해 보세요",
                color = TdsColors.grey900,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "${direction.sourceKoreanName}로 말씀하시면 ${direction.targetKoreanName}로 바로 번역해요",
                color = TdsColors.grey700,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )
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
        initialValue = 0.94f,
        targetValue = 1.08f,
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
        state.speechDetected -> TdsColors.green500
        state.activePipeline == VoicePipeline.ON_DEVICE_STT_GEMMA -> TdsColors.orange600
        else -> TdsColors.blue500
    }
    val statusTone = when {
        state.speechDetected -> TdsBadgeTone.SUCCESS
        state.activePipeline == VoicePipeline.ON_DEVICE_STT_GEMMA -> TdsBadgeTone.WARNING
        else -> TdsBadgeTone.PRIMARY
    }

    val pipelineBadge = when (state.activePipeline) {
        VoicePipeline.SOLAR_CLOUD_STT -> "음성인식 → Upstage Solar (온라인 번역)"
        VoicePipeline.ON_DEVICE_STT_GEMMA ->
            if (state.isAutoFallback) "온디바이스 자동 폴백 (Gemma 4)" else "온디바이스 음성인식 → Gemma 4 번역"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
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
                text = if (state.speechDetected) "음성 감지됨" else "${direction.sourceKoreanName} 듣는 중",
                tone = statusTone,
                showDot = true
            )
            TdsBadge(
                text = formatElapsedSeconds(state.elapsedSeconds),
                tone = TdsBadgeTone.NEUTRAL
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = pipelineBadge,
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(22.dp))

        Box(
            modifier = Modifier.size(188.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(176.dp)
                    .scale(0.75f + outerPulse * 0.45f)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = (1f - outerPulse) * 0.18f))
            )
            Box(
                modifier = Modifier
                    .size(134.dp)
                    .scale(breathingScale + smoothedAmplitude * 0.22f)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.12f))
                    .border(
                        width = 2.dp,
                        color = accentColor.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MicVector,
                    contentDescription = "녹음 중, 탭하여 종료",
                    tint = TdsColors.white,
                    modifier = Modifier.size(42.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val weights = listOf(0.55f, 0.78f, 0.92f, 1.0f, 0.92f, 0.78f, 0.55f)
            weights.forEachIndexed { index, weight ->
                val motion = ((sin(wavePhase + index * 0.85f) + 1f) / 2f)
                val heightFraction = (0.18f + smoothedAmplitude * 0.82f * weight) *
                    (0.72f + motion * 0.28f)
                val barHeight = (8f + 38f * heightFraction.coerceIn(0f, 1f)).dp
                Box(
                    modifier = Modifier
                        .width(8.dp)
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
                cornerRadius = TdsRadius.lg,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = state.partialTranscript,
                    color = TdsColors.grey900,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = "말씀하세요... 탭하면 끝나요",
            color = TdsColors.grey900,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        TdsBadge(
            text = "말씀이 끝나면 1.2초 뒤 자동으로 번역해요",
            tone = TdsBadgeTone.NEUTRAL
        )
    }
}

@Composable
private fun TranslatingContent(
    state: TranslatorUiState.Translating,
    direction: TranslationDirection
) {
    val engineTone = engineBadgeTone(state.engine)
    val progressColor = if (state.engine == TranslationEngine.SOLAR) {
        TdsColors.blue500
    } else {
        TdsColors.green500
    }
    val badgeText = if (state.engine == TranslationEngine.SOLAR) {
        "Upstage Solar · ${state.solarModel.shortBadge}"
    } else {
        "Gemma 4 E4B · 온디바이스 번역 중"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(56.dp),
                color = progressColor,
                trackColor = TdsColors.grey100,
                strokeWidth = 5.dp
            )
            TdsBadge(text = badgeText, tone = engineTone)
            Text(
                text = "${direction.targetKoreanName}로 번역하고 있어요",
                color = TdsColors.grey900,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (state.previewText.isNotBlank()) "\"${state.previewText}\"" else "잠시만 기다려 주세요",
                color = TdsColors.grey700,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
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
    val cardBorderColor = when (state.engine) {
        TranslationEngine.SOLAR -> TdsColors.blue100
        TranslationEngine.ON_DEVICE -> TdsColors.green500.copy(alpha = 0.45f)
        TranslationEngine.PHRASEBOOK -> TdsColors.green500.copy(alpha = 0.45f)
    }
    val rotationAngle by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "cardFlip"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = backgroundInteraction,
                indication = null,
                onClick = onStartNewRecording
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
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
            TdsBadge(text = engineBadgeText, tone = engineTone)
            TdsBadge(
                text = "${state.direction.targetFlag} ${state.direction.targetKoreanName} 보여주기",
                tone = TdsBadgeTone.SUCCESS
            )
        }

        // Only the target translation card flips 180 degrees so the user's controls stay upright.
        TdsCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .graphicsLayer { rotationZ = rotationAngle },
            borderColor = cardBorderColor,
            borderWidth = 1.5.dp,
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
                    fontSize = 33.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 44.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.sourceText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TdsRadius.md))
                        .background(TdsColors.white)
                        .border(1.dp, TdsColors.grey200, RoundedCornerShape(TdsRadius.md))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = state.sourceText,
                        color = TdsColors.grey700,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TdsButton(
                    text = if (isSpeaking) "음성 중지" else "음성 듣기",
                    onClick = onToggleTts,
                    size = TdsButtonSize.LARGE,
                    variant = if (isSpeaking) TdsButtonVariant.FILL_SUCCESS else TdsButtonVariant.FILL_PRIMARY,
                    leadingIcon = VolumeUpVector,
                    modifier = Modifier.weight(1.2f)
                )
                TdsButton(
                    text = "문장 수정",
                    onClick = { onEditSource(state.sourceText) },
                    size = TdsButtonSize.LARGE,
                    variant = TdsButtonVariant.WEAK_PRIMARY,
                    leadingIcon = EditVector,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TdsButton(
                    text = if (showCopied) "복사했어요" else "복사",
                    onClick = {
                        clipboard.setText(AnnotatedString(state.targetText))
                        showCopied = true
                    },
                    size = TdsButtonSize.MEDIUM,
                    variant = if (showCopied) TdsButtonVariant.WEAK_SUCCESS else TdsButtonVariant.OUTLINE_NEUTRAL,
                    leadingIcon = if (showCopied) CheckVector else CopyVector,
                    modifier = Modifier.weight(1f)
                )
                TdsButton(
                    text = if (isFlipped) "원래대로" else "180° 뒤집기",
                    onClick = { isFlipped = !isFlipped },
                    size = TdsButtonSize.MEDIUM,
                    variant = if (isFlipped) TdsButtonVariant.WEAK_WARNING else TdsButtonVariant.OUTLINE_NEUTRAL,
                    leadingIcon = FlipVector,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "화면 빈 곳을 탭하면 새로 녹음을 시작해요",
                color = TdsColors.grey500,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(TdsColors.red50),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = WarningVector,
                    contentDescription = "안내",
                    tint = TdsColors.red600,
                    modifier = Modifier.size(28.dp)
                )
            }

            TdsBadge(
                text = if (state.needsPermission) "권한 확인 필요" else "통역 안내",
                tone = if (state.needsPermission) TdsBadgeTone.WARNING else TdsBadgeTone.DANGER
            )

            Text(
                text = state.message,
                color = TdsColors.grey900,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 24.sp,
                textAlign = TextAlign.Center
            )

            if (!state.recognizedPreview.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TdsRadius.md))
                        .background(TdsColors.blue50)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "인식된 문장: \"${state.recognizedPreview}\"",
                        color = TdsColors.blue700,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (!state.fallbackHint.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(TdsRadius.md))
                        .background(TdsColors.yellow50)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = state.fallbackHint,
                        color = TdsColors.grey800,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (state.canRetry) {
                TdsButton(
                    text = "인식된 문장 다시 번역하기",
                    onClick = onRetry,
                    size = TdsButtonSize.LARGE,
                    variant = TdsButtonVariant.FILL_PRIMARY,
                    leadingIcon = RefreshVector,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.needsPermission) {
                TdsButton(
                    text = "마이크 권한 허용하기",
                    onClick = onRequestPermission,
                    size = TdsButtonSize.LARGE,
                    variant = TdsButtonVariant.FILL_PRIMARY,
                    leadingIcon = MicVector,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.offerOnDeviceVoiceRetry && !state.needsPermission) {
                TdsButton(
                    text = "Gemma 4 온디바이스 음성으로 다시 말하기",
                    onClick = onStartOnDeviceVoice,
                    size = TdsButtonSize.LARGE,
                    variant = if (state.canRetry) TdsButtonVariant.WEAK_WARNING else TdsButtonVariant.FILL_SUCCESS,
                    leadingIcon = MicVector,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.offerDirectTextInput) {
                TdsButton(
                    text = "텍스트 직접 입력하기",
                    onClick = onOpenTextInput,
                    size = TdsButtonSize.LARGE,
                    variant = TdsButtonVariant.WEAK_PRIMARY,
                    leadingIcon = KeyboardVector,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.offerVoicePackSettings) {
                TdsButton(
                    text = "기기 오프라인 음성팩 설정 열기",
                    onClick = onOpenOfflineSpeechSettings,
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.WEAK_WARNING,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.offerModelDownloadSettings || state.offerApiKeySettings) {
                TdsButton(
                    text = if (state.offerModelDownloadSettings) "설정에서 Gemma 4 온디바이스 모델 준비" else "설정에서 API 키 확인",
                    onClick = onOpenSettings,
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.WEAK_SUCCESS,
                    leadingIcon = SettingsVector,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!state.needsPermission) {
                    TdsButton(
                        text = "다시 녹음",
                        onClick = onRecordAgain,
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                        modifier = Modifier.weight(1f)
                    )
                }
                TdsButton(
                    text = "오프라인 회화집",
                    onClick = onOpenPhrasebook,
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.WEAK_NEUTRAL,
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
