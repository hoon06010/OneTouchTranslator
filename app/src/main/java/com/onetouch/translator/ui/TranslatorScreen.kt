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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.sin

private val BgDark = Color(0xFF0B0F17)
private val SurfaceDark = Color(0xFF151C2C)
private val SurfaceHighlight = Color(0xFF1E293B)
private val AccentBlue = Color(0xFF38BDF8)
private val AccentGreen = Color(0xFF22C55E)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentRed = Color(0xFFEF4444)
private val TextPrimary = Color(0xFFFFFFFF)
private val TextSecondary = Color(0xFFCBD5E1)
private val TextMuted = Color(0xFF94A3B8)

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
    onRequestPermission: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val hapticFeedback = LocalHapticFeedback.current

    LaunchedEffect(viewModel) {
        viewModel.hapticEvents.collect {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = BgDark
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            when (val state = uiState) {
                is TranslatorUiState.Idle -> {
                    IdleContent(
                        onStartRecording = { viewModel.startNewRecording(forceRestart = true) }
                    )
                }

                is TranslatorUiState.Listening -> {
                    ListeningContent(
                        state = state,
                        onStopRecording = viewModel::finishRecordingAndTranslate
                    )
                }

                is TranslatorUiState.Translating -> {
                    TranslatingContent()
                }

                is TranslatorUiState.Result -> {
                    ResultContent(
                        state = state,
                        isSpeaking = isSpeaking,
                        onReplayTts = viewModel::replayTts,
                        onStartNewRecording = { viewModel.startNewRecording(forceRestart = true) }
                    )
                }

                is TranslatorUiState.Error -> {
                    ErrorContent(
                        state = state,
                        onRetry = viewModel::retryLastTranslation,
                        onRecordAgain = { viewModel.startNewRecording(forceRestart = true) },
                        onRequestPermission = onRequestPermission
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleContent(onStartRecording: () -> Unit) {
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
                .size(112.dp)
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
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ListeningContent(
    state: TranslatorUiState.Listening,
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

    val accentColor = if (state.speechDetected) AccentGreen else AccentBlue

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onStopRecording
            )
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        StatusPill(
            text = if (state.speechDetected) "음성 감지됨" else "듣는 중",
            accentColor = accentColor
        )

        Spacer(modifier = Modifier.height(40.dp))

        Box(
            modifier = Modifier.size(210.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(196.dp)
                    .scale(0.75f + outerPulse * 0.45f)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = (1f - outerPulse) * 0.24f))
            )
            Box(
                modifier = Modifier
                    .size(148.dp)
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
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(accentColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MicVector,
                    contentDescription = "녹음 중",
                    tint = BgDark,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(36.dp))

        Row(
            modifier = Modifier.height(64.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val weights = listOf(0.55f, 0.78f, 0.92f, 1.0f, 0.92f, 0.78f, 0.55f)
            weights.forEachIndexed { index, weight ->
                val motion = ((sin(wavePhase + index * 0.85f) + 1f) / 2f)
                val heightFraction = (0.18f + smoothedAmplitude * 0.82f * weight) *
                    (0.72f + motion * 0.28f)
                val barHeight = (12f + 50f * heightFraction.coerceIn(0f, 1f)).dp
                Box(
                    modifier = Modifier
                        .width(10.dp)
                        .height(barHeight)
                        .clip(RoundedCornerShape(5.dp))
                        .background(accentColor)
                )
            }
        }

        Spacer(modifier = Modifier.height(36.dp))

        Text(
            text = "말씀하세요... 탭하여 종료",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(SurfaceDark)
                .border(1.dp, SurfaceHighlight, RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "말이 끝나고 1.2초 후 자동 번역됩니다",
                color = TextSecondary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun TranslatingContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(72.dp),
            color = AccentBlue,
            trackColor = SurfaceHighlight,
            strokeWidth = 6.dp
        )
        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = "베트남어로 번역 중...",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "잠시만 기다려 주세요",
            color = TextSecondary,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ResultContent(
    state: TranslatorUiState.Result,
    isSpeaking: Boolean,
    onReplayTts: () -> Unit,
    onStartNewRecording: () -> Unit
) {
    val backgroundInteraction = remember { MutableInteractionSource() }
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = backgroundInteraction,
                indication = null,
                onClick = onStartNewRecording
            )
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(SurfaceDark)
                .border(1.dp, AccentGreen.copy(alpha = 0.5f), RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "🇻🇳 베트남어 (현지인에게 보여주세요)",
                color = AccentGreen,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = state.vietnameseText,
                color = TextPrimary,
                fontSize = 36.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 46.sp,
                textAlign = TextAlign.Center
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.koreanText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(SurfaceDark)
                        .border(1.dp, SurfaceHighlight, RoundedCornerShape(16.dp))
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = state.koreanText,
                        color = TextSecondary,
                        fontSize = 16.sp,
                        lineHeight = 23.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
            }

            Button(
                onClick = onReplayTts,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isSpeaking) AccentGreen else AccentBlue,
                    contentColor = BgDark
                ),
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp)
            ) {
                Icon(
                    imageVector = VolumeUpVector,
                    contentDescription = "다시 듣기",
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (isSpeaking) "재생 중..." else "다시 듣기 (TTS)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "화면 아무 곳이나 탭하면 새 녹음 시작",
                color = TextMuted,
                fontSize = 14.sp,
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
    onRequestPermission: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .clip(CircleShape)
                .background(AccentRed.copy(alpha = 0.16f))
                .border(2.dp, AccentRed.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "!",
                color = AccentRed,
                fontSize = 42.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = if (state.needsPermission) "권한 확인 필요" else "번역 오류",
            color = AccentAmber,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = state.message,
            color = TextPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Medium,
            lineHeight = 29.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(32.dp))

        if (state.canRetry) {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = BgDark
                ),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = RefreshVector,
                    contentDescription = "재전송",
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "재전송",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = onRecordAgain,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = MicVector,
                    contentDescription = "다시 녹음",
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "다시 녹음",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else if (state.needsPermission) {
            Button(
                onClick = onRequestPermission,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = BgDark
                ),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = MicVector,
                    contentDescription = "마이크 권한 허용",
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "마이크 권한 허용",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Button(
                onClick = onRecordAgain,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen,
                    contentColor = BgDark
                ),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = MicVector,
                    contentDescription = "다시 녹음",
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "다시 녹음",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
        Text(
            text = text,
            color = accentColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private val MicVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "MicVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 14f)
            curveTo(13.66f, 14f, 15f, 12.66f, 15f, 11f)
            verticalLineTo(5f)
            curveTo(15f, 3.34f, 13.66f, 2f, 12f, 2f)
            curveTo(10.34f, 2f, 9f, 3.34f, 9f, 5f)
            verticalLineTo(11f)
            curveTo(9f, 12.66f, 10.34f, 14f, 12f, 14f)
            close()
        }
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(5f, 11f)
            curveTo(5f, 14.87f, 8.13f, 18f, 12f, 18f)
            curveTo(15.87f, 18f, 19f, 14.87f, 19f, 11f)
            moveTo(12f, 18f)
            verticalLineTo(22f)
            moveTo(8.5f, 22f)
            horizontalLineTo(15.5f)
        }
    }.build()
}

private val VolumeUpVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "VolumeUpVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(fill = SolidColor(Color.White)) {
            moveTo(3f, 9f)
            verticalLineTo(15f)
            horizontalLineTo(7f)
            lineTo(12f, 20f)
            verticalLineTo(4f)
            lineTo(7f, 9f)
            horizontalLineTo(3f)
            close()
        }
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(15.5f, 8.5f)
            curveTo(16.8f, 9.8f, 16.8f, 14.2f, 15.5f, 15.5f)
            moveTo(18.5f, 5.5f)
            curveTo(21.5f, 8.5f, 21.5f, 15.5f, 18.5f, 18.5f)
        }
    }.build()
}

private val RefreshVector: ImageVector by lazy {
    ImageVector.Builder(
        name = "RefreshVector",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            moveTo(20f, 11f)
            curveTo(19.5f, 6.8f, 16f, 3.8f, 11.9f, 4f)
            curveTo(8.3f, 4.1f, 5.2f, 6.6f, 4.3f, 10f)
            moveTo(20f, 4.5f)
            verticalLineTo(11f)
            horizontalLineTo(13.5f)
            moveTo(4f, 13f)
            curveTo(4.5f, 17.2f, 8f, 20.2f, 12.1f, 20f)
            curveTo(15.7f, 19.9f, 18.8f, 17.4f, 19.7f, 14f)
            moveTo(4f, 19.5f)
            verticalLineTo(13f)
            horizontalLineTo(10.5f)
        }
    }.build()
}
