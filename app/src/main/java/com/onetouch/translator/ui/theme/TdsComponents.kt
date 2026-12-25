package com.onetouch.translator.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onetouch.translator.ui.ChevronLeftVector
import com.onetouch.translator.ui.ChevronRightVector
import com.onetouch.translator.ui.TranslateBrandVector

/**
 * Core TDS Component #9: Paragraph
 * Foundation typography text component mapped to TDS t1 - t7 tokens.
 */
@Composable
internal fun TdsParagraph(
    text: String,
    modifier: Modifier = Modifier,
    typography: TdsTypographyToken = TdsTypographyToken.T6,
    fontWeight: FontWeight = FontWeight.Normal,
    color: Color = TdsColors.grey900,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    isHeading: Boolean = false
) {
    Text(
        text = text,
        color = color,
        fontSize = typography.fontSize,
        lineHeight = typography.lineHeight,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        modifier = if (isHeading) {
            modifier.semantics { heading() }
        } else {
            modifier
        }
    )
}

/**
 * Core TDS Component #2: Border
 * Divides list rows (`FULL`, `PADDING24`) or page sections (`HEIGHT16`).
 */
@Composable
internal fun TdsBorder(
    modifier: Modifier = Modifier,
    variant: TdsBorderVariant = TdsBorderVariant.FULL,
    height: Dp = 16.dp,
    color: Color? = null
) {
    when (variant) {
        TdsBorderVariant.FULL -> {
            HorizontalDivider(
                modifier = modifier.fillMaxWidth(),
                thickness = 1.dp,
                color = color ?: TdsColors.grey100
            )
        }

        TdsBorderVariant.PADDING24 -> {
            HorizontalDivider(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                thickness = 1.dp,
                color = color ?: TdsColors.grey100
            )
        }

        TdsBorderVariant.HEIGHT16 -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .height(height)
                    .background(color ?: TdsColors.grey100)
            )
        }
    }
}

/**
 * Core TDS Component #5: Asset (Frame + Asset.Icon / Asset.Image / Asset.Text)
 */
@Composable
internal fun TdsAssetFrame(
    modifier: Modifier = Modifier,
    shape: TdsAssetShape = TdsAssetShape.SQUIRCLE,
    size: TdsAssetSize = TdsAssetSize.MEDIUM,
    backgroundColor: Color = TdsColors.grey100,
    accessory: (@Composable () -> Unit)? = null,
    accessoryPosition: TdsAssetAccessoryPosition = TdsAssetAccessoryPosition.BOTTOM_RIGHT,
    content: @Composable () -> Unit
) {
    val frameShape: Shape? = when (shape) {
        TdsAssetShape.ORIGINAL -> null
        TdsAssetShape.SQUIRCLE -> RoundedCornerShape(size.squircleRadius)
        TdsAssetShape.CARD -> RoundedCornerShape(size.cardRadius)
        TdsAssetShape.CIRCLE -> CircleShape
        TdsAssetShape.SQUARE -> RoundedCornerShape(4.dp)
    }

    Box(modifier = modifier.size(size.containerSize), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(size.containerSize)
                .then(
                    if (frameShape != null) {
                        Modifier
                            .clip(frameShape)
                            .background(backgroundColor)
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            content()
        }

        if (accessory != null) {
            val align = when (accessoryPosition) {
                TdsAssetAccessoryPosition.TOP_LEFT -> Alignment.TopStart
                TdsAssetAccessoryPosition.TOP_RIGHT -> Alignment.TopEnd
                TdsAssetAccessoryPosition.BOTTOM_LEFT -> Alignment.BottomStart
                TdsAssetAccessoryPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
            }
            Box(modifier = Modifier.align(align)) {
                accessory()
            }
        }
    }
}

@Composable
internal fun TdsAssetIcon(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = TdsColors.blue500,
    backgroundColor: Color = TdsColors.blue50,
    shape: TdsAssetShape = TdsAssetShape.SQUIRCLE,
    size: TdsAssetSize = TdsAssetSize.MEDIUM,
    contentDescription: String? = null,
    accessory: (@Composable () -> Unit)? = null,
    accessoryPosition: TdsAssetAccessoryPosition = TdsAssetAccessoryPosition.BOTTOM_RIGHT
) {
    TdsAssetFrame(
        modifier = modifier,
        shape = shape,
        size = size,
        backgroundColor = backgroundColor,
        accessory = accessory,
        accessoryPosition = accessoryPosition
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size.iconSize)
        )
    }
}

@Composable
internal fun TdsAssetImage(
    bitmap: ImageBitmap,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: TdsAssetShape = TdsAssetShape.SQUIRCLE,
    size: TdsAssetSize = TdsAssetSize.LARGE,
    backgroundColor: Color = TdsColors.grey100,
    contentScale: ContentScale = ContentScale.Crop
) {
    TdsAssetFrame(
        modifier = modifier,
        shape = shape,
        size = size,
        backgroundColor = backgroundColor
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = Modifier.size(size.containerSize)
        )
    }
}

@Composable
internal fun TdsAssetText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = TdsColors.blue600,
    backgroundColor: Color = TdsColors.blue50,
    shape: TdsAssetShape = TdsAssetShape.SQUIRCLE,
    size: TdsAssetSize = TdsAssetSize.SMALL
) {
    TdsAssetFrame(
        modifier = modifier,
        shape = shape,
        size = size,
        backgroundColor = backgroundColor
    ) {
        Text(
            text = text,
            color = color,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Core TDS Component #8: Navigation
 * Apps in Toss top fixed navigation bar:
 * - Left: optional back button, square/squircle brand mark + Korean service title
 * - Right: status badge / single accessory icon button in a soft circular capsule
 */
@Composable
internal fun TdsNavigation(
    title: String,
    modifier: Modifier = Modifier,
    showBrandLogo: Boolean = true,
    withBackButton: Boolean = false,
    onBackClick: (() -> Unit)? = null,
    theme: TdsNavigationTheme = TdsNavigationTheme.LIGHT,
    transparentBackground: Boolean = false,
    applyStatusBarsPadding: Boolean = true,
    subtitleBadge: (@Composable () -> Unit)? = null,
    rightAccessory: (@Composable () -> Unit)? = null
) {
    val bgColor = when {
        transparentBackground -> Color.Transparent
        theme == TdsNavigationTheme.DARK -> TdsColors.darkViewport
        else -> TdsColors.white
    }
    val fgColor = if (theme == TdsNavigationTheme.DARK) TdsColors.white else TdsColors.grey900

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor)
            .then(if (applyStatusBarsPadding) Modifier.statusBarsPadding() else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (withBackButton && onBackClick != null) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onBackClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ChevronLeftVector,
                        contentDescription = "뒤로가기",
                        tint = fgColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (showBrandLogo) {
                // Apps in Toss square brand mark with solid brand background (visible in light & dark)
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(TdsColors.blue500),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = TranslateBrandVector,
                        contentDescription = null,
                        tint = TdsColors.white,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Text(
                text = title,
                color = fgColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (subtitleBadge != null) {
                subtitleBadge()
            }
        }

        if (rightAccessory != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rightAccessory()
            }
        }
    }
}

@Composable
internal fun TdsNavigationIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    theme: TdsNavigationTheme = TdsNavigationTheme.LIGHT
) {
    val bg = if (theme == TdsNavigationTheme.DARK) {
        TdsColors.white.copy(alpha = 0.14f)
    } else {
        TdsColors.grey100
    }
    val tint = if (theme == TdsNavigationTheme.DARK) TdsColors.white else TdsColors.grey800

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(36.dp)
            .clip(CircleShape)
            .background(bg)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Core TDS Component #11: Top
 * Page-top title block supporting `upper`, `subtitleTop`, `title` (heading),
 * `subtitleBottom`, `right`, and `lower` actions.
 */
@Composable
internal fun TdsTop(
    title: String,
    modifier: Modifier = Modifier,
    titleTypography: TdsTypographyToken = TdsTypographyToken.T3,
    upperGap: Dp = 12.dp,
    lowerGap: Dp = 16.dp,
    horizontalPadding: Dp = 24.dp,
    upper: (@Composable () -> Unit)? = null,
    subtitleTop: String? = null,
    subtitleTopBadges: (@Composable () -> Unit)? = null,
    subtitleBottom: String? = null,
    right: (@Composable () -> Unit)? = null,
    lower: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = upperGap, bottom = lowerGap)
    ) {
        if (upper != null) {
            upper()
            Spacer(modifier = Modifier.height(12.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (subtitleTopBadges != null) {
                    subtitleTopBadges()
                    Spacer(modifier = Modifier.height(2.dp))
                } else if (!subtitleTop.isNullOrBlank()) {
                    TdsParagraph(
                        text = subtitleTop,
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.Medium,
                        color = TdsColors.grey600
                    )
                }

                TdsParagraph(
                    text = title,
                    typography = titleTypography,
                    fontWeight = FontWeight.Bold,
                    color = TdsColors.grey900,
                    isHeading = true
                )

                if (!subtitleBottom.isNullOrBlank()) {
                    TdsParagraph(
                        text = subtitleBottom,
                        typography = TdsTypographyToken.T6,
                        fontWeight = FontWeight.Normal,
                        color = TdsColors.grey600
                    )
                }
            }

            if (right != null) {
                Spacer(modifier = Modifier.width(12.dp))
                right()
            }
        }

        if (lower != null) {
            Spacer(modifier = Modifier.height(14.dp))
            lower()
        }
    }
}

/**
 * Core TDS Component #7: ListHeader
 * Section header above `TdsListRow` groups with `descriptionPosition` ("top" default | "bottom")
 * and optional right text or clickable right arrow action.
 */
@Composable
internal fun TdsListHeader(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    descriptionPosition: TdsDescriptionPosition = TdsDescriptionPosition.TOP,
    titleTypography: TdsTypographyToken = TdsTypographyToken.T5,
    horizontalPadding: Dp = 24.dp,
    rightText: String? = null,
    onRightClick: (() -> Unit)? = null,
    showRightArrow: Boolean = false,
    rightContent: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = 18.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (!description.isNullOrBlank() && descriptionPosition == TdsDescriptionPosition.TOP) {
                TdsParagraph(
                    text = description,
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.Medium,
                    color = TdsColors.grey600
                )
            }

            TdsParagraph(
                text = title,
                typography = titleTypography,
                fontWeight = FontWeight.Bold,
                color = TdsColors.grey800
            )

            if (!description.isNullOrBlank() && descriptionPosition == TdsDescriptionPosition.BOTTOM) {
                TdsParagraph(
                    text = description,
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.Normal,
                    color = TdsColors.grey600
                )
            }
        }

        when {
            rightContent != null -> {
                Spacer(modifier = Modifier.width(12.dp))
                rightContent()
            }

            !rightText.isNullOrBlank() -> {
                Spacer(modifier = Modifier.width(12.dp))
                Row(
                    modifier = if (onRightClick != null) {
                        Modifier
                            .clip(RoundedCornerShape(TdsRadius.xs))
                            .clickable(role = Role.Button, onClick = onRightClick)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    } else {
                        Modifier
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = rightText,
                        color = if (onRightClick != null) TdsColors.blue600 else TdsColors.grey600,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (showRightArrow) {
                        Icon(
                            imageVector = ChevronRightVector,
                            contentDescription = null,
                            tint = TdsColors.grey400,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Core TDS Component #6: ListRow (+ ListRow.Texts & ListRow.IconButton)
 * Three-region (`left`, `contents`, `right`) list item adhering to official TDS Mobile padding,
 * `indented` / `none` top divider, touch highlight, arrow affordance, and disabled styles.
 */
@Composable
internal fun TdsListRow(
    contents: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    left: (@Composable () -> Unit)? = null,
    leftAlignment: Alignment.Vertical = Alignment.CenterVertically,
    right: (@Composable () -> Unit)? = null,
    rightAlignment: Alignment.Vertical = Alignment.CenterVertically,
    border: TdsListRowBorder = TdsListRowBorder.NONE,
    verticalPadding: TdsListRowVerticalPadding = TdsListRowVerticalPadding.MEDIUM,
    horizontalPadding: TdsListRowHorizontalPadding = TdsListRowHorizontalPadding.MEDIUM,
    withArrow: Boolean = false,
    withTouchEffect: Boolean = false,
    disabled: Boolean = false,
    disabledStyle: TdsListRowDisabledStyle = TdsListRowDisabledStyle.TYPE1,
    containerColor: Color = TdsColors.white,
    onClick: (() -> Unit)? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val hasTouch = (onClick != null || withTouchEffect) && !disabled

    val targetBg = when {
        disabled && disabledStyle == TdsListRowDisabledStyle.TYPE2 -> TdsColors.grey100
        isPressed && hasTouch -> TdsColors.grey100
        else -> containerColor
    }
    val bgColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(durationMillis = 90),
        label = "tdsListRowBg"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(bgColor)
            .then(
                if (onClick != null && !disabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
    ) {
        if (border == TdsListRowBorder.INDENTED) {
            HorizontalDivider(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = horizontalPadding.dp),
                thickness = 1.dp,
                color = TdsColors.grey100
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (disabled) 0.42f else 1f }
                .padding(horizontal = horizontalPadding.dp, vertical = verticalPadding.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (left != null) {
                Box(modifier = Modifier.align(leftAlignment)) {
                    left()
                }
                Spacer(modifier = Modifier.width(14.dp))
            }

            Box(modifier = Modifier.weight(1f)) {
                contents()
            }

            if (right != null || withArrow) {
                Spacer(modifier = Modifier.width(12.dp))
                Row(
                    modifier = Modifier.align(rightAlignment),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (right != null) {
                        right()
                    }
                    if (withArrow) {
                        Icon(
                            imageVector = ChevronRightVector,
                            contentDescription = null,
                            tint = TdsColors.grey400,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TdsListRowTexts(
    top: String,
    modifier: Modifier = Modifier,
    middle: String? = null,
    bottom: String? = null,
    topColor: Color = TdsColors.grey900,
    middleColor: Color = TdsColors.grey700,
    bottomColor: Color = TdsColors.grey600,
    topTypography: TdsTypographyToken = TdsTypographyToken.T5,
    topWeight: FontWeight = FontWeight.SemiBold,
    alignEnd: Boolean = false,
    topMaxLines: Int = Int.MAX_VALUE,
    bottomMaxLines: Int = Int.MAX_VALUE
) {
    Column(
        modifier = modifier,
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        TdsParagraph(
            text = top,
            typography = topTypography,
            fontWeight = topWeight,
            color = topColor,
            textAlign = if (alignEnd) TextAlign.End else null,
            maxLines = topMaxLines,
            overflow = if (topMaxLines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip
        )
        if (!middle.isNullOrBlank()) {
            TdsParagraph(
                text = middle,
                typography = TdsTypographyToken.T6,
                fontWeight = FontWeight.Normal,
                color = middleColor,
                textAlign = if (alignEnd) TextAlign.End else null
            )
        }
        if (!bottom.isNullOrBlank()) {
            TdsParagraph(
                text = bottom,
                typography = TdsTypographyToken.T7,
                fontWeight = FontWeight.Normal,
                color = bottomColor,
                textAlign = if (alignEnd) TextAlign.End else null,
                maxLines = bottomMaxLines,
                overflow = if (bottomMaxLines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip
            )
        }
    }
}

enum class TdsIconButtonVariant {
    CLEAR,
    FILL,
    BORDER
}

@Composable
internal fun TdsListRowIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: TdsIconButtonVariant = TdsIconButtonVariant.CLEAR,
    tint: Color = TdsColors.grey700,
    backgroundColor: Color = TdsColors.grey100,
    iconSize: Dp = 18.dp
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(CircleShape)
            .then(
                when (variant) {
                    TdsIconButtonVariant.CLEAR -> Modifier
                    TdsIconButtonVariant.FILL -> Modifier.background(backgroundColor)
                    TdsIconButtonVariant.BORDER -> Modifier
                        .background(TdsColors.white)
                        .border(1.dp, TdsColors.grey200, CircleShape)
                }
            )
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Core TDS Component #10: Tab
 * In-page horizontal underline Tab component (`size = LARGE | SMALL`, `fluid = false | true`,
 * `redBean` update indicator, `Role.Tab`, and 2dp `grey900` active indicator on 1dp `grey200` baseline).
 */
internal data class TdsTabItemData(
    val label: String,
    val redBean: Boolean = false
)

@Composable
internal fun TdsTab(
    items: List<TdsTabItemData>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: TdsTabSize = TdsTabSize.LARGE,
    fluid: Boolean = false,
    itemGap: Dp = if (fluid) 20.dp else 0.dp,
    horizontalPadding: Dp = if (fluid) 24.dp else 20.dp
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(TdsColors.white)
    ) {
        if (fluid) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(itemGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    TdsTabItemCell(
                        item = item,
                        selected = index == selectedIndex,
                        size = size,
                        onClick = { onSelect(index) },
                        modifier = Modifier.width(IntrinsicSize.Max)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(itemGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    TdsTabItemCell(
                        item = item,
                        selected = index == selectedIndex,
                        size = size,
                        onClick = { onSelect(index) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = TdsColors.grey200)
    }
}

@Composable
private fun TdsTabItemCell(
    item: TdsTabItemData,
    selected: Boolean,
    size: TdsTabSize,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Per TDS Tab a11y rule: never include "탭" in contentDescription since Role.Tab already announces it.
    val a11yLabel = if (item.redBean) "${item.label} (업데이트 있음)" else item.label

    Column(
        modifier = modifier
            .height(size.height)
            .semantics(mergeDescendants = true) {
                this.role = Role.Tab
                this.selected = selected
                this.contentDescription = a11yLabel
            }
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(2.dp))
        Box(modifier = Modifier.padding(horizontal = 4.dp)) {
            Text(
                text = item.label,
                color = if (selected) TdsColors.grey900 else TdsColors.grey500,
                fontSize = size.fontSize,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
            if (item.redBean) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-2).dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(TdsColors.red500)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (selected) TdsColors.grey900 else Color.Transparent)
        )
    }
}

/**
 * Core TDS Component #3: BottomCTA (Single & Double)
 * Anchored bottom Call-to-Action container with optional top fade gradient,
 * `topAccessory`, `bottomAccessory`, and safe-area awareness.
 */
@Composable
internal fun TdsBottomCTASingle(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    color: TdsButtonColor = TdsButtonColor.PRIMARY,
    style: TdsButtonStyle = TdsButtonStyle.FILL,
    background: TdsBottomCTABackground = TdsBottomCTABackground.DEFAULT,
    hasSafeAreaPadding: Boolean = false,
    topAccessory: (@Composable () -> Unit)? = null,
    bottomAccessory: (@Composable () -> Unit)? = null
) {
    TdsBottomCTAContainer(
        modifier = modifier,
        background = background,
        hasSafeAreaPadding = hasSafeAreaPadding,
        topAccessory = topAccessory,
        bottomAccessory = bottomAccessory
    ) {
        TdsButton(
            text = text,
            onClick = onClick,
            enabled = enabled,
            loading = loading,
            size = TdsButtonSize.XLARGE,
            color = color,
            style = style,
            display = TdsButtonDisplay.FULL,
            leadingIcon = leadingIcon
        )
    }
}

@Composable
internal fun TdsBottomCTADouble(
    leftButton: @Composable (Modifier) -> Unit,
    rightButton: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
    leftWeight: Float = 1f,
    rightWeight: Float = 1.35f,
    background: TdsBottomCTABackground = TdsBottomCTABackground.DEFAULT,
    hasSafeAreaPadding: Boolean = false,
    topAccessory: (@Composable () -> Unit)? = null,
    bottomAccessory: (@Composable () -> Unit)? = null
) {
    TdsBottomCTAContainer(
        modifier = modifier,
        background = background,
        hasSafeAreaPadding = hasSafeAreaPadding,
        topAccessory = topAccessory,
        bottomAccessory = bottomAccessory
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            leftButton(Modifier.weight(leftWeight))
            rightButton(Modifier.weight(rightWeight))
        }
    }
}

@Composable
private fun TdsBottomCTAContainer(
    modifier: Modifier = Modifier,
    background: TdsBottomCTABackground,
    hasSafeAreaPadding: Boolean,
    topAccessory: (@Composable () -> Unit)?,
    bottomAccessory: (@Composable () -> Unit)?,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.fillMaxWidth()) {
        if (background == TdsBottomCTABackground.DEFAULT) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(12.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                TdsColors.white.copy(alpha = 0f),
                                TdsColors.white
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (background == TdsBottomCTABackground.DEFAULT) {
                        Modifier.background(TdsColors.white)
                    } else {
                        Modifier
                    }
                )
                .then(if (hasSafeAreaPadding) Modifier.navigationBarsPadding() else Modifier)
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (topAccessory != null) {
                topAccessory()
            }
            content()
            if (bottomAccessory != null) {
                bottomAccessory()
            }
        }
    }
}

/**
 * Mandatory Apps in Toss Floating Tabbar (`Mobile_Tabbar` per Consumer UX Guide §3).
 * - Floating full-pill white capsule (`999.dp` radius) with soft ambient elevation so it
 *   never collides visually with the host Toss main bottom bar.
 * - Supports 2 to 5 tabs (here 3: 상품 번역, 메뉴 계산서, 번역).
 * - Selected tab uses solid dark `grey900` icon + bold `grey900` label; unselected uses
 *   muted `grey400` icon + `grey600` label.
 */
internal data class TdsFloatingTabItem(
    val icon: ImageVector,
    val label: String,
    val badgeCount: Int? = null,
    val badgeIsPrimaryOrder: Boolean = false,
    val badgeAccessibilityLabel: String? = null
)

@Composable
internal fun TdsFloatingTabBar(
    items: List<TdsFloatingTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val capsuleShape = RoundedCornerShape(TdsRadius.pill)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(TdsColors.white)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 14.dp,
                    shape = capsuleShape,
                    ambientColor = TdsColors.grey900.copy(alpha = 0.14f),
                    spotColor = TdsColors.grey900.copy(alpha = 0.16f)
                )
                .clip(capsuleShape)
                .background(TdsColors.white)
                .border(width = 1.dp, color = TdsColors.grey200.copy(alpha = 0.8f), shape = capsuleShape)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                TdsFloatingTabCell(
                    item = item,
                    selected = selected,
                    onClick = { onSelect(index) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun TdsFloatingTabCell(
    item: TdsFloatingTabItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "tdsFloatingTabScale"
    )
    val iconColor by animateColorAsState(
        targetValue = if (selected) TdsColors.grey900 else TdsColors.grey400,
        animationSpec = tween(durationMillis = 150),
        label = "tdsFloatingTabIcon"
    )
    val labelColor by animateColorAsState(
        targetValue = if (selected) TdsColors.grey900 else TdsColors.grey600,
        animationSpec = tween(durationMillis = 150),
        label = "tdsFloatingTabLabel"
    )
    val a11yLabel = if (!item.badgeAccessibilityLabel.isNullOrBlank()) {
        "${item.label}, ${item.badgeAccessibilityLabel}"
    } else {
        item.label
    }

    Column(
        modifier = modifier
            .heightIn(min = 50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(TdsRadius.pill))
            .semantics(mergeDescendants = true) {
                this.role = Role.Tab
                this.selected = selected
                this.contentDescription = a11yLabel
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )

            val count = item.badgeCount
            if (count != null && count > 0) {
                val badgeBg = if (item.badgeIsPrimaryOrder) TdsColors.blue500 else TdsColors.grey700
                val displayText = if (count > 99) "99+" else count.toString()
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 12.dp, y = (-5).dp)
                        .heightIn(min = 16.dp)
                        .clip(RoundedCornerShape(TdsRadius.pill))
                        .background(badgeBg)
                        .border(1.5.dp, TdsColors.white, RoundedCornerShape(TdsRadius.pill))
                        .padding(horizontal = 4.5.dp, vertical = 0.5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = displayText,
                        color = TdsColors.white,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = item.label,
            color = labelColor,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
