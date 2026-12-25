package com.onetouch.translator.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonVariant
import com.onetouch.translator.ui.theme.TdsCard
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsRadius
import com.onetouch.translator.vision.GemmaModelLoadState
import kotlinx.coroutines.delay

/**
 * Mode 1 UI: Offline-first Product Quick Translation with Gemma 4 E4B (`LiteRT-LM`).
 * Outputs the 3 structured summary cards: 상품명 및 종류, 핵심 특징·맛·용도, 주의사항.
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
            // Full-screen crop overlay is mounted at root in OneTouchTranslatorScreen.
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(TdsColors.blue50),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ProductBoxVector,
                    contentDescription = "상품 번역",
                    tint = TdsColors.blue500,
                    modifier = Modifier.size(32.dp)
                )
            }

            TdsBadge(
                text = "오프라인 기본 · Gemma 4 (온디바이스 VLM)",
                tone = TdsBadgeTone.PRIMARY
            )

            Text(
                text = "베트남 상품 빠른 번역",
                color = TdsColors.grey900,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Text(
                text = "라벨이나 성분표를 찍고 필요한 부분만 크롭하면\n성조가 뭉개지지 않게 핵심 3항목으로 정리해 드려요.",
                color = TdsColors.grey700,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            TdsButton(
                text = "카메라로 상품 촬영하기",
                onClick = onCaptureCamera,
                size = TdsButtonSize.XLARGE,
                variant = TdsButtonVariant.FILL_PRIMARY,
                leadingIcon = CameraVector,
                modifier = Modifier.fillMaxWidth()
            )

            TdsButton(
                text = "갤러리에서 사진 고르기",
                onClick = onPickGallery,
                size = TdsButtonSize.LARGE,
                variant = TdsButtonVariant.WEAK_PRIMARY,
                leadingIcon = ImageGalleryVector,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (gemmaState is GemmaModelLoadState.NotInstalled || gemmaState is GemmaModelLoadState.Error) {
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = TdsColors.yellow50,
                borderColor = TdsColors.yellow500.copy(alpha = 0.65f),
                cornerRadius = TdsRadius.lg,
                contentPadding = PaddingValues(16.dp),
                onClick = onOpenModelSettings
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(TdsColors.white),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = CpuGpuVector,
                            contentDescription = null,
                            tint = TdsColors.orange600,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (gemmaState is GemmaModelLoadState.NotInstalled) {
                                "Gemma 4 온디바이스 모델이 아직 없어요"
                            } else {
                                "Gemma 4 온디바이스 모델 상태를 확인해 주세요"
                            },
                            color = TdsColors.orange600,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "눌러서 Wi-Fi로 내려받거나 .litertlm 파일을 불러오세요.",
                            color = TdsColors.grey700,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }

        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = TdsRadius.lg,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "이렇게 3가지로 깔끔하게 요약해요",
                color = TdsColors.grey800,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            PreviewBulletRow("1. 상품명 및 종류", "예: 코코넛 크래커 / 비듬 방지 샴푸", TdsColors.blue500)
            PreviewBulletRow("2. 핵심 특징·맛·용도", "1~2줄로 꼭 필요한 정보만 정리", TdsColors.green500)
            PreviewBulletRow("3. 주의사항", "알레르기, 고수(rau mùi) 포함 여부, 사용법", TdsColors.orange600)
        }
    }
}

@Composable
private fun PreviewBulletRow(title: String, desc: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = title,
            color = TdsColors.grey900,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = desc,
            color = TdsColors.grey500,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun ProductAnalyzingContent(state: ProductUiState.Analyzing) {
    val previewImage = remember(state.croppedPreview) { state.croppedPreview.asImageBitmap() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(
                bitmap = previewImage,
                contentDescription = "크롭된 상품 이미지",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .clip(RoundedCornerShape(TdsRadius.lg))
                    .background(TdsColors.grey50)
                    .border(1.dp, TdsColors.grey200, RoundedCornerShape(TdsRadius.lg))
            )
            CircularProgressIndicator(
                modifier = Modifier.size(40.dp),
                color = TdsColors.blue500,
                trackColor = TdsColors.grey100,
                strokeWidth = 4.dp
            )
            TdsBadge(text = state.engineLabel, tone = TdsBadgeTone.PRIMARY)
            Text(
                text = "상품 라벨을 분석하고 있어요",
                color = TdsColors.grey900,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "처음 실행할 때는 모델 초기화 때문에 잠시 걸릴 수 있어요.",
                color = TdsColors.grey500,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = TdsRadius.lg,
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    bitmap = previewImage,
                    contentDescription = "분석된 상품 영역",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(TdsRadius.md))
                        .border(1.dp, TdsColors.grey200, RoundedCornerShape(TdsRadius.md))
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TdsBadge(
                        text = if (isGemmaResult) state.engineLabel else "Gemini Vision (임시 클라우드)",
                        tone = if (isGemmaResult) TdsBadgeTone.SUCCESS else TdsBadgeTone.PRIMARY
                    )
                    Text(
                        text = "분석 완료 (${state.croppedPreview.width}×${state.croppedPreview.height}px)",
                        color = TdsColors.grey500,
                        fontSize = 12.sp
                    )
                }
                TdsButton(
                    text = "처음",
                    onClick = onResetIdle,
                    size = TdsButtonSize.SMALL,
                    variant = TdsButtonVariant.WEAK_NEUTRAL
                )
            }
        }

        SummaryCard(
            title = "상품명 및 종류",
            accentColor = TdsColors.blue500,
            containerColor = TdsColors.white,
            borderColor = TdsColors.grey200,
            icon = ProductBoxVector,
            body = state.summary.productNameAndType,
            bodyFontSize = 20.sp,
            bodyWeight = FontWeight.Bold,
            footnote = state.summary.originalText.takeIf { it.isNotBlank() }?.let { "원문: $it" }
        )

        SummaryCard(
            title = "핵심 특징·맛·용도",
            accentColor = TdsColors.green600,
            containerColor = TdsColors.white,
            borderColor = TdsColors.grey200,
            icon = CheckVector,
            body = state.summary.keyFeatures,
            bodyFontSize = 15.sp,
            bodyWeight = FontWeight.Medium
        )

        SummaryCard(
            title = if (isCautionAlert) "주의사항 (성분/고수/사용 주의)" else "주의사항",
            accentColor = if (isCautionAlert) TdsColors.red600 else TdsColors.orange600,
            containerColor = if (isCautionAlert) TdsColors.red50 else TdsColors.white,
            borderColor = if (isCautionAlert) TdsColors.red600.copy(alpha = 0.45f) else TdsColors.grey200,
            icon = WarningVector,
            body = state.summary.precautions,
            bodyFontSize = 15.sp,
            bodyWeight = if (isCautionAlert) FontWeight.SemiBold else FontWeight.Medium
        )

        if (translationDraft != null) {
            TdsButton(
                text = "번역 탭으로 보내기",
                onClick = { onSendToTranslator(translationDraft) },
                size = TdsButtonSize.LARGE,
                variant = TdsButtonVariant.WEAK_PRIMARY,
                leadingIcon = SendTranslateVector,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TdsButton(
                text = "다른 영역 크롭",
                onClick = onRecrop,
                size = TdsButtonSize.MEDIUM,
                variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                leadingIcon = CropVector,
                modifier = Modifier.weight(1f)
            )
            TdsButton(
                text = if (copied) "복사했어요" else "요약 복사",
                onClick = {
                    clipboard.setText(AnnotatedString(state.summary.toShareableText()))
                    copied = true
                },
                size = TdsButtonSize.MEDIUM,
                variant = if (copied) TdsButtonVariant.WEAK_SUCCESS else TdsButtonVariant.OUTLINE_NEUTRAL,
                leadingIcon = if (copied) CheckVector else CopyVector,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TdsButton(
                text = "새 상품 촬영",
                onClick = onCaptureCamera,
                size = TdsButtonSize.LARGE,
                variant = TdsButtonVariant.FILL_PRIMARY,
                leadingIcon = CameraVector,
                modifier = Modifier.weight(1.3f)
            )
            TdsButton(
                text = "갤러리",
                onClick = onPickGallery,
                size = TdsButtonSize.LARGE,
                variant = TdsButtonVariant.WEAK_NEUTRAL,
                leadingIcon = ImageGalleryVector,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    accentColor: Color,
    containerColor: Color,
    borderColor: Color,
    icon: ImageVector,
    body: String,
    bodyFontSize: TextUnit,
    bodyWeight: FontWeight,
    footnote: String? = null
) {
    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = containerColor,
        borderColor = borderColor,
        cornerRadius = TdsRadius.lg,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = title,
                color = accentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = body,
            color = TdsColors.grey900,
            fontSize = bodyFontSize,
            fontWeight = bodyWeight,
            lineHeight = bodyFontSize * 1.42f
        )
        if (!footnote.isNullOrBlank()) {
            Text(
                text = footnote,
                color = TdsColors.grey500,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.croppedPreview?.let { bmp ->
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "크롭된 상품 이미지",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .heightIn(max = 150.dp)
                        .clip(RoundedCornerShape(TdsRadius.md))
                        .border(1.dp, TdsColors.grey200, RoundedCornerShape(TdsRadius.md))
                )
            }

            TdsBadge(text = "상품 분석 안내", tone = TdsBadgeTone.WARNING)

            Text(
                text = state.message,
                color = TdsColors.grey900,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(2.dp))

            if (state.offerModelSetup) {
                TdsButton(
                    text = "설정에서 Gemma 4 모델 준비하기",
                    onClick = onOpenModelSettings,
                    size = TdsButtonSize.LARGE,
                    variant = TdsButtonVariant.FILL_SUCCESS,
                    leadingIcon = CpuGpuVector,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (state.canUseCloudFallback && isOnline && hasGeminiApiKey) {
                TdsButton(
                    text = "임시로 Gemini Vision 클라우드로 분석하기",
                    onClick = onCloudFallback,
                    size = TdsButtonSize.LARGE,
                    variant = TdsButtonVariant.WEAK_PRIMARY,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.bitmapForRecrop != null) {
                    TdsButton(
                        text = "다시 크롭",
                        onClick = onRecrop,
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                        modifier = Modifier.weight(1f)
                    )
                }
                TdsButton(
                    text = "다시 촬영",
                    onClick = onCaptureCamera,
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.WEAK_NEUTRAL,
                    modifier = Modifier.weight(1f)
                )
                TdsButton(
                    text = "처음으로",
                    onClick = onResetIdle,
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.OUTLINE_NEUTRAL,
                    modifier = Modifier.weight(0.9f)
                )
            }
        }
    }
}
