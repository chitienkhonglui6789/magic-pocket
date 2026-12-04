package com.magicpocket.domain.logic

import com.magicpocket.domain.model.BudgetStatus
import com.magicpocket.domain.model.Money
import java.time.LocalDate
import java.time.YearMonth

data class BudgetThresholdEvaluation(
    val updatedAlerted: Map<String, Set<Int>>,
    val crossedThreshold: Int?,
)

object BudgetEvaluator {
    const val THRESHOLD_80 = 80
    const val THRESHOLD_100 = 100

    fun monthKey(yearMonth: YearMonth): String = "${yearMonth.year}-${yearMonth.monthValue.toString().padStart(2, '0')}"

    fun computeBudgetStatus(
        budget: Money,
        spent: Money,
        yearMonth: YearMonth,
        today: LocalDate,
    ): BudgetStatus {
        val remaining = budget - spent
        val currentMonth = YearMonth.from(today)
        val daysLeftInclusive =
            when {
                yearMonth == currentMonth -> (yearMonth.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
                yearMonth.isAfter(currentMonth) -> yearMonth.lengthOfMonth().coerceAtLeast(1)
                else -> 1
            }

        val dailyAllowance =
            if (remaining.isPositive) {
                val perDay = remaining.amountVnd / daysLeftInclusive
                val flooredToThousand = (perDay / 1_000L) * 1_000L
                Money(flooredToThousand)
            } else {
                null
            }

        val overspentAmount =
            if (remaining.amountVnd <= 0L) {
                Money(-remaining.amountVnd)
            } else {
                null
            }

        val percentUsed =
            if (budget.amountVnd > 0L) {
                ((spent.amountVnd * 100L) / budget.amountVnd).toInt()
            } else {
                0
            }

        return BudgetStatus(
            budget = budget,
            spent = spent,
            remaining = remaining,
            daysLeftInclusive = daysLeftInclusive,
            dailyAllowance = dailyAllowance,
            overspentAmount = overspentAmount,
            percentUsed = percentUsed,
        )
    }

    fun evaluateThresholds(
        budget: Money?,
        monthExpense: Money,
        monthKey: String,
        currentAlerted: Map<String, Set<Int>>,
        allowNotify: Boolean,
    ): BudgetThresholdEvaluation {
        if (budget == null || budget.amountVnd <= 0L) {
            val cleaned = currentAlerted - monthKey
            return BudgetThresholdEvaluation(updatedAlerted = cleaned, crossedThreshold = null)
        }

        val is100 = monthExpense.amountVnd >= budget.amountVnd
        val is80 = monthExpense.amountVnd * 100L >= budget.amountVnd * THRESHOLD_80.toLong()
        val existing = currentAlerted[monthKey].orEmpty()

        var crossedThreshold: Int? = null
        val nextSet = LinkedHashSet(existing)

        if (allowNotify) {
            when {
                is100 -> {
                    if (THRESHOLD_100 !in nextSet) {
                        crossedThreshold = THRESHOLD_100
                    }
                    nextSet += THRESHOLD_80
                    nextSet += THRESHOLD_100
                }

                is80 -> {
                    nextSet -= THRESHOLD_100
                    if (THRESHOLD_80 !in nextSet) {
                        crossedThreshold = THRESHOLD_80
                        nextSet += THRESHOLD_80
                    }
                }

                else -> {
                    nextSet -= THRESHOLD_80
                    nextSet -= THRESHOLD_100
                }
            }
        } else {
            if (!is100) nextSet -= THRESHOLD_100
            if (!is80) nextSet -= THRESHOLD_80
        }

        val updatedMap =
            if (nextSet.isEmpty()) {
                currentAlerted - monthKey
            } else {
                currentAlerted + (monthKey to nextSet.toSet())
            }

        return BudgetThresholdEvaluation(
            updatedAlerted = updatedMap,
            crossedThreshold = crossedThreshold,
        )
    }
}
