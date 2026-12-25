package com.onetouch.translator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonVariant
import com.onetouch.translator.ui.theme.TdsCard
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsFilterChip
import com.onetouch.translator.ui.theme.TdsRadius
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
            "Upstage Solar (${solarModel.shortBadge}) 우선 호출 · 실패 시 ML Kit 자동 폴백"
        decision.primaryEngine == TranslationEngine.SOLAR ->
            "온라인 전용 (Upstage Solar · ${solarModel.shortBadge})"
        else ->
            "온디바이스 ML Kit 오프라인 번역"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TdsColors.white,
        contentColor = TdsColors.grey900
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            SheetHeader(title = "텍스트 직접 입력 번역", onDismiss = onDismiss)
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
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
            Text(
                text = engineHint,
                color = TdsColors.grey500,
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(14.dp))
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
                placeholder = {
                    Text(text = "${direction.sourceKoreanName} 문장을 입력해 주세요")
                },
                colors = tdsTextFieldColors(),
                shape = RoundedCornerShape(TdsRadius.md),
                maxLines = 5
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (inputText.isNotEmpty()) {
                    TdsButton(
                        text = "지우기",
                        onClick = { inputText = "" },
                        size = TdsButtonSize.LARGE,
                        variant = TdsButtonVariant.WEAK_NEUTRAL
                    )
                }
                TdsButton(
                    text = "바로 번역하기",
                    onClick = {
                        val trimmed = inputText.trim()
                        if (trimmed.isNotEmpty()) {
                            onDismiss()
                            onTranslate(trimmed)
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    size = TdsButtonSize.LARGE,
                    variant = TdsButtonVariant.FILL_PRIMARY,
                    modifier = Modifier.weight(1f)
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
    val phrases = remember(selectedCategory) { TravelPhrasebook.phrasesFor(selectedCategory) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TdsColors.white,
        contentColor = TdsColors.grey900
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                SheetHeader(title = "오프라인 여행 회화집", onDismiss = onDismiss)
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "인터넷·모델·API 키 없이 바로 큰 베트남어 카드로 보여드릴 수 있어요.",
                color = TdsColors.grey500,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(PhraseCategory.entries) { category ->
                    TdsFilterChip(
                        label = category.title,
                        selected = category == selectedCategory,
                        tone = TdsBadgeTone.PRIMARY,
                        onClick = { selectedCategory = category }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(phrases, key = { it.id }) { phrase ->
                    TdsCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = TdsColors.grey50,
                        borderColor = TdsColors.grey200,
                        cornerRadius = TdsRadius.lg,
                        contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                        onClick = {
                            onDismiss()
                            onSelectPhrase(phrase)
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = phrase.korean,
                                    color = TdsColors.grey700,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = phrase.vietnamese,
                                    color = TdsColors.grey900,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "[발음] ${phrase.pronunciation}",
                                    color = TdsColors.green600,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            IconButton(onClick = { onSpeakPhrase(phrase) }) {
                                Icon(
                                    imageVector = VolumeUpVector,
                                    contentDescription = "음성 듣기",
                                    tint = TdsColors.blue500,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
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
        contentColor = TdsColors.grey900
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "최근 번역 기록 (${entries.size}/30)",
                    color = TdsColors.grey900,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text(
                                text = "전체 삭제",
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
                        .padding(vertical = 48.dp, horizontal = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "아직 저장된 번역 기록이 없어요.",
                        color = TdsColors.grey500,
                        fontSize = 15.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        TdsCard(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = TdsColors.grey50,
                            borderColor = TdsColors.grey200,
                            cornerRadius = TdsRadius.lg,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            onClick = {
                                onDismiss()
                                onShowEntry(entry)
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TdsBadge(
                                        text = entry.direction.shortLabel,
                                        tone = TdsBadgeTone.PRIMARY
                                    )
                                    TdsBadge(
                                        text = entry.engine.badgeLabel,
                                        tone = engineBadgeTone(entry.engine)
                                    )
                                }
                                Text(
                                    text = dateFormat.format(Date(entry.timestampMillis)),
                                    color = TdsColors.grey500,
                                    fontSize = 11.sp
                                )
                            }

                            Text(
                                text = entry.targetText,
                                color = TdsColors.grey900,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (entry.sourceText.isNotBlank()) {
                                Text(
                                    text = entry.sourceText,
                                    color = TdsColors.grey700,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { onSpeakEntry(entry) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = VolumeUpVector,
                                        contentDescription = "듣기",
                                        tint = TdsColors.blue500,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = "듣기", color = TdsColors.blue600, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }

                                TextButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(entry.targetText))
                                        copiedId = entry.id
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (copiedId == entry.id) CheckVector else CopyVector,
                                        contentDescription = "복사",
                                        tint = if (copiedId == entry.id) TdsColors.green600 else TdsColors.grey600,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (copiedId == entry.id) "복사됨" else "복사",
                                        color = if (copiedId == entry.id) TdsColors.green600 else TdsColors.grey700,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                IconButton(
                                    onClick = { onDeleteEntry(entry.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = DeleteVector,
                                        contentDescription = "삭제",
                                        tint = TdsColors.red600,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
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
        contentColor = TdsColors.grey900
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SheetHeader(title = "통역 · AI 모델 설정", onDismiss = onDismiss)

            // Engine role summary card clearly separating the 3 engines.
            SettingsSectionCard(title = "AI 엔진 역할 한눈에 보기") {
                EngineRoleRow(
                    badge = "Upstage Solar (온라인 번역)",
                    tone = TdsBadgeTone.PRIMARY,
                    description = "UPSTAGE_API_KEY 사용 · 번역 탭 음성/텍스트 번역 및 상품·메뉴 문구 재번역 (실패 시 ML Kit 폴백)"
                )
                HorizontalDivider(color = TdsColors.grey200)
                EngineRoleRow(
                    badge = "Gemma 4 (온디바이스 VLM)",
                    tone = TdsBadgeTone.SUCCESS,
                    description = "API 키·인터넷 없이 단독 동작 · 상품 사진 번역 기본 엔진 및 메뉴판 크롭 분석"
                )
                HorizontalDivider(color = TdsColors.grey200)
                EngineRoleRow(
                    badge = "Gemini Vision (온라인 메뉴 이미지 파싱 · 선택)",
                    tone = TdsBadgeTone.WARNING,
                    description = "선택 사항(GEMINI_API_KEY) · 메뉴판 전체 한 번에 파싱 시 사용 (없어도 Gemma 4 온디바이스만으로 사진 분석 가능)"
                )
            }

            // 1. Upstage Solar API Key (Online Text/Voice Translation)
            SettingsSectionCard(title = "Upstage Solar (온라인 번역 · UPSTAGE_API_KEY)") {
                val keySourceNote = when {
                    settings.customApiKey.isNotBlank() ->
                        "현재 적용됨 (앱 저장): ${HybridModeRouter.maskApiKey(effectiveKey)}"
                    hasBuildConfigKey ->
                        "현재 적용됨 (빌드 기본값): ${HybridModeRouter.maskApiKey(effectiveKey)}"
                    else -> "미설정 (오프라인·회화집 모드는 키 없이 사용 가능해요)"
                }
                Text(
                    text = keySourceNote,
                    color = if (effectiveKey.isNotBlank()) TdsColors.green600 else TdsColors.orange600,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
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
                                text = if (showKeyText) "숨김" else "보기",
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
                        text = "Upstage 키 저장",
                        onClick = {
                            if (apiKeyDraft.isNotBlank()) {
                                onSaveApiKey(apiKeyDraft)
                                apiKeyDraft = ""
                            }
                        },
                        enabled = apiKeyDraft.isNotBlank(),
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.FILL_PRIMARY,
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
                            variant = TdsButtonVariant.WEAK_DANGER
                        )
                    }
                }
            }

            // 2. Translation Mode
            SettingsSectionCard(title = "번역 엔진 모드 (음성 · 텍스트)") {
                TranslationMode.entries.forEach { mode ->
                    val selected = settings.translationMode == mode
                    SelectableOptionRow(
                        title = mode.label,
                        description = mode.description,
                        selected = selected,
                        onClick = { onSelectMode(mode) }
                    )
                }
            }

            // 3. Upstage Solar Model Selector
            SettingsSectionCard(title = "Upstage Solar 모델 선택") {
                SolarModel.entries.forEach { model ->
                    val selected = settings.solarModel == model
                    SelectableOptionRow(
                        title = model.label,
                        description = "${model.modelId} · ${model.description}",
                        selected = selected,
                        onClick = { onSelectSolarModel(model) }
                    )
                }
            }

            // 4. On-device VLM (Gemma 4 E4B · LiteRT-LM)
            SettingsSectionCard(title = "Gemma 4 (온디바이스 VLM · LiteRT-LM)") {
                val partialMb = partialGemmaBytes / (1024L * 1024L)
                val (gemmaStatusText, gemmaStatusColor) = when (gemmaState) {
                    GemmaModelLoadState.NotInstalled -> {
                        if (partialMb > 0L) {
                            "미설치 · 이어받기 가능 (${partialMb} MB 보관 중 / 전체 약 3,325 MB)" to TdsColors.blue600
                        } else {
                            "미설치 (API 키·인터넷 없이 상품·메뉴 사진 분석 가능, 약 3.5GB)" to TdsColors.orange600
                        }
                    }
                    is GemmaModelLoadState.Downloading -> {
                        val dlMb = gemmaState.downloadedBytes / (1024 * 1024)
                        val totalMb = (gemmaState.totalBytes / (1024 * 1024)).coerceAtLeast(1L)
                        "다운로드 중 ${gemmaState.progressPercent}% ($dlMb / $totalMb MB)" to TdsColors.blue600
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
                        (if (gemmaState.tryingGpu) "GPU 백엔드 로드 중..." else "CPU 폴백 로드 중...") to TdsColors.blue600
                    is GemmaModelLoadState.Ready ->
                        "준비 완료 (${gemmaState.backend.badgeLabel})" to TdsColors.green600
                    is GemmaModelLoadState.Inferring ->
                        "이미지 분석 중 (${gemmaState.backend.badgeLabel})..." to TdsColors.blue600
                    is GemmaModelLoadState.Error ->
                        "오류: ${gemmaState.message}" to TdsColors.red600
                }

                Text(
                    text = gemmaStatusText,
                    color = gemmaStatusColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )

                when (gemmaState) {
                    is GemmaModelLoadState.Downloading -> {
                        LinearProgressIndicator(
                            progress = { gemmaState.progressFraction },
                            color = TdsColors.blue500,
                            trackColor = TdsColors.grey200,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(TdsRadius.pill))
                        )
                        TdsButton(
                            text = "다운로드 일시정지 (이어받기 보존)",
                            onClick = onCancelGemmaDownload,
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.WEAK_WARNING,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is GemmaModelLoadState.Importing -> {
                        if (gemmaState.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { gemmaState.progressFraction },
                                color = TdsColors.blue500,
                                trackColor = TdsColors.grey200,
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
                                Text(
                                    text = "대용량 모델 파일을 처리하고 있어요. 잠시만 기다려 주세요.",
                                    color = TdsColors.grey600,
                                    fontSize = 12.sp
                                )
                            }
                        }
                        TdsButton(
                            text = "작업 취소",
                            onClick = onCancelGemmaDownload,
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.WEAK_WARNING,
                            modifier = Modifier.fillMaxWidth()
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
                            Text(
                                text = "잠시만 기다려 주세요.",
                                color = TdsColors.grey600,
                                fontSize = 12.sp
                            )
                        }
                    }

                    is GemmaModelLoadState.Ready -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TdsButton(
                                text = "메모리 해제",
                                onClick = onUnloadGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                                modifier = Modifier.weight(1f)
                            )
                            TdsButton(
                                text = "모델 삭제",
                                onClick = onDeleteGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                variant = TdsButtonVariant.WEAK_DANGER,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        TdsButton(
                            text = "Download 폴더에 영구 백업 (앱 삭제 대비)",
                            onClick = onBackupGemmaModel,
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.WEAK_PRIMARY,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is GemmaModelLoadState.InstalledIdle -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TdsButton(
                                text = "메모리에 미리 로드",
                                onClick = onPreloadGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                variant = TdsButtonVariant.FILL_SUCCESS,
                                modifier = Modifier.weight(1.25f)
                            )
                            TdsButton(
                                text = "삭제",
                                onClick = onDeleteGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                variant = TdsButtonVariant.WEAK_DANGER,
                                modifier = Modifier.weight(0.75f)
                            )
                        }
                        TdsButton(
                            text = "Download 폴더에 영구 백업 (앱 삭제 대비)",
                            onClick = onBackupGemmaModel,
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.WEAK_PRIMARY,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    else -> {
                        if (recoverableGemmaModel != null) {
                            val recMb = recoverableGemmaModel.sizeBytes / (1024L * 1024L)
                            TdsButton(
                                text = "다운로드 폴더의 기존 모델 바로 연결 (${recMb}MB)",
                                onClick = onRestoreRecoverableGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                variant = TdsButtonVariant.FILL_PRIMARY,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        val downloadBtnLabel = when {
                            partialMb > 0L -> "Gemma 4 E4B 이어받기 (${partialMb}MB부터)"
                            isWifi -> "Wi-Fi에서 Gemma 4 E4B 다운로드"
                            else -> "Gemma 4 E4B 다운로드 (Wi-Fi 권장)"
                        }

                        TdsButton(
                            text = downloadBtnLabel,
                            onClick = onDownloadGemmaModel,
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.FILL_SUCCESS,
                            leadingIcon = DownloadVector,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TdsButton(
                            text = "기기 파일에서 불러오기 (.litertlm)",
                            onClick = onImportGemmaModel,
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.WEAK_PRIMARY,
                            modifier = Modifier.fillMaxWidth()
                        )
                        TdsButton(
                            text = "브라우저로 다운로드 (Download 폴더 저장)",
                            onClick = {
                                SystemSettingsNavigator.openBrowserUrl(
                                    context,
                                    GemmaModelFileManager.GEMMA_4_E4B_DOWNLOAD_URL
                                )
                            },
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (gemmaState is GemmaModelLoadState.Error && (gemmaState.hasModelFile || partialMb > 0L)) {
                            TdsButton(
                                text = "임시/손상된 모델 파일 초기화",
                                onClick = onDeleteGemmaModel,
                                size = TdsButtonSize.MEDIUM,
                                variant = TdsButtonVariant.WEAK_DANGER,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                Text(
                    text = "• 브라우저나 이전 파일로 받은 모델은 '기기 파일에서 불러오기 → 다운로드(Download)'에서 선택하면 인터넷 없이 바로 등록돼요.\n• 설치 후 'Download 폴더에 영구 백업'을 해두면 앱을 삭제 후 재설치해도 다시 내려받을 필요가 없어요.",
                    color = TdsColors.grey500,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }

            // 5. Gemini Vision API Key (Online Menu Image Parsing & Product Cloud Fallback only)
            SettingsSectionCard(title = "Gemini Vision (온라인 전체 메뉴 파싱 · 선택)") {
                val geminiSourceNote = when {
                    settings.geminiApiKey.isNotBlank() ->
                        "현재 적용됨 (앱 저장): ${HybridModeRouter.maskApiKey(effectiveGeminiKey)}"
                    hasBuildConfigGeminiKey ->
                        "현재 적용됨 (빌드 기본값): ${HybridModeRouter.maskApiKey(effectiveGeminiKey)}"
                    else -> "미설정 (필수 아님 · API 키 없이 Gemma 4 온디바이스만으로 상품·메뉴 사진 분석 가능)"
                }
                Text(
                    text = geminiSourceNote,
                    color = if (effectiveGeminiKey.isNotBlank()) TdsColors.green600 else TdsColors.orange600,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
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
                                text = if (showGeminiKeyText) "숨김" else "보기",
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
                        text = "Gemini 키 저장",
                        onClick = {
                            if (geminiKeyDraft.isNotBlank()) {
                                onSaveGeminiApiKey(geminiKeyDraft)
                                geminiKeyDraft = ""
                            }
                        },
                        enabled = geminiKeyDraft.isNotBlank(),
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.WEAK_PRIMARY,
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
                            variant = TdsButtonVariant.WEAK_DANGER
                        )
                    }
                }
            }

            // 6. VND -> KRW Offline Exchange Rate
            SettingsSectionCard(title = "메뉴 계산서 환율 (1,000 VND → KRW)") {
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
                        label = { Text("1,000동 당 원화") },
                        colors = tdsTextFieldColors(focusedBorderColor = TdsColors.green500),
                        shape = RoundedCornerShape(TdsRadius.md),
                        modifier = Modifier.weight(1f)
                    )
                    TdsButton(
                        text = "적용",
                        onClick = {
                            exchangeRateDraft.toDoubleOrNull()?.let { onSetExchangeRate(it) }
                        },
                        size = TdsButtonSize.LARGE,
                        variant = TdsButtonVariant.FILL_SUCCESS
                    )
                }
                Text(
                    text = "현재 1,000 VND ≈ ${settings.krwPer1000Vnd.roundToInt()}원 (오프라인 계산서에도 적용돼요)",
                    color = TdsColors.grey500,
                    fontSize = 11.sp
                )
            }

            // 7. ML Kit Offline Translation Models
            SettingsSectionCard(title = "온디바이스 번역 모델 (ML Kit · KO ↔ VI)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val (statusText, statusColor) = when (modelState) {
                        MlKitModelState.Checking -> "상태를 확인하고 있어요..." to TdsColors.grey500
                        MlKitModelState.NotDownloaded -> "미다운로드 (Wi-Fi에서 미리 받아두세요)" to TdsColors.orange600
                        is MlKitModelState.Downloading ->
                            (if (modelState.wifiOnly) "Wi-Fi에서 다운로드 중..." else "다운로드 중...") to TdsColors.blue600
                        MlKitModelState.Ready -> "준비 완료 (오프라인 즉시 번역 가능)" to TdsColors.green600
                        is MlKitModelState.Error -> "오류가 발생했어요" to TdsColors.red600
                    }
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRefreshStatuses) {
                        Text(
                            text = "새로고침",
                            color = TdsColors.blue600,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                when (modelState) {
                    is MlKitModelState.Downloading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(TdsRadius.sm))
                                .background(TdsColors.white)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = TdsColors.blue500
                            )
                            Text(
                                text = "한국어↔베트남어 모델을 내려받고 있어요. 약 1~3분 걸려요.",
                                color = TdsColors.grey700,
                                fontSize = 12.sp
                            )
                        }
                    }

                    MlKitModelState.Ready -> {
                        TdsButton(
                            text = "다운로드된 모델 삭제",
                            onClick = onDeleteModels,
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.WEAK_DANGER,
                            leadingIcon = DeleteVector,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    else -> {
                        if (modelState is MlKitModelState.Error) {
                            Text(
                                text = modelState.message,
                                color = TdsColors.red600,
                                fontSize = 12.sp
                            )
                        }
                        TdsButton(
                            text = "Wi-Fi에서 미리 다운로드",
                            onClick = { onDownloadModels(true) },
                            size = TdsButtonSize.MEDIUM,
                            variant = TdsButtonVariant.FILL_SUCCESS,
                            leadingIcon = DownloadVector,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!isWifi && isOnline) {
                            TdsButton(
                                text = "모바일 데이터로 다운로드",
                                onClick = { onDownloadModels(false) },
                                size = TdsButtonSize.MEDIUM,
                                variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }

            // 8. Offline TTS & STT Voice Packs
            SettingsSectionCard(title = "오프라인 음성(TTS) / 음성인식(STT) 팩") {
                VoiceStatusRow(label = "베트남어 TTS", status = ttsReadiness.vietnamese)
                VoiceStatusRow(label = "한국어 TTS", status = ttsReadiness.korean)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TdsButton(
                        text = "TTS 설정 열기",
                        onClick = { SystemSettingsNavigator.openTtsSettings(context) },
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.WEAK_PRIMARY,
                        modifier = Modifier.weight(1f)
                    )
                    TdsButton(
                        text = "오프라인 음성팩",
                        onClick = { SystemSettingsNavigator.openOfflineSpeechSettings(context) },
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 9. Convenience toggles & TTS Speed
            SettingsSectionCard(title = "사용 편의 설정") {
                SettingToggleRow(
                    title = "번역 탭 실행 시 0클릭 자동 녹음",
                    description = "번역 탭으로 앱을 열면 바로 듣기를 시작해요",
                    checked = settings.autoRecordOnLaunch,
                    onCheckedChange = onToggleAutoRecord
                )

                HorizontalDivider(color = TdsColors.grey200)

                SettingToggleRow(
                    title = "번역 후 자동 음성 출력",
                    description = "꺼두면 '음성 듣기'를 누를 때만 재생해요",
                    checked = settings.autoPlayTts,
                    onCheckedChange = onToggleAutoPlayTts
                )

                HorizontalDivider(color = TdsColors.grey200)

                Text(
                    text = "TTS 읽기 속도",
                    color = TdsColors.grey900,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TtsSpeechRate.entries.forEach { rate ->
                        val selected = settings.ttsSpeechRate == rate
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(TdsRadius.sm))
                                .background(if (selected) TdsColors.blue500 else TdsColors.white)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) TdsColors.blue500 else TdsColors.grey200,
                                    shape = RoundedCornerShape(TdsRadius.sm)
                                )
                                .clickable { onSelectTtsRate(rate) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = rate.label.substringBefore(" "),
                                color = if (selected) TdsColors.white else TdsColors.grey700,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EngineRoleRow(
    badge: String,
    tone: TdsBadgeTone,
    description: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TdsBadge(text = badge, tone = tone)
        Text(
            text = description,
            color = TdsColors.grey700,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun SelectableOptionRow(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(TdsRadius.md))
            .background(if (selected) TdsColors.blue50 else TdsColors.white)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) TdsColors.blue500 else TdsColors.grey200,
                shape = RoundedCornerShape(TdsRadius.md)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (selected) TdsColors.blue700 else TdsColors.grey900,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                color = TdsColors.grey600,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        if (selected) {
            Icon(
                imageVector = CheckVector,
                contentDescription = "선택됨",
                tint = TdsColors.blue500,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TdsColors.grey900,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = description,
                color = TdsColors.grey500,
                fontSize = 12.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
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
}

@Composable
private fun SheetHeader(title: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = TdsColors.grey900,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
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
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = TdsColors.grey50,
        borderColor = TdsColors.grey200,
        cornerRadius = TdsRadius.lg,
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            color = TdsColors.grey900,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@Composable
private fun VoiceStatusRow(label: String, status: VoicePackStatus) {
    val color = when (status) {
        VoicePackStatus.READY_OFFLINE -> TdsColors.green600
        VoicePackStatus.ONLINE_OR_DEFAULT -> TdsColors.orange600
        VoicePackStatus.MISSING -> TdsColors.red600
        VoicePackStatus.CHECKING -> TdsColors.grey500
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = TdsColors.grey900, fontSize = 13.sp)
        Text(text = status.label, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

internal fun engineBadgeTone(engine: TranslationEngine): TdsBadgeTone = when (engine) {
    TranslationEngine.SOLAR -> TdsBadgeTone.PRIMARY
    TranslationEngine.ON_DEVICE -> TdsBadgeTone.WARNING
    TranslationEngine.PHRASEBOOK -> TdsBadgeTone.SUCCESS
}
