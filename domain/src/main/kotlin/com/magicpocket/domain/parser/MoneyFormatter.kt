package com.magicpocket.domain.parser

import com.magicpocket.domain.model.Money
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

object MoneyFormatter {
    private val THOUSAND = BigDecimal(1_000L)
    private val MILLION = BigDecimal(1_000_000L)
    private val UNITS = arrayOf("", "nghìn", "triệu", "tỷ")
    private val DIGITS =
        arrayOf(
            "không",
            "một",
            "hai",
            "ba",
            "bốn",
            "năm",
            "sáu",
            "bảy",
            "tám",
            "chín",
        )

    fun formatFull(money: Money): String {
        val value = money.amountVnd
        val sign = if (value < 0L) "-" else ""
        val grouped = formatThousandsDots(absValue(value))
        return "$sign$grouped ₫"
    }

    fun formatCompact(money: Money): String {
        val value = money.amountVnd
        if (value == 0L) return "0₫"
        val sign = if (value < 0L) "-" else ""
        val absVal = absValue(value)

        if (absVal < 1_000L) {
            return "$sign$absVal₫"
        }

        if (absVal < 1_000_000L) {
            val scaled =
                BigDecimal(absVal)
                    .divide(THOUSAND, 1, RoundingMode.HALF_UP)
            if (scaled >= THOUSAND) {
                return "${sign}1tr"
            }
            val formatted = stripTrailingZeros(scaled).replace('.', ',')
            return "$sign${formatted}k"
        }

        val scaled =
            BigDecimal(absVal)
                .divide(MILLION, 2, RoundingMode.HALF_UP)
        val formatted = stripTrailingZeros(scaled).replace('.', ',')
        return "$sign${formatted}tr"
    }

    fun formatVietnameseWords(money: Money): String {
        val value = money.amountVnd
        if (value == 0L) return "không đồng"
        val prefix = if (value < 0L) "âm " else ""
        var remaining = absValue(value)

        val groups = mutableListOf<Int>()
        while (remaining > 0L) {
            groups += (remaining % 1_000L).toInt()
            remaining /= 1_000L
        }

        val parts = mutableListOf<String>()
        for (i in groups.lastIndex downTo 0) {
            val group = groups[i]
            if (group == 0) continue
            val hasHigherGroup = i < groups.lastIndex && groups.drop(i + 1).any { it > 0 }
            val groupText = readThreeDigits(group, readZeroHundreds = hasHigherGroup)
            val unitText = UNITS.getOrElse(i) { "" }
            parts += if (unitText.isEmpty()) groupText else "$groupText $unitText"
        }

        return "$prefix${parts.joinToString(" ")} đồng"
    }

    private fun readThreeDigits(
        value: Int,
        readZeroHundreds: Boolean,
    ): String {
        val hundreds = value / 100
        val tens = (value % 100) / 10
        val ones = value % 10

        val parts = mutableListOf<String>()
        if (hundreds > 0 || readZeroHundreds) {
            parts += "${DIGITS[hundreds]} trăm"
        }

        when {
            tens > 1 -> {
                parts += "${DIGITS[tens]} mươi"
                when (ones) {
                    1 -> parts += "mốt"
                    5 -> parts += "lăm"
                    in 2..9 -> parts += DIGITS[ones]
                }
            }

            tens == 1 -> {
                parts += "mười"
                when (ones) {
                    5 -> parts += "lăm"
                    in 1..9 -> parts += DIGITS[ones]
                }
            }

            else -> {
                if (ones > 0) {
                    if (hundreds > 0 || readZeroHundreds) {
                        parts += "linh"
                    }
                    parts += DIGITS[ones]
                }
            }
        }

        return parts.joinToString(" ")
    }

    private fun formatThousandsDots(absVal: Long): String {
        val raw = absVal.toString()
        val sb = StringBuilder(raw.length + raw.length / 3)
        var count = 0
        for (i in raw.lastIndex downTo 0) {
            if (count > 0 && count % 3 == 0) {
                sb.append('.')
            }
            sb.append(raw[i])
            count++
        }
        return sb.reverse().toString()
    }

    private fun stripTrailingZeros(value: BigDecimal): String {
        val stripped = value.stripTrailingZeros()
        return if (stripped.scale() <= 0) {
            stripped.toBigInteger().toString()
        } else {
            stripped.toPlainString()
        }
    }

    private fun absValue(value: Long): Long = if (value == Long.MIN_VALUE) Long.MAX_VALUE else abs(value)
}
