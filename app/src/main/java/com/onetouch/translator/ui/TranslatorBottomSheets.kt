package com.onetouch.translator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onetouch.translator.BuildConfig
import com.onetouch.translator.data.AppSettings
import com.onetouch.translator.model.HybridModeRouter
import com.onetouch.translator.model.MlKitModelState
import com.onetouch.translator.model.PhraseCategory
import com.onetouch.translator.model.SolarModel
import com.onetouch.translator.model.TranslationDirection
import com.onetouch.translator.model.TranslationEngine
import com.onetouch.translator.model.TranslationHistoryEntry
import com.onetouch.translator.model.TranslationMode
import com.onetouch.translator.model.TravelPhrase
import com.onetouch.translator.model.TravelPhrasebook
import com.onetouch.translator.model.TtsReadiness
import com.onetouch.translator.model.TtsSpeechRate
import com.onetouch.translator.model.VoicePackStatus
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeColor
import com.onetouch.translator.ui.theme.TdsBadgeSize
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsBorder
import com.onetouch.translator.ui.theme.TdsBorderVariant
import com.onetouch.translator.ui.theme.TdsBottomCTADouble
import com.onetouch.translator.ui.theme.TdsBottomCTASingle
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonColor
import com.onetouch.translator.ui.theme.TdsButtonDisplay
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonStyle
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsDescriptionPosition
import com.onetouch.translator.ui.theme.TdsIconButtonVariant
import com.onetouch.translator.ui.theme.TdsListHeader
import com.onetouch.translator.ui.theme.TdsListRow
import com.onetouch.translator.ui.theme.TdsListRowBorder
import com.onetouch.translator.ui.theme.TdsListRowIconButton
import com.onetouch.translator.ui.theme.TdsListRowTexts
import com.onetouch.translator.ui.theme.TdsListRowVerticalPadding
import com.onetouch.translator.ui.theme.TdsParagraph
import com.onetouch.translator.ui.theme.TdsRadius
import com.onetouch.translator.ui.theme.TdsTab
import com.onetouch.translator.ui.theme.TdsTabItemData
import com.onetouch.translator.ui.theme.TdsTabSize
import com.onetouch.translator.ui.theme.TdsTypographyToken
import com.onetouch.translator.ui.theme.tdsTextFieldColors
import com.onetouch.translator.vision.GemmaModelFileManager
import com.onetouch.translator.vision.GemmaModelLoadState
import com.onetouch.translator.vision.RecoverableDownloadModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TextInputBottomSheet(
    direction: TranslationDirection,
    mode: TranslationMode,
    solarModel: SolarModel,
    isOnline: Boolean,
    hasApiKey: Boolean,
    initialText: String = "",
    onToggleDirection: () -> Unit,
    onTranslate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inputText by remember(initialText) { mutableStateOf(initialText) }
    val decision = remember(mode, isOnline, hasApiKey) {
        HybridModeRouter.decideTextPipeline(mode, isOnline, hasApiKey)
    }
    val engineHint = when {
        decision.primaryEngine == TranslationEngine.SOLAR && decision.allowOnDeviceFallback ->
            "Upstage Solar (${solarModel.shortBadge}) 우선 번역 · 연결이 불안정하면 ML Kit로 자동 전환해요"
        decision.primaryEngine == TranslationEngine.SOLAR ->
            "온라인 전용 (Upstage Solar · ${solarModel.shortBadge})"
        else ->
            "온디바이스 ML Kit 오프라인 번역"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TdsColors.white,
        contentColor = TdsColors.grey900,
        shape = RoundedCornerShape(topStart = TdsRadius.sheet, topEnd = TdsRadius.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            SheetHeader(
                title = "텍스트로 번역하기",
                modifier = Modifier.padding(horizontal = 24.dp),
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(TdsRadius.pill))
                        .background(TdsColors.grey100)
                        .clickable(onClick = onToggleDirection)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = direction.fullLabel,
                        color = TdsColors.grey900,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = SwapHorizVector,
                        contentDescription = "방향 전환",
                        tint = TdsColors.blue500,
                        modifier = Modifier.size(16.dp)
                    )
                }

                TdsBadge(
                    text = if (decision.primaryEngine == TranslationEngine.SOLAR) {
                        "Upstage Solar · ${solarModel.shortBadge}"
                    } else {
                        "ML Kit 온디바이스"
                    },
                    tone = if (decision.primaryEngine == TranslationEngine.SOLAR) {
                        TdsBadgeTone.PRIMARY
                    } else {
                        TdsBadgeTone.WARNING
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            TdsParagraph(
                text = engineHint,
                typography = TdsTypographyToken.T7,
                color = TdsColors.grey600,
                modifier = Modifier.padding(horizontal = 24.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .heightIn(min = 124.dp),
                placeholder = {
                    Text(text = "${direction.sourceKoreanName} 문장을 입력해 주세요")
                },
                colors = tdsTextFieldColors(),
                shape = RoundedCornerShape(TdsRadius.md),
                maxLines = 5
            )

            Spacer(modifier = Modifier.height(8.dp))
            if (inputText.isNotEmpty()) {
                TdsBottomCTADouble(
                    leftWeight = 0.7f,
                    rightWeight = 1.4f,
                    leftButton = { mod ->
                        TdsButton(
                            text = "지우기",
                            onClick = { inputText = "" },
                            size = TdsButtonSize.XLARGE,
                            color = TdsButtonColor.DARK,
                            style = TdsButtonStyle.WEAK,
                            modifier = mod
                        )
                    },
                    rightButton = { mod ->
                        TdsButton(
                            text = "번역하기",
                            onClick = {
                                val trimmed = inputText.trim()
                                if (trimmed.isNotEmpty()) {
                                    onDismiss()
                                    onTranslate(trimmed)
                                }
                            },
                            enabled = inputText.isNotBlank(),
                            size = TdsButtonSize.XLARGE,
                            color = TdsButtonColor.PRIMARY,
                            style = TdsButtonStyle.FILL,
                            modifier = mod
                        )
                    }
                )
            } else {
                TdsBottomCTASingle(
                    text = "번역하기",
                    onClick = {},
                    enabled = false
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhrasebookBottomSheet(
    onSelectPhrase: (TravelPhrase) -> Unit,
    onSpeakPhrase: (TravelPhrase) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember { mutableStateOf(PhraseCategory.DINING) }
    val categories = PhraseCategory.entries
    val phrases = remember(selectedCategory) { TravelPhrasebook.phrasesFor(selectedCategory) }
    val tabItems = remember { categories.map { TdsTabItemData(label = it.title) } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TdsColors.white,
        contentColor = TdsColors.grey900,
        shape = RoundedCornerShape(topStart = TdsRadius.sheet, topEnd = TdsRadius.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            SheetHeader(
                title = "오프라인 여행 회화집",
                modifier = Modifier.padding(horizontal = 24.dp),
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(4.dp))
            TdsParagraph(
                text = "인터넷 없이도 바로 큰 베트남어 카드로 보여주고 발음을 들을 수 있어요.",
                typography = TdsTypographyToken.T7,
                color = TdsColors.grey600,
                modifier = Modifier.padding(horizontal = 24.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))

            // Core TDS #10: Fluid Underline Tab for Phrasebook categories
            TdsTab(
                items = tabItems,
                selectedIndex = categories.indexOf(selectedCategory).coerceAtLeast(0),
                size = TdsTabSize.SMALL,
                fluid = true,
                horizontalPadding = 24.dp,
                onSelect = { idx ->
                    categories.getOrNull(idx)?.let { selectedCategory = it }
                }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
            ) {
                itemsIndexed(phrases, key = { _, it -> it.id }) { index, phrase ->
                    TdsListRow(
                        border = if (index > 0) TdsListRowBorder.INDENTED else TdsListRowBorder.NONE,
                        verticalPadding = TdsListRowVerticalPadding.LARGE,
                        onClick = {
                            onDismiss()
                            onSelectPhrase(phrase)
                        },
                        contents = {
                            TdsListRowTexts(
                                top = phrase.vietnamese,
                                middle = phrase.korean,
                                bottom = "발음: ${phrase.pronunciation}",
                                topTypography = TdsTypographyToken.T5,
                                topWeight = FontWeight.Bold,
                                bottomColor = TdsColors.blue600
                            )
                        },
                        right = {
                            TdsListRowIconButton(
                                icon = VolumeUpVector,
                                contentDescription = "음성 듣기",
                                onClick = { onSpeakPhrase(phrase) },
                                variant = TdsIconButtonVariant.FILL,
                                tint = TdsColors.blue600,
                                backgroundColor = TdsColors.blue50
                            )
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryBottomSheet(
    entries: List<TranslationHistoryEntry>,
    onShowEntry: (TranslationHistoryEntry) -> Unit,
    onSpeakEntry: (TranslationHistoryEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current
    val dateFormat = remember { SimpleDateFormat("MM/dd HH:mm", Locale.KOREA) }
    var copiedId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TdsColors.white,
        contentColor = TdsColors.grey900,
        shape = RoundedCornerShape(topStart = TdsRadius.sheet, topEnd = TdsRadius.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TdsParagraph(
                    text = "최근 번역 기록 (${entries.size}/30)",
                    typography = TdsTypographyToken.T4,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text(
                                text = "전체 비우기",
                                color = TdsColors.red600,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = CloseVector,
                            contentDescription = "닫기",
                            tint = TdsColors.grey600
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 52.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TdsParagraph(
                        text = "아직 저장된 번역 기록이 없어요.\n통역한 문장은 여기에 차곡차곡 모여요.",
                        typography = TdsTypographyToken.T6,
                        color = TdsColors.grey500
                    )
                }
            } else {
                TdsBorder(variant = TdsBorderVariant.FULL)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                ) {
                    itemsIndexed(entries, key = { _, it -> it.id }) { index, entry ->
                        TdsListRow(
                            border = if (index > 0) TdsListRowBorder.INDENTED else TdsListRowBorder.NONE,
                            verticalPadding = TdsListRowVerticalPadding.LARGE,
                            onClick = {
                                onDismiss()
                                onShowEntry(entry)
                            },
                            contents = {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TdsBadge(
                                            text = entry.direction.shortLabel,
                                            color = TdsBadgeColor.BLUE,
                                            size = TdsBadgeSize.XSMALL
                                        )
                                        TdsBadge(
                                            text = entry.engine.badgeLabel,
                                            tone = engineBadgeTone(entry.engine),
                                            size = TdsBadgeSize.XSMALL
                                        )
                                        Text(
                                            text = dateFormat.format(Date(entry.timestampMillis)),
                                            color = TdsColors.grey500,
                                            fontSize = 11.sp
                                        )
                                    }

                                    TdsParagraph(
                                        text = entry.targetText,
                                        typography = TdsTypographyToken.T5,
                                        fontWeight = FontWeight.Bold,
                                        color = TdsColors.grey900,
                                        maxLines = 2
                                    )
                                    if (entry.sourceText.isNotBlank()) {
                                        TdsParagraph(
                                            text = entry.sourceText,
                                            typography = TdsTypographyToken.T7,
                                            color = TdsColors.grey600,
                                            maxLines = 2
                                        )
                                    }
                                }
                            },
                            right = {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TdsListRowIconButton(
                                        icon = VolumeUpVector,
                                        contentDescription = "듣기",
                                        onClick = { onSpeakEntry(entry) },
                                        variant = TdsIconButtonVariant.FILL,
                                        tint = TdsColors.blue600,
                                        backgroundColor = TdsColors.blue50
                                    )
                                    TdsListRowIconButton(
                                        icon = if (copiedId == entry.id) CheckVector else CopyVector,
                                        contentDescription = "복사",
                                        onClick = {
                                            clipboard.setText(AnnotatedString(entry.targetText))
                                            copiedId = entry.id
                                        },
                                        variant = TdsIconButtonVariant.FILL,
                                        tint = if (copiedId == entry.id) TdsColors.blue600 else TdsColors.grey700,
                                        backgroundColor = TdsColors.grey100
                                    )
                                    TdsListRowIconButton(
                                        icon = DeleteVector,
                                        contentDescription = "삭제",
                                        onClick = { onDeleteEntry(entry.id) },
                                        variant = TdsIconButtonVariant.CLEAR,
                                        tint = TdsColors.grey500
                                    )
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsBottomSheet(
    settings: AppSettings,
    isOnline: Boolean,
    isWifi: Boolean,
    modelState: MlKitModelState,
    gemmaState: GemmaModelLoadState,
    partialGemmaBytes: Long = 0L,
    recoverableGemmaModel: RecoverableDownloadModel? = null,
    ttsReadiness: TtsReadiness,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onClearGeminiApiKey: () -> Unit,
    onSetExchangeRate: (Double) -> Unit,
    onDownloadGemmaModel: () -> Unit,
    onCancelGemmaDownload: () -> Unit,
    onImportGemmaModel: () -> Unit,
    onRestoreRecoverableGemmaModel: () -> Unit = {},
    onBackupGemmaModel: () -> Unit = {},
    onPreloadGemmaModel: () -> Unit,
    onUnloadGemmaModel: () -> Unit,
    onDeleteGemmaModel: () -> Unit,
    onSelectSolarModel: (SolarModel) -> Unit,
    onSelectMode: (TranslationMode) -> Unit,
    onToggleAutoRecord: (Boolean) -> Unit,
    onToggleAutoPlayTts: (Boolean) -> Unit,
    onSelectTtsRate: (TtsSpeechRate) -> Unit,
    onDownloadModels: (requireWifi: Boolean) -> Unit,
    onDeleteModels: () -> Unit,
    onRefreshStatuses: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var apiKeyDraft by remember(settings.customApiKey) { mutableStateOf("") }
    var showKeyText by remember { mutableStateOf(false) }
    var geminiKeyDraft by remember(settings.geminiApiKey) { mutableStateOf("") }
    var showGeminiKeyText by remember { mutableStateOf(false) }
    var exchangeRateDraft by remember(settings.krwPer1000Vnd) {
        mutableStateOf(settings.krwPer1000Vnd.roundToInt().toString())
    }

    val hasBuildConfigKey = remember { BuildConfig.UPSTAGE_API_KEY.isNotBlank() }
    val effectiveKey = remember(settings.customApiKey) {
        HybridModeRouter.resolveEffectiveApiKey(settings.customApiKey, BuildConfig.UPSTAGE_API_KEY)
    }
    val hasBuildConfigGeminiKey = remember { BuildConfig.GEMINI_API_KEY.isNotBlank() }
    val effectiveGeminiKey = remember(settings.geminiApiKey) {
        HybridModeRouter.resolveEffectiveApiKey(settings.geminiApiKey, BuildConfig.GEMINI_API_KEY)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TdsColors.white,
        contentColor = TdsColors.grey900,
        shape = RoundedCornerShape(topStart = TdsRadius.sheet, topEnd = TdsRadius.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp)
        ) {
            SheetHeader(
                title = "통역 · AI 모델 설정",
                modifier = Modifier.padding(horizontal = 24.dp),
                onDismiss = onDismiss
            )
            Spacer(modifier = Modifier.height(8.dp))

            // Section 1: AI Engine Role Summary using TdsListHeader + TdsListRow
            TdsListHeader(
                description = "하이브리드 라우팅 구조",
                title = "AI 엔진 역할 안내"
            )
            EngineRoleListRow(
                badge = "Upstage Solar",
                tone = TdsBadgeTone.PRIMARY,
                description = "번역 탭 음성·텍스트 번역과 상품·메뉴 문구 재번역을 담당해요 (오프라인 시 ML Kit 자동 전환)."
            )
            EngineRoleListRow(
                badge = "Gemma 4 (온디바이스 VLM)",
                tone = TdsBadgeTone.SUCCESS,
                border = TdsListRowBorder.INDENTED,
                description = "API 키·인터넷 없이 단독으로 동작해요. 상품 사진 번역 기본 엔진이자 메뉴판 크롭 분석에 사용돼요."
            )
            EngineRoleListRow(
                badge = "Gemini Vision (선택)",
                tone = TdsBadgeTone.WARNING,
                border = TdsListRowBorder.INDENTED,
                description = "GEMINI_API_KEY가 있을 때 메뉴판 전체를 한 번에 읽을 때 사용해요 (없어도 Gemma 4만으로 분석 가능)."
            )

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            // Section 2: Translation Mode (TdsListHeader + radio TdsListRow)
            TdsListHeader(
                description = "음성 · 텍스트 통역",
                title = "번역 엔진 모드"
            )
            TranslationMode.entries.forEachIndexed { index, mode ->
                SelectableOptionListRow(
                    title = mode.label,
                    description = mode.description,
                    selected = settings.translationMode == mode,
                    border = if (index > 0) TdsListRowBorder.INDENTED else TdsListRowBorder.NONE,
                    onClick = { onSelectMode(mode) }
                )
            }

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            // Section 3: Upstage Solar Model & API Key
            TdsListHeader(
                description = "UPSTAGE_API_KEY",
                title = "Upstage Solar 온라인 번역"
            )
            SolarModel.entries.forEachIndexed { index, model ->
                SelectableOptionListRow(
                    title = model.label,
                    description = "${model.modelId} · ${model.description}",
                    selected = settings.solarModel == model,
                    border = if (index > 0) TdsListRowBorder.INDENTED else TdsListRowBorder.NONE,
                    onClick = { onSelectSolarModel(model) }
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val keySourceNote = when {
                    settings.customApiKey.isNotBlank() ->
                        "저장된 키 사용 중: ${HybridModeRouter.maskApiKey(effectiveKey)}"
                    hasBuildConfigKey ->
                        "빌드 기본 키 사용 중: ${HybridModeRouter.maskApiKey(effectiveKey)}"
                    else -> "키 미설정 (오프라인·회화집은 키 없이 쓸 수 있어요)"
                }
                TdsParagraph(
                    text = keySourceNote,
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.SemiBold,
                    color = if (effectiveKey.isNotBlank()) TdsColors.blue600 else TdsColors.grey600
                )
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(text = "up_... 새 Upstage API 키 입력") },
                    singleLine = true,
                    visualTransformation = if (showKeyText) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        TextButton(onClick = { showKeyText = !showKeyText }) {
                            Text(
                                text = if (showKeyText) "숨기기" else "보기",
                                color = TdsColors.blue600,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    colors = tdsTextFieldColors(),
                    shape = RoundedCornerShape(TdsRadius.md)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TdsButton(
                        text = "Upstage 키 저장하기",
                        onClick = {
                            if (apiKeyDraft.isNotBlank()) {
                                onSaveApiKey(apiKeyDraft)
                                apiKeyDraft = ""
                            }
                        },
                        enabled = apiKeyDraft.isNotBlank(),
                        size = TdsButtonSize.MEDIUM,
                        color = TdsButtonColor.PRIMARY,
                        style = TdsButtonStyle.FILL,
                        modifier = Modifier.weight(1f)
                    )
                    if (settings.customApiKey.isNotBlank()) {
                        TdsButton(
                            text = "삭제",
                            onClick = {
                                onClearApiKey()
                                apiKeyDraft = ""
                            },
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.DANGER,
                            style = TdsButtonStyle.WEAK
                        )
                    }
                }
            }

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            // Section 4: On-device VLM (Gemma 4 E4B · LiteRT-LM)
            TdsListHeader(
                description = "오프라인 상품 라벨 · 메뉴 크롭",
                title = "Gemma 4 온디바이스 모델"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val partialMb = partialGemmaBytes / (1024L * 1024L)
                val (gemmaStatusText, gemmaStatusColor) = when (gemmaState) {
                    GemmaModelLoadState.NotInstalled -> {
                        if (partialMb > 0L) {
                            "이어받기 가능 (${partialMb} MB 보관 중 / 전체 약 3,325 MB)" to TdsColors.blue600
                        } else {
                            "아직 설치되지 않았어요 (API 키 없이 사진 분석 가능, 약 3.5GB)" to TdsColors.grey700
                        }
                    }
                    is GemmaModelLoadState.Downloading -> {
                        val dlMb = gemmaState.downloadedBytes / (1024 * 1024)
                        val totalMb = (gemmaState.totalBytes / (1024 * 1024)).coerceAtLeast(1L)
                        "내려받는 중 ${gemmaState.progressPercent}% ($dlMb / $totalMb MB)" to TdsColors.blue600
                    }
                    is GemmaModelLoadState.Importing -> {
                        val copiedMb = gemmaState.copiedBytes / (1024 * 1024)
                        val totalMb = (gemmaState.totalBytes / (1024 * 1024)).coerceAtLeast(1L)
                        val prefix = if (gemmaState.isBackupExport) "Download 폴더 백업 중" else "모델 파일 복사 중"
                        if (gemmaState.totalBytes > 0L) {
                            "$prefix ${gemmaState.progressPercent}% ($copiedMb / $totalMb MB)" to TdsColors.blue600
                        } else {
                            "$prefix..." to TdsColors.blue600
                        }
                    }
                    is GemmaModelLoadState.InstalledIdle ->
                        "설치 완료 (${gemmaState.sizeBytes / (1024 * 1024)} MB · 온디바이스 사진 분석 준비됨)" to TdsColors.green600
                    is GemmaModelLoadState.Loading ->
                        (if (gemmaState.tryingGpu) "GPU 엔진을 준비하고 있어요..." else "CPU 엔진을 준비하고 있어요...") to TdsColors.blue600
                    is GemmaModelLoadState.Ready ->
                        "준비 완료 (${gemmaState.backend.badgeLabel})" to TdsColors.green600
                    is GemmaModelLoadState.Inferring ->
                        "이미지를 분석하고 있어요 (${gemmaState.backend.badgeLabel})..." to TdsColors.blue600
                    is GemmaModelLoadState.Error ->
                        "확인이 필요해요: ${gemmaState.message}" to TdsColors.red600
                }

                TdsParagraph(
                    text = gemmaStatusText,
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.SemiBold,
                    color = gemmaStatusColor
                )

                when (gemmaState) {
                    is GemmaModelLoadState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { gemmaState.progressFraction },
                            color = TdsColors.blue500,
                            trackColor = TdsColors.grey100,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(TdsRadius.pill))
                        )
                        TdsButton(
                            text = "일시정지 (이어받기 유지)",
                            onClick = onCancelGemmaDownload,
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.DARK,
                            style = TdsButtonStyle.WEAK,
                            display = TdsButtonDisplay.FULL
                        )
                    }

                    is GemmaModelLoadState.Importing -> {
                        if (gemmaState.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { gemmaState.progressFraction },
                                color = TdsColors.blue500,
                                trackColor = TdsColors.grey100,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(TdsRadius.pill))
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = TdsColors.blue500
                                )
                                TdsParagraph(
                                    text = "대용량 모델 파일을 처리하고 있어요. 잠시만 기다려 주세요.",
                                    typography = TdsTypographyToken.T7,
                                    color = TdsColors.grey600
                                )
                            }
                        }
                        TdsButton(
                            text = "작업 멈추기",
                            onClick = onCancelGemmaDownload,
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.DARK,
                            style = TdsButtonStyle.WEAK,
                            display = TdsButtonDisplay.FULL
                        )
                    }

                    is GemmaModelLoadState.Loading,
                    is GemmaModelLoadState.Inferring -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = TdsColors.blue500
                            )
                            TdsParagraph(
                                text = "잠시만 기다려 주세요.",
                                typography = TdsTypographyToken.T7,
                                color = TdsColors.grey600
                            )
                        }
                    }

                    is GemmaModelLoadState.Ready -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TdsButton(
                                text = "메모리 비우기",
                                onClick = onUnloadGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                color = TdsButtonColor.DARK,
                                style = TdsButtonStyle.WEAK,
                                modifier = Modifier.weight(1f)
                            )
                            TdsButton(
                                text = "모델 삭제",
                                onClick = onDeleteGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                color = TdsButtonColor.DANGER,
                                style = TdsButtonStyle.WEAK,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        TdsButton(
                            text = "Download 폴더에 영구 백업하기",
                            onClick = onBackupGemmaModel,
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.PRIMARY,
                            style = TdsButtonStyle.WEAK,
                            display = TdsButtonDisplay.FULL
                        )
                    }

                    is GemmaModelLoadState.InstalledIdle -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TdsButton(
                                text = "메모리에 미리 올리기",
                                onClick = onPreloadGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                color = TdsButtonColor.PRIMARY,
                                style = TdsButtonStyle.FILL,
                                modifier = Modifier.weight(1.25f)
                            )
                            TdsButton(
                                text = "삭제",
                                onClick = onDeleteGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                color = TdsButtonColor.DANGER,
                                style = TdsButtonStyle.WEAK,
                                modifier = Modifier.weight(0.75f)
                            )
                        }
                        TdsButton(
                            text = "Download 폴더에 영구 백업하기",
                            onClick = onBackupGemmaModel,
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.PRIMARY,
                            style = TdsButtonStyle.WEAK,
                            display = TdsButtonDisplay.FULL
                        )
                    }

                    else -> {
                        if (recoverableGemmaModel != null) {
                            val recMb = recoverableGemmaModel.sizeBytes / (1024L * 1024L)
                            TdsButton(
                                text = "Download 폴더의 기존 모델 연결 (${recMb}MB)",
                                onClick = onRestoreRecoverableGemmaModel,
                                size = TdsButtonSize.LARGE,
                                color = TdsButtonColor.PRIMARY,
                                style = TdsButtonStyle.FILL,
                                display = TdsButtonDisplay.FULL
                            )
                        }

                        val downloadBtnLabel = when {
                            partialMb > 0L -> "Gemma 4 이어받기 (${partialMb}MB부터)"
                            isWifi -> "Wi-Fi에서 Gemma 4 내려받기"
                            else -> "Gemma 4 내려받기 (Wi-Fi 권장)"
                        }

                        TdsButton(
                            text = downloadBtnLabel,
                            onClick = onDownloadGemmaModel,
                            size = TdsButtonSize.LARGE,
                            color = TdsButtonColor.PRIMARY,
                            style = TdsButtonStyle.FILL,
                            display = TdsButtonDisplay.FULL,
                            leadingIcon = DownloadVector
                        )
                        TdsButton(
                            text = "기기에서 .litertlm 파일 불러오기",
                            onClick = onImportGemmaModel,
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.DARK,
                            style = TdsButtonStyle.WEAK,
                            display = TdsButtonDisplay.FULL
                        )
                        TdsButton(
                            text = "브라우저로 내려받기 (Download 저장)",
                            onClick = {
                                SystemSettingsNavigator.openBrowserUrl(
                                    context,
                                    GemmaModelFileManager.GEMMA_4_E4B_DOWNLOAD_URL
                                )
                            },
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.DARK,
                            style = TdsButtonStyle.WEAK,
                            display = TdsButtonDisplay.FULL
                        )
                        if (gemmaState is GemmaModelLoadState.Error && (gemmaState.hasModelFile || partialMb > 0L)) {
                            TdsButton(
                                text = "임시/손상된 모델 파일 지우기",
                                onClick = onDeleteGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                color = TdsButtonColor.DANGER,
                                style = TdsButtonStyle.WEAK,
                                display = TdsButtonDisplay.FULL
                            )
                        }
                    }
                }
                TdsParagraph(
                    text = "• 브라우저나 이전 파일로 받은 모델은 '기기에서 .litertlm 파일 불러오기 → Download'에서 선택하면 바로 등록돼요.\n• 설치 후 'Download 폴더에 영구 백업하기'를 해두면 앱을 다시 설치해도 다시 내려받을 필요가 없어요.",
                    typography = TdsTypographyToken.T7,
                    color = TdsColors.grey500
                )
            }

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            // Section 5: Gemini Vision API Key & VND->KRW Exchange Rate
            TdsListHeader(
                description = "GEMINI_API_KEY · 선택",
                title = "메뉴판 전체 인식 및 원화 환율"
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val geminiSourceNote = when {
                    settings.geminiApiKey.isNotBlank() ->
                        "저장된 Gemini 키 사용 중: ${HybridModeRouter.maskApiKey(effectiveGeminiKey)}"
                    hasBuildConfigGeminiKey ->
                        "빌드 기본 Gemini 키 사용 중: ${HybridModeRouter.maskApiKey(effectiveGeminiKey)}"
                    else -> "미설정 (필수 아님 · API 키 없이 Gemma 4 온디바이스만으로 사진 분석 가능)"
                }
                TdsParagraph(
                    text = geminiSourceNote,
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.SemiBold,
                    color = if (effectiveGeminiKey.isNotBlank()) TdsColors.blue600 else TdsColors.grey600
                )
                OutlinedTextField(
                    value = geminiKeyDraft,
                    onValueChange = { geminiKeyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(text = "AIza... Gemini API 키 입력") },
                    singleLine = true,
                    visualTransformation = if (showGeminiKeyText) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        TextButton(onClick = { showGeminiKeyText = !showGeminiKeyText }) {
                            Text(
                                text = if (showGeminiKeyText) "숨기기" else "보기",
                                color = TdsColors.blue600,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    },
                    colors = tdsTextFieldColors(),
                    shape = RoundedCornerShape(TdsRadius.md)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TdsButton(
                        text = "Gemini 키 저장하기",
                        onClick = {
                            if (geminiKeyDraft.isNotBlank()) {
                                onSaveGeminiApiKey(geminiKeyDraft)
                                geminiKeyDraft = ""
                            }
                        },
                        enabled = geminiKeyDraft.isNotBlank(),
                        size = TdsButtonSize.MEDIUM,
                        color = TdsButtonColor.PRIMARY,
                        style = TdsButtonStyle.WEAK,
                        modifier = Modifier.weight(1f)
                    )
                    if (settings.geminiApiKey.isNotBlank()) {
                        TdsButton(
                            text = "삭제",
                            onClick = {
                                onClearGeminiApiKey()
                                geminiKeyDraft = ""
                            },
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.DANGER,
                            style = TdsButtonStyle.WEAK
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = exchangeRateDraft,
                        onValueChange = { input -> exchangeRateDraft = input.filter { it.isDigit() || it == '.' } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        label = { Text("1,000 VND 당 원화(원)") },
                        colors = tdsTextFieldColors(),
                        shape = RoundedCornerShape(TdsRadius.md),
                        modifier = Modifier.weight(1f)
                    )
                    TdsButton(
                        text = "적용",
                        onClick = {
                            exchangeRateDraft.toDoubleOrNull()?.let { onSetExchangeRate(it) }
                        },
                        size = TdsButtonSize.LARGE,
                        color = TdsButtonColor.PRIMARY,
                        style = TdsButtonStyle.FILL
                    )
                }
                TdsParagraph(
                    text = "현재 1,000 VND ≈ ${settings.krwPer1000Vnd.roundToInt()}원으로 계산해요.",
                    typography = TdsTypographyToken.T7,
                    color = TdsColors.grey500
                )
            }

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            // Section 6: ML Kit Offline Translation & Voice Packs
            TdsListHeader(
                description = "한국어 ↔ 베트남어",
                title = "오프라인 통역 모델 및 음성팩",
                rightText = "새로고침",
                onRightClick = onRefreshStatuses
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val (statusText, statusColor) = when (modelState) {
                    MlKitModelState.Checking -> "ML Kit 모델 상태를 확인하고 있어요..." to TdsColors.grey500
                    MlKitModelState.NotDownloaded -> "ML Kit 모델이 아직 없어요 (Wi-Fi에서 미리 받아두세요)" to TdsColors.grey700
                    is MlKitModelState.Downloading ->
                        (if (modelState.wifiOnly) "Wi-Fi에서 내려받고 있어요..." else "내려받고 있어요...") to TdsColors.blue600
                    MlKitModelState.Ready -> "ML Kit 오프라인 번역 준비 완료" to TdsColors.green600
                    is MlKitModelState.Error -> "확인이 필요해요: ${modelState.message}" to TdsColors.red600
                }
                TdsParagraph(
                    text = statusText,
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )

                when (modelState) {
                    is MlKitModelState.Downloading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = TdsColors.blue500
                            )
                            TdsParagraph(
                                text = "한국어↔베트남어 모델을 받고 있어요 (약 1~3분).",
                                typography = TdsTypographyToken.T7,
                                color = TdsColors.grey600
                            )
                        }
                    }

                    MlKitModelState.Ready -> {
                        TdsButton(
                            text = "ML Kit 모델 삭제",
                            onClick = onDeleteModels,
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.DANGER,
                            style = TdsButtonStyle.WEAK,
                            leadingIcon = DeleteVector,
                            display = TdsButtonDisplay.FULL
                        )
                    }

                    else -> {
                        TdsButton(
                            text = "Wi-Fi에서 오프라인 번역 모델 받기",
                            onClick = { onDownloadModels(true) },
                            size = TdsButtonSize.MEDIUM,
                            color = TdsButtonColor.PRIMARY,
                            style = TdsButtonStyle.FILL,
                            leadingIcon = DownloadVector,
                            display = TdsButtonDisplay.FULL
                        )
                        if (!isWifi && isOnline) {
                            TdsButton(
                                text = "모바일 데이터로 받기",
                                onClick = { onDownloadModels(false) },
                                size = TdsButtonSize.MEDIUM,
                                color = TdsButtonColor.DARK,
                                style = TdsButtonStyle.WEAK,
                                display = TdsButtonDisplay.FULL
                            )
                        }
                    }
                }
            }

            VoiceStatusListRow(
                label = "베트남어 TTS 음성팩",
                status = ttsReadiness.vietnamese,
                border = TdsListRowBorder.INDENTED
            )
            VoiceStatusListRow(
                label = "한국어 TTS 음성팩",
                status = ttsReadiness.korean,
                border = TdsListRowBorder.INDENTED
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TdsButton(
                    text = "기기 TTS 설정",
                    onClick = { SystemSettingsNavigator.openTtsSettings(context) },
                    size = TdsButtonSize.MEDIUM,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    modifier = Modifier.weight(1f)
                )
                TdsButton(
                    text = "오프라인 음성인식 팩",
                    onClick = { SystemSettingsNavigator.openOfflineSpeechSettings(context) },
                    size = TdsButtonSize.MEDIUM,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    modifier = Modifier.weight(1f)
                )
            }

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            // Section 7: Convenience toggles & TTS Speech Rate (TDS Tab)
            TdsListHeader(
                description = "녹음 · 음성 재생",
                title = "사용 편의 설정",
                descriptionPosition = TdsDescriptionPosition.TOP
            )
            SettingToggleListRow(
                title = "번역 탭 열 때 바로 듣기 시작",
                description = "앱을 열자마자 버튼 없이 바로 말할 수 있어요",
                checked = settings.autoRecordOnLaunch,
                onCheckedChange = onToggleAutoRecord
            )
            SettingToggleListRow(
                title = "번역 완료 후 자동으로 읽어주기",
                description = "꺼두면 '음성 듣기'를 누를 때만 소리가 나요",
                checked = settings.autoPlayTts,
                border = TdsListRowBorder.INDENTED,
                onCheckedChange = onToggleAutoPlayTts
            )

            TdsListHeader(
                title = "TTS 읽기 속도",
                titleTypography = TdsTypographyToken.T6
            )
            val rateTabs = remember {
                TtsSpeechRate.entries.map { TdsTabItemData(label = it.label.substringBefore(" ")) }
            }
            TdsTab(
                items = rateTabs,
                selectedIndex = TtsSpeechRate.entries.indexOf(settings.ttsSpeechRate).coerceAtLeast(0),
                size = TdsTabSize.SMALL,
                fluid = false,
                horizontalPadding = 24.dp,
                onSelect = { idx ->
                    TtsSpeechRate.entries.getOrNull(idx)?.let(onSelectTtsRate)
                }
            )
        }
    }
}

@Composable
private fun EngineRoleListRow(
    badge: String,
    tone: TdsBadgeTone,
    description: String,
    border: TdsListRowBorder = TdsListRowBorder.NONE
) {
    TdsListRow(
        border = border,
        verticalPadding = TdsListRowVerticalPadding.MEDIUM,
        contents = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TdsBadge(text = badge, tone = tone, size = TdsBadgeSize.XSMALL)
                TdsParagraph(
                    text = description,
                    typography = TdsTypographyToken.T7,
                    color = TdsColors.grey700
                )
            }
        }
    )
}

@Composable
private fun SelectableOptionListRow(
    title: String,
    description: String,
    selected: Boolean,
    border: TdsListRowBorder = TdsListRowBorder.NONE,
    onClick: () -> Unit
) {
    TdsListRow(
        border = border,
        containerColor = if (selected) TdsColors.blue50.copy(alpha = 0.45f) else TdsColors.white,
        verticalPadding = TdsListRowVerticalPadding.MEDIUM,
        onClick = onClick,
        contents = {
            TdsListRowTexts(
                top = title,
                bottom = description,
                topTypography = TdsTypographyToken.T6,
                topWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                topColor = if (selected) TdsColors.blue700 else TdsColors.grey900
            )
        },
        right = {
            if (selected) {
                Icon(
                    imageVector = CheckVector,
                    contentDescription = "선택됨",
                    tint = TdsColors.blue500,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    )
}

@Composable
private fun SettingToggleListRow(
    title: String,
    description: String,
    checked: Boolean,
    border: TdsListRowBorder = TdsListRowBorder.NONE,
    onCheckedChange: (Boolean) -> Unit
) {
    TdsListRow(
        border = border,
        verticalPadding = TdsListRowVerticalPadding.MEDIUM,
        onClick = { onCheckedChange(!checked) },
        contents = {
            TdsListRowTexts(
                top = title,
                bottom = description,
                topTypography = TdsTypographyToken.T6
            )
        },
        right = {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = TdsColors.white,
                    checkedTrackColor = TdsColors.blue500,
                    uncheckedThumbColor = TdsColors.white,
                    uncheckedTrackColor = TdsColors.grey300,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    )
}

@Composable
private fun SheetHeader(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TdsParagraph(
            text = title,
            typography = TdsTypographyToken.T4,
            fontWeight = FontWeight.Bold,
            isHeading = true
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = CloseVector,
                contentDescription = "닫기",
                tint = TdsColors.grey600
            )
        }
    }
}

@Composable
private fun VoiceStatusListRow(
    label: String,
    status: VoicePackStatus,
    border: TdsListRowBorder = TdsListRowBorder.NONE
) {
    val tone = when (status) {
        VoicePackStatus.READY_OFFLINE -> TdsBadgeTone.SUCCESS
        VoicePackStatus.ONLINE_OR_DEFAULT -> TdsBadgeTone.WARNING
        VoicePackStatus.MISSING -> TdsBadgeTone.DANGER
        VoicePackStatus.CHECKING -> TdsBadgeTone.NEUTRAL
    }
    TdsListRow(
        border = border,
        verticalPadding = TdsListRowVerticalPadding.SMALL,
        contents = {
            TdsParagraph(
                text = label,
                typography = TdsTypographyToken.T6,
                color = TdsColors.grey900
            )
        },
        right = {
            TdsBadge(
                text = status.label,
                tone = tone,
                size = TdsBadgeSize.XSMALL
            )
        }
    )
}

internal fun engineBadgeTone(engine: TranslationEngine): TdsBadgeTone = when (engine) {
    TranslationEngine.SOLAR -> TdsBadgeTone.PRIMARY
    TranslationEngine.ON_DEVICE -> TdsBadgeTone.WARNING
    TranslationEngine.PHRASEBOOK -> TdsBadgeTone.SUCCESS
}
