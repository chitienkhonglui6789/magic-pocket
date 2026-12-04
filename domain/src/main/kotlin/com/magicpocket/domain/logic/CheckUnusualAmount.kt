package com.magicpocket.domain.logic

import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType

object CheckUnusualAmount {
    const val MIN_SAMPLE_COUNT = 10
    const val SAMPLE_WINDOW = 20
    const val MIN_THRESHOLD_VND = 500_000L
    const val MEDIAN_MULTIPLIER = 3L

    fun isUnusual(
        amount: Money,
        recentForCategory: List<Transaction>,
    ): Boolean {
        if (!amount.isPositive) return false
        val expenses =
            recentForCategory
                .filter { it.type == TransactionType.EXPENSE && it.amount.isPositive }
                .sortedByDescending { it.occurredAtMillis }
                .take(SAMPLE_WINDOW)

        if (expenses.size < MIN_SAMPLE_COUNT) return false

        val sortedAmounts = expenses.map { it.amount.amountVnd }.sorted()
        val n = sortedAmounts.size
        val median =
            if (n % 2 == 1) {
                sortedAmounts[n / 2]
            } else {
                (sortedAmounts[n / 2 - 1] + sortedAmounts[n / 2]) / 2L
            }

        val threshold = maxOf(MEDIAN_MULTIPLIER * median, MIN_THRESHOLD_VND)
        return amount.amountVnd > threshold
    }
}
