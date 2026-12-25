package com.onetouch.translator.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Official TDS (Toss Design System) Mobile color palette tokens.
 */
object TdsColors {
    // Brand / Primary
    val blue500 = Color(0xFF3182F6)
    val blue600 = Color(0xFF2272EB)
    val blue700 = Color(0xFF1B64DA)
    val blue100 = Color(0xFFC9E2FF)
    val blue50 = Color(0xFFE8F3FF)

    // Neutral / Grey
    val grey900 = Color(0xFF191F28)
    val grey800 = Color(0xFF333D4B)
    val grey700 = Color(0xFF4E5968)
    val grey600 = Color(0xFF6B7684)
    val grey500 = Color(0xFF8B95A1)
    val grey400 = Color(0xFFB0B8C1)
    val grey300 = Color(0xFFD1D6DB)
    val grey200 = Color(0xFFE5E8EB)
    val grey100 = Color(0xFFF2F4F6)
    val grey50 = Color(0xFFF9FAFB)

    // Canvas & Surfaces
    val white = Color(0xFFFFFFFF)
    val canvasLayered = grey100
    val darkViewport = Color(0xFF10141A)

    // Semantic
    val green500 = Color(0xFF03B26C)
    val green600 = Color(0xFF029359)
    val green50 = Color(0xFFE5F8F0)

    val red600 = Color(0xFFE42939)
    val red50 = Color(0xFFFFECEE)

    val yellow500 = Color(0xFFFFC342)
    val orange600 = Color(0xFFD97706)
    val yellow50 = Color(0xFFFFF6E0)
}

/**
 * Corner radius scale aligned with TDS Mobile components.
 */
object TdsRadius {
    val xs: Dp = 8.dp
    val sm: Dp = 10.dp
    val md: Dp = 14.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val sheet: Dp = 24.dp
    val pill: Dp = 999.dp
}

/**
 * Spacing tokens favoring generous 16-20dp gutters.
 */
object TdsSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
}

/**
 * TDS Mobile button size specification.
 */
enum class TdsButtonSize(
    val height: Dp,
    val cornerRadius: Dp,
    val horizontalPadding: Dp,
    val fontSize: TextUnit,
    val iconSize: Dp
) {
    XLARGE(height = 56.dp, cornerRadius = 16.dp, horizontalPadding = 20.dp, fontSize = 17.sp, iconSize = 20.dp),
    LARGE(height = 48.dp, cornerRadius = 14.dp, horizontalPadding = 16.dp, fontSize = 15.sp, iconSize = 18.dp),
    MEDIUM(height = 38.dp, cornerRadius = 10.dp, horizontalPadding = 14.dp, fontSize = 13.sp, iconSize = 16.dp),
    SMALL(height = 32.dp, cornerRadius = 8.dp, horizontalPadding = 10.dp, fontSize = 12.sp, iconSize = 14.dp)
}

/**
 * TDS Mobile button visual style variants.
 */
enum class TdsButtonVariant {
    FILL_PRIMARY,
    WEAK_PRIMARY,
    OUTLINE_NEUTRAL,
    WEAK_NEUTRAL,
    FILL_SUCCESS,
    WEAK_SUCCESS,
    WEAK_DANGER,
    WEAK_WARNING
}

/**
 * Semantic tone used across TDS badges, status pills, and filter chips.
 */
enum class TdsBadgeTone {
    PRIMARY,
    SUCCESS,
    WARNING,
    DANGER,
    NEUTRAL
}
