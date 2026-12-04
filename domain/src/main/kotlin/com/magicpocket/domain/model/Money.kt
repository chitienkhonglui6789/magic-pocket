package com.magicpocket.domain.model

import kotlin.math.abs

@JvmInline
value class Money(
    val amountVnd: Long,
) : Comparable<Money> {
    val isPositive: Boolean
        get() = amountVnd > 0L

    val isZero: Boolean
        get() = amountVnd == 0L

    val isNegative: Boolean
        get() = amountVnd < 0L

    operator fun plus(other: Money): Money = Money(amountVnd + other.amountVnd)

    operator fun minus(other: Money): Money = Money(amountVnd - other.amountVnd)

    operator fun unaryMinus(): Money = Money(-amountVnd)

    fun abs(): Money = Money(abs(amountVnd))

    override fun compareTo(other: Money): Int = amountVnd.compareTo(other.amountVnd)

    companion object {
        val ZERO = Money(0L)
        val MAX_AMOUNT = Money(999_999_999_999L)
    }
}
