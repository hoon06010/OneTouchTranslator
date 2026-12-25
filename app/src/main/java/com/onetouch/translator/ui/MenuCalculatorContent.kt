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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonVariant
import com.onetouch.translator.ui.theme.TdsCard
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsFilterChip
import com.onetouch.translator.ui.theme.TdsRadius
import com.onetouch.translator.ui.theme.tdsTextFieldColors
import com.onetouch.translator.vision.MenuBillItem
import com.onetouch.translator.vision.MenuBillSummary
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Mode 2 UI: Hybrid Menu Auto-Calculator.
 * - Online: Gemini Vision (`gemini-2.5-flash`) full JSON extraction (`1536px`, JPEG 80%).
 * - Offline fallback: Guidance toast + region crop + Gemma 4 E4B cumulative extraction (`+ 메뉴 더 찍기`).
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
    onOpenSettings: () -> Unit
) {
    var editingItem by remember { mutableStateOf<MenuBillItem?>(null) }
    var showBillSheet by remember { mutableStateOf(false) }

    val summary = state.billSummary
    val onlineReady = isOnline && hasGeminiApiKey
    val modeLabel = when {
        onlineReady -> "온라인 · Gemini Vision 전체 메뉴 자동 추출"
        !isOnline -> "오프라인 · Gemma 4 온디바이스 크롭 누적 추출"
        else -> "Gemma 4 온디바이스 크롭 추출 모드 (API 키·인터넷 불필요)"
    }
    val modeTone = if (onlineReady) TdsBadgeTone.SUCCESS else TdsBadgeTone.WARNING

    Column(modifier = Modifier.fillMaxSize()) {
        // Hybrid routing status + quick add actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = if (onlineReady) TdsColors.green50 else TdsColors.yellow50,
                borderColor = if (onlineReady) TdsColors.green500.copy(alpha = 0.35f) else TdsColors.yellow500.copy(alpha = 0.65f),
                cornerRadius = TdsRadius.md,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                onClick = onOpenSettings
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (onlineReady) TdsColors.green500 else TdsColors.yellow500)
                        )
                        Text(
                            text = modeLabel,
                            color = if (onlineReady) TdsColors.green600 else TdsColors.orange600,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "설정",
                        color = TdsColors.grey600,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TdsButton(
                    text = if (state.items.isEmpty()) "메뉴판 촬영하기" else "+ 메뉴 더 찍기",
                    onClick = onAddMenuCamera,
                    enabled = !state.isParsing,
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.FILL_PRIMARY,
                    leadingIcon = CameraVector,
                    modifier = Modifier.weight(1.35f)
                )

                TdsButton(
                    text = "갤러리 추가",
                    onClick = onAddMenuGallery,
                    enabled = !state.isParsing,
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.WEAK_PRIMARY,
                    leadingIcon = ImageGalleryVector,
                    modifier = Modifier.weight(1f)
                )

                if (state.items.isNotEmpty()) {
                    TdsButton(
                        text = "비우기",
                        onClick = onClearAll,
                        enabled = !state.isParsing,
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.WEAK_DANGER
                    )
                }
            }

            if (state.isParsing) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    borderColor = TdsColors.blue100,
                    cornerRadius = TdsRadius.md,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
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
                        Text(
                            text = state.parsingStatusText.ifBlank { "메뉴판을 분석하고 있어요..." },
                            color = TdsColors.grey900,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            state.errorBanner?.let { banner ->
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = TdsColors.red50,
                    borderColor = TdsColors.red600.copy(alpha = 0.4f),
                    cornerRadius = TdsRadius.md,
                    contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = banner,
                            color = TdsColors.grey900,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onDismissError, modifier = Modifier.size(36.dp)) {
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
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(TdsColors.green50),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = ReceiptVector,
                            contentDescription = null,
                            tint = TdsColors.green500,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    TdsBadge(
                        text = if (onlineReady) "Gemini Vision 준비됨" else "Gemma 4 온디바이스 크롭 모드",
                        tone = modeTone
                    )
                    Text(
                        text = "메뉴판 자동 계산서",
                        color = TdsColors.grey900,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "API 키나 인터넷 없이도 Gemma 4 온디바이스 모델만으로 영역을 크롭해 3~5개씩 누적 추출할 수 있어요. (온라인 + Gemini 키 설정 시 전체 자동 추출)",
                        color = TdsColors.grey700,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    TdsButton(
                        text = "Gemma 4 온디바이스 크롭으로 3~5개 찍기",
                        onClick = onForceOfflineCropCamera,
                        enabled = !state.isParsing,
                        size = TdsButtonSize.MEDIUM,
                        variant = TdsButtonVariant.WEAK_WARNING,
                        leadingIcon = CropVector
                    )
                }
            }
        } else {
            // In-screen filter row (visually separated from the fixed bottom 3-tab Navigation Bar).
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                item(key = "filter_selected") {
                    TdsFilterChip(
                        label = "담은 메뉴 ${summary.selectedItemCount}",
                        selected = state.showSelectedOnly,
                        tone = TdsBadgeTone.SUCCESS,
                        onClick = onToggleSelectedOnly
                    )
                }
                items(state.categories, key = { "cat_$it" }) { category ->
                    TdsFilterChip(
                        label = category,
                        selected = !state.showSelectedOnly && state.selectedCategory == category,
                        tone = TdsBadgeTone.PRIMARY,
                        onClick = { onSelectCategory(category) }
                    )
                }
            }

            val visibleItems = state.filteredItems
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibleItems.isEmpty()) {
                    item {
                        Text(
                            text = "선택한 필터에 해당하는 메뉴가 없어요.",
                            color = TdsColors.grey500,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp)
                        )
                    }
                } else {
                    items(visibleItems, key = { it.id }) { item ->
                        MenuItemCard(
                            item = item,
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
                item { Spacer(modifier = Modifier.height(6.dp)) }
            }
        }

        if (state.items.isNotEmpty()) {
            StickyBillSummaryBar(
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
            onDismiss = { showBillSheet = false }
        )
    }
}

@Composable
private fun MenuItemCard(
    item: MenuBillItem,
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

    TdsCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (isSelected) TdsColors.blue50.copy(alpha = 0.45f) else TdsColors.white,
        borderColor = when {
            isSelected -> TdsColors.blue500
            item.needsReview -> TdsColors.yellow500
            else -> TdsColors.grey200
        },
        borderWidth = if (isSelected) 1.5.dp else 1.dp,
        cornerRadius = TdsRadius.lg,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TdsBadge(text = item.category, tone = TdsBadgeTone.PRIMARY)
                if (item.needsReview) {
                    TdsBadge(text = "가격 확인", tone = TdsBadgeTone.WARNING)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSpeakOriginal,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = VolumeUpVector,
                        contentDescription = "베트남어 발음 듣기",
                        tint = TdsColors.blue500,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onSendToTranslator,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = SendTranslateVector,
                        contentDescription = "번역 탭으로 보내기",
                        tint = TdsColors.green600,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = EditVector,
                        contentDescription = "항목 수정",
                        tint = TdsColors.grey600,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        Text(
            text = item.translatedName,
            color = TdsColors.grey900,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = item.originalName,
            color = TdsColors.grey700,
            fontSize = 13.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (item.price > 0L) {
                        "${formatNumber(item.price)} $currency"
                    } else {
                        "가격 확인 필요"
                    },
                    color = if (item.price > 0L) TdsColors.grey900 else TdsColors.orange600,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (krwApprox > 0L) {
                    Text(
                        text = "약 ${formatNumber(krwApprox)}원",
                        color = TdsColors.green600,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Quantity stepper with generous touch targets
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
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
                        modifier = Modifier.size(16.dp)
                    )
                }

                Text(
                    text = item.quantity.toString(),
                    color = if (item.quantity > 0) TdsColors.blue600 else TdsColors.grey600,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(24.dp),
                    textAlign = TextAlign.Center
                )

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(TdsColors.blue500)
                        .clickable(onClick = onIncrement),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PlusVector,
                        contentDescription = "수량 늘리기",
                        tint = TdsColors.white,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StickyBillSummaryBar(
    summary: MenuBillSummary,
    onOpenBillSheet: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(TdsColors.white)
    ) {
        HorizontalDivider(thickness = 1.dp, color = TdsColors.grey200)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "총 ${summary.totalQuantity}개 담았어요",
                        color = TdsColors.grey700,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (summary.hasReviewNeededInSelection) {
                        TdsBadge(text = "가격 확인", tone = TdsBadgeTone.WARNING)
                    }
                }
                Text(
                    text = "${formatNumber(summary.totalPriceVnd)} ${summary.currency}",
                    color = TdsColors.grey900,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                if (summary.estimatedKrw > 0L) {
                    Text(
                        text = "예상 약 ${formatNumber(summary.estimatedKrw)}원",
                        color = TdsColors.green600,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            TdsButton(
                text = "주문·계산서 보기",
                onClick = onOpenBillSheet,
                enabled = summary.totalQuantity > 0,
                size = TdsButtonSize.LARGE,
                variant = TdsButtonVariant.FILL_PRIMARY,
                leadingIcon = ReceiptVector
            )
        }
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
        titleContentColor = TdsColors.grey900,
        textContentColor = TdsColors.grey700,
        title = { Text(text = "메뉴 항목 수정", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "원문: ${item.originalName}",
                    color = TdsColors.blue600,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("한국어 메뉴명") },
                    singleLine = true,
                    colors = tdsTextFieldColors(),
                    shape = RoundedCornerShape(TdsRadius.md)
                )
                OutlinedTextField(
                    value = priceDraft,
                    onValueChange = { input -> priceDraft = input.filter { it.isDigit() } },
                    label = { Text("가격 ($currency 정수)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = tdsTextFieldColors(focusedBorderColor = TdsColors.green500),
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
                variant = TdsButtonVariant.FILL_PRIMARY
            )
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDelete) {
                    Text("삭제", color = TdsColors.red600, fontWeight = FontWeight.SemiBold)
                }
                TextButton(onClick = onDismiss) {
                    Text("취소", color = TdsColors.grey600, fontWeight = FontWeight.SemiBold)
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
        contentColor = TdsColors.grey900
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "주문서 & 자동 계산서",
                    color = TdsColors.grey900,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = CloseVector, contentDescription = "닫기", tint = TdsColors.grey600)
                }
            }

            // Show-to-staff Vietnamese card with 180° flip
            TdsCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { rotationZ = rotation },
                containerColor = TdsColors.blue50,
                borderColor = TdsColors.blue500.copy(alpha = 0.5f),
                borderWidth = 1.5.dp,
                cornerRadius = TdsRadius.lg,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Cho tôi gọi món: (직원에게 보여주세요)",
                    color = TdsColors.blue700,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                selectedItems.forEach { item ->
                    Text(
                        text = "• ${item.originalName}  × ${item.quantity}",
                        color = TdsColors.grey900,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TdsButton(
                    text = "베트남어 주문 읽기",
                    onClick = { onSpeakOrder(vietnameseOrderText) },
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.FILL_PRIMARY,
                    leadingIcon = VolumeUpVector,
                    modifier = Modifier.weight(1.3f)
                )
                TdsButton(
                    text = if (isFlipped) "원래대로" else "180°",
                    onClick = { isFlipped = !isFlipped },
                    size = TdsButtonSize.MEDIUM,
                    variant = if (isFlipped) TdsButtonVariant.WEAK_WARNING else TdsButtonVariant.OUTLINE_NEUTRAL,
                    leadingIcon = FlipVector,
                    modifier = Modifier.weight(0.9f)
                )
            }

            if (orderTranslationDraft != null) {
                TdsButton(
                    text = "주문 문구 번역 탭으로 보내기",
                    onClick = { onSendOrderToTranslator(orderTranslationDraft) },
                    size = TdsButtonSize.MEDIUM,
                    variant = TdsButtonVariant.WEAK_PRIMARY,
                    leadingIcon = SendTranslateVector,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider(color = TdsColors.grey200)

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(selectedItems, key = { "bill_${it.id}" }) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${item.translatedName} × ${item.quantity}",
                            color = TdsColors.grey700,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${formatNumber(item.price * item.quantity)} ${summary.currency}",
                            color = TdsColors.grey900,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            HorizontalDivider(color = TdsColors.grey200)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "총 합계", color = TdsColors.grey900, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${formatNumber(summary.totalPriceVnd)} ${summary.currency}",
                        color = TdsColors.blue600,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (summary.estimatedKrw > 0L) {
                        Text(
                            text = "약 ${formatNumber(summary.estimatedKrw)}원",
                            color = TdsColors.green600,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TdsRadius.md))
                    .background(TdsColors.grey100)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = "1/N 더치페이", color = TdsColors.grey700, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Box(
                        modifier = Modifier
                            .size(30.dp)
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
                            contentDescription = "인원 감소",
                            tint = if (summary.splitCount > 1) TdsColors.grey900 else TdsColors.grey400,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = "${summary.splitCount}명",
                        color = TdsColors.blue600,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(TdsColors.white)
                            .border(1.dp, TdsColors.grey200, CircleShape)
                            .clickable { onSetSplitCount(summary.splitCount + 1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = PlusVector,
                            contentDescription = "인원 증가",
                            tint = TdsColors.grey900,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "1인 ${formatNumber(summary.perPersonVnd)} ${summary.currency}",
                        color = TdsColors.grey900,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (summary.perPersonKrw > 0L) {
                        Text(
                            text = "약 ${formatNumber(summary.perPersonKrw)}원",
                            color = TdsColors.grey600,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            TdsButton(
                text = "선택 수량 초기화하기",
                onClick = onResetQuantities,
                size = TdsButtonSize.MEDIUM,
                variant = TdsButtonVariant.WEAK_DANGER,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

internal fun formatNumber(value: Long): String {
    return NumberFormat.getNumberInstance(Locale.US).format(value)
}
