package com.onetouch.translator.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
                CircularProgressIndicator(color = AccentBlue)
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
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(SurfaceDark)
                .border(1.5.dp, AccentBlue.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(AccentBlue.copy(alpha = 0.14f))
                    .border(1.5.dp, AccentBlue.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ProductBoxVector,
                    contentDescription = "상품 번역",
                    tint = AccentBlue,
                    modifier = Modifier.size(34.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            MiniBadge(text = "모드 1 · 오프라인 기본 (Gemma 4 E4B)", color = AccentBlue)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "베트남 상품 빠른 번역",
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "라벨·성분표를 촬영하고 필요한 영역만 드래그해 크롭하면\n성조 뭉개짐 없이 핵심 3항목으로 요약합니다.",
                color = TextSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = onCaptureCamera,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = BgDark
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(
                    imageVector = CameraVector,
                    contentDescription = "카메라 촬영",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "카메라로 상품 촬영",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onPickGallery,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(
                    imageVector = ImageGalleryVector,
                    contentDescription = "갤러리 선택",
                    tint = TextPrimary,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "갤러리에서 사진 선택",
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Model readiness callout if not yet installed / error
        if (gemmaState is GemmaModelLoadState.NotInstalled || gemmaState is GemmaModelLoadState.Error) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AccentAmber.copy(alpha = 0.12f))
                    .border(1.dp, AccentAmber.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenModelSettings)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = CpuGpuVector,
                    contentDescription = null,
                    tint = AccentAmber,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (gemmaState is GemmaModelLoadState.NotInstalled) {
                            "오프라인 Gemma 4 E4B 모델 미설치"
                        } else {
                            "온디바이스 모델 상태 확인 필요"
                        },
                        color = AccentAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "탭하여 Wi-Fi 다운로드 또는 기기 .litertlm 파일 불러오기",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Preview of the 3-card output structure
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceHighlight.copy(alpha = 0.35f))
                .border(1.dp, SurfaceHighlight, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "요약 출력 포맷 (환각 최소화)",
                color = TextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            PreviewBulletRow("1. 상품명 및 종류", "예: 코코넛 크래커 / 비듬 방지 샴푸", AccentBlue)
            PreviewBulletRow("2. 핵심 특징·맛·용도", "1~2줄로 간결하게 핵심 정보 요약", AccentGreen)
            PreviewBulletRow("3. 주의사항", "알레르기 성분, 고수(rau mùi) 포함 여부, 사용법", AccentAmber)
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
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "· $desc",
            color = TextMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun ProductAnalyzingContent(state: ProductUiState.Analyzing) {
    val previewImage = remember(state.croppedPreview) { state.croppedPreview.asImageBitmap() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            bitmap = previewImage,
            contentDescription = "크롭된 상품 이미지",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceDark)
                .border(1.5.dp, AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
        )
        Spacer(modifier = Modifier.height(22.dp))
        CircularProgressIndicator(
            modifier = Modifier.size(44.dp),
            color = AccentBlue,
            trackColor = SurfaceHighlight,
            strokeWidth = 4.dp
        )
        Spacer(modifier = Modifier.height(14.dp))
        MiniBadge(text = state.engineLabel, color = AccentBlue)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "상품 라벨을 분석하고 있습니다...",
            color = TextPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "최초 실행 시 모델 로딩·GPU 초기화로 잠시 걸릴 수 있습니다",
            color = TextMuted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ProductResultContent(
    state: ProductUiState.Result,
    onRecrop: () -> Unit,
    onCaptureCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onResetIdle: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(state) { mutableStateOf(false) }
    val previewImage = remember(state.croppedPreview) { state.croppedPreview.asImageBitmap() }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1_800L)
            copied = false
        }
    }

    val isCautionAlert = state.summary.hasCautionAlert
    val cautionColor = if (isCautionAlert) AccentRed else AccentAmber

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header strip with cropped thumbnail + engine badge
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(SurfaceDark)
                .border(1.dp, SurfaceHighlight, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                bitmap = previewImage,
                contentDescription = "분석된 상품 영역",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, SurfaceHighlight, RoundedCornerShape(12.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniBadge(
                    text = state.engineLabel,
                    color = if (state.engineLabel.contains("Gemma")) AccentGreen else AccentBlue
                )
                Text(
                    text = "분석 완료 (${state.croppedPreview.width}×${state.croppedPreview.height}px)",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }
            OutlinedButton(
                onClick = onResetIdle,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(text = "처음", color = TextSecondary, fontSize = 12.sp)
            }
        }

        // Card 1: 상품명 및 종류
        SummaryCard(
            title = "상품명 및 종류",
            accentColor = AccentBlue,
            icon = ProductBoxVector,
            body = state.summary.productNameAndType,
            bodyFontSize = 20.sp,
            bodyWeight = FontWeight.Bold,
            footnote = state.summary.originalText.takeIf { it.isNotBlank() }?.let { "원문: $it" }
        )

        // Card 2: 핵심 특징·맛·용도
        SummaryCard(
            title = "핵심 특징·맛·용도",
            accentColor = AccentGreen,
            icon = CheckVector,
            body = state.summary.keyFeatures,
            bodyFontSize = 15.sp,
            bodyWeight = FontWeight.Medium
        )

        // Card 3: 주의사항
        SummaryCard(
            title = if (isCautionAlert) "주의사항 (성분/고수/사용 주의)" else "주의사항",
            accentColor = cautionColor,
            icon = WarningVector,
            body = state.summary.precautions,
            bodyFontSize = 15.sp,
            bodyWeight = if (isCautionAlert) FontWeight.SemiBold else FontWeight.Medium,
            highlightBorder = isCautionAlert
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRecrop,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = CropVector,
                    contentDescription = "다른 영역 크롭",
                    tint = AccentBlue,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "다른 영역", color = AccentBlue, fontSize = 13.sp, maxLines = 1)
            }

            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(state.summary.toShareableText()))
                    copied = true
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (copied) CheckVector else CopyVector,
                    contentDescription = "요약 복사",
                    tint = if (copied) AccentGreen else TextPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (copied) "복사됨" else "요약 복사",
                    color = if (copied) AccentGreen else TextPrimary,
                    fontSize = 13.sp,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onCaptureCamera,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = BgDark
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1.3f)
                    .height(50.dp)
            ) {
                Icon(imageVector = CameraVector, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "새 상품 촬영", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            OutlinedButton(
                onClick = onPickGallery,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Icon(
                    imageVector = ImageGalleryVector,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "갤러리", color = TextSecondary, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun SummaryCard(
    title: String,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    body: String,
    bodyFontSize: androidx.compose.ui.unit.TextUnit,
    bodyWeight: FontWeight,
    footnote: String? = null,
    highlightBorder: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlightBorder) accentColor.copy(alpha = 0.12f) else SurfaceDark)
            .border(
                width = if (highlightBorder) 1.5.dp else 1.dp,
                color = accentColor.copy(alpha = if (highlightBorder) 0.7f else 0.4f),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(16.dp),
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
            color = TextPrimary,
            fontSize = bodyFontSize,
            fontWeight = bodyWeight,
            lineHeight = bodyFontSize * 1.4f
        )
        if (!footnote.isNullOrBlank()) {
            Text(
                text = footnote,
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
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
            .padding(horizontal = 22.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        state.croppedPreview?.let { bmp ->
            val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = "크롭된 상품 이미지",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .heightIn(max = 160.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, SurfaceHighlight, RoundedCornerShape(14.dp))
            )
            Spacer(modifier = Modifier.height(14.dp))
        }

        MiniBadge(text = "상품 분석 안내", color = AccentAmber)
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = state.message,
            color = TextPrimary,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))

        if (state.offerModelSetup) {
            Button(
                onClick = onOpenModelSettings,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen,
                    contentColor = BgDark
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Icon(imageVector = CpuGpuVector, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(text = "설정에서 Gemma 4 E4B 모델 준비하기", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        if (state.canUseCloudFallback && isOnline && hasGeminiApiKey) {
            OutlinedButton(
                onClick = onCloudFallback,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = "임시로 클라우드(Gemini 2.5 Flash)로 번역",
                    color = AccentBlue,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (state.bitmapForRecrop != null) {
                OutlinedButton(
                    onClick = onRecrop,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(text = "다른 영역 크롭", color = TextPrimary, fontSize = 13.sp)
                }
            }
            OutlinedButton(
                onClick = onCaptureCamera,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(text = "다시 촬영", color = TextSecondary, fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = onResetIdle,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(0.75f)
            ) {
                Text(text = "처음", color = TextMuted, fontSize = 13.sp)
            }
        }
    }
}
