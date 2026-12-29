package com.onetouch.translator.cash

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

enum class CalculatorOperator(
    val token: Char,
    val displaySymbol: String,
    val accessibilityLabel: String
) {
    ADD('+', "+", "더하기"),
    SUBTRACT('-', "−", "빼기"),
    MULTIPLY('*', "×", "곱하기"),
    DIVIDE('/', "÷", "나누기");

    companion object {
        fun fromToken(ch: Char): CalculatorOperator? = entries.firstOrNull { it.token == ch }
    }
}

data class VndCalculatorState(
    val expression: String = "",
    val formattedExpression: String = "",
    val evaluatedAmountVnd: Long? = null,
    val lastCommittedFormula: String? = null,
    val errorMessage: String? = null,
    val justEvaluated: Boolean = false
) {
    val isEmpty: Boolean
        get() = expression.isEmpty()

    val exceedsPaymentLimit: Boolean
        get() = errorMessage == null &&
            evaluatedAmountVnd != null &&
            evaluatedAmountVnd > VndChangeCalculator.MAX_SUPPORTED_AMOUNT_VND

    /**
     * Positive VND total ready to be paid from the wallet (`1..MAX_SUPPORTED_AMOUNT_VND`),
     * or `0L` when empty, zero/negative, errored, or above the wallet engine limit.
     */
    val payableAmountVnd: Long
        get() {
            if (errorMessage != null) return 0L
            val value = evaluatedAmountVnd ?: return 0L
            return if (value in 1L..VndChangeCalculator.MAX_SUPPORTED_AMOUNT_VND) value else 0L
        }
}

/**
 * Pure-Kotlin BigDecimal arithmetic calculator tailored for Vietnamese Dong (VND) shopping/dining
 * totals before handing the total over to [VndChangeCalculator] & [VndWallet].
 *
 * Supports standard operator precedence (`×`, `÷` before `+`, `−`), smart parentheses `( )`,
 * `000` shorthand entry, decimals (e.g. `× 1.08` VAT or `× 0.9` discount), and live preview totals.
 */
object VndAmountCalculator {
    const val MAX_DISPLAY_AMOUNT_VND = 999_999_999_999L
    private const val MAX_INTEGER_DIGITS_PER_NUMBER = 12
    private const val MAX_FRACTION_DIGITS_PER_NUMBER = 4
    private const val MAX_EXPRESSION_LENGTH = 96

    const val ERROR_DIVIDE_BY_ZERO = "0으로 나눌 수 없어요"
    const val ERROR_OVERFLOW = "계산 범위를 초과했어요"
    const val ERROR_INVALID_EXPRESSION = "계산식을 확인해 주세요"

    fun clear(): VndCalculatorState = VndCalculatorState()

    fun seedAmount(amountVnd: Long): VndCalculatorState {
        val clamped = amountVnd.coerceIn(0L, MAX_DISPLAY_AMOUNT_VND)
        if (clamped <= 0L) return clear()
        return buildState(
            rawExpression = clamped.toString(),
            justEvaluated = true,
            lastCommittedFormula = null
        )
    }

    fun appendDigit(state: VndCalculatorState, digit: Char): VndCalculatorState {
        require(digit in '0'..'9') { "Expected ASCII digit 0..9, got '$digit'" }

        val base = if (state.justEvaluated || state.errorMessage != null) "" else state.expression
        if (base.length >= MAX_EXPRESSION_LENGTH) return state

        val withImplicitMul = if (base.endsWith(')')) "$base*" else base
        val token = trailingNumberToken(withImplicitMul)

        if (token.contains('.')) {
            val fractionLength = token.substringAfter('.').length
            if (fractionLength >= MAX_FRACTION_DIGITS_PER_NUMBER) return state
            return buildState(withImplicitMul + digit)
        }

        if (token == "0") {
            if (digit == '0') {
                return if (state.justEvaluated || state.errorMessage != null) {
                    buildState("0")
                } else {
                    state
                }
            }
            // Replace single leading zero ("0" -> "5", "35000+0" -> "35000+5")
            val replaced = withImplicitMul.dropLast(1) + digit
            return buildState(replaced)
        }

        if (token.length >= MAX_INTEGER_DIGITS_PER_NUMBER) return state
        return buildState(withImplicitMul + digit)
    }

    fun appendTripleZero(state: VndCalculatorState): VndCalculatorState {
        val base = if (state.errorMessage != null) "" else state.expression
        if (base.isEmpty()) return state

        // Allow pressing "000" even right after "=" if the user wants to scale e.g. "85" -> "85,000",
        // unless starting fresh from "0".
        if (base.endsWith(')')) return state
        val token = trailingNumberToken(base)
        if (token.isEmpty() || token == "0") return state

        if (token.contains('.')) {
            val fractionLength = token.substringAfter('.').length
            val room = (MAX_FRACTION_DIGITS_PER_NUMBER - fractionLength).coerceAtLeast(0)
            if (room == 0) return state
            return buildState(base + "0".repeat(minOf(3, room)))
        }

        val room = (MAX_INTEGER_DIGITS_PER_NUMBER - token.length).coerceAtLeast(0)
        if (room == 0) return state
        val zerosToAppend = minOf(3, room)
        return buildState(
            rawExpression = base + "0".repeat(zerosToAppend),
            justEvaluated = false,
            lastCommittedFormula = null
        )
    }

    fun appendDecimal(state: VndCalculatorState): VndCalculatorState {
        val base = if (state.justEvaluated || state.errorMessage != null) "" else state.expression
        if (base.length + 2 > MAX_EXPRESSION_LENGTH) return state

        val withImplicitMul = if (base.endsWith(')')) "$base*" else base
        val token = trailingNumberToken(withImplicitMul)
        if (token.contains('.')) return state

        val next = if (token.isEmpty()) "${withImplicitMul}0." else "$withImplicitMul."
        return buildState(next)
    }

    fun appendOperator(state: VndCalculatorState, operator: CalculatorOperator): VndCalculatorState {
        if (state.errorMessage != null) return state
        var base = state.expression
        if (base.isEmpty()) {
            return if (operator == CalculatorOperator.SUBTRACT) {
                buildState("-")
            } else {
                state
            }
        }
        if (base.length >= MAX_EXPRESSION_LENGTH) return state

        if (base.endsWith('.')) {
            base = base.dropLast(1)
        }

        val last = base.lastOrNull() ?: return state
        return when {
            last == '(' -> {
                if (operator == CalculatorOperator.SUBTRACT) {
                    buildState(base + '-')
                } else {
                    state
                }
            }

            isOperatorChar(last) -> {
                // If expression is solely "-" or ends with "(-", don't replace unary minus with * or /
                val prev = base.getOrNull(base.length - 2)
                if (last == '-' && (prev == null || prev == '(')) {
                    if (operator == CalculatorOperator.ADD) {
                        buildState(base.dropLast(1))
                    } else {
                        state
                    }
                } else {
                    buildState(base.dropLast(1) + operator.token)
                }
            }

            else -> buildState(base + operator.token)
        }
    }

    fun appendSmartParenthesis(state: VndCalculatorState): VndCalculatorState {
        val base = if (state.justEvaluated || state.errorMessage != null) "" else state.expression
        if (base.length + 2 > MAX_EXPRESSION_LENGTH) return state

        val unclosed = base.count { it == '(' } - base.count { it == ')' }
        val last = base.lastOrNull()
        val canClose = unclosed > 0 && last != null && (last.isDigit() || last == '.' || last == ')')

        val cleanedBase = if (last == '.' && canClose) base.dropLast(1) else base
        val next = when {
            canClose -> "$cleanedBase)"
            last != null && (last.isDigit() || last == '.' || last == ')') -> {
                val trimmed = if (last == '.') base.dropLast(1) else base
                "$trimmed*("
            }
            else -> "$base("
        }
        return buildState(next)
    }

    fun backspace(state: VndCalculatorState): VndCalculatorState {
        if (state.errorMessage != null) {
            return buildState(state.expression.dropLast(1))
        }
        if (state.expression.isEmpty()) return clear()
        val next = state.expression.dropLast(1)
        if (next.isEmpty()) return clear()
        return buildState(next)
    }

    fun evaluateCommit(state: VndCalculatorState): VndCalculatorState {
        if (state.expression.isEmpty()) return state

        val completeExpr = sanitizeForCommit(state.expression)
        if (completeExpr.isEmpty()) return clear()

        val prettyFormula = formatExpressionForDisplay(completeExpr)
        return when (val outcome = evaluateExact(completeExpr)) {
            is EvalOutcome.Value -> {
                val normalizedExpr = if (outcome.roundedVnd < 0L) {
                    outcome.roundedVnd.toString()
                } else {
                    outcome.roundedVnd.toString()
                }
                VndCalculatorState(
                    expression = normalizedExpr,
                    formattedExpression = formatExpressionForDisplay(normalizedExpr),
                    evaluatedAmountVnd = outcome.roundedVnd,
                    lastCommittedFormula = "$prettyFormula =",
                    errorMessage = null,
                    justEvaluated = true
                )
            }

            is EvalOutcome.Error -> {
                state.copy(
                    errorMessage = outcome.message,
                    evaluatedAmountVnd = null,
                    justEvaluated = false
                )
            }
        }
    }

    private fun buildState(
        rawExpression: String,
        justEvaluated: Boolean = false,
        lastCommittedFormula: String? = null
    ): VndCalculatorState {
        if (rawExpression.isEmpty()) return clear()

        val formatted = formatExpressionForDisplay(rawExpression)
        val previewExpr = sanitizeForLivePreview(rawExpression)
        val liveOutcome = if (previewExpr.isNotEmpty()) evaluateExact(previewExpr) else null

        val liveValue = (liveOutcome as? EvalOutcome.Value)?.roundedVnd
        val liveOverflowError = if (liveOutcome is EvalOutcome.Error && liveOutcome.message == ERROR_OVERFLOW) {
            ERROR_OVERFLOW
        } else {
            null
        }

        return VndCalculatorState(
            expression = rawExpression,
            formattedExpression = formatted,
            evaluatedAmountVnd = liveValue,
            lastCommittedFormula = lastCommittedFormula,
            errorMessage = liveOverflowError,
            justEvaluated = justEvaluated
        )
    }

    private fun sanitizeForLivePreview(raw: String): String {
        var s = raw
        while (s.isNotEmpty()) {
            val last = s.last()
            if (isOperatorChar(last) || last == '(' || last == '.') {
                s = s.dropLast(1)
            } else {
                break
            }
        }
        if (s.isEmpty()) return ""
        val unclosed = (s.count { it == '(' } - s.count { it == ')' }).coerceAtLeast(0)
        return if (unclosed > 0) s + ")".repeat(unclosed) else s
    }

    private fun sanitizeForCommit(raw: String): String {
        var s = raw
        if (s.endsWith('.')) {
            s = s.dropLast(1)
        }
        while (s.isNotEmpty()) {
            val last = s.last()
            if (isOperatorChar(last) || last == '(') {
                s = s.dropLast(1)
            } else {
                break
            }
        }
        if (s.isEmpty()) return ""
        val unclosed = (s.count { it == '(' } - s.count { it == ')' }).coerceAtLeast(0)
        return if (unclosed > 0) s + ")".repeat(unclosed) else s
    }

    internal fun formatExpressionForDisplay(raw: String): String {
        if (raw.isEmpty()) return ""
        val sb = StringBuilder(raw.length + 16)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            when {
                ch.isDigit() || ch == '.' -> {
                    val start = i
                    while (i < raw.length && (raw[i].isDigit() || raw[i] == '.')) {
                        i++
                    }
                    val numToken = raw.substring(start, i)
                    sb.append(formatNumberToken(numToken))
                }

                ch == '(' || ch == ')' -> {
                    sb.append(ch)
                    i++
                }

                isOperatorChar(ch) -> {
                    val prev = if (startOfUnaryMinus(raw, i)) null else raw.getOrNull(i - 1)
                    val op = CalculatorOperator.fromToken(ch)
                    if (ch == '-' && prev == null) {
                        sb.append('−')
                    } else if (op != null) {
                        sb.append(' ').append(op.displaySymbol).append(' ')
                    } else {
                        sb.append(ch)
                    }
                    i++
                }

                else -> {
                    sb.append(ch)
                    i++
                }
            }
        }
        return sb.toString()
    }

    private fun startOfUnaryMinus(raw: String, index: Int): Boolean {
        if (raw[index] != '-') return false
        if (index == 0) return true
        val prev = raw[index - 1]
        return prev == '(' || isOperatorChar(prev)
    }

    private fun formatNumberToken(token: String): String {
        val dotIndex = token.indexOf('.')
        val intPart = if (dotIndex >= 0) token.substring(0, dotIndex) else token
        val fracSuffix = if (dotIndex >= 0) token.substring(dotIndex) else ""

        val formattedInt = if (intPart.isEmpty()) {
            "0"
        } else {
            val parsed = intPart.toLongOrNull()
            if (parsed != null) {
                NumberFormat.getNumberInstance(Locale.US).format(parsed)
            } else {
                intPart
            }
        }
        return formattedInt + fracSuffix
    }

    private fun trailingNumberToken(expr: String): String {
        var idx = expr.length
        while (idx > 0) {
            val c = expr[idx - 1]
            if (c.isDigit() || c == '.') {
                idx--
            } else {
                break
            }
        }
        return expr.substring(idx)
    }

    private fun isOperatorChar(ch: Char): Boolean =
        ch == '+' || ch == '-' || ch == '*' || ch == '/'

    private sealed interface EvalOutcome {
        data class Value(val roundedVnd: Long) : EvalOutcome
        data class Error(val message: String) : EvalOutcome
    }

    private class CalcEvalException(override val message: String) : RuntimeException(message)

    private fun evaluateExact(expr: String): EvalOutcome {
        return try {
            val parser = ExpressionParser(expr)
            val decimal = parser.parseFull()
            val rounded = decimal.setScale(0, RoundingMode.HALF_UP)
            val minBound = BigDecimal.valueOf(-MAX_DISPLAY_AMOUNT_VND)
            val maxBound = BigDecimal.valueOf(MAX_DISPLAY_AMOUNT_VND)
            if (rounded < minBound || rounded > maxBound) {
                EvalOutcome.Error(ERROR_OVERFLOW)
            } else {
                EvalOutcome.Value(rounded.longValueExact())
            }
        } catch (e: CalcEvalException) {
            EvalOutcome.Error(e.message)
        } catch (_: ArithmeticException) {
            EvalOutcome.Error(ERROR_OVERFLOW)
        } catch (_: Exception) {
            EvalOutcome.Error(ERROR_INVALID_EXPRESSION)
        }
    }

    private class ExpressionParser(private val input: String) {
        private var pos: Int = 0

        fun parseFull(): BigDecimal {
            val value = parseAddSub()
            if (pos != input.length) {
                throw CalcEvalException(ERROR_INVALID_EXPRESSION)
            }
            return value
        }

        private fun parseAddSub(): BigDecimal {
            var left = parseMulDiv()
            while (pos < input.length) {
                val op = input[pos]
                if (op != '+' && op != '-') break
                pos++
                val right = parseMulDiv()
                left = if (op == '+') {
                    left.add(right, MathContext.DECIMAL128)
                } else {
                    left.subtract(right, MathContext.DECIMAL128)
                }
                checkMagnitude(left)
            }
            return left
        }

        private fun parseMulDiv(): BigDecimal {
            var left = parseUnary()
            while (pos < input.length) {
                val op = input[pos]
                if (op != '*' && op != '/') break
                pos++
                val right = parseUnary()
                left = if (op == '*') {
                    left.multiply(right, MathContext.DECIMAL128)
                } else {
                    if (right.compareTo(BigDecimal.ZERO) == 0) {
                        throw CalcEvalException(ERROR_DIVIDE_BY_ZERO)
                    }
                    left.divide(right, 10, RoundingMode.HALF_UP)
                }
                checkMagnitude(left)
            }
            return left
        }

        private fun parseUnary(): BigDecimal {
            if (pos < input.length && input[pos] == '+') {
                pos++
                return parseUnary()
            }
            if (pos < input.length && input[pos] == '-') {
                pos++
                return parseUnary().negate()
            }
            return parsePrimary()
        }

        private fun parsePrimary(): BigDecimal {
            if (pos >= input.length) {
                throw CalcEvalException(ERROR_INVALID_EXPRESSION)
            }
            if (input[pos] == '(') {
                pos++
                val inner = parseAddSub()
                if (pos >= input.length || input[pos] != ')') {
                    throw CalcEvalException(ERROR_INVALID_EXPRESSION)
                }
                pos++
                return inner
            }

            val start = pos
            var hasDot = false
            while (pos < input.length) {
                val c = input[pos]
                if (c.isDigit()) {
                    pos++
                } else if (c == '.' && !hasDot) {
                    hasDot = true
                    pos++
                } else {
                    break
                }
            }
            if (pos == start) {
                throw CalcEvalException(ERROR_INVALID_EXPRESSION)
            }
            val token = input.substring(start, pos)
            val parsed = token.toBigDecimalOrNull()
                ?: throw CalcEvalException(ERROR_INVALID_EXPRESSION)
            checkMagnitude(parsed)
            return parsed
        }

        private fun checkMagnitude(value: BigDecimal) {
            if (value.abs() > MAX_INTERMEDIATE_MAGNITUDE) {
                throw CalcEvalException(ERROR_OVERFLOW)
            }
        }

        private companion object {
            val MAX_INTERMEDIATE_MAGNITUDE: BigDecimal = BigDecimal("1000000000000000")
        }
    }
}
