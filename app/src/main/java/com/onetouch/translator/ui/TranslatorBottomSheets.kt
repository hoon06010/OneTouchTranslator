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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.text.input.KeyboardType
import com.onetouch.translator.vision.GemmaModelLoadState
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
            "${solarModel.shortBadge} 우선 호출 (실패 시 온디바이스 자동 폴백)"
        decision.primaryEngine == TranslationEngine.SOLAR ->
            "온라인 전용 (${solarModel.shortBadge})"
        else ->
            "온디바이스 ML Kit 오프라인 번역"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDark,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            SheetHeader(title = "텍스트 직접 입력 번역", onDismiss = onDismiss)
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(SurfaceHighlight)
                        .clickable(onClick = onToggleDirection)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = direction.fullLabel,
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = SwapHorizVector,
                        contentDescription = "방향 전환",
                        tint = AccentBlue,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Text(
                    text = if (decision.primaryEngine == TranslationEngine.SOLAR) solarModel.shortBadge else "온디바이스",
                    color = if (decision.primaryEngine == TranslationEngine.SOLAR) AccentBlue else AccentAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = engineHint,
                color = TextMuted,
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
                    Text(
                        text = "${direction.sourceKoreanName} 문장을 입력하세요",
                        color = TextMuted
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentBlue,
                    unfocusedBorderColor = SurfaceHighlight,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    cursorColor = AccentBlue,
                    focusedContainerColor = BgDark,
                    unfocusedContainerColor = BgDark
                ),
                shape = RoundedCornerShape(14.dp),
                maxLines = 5
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (inputText.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { inputText = "" },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text(text = "지우기", color = TextSecondary)
                    }
                }
                Button(
                    onClick = {
                        val trimmed = inputText.trim()
                        if (trimmed.isNotEmpty()) {
                            onDismiss()
                            onTranslate(trimmed)
                        }
                    },
                    enabled = inputText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = BgDark
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Text(
                        text = "즉시 번역하기",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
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
        containerColor = SurfaceDark,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                SheetHeader(title = "오프라인 여행 회화집", onDismiss = onDismiss)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "인터넷·모델·API 키 없이 탭하면 큰 베트남어 카드 표시 (원할 때 음성 듣기)",
                color = TextMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(PhraseCategory.entries) { category ->
                    val selected = category == selectedCategory
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) AccentGreen else BgDark)
                            .border(
                                width = 1.dp,
                                color = if (selected) AccentGreen else SurfaceHighlight,
                                shape = RoundedCornerShape(999.dp)
                            )
                            .clickable { selectedCategory = category }
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = category.title,
                            color = if (selected) BgDark else TextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(phrases, key = { it.id }) { phrase ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(BgDark)
                            .border(1.dp, SurfaceHighlight, RoundedCornerShape(14.dp))
                            .clickable {
                                onDismiss()
                                onSelectPhrase(phrase)
                            }
                            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = phrase.korean,
                                color = TextSecondary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = phrase.vietnamese,
                                color = TextPrimary,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "[발음] ${phrase.pronunciation}",
                                color = AccentGreen,
                                fontSize = 12.sp
                            )
                        }
                        IconButton(onClick = { onSpeakPhrase(phrase) }) {
                            Icon(
                                imageVector = VolumeUpVector,
                                contentDescription = "음성 듣기",
                                tint = AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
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
        containerColor = SurfaceDark,
        contentColor = TextPrimary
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
                    color = TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entries.isNotEmpty()) {
                        TextButton(onClick = onClearAll) {
                            Text(text = "전체 삭제", color = AccentRed, fontSize = 13.sp)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = CloseVector,
                            contentDescription = "닫기",
                            tint = TextSecondary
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
                        text = "아직 저장된 번역 기록이 없습니다.",
                        color = TextMuted,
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(BgDark)
                                .border(1.dp, SurfaceHighlight, RoundedCornerShape(14.dp))
                                .clickable {
                                    onDismiss()
                                    onShowEntry(entry)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MiniBadge(
                                        text = entry.direction.shortLabel,
                                        color = AccentBlue
                                    )
                                    MiniBadge(
                                        text = entry.engine.badgeLabel,
                                        color = engineAccentColor(entry.engine)
                                    )
                                }
                                Text(
                                    text = dateFormat.format(Date(entry.timestampMillis)),
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = entry.targetText,
                                color = TextPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (entry.sourceText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = entry.sourceText,
                                    color = TextSecondary,
                                    fontSize = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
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
                                        tint = AccentBlue,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = "듣기", color = AccentBlue, fontSize = 12.sp)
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
                                        tint = if (copiedId == entry.id) AccentGreen else TextSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (copiedId == entry.id) "복사됨" else "복사",
                                        color = if (copiedId == entry.id) AccentGreen else TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }

                                IconButton(
                                    onClick = { onDeleteEntry(entry.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = DeleteVector,
                                        contentDescription = "삭제",
                                        tint = AccentRed.copy(alpha = 0.85f),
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
    ttsReadiness: TtsReadiness,
    onSaveApiKey: (String) -> Unit,
    onClearApiKey: () -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onClearGeminiApiKey: () -> Unit,
    onSetExchangeRate: (Double) -> Unit,
    onDownloadGemmaModel: () -> Unit,
    onCancelGemmaDownload: () -> Unit,
    onImportGemmaModel: () -> Unit,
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
        containerColor = SurfaceDark,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            SheetHeader(title = "통역 · AI 모델 설정", onDismiss = onDismiss)

            // 0-1. On-device VLM (Gemma 4 E4B · LiteRT-LM)
            SettingsSectionCard(title = "온디바이스 VLM (Gemma 4 E4B · LiteRT-LM)") {
                val (gemmaStatusText, gemmaStatusColor) = when (gemmaState) {
                    GemmaModelLoadState.NotInstalled ->
                        "미설치 (오프라인 상품 번역 · 메뉴 크롭 추출용, 약 3.7GB)" to AccentAmber
                    is GemmaModelLoadState.Downloading -> {
                        val dlMb = gemmaState.downloadedBytes / (1024 * 1024)
                        val totalMb = (gemmaState.totalBytes / (1024 * 1024)).coerceAtLeast(1L)
                        "다운로드 중 ${gemmaState.progressPercent}% ($dlMb / $totalMb MB)" to AccentBlue
                    }
                    GemmaModelLoadState.Importing ->
                        "기기 모델 파일 복사 중..." to AccentBlue
                    is GemmaModelLoadState.InstalledIdle ->
                        "설치됨 (${gemmaState.sizeBytes / (1024 * 1024)} MB · 메모리 대기)" to AccentGreen
                    is GemmaModelLoadState.Loading ->
                        (if (gemmaState.tryingGpu) "GPU 백엔드 로드 중..." else "CPU 폴백 로드 중...") to AccentBlue
                    is GemmaModelLoadState.Ready ->
                        "준비 완료 (${gemmaState.backend.badgeLabel})" to AccentGreen
                    is GemmaModelLoadState.Inferring ->
                        "이미지 추론 중 (${gemmaState.backend.badgeLabel})..." to AccentBlue
                    is GemmaModelLoadState.Error ->
                        "오류: ${gemmaState.message}" to AccentRed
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
                            color = AccentBlue,
                            trackColor = BgDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        OutlinedButton(
                            onClick = onCancelGemmaDownload,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(text = "다운로드 일시중지/취소", color = AccentAmber, fontSize = 13.sp)
                        }
                    }

                    GemmaModelLoadState.Importing,
                    is GemmaModelLoadState.Loading,
                    is GemmaModelLoadState.Inferring -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = AccentBlue
                            )
                            Text(
                                text = "잠시만 기다려 주세요 (앱 종료 시 중단될 수 있음)",
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    is GemmaModelLoadState.Ready -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onUnloadGemmaModel,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = "메모리 해제", color = TextSecondary, fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = onDeleteGemmaModel,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(text = "모델 삭제", color = AccentRed, fontSize = 13.sp)
                            }
                        }
                    }

                    is GemmaModelLoadState.InstalledIdle -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onPreloadGemmaModel,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentGreen,
                                    contentColor = BgDark
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1.2f)
                            ) {
                                Text(text = "메모리에 미리 로드", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = onDeleteGemmaModel,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(0.8f)
                            ) {
                                Text(text = "삭제", color = AccentRed, fontSize = 13.sp)
                            }
                        }
                    }

                    else -> {
                        Button(
                            onClick = onDownloadGemmaModel,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentGreen,
                                contentColor = BgDark
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(imageVector = DownloadVector, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isWifi) "Wi-Fi에서 Gemma 4 E4B 다운로드" else "Gemma 4 E4B 다운로드 (Wi-Fi 권장)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        OutlinedButton(
                            onClick = onImportGemmaModel,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "기기 파일에서 불러오기 (.litertlm)",
                                color = AccentBlue,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (gemmaState is GemmaModelLoadState.Error && gemmaState.hasModelFile) {
                            OutlinedButton(
                                onClick = onDeleteGemmaModel,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(text = "손상된 모델 파일 삭제", color = AccentRed, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Text(
                    text = "GPU(OpenCL) Delegate 우선 실행 후 실패 시 CPU로 자동 폴백합니다. (모델은 APK에 포함되지 않고 기기에 별도 보관)",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            // 0-2. Gemini 2.5 Flash API Key (Online Menu Parsing)
            SettingsSectionCard(title = "Gemini 2.5 Flash API 키 (메뉴판 온라인 파싱)") {
                val geminiSourceNote = when {
                    settings.geminiApiKey.isNotBlank() ->
                        "현재 적용됨 (인앱 저장): ${HybridModeRouter.maskApiKey(effectiveGeminiKey)}"
                    hasBuildConfigGeminiKey ->
                        "현재 적용됨 (빌드 기본값): ${HybridModeRouter.maskApiKey(effectiveGeminiKey)}"
                    else -> "현재 미설정 (오프라인에서는 Gemma 4 크롭 모드 사용 가능)"
                }
                Text(
                    text = geminiSourceNote,
                    color = if (effectiveGeminiKey.isNotBlank()) AccentGreen else AccentAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = geminiKeyDraft,
                    onValueChange = { geminiKeyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(text = "AIza... Gemini API 키 입력", color = TextMuted) },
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
                                color = AccentBlue,
                                fontSize = 12.sp
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = SurfaceHighlight,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = BgDark,
                        unfocusedContainerColor = BgDark
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (geminiKeyDraft.isNotBlank()) {
                                onSaveGeminiApiKey(geminiKeyDraft)
                                geminiKeyDraft = ""
                            }
                        },
                        enabled = geminiKeyDraft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentBlue,
                            contentColor = BgDark
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(text = "Gemini 키 저장", fontWeight = FontWeight.Bold)
                    }
                    if (settings.geminiApiKey.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                onClearGeminiApiKey()
                                geminiKeyDraft = ""
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(text = "삭제", color = AccentRed)
                        }
                    }
                }
            }

            // 0-3. VND -> KRW Offline Exchange Rate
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
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AccentGreen,
                            unfocusedBorderColor = SurfaceHighlight,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = BgDark,
                            unfocusedContainerColor = BgDark
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            exchangeRateDraft.toDoubleOrNull()?.let { onSetExchangeRate(it) }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentGreen,
                            contentColor = BgDark
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(text = "적용", fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    text = "현재: 1,000 VND ≈ ${settings.krwPer1000Vnd.roundToInt()}원 (오프라인 계산서에서도 적용)",
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }

            // 1. Translation Mode
            SettingsSectionCard(title = "음성 번역 엔진 모드") {
                TranslationMode.entries.forEach { mode ->
                    val selected = settings.translationMode == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) AccentBlue.copy(alpha = 0.14f) else BgDark)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) AccentBlue else SurfaceHighlight,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectMode(mode) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.label,
                                color = if (selected) AccentBlue else TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = mode.description,
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = CheckVector,
                                contentDescription = "선택됨",
                                tint = AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 1-2. Upstage Solar Model Selector
            SettingsSectionCard(title = "Upstage Solar 모델 선택") {
                SolarModel.entries.forEach { model ->
                    val selected = settings.solarModel == model
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) AccentBlue.copy(alpha = 0.14f) else BgDark)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) AccentBlue else SurfaceHighlight,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectSolarModel(model) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = model.label,
                                color = if (selected) AccentBlue else TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${model.modelId} · ${model.description}",
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = CheckVector,
                                contentDescription = "선택됨",
                                tint = AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 2. ML Kit Offline Translation Models
            SettingsSectionCard(title = "온디바이스 번역 모델 (ML Kit · KO ↔ VI)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val (statusText, statusColor) = when (modelState) {
                        MlKitModelState.Checking -> "상태 확인 중..." to TextMuted
                        MlKitModelState.NotDownloaded -> "미다운로드 (Wi-Fi에서 미리 받아두세요)" to AccentAmber
                        is MlKitModelState.Downloading ->
                            (if (modelState.wifiOnly) "Wi-Fi에서 다운로드 중..." else "다운로드 중...") to AccentBlue
                        MlKitModelState.Ready -> "준비 완료 (오프라인 즉시 번역 가능)" to AccentGreen
                        is MlKitModelState.Error -> "오류 발생" to AccentRed
                    }
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRefreshStatuses) {
                        Text(text = "새로고침", color = AccentBlue, fontSize = 12.sp)
                    }
                }

                when (modelState) {
                    is MlKitModelState.Downloading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(BgDark)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = AccentBlue
                            )
                            Text(
                                text = "한국어↔베트남어 모델을 내려받는 중입니다. 약 1~3분 걸릴 수 있습니다.",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }

                    MlKitModelState.Ready -> {
                        OutlinedButton(
                            onClick = onDeleteModels,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = DeleteVector,
                                contentDescription = "모델 삭제",
                                tint = AccentRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "다운로드된 모델 삭제", color = AccentRed, fontSize = 14.sp)
                        }
                    }

                    else -> {
                        if (modelState is MlKitModelState.Error) {
                            Text(
                                text = modelState.message,
                                color = AccentRed,
                                fontSize = 12.sp
                            )
                        }
                        Button(
                            onClick = { onDownloadModels(true) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentGreen,
                                contentColor = BgDark
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = DownloadVector,
                                contentDescription = "Wi-Fi에서 미리 다운로드",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Wi-Fi에서 미리 다운로드",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!isWifi && isOnline) {
                            OutlinedButton(
                                onClick = { onDownloadModels(false) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "모바일 데이터로 다운로드",
                                    color = TextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }

            // 3. Offline TTS & STT Voice Packs
            SettingsSectionCard(title = "오프라인 음성(TTS) / 음성인식(STT) 팩") {
                VoiceStatusRow(label = "베트남어 TTS", status = ttsReadiness.vietnamese)
                VoiceStatusRow(label = "한국어 TTS", status = ttsReadiness.korean)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { SystemSettingsNavigator.openTtsSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Text(text = "TTS 설정 열기", color = AccentBlue, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { SystemSettingsNavigator.openOfflineSpeechSettings(context) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Text(text = "오프라인 음성팩", color = AccentBlue, fontSize = 12.sp)
                    }
                }
            }

            // 4. Upstage Solar API Key
            SettingsSectionCard(title = "Upstage Solar API 키 (UPSTAGE_API_KEY)") {
                val keySourceNote = when {
                    settings.customApiKey.isNotBlank() ->
                        "현재 적용됨 (인앱 저장): ${HybridModeRouter.maskApiKey(effectiveKey)}"
                    hasBuildConfigKey ->
                        "현재 적용됨 (빌드 기본값): ${HybridModeRouter.maskApiKey(effectiveKey)}"
                    else -> "현재 미설정 (오프라인·회화집 모드는 키 없이 사용 가능)"
                }
                Text(
                    text = keySourceNote,
                    color = if (effectiveKey.isNotBlank()) AccentGreen else AccentAmber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = apiKeyDraft,
                    onValueChange = { apiKeyDraft = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(text = "up_... 새 API 키 입력", color = TextMuted) },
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
                                color = AccentBlue,
                                fontSize = 12.sp
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = SurfaceHighlight,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedContainerColor = BgDark,
                        unfocusedContainerColor = BgDark
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            if (apiKeyDraft.isNotBlank()) {
                                onSaveApiKey(apiKeyDraft)
                                apiKeyDraft = ""
                            }
                        },
                        enabled = apiKeyDraft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentBlue,
                            contentColor = BgDark
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(text = "키 저장", fontWeight = FontWeight.Bold)
                    }
                    if (settings.customApiKey.isNotBlank()) {
                        OutlinedButton(
                            onClick = {
                                onClearApiKey()
                                apiKeyDraft = ""
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(text = "삭제", color = AccentRed)
                        }
                    }
                }
            }

            // 5. Auto-record on launch & TTS Speed
            SettingsSectionCard(title = "사용 편의 설정") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "앱 실행 시 0클릭 자동 녹음",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "앱을 켜자마자 바로 듣기를 시작합니다",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = settings.autoRecordOnLaunch,
                        onCheckedChange = onToggleAutoRecord,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgDark,
                            checkedTrackColor = AccentGreen
                        )
                    )
                }

                HorizontalDivider(color = SurfaceHighlight)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "번역 후 자동 음성 출력",
                            color = TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "꺼두면 결과 화면에서 '음성 듣기'를 누를 때만 재생합니다",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = settings.autoPlayTts,
                        onCheckedChange = onToggleAutoPlayTts,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = BgDark,
                            checkedTrackColor = AccentGreen
                        )
                    )
                }

                HorizontalDivider(color = SurfaceHighlight)

                Text(
                    text = "TTS 읽기 속도",
                    color = TextPrimary,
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) AccentBlue else BgDark)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) AccentBlue else SurfaceHighlight,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectTtsRate(rate) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = rate.label.substringBefore(" "),
                                color = if (selected) BgDark else TextSecondary,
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
private fun SheetHeader(title: String, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
        IconButton(onClick = onDismiss) {
            Icon(
                imageVector = CloseVector,
                contentDescription = "닫기",
                tint = TextSecondary
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceHighlight.copy(alpha = 0.45f))
            .border(1.dp, SurfaceHighlight, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            color = AccentBlue,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@Composable
private fun VoiceStatusRow(label: String, status: VoicePackStatus) {
    val color = when (status) {
        VoicePackStatus.READY_OFFLINE -> AccentGreen
        VoicePackStatus.ONLINE_OR_DEFAULT -> AccentAmber
        VoicePackStatus.MISSING -> AccentRed
        VoicePackStatus.CHECKING -> TextMuted
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = TextPrimary, fontSize = 13.sp)
        Text(text = status.label, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun MiniBadge(text: String, color: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

internal fun engineAccentColor(engine: TranslationEngine): Color = when (engine) {
    TranslationEngine.SOLAR -> AccentBlue
    TranslationEngine.ON_DEVICE -> AccentAmber
    TranslationEngine.PHRASEBOOK -> AccentGreen
}
