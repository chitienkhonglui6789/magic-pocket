package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.BudgetEvaluator
import com.magicpocket.domain.model.CategorySpend
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.MonthlyStats
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.flow.first
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.YearMonth

class GetMonthlyStats(
    private val transactionRepository: TransactionRepository,
    private val categoryRepository: CategoryRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(yearMonth: YearMonth): MonthlyStats {
        val zoneId = clock.zoneId()
        val today = TimeBounds.todayDate(clock)
        val (startMillis, endMillis) = TimeBounds.monthRangeMillis(yearMonth, zoneId)
        val (prevStartMillis, prevEndMillis) = TimeBounds.monthRangeMillis(yearMonth.minusMonths(1), zoneId)

        val currentTotals = transactionRepository.getPeriodTotals(startMillis, endMillis)
        val prevTotals = transactionRepository.getPeriodTotals(prevStartMillis, prevEndMillis)
        val categoryAggregates = transactionRepository.getCategorySpend(startMillis, endMillis)

        val totalExpense = currentTotals.expense
        val totalIncome = currentTotals.income
        val expenseSum = totalExpense.amountVnd
        val net = totalIncome - totalExpense
        val previousMonthExpense = prevTotals.expense

        val expenseChangePercent =
            if (previousMonthExpense.isPositive) {
                val diff = BigDecimal(totalExpense.amountVnd - previousMonthExpense.amountVnd)
                val pct =
                    diff
                        .multiply(BigDecimal(100L))
                        .divide(BigDecimal(previousMonthExpense.amountVnd), 0, RoundingMode.HALF_UP)
                pct.toInt()
            } else {
                null
            }

        val categoriesById = categoryRepository.observeAll().first().associateBy { it.id }
        val categoryBreakdown =
            categoryAggregates
                .map { agg ->
                    val share =
                        if (expenseSum > 0L) {
                            (agg.total.amountVnd.toDouble() / expenseSum.toDouble()).toFloat()
                        } else {
                            0f
                        }
                    CategorySpend(
                        category = agg.categoryId?.let { categoriesById[it] },
                        total = agg.total,
                        count = agg.count,
                        shareFraction = share,
                    )
                }.sortedByDescending { it.total.amountVnd }

        val prefs = preferencesRepository.getSnapshot()
        val budgetStatus =
            prefs.monthlyBudget?.takeIf { it.isPositive }?.let { budget ->
                BudgetEvaluator.computeBudgetStatus(
                    budget = budget,
                    spent = totalExpense,
                    yearMonth = yearMonth,
                    today = today,
                )
            }

        return MonthlyStats(
            year = yearMonth.year,
            month = yearMonth.monthValue,
            totalExpense = totalExpense,
            totalIncome = totalIncome,
            net = net,
            previousMonthExpense = previousMonthExpense,
            expenseChangePercent = expenseChangePercent,
            categoryBreakdown = categoryBreakdown,
            budgetStatus = budgetStatus,
        )
    }
}
