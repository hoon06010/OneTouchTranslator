package com.onetouch.translator.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.onetouch.translator.ui.theme.TdsAssetIcon
import com.onetouch.translator.ui.theme.TdsAssetImage
import com.onetouch.translator.ui.theme.TdsAssetShape
import com.onetouch.translator.ui.theme.TdsAssetSize
import com.onetouch.translator.ui.theme.TdsAssetText
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeColor
import com.onetouch.translator.ui.theme.TdsBadgeSize
import com.onetouch.translator.ui.theme.TdsBadgeTone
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
import com.onetouch.translator.ui.theme.TdsListHeader
import com.onetouch.translator.ui.theme.TdsListRow
import com.onetouch.translator.ui.theme.TdsListRowBorder
import com.onetouch.translator.ui.theme.TdsListRowTexts
import com.onetouch.translator.ui.theme.TdsListRowVerticalPadding
import com.onetouch.translator.ui.theme.TdsParagraph
import com.onetouch.translator.ui.theme.TdsRadius
import com.onetouch.translator.ui.theme.TdsTop
import com.onetouch.translator.ui.theme.TdsTypographyToken
import com.onetouch.translator.vision.GemmaModelLoadState
import kotlinx.coroutines.delay

/**
 * Mode 1 UI: Offline-first Product Quick Translation with Gemma 4 E4B (`LiteRT-LM`).
 * Built with official Apps in Toss TDS `Top` + `ListHeader` + `ListRow` + `Border` + `BottomCTA`.
 */
@Composable
internal fun ProductTranslatorContent(
    state: ProductUiState,
    gemmaState: GemmaModelLoadState,
    isOnline: Boolean,
    hasGeminiApiKey: Boolean,
    onCaptureCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onRecrop: () -> Unit,
    onResetIdle: () -> Unit,
    onCloudFallback: () -> Unit,
    onSendToTranslator: (CrossTabTranslationDraft) -> Unit,
    onOpenModelSettings: () -> Unit
) {
    when (state) {
        is ProductUiState.Idle -> {
            ProductIdleContent(
                gemmaState = gemmaState,
                onCaptureCamera = onCaptureCamera,
                onPickGallery = onPickGallery,
                onOpenModelSettings = onOpenModelSettings
            )
        }

        is ProductUiState.Cropping -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(TdsColors.white),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = TdsColors.blue500)
            }
        }

        is ProductUiState.Analyzing -> {
            ProductAnalyzingContent(state = state)
        }

        is ProductUiState.Result -> {
            ProductResultContent(
                state = state,
                onRecrop = onRecrop,
                onCaptureCamera = onCaptureCamera,
                onPickGallery = onPickGallery,
                onSendToTranslator = onSendToTranslator,
                onResetIdle = onResetIdle
            )
        }

        is ProductUiState.Error -> {
            ProductErrorContent(
                state = state,
                isOnline = isOnline,
                hasGeminiApiKey = hasGeminiApiKey,
                onRecrop = onRecrop,
                onCaptureCamera = onCaptureCamera,
                onCloudFallback = onCloudFallback,
                onOpenModelSettings = onOpenModelSettings,
                onResetIdle = onResetIdle
            )
        }
    }
}

@Composable
private fun ProductIdleContent(
    gemmaState: GemmaModelLoadState,
    onCaptureCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onOpenModelSettings: () -> Unit
) {
    val gemmaBadge = remember(gemmaState) { resolveGemmaStatusBadge(gemmaState) }
    val needsModelSetup = gemmaState is GemmaModelLoadState.NotInstalled ||
        gemmaState is GemmaModelLoadState.Error

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            TdsTop(
                title = "베트남 상품 라벨을\n핵심만 빠르게 번역해요",
                titleTypography = TdsTypographyToken.T3,
                upperGap = 18.dp,
                lowerGap = 14.dp,
                upper = {
                    TdsAssetIcon(
                        icon = ProductBoxVector,
                        tint = TdsColors.blue500,
                        backgroundColor = TdsColors.blue50,
                        size = TdsAssetSize.LARGE
                    )
                },
                subtitleTopBadges = {
                    TdsBadge(
                        text = gemmaBadge.label,
                        tone = gemmaBadge.tone,
                        size = TdsBadgeSize.SMALL
                    )
                },
                subtitleBottom = "라벨이나 성분표를 찍고 글자 영역만 잘라내면 성조가 뭉개지지 않게 3가지로 요약해 드려요."
            )

            if (needsModelSetup) {
                TdsListRow(
                    left = {
                        TdsAssetIcon(
                            icon = CpuGpuVector,
                            tint = TdsColors.orange600,
                            backgroundColor = TdsColors.yellow50,
                            size = TdsAssetSize.MEDIUM
                        )
                    },
                    contents = {
                        TdsListRowTexts(
                            top = if (gemmaState is GemmaModelLoadState.NotInstalled) {
                                "Gemma 4 온디바이스 모델 준비하기"
                            } else {
                                "Gemma 4 모델 상태 확인하기"
                            },
                            bottom = "Wi-Fi에서 미리 받거나 .litertlm 파일을 불러오면 오프라인에서도 바로 번역해요.",
                            topTypography = TdsTypographyToken.T6,
                            topWeight = FontWeight.Bold
                        )
                    },
                    containerColor = TdsColors.grey50,
                    verticalPadding = TdsListRowVerticalPadding.LARGE,
                    withArrow = true,
                    onClick = onOpenModelSettings
                )
            }

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            TdsListHeader(
                description = "번역 결과 구성",
                title = "꼭 필요한 3가지 정보만 정리해요"
            )

            TdsListRow(
                left = { TdsAssetText(text = "1") },
                contents = {
                    TdsListRowTexts(
                        top = "상품명 및 종류",
                        bottom = "예: 코코넛 크래커, 비듬 케어 샴푸",
                        topTypography = TdsTypographyToken.T6
                    )
                },
                verticalPadding = TdsListRowVerticalPadding.MEDIUM
            )
            TdsListRow(
                border = TdsListRowBorder.INDENTED,
                left = { TdsAssetText(text = "2") },
                contents = {
                    TdsListRowTexts(
                        top = "핵심 특징·맛·용도",
                        bottom = "1~2줄로 어떤 상품인지 바로 알 수 있어요",
                        topTypography = TdsTypographyToken.T6
                    )
                },
                verticalPadding = TdsListRowVerticalPadding.MEDIUM
            )
            TdsListRow(
                border = TdsListRowBorder.INDENTED,
                left = { TdsAssetText(text = "3") },
                contents = {
                    TdsListRowTexts(
                        top = "주의사항 및 성분",
                        bottom = "알레르기 유발 성분, 고수(rau mùi) 포함 여부, 사용법",
                        topTypography = TdsTypographyToken.T6
                    )
                },
                verticalPadding = TdsListRowVerticalPadding.MEDIUM
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        TdsBottomCTADouble(
            leftWeight = 0.85f,
            rightWeight = 1.4f,
            leftButton = { mod ->
                TdsButton(
                    text = "갤러리",
                    onClick = onPickGallery,
                    size = TdsButtonSize.XLARGE,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    leadingIcon = ImageGalleryVector,
                    modifier = mod
                )
            },
            rightButton = { mod ->
                TdsButton(
                    text = "상품 촬영하기",
                    onClick = onCaptureCamera,
                    size = TdsButtonSize.XLARGE,
                    color = TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.FILL,
                    leadingIcon = CameraVector,
                    modifier = mod
                )
            }
        )
    }
}

@Composable
private fun ProductAnalyzingContent(state: ProductUiState.Analyzing) {
    val previewImage = remember(state.croppedPreview) { state.croppedPreview.asImageBitmap() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
    ) {
        TdsTop(
            title = "상품 라벨을 분석하고 있어요",
            titleTypography = TdsTypographyToken.T3,
            upperGap = 20.dp,
            lowerGap = 12.dp,
            subtitleTopBadges = {
                TdsBadge(text = state.engineLabel, tone = TdsBadgeTone.PRIMARY)
            },
            subtitleBottom = "처음 실행할 때는 모델 준비 때문에 조금 더 걸릴 수 있어요."
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Image(
                bitmap = previewImage,
                contentDescription = "잘라낸 상품 이미지",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(RoundedCornerShape(TdsRadius.lg))
                    .background(TdsColors.grey50)
                    .padding(12.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(38.dp),
                color = TdsColors.blue500,
                trackColor = TdsColors.grey100,
                strokeWidth = 3.5.dp
            )
        }
    }
}

@Composable
private fun ProductResultContent(
    state: ProductUiState.Result,
    onRecrop: () -> Unit,
    onCaptureCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onSendToTranslator: (CrossTabTranslationDraft) -> Unit,
    onResetIdle: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(state) { mutableStateOf(false) }
    val previewImage = remember(state.croppedPreview) { state.croppedPreview.asImageBitmap() }
    val translationDraft = remember(state.summary) { buildProductTranslationDraft(state.summary) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_800L)
            copied = false
        }
    }

    val isCautionAlert = state.summary.hasCautionAlert
    val isGemmaResult = state.engineLabel.contains("Gemma", ignoreCase = true)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            // Analysed image + headline row
            TdsListRow(
                left = {
                    TdsAssetImage(
                        bitmap = previewImage,
                        contentDescription = "분석한 상품 영역",
                        shape = TdsAssetShape.SQUIRCLE,
                        size = TdsAssetSize.XLARGE
                    )
                },
                contents = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TdsBadge(
                            text = if (isGemmaResult) state.engineLabel else "Gemini Vision · 클라우드 폴백",
                            color = if (isGemmaResult) TdsBadgeColor.GREEN else TdsBadgeColor.BLUE,
                            size = TdsBadgeSize.XSMALL
                        )
                        TdsParagraph(
                            text = state.summary.productNameAndType,
                            typography = TdsTypographyToken.T4,
                            fontWeight = FontWeight.Bold,
                            color = TdsColors.grey900
                        )
                        state.summary.originalText.takeIf { it.isNotBlank() }?.let { raw ->
                            TdsParagraph(
                                text = "원문: $raw",
                                typography = TdsTypographyToken.T7,
                                color = TdsColors.grey600
                            )
                        }
                    }
                },
                right = {
                    TdsButton(
                        text = "처음",
                        onClick = onResetIdle,
                        size = TdsButtonSize.SMALL,
                        color = TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK
                    )
                },
                verticalPadding = TdsListRowVerticalPadding.LARGE
            )

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            TdsListHeader(
                description = "AI 라벨 요약",
                title = "핵심 특징과 주의사항",
                rightContent = {
                    TdsButton(
                        text = if (copied) "복사했어요" else "요약 복사",
                        onClick = {
                            clipboard.setText(AnnotatedString(state.summary.toShareableText()))
                            copied = true
                        },
                        size = TdsButtonSize.SMALL,
                        color = if (copied) TdsButtonColor.PRIMARY else TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK,
                        leadingIcon = if (copied) CheckVector else CopyVector
                    )
                }
            )

            TdsListRow(
                left = {
                    TdsAssetIcon(
                        icon = CheckVector,
                        tint = TdsColors.blue500,
                        backgroundColor = TdsColors.blue50,
                        size = TdsAssetSize.SMALL
                    )
                },
                leftAlignment = Alignment.Top,
                contents = {
                    TdsListRowTexts(
                        top = "핵심 특징·맛·용도",
                        middle = state.summary.keyFeatures,
                        topTypography = TdsTypographyToken.T7,
                        topColor = TdsColors.grey600,
                        middleColor = TdsColors.grey900
                    )
                },
                verticalPadding = TdsListRowVerticalPadding.LARGE
            )

            if (isCautionAlert) {
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
                    TdsCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = TdsColors.red50,
                        cornerRadius = TdsRadius.lg,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TdsBadge(
                            text = "성분·고수·사용 주의",
                            color = TdsBadgeColor.RED,
                            size = TdsBadgeSize.XSMALL
                        )
                        TdsParagraph(
                            text = state.summary.precautions,
                            typography = TdsTypographyToken.T6,
                            fontWeight = FontWeight.SemiBold,
                            color = TdsColors.grey900
                        )
                    }
                }
            } else {
                TdsListRow(
                    border = TdsListRowBorder.INDENTED,
                    left = {
                        TdsAssetIcon(
                            icon = WarningVector,
                            tint = TdsColors.grey700,
                            backgroundColor = TdsColors.grey100,
                            size = TdsAssetSize.SMALL
                        )
                    },
                    leftAlignment = Alignment.Top,
                    contents = {
                        TdsListRowTexts(
                            top = "주의사항",
                            middle = state.summary.precautions,
                            topTypography = TdsTypographyToken.T7,
                            topColor = TdsColors.grey600,
                            middleColor = TdsColors.grey900
                        )
                    },
                    verticalPadding = TdsListRowVerticalPadding.LARGE
                )
            }

            TdsBorder(variant = TdsBorderVariant.HEIGHT16)

            TdsListRow(
                left = {
                    TdsAssetIcon(
                        icon = CropVector,
                        tint = TdsColors.grey800,
                        backgroundColor = TdsColors.grey100,
                        size = TdsAssetSize.SMALL
                    )
                },
                contents = {
                    TdsListRowTexts(
                        top = "같은 사진에서 다른 영역 자르기",
                        bottom = "뒷면 성분표나 다른 문구를 다시 선택할 수 있어요",
                        topTypography = TdsTypographyToken.T6
                    )
                },
                withArrow = true,
                onClick = onRecrop
            )

            if (translationDraft != null) {
                TdsListRow(
                    border = TdsListRowBorder.INDENTED,
                    left = {
                        TdsAssetIcon(
                            icon = SendTranslateVector,
                            tint = TdsColors.blue500,
                            backgroundColor = TdsColors.blue50,
                            size = TdsAssetSize.SMALL
                        )
                    },
                    contents = {
                        TdsListRowTexts(
                            top = "번역 탭으로 문구 보내기",
                            bottom = "발음 듣기와 큰 글자 카드로 확인할 수 있어요",
                            topTypography = TdsTypographyToken.T6
                        )
                    },
                    withArrow = true,
                    onClick = { onSendToTranslator(translationDraft) }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        TdsBottomCTADouble(
            leftWeight = 0.85f,
            rightWeight = 1.4f,
            leftButton = { mod ->
                TdsButton(
                    text = "갤러리",
                    onClick = onPickGallery,
                    size = TdsButtonSize.LARGE,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    leadingIcon = ImageGalleryVector,
                    modifier = mod
                )
            },
            rightButton = { mod ->
                TdsButton(
                    text = "새 상품 촬영하기",
                    onClick = onCaptureCamera,
                    size = TdsButtonSize.LARGE,
                    color = TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.FILL,
                    leadingIcon = CameraVector,
                    modifier = mod
                )
            }
        )
    }
}

@Composable
private fun ProductErrorContent(
    state: ProductUiState.Error,
    isOnline: Boolean,
    hasGeminiApiKey: Boolean,
    onRecrop: () -> Unit,
    onCaptureCamera: () -> Unit,
    onCloudFallback: () -> Unit,
    onOpenModelSettings: () -> Unit,
    onResetIdle: () -> Unit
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
                    tint = TdsColors.orange600,
                    backgroundColor = TdsColors.yellow50,
                    size = TdsAssetSize.LARGE
                )
            },
            subtitleTopBadges = {
                TdsBadge(text = "상품 분석 안내", tone = TdsBadgeTone.WARNING)
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            state.croppedPreview?.let { bmp ->
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "잘라낸 상품 이미지",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 160.dp)
                        .clip(RoundedCornerShape(TdsRadius.md))
                        .background(TdsColors.grey50)
                        .padding(8.dp)
                )
            }

            if (state.offerModelSetup) {
                TdsButton(
                    text = "설정에서 Gemma 4 모델 준비하기",
                    onClick = onOpenModelSettings,
                    size = TdsButtonSize.XLARGE,
                    color = TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.FILL,
                    display = TdsButtonDisplay.FULL,
                    leadingIcon = CpuGpuVector
                )
            }

            if (state.canUseCloudFallback && isOnline && hasGeminiApiKey) {
                TdsButton(
                    text = "Gemini Vision으로 바로 분석하기",
                    onClick = onCloudFallback,
                    size = TdsButtonSize.LARGE,
                    color = TdsButtonColor.PRIMARY,
                    style = if (state.offerModelSetup) TdsButtonStyle.WEAK else TdsButtonStyle.FILL,
                    display = TdsButtonDisplay.FULL
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.bitmapForRecrop != null) {
                    TdsButton(
                        text = "영역 다시 자르기",
                        onClick = onRecrop,
                        size = TdsButtonSize.MEDIUM,
                        color = TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK,
                        modifier = Modifier.weight(1f)
                    )
                }
                TdsButton(
                    text = "다시 촬영",
                    onClick = onCaptureCamera,
                    size = TdsButtonSize.MEDIUM,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    modifier = Modifier.weight(1f)
                )
                TdsButton(
                    text = "처음으로",
                    onClick = onResetIdle,
                    size = TdsButtonSize.MEDIUM,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    modifier = Modifier.weight(0.9f)
                )
            }
        }
    }
}
