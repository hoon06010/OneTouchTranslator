package com.onetouch.translator

import com.onetouch.translator.cash.CalculatorOperator
import com.onetouch.translator.cash.ChangeCalculationResult
import com.onetouch.translator.cash.PaymentGoal
import com.onetouch.translator.cash.VndAmountCalculator
import com.onetouch.translator.cash.VndCalculatorState
import com.onetouch.translator.cash.VndChangeCalculator
import com.onetouch.translator.cash.VndDenomination
import com.onetouch.translator.data.InMemoryKeyValueStorage
import com.onetouch.translator.data.WalletRepository
import com.onetouch.translator.ui.ChangeSubTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VndAmountCalculatorTest {

    private fun typeSequence(tokens: String, initial: VndCalculatorState = VndCalculatorState()): VndCalculatorState {
        var state = initial
        var i = 0
        while (i < tokens.length) {
            when {
                tokens.startsWith("000", i) -> {
                    state = VndAmountCalculator.appendTripleZero(state)
                    i += 3
                }
                tokens[i] in '0'..'9' -> {
                    state = VndAmountCalculator.appendDigit(state, tokens[i])
                    i++
                }
                tokens[i] == '.' -> {
                    state = VndAmountCalculator.appendDecimal(state)
                    i++
                }
                tokens[i] == '+' -> {
                    state = VndAmountCalculator.appendOperator(state, CalculatorOperator.ADD)
                    i++
                }
                tokens[i] == '-' -> {
                    state = VndAmountCalculator.appendOperator(state, CalculatorOperator.SUBTRACT)
                    i++
                }
                tokens[i] == '*' -> {
                    state = VndAmountCalculator.appendOperator(state, CalculatorOperator.MULTIPLY)
                    i++
                }
                tokens[i] == '/' -> {
                    state = VndAmountCalculator.appendOperator(state, CalculatorOperator.DIVIDE)
                    i++
                }
                tokens[i] == 'P' -> {
                    state = VndAmountCalculator.appendSmartParenthesis(state)
                    i++
                }
                tokens[i] == '<' -> {
                    state = VndAmountCalculator.backspace(state)
                    i++
                }
                tokens[i] == 'C' -> {
                    state = VndAmountCalculator.clear()
                    i++
                }
                tokens[i] == '=' -> {
                    state = VndAmountCalculator.evaluateCommit(state)
                    i++
                }
                tokens[i] == ' ' -> i++
                else -> error("Unsupported test token '${tokens[i]}'")
            }
        }
        return state
    }

    @Test
    fun changeSubTabs_exposeThreeTabsInRequestedOrder() {
        assertEquals(
            listOf(ChangeSubTab.CALCULATOR, ChangeSubTab.PAYMENT, ChangeSubTab.WALLET),
            ChangeSubTab.entries
        )
    }

    @Test
    fun respectsOperatorPrecedenceAndTripleZeroShorthand() {
        // 35,000 + 25,000 * 2 = 85,000
        val live = typeSequence("35 000 + 25 000 * 2")
        assertEquals("35,000 + 25,000 × 2", live.formattedExpression)
        assertEquals(85_000L, live.evaluatedAmountVnd)
        assertEquals(85_000L, live.payableAmountVnd)
        assertFalse(live.justEvaluated)

        val committed = VndAmountCalculator.evaluateCommit(live)
        assertTrue(committed.justEvaluated)
        assertEquals("35,000 + 25,000 × 2 =", committed.lastCommittedFormula)
        assertEquals("85,000", committed.formattedExpression)
        assertEquals(85_000L, committed.payableAmountVnd)
    }

    @Test
    fun smartParenthesesAndDecimalsCalculateVatDiscountAndSplitCleanly() {
        // (35,000 + 25,000) * 1.08 / 2 = 32,400 (8% Vietnam VAT split between 2 people)
        val state = typeSequence("P 35 000 + 25 000 P * 1.08 / 2 =")
        assertNull(state.errorMessage)
        assertEquals(32_400L, state.evaluatedAmountVnd)
        assertEquals(32_400L, state.payableAmountVnd)
    }

    @Test
    fun postEqualsContinuation_operatorChainsResultWhileDigitStartsFresh() {
        val afterEquals = typeSequence("40 000 + 15 000 =")
        assertEquals(55_000L, afterEquals.payableAmountVnd)

        // Pressing '+' continues from 55,000
        val continued = typeSequence("+ 10 000", initial = afterEquals)
        assertEquals("55,000 + 10,000", continued.formattedExpression)
        assertEquals(65_000L, continued.payableAmountVnd)

        // Pressing a digit right after '=' starts a brand-new calculation
        val restarted = typeSequence("12 000", initial = afterEquals)
        assertEquals("12,000", restarted.formattedExpression)
        assertEquals(12_000L, restarted.payableAmountVnd)
    }

    @Test
    fun divideByZeroDoesNotBreakDecimalDivisorAndShowsErrorOnCommit() {
        // Typing "100000 / 0.5" passes through "100000/0" without trapping the user in an error state
        val midTyping = typeSequence("100 000 / 0")
        assertNull(midTyping.errorMessage)
        val finishedDecimal = typeSequence(".5", initial = midTyping)
        assertNull(finishedDecimal.errorMessage)
        assertEquals(200_000L, finishedDecimal.payableAmountVnd)

        // Explicitly committing "100000 / 0 =" reports divide-by-zero cleanly
        val committedZeroDiv = typeSequence("100 000 / 0 =")
        assertEquals(VndAmountCalculator.ERROR_DIVIDE_BY_ZERO, committedZeroDiv.errorMessage)
        assertEquals(0L, committedZeroDiv.payableAmountVnd)
    }

    @Test
    fun operatorReplacementBackspaceAndPaymentLimitBoundsWorkProperly() {
        // Operator replacement: '+' replaced by '*'
        val replaced = typeSequence("20 000 + * 3")
        assertEquals("20,000 × 3", replaced.formattedExpression)
        assertEquals(60_000L, replaced.payableAmountVnd)

        // Backspace recovers live evaluation
        val edited = typeSequence("< 4", initial = replaced)
        assertEquals(80_000L, edited.payableAmountVnd)

        // Amount above VndChangeCalculator.MAX_SUPPORTED_AMOUNT_VND (999,999,500) is flagged and not payable
        val overLimit = typeSequence("500 000 000 * 3")
        assertEquals(1_500_000_000L, overLimit.evaluatedAmountVnd)
        assertTrue(overLimit.exceedsPaymentLimit)
        assertEquals(0L, overLimit.payableAmountVnd)
    }

    @Test
    fun endToEnd_calculatedTotalFlowsIntoWalletPaymentAndSupportsUndo() {
        val storage = InMemoryKeyValueStorage()
        val walletRepo = WalletRepository(storage)
        walletRepo.setBillCount(VndDenomination.D100K, 1)
        walletRepo.setBillCount(VndDenomination.D20K, 1)
        walletRepo.setBillCount(VndDenomination.D5K, 1)
        walletRepo.setBillCount(VndDenomination.D1K, 2)
        val initialWallet = walletRepo.wallet.value
        assertEquals(127_000L, initialWallet.totalAmountVnd)

        // 1. Calculate meal items: Pho 55,000 + Iced Tea 8,000 * 2 = 71,000 VND
        val calcState = typeSequence("55 000 + 8 000 * 2 =")
        assertEquals(71_000L, calcState.payableAmountVnd)

        // 2. Compute optimal wallet payment for calculated total
        val paymentResult = VndChangeCalculator.calculate(
            wallet = walletRepo.wallet.value,
            amountToPayVnd = calcState.payableAmountVnd,
            goal = PaymentGoal.CLEANEST
        ) as ChangeCalculationResult.Success

        // 3. Apply payment to wallet and verify exact conservation of value
        walletRepo.applyPayment(paymentResult.primary)
        assertEquals(127_000L - 71_000L, walletRepo.wallet.value.totalAmountVnd)
        assertTrue(walletRepo.canUndo.value)

        // 4. Undo restores initial wallet bills
        assertTrue(walletRepo.undoLastPayment())
        assertEquals(initialWallet, walletRepo.wallet.value)
    }
}
