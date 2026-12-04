package com.magicpocket.domain.parser

import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.Money
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode

sealed interface AmountParseResult {
    data object Empty : AmountParseResult

    data class Valid(
        val amount: Money,
        val hasOperator: Boolean,
        val hasTrailingOperator: Boolean,
    ) : AmountParseResult

    data class NonPositive(
        val computedVnd: Long,
    ) : AmountParseResult

    data class ExceedsCap(
        val computedVnd: Long,
    ) : AmountParseResult

    data object InvalidSyntax : AmountParseResult
}

enum class KeypadToken {
    D0,
    D1,
    D2,
    D3,
    D4,
    D5,
    D6,
    D7,
    D8,
    D9,
    D000,
    DOT,
    TR,
    PLUS,
    MINUS,
    BACKSPACE,
    CLEAR,
}

object AmountParser {
    private const val MAX_K_INT_DIGITS = 9
    private const val MAX_D_INT_DIGITS = 12
    private const val MAX_DECIMALS = 3
    private val THOUSAND = BigDecimal(1_000L)
    private val MILLION = BigDecimal(1_000_000L)
    private val MAX_AMOUNT_BIG = BigInteger.valueOf(Money.MAX_AMOUNT.amountVnd)
    private val LONG_MAX_BIG = BigInteger.valueOf(Long.MAX_VALUE)
    private val LONG_MIN_BIG = BigInteger.valueOf(Long.MIN_VALUE)

    private val K_TERM_REGEX = Regex("""^(\d{1,9})(?:\.(\d{1,3}))?(tr)?$""")
    private val D_TERM_REGEX = Regex("""^\d+$""")

    fun parse(
        rawInput: String,
        unit: AmountUnit,
    ): AmountParseResult {
        val trimmed = rawInput.trim().replace(" ", "")
        if (trimmed.isEmpty()) return AmountParseResult.Empty

        val hasTrailingOperator = isOperator(trimmed.last())
        val expr = if (hasTrailingOperator) trimmed.dropLast(1) else trimmed
        if (expr.isEmpty()) return AmountParseResult.InvalidSyntax
        if (isOperator(expr.first()) || isOperator(expr.last())) {
            return AmountParseResult.InvalidSyntax
        }

        val terms = mutableListOf<String>()
        val operators = mutableListOf<Char>()
        val currentTerm = StringBuilder()

        for (ch in expr) {
            if (isOperator(ch)) {
                if (currentTerm.isEmpty()) return AmountParseResult.InvalidSyntax
                terms += currentTerm.toString()
                currentTerm.clear()
                operators += if (ch == '+') '+' else '-'
            } else {
                currentTerm.append(ch)
            }
        }
        if (currentTerm.isEmpty()) return AmountParseResult.InvalidSyntax
        terms += currentTerm.toString()

        var sum = BigInteger.ZERO
        for (index in terms.indices) {
            val termValue = parseTerm(terms[index], unit) ?: return AmountParseResult.InvalidSyntax
            sum =
                if (index == 0 || operators[index - 1] == '+') {
                    sum.add(termValue)
                } else {
                    sum.subtract(termValue)
                }
        }

        val hasOperator = operators.isNotEmpty() || hasTrailingOperator
        return when {
            sum <= BigInteger.ZERO -> {
                AmountParseResult.NonPositive(sum.clampToLong())
            }

            sum > MAX_AMOUNT_BIG -> {
                AmountParseResult.ExceedsCap(sum.clampToLong())
            }

            else -> {
                AmountParseResult.Valid(
                    amount = Money(sum.toLong()),
                    hasOperator = hasOperator,
                    hasTrailingOperator = hasTrailingOperator,
                )
            }
        }
    }

    fun appendToken(
        current: String,
        token: KeypadToken,
        unit: AmountUnit,
    ): String {
        return when (token) {
            KeypadToken.CLEAR -> {
                ""
            }

            KeypadToken.BACKSPACE -> {
                when {
                    current.isEmpty() -> ""
                    current.endsWith("tr") -> current.dropLast(2)
                    else -> current.dropLast(1)
                }
            }

            KeypadToken.PLUS, KeypadToken.MINUS -> {
                val op = if (token == KeypadToken.PLUS) '+' else '−'
                when {
                    current.isEmpty() -> current
                    isOperator(current.last()) -> current.dropLast(1) + op
                    current.last() == '.' -> current
                    else -> current + op
                }
            }

            KeypadToken.TR -> {
                if (unit != AmountUnit.K) return current
                val term = currentTerm(current)
                if (term.isEmpty() || term.contains("tr") || term.endsWith(".")) {
                    current
                } else {
                    current + "tr"
                }
            }

            KeypadToken.DOT -> {
                if (unit != AmountUnit.K) return current
                val term = currentTerm(current)
                if (term.contains('.') || term.contains("tr")) {
                    current
                } else if (term.isEmpty()) {
                    current + "0."
                } else {
                    current + "."
                }
            }

            KeypadToken.D000 -> {
                val term = currentTerm(current)
                val maxIntDigits = maxIntDigitsFor(unit)
                when {
                    term.contains("tr") || term.contains('.') -> current
                    term.isEmpty() || term == "0" -> current
                    term.length + 3 > maxIntDigits -> current
                    else -> current + "000"
                }
            }

            KeypadToken.D0,
            KeypadToken.D1,
            KeypadToken.D2,
            KeypadToken.D3,
            KeypadToken.D4,
            KeypadToken.D5,
            KeypadToken.D6,
            KeypadToken.D7,
            KeypadToken.D8,
            KeypadToken.D9,
            -> {
                appendDigit(current, digitChar(token), unit)
            }
        }
    }

    fun sanitizeOnUnitSwitch(
        current: String,
        targetUnit: AmountUnit,
    ): String {
        if (current.isEmpty()) return ""
        return when (targetUnit) {
            AmountUnit.K -> {
                current
            }

            AmountUnit.D -> {
                val stripped = current.replace("tr", "").replace(".", "")
                val result = StringBuilder()
                val termBuffer = StringBuilder()

                fun flushTerm() {
                    if (termBuffer.isNotEmpty()) {
                        val normalized = termBuffer.toString().trimStart('0').ifEmpty { "0" }
                        result.append(normalized.take(MAX_D_INT_DIGITS))
                        termBuffer.clear()
                    }
                }

                for (ch in stripped) {
                    if (isOperator(ch)) {
                        if (termBuffer.isNotEmpty()) {
                            flushTerm()
                            result.append(if (ch == '+') '+' else '−')
                        } else if (result.isNotEmpty() && isOperator(result.last())) {
                            result.setCharAt(result.length - 1, if (ch == '+') '+' else '−')
                        }
                    } else if (ch.isDigit()) {
                        termBuffer.append(ch)
                    }
                }
                flushTerm()
                result.toString()
            }
        }
    }

    private fun appendDigit(
        current: String,
        digit: Char,
        unit: AmountUnit,
    ): String {
        val term = currentTerm(current)
        if (term.contains("tr")) return current

        val dotIndex = term.indexOf('.')
        if (dotIndex >= 0) {
            val decimals = term.length - dotIndex - 1
            return if (decimals >= MAX_DECIMALS) current else current + digit
        }

        if (term == "0") {
            return if (digit == '0') current else current.dropLast(1) + digit
        }

        val maxIntDigits = maxIntDigitsFor(unit)
        return if (term.length >= maxIntDigits) current else current + digit
    }

    private fun parseTerm(
        term: String,
        unit: AmountUnit,
    ): BigInteger? {
        return when (unit) {
            AmountUnit.K -> {
                val match = K_TERM_REGEX.matchEntire(term) ?: return null
                val intPart = match.groupValues[1]
                val fracPart = match.groupValues[2]
                val hasTr = match.groupValues[3] == "tr"
                val numString = if (fracPart.isEmpty()) intPart else "$intPart.$fracPart"
                val multiplier = if (hasTr) MILLION else THOUSAND
                BigDecimal(numString)
                    .multiply(multiplier)
                    .setScale(0, RoundingMode.HALF_UP)
                    .toBigIntegerExact()
            }

            AmountUnit.D -> {
                if (!D_TERM_REGEX.matches(term)) return null
                BigInteger(term)
            }
        }
    }

    private fun currentTerm(expr: String): String {
        val lastOpIndex = expr.indexOfLast { isOperator(it) }
        return if (lastOpIndex < 0) expr else expr.substring(lastOpIndex + 1)
    }

    private fun maxIntDigitsFor(unit: AmountUnit): Int =
        when (unit) {
            AmountUnit.K -> MAX_K_INT_DIGITS
            AmountUnit.D -> MAX_D_INT_DIGITS
        }

    private fun isOperator(ch: Char): Boolean = ch == '+' || ch == '-' || ch == '−'

    private fun digitChar(token: KeypadToken): Char =
        when (token) {
            KeypadToken.D0 -> '0'
            KeypadToken.D1 -> '1'
            KeypadToken.D2 -> '2'
            KeypadToken.D3 -> '3'
            KeypadToken.D4 -> '4'
            KeypadToken.D5 -> '5'
            KeypadToken.D6 -> '6'
            KeypadToken.D7 -> '7'
            KeypadToken.D8 -> '8'
            KeypadToken.D9 -> '9'
            else -> error("Not a single-digit token: $token")
        }

    private fun BigInteger.clampToLong(): Long =
        when {
            this > LONG_MAX_BIG -> Long.MAX_VALUE
            this < LONG_MIN_BIG -> Long.MIN_VALUE
            else -> this.toLong()
        }
}
