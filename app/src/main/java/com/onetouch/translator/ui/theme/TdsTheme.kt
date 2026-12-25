package com.onetouch.translator.ui.theme

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.sin

private val TdsLightColorScheme = lightColorScheme(
    primary = TdsColors.blue500,
    onPrimary = TdsColors.white,
    primaryContainer = TdsColors.blue50,
    onPrimaryContainer = TdsColors.blue700,
    secondary = TdsColors.grey800,
    onSecondary = TdsColors.white,
    secondaryContainer = TdsColors.grey100,
    onSecondaryContainer = TdsColors.grey800,
    error = TdsColors.red600,
    onError = TdsColors.white,
    errorContainer = TdsColors.red50,
    onErrorContainer = TdsColors.red600,
    background = TdsColors.canvasWhite,
    onBackground = TdsColors.grey900,
    surface = TdsColors.white,
    onSurface = TdsColors.grey900,
    surfaceVariant = TdsColors.grey100,
    onSurfaceVariant = TdsColors.grey700,
    outline = TdsColors.grey200,
    outlineVariant = TdsColors.grey100
)

private val TdsTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = TdsTypographyToken.T2.fontSize,
        lineHeight = TdsTypographyToken.T2.lineHeight,
        fontWeight = FontWeight.Bold,
        color = TdsColors.grey900
    ),
    headlineMedium = TextStyle(
        fontSize = TdsTypographyToken.T3.fontSize,
        lineHeight = TdsTypographyToken.T3.lineHeight,
        fontWeight = FontWeight.Bold,
        color = TdsColors.grey900
    ),
    titleLarge = TextStyle(
        fontSize = TdsTypographyToken.T4.fontSize,
        lineHeight = TdsTypographyToken.T4.lineHeight,
        fontWeight = FontWeight.Bold,
        color = TdsColors.grey900
    ),
    titleMedium = TextStyle(
        fontSize = TdsTypographyToken.T5.fontSize,
        lineHeight = TdsTypographyToken.T5.lineHeight,
        fontWeight = FontWeight.Bold,
        color = TdsColors.grey900
    ),
    bodyLarge = TextStyle(
        fontSize = TdsTypographyToken.T6.fontSize,
        lineHeight = TdsTypographyToken.T6.lineHeight,
        fontWeight = FontWeight.Normal,
        color = TdsColors.grey700
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.Normal,
        color = TdsColors.grey700
    ),
    labelLarge = TextStyle(
        fontSize = TdsTypographyToken.T7.fontSize,
        lineHeight = TdsTypographyToken.T7.lineHeight,
        fontWeight = FontWeight.SemiBold,
        color = TdsColors.grey800
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = TdsColors.grey600
    )
)

@Composable
fun OneTouchTranslatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TdsLightColorScheme,
        typography = TdsTypography,
        content = content
    )
}

internal fun resolveBadgeColors(
    color: TdsBadgeColor,
    variant: TdsBadgeVariant
): Triple<Color, Color, Color> = when (variant) {
    TdsBadgeVariant.WEAK -> when (color) {
        TdsBadgeColor.BLUE -> Triple(TdsColors.blue50, TdsColors.blue700, TdsColors.blue500)
        TdsBadgeColor.TEAL -> Triple(TdsColors.teal50, TdsColors.teal600, TdsColors.teal500)
        TdsBadgeColor.GREEN -> Triple(TdsColors.green50, TdsColors.green600, TdsColors.green500)
        TdsBadgeColor.RED -> Triple(TdsColors.red50, TdsColors.red600, TdsColors.red600)
        TdsBadgeColor.YELLOW -> Triple(TdsColors.yellow50, TdsColors.orange600, TdsColors.yellow500)
        TdsBadgeColor.ELEPHANT -> Triple(TdsColors.grey100, TdsColors.grey700, TdsColors.grey500)
    }

    TdsBadgeVariant.FILL -> when (color) {
        TdsBadgeColor.BLUE -> Triple(TdsColors.blue500, TdsColors.white, TdsColors.white)
        TdsBadgeColor.TEAL -> Triple(TdsColors.teal500, TdsColors.white, TdsColors.white)
        TdsBadgeColor.GREEN -> Triple(TdsColors.green500, TdsColors.white, TdsColors.white)
        TdsBadgeColor.RED -> Triple(TdsColors.red500, TdsColors.white, TdsColors.white)
        TdsBadgeColor.YELLOW -> Triple(TdsColors.yellow500, TdsColors.grey900, TdsColors.grey900)
        TdsBadgeColor.ELEPHANT -> Triple(TdsColors.grey700, TdsColors.white, TdsColors.white)
    }
}

internal fun badgeToneColors(tone: TdsBadgeTone): Triple<Color, Color, Color> =
    resolveBadgeColors(tone.toBadgeColor(), TdsBadgeVariant.WEAK)

internal fun mapLegacyButtonVariant(variant: TdsButtonVariant): Pair<TdsButtonColor, TdsButtonStyle> =
    when (variant) {
        TdsButtonVariant.FILL_PRIMARY -> TdsButtonColor.PRIMARY to TdsButtonStyle.FILL
        TdsButtonVariant.WEAK_PRIMARY -> TdsButtonColor.PRIMARY to TdsButtonStyle.WEAK
        TdsButtonVariant.OUTLINE_NEUTRAL -> TdsButtonColor.DARK to TdsButtonStyle.WEAK
        TdsButtonVariant.WEAK_NEUTRAL -> TdsButtonColor.DARK to TdsButtonStyle.WEAK
        TdsButtonVariant.FILL_DARK -> TdsButtonColor.DARK to TdsButtonStyle.FILL
        TdsButtonVariant.FILL_DANGER -> TdsButtonColor.DANGER to TdsButtonStyle.FILL
        TdsButtonVariant.WEAK_DANGER -> TdsButtonColor.DANGER to TdsButtonStyle.WEAK
        TdsButtonVariant.FILL_SUCCESS -> TdsButtonColor.PRIMARY to TdsButtonStyle.FILL
        TdsButtonVariant.WEAK_SUCCESS -> TdsButtonColor.PRIMARY to TdsButtonStyle.WEAK
        TdsButtonVariant.WEAK_WARNING -> TdsButtonColor.DARK to TdsButtonStyle.WEAK
    }

/**
 * Core TDS Component #4: Button
 * Implements official TDS Mobile `color` ("primary" | "dark" | "danger" | "light"),
 * `variant` ("fill" | "weak"), `size` ("small" | "medium" | "large" | "xlarge"),
 * `display` ("inline" | "block" | "full"), 3-dot sequential loading state preserving width,
 * and full-node disabled opacity.
 */
@Composable
internal fun TdsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: TdsButtonSize = TdsButtonSize.LARGE,
    variant: TdsButtonVariant = TdsButtonVariant.FILL_PRIMARY,
    color: TdsButtonColor? = null,
    style: TdsButtonStyle? = null,
    display: TdsButtonDisplay = TdsButtonDisplay.INLINE,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    contentDescription: String? = null,
    maxLines: Int = 1
) {
    val (resolvedColor, resolvedStyle) = if (color != null && style != null) {
        color to style
    } else {
        val mapped = mapLegacyButtonVariant(variant)
        (color ?: mapped.first) to (style ?: mapped.second)
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isInteractive = enabled && !loading
    val scale by animateFloatAsState(
        targetValue = if (isPressed && isInteractive) 0.98f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "tdsButtonScale"
    )

    val baseBg = when (resolvedStyle) {
        TdsButtonStyle.FILL -> when (resolvedColor) {
            TdsButtonColor.PRIMARY -> TdsColors.blue500
            TdsButtonColor.DARK -> TdsColors.grey800
            TdsButtonColor.DANGER -> TdsColors.red500
            TdsButtonColor.LIGHT -> TdsColors.white
        }
        TdsButtonStyle.WEAK -> when (resolvedColor) {
            TdsButtonColor.PRIMARY -> TdsColors.blue50
            TdsButtonColor.DARK -> TdsColors.grey100
            TdsButtonColor.DANGER -> TdsColors.red50
            TdsButtonColor.LIGHT -> TdsColors.white.copy(alpha = 0.18f)
        }
    }

    val pressedBg = when (resolvedStyle) {
        TdsButtonStyle.FILL -> when (resolvedColor) {
            TdsButtonColor.PRIMARY -> TdsColors.blue600
            TdsButtonColor.DARK -> TdsColors.grey900
            TdsButtonColor.DANGER -> TdsColors.red600
            TdsButtonColor.LIGHT -> TdsColors.grey100
        }
        TdsButtonStyle.WEAK -> when (resolvedColor) {
            TdsButtonColor.PRIMARY -> TdsColors.blue100
            TdsButtonColor.DARK -> TdsColors.grey200
            TdsButtonColor.DANGER -> TdsColors.red600.copy(alpha = 0.16f)
            TdsButtonColor.LIGHT -> TdsColors.white.copy(alpha = 0.28f)
        }
    }

    val contentColor = when (resolvedStyle) {
        TdsButtonStyle.FILL -> when (resolvedColor) {
            TdsButtonColor.PRIMARY,
            TdsButtonColor.DARK,
            TdsButtonColor.DANGER -> TdsColors.white
            TdsButtonColor.LIGHT -> TdsColors.grey900
        }
        TdsButtonStyle.WEAK -> when (resolvedColor) {
            TdsButtonColor.PRIMARY -> TdsColors.blue700
            TdsButtonColor.DARK -> TdsColors.grey800
            TdsButtonColor.DANGER -> TdsColors.red600
            TdsButtonColor.LIGHT -> TdsColors.white
        }
    }

    val backgroundColor by animateColorAsState(
        targetValue = if (isPressed && isInteractive) pressedBg else baseBg,
        animationSpec = tween(durationMillis = 100),
        label = "tdsButtonBg"
    )

    val shape = RoundedCornerShape(size.cornerRadius)
    val displayModifier = when (display) {
        TdsButtonDisplay.INLINE -> Modifier
        TdsButtonDisplay.BLOCK,
        TdsButtonDisplay.FULL -> Modifier.fillMaxWidth()
    }

    Box(
        modifier = modifier
            .then(displayModifier)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.34f
            }
            .height(size.height)
            .clip(shape)
            .background(backgroundColor)
            .semantics {
                role = Role.Button
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
                }
                if (loading) {
                    this.stateDescription = "작업 중"
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = isInteractive,
                onClick = onClick
            )
            .padding(horizontal = size.horizontalPadding),
        contentAlignment = Alignment.Center
    ) {
        // Keep label layout always measured so button width never jumps when loading = true
        Row(
            modifier = Modifier.alpha(if (loading) 0f else 1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(size.iconSize)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = text,
                color = contentColor,
                fontSize = size.fontSize,
                fontWeight = if (size == TdsButtonSize.SMALL || size == TdsButtonSize.MEDIUM) {
                    FontWeight.SemiBold
                } else {
                    FontWeight.Bold
                },
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (loading) {
            TdsThreeDotLoader(color = contentColor)
        }
    }
}

@Composable
private fun TdsThreeDotLoader(color: Color) {
    val transition = rememberInfiniteTransition(label = "tdsButtonDots")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tdsDotsPhase"
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(3) { index ->
            val wave = ((sin(phase - index * 0.9f) + 1f) / 2f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .graphicsLayer {
                        val dotScale = 0.72f + 0.34f * wave
                        scaleX = dotScale
                        scaleY = dotScale
                        alpha = 0.35f + 0.65f * wave
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Core TDS Component #1: Badge
 * Descriptive status metadata supporting `variant` ("fill" | "weak"),
 * `size` ("xsmall" | "small" | "medium" | "large"), and
 * `color` ("blue" | "teal" | "green" | "red" | "yellow" | "elephant").
 */
@Composable
internal fun TdsBadge(
    text: String,
    tone: TdsBadgeTone = TdsBadgeTone.PRIMARY,
    modifier: Modifier = Modifier,
    color: TdsBadgeColor = tone.toBadgeColor(),
    variant: TdsBadgeVariant = TdsBadgeVariant.WEAK,
    size: TdsBadgeSize = TdsBadgeSize.SMALL,
    showDot: Boolean = false,
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null
) {
    val (bg, fg, dotColor) = resolveBadgeColors(color, variant)
    val shape = RoundedCornerShape(size.cornerRadius)
    val baseModifier = modifier
        .then(if (onClick != null) Modifier.minimumInteractiveComponentSize() else Modifier)
        .clip(shape)
        .background(bg)
        .then(
            if (onClick != null) {
                Modifier.clickable(role = Role.Button, onClick = onClick)
            } else {
                Modifier
            }
        )
        .then(
            if (contentDescription != null) {
                Modifier.semantics { this.contentDescription = contentDescription }
            } else {
                Modifier
            }
        )
        .padding(horizontal = size.horizontalPadding, vertical = size.verticalPadding)

    Row(
        modifier = baseModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(size.dotSize)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Text(
            text = text,
            color = fg,
            fontSize = size.fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Calm surface container for hero translation cards and highlighted callouts.
 * Defaults to borderless soft grey50/grey100 or subtle hairline rather than heavy boxed outlines.
 */
@Composable
internal fun TdsCard(
    modifier: Modifier = Modifier,
    containerColor: Color = TdsColors.grey50,
    borderColor: Color = Color.Transparent,
    borderWidth: Dp = 0.dp,
    cornerRadius: Dp = TdsRadius.xl,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.985f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "tdsCardScale"
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(containerColor)
            .then(
                if (borderWidth > 0.dp && borderColor != Color.Transparent) {
                    Modifier.border(width = borderWidth, color = borderColor, shape = shape)
                } else {
                    Modifier
                }
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        horizontalAlignment = horizontalAlignment,
        content = content
    )
}

@Composable
internal fun TdsFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: TdsBadgeTone = TdsBadgeTone.PRIMARY
) {
    val bgColor = if (selected) {
        when (tone) {
            TdsBadgeTone.SUCCESS -> TdsColors.blue500
            else -> TdsColors.grey900
        }
    } else {
        TdsColors.grey100
    }
    val textColor = if (selected) TdsColors.white else TdsColors.grey700
    val shape = RoundedCornerShape(TdsRadius.pill)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 34.dp)
            .clip(shape)
            .background(bgColor)
            .semantics {
                this.selected = selected
                this.role = Role.Tab
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
internal fun tdsTextFieldColors(
    focusedBorderColor: Color = TdsColors.blue500
): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = focusedBorderColor,
    unfocusedBorderColor = TdsColors.grey200,
    focusedTextColor = TdsColors.grey900,
    unfocusedTextColor = TdsColors.grey900,
    focusedPlaceholderColor = TdsColors.grey400,
    unfocusedPlaceholderColor = TdsColors.grey400,
    focusedLabelColor = focusedBorderColor,
    unfocusedLabelColor = TdsColors.grey600,
    cursorColor = focusedBorderColor,
    focusedContainerColor = TdsColors.grey50,
    unfocusedContainerColor = TdsColors.grey50
)
