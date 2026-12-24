package com.onetouch.translator.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onetouch.translator.model.HybridModeRouter
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.model.VoicePipeline
import com.onetouch.translator.vision.GemmaModelLoadState
import com.onetouch.translator.vision.MainHomeTab
import com.onetouch.translator.vision.NormalizedRect
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.sin

internal val BgDark = Color(0xFF0B0F17)
internal val SurfaceDark = Color(0xFF151C2C)
internal val SurfaceHighlight = Color(0xFF1E293B)
internal val AccentBlue = Color(0xFF38BDF8)
internal val AccentGreen = Color(0xFF22C55E)
internal val AccentAmber = Color(0xFFF59E0B)
internal val AccentRed = Color(0xFFEF4444)
internal val TextPrimary = Color(0xFFFFFFFF)
internal val TextSecondary = Color(0xFFCBD5E1)
internal val TextMuted = Color(0xFF94A3B8)

private val OneTouchDarkColorScheme = darkColorScheme(
    primary = AccentBlue,
    onPrimary = BgDark,
    secondary = AccentGreen,
    onSecondary = BgDark,
    error = AccentRed,
    onError = TextPrimary,
    background = BgDark,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHighlight,
    onSurfaceVariant = TextSecondary
)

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

@Composable
fun OneTouchTranslatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OneTouchDarkColorScheme,
        content = content
    )
}

@Composable
fun OneTouchTranslatorScreen(
    viewModel: TranslatorViewModel,
    visionViewModel: VisionViewModel,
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
    val modelState by viewModel.modelState.collectAsStateWithLifecycle()
    val ttsReadiness by viewModel.ttsReadiness.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()

    val activeTab by visionViewModel.activeTab.collectAsStateWithLifecycle()
    val gemmaState by visionViewModel.gemmaState.collectAsStateWithLifecycle()
    val productState by visionViewModel.productState.collectAsStateWithLifecycle()
    val menuState by visionViewModel.menuState.collectAsStateWithLifecycle()

    val hapticFeedback = LocalHapticFeedback.current
    val context = LocalContext.current
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }
    var textInputSeed by remember { mutableStateOf("") }

    val hasApiKey = remember(settings.customApiKey) { viewModel.hasEffectiveApiKey() }
    val effectiveGeminiKey = remember(settings.geminiApiKey) { viewModel.effectiveGeminiApiKey() }
    val hasGeminiApiKey = effectiveGeminiKey.isNotBlank()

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
        visionViewModel.selectTab(tab)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = BgDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
            ) {
                TopStatusAndDirectionBar(
                    activeTab = activeTab,
                    isOnline = isOnline,
                    gemmaState = gemmaState,
                    mode = settings.translationMode,
                    solarModel = settings.solarModel,
                    hasApiKey = hasApiKey,
                    direction = settings.direction,
                    onToggleDirection = viewModel::toggleDirection,
                    onOpenSettings = { openSheet(ActiveSheet.SETTINGS) }
                )

                ModeSwitcherBar(
                    activeTab = activeTab,
                    menuItemCount = menuState.items.size,
                    onSelectTab = ::switchTab
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (activeTab) {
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
                                onResetQuantities = visionViewModel::resetQuantities,
                                onClearAll = visionViewModel::clearAllMenuItems,
                                onSetSplitCount = visionViewModel::setSplitCount,
                                onDismissError = visionViewModel::dismissMenuError,
                                onOpenSettings = { openSheet(ActiveSheet.SETTINGS) }
                            )
                        }

                        MainHomeTab.VOICE_TRANSLATOR -> {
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
                                            openSheet(ActiveSheet.TEXT_INPUT, seedText = state.recognizedPreview.orEmpty())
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

                if (activeTab == MainHomeTab.VOICE_TRANSLATOR) {
                    BottomQuickActionBar(
                        historyCount = historyEntries.size,
                        onOpenTextInput = { openSheet(ActiveSheet.TEXT_INPUT) },
                        onOpenPhrasebook = { openSheet(ActiveSheet.PHRASEBOOK) },
                        onOpenHistory = { openSheet(ActiveSheet.HISTORY) },
                        onOpenSettings = { openSheet(ActiveSheet.SETTINGS) }
                    )
                }
            }
        }

        // Full-screen custom Compose Cropper for Mode 1 (Product Translation)
        val croppingProduct = productState as? ProductUiState.Cropping
        if (croppingProduct != null) {
            ImageCropperOverlay(
                bitmap = croppingProduct.bitmap,
                title = "번역할 상품 영역 크롭",
                subtitle = "베트남어 성조가 뭉개지지 않도록 글자가 있는 영역만 드래그해 주세요.",
                confirmLabel = "이 영역 상품 번역하기 (최대 1024px)",
                initialCrop = NormalizedRect.DEFAULT_PRODUCT,
                accentColor = AccentBlue,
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
                subtitle = "한 번에 3~5개 메뉴와 가격만 크게 잘라내면 정확도가 높아집니다.",
                confirmLabel = "이 영역 메뉴 추출 및 누적 추가",
                initialCrop = NormalizedRect.DEFAULT_MENU_SECTION,
                accentColor = AccentAmber,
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
                modelState = modelState,
                gemmaState = gemmaState,
                ttsReadiness = ttsReadiness,
                onSaveApiKey = viewModel::saveApiKey,
                onClearApiKey = viewModel::clearApiKey,
                onSaveGeminiApiKey = viewModel::saveGeminiApiKey,
                onClearGeminiApiKey = viewModel::clearGeminiApiKey,
                onSetExchangeRate = viewModel::setKrwPer1000Vnd,
                onDownloadGemmaModel = visionViewModel::startGemmaModelDownload,
                onCancelGemmaDownload = visionViewModel::cancelGemmaModelDownload,
                onImportGemmaModel = onImportGemmaModelFile,
                onPreloadGemmaModel = visionViewModel::preloadGemmaModel,
                onUnloadGemmaModel = visionViewModel::unloadGemmaModel,
                onDeleteGemmaModel = visionViewModel::deleteGemmaModel,
                onSelectSolarModel = viewModel::setSolarModel,
                onSelectMode = viewModel::setTranslationMode,
                onToggleAutoRecord = viewModel::setAutoRecordOnLaunch,
                onToggleAutoPlayTts = viewModel::setAutoPlayTts,
                onSelectTtsRate = viewModel::setTtsSpeechRate,
                onDownloadModels = viewModel::downloadOfflineModels,
                onDeleteModels = viewModel::deleteOfflineModels,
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
private fun TopStatusAndDirectionBar(
    activeTab: MainHomeTab,
    isOnline: Boolean,
    gemmaState: GemmaModelLoadState,
    mode: TranslationMode,
    solarModel: SolarModel,
    hasApiKey: Boolean,
    direction: TranslationDirection,
    onToggleDirection: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val activeDecision = remember(mode, isOnline, hasApiKey) {
        HybridModeRouter.decideVoicePipeline(mode, isOnline, hasApiKey)
    }

    val (secondBadgeLabel, secondBadgeColor) = if (activeTab == MainHomeTab.VOICE_TRANSLATOR) {
        val label = when (mode) {
            TranslationMode.AUTO ->
                if (activeDecision.pipeline == VoicePipeline.SOLAR_CLOUD_STT) {
                    "자동 · ${solarModel.shortBadge}"
                } else {
                    "자동 · 온디바이스"
                }
            TranslationMode.ONLINE_SOLAR -> solarModel.shortBadge
            TranslationMode.OFFLINE_ON_DEVICE -> "온디바이스 전용"
        }
        val color = when {
            mode == TranslationMode.OFFLINE_ON_DEVICE -> AccentAmber
            activeDecision.pipeline == VoicePipeline.SOLAR_CLOUD_STT -> AccentBlue
            else -> AccentAmber
        }
        label to color
    } else {
        gemmaBadgeStatus(gemmaState)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            // Network online/offline badge
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(SurfaceDark)
                    .border(
                        width = 1.dp,
                        color = (if (isOnline) AccentGreen else AccentAmber).copy(alpha = 0.55f),
                        shape = RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isOnline) AccentGreen else AccentAmber)
                )
                Text(
                    text = if (isOnline) "온라인" else "오프라인",
                    color = if (isOnline) AccentGreen else AccentAmber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }

            // On-device VLM load status badge (or voice engine badge on Voice tab)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(secondBadgeColor.copy(alpha = 0.14f))
                    .border(1.dp, secondBadgeColor.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 9.dp, vertical = 6.dp)
            ) {
                Text(
                    text = secondBadgeLabel,
                    color = secondBadgeColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        if (activeTab == MainHomeTab.VOICE_TRANSLATOR) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(SurfaceDark)
                    .border(1.dp, SurfaceHighlight, RoundedCornerShape(999.dp))
                    .clickable(onClick = onToggleDirection)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "${direction.sourceFlag} ${direction.shortLabel} ${direction.targetFlag}",
                    color = TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Icon(
                    imageVector = SwapHorizVector,
                    contentDescription = "번역 방향 전환",
                    tint = AccentBlue,
                    modifier = Modifier.size(13.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(SurfaceDark)
                    .border(1.dp, SurfaceHighlight, RoundedCornerShape(999.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = SettingsVector,
                    contentDescription = "모델 및 API 설정",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ModeSwitcherBar(
    activeTab: MainHomeTab,
    menuItemCount: Int,
    onSelectTab: (MainHomeTab) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .border(1.dp, SurfaceHighlight, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        MainHomeTab.entries.forEach { tab ->
            val selected = tab == activeTab
            val icon = when (tab) {
                MainHomeTab.PRODUCT_TRANSLATE -> ProductBoxVector
                MainHomeTab.MENU_CALCULATOR -> ReceiptVector
                MainHomeTab.VOICE_TRANSLATOR -> MicVector
            }
            val label = if (tab == MainHomeTab.MENU_CALCULATOR && menuItemCount > 0) {
                "${tab.title} ($menuItemCount)"
            } else {
                tab.title
            }
            val activeTint = when (tab) {
                MainHomeTab.PRODUCT_TRANSLATE -> AccentBlue
                MainHomeTab.MENU_CALCULATOR -> AccentGreen
                MainHomeTab.VOICE_TRANSLATOR -> AccentAmber
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) activeTint.copy(alpha = 0.2f) else Color.Transparent)
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) activeTint.copy(alpha = 0.65f) else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 9.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) activeTint else TextMuted,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = label,
                    color = if (selected) TextPrimary else TextMuted,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

private fun gemmaBadgeStatus(state: GemmaModelLoadState): Pair<String, Color> = when (state) {
    GemmaModelLoadState.NotInstalled -> "Gemma 4 · 미설치" to AccentAmber
    is GemmaModelLoadState.Downloading -> "Gemma 4 · ${state.progressPercent}%" to AccentBlue
    GemmaModelLoadState.Importing -> "Gemma 4 · 불러오는 중" to AccentBlue
    is GemmaModelLoadState.InstalledIdle -> "Gemma 4 · 대기" to AccentGreen
    is GemmaModelLoadState.Loading ->
        (if (state.tryingGpu) "Gemma 4 · GPU 로딩" else "Gemma 4 · CPU 로딩") to AccentBlue
    is GemmaModelLoadState.Ready -> "Gemma 4 · ${state.backend.badgeLabel}" to AccentGreen
    is GemmaModelLoadState.Inferring -> "Gemma 4 · 추론 중" to AccentBlue
    is GemmaModelLoadState.Error -> "Gemma 4 · 오류" to AccentRed
}

@Composable
private fun BottomQuickActionBar(
    historyCount: Int,
    onOpenTextInput: () -> Unit,
    onOpenPhrasebook: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark.copy(alpha = 0.92f))
            .border(width = 1.dp, color = SurfaceHighlight, shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        QuickActionButton(
            icon = KeyboardVector,
            label = "직접 입력",
            tint = AccentBlue,
            onClick = onOpenTextInput,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = BookVector,
            label = "회화집",
            tint = AccentGreen,
            onClick = onOpenPhrasebook,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = HistoryVector,
            label = if (historyCount > 0) "기록 ($historyCount)" else "기록",
            tint = TextSecondary,
            onClick = onOpenHistory,
            modifier = Modifier.weight(1f)
        )
        QuickActionButton(
            icon = SettingsVector,
            label = "설정",
            tint = TextSecondary,
            onClick = onOpenSettings,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickActionButton(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onStartRecording
            )
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(116.dp)
                .clip(CircleShape)
                .background(SurfaceDark)
                .border(2.dp, AccentBlue.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = MicVector,
                contentDescription = "마이크 준비",
                tint = AccentBlue,
                modifier = Modifier.size(48.dp)
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "화면을 탭하여 통역 시작",
            color = TextPrimary,
            fontSize = 23.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "${direction.sourceKoreanName}로 말씀하면 ${direction.targetKoreanName}로 번역됩니다",
            color = TextMuted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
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
        state.speechDetected -> AccentGreen
        state.activePipeline == VoicePipeline.ON_DEVICE_STT_MLKIT -> AccentAmber
        else -> AccentBlue
    }

    val pipelineBadge = when (state.activePipeline) {
        VoicePipeline.SOLAR_CLOUD_STT -> "음성인식 → Upstage Solar"
        VoicePipeline.ON_DEVICE_STT_MLKIT ->
            if (state.isAutoFallback) "온디바이스 자동 폴백" else "온디바이스 음성인식"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onStopRecording
            )
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPill(
                text = if (state.speechDetected) "음성 감지됨" else "${direction.sourceKoreanName} 듣는 중",
                accentColor = accentColor
            )
            StatusPill(
                text = formatElapsedSeconds(state.elapsedSeconds),
                accentColor = TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = pipelineBadge,
            color = if (state.activePipeline == VoicePipeline.ON_DEVICE_STT_MLKIT) AccentAmber else AccentBlue,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(26.dp))

        Box(
            modifier = Modifier.size(196.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(184.dp)
                    .scale(0.75f + outerPulse * 0.45f)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = (1f - outerPulse) * 0.24f))
            )
            Box(
                modifier = Modifier
                    .size(138.dp)
                    .scale(breathingScale + smoothedAmplitude * 0.25f)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.18f))
                    .border(
                        width = 2.dp,
                        color = accentColor.copy(alpha = 0.65f),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clip(CircleShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MicVector,
                    contentDescription = "녹음 중",
                    tint = BgDark,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier.height(54.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val weights = listOf(0.55f, 0.78f, 0.92f, 1.0f, 0.92f, 0.78f, 0.55f)
            weights.forEachIndexed { index, weight ->
                val motion = ((sin(wavePhase + index * 0.85f) + 1f) / 2f)
                val heightFraction = (0.18f + smoothedAmplitude * 0.82f * weight) *
                    (0.72f + motion * 0.28f)
                val barHeight = (10f + 42f * heightFraction.coerceIn(0f, 1f)).dp
                Box(
                    modifier = Modifier
                        .width(9.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(5.dp))
                        .background(accentColor)
                )
            }
        }

        if (state.partialTranscript.isNotBlank()) {
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceDark)
                    .border(1.dp, SurfaceHighlight, RoundedCornerShape(14.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = state.partialTranscript,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "말씀하세요... 탭하여 종료",
            color = TextPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(SurfaceDark)
                .border(1.dp, SurfaceHighlight, RoundedCornerShape(999.dp))
                .padding(horizontal = 14.dp, vertical = 7.dp)
        ) {
            Text(
                text = "말이 끝나고 1.2초 후 자동 번역됩니다",
                color = TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TranslatingContent(
    state: TranslatorUiState.Translating,
    direction: TranslationDirection
) {
    val engineColor = engineAccentColor(state.engine)
    val badgeText = if (state.engine == TranslationEngine.SOLAR) {
        "${state.solarModel.shortBadge} 번역 중"
    } else {
        "${state.engine.badgeLabel} 번역 엔진"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(68.dp),
            color = engineColor,
            trackColor = SurfaceHighlight,
            strokeWidth = 6.dp
        )
        Spacer(modifier = Modifier.height(24.dp))
        MiniBadge(text = badgeText, color = engineColor)
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "${direction.targetKoreanName}로 번역 중...",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        if (state.previewText.isNotBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "\"${state.previewText}\"",
                color = TextSecondary,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
        } else {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "잠시만 기다려 주세요",
                color = TextSecondary,
                fontSize = 15.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ResultContent(
    state: TranslatorUiState.Result,
    isSpeaking: Boolean,
    onToggleTts: () -> Unit,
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

    val engineColor = engineAccentColor(state.engine)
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
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val engineBadgeText = when {
                state.isAutoFallback -> "${state.engine.badgeLabel} (자동 폴백)"
                !state.solarModelLabel.isNullOrBlank() -> state.solarModelLabel
                else -> state.engine.badgeLabel
            }
            MiniBadge(
                text = engineBadgeText,
                color = engineColor
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(SurfaceDark)
                    .border(1.dp, AccentGreen.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "${state.direction.targetFlag} ${state.direction.targetKoreanName} (보여주세요)",
                    color = AccentGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Only the target translation card flips 180 degrees so the user's controls stay upright.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 14.dp)
                .graphicsLayer { rotationZ = rotationAngle }
                .clip(RoundedCornerShape(22.dp))
                .background(SurfaceDark.copy(alpha = 0.72f))
                .border(1.5.dp, engineColor.copy(alpha = 0.38f), RoundedCornerShape(22.dp))
                .padding(horizontal = 20.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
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
                    color = TextPrimary,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 46.sp,
                    textAlign = TextAlign.Center
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.sourceText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(SurfaceDark)
                        .border(1.dp, SurfaceHighlight, RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = state.sourceText,
                        color = TextSecondary,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onToggleTts,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSpeaking) AccentGreen else AccentBlue,
                        contentColor = BgDark
                    ),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 13.dp),
                    modifier = Modifier.weight(1.35f)
                ) {
                    Icon(
                        imageVector = VolumeUpVector,
                        contentDescription = if (isSpeaking) "음성 중지" else "음성 듣기",
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isSpeaking) "음성 중지" else "음성 듣기",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(state.targetText))
                        showCopied = true
                    },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 13.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (showCopied) CheckVector else CopyVector,
                        contentDescription = "복사",
                        tint = if (showCopied) AccentGreen else TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (showCopied) "복사됨" else "복사",
                        color = if (showCopied) AccentGreen else TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = { isFlipped = !isFlipped },
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 13.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = FlipVector,
                        contentDescription = "180도 뒤집기",
                        tint = if (isFlipped) AccentAmber else TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (isFlipped) "원래대로" else "뒤집기",
                        color = if (isFlipped) AccentAmber else TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "화면 빈 곳을 탭하면 새 녹음 시작",
                color = TextMuted,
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
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(AccentRed.copy(alpha = 0.16f))
                .border(2.dp, AccentRed.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "!",
                color = AccentRed,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = if (state.needsPermission) "권한 확인 필요" else "통역 안내",
            color = AccentAmber,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = state.message,
            color = TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 26.sp,
            textAlign = TextAlign.Center
        )

        if (!state.recognizedPreview.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(1.dp, AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "인식된 문장: \"${state.recognizedPreview}\"",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (!state.fallbackHint.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceDark)
                    .border(1.dp, AccentAmber.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = state.fallbackHint,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        if (state.canRetry) {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = BgDark),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(imageVector = RefreshVector, contentDescription = "재전송", modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "인식된 문장 재전송 (다시 말하기 불필요)", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (state.needsPermission) {
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = BgDark),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(imageVector = MicVector, contentDescription = "마이크 권한 허용", modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "마이크 권한 허용", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (state.offerOnDeviceVoiceRetry && !state.needsPermission) {
            Button(
                onClick = onStartOnDeviceVoice,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.canRetry) AccentAmber else AccentGreen,
                    contentColor = BgDark
                ),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(imageVector = MicVector, contentDescription = "온디바이스 음성", modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "온디바이스 모드로 바로 다시 말하기", fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (state.offerDirectTextInput) {
            OutlinedButton(
                onClick = onOpenTextInput,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(imageVector = KeyboardVector, contentDescription = "직접 입력", tint = AccentBlue, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "텍스트 직접 입력하여 즉시 번역", color = AccentBlue, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (state.offerVoicePackSettings) {
            OutlinedButton(
                onClick = onOpenOfflineSpeechSettings,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "기기 오프라인 음성팩 설정 열기", color = AccentAmber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (state.offerModelDownloadSettings || state.offerApiKeySettings) {
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 13.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(imageVector = SettingsVector, contentDescription = "설정", tint = AccentGreen, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (state.offerModelDownloadSettings) "설정에서 오프라인 번역 모델 다운로드" else "설정에서 API 키 확인",
                    color = AccentGreen,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!state.needsPermission) {
                OutlinedButton(
                    onClick = onRecordAgain,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "다시 녹음", color = TextSecondary, fontSize = 13.sp)
                }
            }
            OutlinedButton(
                onClick = onOpenPhrasebook,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(text = "오프라인 회화집", color = AccentGreen, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun StatusPill(text: String, accentColor: Color) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(SurfaceDark)
            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = text,
            color = accentColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun formatElapsedSeconds(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
