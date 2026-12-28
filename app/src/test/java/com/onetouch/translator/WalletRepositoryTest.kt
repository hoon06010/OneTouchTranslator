package com.onetouch.translator

import com.onetouch.translator.cash.ChangeCalculationResult
import com.onetouch.translator.cash.PaymentGoal
import com.onetouch.translator.cash.VndChangeCalculator
import com.onetouch.translator.cash.VndDenomination
import com.onetouch.translator.cash.VndWallet
import com.onetouch.translator.data.InMemoryKeyValueStorage
import com.onetouch.translator.data.WalletRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WalletRepositoryTest {

    @Test
    fun persistsCountsAndGoalAcrossReinstantiation() {
        val storage = InMemoryKeyValueStorage()
        val repo1 = WalletRepository(storage)

        repo1.setBillCount(VndDenomination.D500K, 2)
        repo1.setBillCount(VndDenomination.D100K, 3)
        repo1.adjustBillCount(VndDenomination.D1K, 4)
        repo1.setSelectedGoal(PaymentGoal.CLEAR_SMALL_BILLS)

        val repo2 = WalletRepository(storage)
        assertEquals(2, repo2.wallet.value.countOf(VndDenomination.D500K))
        assertEquals(3, repo2.wallet.value.countOf(VndDenomination.D100K))
        assertEquals(4, repo2.wallet.value.countOf(VndDenomination.D1K))
        assertEquals(1_304_000L, repo2.wallet.value.totalAmountVnd)
        assertEquals(PaymentGoal.CLEAR_SMALL_BILLS, repo2.selectedGoal.value)
        assertFalse(repo2.canUndo.value)
    }

    @Test
    fun clampsNegativeAndOverflowCounts() {
        val storage = InMemoryKeyValueStorage()
        val repo = WalletRepository(storage)

        repo.setBillCount(VndDenomination.D50K, -10)
        assertEquals(0, repo.wallet.value.countOf(VndDenomination.D50K))

        repo.setBillCount(VndDenomination.D50K, 9999)
        assertEquals(VndWallet.MAX_BILLS_PER_DENOMINATION, repo.wallet.value.countOf(VndDenomination.D50K))

        repo.adjustBillCount(VndDenomination.D50K, 10)
        assertEquals(VndWallet.MAX_BILLS_PER_DENOMINATION, repo.wallet.value.countOf(VndDenomination.D50K))

        repo.setBillCount(VndDenomination.D500, 1)
        repo.adjustBillCount(VndDenomination.D500, -5)
        assertEquals(0, repo.wallet.value.countOf(VndDenomination.D500))
    }

    @Test
    fun applyPaymentUpdatesWalletAndUndoRestoresSnapshot() {
        val storage = InMemoryKeyValueStorage()
        val repo = WalletRepository(storage)
        repo.setBillCount(VndDenomination.D100K, 1)
        repo.setBillCount(VndDenomination.D20K, 1)
        repo.setBillCount(VndDenomination.D2K, 1)
        repo.setBillCount(VndDenomination.D1K, 1)

        val initialWallet = repo.wallet.value
        val calc = VndChangeCalculator.calculate(
            wallet = initialWallet,
            amountToPayVnd = 73_000L,
            goal = PaymentGoal.CLEANEST
        ) as ChangeCalculationResult.Success

        repo.applyPayment(calc.primary)
        assertEquals(calc.primary.remainingWallet, repo.wallet.value)
        assertEquals(initialWallet.totalAmountVnd - 73_000L, repo.wallet.value.totalAmountVnd)
        assertTrue(repo.canUndo.value)

        assertTrue(repo.undoLastPayment())
        assertEquals(initialWallet, repo.wallet.value)
        assertFalse(repo.canUndo.value)
        assertFalse(repo.undoLastPayment())
    }

    @Test
    fun clearWalletSupportsSingleStepUndo() {
        val storage = InMemoryKeyValueStorage()
        val repo = WalletRepository(storage)
        repo.setBillCount(VndDenomination.D200K, 2)
        repo.setBillCount(VndDenomination.D5K, 3)

        val beforeClear = repo.wallet.value
        repo.clearWallet()
        assertTrue(repo.wallet.value.isEmpty)
        assertTrue(repo.canUndo.value)

        assertTrue(repo.undoLastPayment())
        assertEquals(beforeClear, repo.wallet.value)
        assertFalse(repo.canUndo.value)
    }

    @Test
    fun corruptedStoredJsonFallsBackGracefully() {
        val storage = InMemoryKeyValueStorage()
        storage.putString("wallet_counts_json", "{not-valid-json")
        storage.putString("wallet_selected_goal", "UNKNOWN_GOAL")

        val repo = WalletRepository(storage)
        assertTrue(repo.wallet.value.isEmpty)
        assertEquals(PaymentGoal.CLEANEST, repo.selectedGoal.value)
    }

    @Test
    fun regression_changeAbove500BillsPerDenomPersistsAndConservesValue() {
        val storage = InMemoryKeyValueStorage()
        val repo = WalletRepository(storage)
        VndDenomination.DESCENDING.forEach { denom ->
            repo.setBillCount(denom, VndWallet.MAX_BILLS_PER_DENOMINATION)
        }
        val initialTotal = repo.wallet.value.totalAmountVnd
        assertEquals(444_250_000L, initialTotal)

        val calc = VndChangeCalculator.calculate(
            wallet = repo.wallet.value,
            amountToPayVnd = 39_500L,
            goal = PaymentGoal.BREAK_LARGE_BILL
        ) as ChangeCalculationResult.Success

        repo.applyPayment(calc.primary)
        assertEquals(initialTotal - 39_500L, repo.wallet.value.totalAmountVnd)

        val reloaded = WalletRepository(storage)
        assertEquals(repo.wallet.value, reloaded.wallet.value)
        assertEquals(initialTotal - 39_500L, reloaded.wallet.value.totalAmountVnd)
    }
}
