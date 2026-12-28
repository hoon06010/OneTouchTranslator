package com.onetouch.translator.cash

import kotlinx.serialization.Serializable
import java.text.NumberFormat
import java.util.EnumMap
import java.util.Locale

/**
 * All 10 circulating Vietnamese Dong (VND) banknotes in descending denomination order.
 */
@Serializable
enum class VndDenomination(
    val valueVnd: Long,
    val shortLabel: String,
    val koreanLabel: String,
    val isPolymer: Boolean,
    val colorHint: String
) {
    D500K(500_000L, "500k", "50만 동", isPolymer = true, colorHint = "청록 · 2만동과 색상 주의"),
    D200K(200_000L, "200k", "20만 동", isPolymer = true, colorHint = "적갈"),
    D100K(100_000L, "100k", "10만 동", isPolymer = true, colorHint = "초록"),
    D50K(50_000L, "50k", "5만 동", isPolymer = true, colorHint = "분홍"),
    D20K(20_000L, "20k", "2만 동", isPolymer = true, colorHint = "파랑 · 50만동과 색상 주의"),
    D10K(10_000L, "10k", "1만 동", isPolymer = true, colorHint = "노랑"),
    D5K(5_000L, "5k", "5천 동", isPolymer = false, colorHint = "파랑 · 면 소액권"),
    D2K(2_000L, "2k", "2천 동", isPolymer = false, colorHint = "회갈 · 면 소액권"),
    D1K(1_000L, "1k", "1천 동", isPolymer = false, colorHint = "보라 · 면 소액권"),
    D500(500L, "500", "500 동", isPolymer = false, colorHint = "분홍 · 면 소액권");

    val unit500: Int
        get() = (valueVnd / 500L).toInt()

    companion object {
        val DESCENDING: List<VndDenomination> = entries
        val POLYMER: List<VndDenomination> = entries.filter { it.isPolymer }
        val COTTON: List<VndDenomination> = entries.filter { !it.isPolymer }
    }
}

/**
 * Immutable snapshot of VND banknotes currently held in the user's wallet.
 * Every denomination count is clamped to `0..MAX_BILLS_PER_DENOMINATION`.
 */
data class VndWallet(
    val counts: Map<VndDenomination, Int> = emptyMap()
) {
    private val normalizedCounts: Map<VndDenomination, Int> = buildMap {
        VndDenomination.DESCENDING.forEach { denom ->
            val clamped = (counts[denom] ?: 0).coerceIn(0, MAX_STORAGE_BILLS_PER_DENOMINATION)
            if (clamped > 0) {
                put(denom, clamped)
            }
        }
    }

    val totalAmountVnd: Long
        get() = VndDenomination.DESCENDING.sumOf { denom ->
            countOf(denom).toLong() * denom.valueVnd
        }

    val totalBillCount: Int
        get() = normalizedCounts.values.sum()

    val cottonBillCount: Int
        get() = VndDenomination.COTTON.sumOf { countOf(it) }

    val polymerBillCount: Int
        get() = VndDenomination.POLYMER.sumOf { countOf(it) }

    val isEmpty: Boolean
        get() = totalBillCount == 0

    fun countOf(denom: VndDenomination): Int = normalizedCounts[denom] ?: 0

    fun toFullCountMap(): Map<VndDenomination, Int> {
        val map = linkedMapOf<VndDenomination, Int>()
        VndDenomination.DESCENDING.forEach { denom ->
            map[denom] = countOf(denom)
        }
        return map
    }

    fun toNonZeroCountMap(): Map<VndDenomination, Int> =
        normalizedCounts.toMap(linkedMapOf())

    fun withCount(denom: VndDenomination, count: Int): VndWallet {
        val updated = toFullCountMap().toMutableMap()
        updated[denom] = count.coerceIn(0, MAX_BILLS_PER_DENOMINATION)
        return VndWallet(updated)
    }

    fun adjustCount(denom: VndDenomination, delta: Int): VndWallet {
        val current = countOf(denom).toLong()
        val upperBound = if (delta > 0) {
            maxOf(current, MAX_BILLS_PER_DENOMINATION.toLong())
        } else {
            MAX_STORAGE_BILLS_PER_DENOMINATION.toLong()
        }
        val next = (current + delta.toLong()).coerceIn(0L, upperBound).toInt()
        val updated = toFullCountMap().toMutableMap()
        updated[denom] = next
        return VndWallet(updated)
    }

    fun applyTransaction(
        paid: Map<VndDenomination, Int>,
        receivedChange: Map<VndDenomination, Int>
    ): VndWallet {
        val updated = EnumMap<VndDenomination, Int>(VndDenomination::class.java)
        VndDenomination.DESCENDING.forEach { denom ->
            val current = countOf(denom).toLong()
            val paidCount = (paid[denom] ?: 0).coerceAtLeast(0).toLong()
            val changeCount = (receivedChange[denom] ?: 0).coerceAtLeast(0).toLong()
            val next = (current - paidCount + changeCount)
                .coerceIn(0L, MAX_STORAGE_BILLS_PER_DENOMINATION.toLong())
                .toInt()
            updated[denom] = next
        }
        return VndWallet(updated)
    }

    companion object {
        const val MAX_BILLS_PER_DENOMINATION = 500
        const val MAX_STORAGE_BILLS_PER_DENOMINATION = 10_000
        val EMPTY = VndWallet()

        fun of(vararg pairs: Pair<VndDenomination, Int>): VndWallet =
            VndWallet(pairs.toMap())
    }
}

/**
 * Payment optimization goal selected by the traveler.
 */
enum class PaymentGoal(
    val title: String,
    val chipLabel: String,
    val description: String
) {
    CLEANEST(
        title = "깔끔하게 지불",
        chipLabel = "깔끔하게",
        description = "거스름돈과 주고받는 지폐 장수를 모두 줄여 가장 깔끔하게 계산해요"
    ),
    CLEAR_SMALL_BILLS(
        title = "잔돈 털기",
        chipLabel = "잔돈 털기",
        description = "지갑 속 소액권(500~20,000동)을 최대한 소진·합쳐서 지갑 장수를 줄여요"
    ),
    MIN_CHANGE_AMOUNT(
        title = "거스름돈 최소",
        chipLabel = "거스름돈 최소",
        description = "택시·노점상에서 거스름돈이 없을 때 초과 지불 금액을 최소로 맞춰요"
    ),
    MIN_BILLS_HANDED(
        title = "최소 장수 지불",
        chipLabel = "최소 장수",
        description = "바쁠 때 지갑에서 꺼내는 지폐 장수를 가장 적게 내요"
    ),
    BREAK_LARGE_BILL(
        title = "고액권 깨기",
        chipLabel = "고액권 깨기",
        description = "마트·카페에서 50만·20만동 고액권을 우선 깨고 깔끔한 잔돈을 받아요"
    );

    companion object {
        fun fromNameOrDefault(name: String?): PaymentGoal =
            entries.firstOrNull { it.name == name } ?: CLEANEST
    }
}

/**
 * Single recommended cash payment breakdown.
 */
data class PaymentRecommendation(
    val goal: PaymentGoal,
    val requestedAmountVnd: Long,
    val effectiveTargetVnd: Long,
    val unreturnedSub500Vnd: Long,
    val paidBills: Map<VndDenomination, Int>,
    val paidAmountVnd: Long,
    val paidBillCount: Int,
    val paidCottonBillCount: Int,
    val changeAmountVnd: Long,
    val expectedChangeBills: Map<VndDenomination, Int>,
    val changeBillCount: Int,
    val changeCottonBillCount: Int,
    val remainingWallet: VndWallet,
    val walletBillCountDelta: Int,
    val cottonBillCountDelta: Int,
    val isExactPayment: Boolean,
    val smartOverpayExtraVnd: Long,
    val hasBlueNoteConfusionRisk: Boolean,
    val headlineBadge: String,
    val reasonSummary: String
)

data class AlternativeRecommendation(
    val goal: PaymentGoal,
    val recommendation: PaymentRecommendation
)

sealed interface ChangeCalculationResult {
    data object EmptyAmount : ChangeCalculationResult

    data class EmptyWallet(
        val requestedAmountVnd: Long
    ) : ChangeCalculationResult

    data class InsufficientFunds(
        val requestedAmountVnd: Long,
        val effectiveTargetVnd: Long,
        val walletTotalVnd: Long,
        val shortageVnd: Long
    ) : ChangeCalculationResult

    data class Success(
        val requestedAmountVnd: Long,
        val effectiveTargetVnd: Long,
        val unreturnedSub500Vnd: Long,
        val goal: PaymentGoal,
        val primary: PaymentRecommendation,
        val alternatives: List<AlternativeRecommendation>
    ) : ChangeCalculationResult
}

/**
 * Pure-Kotlin exact optimizer for VND cash payments and change calculation.
 *
 * Uses `maxIdx`-bucketed monotonic-deque bounded knapsack DP with two passes
 * (min paid bills, max paid bills) tie-broken toward clearing cotton/small notes.
 */
object VndChangeCalculator {
    const val MAX_SUPPORTED_AMOUNT_VND = 999_999_500L

    private val DENOMS = VndDenomination.DESCENDING
    private val DENOM_COUNT = DENOMS.size
    private val STEPS = IntArray(DENOM_COUNT) { DENOMS[it].unit500 }
    private val VALUES = LongArray(DENOM_COUNT) { DENOMS[it].valueVnd }

    private val SMALL_BONUS = longArrayOf(
        1L,       // D500K
        2L,       // D200K
        4L,       // D100K
        8L,       // D50K
        12L,      // D20K
        15L,      // D10K
        10_025L,  // D5K (cotton)
        10_030L,  // D2K (cotton)
        10_035L,  // D1K (cotton)
        10_040L   // D500 (cotton)
    )

    private const val COUNT_WEIGHT = 1_000_000_000L
    private const val UNREACHABLE = Long.MIN_VALUE / 4L

    private val WEIGHTS_MIN_PAID = LongArray(DENOM_COUNT) { -COUNT_WEIGHT + SMALL_BONUS[it] }
    private val WEIGHTS_MAX_PAID = LongArray(DENOM_COUNT) { COUNT_WEIGHT + SMALL_BONUS[it] }

    private class IntArrayKey(val values: IntArray) {
        private val hash: Int = values.contentHashCode()
        override fun hashCode(): Int = hash
        override fun equals(other: Any?): Boolean =
            other is IntArrayKey && values.contentEquals(other.values)
    }

    internal data class Candidate(
        val paid: IntArray,
        val paidAmountVnd: Long,
        val paidBillCount: Int,
        val paidCottonBillCount: Int,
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
        val maxPaidValueVnd: Long
            get() = VALUES[maxPaidIndex]
    }

    fun ceilTo500(amountVnd: Long): Long {
        if (amountVnd <= 0L) return 0L
        val clamped = amountVnd.coerceAtMost(MAX_SUPPORTED_AMOUNT_VND)
        val rem = clamped % 500L
        return if (rem == 0L) clamped else clamped + (500L - rem)
    }

    fun greedyChangeBreakdown(changeAmountVnd: Long): Map<VndDenomination, Int> {
        val arr = greedyChangeArray(changeAmountVnd)
        return arrayToDescendingMap(arr)
    }

    internal fun greedyChangeArray(changeAmountVnd: Long): IntArray {
        val result = IntArray(DENOM_COUNT)
        var remaining = changeAmountVnd.coerceAtLeast(0L)
        for (i in 0 until DENOM_COUNT) {
            val denomVal = VALUES[i]
            if (remaining >= denomVal) {
                val qty = (remaining / denomVal).toInt()
                result[i] = qty
                remaining -= qty.toLong() * denomVal
            }
        }
        return result
    }

    /**
     * Parses user-typed or pasted VND strings such as `"73000"`, `"73,000"`, `"120.000"`,
     * `"35k"`, or `"35.5K"`. Returns `0L` for blank/invalid input and clamps to
     * `MAX_SUPPORTED_AMOUNT_VND`.
     */
    fun parseAmountInput(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return 0L

        val normalized = trimmed
            .replace("₫", "")
            .replace("đ", "", ignoreCase = true)
            .replace("vnd", "", ignoreCase = true)
            .replace("동", "")
            .replace("원", "")
            .replace(" ", "")
            .replace("_", "")

        if (normalized.isEmpty()) return 0L

        // Shorthand like "35k", "35.5K", "1,2k"
        val kMatch = Regex("""^(\d+(?:[.,]\d+)?)[kK]$""").matchEntire(normalized)
        if (kMatch != null) {
            val numStr = kMatch.groupValues[1].replace(',', '.')
            val value = numStr.toDoubleOrNull() ?: return 0L
            if (!value.isFinite() || value <= 0.0) return 0L
            return kotlin.math.round(value * 1000.0).toLong()
                .coerceIn(0L, MAX_SUPPORTED_AMOUNT_VND)
        }

        // Standard numeric strings with optional comma/dot thousands separators: "120.000", "45,000", "73000"
        val digitsOnly = normalized.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return 0L
        return (digitsOnly.toLongOrNull() ?: MAX_SUPPORTED_AMOUNT_VND)
            .coerceIn(0L, MAX_SUPPORTED_AMOUNT_VND)
    }

    fun calculate(
        wallet: VndWallet,
        amountToPayVnd: Long,
        goal: PaymentGoal = PaymentGoal.CLEANEST
    ): ChangeCalculationResult {
        if (amountToPayVnd <= 0L) return ChangeCalculationResult.EmptyAmount
        val requested = amountToPayVnd.coerceAtMost(MAX_SUPPORTED_AMOUNT_VND)
        val effectiveTarget = ceilTo500(requested)
        val unreturnedSub500 = (effectiveTarget - requested).coerceAtLeast(0L)

        if (wallet.isEmpty) {
            return ChangeCalculationResult.EmptyWallet(requestedAmountVnd = requested)
        }

        val walletTotal = wallet.totalAmountVnd
        if (walletTotal < effectiveTarget) {
            return ChangeCalculationResult.InsufficientFunds(
                requestedAmountVnd = requested,
                effectiveTargetVnd = effectiveTarget,
                walletTotalVnd = walletTotal,
                shortageVnd = effectiveTarget - walletTotal
            )
        }

        val walletCounts = IntArray(DENOM_COUNT) { wallet.countOf(DENOMS[it]) }
        val targetUnits = (effectiveTarget / 500L).toInt()
        val candidates = generateCandidates(
            walletCounts = walletCounts,
            targetUnits = targetUnits,
            effectiveTargetVnd = effectiveTarget
        )

        check(candidates.isNotEmpty()) {
            "Expected at least one valid candidate when walletTotal ($walletTotal) >= effectiveTarget ($effectiveTarget)"
        }

        val primaryCandidate = candidates.minWith(comparatorFor(goal))
        val primary = buildRecommendation(
            candidate = primaryCandidate,
            goal = goal,
            initialWallet = wallet,
            requestedAmountVnd = requested,
            effectiveTargetVnd = effectiveTarget,
            unreturnedSub500Vnd = unreturnedSub500
        )

        val seenPaidKeys = HashSet<IntArrayKey>()
        seenPaidKeys.add(IntArrayKey(primaryCandidate.paid))

        val alternatives = mutableListOf<AlternativeRecommendation>()
        for (otherGoal in PaymentGoal.entries) {
            if (otherGoal == goal) continue
            val best = candidates.minWith(comparatorFor(otherGoal))
            val key = IntArrayKey(best.paid)
            if (seenPaidKeys.add(key)) {
                alternatives.add(
                    AlternativeRecommendation(
                        goal = otherGoal,
                        recommendation = buildRecommendation(
                            candidate = best,
                            goal = otherGoal,
                            initialWallet = wallet,
                            requestedAmountVnd = requested,
                            effectiveTargetVnd = effectiveTarget,
                            unreturnedSub500Vnd = unreturnedSub500
                        )
                    )
                )
            }
        }

        return ChangeCalculationResult.Success(
            requestedAmountVnd = requested,
            effectiveTargetVnd = effectiveTarget,
            unreturnedSub500Vnd = unreturnedSub500,
            goal = goal,
            primary = primary,
            alternatives = alternatives
        )
    }

    private fun generateCandidates(
        walletCounts: IntArray,
        targetUnits: Int,
        effectiveTargetVnd: Long
    ): List<Candidate> {
        val candidateMap = LinkedHashMap<IntArrayKey, Candidate>()

        // Precompute suffix total units strictly below each index
        val suffixBelowUnits = LongArray(DENOM_COUNT)
        var running = 0L
        for (i in DENOM_COUNT - 1 downTo 0) {
            suffixBelowUnits[i] = running
            running += walletCounts[i].toLong() * STEPS[i].toLong()
        }

        val walletTotalBills = walletCounts.sum()
        val walletCottonBills = (6 until DENOM_COUNT).sumOf { walletCounts[it] }
        val walletSmallClutter = (0 until DENOM_COUNT).sumOf { walletCounts[it].toLong() * SMALL_BONUS[it] }

        for (maxIdx in 0 until DENOM_COUNT) {
            val maxCount = walletCounts[maxIdx]
            if (maxCount <= 0) continue

            val maxStep = STEPS[maxIdx]
            val belowUnits = suffixBelowUnits[maxIdx]
            val kMinLong = if (targetUnits.toLong() <= belowUnits) {
                1L
            } else {
                val deficit = targetUnits.toLong() - belowUnits
                maxOf(1L, (deficit + maxStep.toLong() - 1L) / maxStep.toLong())
            }
            if (kMinLong > maxCount.toLong()) continue
            val kMin = kMinLong.toInt()

            val baseUnits = kMin.toLong() * maxStep.toLong()
            val minExtraLong = maxOf(0L, targetUnits.toLong() - baseUnits)
            val availableExtraUnits = (maxCount - kMin).toLong() * maxStep.toLong() + belowUnits
            val maxAllowedExtraLong = targetUnits.toLong() + maxStep.toLong() - 1L - baseUnits
            val maxExtraLong = minOf(availableExtraUnits, maxAllowedExtraLong)
            if (minExtraLong > maxExtraLong) continue

            val minExtra = minExtraLong.toInt()
            val maxExtra = maxExtraLong.toInt()

            val activeIndices = mutableListOf<Int>()
            val activeLimits = mutableListOf<Int>()
            for (j in maxIdx until DENOM_COUNT) {
                val limit = if (j == maxIdx) maxCount - kMin else walletCounts[j]
                if (limit > 0) {
                    activeIndices.add(j)
                    activeLimits.add(limit)
                }
            }

            runBoundedKnapsackPass(
                maxIdx = maxIdx,
                kMin = kMin,
                baseUnits = baseUnits,
                targetUnits = targetUnits,
                effectiveTargetVnd = effectiveTargetVnd,
                minExtra = minExtra,
                maxExtra = maxExtra,
                activeIndices = activeIndices,
                activeLimits = activeLimits,
                weights = WEIGHTS_MIN_PAID,
                walletTotalBills = walletTotalBills,
                walletCottonBills = walletCottonBills,
                walletSmallClutter = walletSmallClutter,
                outCandidates = candidateMap
            )

            runBoundedKnapsackPass(
                maxIdx = maxIdx,
                kMin = kMin,
                baseUnits = baseUnits,
                targetUnits = targetUnits,
                effectiveTargetVnd = effectiveTargetVnd,
                minExtra = minExtra,
                maxExtra = maxExtra,
                activeIndices = activeIndices,
                activeLimits = activeLimits,
                weights = WEIGHTS_MAX_PAID,
                walletTotalBills = walletTotalBills,
                walletCottonBills = walletCottonBills,
                walletSmallClutter = walletSmallClutter,
                outCandidates = candidateMap
            )
        }

        return candidateMap.values.toList()
    }

    private fun runBoundedKnapsackPass(
        maxIdx: Int,
        kMin: Int,
        baseUnits: Long,
        targetUnits: Int,
        effectiveTargetVnd: Long,
        minExtra: Int,
        maxExtra: Int,
        activeIndices: List<Int>,
        activeLimits: List<Int>,
        weights: LongArray,
        walletTotalBills: Int,
        walletCottonBills: Int,
        walletSmallClutter: Long,
        outCandidates: MutableMap<IntArrayKey, Candidate>
    ) {
        val size = maxExtra + 1
        val numActive = activeIndices.size
        val chosenCounts = Array(numActive) { ShortArray(size) }

        var prev = LongArray(size) { UNREACHABLE }
        var curr = LongArray(size) { UNREACHABLE }
        prev[0] = 0L

        // Reusable monotonic deque arrays sized for worst-case quotient count
        var dequeK = IntArray(64)
        var dequeScore = LongArray(64)

        for (s in 0 until numActive) {
            val denomIdx = activeIndices[s]
            val step = STEPS[denomIdx]
            val limit = activeLimits[s]
            val weight = weights[denomIdx]
            val chosenRow = chosenCounts[s]

            curr.fill(UNREACHABLE)

            val maxKCapacity = (size / step) + 2
            if (dequeK.size < maxKCapacity) {
                dequeK = IntArray(maxKCapacity)
                dequeScore = LongArray(maxKCapacity)
            }

            for (r in 0 until step) {
                if (r >= size) break
                var head = 0
                var tail = 0
                var k = 0
                var u = r
                while (u < size) {
                    val prevVal = prev[u]
                    if (prevVal != UNREACHABLE) {
                        val candidateScore = prevVal - k.toLong() * weight
                        while (tail > head && dequeScore[tail - 1] <= candidateScore) {
                            tail--
                        }
                        dequeK[tail] = k
                        dequeScore[tail] = candidateScore
                        tail++
                    }

                    val minValidK = k - limit
                    while (head < tail && dequeK[head] < minValidK) {
                        head++
                    }

                    if (head < tail) {
                        val bestK = dequeK[head]
                        curr[u] = dequeScore[head] + k.toLong() * weight
                        chosenRow[u] = (k - bestK).toShort()
                    }

                    k++
                    u += step
                }
            }

            val tmp = prev
            prev = curr
            curr = tmp
        }

        for (extra in minExtra..maxExtra) {
            if (prev[extra] == UNREACHABLE) continue

            val paid = IntArray(DENOM_COUNT)
            var rem = extra
            for (s in numActive - 1 downTo 0) {
                val denomIdx = activeIndices[s]
                val used = chosenCounts[s][rem].toInt()
                if (used > 0) {
                    paid[denomIdx] = used
                    rem -= used * STEPS[denomIdx]
                }
            }
            paid[maxIdx] += kMin

            val changeUnits = baseUnits + extra.toLong() - targetUnits.toLong()
            val changeAmountVnd = changeUnits * 500L
            val change = greedyChangeArray(changeAmountVnd)

            // Invariant 1: never hand over a denomination that comes back in change.
            var overlaps = false
            for (i in 0 until DENOM_COUNT) {
                if (paid[i] > 0 && change[i] > 0) {
                    overlaps = true
                    break
                }
            }
            if (overlaps) continue

            val key = IntArrayKey(paid)
            if (outCandidates.containsKey(key)) continue

            val candidate = buildCandidate(
                paid = paid,
                change = change,
                changeAmountVnd = changeAmountVnd,
                maxIdx = maxIdx,
                effectiveTargetVnd = effectiveTargetVnd,
                walletTotalBills = walletTotalBills,
                walletCottonBills = walletCottonBills,
                walletSmallClutter = walletSmallClutter
            )
            outCandidates[key] = candidate
        }
    }

    private fun buildCandidate(
        paid: IntArray,
        change: IntArray,
        changeAmountVnd: Long,
        maxIdx: Int,
        effectiveTargetVnd: Long,
        walletTotalBills: Int,
        walletCottonBills: Int,
        walletSmallClutter: Long
    ): Candidate {
        var paidAmount = 0L
        var paidBills = 0
        var paidCotton = 0
        var paidSmallBonus = 0L
        var changeBills = 0
        var changeCotton = 0
        var changeSmallBonus = 0L

        for (i in 0 until DENOM_COUNT) {
            val p = paid[i]
            if (p > 0) {
                paidAmount += p.toLong() * VALUES[i]
                paidBills += p
                paidSmallBonus += p.toLong() * SMALL_BONUS[i]
                if (!DENOMS[i].isPolymer) paidCotton += p
            }
            val c = change[i]
            if (c > 0) {
                changeBills += c
                changeSmallBonus += c.toLong() * SMALL_BONUS[i]
                if (!DENOMS[i].isPolymer) changeCotton += c
            }
        }

        val changeD500 = change[DENOM_COUNT - 1]
        val remainingBills = walletTotalBills - paidBills + changeBills
        val remainingCotton = walletCottonBills - paidCotton + changeCotton
        val remainingSmallClutter = walletSmallClutter - paidSmallBonus + changeSmallBonus
        val cleanPenalty = 2 * changeBills + changeCotton + changeD500 + paidBills

        val maxPaidValue = VALUES[maxIdx]
        val maxPaidCount = paid[maxIdx].toLong()
        val breaksHighBill = maxPaidValue >= 100_000L &&
            (maxPaidCount * maxPaidValue > effectiveTargetVnd) &&
            ((maxPaidCount - 1L) * maxPaidValue < effectiveTargetVnd)

        return Candidate(
            paid = paid,
            paidAmountVnd = paidAmount,
            paidBillCount = paidBills,
            paidCottonBillCount = paidCotton,
            paidSmallBonusSum = paidSmallBonus,
            maxPaidIndex = maxIdx,
            changeAmountVnd = changeAmountVnd,
            change = change,
            changeBillCount = changeBills,
            changeCottonBillCount = changeCotton,
            changeD500Count = changeD500,
            remainingBillCount = remainingBills,
            remainingCottonBillCount = remainingCotton,
            remainingSmallClutterScore = remainingSmallClutter,
            cleanPenalty = cleanPenalty,
            breaksHighBill = breaksHighBill
        )
    }

    internal fun comparatorFor(goal: PaymentGoal): Comparator<Candidate> = when (goal) {
        PaymentGoal.CLEANEST -> compareBy<Candidate>(
            { it.cleanPenalty },
            { it.remainingBillCount },
            { it.changeBillCount },
            { it.remainingCottonBillCount },
            { it.changeAmountVnd },
            { it.paidAmountVnd },
            { -it.paidSmallBonusSum }
        )

        PaymentGoal.CLEAR_SMALL_BILLS -> compareBy<Candidate>(
            { it.remainingBillCount },
            { it.remainingCottonBillCount },
            { it.remainingSmallClutterScore },
            { it.changeBillCount },
            { it.changeAmountVnd },
            { it.paidBillCount }
        )

        PaymentGoal.MIN_CHANGE_AMOUNT -> compareBy<Candidate>(
            { it.changeAmountVnd },
            { it.changeBillCount },
            { it.paidBillCount },
            { it.remainingCottonBillCount },
            { -it.paidSmallBonusSum }
        )

        PaymentGoal.MIN_BILLS_HANDED -> compareBy<Candidate>(
            { it.paidBillCount },
            { it.changeBillCount },
            { it.changeAmountVnd },
            { it.changeCottonBillCount },
            { -it.paidSmallBonusSum }
        )

        PaymentGoal.BREAK_LARGE_BILL -> compareBy<Candidate>(
            { if (it.breaksHighBill) 0 else 1 },
            { -it.maxPaidValueVnd },
            { it.cleanPenalty },
            { it.changeCottonBillCount },
            { it.paidBillCount },
            { it.changeAmountVnd }
        )
    }

    private fun buildRecommendation(
        candidate: Candidate,
        goal: PaymentGoal,
        initialWallet: VndWallet,
        requestedAmountVnd: Long,
        effectiveTargetVnd: Long,
        unreturnedSub500Vnd: Long
    ): PaymentRecommendation {
        val paidMap = arrayToDescendingMap(candidate.paid)
        val changeMap = arrayToDescendingMap(candidate.change)
        val remainingWallet = initialWallet.applyTransaction(paidMap, changeMap)
        val walletDelta = remainingWallet.totalBillCount - initialWallet.totalBillCount
        val cottonDelta = remainingWallet.cottonBillCount - initialWallet.cottonBillCount
        val isExact = candidate.changeAmountVnd == 0L
        val smartOverpay = computeSmartOverpayExtraVnd(candidate.paid, effectiveTargetVnd)
        val hasBlueRisk = paidMap.containsKey(VndDenomination.D500K) ||
            paidMap.containsKey(VndDenomination.D20K)

        val headlineBadge = when {
            isExact -> "딱 맞게 지불"
            goal == PaymentGoal.BREAK_LARGE_BILL && candidate.breaksHighBill ->
                "${DENOMS[candidate.maxPaidIndex].shortLabel} 고액권 깨기"
            smartOverpay > 0L -> "잔돈 깔끔하게 반올림"
            goal == PaymentGoal.CLEAR_SMALL_BILLS && walletDelta < 0 ->
                "지갑 ${-walletDelta}장 줄이기"
            goal == PaymentGoal.MIN_BILLS_HANDED ->
                "${candidate.paidBillCount}장만 간단히"
            goal == PaymentGoal.MIN_CHANGE_AMOUNT ->
                "거스름돈 최소"
            else -> "${goal.chipLabel} 추천"
        }

        val reasonSummary = buildReasonSummary(
            candidate = candidate,
            goal = goal,
            isExact = isExact,
            smartOverpay = smartOverpay,
            walletDelta = walletDelta,
            cottonDelta = cottonDelta
        )

        return PaymentRecommendation(
            goal = goal,
            requestedAmountVnd = requestedAmountVnd,
            effectiveTargetVnd = effectiveTargetVnd,
            unreturnedSub500Vnd = unreturnedSub500Vnd,
            paidBills = paidMap,
            paidAmountVnd = candidate.paidAmountVnd,
            paidBillCount = candidate.paidBillCount,
            paidCottonBillCount = candidate.paidCottonBillCount,
            changeAmountVnd = candidate.changeAmountVnd,
            expectedChangeBills = changeMap,
            changeBillCount = candidate.changeBillCount,
            changeCottonBillCount = candidate.changeCottonBillCount,
            remainingWallet = remainingWallet,
            walletBillCountDelta = walletDelta,
            cottonBillCountDelta = cottonDelta,
            isExactPayment = isExact,
            smartOverpayExtraVnd = smartOverpay,
            hasBlueNoteConfusionRisk = hasBlueRisk,
            headlineBadge = headlineBadge,
            reasonSummary = reasonSummary
        )
    }

    private fun computeSmartOverpayExtraVnd(paid: IntArray, effectiveTargetVnd: Long): Long {
        var prefixSum = 0L
        var extra = 0L
        var targetReached = false
        for (i in 0 until DENOM_COUNT) {
            val count = paid[i]
            if (count <= 0) continue
            val value = VALUES[i]
            repeat(count) {
                if (!targetReached) {
                    prefixSum += value
                    if (prefixSum >= effectiveTargetVnd) {
                        targetReached = true
                    }
                } else {
                    extra += value
                }
            }
        }
        return extra
    }

    private fun buildReasonSummary(
        candidate: Candidate,
        goal: PaymentGoal,
        isExact: Boolean,
        smartOverpay: Long,
        walletDelta: Int,
        cottonDelta: Int
    ): String {
        if (isExact) {
            return "${candidate.paidBillCount}장으로 거스름돈 없이 딱 맞게 지불해요."
        }
        val formattedExtra = formatVnd(smartOverpay)
        val formattedChange = formatVnd(candidate.changeAmountVnd)
        return when {
            smartOverpay > 0L ->
                "잔돈 ${formattedExtra}동 더 내면 거스름돈이 ${formattedChange}동(${candidate.changeBillCount}장)으로 깔끔해져요."
            goal == PaymentGoal.BREAK_LARGE_BILL && candidate.breaksHighBill ->
                "${DENOMS[candidate.maxPaidIndex].koreanLabel}을 깨고 거스름돈 ${formattedChange}동(${candidate.changeBillCount}장)을 받아요."
            goal == PaymentGoal.CLEAR_SMALL_BILLS && cottonDelta < 0 ->
                "소액 면 지폐를 ${-cottonDelta}장 줄이고 지갑 전체 장수를 정리해요."
            walletDelta < 0 ->
                "계산 후 지갑 속 지폐가 ${-walletDelta}장 줄어들어요."
            goal == PaymentGoal.MIN_BILLS_HANDED ->
                "총 ${candidate.paidBillCount}장만 꺼내 가장 빠르게 결제해요."
            else ->
                "거스름돈 ${formattedChange}동(${candidate.changeBillCount}장)으로 받는 가장 무난한 조합이에요."
        }
    }

    private fun arrayToDescendingMap(arr: IntArray): Map<VndDenomination, Int> {
        val map = linkedMapOf<VndDenomination, Int>()
        for (i in 0 until DENOM_COUNT) {
            if (arr[i] > 0) {
                map[DENOMS[i]] = arr[i]
            }
        }
        return map
    }

    private fun formatVnd(value: Long): String =
        NumberFormat.getNumberInstance(Locale.US).format(value)
}
