package com.onetouch.translator

import com.onetouch.translator.cash.ChangeCalculationResult
import com.onetouch.translator.cash.PaymentGoal
import com.onetouch.translator.cash.PaymentRecommendation
import com.onetouch.translator.cash.VndChangeCalculator
import com.onetouch.translator.cash.VndDenomination
import com.onetouch.translator.cash.VndWallet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class VndChangeCalculatorMassiveTest {

    private val denoms = VndDenomination.DESCENDING
    private val smallBonus = longArrayOf(
        1L, 2L, 4L, 8L, 12L, 15L, 10_025L, 10_030L, 10_035L, 10_040L
    )

    private data class OracleCandidate(
        val paid: IntArray,
        val paidAmountVnd: Long,
        val paidBillCount: Int,
        val paidSmallBonusSum: Long,
        val maxPaidIndex: Int,
        val changeAmountVnd: Long,
        val change: IntArray,
        val changeBillCount: Int,
        val changeCottonBillCount: Int,
        val changeD500Count: Int,
        val remainingBillCount: Int,
        val remainingCottonBillCount: Int,
        val remainingSmallClutterScore: Long,
        val cleanPenalty: Int,
        val breaksHighBill: Boolean
    ) {
        val maxPaidValueVnd: Long get() = VndDenomination.DESCENDING[maxPaidIndex].valueVnd
    }

    private fun oracleComparator(goal: PaymentGoal): Comparator<OracleCandidate> = when (goal) {
        PaymentGoal.CLEANEST -> compareBy(
            { it.cleanPenalty },
            { it.remainingBillCount },
            { it.changeBillCount },
            { it.remainingCottonBillCount },
            { it.changeAmountVnd },
            { it.paidAmountVnd },
            { -it.paidSmallBonusSum }
        )
        PaymentGoal.CLEAR_SMALL_BILLS -> compareBy(
            { it.remainingBillCount },
            { it.remainingCottonBillCount },
            { it.remainingSmallClutterScore },
            { it.changeBillCount },
            { it.changeAmountVnd },
            { it.paidBillCount }
        )
        PaymentGoal.MIN_CHANGE_AMOUNT -> compareBy(
            { it.changeAmountVnd },
            { it.changeBillCount },
            { it.paidBillCount },
            { it.remainingCottonBillCount },
            { -it.paidSmallBonusSum }
        )
        PaymentGoal.MIN_BILLS_HANDED -> compareBy(
            { it.paidBillCount },
            { it.changeBillCount },
            { it.changeAmountVnd },
            { it.changeCottonBillCount },
            { -it.paidSmallBonusSum }
        )
        PaymentGoal.BREAK_LARGE_BILL -> compareBy(
            { if (it.breaksHighBill) 0 else 1 },
            { -it.maxPaidValueVnd },
            { it.cleanPenalty },
            { it.changeCottonBillCount },
            { it.paidBillCount },
            { it.changeAmountVnd }
        )
    }

    private fun objectiveTuple(goal: PaymentGoal, c: OracleCandidate): List<Long> = when (goal) {
        PaymentGoal.CLEANEST -> listOf(
            c.cleanPenalty.toLong(),
            c.remainingBillCount.toLong(),
            c.changeBillCount.toLong(),
            c.remainingCottonBillCount.toLong(),
            c.changeAmountVnd,
            c.paidAmountVnd,
            -c.paidSmallBonusSum
        )
        PaymentGoal.CLEAR_SMALL_BILLS -> listOf(
            c.remainingBillCount.toLong(),
            c.remainingCottonBillCount.toLong(),
            c.remainingSmallClutterScore,
            c.changeBillCount.toLong(),
            c.changeAmountVnd,
            c.paidBillCount.toLong()
        )
        PaymentGoal.MIN_CHANGE_AMOUNT -> listOf(
            c.changeAmountVnd,
            c.changeBillCount.toLong(),
            c.paidBillCount.toLong(),
            c.remainingCottonBillCount.toLong(),
            -c.paidSmallBonusSum
        )
        PaymentGoal.MIN_BILLS_HANDED -> listOf(
            c.paidBillCount.toLong(),
            c.changeBillCount.toLong(),
            c.changeAmountVnd,
            c.changeCottonBillCount.toLong(),
            -c.paidSmallBonusSum
        )
        PaymentGoal.BREAK_LARGE_BILL -> listOf(
            if (c.breaksHighBill) 0L else 1L,
            -c.maxPaidValueVnd,
            c.cleanPenalty.toLong(),
            c.changeCottonBillCount.toLong(),
            c.paidBillCount.toLong(),
            c.changeAmountVnd
        )
    }

    private fun recToOracleCandidate(wallet: VndWallet, rec: PaymentRecommendation): OracleCandidate {
        val paid = IntArray(denoms.size) { rec.paidBills[denoms[it]] ?: 0 }
        val change = IntArray(denoms.size) { rec.expectedChangeBills[denoms[it]] ?: 0 }
        val maxIdx = paid.indexOfFirst { it > 0 }
        val paidSmall = denoms.indices.sumOf { paid[it].toLong() * smallBonus[it] }
        val remSmall = denoms.indices.sumOf { rec.remainingWallet.countOf(denoms[it]).toLong() * smallBonus[it] }
        val changeD500 = change[denoms.lastIndex]
        val maxVal = denoms[maxIdx].valueVnd
        val maxCnt = paid[maxIdx].toLong()
        val breaksHigh = maxVal >= 100_000L &&
            (maxCnt * maxVal > rec.effectiveTargetVnd) &&
            ((maxCnt - 1L) * maxVal < rec.effectiveTargetVnd)
        return OracleCandidate(
            paid = paid,
            paidAmountVnd = rec.paidAmountVnd,
            paidBillCount = rec.paidBillCount,
            paidSmallBonusSum = paidSmall,
            maxPaidIndex = maxIdx,
            changeAmountVnd = rec.changeAmountVnd,
            change = change,
            changeBillCount = rec.changeBillCount,
            changeCottonBillCount = rec.changeCottonBillCount,
            changeD500Count = changeD500,
            remainingBillCount = rec.remainingWallet.totalBillCount,
            remainingCottonBillCount = rec.remainingWallet.cottonBillCount,
            remainingSmallClutterScore = remSmall,
            cleanPenalty = 2 * rec.changeBillCount + rec.changeCottonBillCount + changeD500 + rec.paidBillCount,
            breaksHighBill = breaksHigh
        )
    }

    private fun bruteForceCandidates(wallet: VndWallet, effectiveTargetVnd: Long): List<OracleCandidate> {
        val limits = IntArray(denoms.size) { wallet.countOf(denoms[it]) }
        val walletTotalBills = wallet.totalBillCount
        val walletCottonBills = wallet.cottonBillCount
        val walletSmallClutter = denoms.indices.sumOf { limits[it].toLong() * smallBonus[it] }
        val paid = IntArray(denoms.size)
        val out = mutableListOf<OracleCandidate>()

        fun dfs(idx: Int, currentSum: Long, paidBills: Int, paidCotton: Int, paidSmall: Long, maxIdx: Int) {
            if (idx == denoms.size) {
                if (currentSum < effectiveTargetVnd || maxIdx < 0) return
                val changeAmt = currentSum - effectiveTargetVnd
                if (changeAmt >= denoms[maxIdx].valueVnd) return

                val changeArr = IntArray(denoms.size)
                var rem = changeAmt
                var changeBills = 0
                var changeCotton = 0
                var changeSmall = 0L
                for (i in denoms.indices) {
                    val v = denoms[i].valueVnd
                    if (rem >= v) {
                        val qty = (rem / v).toInt()
                        if (paid[i] > 0 && qty > 0) return // Invariant 1
                        changeArr[i] = qty
                        changeBills += qty
                        changeSmall += qty.toLong() * smallBonus[i]
                        if (!denoms[i].isPolymer) changeCotton += qty
                        rem -= qty.toLong() * v
                    }
                }
                val changeD500 = changeArr[denoms.lastIndex]
                val maxVal = denoms[maxIdx].valueVnd
                val maxCnt = paid[maxIdx].toLong()
                val breaksHigh = maxVal >= 100_000L &&
                    (maxCnt * maxVal > effectiveTargetVnd) &&
                    ((maxCnt - 1L) * maxVal < effectiveTargetVnd)

                out.add(
                    OracleCandidate(
                        paid = paid.copyOf(),
                        paidAmountVnd = currentSum,
                        paidBillCount = paidBills,
                        paidSmallBonusSum = paidSmall,
                        maxPaidIndex = maxIdx,
                        changeAmountVnd = changeAmt,
                        change = changeArr,
                        changeBillCount = changeBills,
                        changeCottonBillCount = changeCotton,
                        changeD500Count = changeD500,
                        remainingBillCount = walletTotalBills - paidBills + changeBills,
                        remainingCottonBillCount = walletCottonBills - paidCotton + changeCotton,
                        remainingSmallClutterScore = walletSmallClutter - paidSmall + changeSmall,
                        cleanPenalty = 2 * changeBills + changeCotton + changeD500 + paidBills,
                        breaksHighBill = breaksHigh
                    )
                )
                return
            }

            val lim = limits[idx]
            val valVnd = denoms[idx].valueVnd
            val isCotton = !denoms[idx].isPolymer
            val bonus = smallBonus[idx]
            for (cnt in 0..lim) {
                paid[idx] = cnt
                val nextMax = if (maxIdx >= 0) maxIdx else if (cnt > 0) idx else -1
                if (nextMax >= 0 && currentSum + cnt * valVnd - effectiveTargetVnd >= denoms[nextMax].valueVnd) {
                    // Increasing cnt further will only increase changeAmount beyond maxPaidDenom
                    paid[idx] = 0
                    break
                }
                dfs(
                    idx + 1,
                    currentSum + cnt * valVnd,
                    paidBills + cnt,
                    paidCotton + if (isCotton) cnt else 0,
                    paidSmall + cnt * bonus,
                    nextMax
                )
            }
            paid[idx] = 0
        }

        dfs(0, 0L, 0, 0, 0L, -1)
        return out
    }

    private fun assertSuccessInvariants(
        wallet: VndWallet,
        amountVnd: Long,
        goal: PaymentGoal,
        res: ChangeCalculationResult.Success
    ) {
        val expectedTarget = VndChangeCalculator.ceilTo500(amountVnd)
        assertEquals("requestedAmount mismatch", amountVnd, res.requestedAmountVnd)
        assertEquals("effectiveTarget mismatch", expectedTarget, res.effectiveTargetVnd)
        assertEquals("unreturnedSub500 mismatch", expectedTarget - amountVnd, res.unreturnedSub500Vnd)
        assertTrue("unreturnedSub500 out of range", res.unreturnedSub500Vnd in 0L..499L)
        assertEquals(goal, res.goal)

        val primary = res.primary
        assertRecommendationInvariants(wallet, amountVnd, expectedTarget, primary)

        val seenPaid = mutableSetOf<Map<VndDenomination, Int>>()
        seenPaid.add(primary.paidBills)
        val seenGoals = mutableSetOf<PaymentGoal>()
        seenGoals.add(goal)
        for (alt in res.alternatives) {
            assertTrue("Duplicate goal in alternatives: ${alt.goal}", seenGoals.add(alt.goal))
            assertTrue("Duplicate paidBills in alternatives for $amountVnd / $wallet", seenPaid.add(alt.recommendation.paidBills))
            assertRecommendationInvariants(wallet, amountVnd, expectedTarget, alt.recommendation)
        }
    }

    private fun assertRecommendationInvariants(
        wallet: VndWallet,
        requested: Long,
        effectiveTarget: Long,
        rec: PaymentRecommendation
    ) {
        assertTrue("Must pay at least one bill", rec.paidBillCount > 0)
        val recomputedPaid = rec.paidBills.entries.sumOf { (d, c) ->
            assertTrue("Non-positive paid count for $d", c > 0)
            assertTrue("Paid more $d than owned ($c > ${wallet.countOf(d)})", c <= wallet.countOf(d))
            d.valueVnd * c.toLong()
        }
        assertEquals("paidAmountVnd mismatch", recomputedPaid, rec.paidAmountVnd)
        assertEquals("paidBillCount mismatch", rec.paidBills.values.sum(), rec.paidBillCount)
        assertTrue("paidAmount < requested", rec.paidAmountVnd >= requested)
        assertTrue("paidAmount < effectiveTarget", rec.paidAmountVnd >= effectiveTarget)
        assertEquals("changeAmountVnd mismatch", rec.paidAmountVnd - effectiveTarget, rec.changeAmountVnd)
        assertEquals(
            "expectedChangeBills mismatch",
            VndChangeCalculator.greedyChangeBreakdown(rec.changeAmountVnd),
            rec.expectedChangeBills
        )
        assertEquals("changeBillCount mismatch", rec.expectedChangeBills.values.sum(), rec.changeBillCount)

        // Invariant 1: disjointness
        for (denom in denoms) {
            val p = rec.paidBills[denom] ?: 0
            val c = rec.expectedChangeBills[denom] ?: 0
            assertFalse("Overlap detected on $denom: paid=$p change=$c", p > 0 && c > 0)

            val rem = rec.remainingWallet.countOf(denom)
            assertEquals("Denom conservation failed for $denom", wallet.countOf(denom) - p + c, rem)
            assertTrue("Negative remaining count for $denom", rem >= 0)
        }

        // Invariant 2: change < maxPaidDenom
        val maxPaidDenom = rec.paidBills.keys.maxBy { it.valueVnd }
        assertTrue(
            "Change ${rec.changeAmountVnd} >= maxPaidDenom ${maxPaidDenom.valueVnd} for paid=${rec.paidBills}, target=$effectiveTarget",
            rec.changeAmountVnd < maxPaidDenom.valueVnd
        )

        // Value conservation
        assertEquals(
            "Value conservation failed",
            wallet.totalAmountVnd - effectiveTarget,
            rec.remainingWallet.totalAmountVnd
        )
        assertEquals(
            "walletBillCountDelta mismatch",
            rec.remainingWallet.totalBillCount - wallet.totalBillCount,
            rec.walletBillCountDelta
        )
        assertEquals(
            "cottonBillCountDelta mismatch",
            rec.remainingWallet.cottonBillCount - wallet.cottonBillCount,
            rec.cottonBillCountDelta
        )
        assertEquals(
            "hasBlueNoteConfusionRisk mismatch",
            rec.paidBills.containsKey(VndDenomination.D500K) || rec.paidBills.containsKey(VndDenomination.D20K),
            rec.hasBlueNoteConfusionRisk
        )
        assertEquals("isExactPayment mismatch", rec.changeAmountVnd == 0L, rec.isExactPayment)
    }

    @Test
    fun parseAmountInput_handlesRawSeparatorsCurrencyAndKShorthand() {
        assertEquals(0L, VndChangeCalculator.parseAmountInput(""))
        assertEquals(0L, VndChangeCalculator.parseAmountInput("   "))
        assertEquals(0L, VndChangeCalculator.parseAmountInput("abc"))
        assertEquals(73_000L, VndChangeCalculator.parseAmountInput("73000"))
        assertEquals(73_000L, VndChangeCalculator.parseAmountInput("73,000"))
        assertEquals(120_000L, VndChangeCalculator.parseAmountInput("120.000đ"))
        assertEquals(45_000L, VndChangeCalculator.parseAmountInput("45,000 VND"))
        assertEquals(35_000L, VndChangeCalculator.parseAmountInput("35k"))
        assertEquals(35_500L, VndChangeCalculator.parseAmountInput("35.5K"))
        assertEquals(12_500L, VndChangeCalculator.parseAmountInput("12,5k"))
        assertEquals(39_500L, VndChangeCalculator.parseAmountInput("39,500 ₫"))
        assertEquals(VndChangeCalculator.MAX_SUPPORTED_AMOUNT_VND, VndChangeCalculator.parseAmountInput("999999999999999"))
    }

    @Test
    fun goldenRealVietnamScenarios_produceTravelerExpectedRecommendations() {
        // 1. 73,000 VND smart over-tendering: 100k + 20k + 2k + 1k -> 50k (1 clean bill)
        val wallet73 = VndWallet.of(
            VndDenomination.D100K to 1,
            VndDenomination.D20K to 1,
            VndDenomination.D2K to 1,
            VndDenomination.D1K to 1
        )
        val res73 = VndChangeCalculator.calculate(wallet73, 73_000L, PaymentGoal.CLEANEST) as ChangeCalculationResult.Success
        assertEquals(123_000L, res73.primary.paidAmountVnd)
        assertEquals(50_000L, res73.primary.changeAmountVnd)
        assertEquals(mapOf(VndDenomination.D50K to 1), res73.primary.expectedChangeBills)
        assertEquals(23_000L, res73.primary.smartOverpayExtraVnd)

        // 2. 73,000 VND with 100k + 1k x 3 -> 20k + 10k (0 cotton bills returned)
        val wallet73b = VndWallet.of(
            VndDenomination.D100K to 1,
            VndDenomination.D1K to 3
        )
        val res73b = VndChangeCalculator.calculate(wallet73b, 73_000L, PaymentGoal.CLEANEST) as ChangeCalculationResult.Success
        assertEquals(103_000L, res73b.primary.paidAmountVnd)
        assertEquals(30_000L, res73b.primary.changeAmountVnd)
        assertEquals(mapOf(VndDenomination.D20K to 1, VndDenomination.D10K to 1), res73b.primary.expectedChangeBills)
        assertEquals(0, res73b.primary.changeCottonBillCount)

        // 3. 39,500 VND eliminating 500 VND note: 50k + 500 -> 10k + 1k (no 500 VND returned)
        val wallet395 = VndWallet.of(
            VndDenomination.D50K to 1,
            VndDenomination.D500 to 1
        )
        val res395 = VndChangeCalculator.calculate(wallet395, 39_500L, PaymentGoal.CLEANEST) as ChangeCalculationResult.Success
        assertEquals(50_500L, res395.primary.paidAmountVnd)
        assertEquals(11_000L, res395.primary.changeAmountVnd)
        assertEquals(0, res395.primary.expectedChangeBills[VndDenomination.D500] ?: 0)
        assertEquals(500L, res395.primary.smartOverpayExtraVnd)

        // 4. 30,000 VND with 20k x 4 -> anti-currency-exchange check (must pay 40k -> 10k, NEVER 80k -> 50k)
        val wallet20s = VndWallet.of(VndDenomination.D20K to 4)
        for (goal in PaymentGoal.entries) {
            val res = VndChangeCalculator.calculate(wallet20s, 30_000L, goal) as ChangeCalculationResult.Success
            assertEquals("Goal $goal should pay 40k, not 80k", 40_000L, res.primary.paidAmountVnd)
            assertEquals(10_000L, res.primary.changeAmountVnd)
        }

        // 5. 500k mart breaking: 500k + 20k + 2k + 1k -> 200k x 2 + 50k
        val walletMart = VndWallet.of(
            VndDenomination.D500K to 1,
            VndDenomination.D100K to 1,
            VndDenomination.D20K to 1,
            VndDenomination.D2K to 1,
            VndDenomination.D1K to 1
        )
        val resBreak = VndChangeCalculator.calculate(walletMart, 73_000L, PaymentGoal.BREAK_LARGE_BILL) as ChangeCalculationResult.Success
        assertTrue(resBreak.primary.paidBills.containsKey(VndDenomination.D500K))
        assertEquals(523_000L, resBreak.primary.paidAmountVnd)
        assertEquals(450_000L, resBreak.primary.changeAmountVnd)
        assertEquals(
            mapOf(VndDenomination.D200K to 2, VndDenomination.D50K to 1),
            resBreak.primary.expectedChangeBills
        )
        assertTrue(resBreak.primary.hasBlueNoteConfusionRisk)
    }

    @Test
    fun bruteForceOracle_matchesAcrossThousandsOfSmallWalletGoalCombinations() {
        val rng = Random(42_026L)
        var verifiedPairs = 0
        var verifiedGoalChecks = 0
        val mismatches = mutableListOf<String>()

        // Exhaustive deterministic set of small tricky wallets + amounts
        val deterministicWallets = listOf(
            VndWallet.of(VndDenomination.D50K to 1, VndDenomination.D20K to 2, VndDenomination.D10K to 1, VndDenomination.D5K to 2, VndDenomination.D2K to 2, VndDenomination.D1K to 3, VndDenomination.D500 to 2),
            VndWallet.of(VndDenomination.D100K to 1, VndDenomination.D50K to 1, VndDenomination.D20K to 2, VndDenomination.D10K to 1, VndDenomination.D2K to 2, VndDenomination.D1K to 3, VndDenomination.D500 to 2),
            VndWallet.of(VndDenomination.D500K to 1, VndDenomination.D200K to 1, VndDenomination.D50K to 1, VndDenomination.D20K to 1, VndDenomination.D10K to 1, VndDenomination.D5K to 1, VndDenomination.D2K to 1, VndDenomination.D1K to 2, VndDenomination.D500 to 1),
            VndWallet.of(VndDenomination.D20K to 4, VndDenomination.D10K to 2, VndDenomination.D5K to 2, VndDenomination.D2K to 3, VndDenomination.D1K to 2),
            VndWallet.of(VndDenomination.D10K to 2, VndDenomination.D5K to 2, VndDenomination.D2K to 3, VndDenomination.D1K to 3, VndDenomination.D500 to 3),
            VndWallet.of(VndDenomination.D200K to 1, VndDenomination.D100K to 1, VndDenomination.D20K to 1, VndDenomination.D5K to 2, VndDenomination.D2K to 2, VndDenomination.D1K to 2, VndDenomination.D500 to 2)
        )
        val deterministicAmounts = listOf(
            1L, 499L, 500L, 501L, 1_000L, 1_500L, 3_500L, 4_000L, 6_500L, 8_000L, 9_500L,
            11_000L, 13_500L, 17_000L, 19_500L, 23_000L, 27_500L, 30_000L, 33_333L, 39_500L,
            43_000L, 48_500L, 53_000L, 67_500L, 73_000L, 88_000L, 97_500L, 113_000L, 149_500L
        )

        val cases = mutableListOf<Pair<VndWallet, Long>>()
        for (w in deterministicWallets) {
            for (a in deterministicAmounts) {
                if (w.totalAmountVnd >= VndChangeCalculator.ceilTo500(a)) {
                    cases.add(w to a)
                }
            }
        }

        // Add 600 randomized bounded wallets (subset size kept <= ~15k for fast oracle execution)
        repeat(600) {
            val counts = linkedMapOf<VndDenomination, Int>()
            // Choose up to 6 denominations with 0..3 bills each (product <= 4^6 = 4096)
            val chosen = denoms.shuffled(rng).take(rng.nextInt(2, 7))
            for (d in chosen) {
                counts[d] = rng.nextInt(1, 4)
            }
            val wallet = VndWallet(counts)
            val maxAmt = wallet.totalAmountVnd
            val amt = when (rng.nextInt(4)) {
                0 -> (rng.nextLong(1L, (maxAmt / 500L).coerceAtLeast(1L) + 1L)) * 500L
                1 -> rng.nextLong(1L, maxAmt + 1L)
                2 -> ((rng.nextLong(1L, (maxAmt / 1000L).coerceAtLeast(1L) + 1L)) * 1000L).coerceAtMost(maxAmt)
                else -> (rng.nextLong(1L, (maxAmt / 500L).coerceAtLeast(1L) + 1L) * 500L - rng.nextLong(1L, 500L)).coerceAtLeast(1L)
            }
            cases.add(wallet to amt)
        }

        for ((wallet, amount) in cases) {
            val target = VndChangeCalculator.ceilTo500(amount)
            val allValid = bruteForceCandidates(wallet, target)
            assertTrue("Oracle found no valid candidates for $wallet amount=$amount", allValid.isNotEmpty())
            verifiedPairs++

            for (goal in PaymentGoal.entries) {
                verifiedGoalChecks++
                val oracleBest = allValid.minWith(oracleComparator(goal))
                val solverRes = VndChangeCalculator.calculate(wallet, amount, goal) as ChangeCalculationResult.Success
                assertSuccessInvariants(wallet, amount, goal, solverRes)

                val solverCand = recToOracleCandidate(wallet, solverRes.primary)
                val oracleTuple = objectiveTuple(goal, oracleBest)
                val solverTuple = objectiveTuple(goal, solverCand)
                if (oracleTuple != solverTuple) {
                    if (mismatches.size < 15) {
                        mismatches.add(
                            "MISMATCH goal=$goal amount=$amount wallet=${wallet.toNonZeroCountMap()}\n" +
                                "  oracleTuple=$oracleTuple paid=${denoms.indices.filter { oracleBest.paid[it] > 0 }.associate { denoms[it] to oracleBest.paid[it] }}\n" +
                                "  solverTuple=$solverTuple paid=${solverRes.primary.paidBills}"
                        )
                    }
                }
            }
        }

        assertTrue(
            "Oracle mismatches found (${mismatches.size} shown, checked $verifiedPairs pairs / $verifiedGoalChecks goal evaluations):\n" +
                mismatches.joinToString("\n"),
            mismatches.isEmpty()
        )
        assertTrue("Expected at least 3,000 oracle goal checks, got $verifiedGoalChecks", verifiedGoalChecks >= 3000)
    }

    @Test
    fun massiveCombinatorialAndRandomizedSweep_25000PlusEvaluations() {
        val rng = Random(20_261_228L)
        val curatedWallets = mutableListOf(
            VndWallet.EMPTY,
            VndWallet.of(VndDenomination.D500K to 1),
            VndWallet.of(VndDenomination.D500K to 5),
            VndWallet.of(VndDenomination.D500 to 1),
            VndWallet.of(VndDenomination.D1K to 10, VndDenomination.D500 to 10),
            VndWallet.of(VndDenomination.D500K to 2, VndDenomination.D200K to 3, VndDenomination.D100K to 4, VndDenomination.D50K to 3, VndDenomination.D20K to 5, VndDenomination.D10K to 4, VndDenomination.D5K to 6, VndDenomination.D2K to 5, VndDenomination.D1K to 8, VndDenomination.D500 to 4),
            VndWallet.of(VndDenomination.D500K to 1, VndDenomination.D20K to 6, VndDenomination.D5K to 3, VndDenomination.D2K to 4, VndDenomination.D1K to 5, VndDenomination.D500 to 3),
            VndWallet.of(VndDenomination.D100K to 5, VndDenomination.D50K to 3, VndDenomination.D10K to 7, VndDenomination.D2K to 9, VndDenomination.D500 to 5)
        )
        // Single-bill wallets for every denomination
        for (d in denoms) {
            curatedWallets.add(VndWallet.of(d to 1))
        }
        // Missing one denomination tourist wallets
        for (missing in denoms) {
            val map = linkedMapOf<VndDenomination, Int>()
            for (d in denoms) {
                if (d != missing) map[d] = 3
            }
            curatedWallets.add(VndWallet(map))
        }

        val curatedAmounts = listOf(
            -1_000L, 0L, 1L, 499L, 500L, 501L, 1_000L, 1_500L, 3_500L, 12_500L,
            23_000L, 30_000L, 33_333L, 35_500L, 39_500L, 43_334L, 50_000L, 67_000L,
            73_000L, 88_500L, 99_000L, 100_000L, 127_000L, 173_500L, 245_000L,
            499_500L, 500_000L, 523_000L, 777_500L, 1_234_500L, 3_500_000L
        )

        var totalChecks = 0

        fun verifyAllGoals(wallet: VndWallet, amount: Long) {
            val target = VndChangeCalculator.ceilTo500(amount)
            val results = PaymentGoal.entries.map { goal ->
                totalChecks++
                goal to VndChangeCalculator.calculate(wallet, amount, goal)
            }

            when {
                amount <= 0L -> results.forEach { (_, r) -> assertTrue(r is ChangeCalculationResult.EmptyAmount) }
                wallet.isEmpty -> results.forEach { (_, r) -> assertTrue(r is ChangeCalculationResult.EmptyWallet) }
                wallet.totalAmountVnd < target -> results.forEach { (_, r) ->
                    val ins = r as ChangeCalculationResult.InsufficientFunds
                    assertEquals(target - wallet.totalAmountVnd, ins.shortageVnd)
                }
                else -> {
                    val successes = results.map { (g, r) ->
                        val s = r as ChangeCalculationResult.Success
                        assertSuccessInvariants(wallet, amount, g, s)
                        g to recToOracleCandidate(wallet, s.primary)
                    }.toMap()

                    val minChange = successes.getValue(PaymentGoal.MIN_CHANGE_AMOUNT)
                    val minBills = successes.getValue(PaymentGoal.MIN_BILLS_HANDED)
                    val clearSmall = successes.getValue(PaymentGoal.CLEAR_SMALL_BILLS)
                    val cleanest = successes.getValue(PaymentGoal.CLEANEST)

                    for ((g, c) in successes) {
                        assertTrue("MIN_CHANGE_AMOUNT violated vs $g for amt=$amount wallet=${wallet.toNonZeroCountMap()}", minChange.changeAmountVnd <= c.changeAmountVnd)
                        assertTrue("MIN_BILLS_HANDED violated vs $g for amt=$amount wallet=${wallet.toNonZeroCountMap()}", minBills.paidBillCount <= c.paidBillCount)
                        assertTrue("CLEAR_SMALL_BILLS violated vs $g for amt=$amount wallet=${wallet.toNonZeroCountMap()}", clearSmall.remainingBillCount <= c.remainingBillCount)
                        assertTrue("CLEANEST violated vs $g for amt=$amount wallet=${wallet.toNonZeroCountMap()}", cleanest.cleanPenalty <= c.cleanPenalty)
                    }
                }
            }
        }

        // 1. Curated wallets x curated amounts
        for (wallet in curatedWallets) {
            for (amount in curatedAmounts) {
                verifyAllGoals(wallet, amount)
            }
        }

        // 2. 4,500 random wallets x amounts (22,500+ checks across all 5 goals)
        repeat(4_500) {
            val map = linkedMapOf<VndDenomination, Int>()
            val pattern = rng.nextInt(5)
            for (d in denoms) {
                val count = when (pattern) {
                    0 -> if (rng.nextBoolean()) rng.nextInt(0, 6) else 0
                    1 -> if (!d.isPolymer) rng.nextInt(0, 15) else rng.nextInt(0, 3)
                    2 -> if (d.valueVnd >= 50_000L) rng.nextInt(0, 6) else rng.nextInt(0, 3)
                    3 -> if (rng.nextInt(3) == 0) rng.nextInt(1, 20) else 0
                    else -> rng.nextInt(0, 8)
                }
                if (count > 0) map[d] = count
            }
            val wallet = VndWallet(map)
            val amount = if (wallet.isEmpty) {
                rng.nextLong(1L, 500_000L)
            } else {
                val maxAmt = wallet.totalAmountVnd
                when (rng.nextInt(6)) {
                    0 -> rng.nextLong(1L, maxAmt + 1L)
                    1 -> (rng.nextLong(1L, (maxAmt / 500L).coerceAtLeast(1L) + 1L)) * 500L
                    2 -> ((rng.nextLong(1L, (maxAmt / 1000L).coerceAtLeast(1L) + 1L)) * 1000L).coerceAtMost(maxAmt)
                    3 -> rng.nextLong(1L, minOf(maxAmt, 150_000L) + 1L)
                    4 -> maxAmt // exact full wallet drain
                    else -> maxAmt + rng.nextLong(1L, 100_000L) // insufficient funds check
                }
            }
            verifyAllGoals(wallet, amount)
        }

        // 3. Max-capacity wallet (500 bills of every denomination = 444,250,000 VND) & huge hotel bills
        val maxWallet = VndWallet(denoms.associateWith { VndWallet.MAX_BILLS_PER_DENOMINATION })
        assertEquals(444_250_000L, maxWallet.totalAmountVnd)
        for (hugeAmt in listOf(39_500L, 1_234_500L, 15_750_000L, 85_000_000L)) {
            val startMs = System.currentTimeMillis()
            verifyAllGoals(maxWallet, hugeAmt)
            val elapsedMs = System.currentTimeMillis() - startMs
            assertTrue("Huge wallet calc for $hugeAmt took too long: ${elapsedMs}ms", elapsedMs < 15_000L)
        }

        assertTrue("Expected at least 25,000 total evaluations, got $totalChecks", totalChecks >= 25_000)
    }

    @Test
    fun regression_maxCapacityWalletChangeNeverDropsBills() {
        // Exact failing dataset discovered during massive sweep: 500 bills of every denomination.
        val maxWallet = VndWallet(denoms.associateWith { VndWallet.MAX_BILLS_PER_DENOMINATION })
        assertEquals(444_250_000L, maxWallet.totalAmountVnd)

        for (amount in listOf(39_500L, 1_234_500L, 15_750_000L, 85_000_000L)) {
            for (goal in PaymentGoal.entries) {
                val res = VndChangeCalculator.calculate(maxWallet, amount, goal) as ChangeCalculationResult.Success
                assertSuccessInvariants(maxWallet, amount, goal, res)
            }
        }

        // Also ensure adjustCount(-1) from 501 steps down cleanly to 500, and +1 at 501 preserves 501.
        val boosted = maxWallet.applyTransaction(
            paid = mapOf(VndDenomination.D500K to 1),
            receivedChange = mapOf(VndDenomination.D200K to 2, VndDenomination.D50K to 1, VndDenomination.D10K to 1)
        )
        assertEquals(501, boosted.countOf(VndDenomination.D10K))
        assertEquals(501, boosted.adjustCount(VndDenomination.D10K, 1).countOf(VndDenomination.D10K))
        assertEquals(500, boosted.adjustCount(VndDenomination.D10K, -1).countOf(VndDenomination.D10K))
    }

    @Test
    fun adversarialOverlappingChangeOracle_matchesBruteForce() {
        val rng = Random(99_887_766L)
        var checkedPairs = 0
        var checkedGoals = 0
        val mismatches = mutableListOf<String>()

        repeat(2_000) {
            // Focus on dense low/mid-denomination wallets where greedy change frequently overlaps paid bills.
            val candidateDenoms = listOf(
                VndDenomination.D100K,
                VndDenomination.D50K,
                VndDenomination.D20K,
                VndDenomination.D10K,
                VndDenomination.D5K,
                VndDenomination.D2K,
                VndDenomination.D1K,
                VndDenomination.D500
            ).shuffled(rng).take(rng.nextInt(4, 7))
            val counts = linkedMapOf<VndDenomination, Int>()
            for (d in candidateDenoms) {
                counts[d] = rng.nextInt(1, 4)
            }
            val wallet = VndWallet(counts)
            val maxAmt = wallet.totalAmountVnd
            val amount = ((rng.nextLong(1L, (maxAmt / 500L).coerceAtLeast(1L) + 1L)) * 500L)
                .coerceAtMost(maxAmt)

            val allValid = bruteForceCandidates(wallet, amount)
            assertTrue("Oracle empty for $wallet amount=$amount", allValid.isNotEmpty())
            checkedPairs++

            for (goal in PaymentGoal.entries) {
                checkedGoals++
                val oracleBest = allValid.minWith(oracleComparator(goal))
                val solverRes = VndChangeCalculator.calculate(wallet, amount, goal) as ChangeCalculationResult.Success
                assertSuccessInvariants(wallet, amount, goal, solverRes)

                val solverCand = recToOracleCandidate(wallet, solverRes.primary)
                val oracleTuple = objectiveTuple(goal, oracleBest)
                val solverTuple = objectiveTuple(goal, solverCand)
                if (oracleTuple != solverTuple && mismatches.size < 15) {
                    mismatches.add(
                        "ADVERSARIAL MISMATCH goal=$goal amount=$amount wallet=${wallet.toNonZeroCountMap()}\n" +
                            "  oracleTuple=$oracleTuple paid=${denoms.indices.filter { oracleBest.paid[it] > 0 }.associate { denoms[it] to oracleBest.paid[it] }}\n" +
                            "  solverTuple=$solverTuple paid=${solverRes.primary.paidBills}"
                    )
                }
            }
        }

        assertTrue(
            "Adversarial oracle mismatches found (${mismatches.size} shown, $checkedPairs pairs / $checkedGoals checks):\n" +
                mismatches.joinToString("\n"),
            mismatches.isEmpty()
        )
    }

    @Test
    fun chainedMultiStepPayments_conserveCashAcrossFullSequences() {
        val rng = Random(7_777_777L)
        var transitions = 0

        repeat(100) {
            var wallet = VndWallet(
                denoms.associateWith { denom ->
                    when {
                        denom.valueVnd >= 100_000L -> rng.nextInt(1, 5)
                        denom.valueVnd >= 10_000L -> rng.nextInt(0, 6)
                        else -> rng.nextInt(0, 8)
                    }
                }
            )
            repeat(20) {
                if (wallet.isEmpty) return@repeat
                val goal = PaymentGoal.entries[rng.nextInt(PaymentGoal.entries.size)]
                val spend = rng.nextLong(500L, minOf(wallet.totalAmountVnd, 250_000L) + 1L)
                val target = VndChangeCalculator.ceilTo500(spend)
                if (target > wallet.totalAmountVnd) return@repeat

                val beforeTotal = wallet.totalAmountVnd
                val res = VndChangeCalculator.calculate(wallet, spend, goal) as ChangeCalculationResult.Success
                assertSuccessInvariants(wallet, spend, goal, res)
                wallet = res.primary.remainingWallet
                assertEquals(beforeTotal - target, wallet.totalAmountVnd)
                transitions++
            }
        }
        assertTrue("Expected at least 1,000 chained transitions, got $transitions", transitions >= 1_000)
    }
}
