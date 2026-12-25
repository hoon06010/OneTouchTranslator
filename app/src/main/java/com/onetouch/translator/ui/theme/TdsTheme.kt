package com.onetouch.translator.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TdsLightColorScheme = lightColorScheme(
    primary = TdsColors.blue500,
    onPrimary = TdsColors.white,
    primaryContainer = TdsColors.blue50,
    onPrimaryContainer = TdsColors.blue700,
    secondary = TdsColors.green500,
    onSecondary = TdsColors.white,
    secondaryContainer = TdsColors.green50,
    onSecondaryContainer = TdsColors.green600,
    error = TdsColors.red600,
    onError = TdsColors.white,
    errorContainer = TdsColors.red50,
    onErrorContainer = TdsColors.red600,
    background = TdsColors.canvasLayered,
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
        fontSize = 28.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        color = TdsColors.grey900
    ),
    headlineMedium = TextStyle(
        fontSize = 22.sp,
        lineHeight = 30.sp,
        fontWeight = FontWeight.Bold,
        color = TdsColors.grey900
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        color = TdsColors.grey900
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Bold,
        color = TdsColors.grey900
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        color = TdsColors.grey700
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
        color = TdsColors.grey700
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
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

internal fun badgeToneColors(tone: TdsBadgeTone): Triple<Color, Color, Color> = when (tone) {
    TdsBadgeTone.PRIMARY -> Triple(TdsColors.blue50, TdsColors.blue700, TdsColors.blue500)
    TdsBadgeTone.SUCCESS -> Triple(TdsColors.green50, TdsColors.green600, TdsColors.green500)
    TdsBadgeTone.WARNING -> Triple(TdsColors.yellow50, TdsColors.orange600, TdsColors.yellow500)
    TdsBadgeTone.DANGER -> Triple(TdsColors.red50, TdsColors.red600, TdsColors.red600)
    TdsBadgeTone.NEUTRAL -> Triple(TdsColors.grey100, TdsColors.grey700, TdsColors.grey500)
}

@Composable
internal fun TdsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: TdsButtonSize = TdsButtonSize.LARGE,
    variant: TdsButtonVariant = TdsButtonVariant.FILL_PRIMARY,
    leadingIcon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    contentDescription: String? = null,
    maxLines: Int = 1
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isInteractive = enabled && !loading
    val scale by animateFloatAsState(
        targetValue = if (isPressed && isInteractive) 0.97f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "tdsButtonScale"
    )

    val isFillVariant = variant == TdsButtonVariant.FILL_PRIMARY || variant == TdsButtonVariant.FILL_SUCCESS
    val baseBg = when (variant) {
        TdsButtonVariant.FILL_PRIMARY -> TdsColors.blue500
        TdsButtonVariant.WEAK_PRIMARY -> TdsColors.blue50
        TdsButtonVariant.OUTLINE_NEUTRAL -> TdsColors.white
        TdsButtonVariant.WEAK_NEUTRAL -> TdsColors.grey100
        TdsButtonVariant.FILL_SUCCESS -> TdsColors.green500
        TdsButtonVariant.WEAK_SUCCESS -> TdsColors.green50
        TdsButtonVariant.WEAK_DANGER -> TdsColors.red50
        TdsButtonVariant.WEAK_WARNING -> TdsColors.yellow50
    }
    val pressedBg = when (variant) {
        TdsButtonVariant.FILL_PRIMARY -> TdsColors.blue600
        TdsButtonVariant.WEAK_PRIMARY -> TdsColors.blue100
        TdsButtonVariant.OUTLINE_NEUTRAL -> TdsColors.grey100
        TdsButtonVariant.WEAK_NEUTRAL -> TdsColors.grey200
        TdsButtonVariant.FILL_SUCCESS -> TdsColors.green600
        TdsButtonVariant.WEAK_SUCCESS -> TdsColors.green500.copy(alpha = 0.2f)
        TdsButtonVariant.WEAK_DANGER -> TdsColors.red600.copy(alpha = 0.16f)
        TdsButtonVariant.WEAK_WARNING -> TdsColors.yellow500.copy(alpha = 0.28f)
    }
    val targetBg = when {
        !enabled -> if (isFillVariant) TdsColors.grey200 else TdsColors.grey100
        isPressed && isInteractive -> pressedBg
        else -> baseBg
    }
    val backgroundColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 110),
        label = "tdsButtonBg"
    )
    val contentColor = when {
        !enabled -> TdsColors.grey400
        variant == TdsButtonVariant.FILL_PRIMARY -> TdsColors.white
        variant == TdsButtonVariant.WEAK_PRIMARY -> TdsColors.blue700
        variant == TdsButtonVariant.OUTLINE_NEUTRAL -> TdsColors.grey800
        variant == TdsButtonVariant.WEAK_NEUTRAL -> TdsColors.grey800
        variant == TdsButtonVariant.FILL_SUCCESS -> TdsColors.white
        variant == TdsButtonVariant.WEAK_SUCCESS -> TdsColors.green600
        variant == TdsButtonVariant.WEAK_DANGER -> TdsColors.red600
        variant == TdsButtonVariant.WEAK_WARNING -> TdsColors.orange600
        else -> TdsColors.grey900
    }
    val borderColor = if (variant == TdsButtonVariant.OUTLINE_NEUTRAL) {
        if (enabled) TdsColors.grey200 else TdsColors.grey100
    } else {
        Color.Transparent
    }
    val shape = RoundedCornerShape(size.cornerRadius)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(size.height)
            .clip(shape)
            .background(backgroundColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(width = 1.dp, color = borderColor, shape = shape)
                } else {
                    Modifier
                }
            )
            .semantics {
                role = Role.Button
                if (contentDescription != null) {
                    this.contentDescription = contentDescription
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
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(size.iconSize),
                color = contentColor,
                strokeWidth = 2.dp
            )
        } else {
            Row(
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
                    fontWeight = if (size == TdsButtonSize.SMALL) FontWeight.SemiBold else FontWeight.Bold,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun TdsCard(
    modifier: Modifier = Modifier,
    containerColor: Color = TdsColors.white,
    borderColor: Color = TdsColors.grey200,
    borderWidth: Dp = 1.dp,
    cornerRadius: Dp = TdsRadius.xl,
    contentPadding: PaddingValues = PaddingValues(18.dp),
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
internal fun TdsBadge(
    text: String,
    tone: TdsBadgeTone,
    modifier: Modifier = Modifier,
    showDot: Boolean = false,
    contentDescription: String? = null,
    onClick: (() -> Unit)? = null
) {
    val (bg, fg, dotColor) = badgeToneColors(tone)
    val shape = RoundedCornerShape(TdsRadius.pill)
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
        .padding(horizontal = 10.dp, vertical = 5.dp)

    Row(
        modifier = baseModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TdsFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: TdsBadgeTone = TdsBadgeTone.PRIMARY
) {
    val (weakBg, weakFg, dotColor) = badgeToneColors(tone)
    val bgColor = if (selected) {
        when (tone) {
            TdsBadgeTone.SUCCESS -> TdsColors.green500
            TdsBadgeTone.PRIMARY -> TdsColors.grey900
            else -> dotColor
        }
    } else {
        TdsColors.white
    }
    val textColor = if (selected) TdsColors.white else TdsColors.grey700
    val borderColor = if (selected) Color.Transparent else TdsColors.grey200
    val shape = RoundedCornerShape(TdsRadius.pill)

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(bgColor)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(width = 1.dp, color = borderColor, shape = shape)
                } else {
                    Modifier
                }
            )
            .semantics {
                this.selected = selected
                this.role = Role.Tab
            }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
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
