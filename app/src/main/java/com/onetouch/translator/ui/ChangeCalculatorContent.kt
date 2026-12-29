package com.onetouch.translator.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onetouch.translator.cash.AlternativeRecommendation
import com.onetouch.translator.cash.CalculatorOperator
import com.onetouch.translator.cash.ChangeCalculationResult
import com.onetouch.translator.cash.PaymentGoal
import com.onetouch.translator.cash.PaymentRecommendation
import com.onetouch.translator.cash.VndDenomination
import com.onetouch.translator.cash.VndWallet
import com.onetouch.translator.ui.theme.TdsAssetIcon
import com.onetouch.translator.ui.theme.TdsAssetSize
import com.onetouch.translator.ui.theme.TdsAssetText
import com.onetouch.translator.ui.theme.TdsBadge
import com.onetouch.translator.ui.theme.TdsBadgeColor
import com.onetouch.translator.ui.theme.TdsBadgeSize
import com.onetouch.translator.ui.theme.TdsBadgeTone
import com.onetouch.translator.ui.theme.TdsBadgeVariant
import com.onetouch.translator.ui.theme.TdsBorder
import com.onetouch.translator.ui.theme.TdsBorderVariant
import com.onetouch.translator.ui.theme.TdsButton
import com.onetouch.translator.ui.theme.TdsButtonColor
import com.onetouch.translator.ui.theme.TdsButtonDisplay
import com.onetouch.translator.ui.theme.TdsButtonSize
import com.onetouch.translator.ui.theme.TdsButtonStyle
import com.onetouch.translator.ui.theme.TdsCard
import com.onetouch.translator.ui.theme.TdsColors
import com.onetouch.translator.ui.theme.TdsFilterChip
import com.onetouch.translator.ui.theme.TdsListHeader
import com.onetouch.translator.ui.theme.TdsListRow
import com.onetouch.translator.ui.theme.TdsListRowBorder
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
import kotlin.math.roundToLong

/**
 * Mode 4 UI: 3-Tab Offline VND Arithmetic Calculator, Optimal Payment/Change Calculator,
 * and VND Wallet Inventory built with TDS Mobile components.
 */
@Composable
internal fun ChangeCalculatorContent(
    state: ChangeCalculatorUiState,
    onSelectSubTab: (ChangeSubTab) -> Unit,
    onCalculatorDigit: (Char) -> Unit,
    onCalculatorTripleZero: () -> Unit,
    onCalculatorDecimal: () -> Unit,
    onCalculatorOperator: (CalculatorOperator) -> Unit,
    onCalculatorParenthesis: () -> Unit,
    onCalculatorBackspace: () -> Unit,
    onCalculatorClear: () -> Unit,
    onCalculatorEquals: () -> Unit,
    onTransferCalculatorToPayment: () -> Unit,
    onApplyCalculatorPayment: (PaymentRecommendation) -> Unit,
    onAmountInputChange: (String) -> Unit,
    onAppendZeros: () -> Unit,
    onAddQuickAmount: (Long) -> Unit,
    onClearAmount: () -> Unit,
    onSelectGoal: (PaymentGoal) -> Unit,
    onApplyRecommendation: (PaymentRecommendation) -> Unit,
    onUndoWallet: () -> Unit,
    onSetBillCount: (VndDenomination, Int) -> Unit,
    onAdjustBillCount: (VndDenomination, Int) -> Unit,
    onClearWallet: () -> Unit
) {
    var editingDenom by remember { mutableStateOf<VndDenomination?>(null) }

    val walletTotalKrw = approxKrw(state.wallet.totalAmountVnd, state.krwPer1000Vnd)
    val subTabs = ChangeSubTab.entries

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(TdsColors.white)
    ) {
        // Compact persistent wallet balance bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TdsColors.grey50)
                .clickable { onSelectSubTab(ChangeSubTab.WALLET) }
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TdsAssetIcon(
                    icon = WalletVector,
                    tint = TdsColors.blue600,
                    backgroundColor = TdsColors.blue50,
                    size = TdsAssetSize.XSMALL
                )
                Column {
                    TdsParagraph(
                        text = "내 지갑 잔액",
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.Medium,
                        color = TdsColors.grey600
                    )
                    TdsParagraph(
                        text = "${formatNumber(state.wallet.totalAmountVnd)} VND · ${state.wallet.totalBillCount}장",
                        typography = TdsTypographyToken.T6,
                        fontWeight = FontWeight.Bold,
                        color = TdsColors.grey900
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                if (walletTotalKrw > 0L) {
                    TdsParagraph(
                        text = "약 ${formatNumber(walletTotalKrw)}원",
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.SemiBold,
                        color = TdsColors.blue600
                    )
                }
                TdsParagraph(
                    text = "면 소액권 ${state.wallet.cottonBillCount}장",
                    typography = TdsTypographyToken.T7,
                    color = TdsColors.grey500
                )
            }
        }

        TdsTab(
            items = listOf(
                TdsTabItemData(label = "계산기"),
                TdsTabItemData(label = "지불 계산"),
                TdsTabItemData(label = "내 지갑 (${state.wallet.totalBillCount}장)")
            ),
            selectedIndex = state.selectedSubTab.ordinal,
            size = TdsTabSize.SMALL,
            fluid = false,
            onSelect = { index ->
                subTabs.getOrNull(index)?.let(onSelectSubTab)
            }
        )

        when (state.selectedSubTab) {
            ChangeSubTab.CALCULATOR -> {
                AmountCalculatorView(
                    state = state,
                    onDigit = onCalculatorDigit,
                    onTripleZero = onCalculatorTripleZero,
                    onDecimal = onCalculatorDecimal,
                    onOperator = onCalculatorOperator,
                    onParenthesis = onCalculatorParenthesis,
                    onBackspace = onCalculatorBackspace,
                    onClear = onCalculatorClear,
                    onEquals = onCalculatorEquals,
                    onTransferToPayment = onTransferCalculatorToPayment,
                    onApplyDirectPayment = onApplyCalculatorPayment,
                    onUndoWallet = onUndoWallet,
                    onOpenWalletTab = { onSelectSubTab(ChangeSubTab.WALLET) }
                )
            }

            ChangeSubTab.PAYMENT -> {
                CalculatePaymentView(
                    state = state,
                    onAmountInputChange = onAmountInputChange,
                    onAppendZeros = onAppendZeros,
                    onAddQuickAmount = onAddQuickAmount,
                    onClearAmount = onClearAmount,
                    onSelectGoal = onSelectGoal,
                    onApplyRecommendation = onApplyRecommendation,
                    onUndoWallet = onUndoWallet,
                    onOpenCalculatorTab = { onSelectSubTab(ChangeSubTab.CALCULATOR) },
                    onPullCalculatorAmount = onTransferCalculatorToPayment,
                    onOpenWalletTab = { onSelectSubTab(ChangeSubTab.WALLET) }
                )
            }

            ChangeSubTab.WALLET -> {
                WalletInventoryView(
                    wallet = state.wallet,
                    krwPer1000Vnd = state.krwPer1000Vnd,
                    canUndo = state.canUndo,
                    onUndoWallet = onUndoWallet,
                    onClearWallet = onClearWallet,
                    onAdjustBillCount = onAdjustBillCount,
                    onEditBillCount = { denom -> editingDenom = denom }
                )
            }
        }
    }

    editingDenom?.let { denom ->
        EditBillCountDialog(
            denom = denom,
            currentCount = state.wallet.countOf(denom),
            onSave = { count ->
                onSetBillCount(denom, count)
                editingDenom = null
            },
            onDismiss = { editingDenom = null }
        )
    }
}

@Composable
private fun WalletUndoNoticeBanner(
    notice: String?,
    canUndo: Boolean,
    onUndoWallet: () -> Unit
) {
    if (canUndo && !notice.isNullOrBlank()) {
        Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = TdsColors.green50,
                cornerRadius = TdsRadius.md,
                contentPadding = PaddingValues(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsParagraph(
                        text = notice,
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.SemiBold,
                        color = TdsColors.green600,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    TdsButton(
                        text = "되돌리기",
                        onClick = onUndoWallet,
                        size = TdsButtonSize.SMALL,
                        color = TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK
                    )
                }
            }
        }
    }
}

@Composable
private fun AmountCalculatorView(
    state: ChangeCalculatorUiState,
    onDigit: (Char) -> Unit,
    onTripleZero: () -> Unit,
    onDecimal: () -> Unit,
    onOperator: (CalculatorOperator) -> Unit,
    onParenthesis: () -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEquals: () -> Unit,
    onTransferToPayment: () -> Unit,
    onApplyDirectPayment: (PaymentRecommendation) -> Unit,
    onUndoWallet: () -> Unit,
    onOpenWalletTab: () -> Unit
) {
    val calc = state.calculator
    val displayAmountVnd = calc.evaluatedAmountVnd ?: 0L
    val displayKrw = if (displayAmountVnd > 0L) approxKrw(displayAmountVnd, state.krwPer1000Vnd) else 0L
    val payableVnd = calc.payableAmountVnd

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        WalletUndoNoticeBanner(
            notice = state.lastAppliedNotice,
            canUndo = state.canUndo,
            onUndoWallet = onUndoWallet
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Calculator display card
            TdsCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = TdsColors.grey50,
                cornerRadius = TdsRadius.xl,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsBadge(
                        text = "낼 돈 계산기",
                        color = TdsBadgeColor.BLUE,
                        variant = TdsBadgeVariant.WEAK,
                        size = TdsBadgeSize.XSMALL
                    )
                    if (!calc.lastCommittedFormula.isNullOrBlank()) {
                        Text(
                            text = calc.lastCommittedFormula,
                            color = TdsColors.grey500,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = if (calc.formattedExpression.isNotEmpty()) {
                            calc.formattedExpression
                        } else {
                            "예: 35,000 + 25,000 × 2"
                        },
                        color = if (calc.formattedExpression.isNotEmpty()) {
                            TdsColors.grey700
                        } else {
                            TdsColors.grey400
                        },
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        maxLines = 1
                    )
                }

                if (calc.errorMessage != null) {
                    Text(
                        text = calc.errorMessage,
                        color = TdsColors.red600,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "${formatNumber(displayAmountVnd)} VND",
                        color = TdsColors.grey900,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (displayKrw > 0L) {
                                "약 ${formatNumber(displayKrw)}원"
                            } else {
                                "품목 금액을 더하거나 곱해 총액을 구해 보세요"
                            },
                            color = if (displayKrw > 0L) TdsColors.blue600 else TdsColors.grey500,
                            fontSize = 13.sp,
                            fontWeight = if (displayKrw > 0L) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.End
                        )
                    }
                }
            }

            // 4x5 Calculator keypad
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalculatorKeyButton(
                        label = "C",
                        contentDesc = "계산식 전체 지우기",
                        style = CalculatorKeyStyle.CLEAR,
                        onClick = onClear,
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "( )",
                        contentDesc = "괄호 입력",
                        style = CalculatorKeyStyle.FUNCTION,
                        onClick = onParenthesis,
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "⌫",
                        contentDesc = "한 글자 지우기",
                        style = CalculatorKeyStyle.FUNCTION,
                        onClick = onBackspace,
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = CalculatorOperator.DIVIDE.displaySymbol,
                        contentDesc = CalculatorOperator.DIVIDE.accessibilityLabel,
                        style = CalculatorKeyStyle.OPERATOR,
                        onClick = { onOperator(CalculatorOperator.DIVIDE) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalculatorKeyButton(
                        label = "7",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('7') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "8",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('8') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "9",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('9') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = CalculatorOperator.MULTIPLY.displaySymbol,
                        contentDesc = CalculatorOperator.MULTIPLY.accessibilityLabel,
                        style = CalculatorKeyStyle.OPERATOR,
                        onClick = { onOperator(CalculatorOperator.MULTIPLY) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalculatorKeyButton(
                        label = "4",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('4') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "5",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('5') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "6",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('6') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = CalculatorOperator.SUBTRACT.displaySymbol,
                        contentDesc = CalculatorOperator.SUBTRACT.accessibilityLabel,
                        style = CalculatorKeyStyle.OPERATOR,
                        onClick = { onOperator(CalculatorOperator.SUBTRACT) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalculatorKeyButton(
                        label = "1",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('1') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "2",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('2') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "3",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('3') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = CalculatorOperator.ADD.displaySymbol,
                        contentDesc = CalculatorOperator.ADD.accessibilityLabel,
                        style = CalculatorKeyStyle.OPERATOR,
                        onClick = { onOperator(CalculatorOperator.ADD) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CalculatorKeyButton(
                        label = "000",
                        contentDesc = "천 단위 000 추가",
                        style = CalculatorKeyStyle.SHORTHAND,
                        onClick = onTripleZero,
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "0",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = { onDigit('0') },
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = ".",
                        contentDesc = "소수점",
                        style = CalculatorKeyStyle.DIGIT,
                        onClick = onDecimal,
                        modifier = Modifier.weight(1f)
                    )
                    CalculatorKeyButton(
                        label = "=",
                        contentDesc = "계산 결과 확정",
                        style = CalculatorKeyStyle.EQUALS,
                        onClick = onEquals,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Wallet payment integration card / CTA
            when {
                calc.exceedsPaymentLimit -> {
                    TdsCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = TdsColors.yellow50,
                        cornerRadius = TdsRadius.lg,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        TdsParagraph(
                            text = "지갑 지불 계산은 최대 999,999,500 VND까지 지원해요.",
                            typography = TdsTypographyToken.T7,
                            fontWeight = FontWeight.SemiBold,
                            color = TdsColors.orange600
                        )
                    }
                }

                payableVnd <= 0L -> {
                    TdsButton(
                        text = "금액을 계산하면 지갑에서 지불할 수 있어요",
                        onClick = {},
                        enabled = false,
                        size = TdsButtonSize.XLARGE,
                        color = TdsButtonColor.PRIMARY,
                        style = TdsButtonStyle.FILL,
                        display = TdsButtonDisplay.FULL,
                        leadingIcon = WalletVector
                    )
                }

                else -> {
                    when (val preview = state.calculatorPreviewResult) {
                        is ChangeCalculationResult.Success -> {
                            val rec = preview.primary
                            val billsSummary = rec.paidBills.entries.joinToString(" + ") { (denom, count) ->
                                "${denom.koreanLabel}×${count}"
                            }
                            TdsCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = TdsColors.blue50,
                                cornerRadius = TdsRadius.xl,
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TdsBadge(
                                        text = "지갑 추천 · ${state.goal.chipLabel}",
                                        color = if (rec.isExactPayment) TdsBadgeColor.GREEN else TdsBadgeColor.BLUE,
                                        variant = TdsBadgeVariant.FILL,
                                        size = TdsBadgeSize.SMALL
                                    )
                                    TdsParagraph(
                                        text = "지갑 ${state.wallet.totalBillCount}장 → ${rec.remainingWallet.totalBillCount}장",
                                        typography = TdsTypographyToken.T7,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TdsColors.blue700
                                    )
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(TdsRadius.md))
                                        .background(TdsColors.white)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TdsParagraph(
                                        text = "낼 지폐: $billsSummary",
                                        typography = TdsTypographyToken.T6,
                                        fontWeight = FontWeight.Bold,
                                        color = TdsColors.grey900
                                    )
                                    TdsParagraph(
                                        text = if (rec.isExactPayment) {
                                            "낼 돈 ${formatNumber(rec.paidAmountVnd)}동 · 거스름돈 0동 (딱 맞음)"
                                        } else {
                                            "낼 돈 ${formatNumber(rec.paidAmountVnd)}동 · 받을 거스름돈 ${formatNumber(rec.changeAmountVnd)}동 (${rec.changeBillCount}장)"
                                        },
                                        typography = TdsTypographyToken.T7,
                                        color = if (rec.isExactPayment) TdsColors.green600 else TdsColors.grey700
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TdsButton(
                                        text = "지불 계산 상세",
                                        onClick = onTransferToPayment,
                                        size = TdsButtonSize.LARGE,
                                        color = TdsButtonColor.PRIMARY,
                                        style = TdsButtonStyle.WEAK,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TdsButton(
                                        text = "지갑에서 지불하기",
                                        onClick = { onApplyDirectPayment(rec) },
                                        size = TdsButtonSize.LARGE,
                                        color = TdsButtonColor.PRIMARY,
                                        style = TdsButtonStyle.FILL,
                                        leadingIcon = CheckVector,
                                        modifier = Modifier.weight(1.3f)
                                    )
                                }
                            }
                        }

                        is ChangeCalculationResult.EmptyWallet -> {
                            TdsCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = TdsColors.yellow50,
                                cornerRadius = TdsRadius.lg,
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TdsParagraph(
                                    text = "계산 합계 ${formatNumber(payableVnd)}동 · 지갑에 보유 지폐를 입력하면 바로 지불할 수 있어요.",
                                    typography = TdsTypographyToken.T7,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TdsColors.grey800
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TdsButton(
                                        text = "내 지갑 입력",
                                        onClick = onOpenWalletTab,
                                        size = TdsButtonSize.LARGE,
                                        color = TdsButtonColor.DARK,
                                        style = TdsButtonStyle.WEAK,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TdsButton(
                                        text = "지불 계산으로 보내기",
                                        onClick = onTransferToPayment,
                                        size = TdsButtonSize.LARGE,
                                        color = TdsButtonColor.PRIMARY,
                                        style = TdsButtonStyle.FILL,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                }
                            }
                        }

                        is ChangeCalculationResult.InsufficientFunds -> {
                            TdsCard(
                                modifier = Modifier.fillMaxWidth(),
                                containerColor = TdsColors.red50,
                                cornerRadius = TdsRadius.lg,
                                contentPadding = PaddingValues(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TdsParagraph(
                                    text = "지갑 잔액이 ${formatNumber(preview.shortageVnd)}동 부족해요 (보유 ${formatNumber(preview.walletTotalVnd)}동)",
                                    typography = TdsTypographyToken.T7,
                                    fontWeight = FontWeight.Bold,
                                    color = TdsColors.red600
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    TdsButton(
                                        text = "내 지갑 수정",
                                        onClick = onOpenWalletTab,
                                        size = TdsButtonSize.LARGE,
                                        color = TdsButtonColor.DANGER,
                                        style = TdsButtonStyle.WEAK,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TdsButton(
                                        text = "지불 계산으로 보내기",
                                        onClick = onTransferToPayment,
                                        size = TdsButtonSize.LARGE,
                                        color = TdsButtonColor.PRIMARY,
                                        style = TdsButtonStyle.FILL,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                }
                            }
                        }

                        ChangeCalculationResult.EmptyAmount -> {
                            TdsButton(
                                text = "${formatNumber(payableVnd)}동 지불 계산으로 보내기",
                                onClick = onTransferToPayment,
                                size = TdsButtonSize.XLARGE,
                                color = TdsButtonColor.PRIMARY,
                                style = TdsButtonStyle.FILL,
                                display = TdsButtonDisplay.FULL,
                                leadingIcon = WalletVector
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class CalculatorKeyStyle {
    DIGIT,
    SHORTHAND,
    FUNCTION,
    OPERATOR,
    CLEAR,
    EQUALS
}

@Composable
private fun CalculatorKeyButton(
    label: String,
    style: CalculatorKeyStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDesc: String = label
) {
    val (bgColor, fgColor, borderColor) = when (style) {
        CalculatorKeyStyle.DIGIT -> Triple(TdsColors.white, TdsColors.grey900, TdsColors.grey200)
        CalculatorKeyStyle.SHORTHAND -> Triple(TdsColors.blue50, TdsColors.blue700, Color.Transparent)
        CalculatorKeyStyle.FUNCTION -> Triple(TdsColors.grey100, TdsColors.grey800, Color.Transparent)
        CalculatorKeyStyle.OPERATOR -> Triple(TdsColors.blue50, TdsColors.blue600, Color.Transparent)
        CalculatorKeyStyle.CLEAR -> Triple(TdsColors.red50, TdsColors.red600, Color.Transparent)
        CalculatorKeyStyle.EQUALS -> Triple(TdsColors.grey900, TdsColors.white, Color.Transparent)
    }

    val shape = RoundedCornerShape(TdsRadius.md)
    Box(
        modifier = modifier
            .height(48.dp)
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
                role = Role.Button
                contentDescription = contentDesc
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fgColor,
            fontSize = when (style) {
                CalculatorKeyStyle.OPERATOR, CalculatorKeyStyle.EQUALS -> 20.sp
                CalculatorKeyStyle.SHORTHAND -> 16.sp
                else -> 18.sp
            },
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CalculatePaymentView(
    state: ChangeCalculatorUiState,
    onAmountInputChange: (String) -> Unit,
    onAppendZeros: () -> Unit,
    onAddQuickAmount: (Long) -> Unit,
    onClearAmount: () -> Unit,
    onSelectGoal: (PaymentGoal) -> Unit,
    onApplyRecommendation: (PaymentRecommendation) -> Unit,
    onUndoWallet: () -> Unit,
    onOpenCalculatorTab: () -> Unit,
    onPullCalculatorAmount: () -> Unit,
    onOpenWalletTab: () -> Unit
) {
    val parsedKrw = approxKrw(state.parsedAmountVnd, state.krwPer1000Vnd)
    val calcPayableVnd = state.calculator.payableAmountVnd

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        WalletUndoNoticeBanner(
            notice = state.lastAppliedNotice,
            canUndo = state.canUndo,
            onUndoWallet = onUndoWallet
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TdsParagraph(
                    text = "지불할 금액 (VND)",
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.SemiBold,
                    color = TdsColors.grey700
                )
                Text(
                    text = "계산기로 합산하기",
                    color = TdsColors.blue600,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(TdsRadius.xs))
                        .clickable(onClick = onOpenCalculatorTab)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            OutlinedTextField(
                value = state.amountInput,
                onValueChange = onAmountInputChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("예: 73000 또는 35k") },
                suffix = {
                    Text(
                        text = "VND",
                        color = TdsColors.grey600,
                        fontWeight = FontWeight.Bold
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = tdsTextFieldColors(),
                shape = RoundedCornerShape(TdsRadius.md)
            )

            if (state.parsedAmountVnd > 0L) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsParagraph(
                        text = "${formatNumber(state.parsedAmountVnd)} 동",
                        typography = TdsTypographyToken.T5,
                        fontWeight = FontWeight.Bold,
                        color = TdsColors.grey900
                    )
                    if (parsedKrw > 0L) {
                        TdsParagraph(
                            text = "약 ${formatNumber(parsedKrw)}원",
                            typography = TdsTypographyToken.T7,
                            fontWeight = FontWeight.SemiBold,
                            color = TdsColors.blue600
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (calcPayableVnd > 0L && calcPayableVnd != state.parsedAmountVnd) {
                    TdsButton(
                        text = "계산기 ${formatNumber(calcPayableVnd)}동 가져오기",
                        onClick = onPullCalculatorAmount,
                        size = TdsButtonSize.SMALL,
                        color = TdsButtonColor.PRIMARY,
                        style = TdsButtonStyle.FILL
                    )
                }
                TdsButton(
                    text = "+000",
                    onClick = onAppendZeros,
                    size = TdsButtonSize.SMALL,
                    color = TdsButtonColor.PRIMARY,
                    style = TdsButtonStyle.WEAK
                )
                TdsButton(
                    text = "+1만",
                    onClick = { onAddQuickAmount(10_000L) },
                    size = TdsButtonSize.SMALL,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK
                )
                TdsButton(
                    text = "+5만",
                    onClick = { onAddQuickAmount(50_000L) },
                    size = TdsButtonSize.SMALL,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK
                )
                TdsButton(
                    text = "+10만",
                    onClick = { onAddQuickAmount(100_000L) },
                    size = TdsButtonSize.SMALL,
                    color = TdsButtonColor.DARK,
                    style = TdsButtonStyle.WEAK
                )
                if (state.amountInput.isNotEmpty()) {
                    TdsButton(
                        text = "초기화",
                        onClick = onClearAmount,
                        size = TdsButtonSize.SMALL,
                        color = TdsButtonColor.DANGER,
                        style = TdsButtonStyle.WEAK
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TdsParagraph(
                text = "지불 목표",
                typography = TdsTypographyToken.T7,
                fontWeight = FontWeight.SemiBold,
                color = TdsColors.grey700,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentGoal.entries.forEach { goal ->
                    TdsFilterChip(
                        label = goal.chipLabel,
                        selected = goal == state.goal,
                        tone = TdsBadgeTone.SUCCESS,
                        onClick = { onSelectGoal(goal) }
                    )
                }
            }
            TdsParagraph(
                text = state.goal.description,
                typography = TdsTypographyToken.T7,
                color = TdsColors.grey600,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
        TdsBorder(variant = TdsBorderVariant.HEIGHT16, height = 10.dp)

        when (val result = state.result) {
            ChangeCalculationResult.EmptyAmount -> {
                TdsTop(
                    title = "지불할 금액을 입력하면\n딱 맞는 지폐 조합을 알려드려요",
                    titleTypography = TdsTypographyToken.T4,
                    upperGap = 20.dp,
                    lowerGap = 14.dp,
                    subtitleBottom = "지갑에 남은 베트남 동 지폐 수를 저장해 두면 오프라인에서도 바로 계산할 수 있어요."
                )
                Box(modifier = Modifier.padding(horizontal = 20.dp)) {
                    TdsButton(
                        text = if (state.wallet.isEmpty) "내 지갑 지폐 입력하기" else "내 지갑 잔액 확인·수정하기",
                        onClick = onOpenWalletTab,
                        size = TdsButtonSize.LARGE,
                        color = TdsButtonColor.DARK,
                        style = TdsButtonStyle.WEAK,
                        display = TdsButtonDisplay.FULL,
                        leadingIcon = WalletVector
                    )
                }
            }

            is ChangeCalculationResult.EmptyWallet -> {
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    TdsCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = TdsColors.yellow50,
                        cornerRadius = TdsRadius.lg,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TdsBadge(text = "지갑이 비어 있어요", color = TdsBadgeColor.YELLOW)
                        TdsParagraph(
                            text = "${formatNumber(result.requestedAmountVnd)} 동 지불 조합을 찾으려면 먼저 갖고 있는 지폐 장수를 입력해 주세요.",
                            typography = TdsTypographyToken.T6,
                            color = TdsColors.grey800
                        )
                        TdsButton(
                            text = "내 지갑 지폐 입력하기",
                            onClick = onOpenWalletTab,
                            size = TdsButtonSize.LARGE,
                            color = TdsButtonColor.PRIMARY,
                            style = TdsButtonStyle.FILL,
                            display = TdsButtonDisplay.FULL,
                            leadingIcon = WalletVector
                        )
                    }
                }
            }

            is ChangeCalculationResult.InsufficientFunds -> {
                Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    TdsCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = TdsColors.red50,
                        cornerRadius = TdsRadius.lg,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TdsBadge(text = "잔액이 부족해요", color = TdsBadgeColor.RED)
                        TdsParagraph(
                            text = "부족 금액 ${formatNumber(result.shortageVnd)} VND",
                            typography = TdsTypographyToken.T4,
                            fontWeight = FontWeight.Bold,
                            color = TdsColors.red600
                        )
                        TdsParagraph(
                            text = "필요 금액 ${formatNumber(result.effectiveTargetVnd)}동 · 현재 지갑 ${formatNumber(result.walletTotalVnd)}동",
                            typography = TdsTypographyToken.T7,
                            color = TdsColors.grey700
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        TdsButton(
                            text = "내 지갑 수정하기",
                            onClick = onOpenWalletTab,
                            size = TdsButtonSize.LARGE,
                            color = TdsButtonColor.DANGER,
                            style = TdsButtonStyle.WEAK,
                            display = TdsButtonDisplay.FULL,
                            leadingIcon = WalletVector
                        )
                    }
                }
            }

            is ChangeCalculationResult.Success -> {
                PrimaryRecommendationCard(
                    recommendation = result.primary,
                    krwPer1000Vnd = state.krwPer1000Vnd,
                    currentBillCount = state.wallet.totalBillCount,
                    onApply = { onApplyRecommendation(result.primary) }
                )

                if (result.alternatives.isNotEmpty()) {
                    TdsBorder(variant = TdsBorderVariant.HEIGHT16, height = 10.dp)
                    TdsListHeader(
                        description = "목표별 조합",
                        title = "다른 목표 추천 비교",
                        horizontalPadding = 20.dp
                    )
                    result.alternatives.forEachIndexed { index, alt ->
                        AlternativeRecommendationRow(
                            alternative = alt,
                            showIndentedBorder = index > 0,
                            onSelectGoal = { onSelectGoal(alt.goal) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryRecommendationCard(
    recommendation: PaymentRecommendation,
    krwPer1000Vnd: Double,
    currentBillCount: Int,
    onApply: () -> Unit
) {
    val paidKrw = approxKrw(recommendation.paidAmountVnd, krwPer1000Vnd)
    val changeKrw = approxKrw(recommendation.changeAmountVnd, krwPer1000Vnd)

    Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
        TdsCard(
            modifier = Modifier.fillMaxWidth(),
            containerColor = TdsColors.blue50,
            cornerRadius = TdsRadius.xl,
            contentPadding = PaddingValues(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TdsBadge(
                    text = recommendation.headlineBadge,
                    color = if (recommendation.isExactPayment) TdsBadgeColor.GREEN else TdsBadgeColor.BLUE,
                    variant = TdsBadgeVariant.FILL,
                    size = TdsBadgeSize.MEDIUM
                )
                TdsParagraph(
                    text = "지갑 ${currentBillCount}장 → ${recommendation.remainingWallet.totalBillCount}장",
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.SemiBold,
                    color = TdsColors.blue700
                )
            }

            TdsParagraph(
                text = recommendation.reasonSummary,
                typography = TdsTypographyToken.T6,
                fontWeight = FontWeight.SemiBold,
                color = TdsColors.grey900
            )

            if (recommendation.hasBlueNoteConfusionRisk) {
                TdsBadge(
                    text = "2만동·50만동 색상 혼동 주의",
                    color = TdsBadgeColor.YELLOW,
                    variant = TdsBadgeVariant.WEAK,
                    size = TdsBadgeSize.SMALL,
                    showDot = true
                )
            }

            // Hand-over bills section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TdsRadius.lg))
                    .background(TdsColors.white)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsParagraph(
                        text = "내야 할 지폐 (${recommendation.paidBillCount}장)",
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.Bold,
                        color = TdsColors.grey700
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        TdsParagraph(
                            text = "${formatNumber(recommendation.paidAmountVnd)} VND",
                            typography = TdsTypographyToken.T5,
                            fontWeight = FontWeight.Bold,
                            color = TdsColors.grey900
                        )
                        if (paidKrw > 0L) {
                            TdsParagraph(
                                text = "약 ${formatNumber(paidKrw)}원",
                                typography = TdsTypographyToken.T7,
                                color = TdsColors.blue600
                            )
                        }
                    }
                }

                TdsBorder(variant = TdsBorderVariant.FULL)

                recommendation.paidBills.forEach { (denom, count) ->
                    val (bg, fg) = denominationColors(denom)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TdsAssetText(
                                text = denom.shortLabel,
                                color = fg,
                                backgroundColor = bg,
                                size = TdsAssetSize.LARGE
                            )
                            Column {
                                TdsParagraph(
                                    text = "${formatNumber(denom.valueVnd)} VND",
                                    typography = TdsTypographyToken.T6,
                                    fontWeight = FontWeight.Bold,
                                    color = TdsColors.grey900
                                )
                                TdsParagraph(
                                    text = "${denom.koreanLabel} · ${denom.colorHint}",
                                    typography = TdsTypographyToken.T7,
                                    color = TdsColors.grey600
                                )
                            }
                        }
                        TdsParagraph(
                            text = "× ${count}장",
                            typography = TdsTypographyToken.T5,
                            fontWeight = FontWeight.Bold,
                            color = TdsColors.blue600
                        )
                    }
                }
            }

            // Expected change section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TdsRadius.lg))
                    .background(TdsColors.white)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsParagraph(
                        text = if (recommendation.isExactPayment) {
                            "거스름돈"
                        } else {
                            "받을 거스름돈 (${recommendation.changeBillCount}장)"
                        },
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.Bold,
                        color = TdsColors.grey700
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        TdsParagraph(
                            text = if (recommendation.isExactPayment) {
                                "0동 (딱 맞음)"
                            } else {
                                "${formatNumber(recommendation.changeAmountVnd)} VND"
                            },
                            typography = TdsTypographyToken.T6,
                            fontWeight = FontWeight.Bold,
                            color = if (recommendation.isExactPayment) TdsColors.green600 else TdsColors.grey900
                        )
                        if (changeKrw > 0L) {
                            TdsParagraph(
                                text = "약 ${formatNumber(changeKrw)}원",
                                typography = TdsTypographyToken.T7,
                                color = TdsColors.grey600
                            )
                        }
                    }
                }

                if (!recommendation.isExactPayment && recommendation.expectedChangeBills.isNotEmpty()) {
                    val changeSummaryText = recommendation.expectedChangeBills.entries.joinToString(" · ") { (denom, count) ->
                        "${denom.koreanLabel} × ${count}"
                    }
                    TdsParagraph(
                        text = changeSummaryText,
                        typography = TdsTypographyToken.T7,
                        color = TdsColors.grey700
                    )
                }

                if (recommendation.unreturnedSub500Vnd > 0L) {
                    TdsParagraph(
                        text = "베트남 최소 지폐는 500동이라 ${formatNumber(recommendation.requestedAmountVnd)}동 → ${formatNumber(recommendation.effectiveTargetVnd)}동 기준으로 계산했어요 (+${formatNumber(recommendation.unreturnedSub500Vnd)}동).",
                        typography = TdsTypographyToken.T7,
                        color = TdsColors.orange600
                    )
                }
            }

            TdsButton(
                text = "이대로 지불 반영하기",
                onClick = onApply,
                size = TdsButtonSize.XLARGE,
                color = TdsButtonColor.PRIMARY,
                style = TdsButtonStyle.FILL,
                display = TdsButtonDisplay.FULL,
                leadingIcon = CheckVector
            )
        }
    }
}

@Composable
private fun AlternativeRecommendationRow(
    alternative: AlternativeRecommendation,
    showIndentedBorder: Boolean,
    onSelectGoal: () -> Unit
) {
    val rec = alternative.recommendation
    val billsSummary = rec.paidBills.entries.joinToString(" + ") { (denom, count) ->
        if (count > 1) "${denom.shortLabel}×$count" else denom.shortLabel
    }
    val deltaText = when {
        rec.walletBillCountDelta < 0 -> "지갑 ${-rec.walletBillCountDelta}장↓"
        rec.walletBillCountDelta > 0 -> "지갑 +${rec.walletBillCountDelta}장"
        else -> "지갑 장수 동일"
    }

    TdsListRow(
        border = if (showIndentedBorder) TdsListRowBorder.INDENTED else TdsListRowBorder.NONE,
        verticalPadding = TdsListRowVerticalPadding.LARGE,
        withArrow = true,
        onClick = onSelectGoal,
        contents = {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TdsBadge(
                        text = alternative.goal.chipLabel,
                        color = TdsBadgeColor.ELEPHANT,
                        size = TdsBadgeSize.XSMALL
                    )
                    TdsParagraph(
                        text = deltaText,
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.Medium,
                        color = if (rec.walletBillCountDelta < 0) TdsColors.green600 else TdsColors.grey600
                    )
                }
                TdsParagraph(
                    text = billsSummary,
                    typography = TdsTypographyToken.T6,
                    fontWeight = FontWeight.Bold,
                    color = TdsColors.grey900
                )
                TdsParagraph(
                    text = if (rec.isExactPayment) {
                        "내야 할 돈 ${formatNumber(rec.paidAmountVnd)}동 · 거스름돈 0동"
                    } else {
                        "내야 할 돈 ${formatNumber(rec.paidAmountVnd)}동 · 거스름돈 ${formatNumber(rec.changeAmountVnd)}동 (${rec.changeBillCount}장)"
                    },
                    typography = TdsTypographyToken.T7,
                    color = TdsColors.grey600
                )
            }
        }
    )
}

@Composable
private fun WalletInventoryView(
    wallet: VndWallet,
    krwPer1000Vnd: Double,
    canUndo: Boolean,
    onUndoWallet: () -> Unit,
    onClearWallet: () -> Unit,
    onAdjustBillCount: (VndDenomination, Int) -> Unit,
    onEditBillCount: (VndDenomination) -> Unit
) {
    val totalKrw = approxKrw(wallet.totalAmountVnd, krwPer1000Vnd)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                TdsCard(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = TdsColors.grey50,
                    cornerRadius = TdsRadius.xl,
                    contentPadding = PaddingValues(18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TdsParagraph(
                        text = "현재 지갑 총액",
                        typography = TdsTypographyToken.T7,
                        fontWeight = FontWeight.SemiBold,
                        color = TdsColors.grey600
                    )
                    TdsParagraph(
                        text = "${formatNumber(wallet.totalAmountVnd)} VND",
                        typography = TdsTypographyToken.T2,
                        fontWeight = FontWeight.Bold,
                        color = TdsColors.grey900
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (totalKrw > 0L) {
                            TdsParagraph(
                                text = "약 ${formatNumber(totalKrw)}원",
                                typography = TdsTypographyToken.T6,
                                fontWeight = FontWeight.SemiBold,
                                color = TdsColors.blue600
                            )
                        }
                        TdsParagraph(
                            text = "총 ${wallet.totalBillCount}장 (폴리머 ${wallet.polymerBillCount} · 면 ${wallet.cottonBillCount})",
                            typography = TdsTypographyToken.T7,
                            color = TdsColors.grey600
                        )
                    }
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (canUndo) {
                            TdsButton(
                                text = "되돌리기",
                                onClick = onUndoWallet,
                                size = TdsButtonSize.SMALL,
                                color = TdsButtonColor.PRIMARY,
                                style = TdsButtonStyle.WEAK
                            )
                        }
                        TdsButton(
                            text = "지갑 비우기",
                            onClick = onClearWallet,
                            enabled = !wallet.isEmpty,
                            size = TdsButtonSize.SMALL,
                            color = TdsButtonColor.DANGER,
                            style = TdsButtonStyle.WEAK
                        )
                    }
                }
            }
        }

        item {
            TdsListHeader(
                description = "고액·일반 지폐",
                title = "폴리머 지폐 (10,000 ~ 500,000 VND)",
                horizontalPadding = 20.dp
            )
        }

        itemsIndexed(
            items = VndDenomination.POLYMER,
            key = { _, denom -> "polymer_${denom.name}" }
        ) { index, denom ->
            WalletBillRow(
                denom = denom,
                count = wallet.countOf(denom),
                showIndentedBorder = index > 0,
                onAdjust = { delta -> onAdjustBillCount(denom, delta) },
                onTapCount = { onEditBillCount(denom) }
            )
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            TdsBorder(variant = TdsBorderVariant.HEIGHT16, height = 10.dp)
            TdsListHeader(
                description = "잔돈으로 쌓이기 쉬운 소액권",
                title = "소액 면 지폐 (500 ~ 5,000 VND)",
                horizontalPadding = 20.dp
            )
        }

        itemsIndexed(
            items = VndDenomination.COTTON,
            key = { _, denom -> "cotton_${denom.name}" }
        ) { index, denom ->
            WalletBillRow(
                denom = denom,
                count = wallet.countOf(denom),
                showIndentedBorder = index > 0,
                onAdjust = { delta -> onAdjustBillCount(denom, delta) },
                onTapCount = { onEditBillCount(denom) }
            )
        }
    }
}

@Composable
private fun WalletBillRow(
    denom: VndDenomination,
    count: Int,
    showIndentedBorder: Boolean,
    onAdjust: (Int) -> Unit,
    onTapCount: () -> Unit
) {
    val (bg, fg) = denominationColors(denom)
    val subtotal = count.toLong() * denom.valueVnd

    TdsListRow(
        border = if (showIndentedBorder) TdsListRowBorder.INDENTED else TdsListRowBorder.NONE,
        containerColor = if (count > 0) TdsColors.blue50.copy(alpha = 0.28f) else TdsColors.white,
        verticalPadding = TdsListRowVerticalPadding.MEDIUM,
        horizontalPadding = com.onetouch.translator.ui.theme.TdsListRowHorizontalPadding.SMALL,
        onClick = onTapCount,
        left = {
            TdsAssetText(
                text = denom.shortLabel,
                color = fg,
                backgroundColor = bg,
                size = TdsAssetSize.LARGE
            )
        },
        contents = {
            TdsListRowTexts(
                top = "${formatNumber(denom.valueVnd)} VND",
                bottom = if (count > 0) {
                    "${denom.koreanLabel} · 합계 ${formatNumber(subtotal)}동"
                } else {
                    "${denom.koreanLabel} · ${denom.colorHint}"
                },
                topTypography = TdsTypographyToken.T6,
                topWeight = FontWeight.Bold
            )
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
                        .background(if (count > 0) TdsColors.white else TdsColors.grey100)
                        .border(1.dp, TdsColors.grey200, CircleShape)
                        .clickable(enabled = count > 0) { onAdjust(-1) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = MinusVector,
                        contentDescription = "${denom.koreanLabel} 1장 빼기",
                        tint = if (count > 0) TdsColors.grey900 else TdsColors.grey400,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Text(
                    text = count.toString(),
                    color = if (count > 0) TdsColors.blue600 else TdsColors.grey600,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .width(30.dp)
                        .clip(RoundedCornerShape(TdsRadius.xs))
                        .clickable(onClick = onTapCount)
                        .padding(vertical = 4.dp),
                    textAlign = TextAlign.Center
                )

                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(TdsColors.blue500)
                        .clickable { onAdjust(1) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = PlusVector,
                        contentDescription = "${denom.koreanLabel} 1장 추가",
                        tint = TdsColors.white,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    )
}

@Composable
private fun EditBillCountDialog(
    denom: VndDenomination,
    currentCount: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var countDraft by remember(denom) {
        mutableStateOf(if (currentCount > 0) currentCount.toString() else "")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TdsColors.white,
        shape = RoundedCornerShape(TdsRadius.sheet),
        titleContentColor = TdsColors.grey900,
        textContentColor = TdsColors.grey700,
        title = {
            TdsParagraph(
                text = "${denom.koreanLabel} 장수 입력",
                typography = TdsTypographyToken.T4,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TdsParagraph(
                    text = "${formatNumber(denom.valueVnd)} VND · ${denom.colorHint}",
                    typography = TdsTypographyToken.T7,
                    fontWeight = FontWeight.Medium,
                    color = TdsColors.blue600
                )
                OutlinedTextField(
                    value = countDraft,
                    onValueChange = { input ->
                        countDraft = input.filter { it.isDigit() }.take(3)
                    },
                    label = { Text("보유 장수 (최대 ${VndWallet.MAX_BILLS_PER_DENOMINATION}장)") },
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
                    val parsed = (countDraft.toIntOrNull() ?: 0)
                        .coerceIn(0, VndWallet.MAX_BILLS_PER_DENOMINATION)
                    onSave(parsed)
                },
                size = TdsButtonSize.MEDIUM,
                color = TdsButtonColor.PRIMARY,
                style = TdsButtonStyle.FILL
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("닫기", color = TdsColors.grey600, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

private fun approxKrw(amountVnd: Long, krwPer1000Vnd: Double): Long {
    if (amountVnd <= 0L || krwPer1000Vnd <= 0.0) return 0L
    return ((amountVnd / 1000.0) * krwPer1000Vnd).roundToLong()
}

private fun denominationColors(denom: VndDenomination): Pair<Color, Color> = when (denom) {
    VndDenomination.D500K -> TdsColors.teal50 to TdsColors.teal600
    VndDenomination.D200K -> TdsColors.red50 to TdsColors.red600
    VndDenomination.D100K -> TdsColors.green50 to TdsColors.green600
    VndDenomination.D50K -> Color(0xFFFCEEF6) to Color(0xFFC22574)
    VndDenomination.D20K -> TdsColors.blue50 to TdsColors.blue700
    VndDenomination.D10K -> TdsColors.yellow50 to TdsColors.orange600
    VndDenomination.D5K -> TdsColors.blue50 to TdsColors.blue600
    VndDenomination.D2K -> TdsColors.grey100 to TdsColors.grey700
    VndDenomination.D1K -> Color(0xFFF3EEFF) to Color(0xFF6B3FD4)
    VndDenomination.D500 -> Color(0xFFFCEEF6) to Color(0xFFA6346C)
}
