package com.onetouch.translator.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onetouch.translator.ui.theme.TdsAssetIcon
import com.onetouch.translator.ui.theme.TdsAssetSize
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeColor
import com.onetouch.translator.ui.theme.TdsBadgeSize
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsBorder
import com.onetouch.translator.ui.theme.TdsBorderVariant
import com.onetouch.translator.ui.theme.TdsBottomCTADouble
import com.onetouch.translator.ui.theme.TdsBottomCTASingle
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonColor
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonStyle
import com.onetouch.translator.ui.theme.TdsCard
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsIconButtonVariant
import com.onetouch.translator.ui.theme.TdsListHeader
import com.onetouch.translator.ui.theme.TdsListRow
import com.onetouch.translator.ui.theme.TdsListRowBorder
import com.onetouch.translator.ui.theme.TdsListRowIconButton
import com.onetouch.translator.ui.theme.TdsListRowTexts
import com.onetouch.translator.ui.theme.TdsListRowVerticalPadding
import com.onetouch.translator.ui.theme.TdsParagraph
import com.onetouch.translator.ui.theme.TdsRadius
import com.onetouch.translator.ui.theme.TdsTab
import com.onetouch.translator.ui.theme.TdsTabItemData
import com.onetouch.translator.ui.theme.TdsTabSize
import com.onetouch.translator.ui.theme.TdsTop
import com.onetouch.translator.ui.theme.TdsTypographyToken
import com.onetouch.translator.ui.theme.tdsTextFieldColors
import com.onetouch.translator.vision.MenuBillItem
import com.onetouch.translator.vision.MenuBillSummary
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Mode 2 UI: Hybrid Menu Auto-Calculator built with official Apps in Toss TDS components:
 * `Top`, `Tab` (fluid category underline tabs), `ListHeader`, `ListRow`, `Border`, and `BottomCTA`.
 */
@Composable
internal fun MenuCalculatorContent(
    state: MenuCalculatorUiState,
    isOnline: Boolean,
    hasGeminiApiKey: Boolean,
    onAddMenuCamera: () -> Unit,
    onAddMenuGallery: () -> Unit,
    onForceOfflineCropCamera: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onToggleSelectedOnly: () -> Unit,
    onIncrement: (String) -> Unit,
    onDecrement: (String) -> Unit,
    onEditItem: (id: String, translatedName: String, price: Long) -> Unit,
    onDeleteItem: (String) -> Unit,
    onSpeakOriginal: (String) -> Unit,
    onSendToTranslator: (CrossTabTranslationDraft) -> Unit,
    onResetQuantities: () -> Unit,
    onClearAll: () -> Unit,
    onSetSplitCount: (Int) -> Unit,
    onDismissError: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenChangeCalculator: (Long) -> Unit
) {
    var editingItem by remember { mutableStateOf<MenuBillItem?>(null) }
    var showBillSheet by remember { mutableStateOf(false) }

    val summary = state.billSummary
    val onlineReady = isOnline && hasGeminiApiKey
    val modeTitle = when {
        onlineReady -> "Gemini Vision 전체 메뉴 자동 추출"
        !isOnline -> "Gemma 4 온디바이스 크롭 추출"
        else -> "Gemma 4 온디바이스 크롭 모드 (API 키 불필요)"
    }
    val modeSubtitle = when {
        onlineReady -> "메뉴판 전체를 찍으면 한국어 이름과 가격을 한 번에 정리해요."
        !isOnline -> "3~5개 메뉴씩 잘라 찍으면 목록에 차례대로 추가할 수 있어요."
        else -> "설정에서 Gemini API 키를 등록하면 전체 메뉴 자동 인식도 쓸 수 있어요."
    }
    val modeTone = if (onlineReady) TdsBadgeTone.PRIMARY else TdsBadgeTone.WARNING

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
    ) {
        if (state.isParsing) {
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = TdsColors.blue50,
                    cornerRadius = TdsRadius.md,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.5.dp,
                            color = TdsColors.blue500
                        )
                        TdsParagraph(
                            text = state.parsingStatusText.ifBlank { "메뉴판을 분석하고 있어요..." },
                            typography = TdsTypographyToken.T7,
                            fontWeight = FontWeight.SemiBold,
                            color = TdsColors.blue700
                        )
                    }
                }
            }
        }

        state.errorBanner?.let { banner ->
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = TdsColors.red50,
                    cornerRadius = TdsRadius.md,
                    contentPadding = PaddingValues(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TdsParagraph(
                            text = banner,
                            typography = TdsTypographyToken.T7,
                            color = TdsColors.grey900,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = CloseVector,
                                contentDescription = "닫기",
                                tint = TdsColors.grey600,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        if (state.items.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                TdsTop(
                    title = "베트남어 메뉴판을 찍으면\n주문서와 계산서를 만들어요",
                    titleTypography = TdsTypographyToken.T3,
                    upperGap = 18.dp,
                    lowerGap = 14.dp,
                    upper = {
                        TdsAssetIcon(
                            icon = ReceiptVector,
                            tint = TdsColors.blue500,
                            backgroundColor = TdsColors.blue50,
                            size = TdsAssetSize.LARGE
                        )
                    },
                    subtitleTopBadges = {
                        TdsBadge(
                            text = if (onlineReady) "온라인 전체 추출 준비됨" else "오프라인 크롭 추출 가능",
                            tone = modeTone
                        )
                    },
                    subtitleBottom = "원화 환산 금액과 직원에게 바로 보여줄 베트남어 주문서를 자동으로 준비해요."
                )

                TdsBorder(variant = TdsBorderVariant.HEIGHT16)

                TdsListHeader(
                    description = "인식 방식",
                    title = "상황에 맞게 메뉴를 추가할 수 있어요"
                )

                TdsListRow(
                    left = {
                        TdsAssetIcon(
                            icon = CpuGpuVector,
                            tint = if (onlineReady) TdsColors.blue500 else TdsColors.orange600,
                            backgroundColor = if (onlineReady) TdsColors.blue50 else TdsColors.yellow50,
                            size = TdsAssetSize.SMALL
                        )
                    },
                    contents = {
                        TdsListRowTexts(
                            top = modeTitle,
                            bottom = modeSubtitle,
                            topTypography = TdsTypographyToken.T6
                        )
                    },
                    withArrow = true,
                    onClick = onOpenSettings
                )

                TdsListRow(
                    border = TdsListRowBorder.INDENTED,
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
                            top = "오프라인 크롭으로 3~5개만 찍기",
                            bottom = "데이터가 느릴 때도 Gemma 4로 정확하게 읽을 수 있어요",
                            topTypography = TdsTypographyToken.T6
                        )
                    },
                    disabled = state.isParsing,
                    withArrow = true,
                    onClick = onForceOfflineCropCamera
                )
            }

            TdsBottomCTADouble(
                leftWeight = 0.85f,
                rightWeight = 1.4f,
                leftButton = { mod ->
                    TdsButton(
                        text = "갤러리",
                        onClick = onAddMenuGallery,
                        enabled = !state.isParsing,
                        size = TdsButtonSize.XLARGE,
                        color = TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK,
                        leadingIcon = ImageGalleryVector,
                        modifier = mod
                    )
                },
                rightButton = { mod ->
                    TdsButton(
                        text = "메뉴판 촬영하기",
                        onClick = onAddMenuCamera,
                        enabled = !state.isParsing,
                        size = TdsButtonSize.XLARGE,
                        color = TdsButtonColor.PRIMARY,
                        style = TdsButtonStyle.FILL,
                        leadingIcon = CameraVector,
                        modifier = mod
                    )
                }
            )
        } else {
            // Populated menu list header with quick add / clear actions
            TdsListHeader(
                description = modeTitle,
                title = "인식된 메뉴 ${state.items.size}개",
                horizontalPadding = 20.dp,
                rightContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TdsButton(
                            text = "+ 더 찍기",
                            onClick = onAddMenuCamera,
                            enabled = !state.isParsing,
                            size = TdsButtonSize.SMALL,
                            color = TdsButtonColor.PRIMARY,
                            style = TdsButtonStyle.WEAK
                        )
                        TdsButton(
                            text = "갤러리",
                            onClick = onAddMenuGallery,
                            enabled = !state.isParsing,
                            size = TdsButtonSize.SMALL,
                            color = TdsButtonColor.DARK,
                            style = TdsButtonStyle.WEAK
                        )
                        TdsButton(
                            text = "비우기",
                            onClick = onClearAll,
                            enabled = !state.isParsing,
                            size = TdsButtonSize.SMALL,
                            color = TdsButtonColor.DANGER,
                            style = TdsButtonStyle.WEAK
                        )
                    }
                }
            )

            // Core TDS #10: Fluid Underline Tab for category & selected-order filtering
            val tabEntries = remember(state.categories, summary.selectedItemCount) {
                buildList {
                    add(
                        TdsTabItemData(
                            label = "담은 메뉴 ${summary.selectedItemCount}",
                            redBean = summary.hasReviewNeededInSelection
                        )
                    )
                    state.categories.forEach { cat ->
                        add(TdsTabItemData(label = cat))
                    }
                }
            }
            val selectedTabIndex = if (state.showSelectedOnly) {
                0
            } else {
                val catIdx = state.categories.indexOf(state.selectedCategory)
                if (catIdx >= 0) catIdx + 1 else 1.coerceAtMost(tabEntries.lastIndex)
            }

            TdsTab(
                items = tabEntries,
                selectedIndex = selectedTabIndex,
                size = TdsTabSize.SMALL,
                fluid = true,
                horizontalPadding = 20.dp,
                onSelect = { index ->
                    if (index == 0) {
                        if (!state.showSelectedOnly) {
                            onToggleSelectedOnly()
                        }
                    } else {
                        val category = state.categories.getOrNull(index - 1) ?: return@TdsTab
                        if (state.showSelectedOnly) {
                            onToggleSelectedOnly()
                        }
                        onSelectCategory(category)
                    }
                }
            )

            val visibleItems = state.filteredItems
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (visibleItems.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp, horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            TdsParagraph(
                                text = if (state.showSelectedOnly) {
                                    "아직 담은 메뉴가 없어요. + 버튼을 눌러 담아보세요."
                                } else {
                                    "선택한 분류에 해당하는 메뉴가 없어요."
                                },
                                typography = TdsTypographyToken.T6,
                                color = TdsColors.grey500,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    itemsIndexed(visibleItems, key = { _, it -> it.id }) { index, item ->
                        MenuItemListRow(
                            item = item,
                            showIndentedBorder = index > 0,
                            currency = state.currency,
                            krwPer1000Vnd = state.krwPer1000Vnd,
                            onIncrement = { onIncrement(item.id) },
                            onDecrement = { onDecrement(item.id) },
                            onEdit = { editingItem = item },
                            onSpeakOriginal = { onSpeakOriginal(item.originalName) },
                            onSendToTranslator = {
                                buildMenuItemTranslationDraft(item)?.let(onSendToTranslator)
                            }
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(8.dp)) }
            }

            // Core TDS #3: BottomCTA.Single with topAccessory bill summary
            StickyBillSummaryCTA(
                summary = summary,
                onOpenBillSheet = { showBillSheet = true }
            )
        }
    }

    editingItem?.let { item ->
        EditMenuItemDialog(
            item = item,
            currency = state.currency,
            onSave = { name, price ->
                onEditItem(item.id, name, price)
                editingItem = null
            },
            onDelete = {
                onDeleteItem(item.id)
                editingItem = null
            },
            onDismiss = { editingItem = null }
        )
    }

    if (showBillSheet) {
        OrderBillBottomSheet(
            selectedItems = state.items.filter { it.quantity > 0 },
            summary = summary,
            onSetSplitCount = onSetSplitCount,
            onResetQuantities = {
                onResetQuantities()
                showBillSheet = false
            },
            onSpeakOrder = onSpeakOriginal,
            onSendOrderToTranslator = { draft ->
                showBillSheet = false
                onSendToTranslator(draft)
            },
            onOpenChangeCalculator = { amountVnd ->
                showBillSheet = false
                onOpenChangeCalculator(amountVnd)
            },
            onDismiss = { showBillSheet = false }
        )
    }
}

@Composable
private fun MenuItemListRow(
    item: MenuBillItem,
    showIndentedBorder: Boolean,
    currency: String,
    krwPer1000Vnd: Double,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    onEdit: () -> Unit,
    onSpeakOriginal: () -> Unit,
    onSendToTranslator: () -> Unit
) {
    val isSelected = item.quantity > 0
    val krwApprox = if (currency.equals("VND", ignoreCase = true) && item.price > 0L) {
        ((item.price / 1000.0) * krwPer1000Vnd).roundToLong()
    } else {
        0L
    }

    TdsListRow(
        border = if (showIndentedBorder) TdsListRowBorder.INDENTED else TdsListRowBorder.NONE,
        containerColor = if (isSelected) TdsColors.blue50.copy(alpha = 0.4f) else TdsColors.white,
        verticalPadding = TdsListRowVerticalPadding.LARGE,
        contents = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsBadge(
                        text = item.category,
                        color = TdsBadgeColor.ELEPHANT,
                        size = TdsBadgeSize.XSMALL
                    )
                    if (item.needsReview) {
                        TdsBadge(
                            text = "가격 확인",
                            color = TdsBadgeColor.YELLOW,
                            size = TdsBadgeSize.XSMALL
                        )
                    }
                }

                TdsParagraph(
                    text = item.translatedName,
                    typography = TdsTypographyToken.T5,
                    fontWeight = FontWeight.Bold,
                    color = TdsColors.grey900
                )

                TdsParagraph(
                    text = item.originalName,
                    typography = TdsTypographyToken.T7,
                    color = TdsColors.grey600
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsParagraph(
                        text = if (item.price > 0L) {
                            "${formatNumber(item.price)} $currency"
                        } else {
                            "가격 확인 필요"
                        },
                        typography = TdsTypographyToken.T6,
                        fontWeight = FontWeight.Bold,
                        color = if (item.price > 0L) TdsColors.grey900 else TdsColors.orange600
                    )
                    if (krwApprox > 0L) {
                        TdsParagraph(
                            text = "약 ${formatNumber(krwApprox)}원",
                            typography = TdsTypographyToken.T7,
                            fontWeight = FontWeight.Medium,
                            color = TdsColors.blue600
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsListRowIconButton(
                        icon = VolumeUpVector,
                        contentDescription = "베트남어 발음 듣기",
                        onClick = onSpeakOriginal,
                        variant = TdsIconButtonVariant.CLEAR,
                        tint = TdsColors.grey600,
                        iconSize = 16.dp
                    )
                    TdsListRowIconButton(
                        icon = SendTranslateVector,
                        contentDescription = "번역 탭으로 보내기",
                        onClick = onSendToTranslator,
                        variant = TdsIconButtonVariant.CLEAR,
                        tint = TdsColors.grey600,
                        iconSize = 16.dp
                    )
                    TdsListRowIconButton(
                        icon = EditVector,
                        contentDescription = "항목 수정",
                        onClick = onEdit,
                        variant = TdsIconButtonVariant.CLEAR,
                        tint = TdsColors.grey600,
                        iconSize = 15.dp
                    )
                }
            }
        },
        right = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (item.quantity > 0) TdsColors.white else TdsColors.grey100)
                        .border(1.dp, TdsColors.grey200, CircleShape)
                        .clickable(enabled = item.quantity > 0, onClick = onDecrement),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MinusVector,
                        contentDescription = "수량 줄이기",
                        tint = if (item.quantity > 0) TdsColors.grey900 else TdsColors.grey400,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Text(
                    text = item.quantity.toString(),
                    color = if (item.quantity > 0) TdsColors.blue600 else TdsColors.grey600,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(22.dp),
                    textAlign = TextAlign.Center
                )

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(TdsColors.blue500)
                        .clickable(onClick = onIncrement),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PlusVector,
                        contentDescription = "수량 늘리기",
                        tint = TdsColors.white,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    )
}

@Composable
private fun StickyBillSummaryCTA(
    summary: MenuBillSummary,
    onOpenBillSheet: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(TdsColors.white)) {
        TdsBorder(variant = TdsBorderVariant.FULL)
        TdsBottomCTASingle(
            text = if (summary.totalQuantity > 0) {
                "주문서 · 계산서 보기 (${summary.totalQuantity}개)"
            } else {
                "메뉴를 담아 주세요"
            },
            onClick = onOpenBillSheet,
            enabled = summary.totalQuantity > 0,
            leadingIcon = ReceiptVector,
            topAccessory = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TdsParagraph(
                            text = "선택 합계",
                            typography = TdsTypographyToken.T7,
                            fontWeight = FontWeight.SemiBold,
                            color = TdsColors.grey600
                        )
                        if (summary.hasReviewNeededInSelection) {
                            TdsBadge(
                                text = "가격 확인 포함",
                                color = TdsBadgeColor.YELLOW,
                                size = TdsBadgeSize.XSMALL
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (summary.estimatedKrw > 0L) {
                            TdsParagraph(
                                text = "약 ${formatNumber(summary.estimatedKrw)}원",
                                typography = TdsTypographyToken.T7,
                                fontWeight = FontWeight.SemiBold,
                                color = TdsColors.blue600
                            )
                        }
                        TdsParagraph(
                            text = "${formatNumber(summary.totalPriceVnd)} ${summary.currency}",
                            typography = TdsTypographyToken.T5,
                            fontWeight = FontWeight.Bold,
                            color = TdsColors.grey900
                        )
                    }
                }
            }
        )
    }
}

@Composable
private fun EditMenuItemDialog(
    item: MenuBillItem,
    currency: String,
    onSave: (translatedName: String, price: Long) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var nameDraft by remember(item.id) { mutableStateOf(item.translatedName) }
    var priceDraft by remember(item.id) { mutableStateOf(if (item.price > 0L) item.price.toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TdsColors.white,
        shape = RoundedCornerShape(TdsRadius.sheet),
        titleContentColor = TdsColors.grey900,
        textContentColor = TdsColors.grey700,
        title = {
            TdsParagraph(
                text = "메뉴 정보 수정",
                typography = TdsTypographyToken.T4,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TdsParagraph(
                    text = "원문: ${item.originalName}",
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.Medium,
                    color = TdsColors.blue600
                )
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("한국어 메뉴 이름") },
                    singleLine = true,
                    colors = tdsTextFieldColors(),
                    shape = RoundedCornerShape(TdsRadius.md)
                )
                OutlinedTextField(
                    value = priceDraft,
                    onValueChange = { input -> priceDraft = input.filter { it.isDigit() } },
                    label = { Text("가격 ($currency 숫자)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = tdsTextFieldColors(),
                    shape = RoundedCornerShape(TdsRadius.md)
                )
            }
        },
        confirmButton = {
            TdsButton(
                text = "저장하기",
                onClick = {
                    val parsedPrice = priceDraft.toLongOrNull() ?: 0L
                    onSave(nameDraft, parsedPrice)
                },
                size = TdsButtonSize.MEDIUM,
                color = TdsButtonColor.PRIMARY,
                style = TdsButtonStyle.FILL
            )
        },
        dismissButton = {
            // Apps in Toss UX Writing Guide: Dialog left button uses "닫기" rather than "취소".
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) {
                    Text("닫기", color = TdsColors.grey600, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onDelete) {
                    Text("삭제", color = TdsColors.red600, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderBillBottomSheet(
    selectedItems: List<MenuBillItem>,
    summary: MenuBillSummary,
    onSetSplitCount: (Int) -> Unit,
    onResetQuantities: () -> Unit,
    onSpeakOrder: (String) -> Unit,
    onSendOrderToTranslator: (CrossTabTranslationDraft) -> Unit,
    onOpenChangeCalculator: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isFlipped by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (isFlipped) 180f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "orderFlip"
    )

    val vietnameseOrderText = remember(selectedItems) {
        buildString {
            appendLine("Cho tôi gọi món:")
            selectedItems.forEach { item ->
                appendLine("- ${item.originalName} x ${item.quantity}")
            }
        }.trim()
    }
    val orderTranslationDraft = remember(selectedItems) {
        buildMenuOrderTranslationDraft(selectedItems)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = TdsColors.white,
        contentColor = TdsColors.grey900,
        shape = RoundedCornerShape(topStart = TdsRadius.sheet, topEnd = TdsRadius.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TdsParagraph(
                    text = "주문서 · 자동 계산서",
                    typography = TdsTypographyToken.T4,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = CloseVector, contentDescription = "닫기", tint = TdsColors.grey600)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Show-to-staff Vietnamese order card with 180° flip
            Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                TdsCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { rotationZ = rotation },
                    containerColor = TdsColors.blue50,
                    cornerRadius = TdsRadius.lg,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TdsParagraph(
                        text = "Cho tôi gọi món: (직원에게 보여주세요)",
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.Bold,
                        color = TdsColors.blue700
                    )
                    selectedItems.forEach { item ->
                        TdsParagraph(
                            text = "• ${item.originalName}  × ${item.quantity}",
                            typography = TdsTypographyToken.T5,
                            fontWeight = FontWeight.Bold,
                            color = TdsColors.grey900
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TdsButton(
                    text = "베트남어 주문 읽기",
                    onClick = { onSpeakOrder(vietnameseOrderText) },
                    size = TdsButtonSize.MEDIUM,
                    color = TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.FILL,
                    leadingIcon = VolumeUpVector,
                    modifier = Modifier.weight(1.3f)
                )
                TdsButton(
                    text = if (isFlipped) "원래대로" else "180° 뒤집기",
                    onClick = { isFlipped = !isFlipped },
                    size = TdsButtonSize.MEDIUM,
                    color = if (isFlipped) TdsButtonColor.PRIMARY else TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK,
                    leadingIcon = FlipVector,
                    modifier = Modifier.weight(1f)
                )
            }

            if (orderTranslationDraft != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    TdsButton(
                        text = "주문 문구 번역 탭으로 보내기",
                        onClick = { onSendOrderToTranslator(orderTranslationDraft) },
                        size = TdsButtonSize.MEDIUM,
                        color = TdsButtonColor.PRIMARY,
                        style = TdsButtonStyle.WEAK,
                        leadingIcon = SendTranslateVector,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            val amountForWallet = if (summary.splitCount > 1) summary.perPersonVnd else summary.totalPriceVnd
            if (amountForWallet > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    TdsButton(
                        text = if (summary.splitCount > 1) {
                            "1인 금액(${formatNumber(amountForWallet)}동) 지불 방법 보기"
                        } else {
                            "지갑 잔돈으로 지불 방법 보기"
                        },
                        onClick = { onOpenChangeCalculator(amountForWallet) },
                        size = TdsButtonSize.MEDIUM,
                        color = TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK,
                        leadingIcon = WalletVector,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            TdsBorder(variant = TdsBorderVariant.HEIGHT16, height = 10.dp)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 150.dp)
            ) {
                itemsIndexed(selectedItems, key = { _, it -> "bill_${it.id}" }) { index, item ->
                    TdsListRow(
                        border = if (index > 0) TdsListRowBorder.INDENTED else TdsListRowBorder.NONE,
                        verticalPadding = TdsListRowVerticalPadding.SMALL,
                        contents = {
                            TdsParagraph(
                                text = "${item.translatedName} × ${item.quantity}",
                                typography = TdsTypographyToken.T7,
                                color = TdsColors.grey700
                            )
                        },
                        right = {
                            TdsParagraph(
                                text = "${formatNumber(item.price * item.quantity)} ${summary.currency}",
                                typography = TdsTypographyToken.T7,
                                fontWeight = FontWeight.SemiBold,
                                color = TdsColors.grey900
                            )
                        }
                    )
                }
            }

            TdsBorder(variant = TdsBorderVariant.PADDING24)

            TdsListRow(
                verticalPadding = TdsListRowVerticalPadding.MEDIUM,
                contents = {
                    TdsParagraph(
                        text = "총 합계",
                        typography = TdsTypographyToken.T5,
                        fontWeight = FontWeight.Bold,
                        color = TdsColors.grey900
                    )
                },
                right = {
                    TdsListRowTexts(
                        top = "${formatNumber(summary.totalPriceVnd)} ${summary.currency}",
                        bottom = if (summary.estimatedKrw > 0L) "약 ${formatNumber(summary.estimatedKrw)}원" else null,
                        topTypography = TdsTypographyToken.T4,
                        topWeight = FontWeight.Bold,
                        topColor = TdsColors.blue600,
                        bottomColor = TdsColors.grey600,
                        alignEnd = true
                    )
                }
            )

            // 1/N Dutch-pay row using TDS ListRow
            TdsListRow(
                containerColor = TdsColors.grey50,
                verticalPadding = TdsListRowVerticalPadding.MEDIUM,
                contents = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TdsParagraph(
                            text = "1/N 나눠 내기",
                            typography = TdsTypographyToken.T7,
                            fontWeight = FontWeight.SemiBold,
                            color = TdsColors.grey800
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(TdsColors.white)
                                .border(1.dp, TdsColors.grey200, CircleShape)
                                .clickable(enabled = summary.splitCount > 1) {
                                    onSetSplitCount(summary.splitCount - 1)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = MinusVector,
                                contentDescription = "인원 줄이기",
                                tint = if (summary.splitCount > 1) TdsColors.grey900 else TdsColors.grey400,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        TdsParagraph(
                            text = "${summary.splitCount}명",
                            typography = TdsTypographyToken.T6,
                            fontWeight = FontWeight.Bold,
                            color = TdsColors.blue600
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(TdsColors.white)
                                .border(1.dp, TdsColors.grey200, CircleShape)
                                .clickable { onSetSplitCount(summary.splitCount + 1) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = PlusVector,
                                contentDescription = "인원 늘리기",
                                tint = TdsColors.grey900,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                },
                right = {
                    TdsListRowTexts(
                        top = "1인 ${formatNumber(summary.perPersonVnd)} ${summary.currency}",
                        bottom = if (summary.perPersonKrw > 0L) "약 ${formatNumber(summary.perPersonKrw)}원" else null,
                        topTypography = TdsTypographyToken.T7,
                        topWeight = FontWeight.Bold,
                        alignEnd = true
                    )
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            TdsBottomCTADouble(
                leftWeight = 1f,
                rightWeight = 1.15f,
                leftButton = { mod ->
                    TdsButton(
                        text = "담은 수량 비우기",
                        onClick = onResetQuantities,
                        size = TdsButtonSize.LARGE,
                        color = TdsButtonColor.DANGER,
                        style = TdsButtonStyle.WEAK,
                        modifier = mod
                    )
                },
                rightButton = { mod ->
                    TdsButton(
                        text = "닫기",
                        onClick = onDismiss,
                        size = TdsButtonSize.LARGE,
                        color = TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK,
                        modifier = mod
                    )
                }
            )
        }
    }
}

internal fun formatNumber(value: Long): String {
    return NumberFormat.getNumberInstance(Locale.US).format(value)
}
