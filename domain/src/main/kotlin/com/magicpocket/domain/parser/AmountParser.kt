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
    SELECT_INCOME,
    SELECT_EXPENSE,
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
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return AmountParseResult.Empty

        val value = parseTerm(trimmed, unit) ?: return AmountParseResult.InvalidSyntax
        return when {
            value <= BigInteger.ZERO -> AmountParseResult.NonPositive(value.clampToLong())
            value > MAX_AMOUNT_BIG -> AmountParseResult.ExceedsCap(value.clampToLong())
            else -> AmountParseResult.Valid(amount = Money(value.toLong()))
        }
    }

    fun appendToken(
        current: String,
        token: KeypadToken,
        unit: AmountUnit,
    ): String =
        when (token) {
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

            KeypadToken.SELECT_INCOME,
            KeypadToken.SELECT_EXPENSE,
            -> {
                current
            }

            KeypadToken.TR -> {
                if (unit != AmountUnit.K ||
                    current.isEmpty() ||
                    current == "0" ||
                    current.contains("tr") ||
                    current.endsWith(".")
                ) {
                    current
                } else {
                    current + "tr"
                }
            }

            KeypadToken.DOT -> {
                if (unit != AmountUnit.K || current.contains('.') || current.contains("tr")) {
                    current
                } else if (current.isEmpty()) {
                    "0."
                } else {
                    current + "."
                }
            }

            KeypadToken.D000 -> {
                val maxIntDigits = maxIntDigitsFor(unit)
                when {
                    current.contains("tr") || current.contains('.') -> current
                    current.isEmpty() || current == "0" -> current
                    current.length + 3 > maxIntDigits -> current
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
                val digitsOnly = current.replace("tr", "").replace(".", "").filter { it.isDigit() }
                if (digitsOnly.isEmpty()) return ""
                digitsOnly.trimStart('0').ifEmpty { "0" }.take(MAX_D_INT_DIGITS)
            }
        }
    }

    private fun appendDigit(
        current: String,
        digit: Char,
        unit: AmountUnit,
    ): String {
        if (current.contains("tr")) return current

        val dotIndex = current.indexOf('.')
        if (dotIndex >= 0) {
            val decimals = current.length - dotIndex - 1
            return if (decimals >= MAX_DECIMALS) current else current + digit
        }

        if (current == "0") {
            return if (digit == '0') current else current.dropLast(1) + digit
        }

        val maxIntDigits = maxIntDigitsFor(unit)
        return if (current.length >= maxIntDigits) current else current + digit
    }

    private fun parseTerm(
        term: String,
        unit: AmountUnit,
    ): BigInteger? =
        when (unit) {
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

    private fun maxIntDigitsFor(unit: AmountUnit): Int =
        when (unit) {
            AmountUnit.K -> MAX_K_INT_DIGITS
            AmountUnit.D -> MAX_D_INT_DIGITS
        }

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
