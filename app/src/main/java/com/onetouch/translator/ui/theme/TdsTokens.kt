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
    // Brand / Primary (Blue)
    val blue500 = Color(0xFF3182F6)
    val blue600 = Color(0xFF2272EB)
    val blue700 = Color(0xFF1B64DA)
    val blue100 = Color(0xFFC9E2FF)
    val blue50 = Color(0xFFE8F3FF)

    // Neutral / Grey (Elephant)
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

    // Canvas & Surfaces — TDS Mobile uses a calm white primary canvas with grey100 section dividers
    val white = Color(0xFFFFFFFF)
    val canvasWhite = white
    val canvasLayered = grey100
    val darkViewport = Color(0xFF10141A)
    val pressOverlay = Color(0x14000C1E)

    // Semantic — Green, Teal, Red, Yellow / Orange
    val green500 = Color(0xFF03B26C)
    val green600 = Color(0xFF029359)
    val green50 = Color(0xFFE5F8F0)

    val teal500 = Color(0xFF00A896)
    val teal600 = Color(0xFF008577)
    val teal50 = Color(0xFFE6F7F5)

    val red500 = Color(0xFFF04452)
    val red600 = Color(0xFFE42939)
    val red50 = Color(0xFFFFECEE)

    val yellow500 = Color(0xFFFFC342)
    val yellow600 = Color(0xFFE59A00)
    val orange600 = Color(0xFFD97706)
    val yellow50 = Color(0xFFFFF6E0)
}

/**
 * Official TDS Mobile foundation typography scale (t1 - t7).
 * Uses sp so text automatically respects the user's system font-size accessibility settings.
 */
enum class TdsTypographyToken(
    val fontSize: TextUnit,
    val lineHeight: TextUnit
) {
    T1(fontSize = 30.sp, lineHeight = 40.sp),
    T2(fontSize = 26.sp, lineHeight = 35.sp),
    T3(fontSize = 22.sp, lineHeight = 31.sp),
    T4(fontSize = 20.sp, lineHeight = 29.sp),
    T5(fontSize = 17.sp, lineHeight = 25.5.sp),
    T6(fontSize = 15.sp, lineHeight = 22.5.sp),
    T7(fontSize = 13.sp, lineHeight = 19.5.sp)
}

/**
 * Corner radius scale aligned with TDS Mobile components.
 */
object TdsRadius {
    val xxs: Dp = 6.dp
    val xs: Dp = 8.dp
    val sm: Dp = 10.dp
    val md: Dp = 14.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val sheet: Dp = 24.dp
    val pill: Dp = 999.dp
}

/**
 * Spacing tokens aligned with 375dp logical width and TDS Mobile 20-24dp horizontal gutters.
 */
object TdsSpacing {
    val xxs: Dp = 4.dp
    val xs: Dp = 8.dp
    val sm: Dp = 12.dp
    val md: Dp = 16.dp
    val lg: Dp = 20.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
}

/**
 * TDS Mobile Button size specification.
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
 * Official TDS Mobile Button color prop ("primary" | "dark" | "danger" | "light").
 */
enum class TdsButtonColor {
    PRIMARY,
    DARK,
    DANGER,
    LIGHT
}

/**
 * Official TDS Mobile Button variant prop ("fill" | "weak").
 */
enum class TdsButtonStyle {
    FILL,
    WEAK
}

/**
 * Official TDS Mobile Button display prop ("inline" | "block" | "full").
 */
enum class TdsButtonDisplay {
    INLINE,
    BLOCK,
    FULL
}

/**
 * Legacy semantic button variants mapped onto official TDS Mobile (color x variant) pairs.
 */
enum class TdsButtonVariant {
    FILL_PRIMARY,
    WEAK_PRIMARY,
    OUTLINE_NEUTRAL,
    WEAK_NEUTRAL,
    FILL_DARK,
    FILL_DANGER,
    WEAK_DANGER,
    FILL_SUCCESS,
    WEAK_SUCCESS,
    WEAK_WARNING
}

/**
 * Official TDS Mobile Badge size prop ("xsmall" | "small" | "medium" | "large").
 */
enum class TdsBadgeSize(
    val horizontalPadding: Dp,
    val verticalPadding: Dp,
    val fontSize: TextUnit,
    val cornerRadius: Dp,
    val dotSize: Dp
) {
    XSMALL(horizontalPadding = 6.dp, verticalPadding = 2.dp, fontSize = 11.sp, cornerRadius = 6.dp, dotSize = 5.dp),
    SMALL(horizontalPadding = 8.dp, verticalPadding = 3.dp, fontSize = 12.sp, cornerRadius = 6.dp, dotSize = 6.dp),
    MEDIUM(horizontalPadding = 10.dp, verticalPadding = 4.dp, fontSize = 13.sp, cornerRadius = 8.dp, dotSize = 6.dp),
    LARGE(horizontalPadding = 12.dp, verticalPadding = 5.dp, fontSize = 14.sp, cornerRadius = 8.dp, dotSize = 7.dp)
}

/**
 * Official TDS Mobile Badge variant prop ("fill" | "weak").
 */
enum class TdsBadgeVariant {
    FILL,
    WEAK
}

/**
 * Official TDS Mobile Badge color prop ("blue" | "teal" | "green" | "red" | "yellow" | "elephant").
 */
enum class TdsBadgeColor {
    BLUE,
    TEAL,
    GREEN,
    RED,
    YELLOW,
    ELEPHANT
}

/**
 * Semantic tone used across TDS badges and engine status descriptors.
 */
enum class TdsBadgeTone {
    PRIMARY,
    SUCCESS,
    WARNING,
    DANGER,
    NEUTRAL;

    fun toBadgeColor(): TdsBadgeColor = when (this) {
        PRIMARY -> TdsBadgeColor.BLUE
        SUCCESS -> TdsBadgeColor.GREEN
        WARNING -> TdsBadgeColor.YELLOW
        DANGER -> TdsBadgeColor.RED
        NEUTRAL -> TdsBadgeColor.ELEPHANT
    }
}

/**
 * Official TDS Mobile Border variant prop ("full" | "padding24" | "height16").
 */
enum class TdsBorderVariant {
    FULL,
    PADDING24,
    HEIGHT16
}

/**
 * Official TDS Mobile ListRow padding & divider specifications.
 */
enum class TdsListRowVerticalPadding(val dp: Dp) {
    SMALL(8.dp),
    MEDIUM(12.dp),
    LARGE(16.dp),
    XLARGE(24.dp)
}

enum class TdsListRowHorizontalPadding(val dp: Dp) {
    SMALL(20.dp),
    MEDIUM(24.dp)
}

enum class TdsListRowBorder {
    INDENTED,
    NONE
}

enum class TdsListRowDisabledStyle {
    TYPE1,
    TYPE2
}

/**
 * Official TDS Mobile ListHeader descriptionPosition prop ("top" | "bottom").
 */
enum class TdsDescriptionPosition {
    TOP,
    BOTTOM
}

/**
 * Official TDS Mobile Tab size prop ("large" | "small").
 */
enum class TdsTabSize(
    val height: Dp,
    val fontSize: TextUnit
) {
    LARGE(height = 48.dp, fontSize = 16.sp),
    SMALL(height = 40.dp, fontSize = 14.sp)
}

/**
 * Official TDS Mobile Asset frame shapes and sizes.
 */
enum class TdsAssetShape {
    ORIGINAL,
    SQUIRCLE,
    CARD,
    CIRCLE,
    SQUARE
}

enum class TdsAssetSize(
    val containerSize: Dp,
    val iconSize: Dp,
    val squircleRadius: Dp,
    val cardRadius: Dp
) {
    XSMALL(containerSize = 28.dp, iconSize = 16.dp, squircleRadius = 9.dp, cardRadius = 6.dp),
    SMALL(containerSize = 36.dp, iconSize = 20.dp, squircleRadius = 12.dp, cardRadius = 8.dp),
    MEDIUM(containerSize = 40.dp, iconSize = 22.dp, squircleRadius = 14.dp, cardRadius = 10.dp),
    LARGE(containerSize = 48.dp, iconSize = 26.dp, squircleRadius = 16.dp, cardRadius = 12.dp),
    XLARGE(containerSize = 56.dp, iconSize = 28.dp, squircleRadius = 18.dp, cardRadius = 14.dp)
}

enum class TdsAssetAccessoryPosition {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT
}

/**
 * Apps in Toss Navigation Bar theme ("light" | "dark").
 */
enum class TdsNavigationTheme {
    LIGHT,
    DARK
}

/**
 * Official TDS Mobile BottomCTA background prop ("default" | "none").
 */
enum class TdsBottomCTABackground {
    DEFAULT,
    NONE
}
