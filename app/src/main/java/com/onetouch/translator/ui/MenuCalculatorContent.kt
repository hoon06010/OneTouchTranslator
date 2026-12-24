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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onetouch.translator.vision.MenuBillItem
import com.onetouch.translator.vision.MenuBillSummary
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Mode 2 UI: Hybrid Menu Auto-Calculator.
 * - Online: Gemini 2.5 Flash full JSON extraction (`1536px`, JPEG 80%).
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
        onlineReady -> "온라인 · Gemini 2.5 Flash 전체 자동 추출"
        !isOnline -> "오프라인 폴백 · 영역 크롭 후 Gemma 4 부분 누적"
        else -> "GEMINI_API_KEY 미설정 (오프라인 크롭 가능)"
    }
    val modeColor = if (onlineReady) AccentGreen else AccentAmber

    Column(modifier = Modifier.fillMaxSize()) {
        // Hybrid routing status + quick add actions
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(modeColor.copy(alpha = 0.12f))
                    .border(1.dp, modeColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(modeColor)
                    )
                    Text(
                        text = modeLabel,
                        color = modeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "설정",
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddMenuCamera,
                    enabled = !state.isParsing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = BgDark
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1.35f)
                ) {
                    Icon(imageVector = CameraVector, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = if (state.items.isEmpty()) "메뉴판 촬영" else "+ 메뉴 더 찍기",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onAddMenuGallery,
                    enabled = !state.isParsing,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = ImageGalleryVector,
                        contentDescription = null,
                        tint = TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = "갤러리 추가", color = TextPrimary, fontSize = 12.sp, maxLines = 1)
                }

                if (state.items.isNotEmpty()) {
                    OutlinedButton(
                        onClick = onClearAll,
                        enabled = !state.isParsing,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                    ) {
                        Text(text = "비우기", color = AccentRed, fontSize = 12.sp, maxLines = 1)
                    }
                }
            }

            if (state.isParsing) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(SurfaceDark)
                        .border(1.dp, AccentBlue.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = AccentBlue
                    )
                    Text(
                        text = state.parsingStatusText.ifBlank { "메뉴판 분석 중..." },
                        color = TextPrimary,
                        fontSize = 12.sp
                    )
                }
            }

            state.errorBanner?.let { banner ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentRed.copy(alpha = 0.14f))
                        .border(1.dp, AccentRed.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = banner,
                        color = TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismissError, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = CloseVector,
                            contentDescription = "닫기",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        if (state.items.isEmpty()) {
            // Empty hero state
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(SurfaceDark)
                        .border(1.dp, SurfaceHighlight, RoundedCornerShape(20.dp))
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = ReceiptVector,
                        contentDescription = null,
                        tint = AccentGreen,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "메뉴판 자동 계산서",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "온라인에서는 Gemini 2.5 Flash로 메뉴 전체를 한 번에 JSON 추출하고, 오프라인에서는 영역을 크롭해 3~5개씩 누적 추가합니다.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onForceOfflineCropCamera,
                        enabled = !state.isParsing,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = CropVector,
                            contentDescription = null,
                            tint = AccentAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "오프라인 크롭 모드로 3~5개만 찍기",
                            color = AccentAmber,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            // Category filter row
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                item(key = "filter_selected") {
                    val active = state.showSelectedOnly
                    FilterPill(
                        label = "담은 메뉴 (${summary.selectedItemCount})",
                        selected = active,
                        activeColor = AccentGreen,
                        onClick = onToggleSelectedOnly
                    )
                }
                items(state.categories, key = { "cat_$it" }) { category ->
                    FilterPill(
                        label = category,
                        selected = !state.showSelectedOnly && state.selectedCategory == category,
                        activeColor = AccentBlue,
                        onClick = { onSelectCategory(category) }
                    )
                }
            }

            // Menu items list
            val visibleItems = state.filteredItems
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibleItems.isEmpty()) {
                    item {
                        Text(
                            text = "선택한 필터에 해당하는 메뉴가 없습니다.",
                            color = TextMuted,
                            fontSize = 13.sp,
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
                            onSpeakOriginal = { onSpeakOriginal(item.originalName) }
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(6.dp)) }
            }
        }

        // Sticky bottom auto-calculator bar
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
            onSpeakOrder = { orderText -> onSpeakOriginal(orderText) },
            onDismiss = { showBillSheet = false }
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) activeColor else SurfaceDark)
            .border(1.dp, if (selected) activeColor else SurfaceHighlight, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (selected) BgDark else TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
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
    onSpeakOriginal: () -> Unit
) {
    val isSelected = item.quantity > 0
    val krwApprox = if (currency.equals("VND", ignoreCase = true) && item.price > 0L) {
        ((item.price / 1000.0) * krwPer1000Vnd).roundToLong()
    } else {
        0L
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(if (isSelected) AccentGreen.copy(alpha = 0.08f) else SurfaceDark)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = when {
                    isSelected -> AccentGreen.copy(alpha = 0.65f)
                    item.needsReview -> AccentAmber.copy(alpha = 0.6f)
                    else -> SurfaceHighlight
                },
                shape = RoundedCornerShape(15.dp)
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                MiniBadge(text = item.category, color = AccentBlue)
                if (item.needsReview) {
                    MiniBadge(text = "확인 필요", color = AccentAmber)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onSpeakOriginal, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = VolumeUpVector,
                        contentDescription = "베트남어 발음 듣기",
                        tint = AccentBlue,
                        modifier = Modifier.size(17.dp)
                    )
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = EditVector,
                        contentDescription = "항목 수정",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        Text(
            text = item.translatedName,
            color = TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = item.originalName,
            color = TextSecondary,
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
                        "가격 미확인 (수정 필요)"
                    },
                    color = if (item.price > 0L) AccentGreen else AccentAmber,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                if (krwApprox > 0L) {
                    Text(
                        text = "약 ${formatNumber(krwApprox)}원",
                        color = TextMuted,
                        fontSize = 11.sp
                    )
                }
            }

            // Quantity stepper
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (item.quantity > 0) SurfaceHighlight else BgDark)
                        .border(1.dp, SurfaceHighlight, CircleShape)
                        .clickable(enabled = item.quantity > 0, onClick = onDecrement),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MinusVector,
                        contentDescription = "수량 줄이기",
                        tint = if (item.quantity > 0) TextPrimary else TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Text(
                    text = item.quantity.toString(),
                    color = if (item.quantity > 0) AccentGreen else TextSecondary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(22.dp),
                    textAlign = TextAlign.Center
                )

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(AccentBlue)
                        .clickable(onClick = onIncrement),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PlusVector,
                        contentDescription = "수량 늘리기",
                        tint = BgDark,
                        modifier = Modifier.size(15.dp)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(SurfaceDark)
            .border(1.dp, SurfaceHighlight, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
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
                    text = "총 ${summary.totalQuantity}개 선택",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (summary.hasReviewNeededInSelection) {
                    MiniBadge(text = "가격 확인", color = AccentAmber)
                }
            }
            Text(
                text = "${formatNumber(summary.totalPriceVnd)} ${summary.currency}",
                color = TextPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
            if (summary.estimatedKrw > 0L) {
                Text(
                    text = "예상 약 ${formatNumber(summary.estimatedKrw)}원",
                    color = AccentGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Button(
            onClick = onOpenBillSheet,
            enabled = summary.totalQuantity > 0,
            colors = ButtonDefaults.buttonColors(
                containerColor = AccentGreen,
                contentColor = BgDark
            ),
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Icon(imageVector = ReceiptVector, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = "주문·계산서", fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
        containerColor = SurfaceDark,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text(text = "메뉴 항목 수정", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "원문: ${item.originalName}",
                    color = AccentBlue,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("한국어 메뉴명") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = SurfaceHighlight,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
                OutlinedTextField(
                    value = priceDraft,
                    onValueChange = { input -> priceDraft = input.filter { it.isDigit() } },
                    label = { Text("가격 ($currency 정수)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentGreen,
                        unfocusedBorderColor = SurfaceHighlight,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsedPrice = priceDraft.toLongOrNull() ?: 0L
                    onSave(nameDraft, parsedPrice)
                },
                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen, contentColor = BgDark)
            ) {
                Text("저장", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Text("삭제", color = AccentRed)
                }
                TextButton(onClick = onDismiss) {
                    Text("취소", color = TextSecondary)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDark,
        contentColor = TextPrimary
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
                    color = TextPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(imageVector = CloseVector, contentDescription = "닫기", tint = TextSecondary)
                }
            }

            // Show-to-staff Vietnamese card with 180° flip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { rotationZ = rotation }
                    .clip(RoundedCornerShape(16.dp))
                    .background(BgDark)
                    .border(1.5.dp, AccentGreen.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Cho tôi gọi món: (직원에게 보여주세요)",
                        color = AccentGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    selectedItems.forEach { item ->
                        Text(
                            text = "• ${item.originalName}  × ${item.quantity}",
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onSpeakOrder(vietnameseOrderText) },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = BgDark),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Icon(imageVector = VolumeUpVector, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "베트남어 주문 읽기", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { isFlipped = !isFlipped },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Icon(
                        imageVector = FlipVector,
                        contentDescription = null,
                        tint = if (isFlipped) AccentAmber else TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isFlipped) "원래대로" else "180°",
                        color = if (isFlipped) AccentAmber else TextPrimary,
                        fontSize = 13.sp
                    )
                }
            }

            HorizontalDivider(color = SurfaceHighlight)

            // Itemized receipt
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(selectedItems, key = { "bill_${it.id}" }) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${item.translatedName} × ${item.quantity}",
                            color = TextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${formatNumber(item.price * item.quantity)} ${summary.currency}",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            HorizontalDivider(color = SurfaceHighlight)

            // Total & 1/N Dutch-pay split
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "총 합계", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${formatNumber(summary.totalPriceVnd)} ${summary.currency}",
                        color = AccentGreen,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (summary.estimatedKrw > 0L) {
                        Text(
                            text = "약 ${formatNumber(summary.estimatedKrw)}원",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(BgDark)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(text = "1/N 더치페이", color = TextSecondary, fontSize = 13.sp)
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(SurfaceHighlight)
                            .clickable(enabled = summary.splitCount > 1) {
                                onSetSplitCount(summary.splitCount - 1)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = MinusVector, contentDescription = "인원 감소", tint = TextPrimary, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = "${summary.splitCount}명",
                        color = AccentBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(SurfaceHighlight)
                            .clickable { onSetSplitCount(summary.splitCount + 1) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(imageVector = PlusVector, contentDescription = "인원 증가", tint = TextPrimary, modifier = Modifier.size(14.dp))
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "1인 ${formatNumber(summary.perPersonVnd)} ${summary.currency}",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (summary.perPersonKrw > 0L) {
                        Text(
                            text = "약 ${formatNumber(summary.perPersonKrw)}원",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onResetQuantities,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = "선택 수량 초기화", color = AccentRed, fontSize = 13.sp)
            }
        }
    }
}

internal fun formatNumber(value: Long): String {
    return NumberFormat.getNumberInstance(Locale.US).format(value)
}
