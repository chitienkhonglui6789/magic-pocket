package com.magicpocket.domain.logic

import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.Insight
import com.magicpocket.domain.model.InsightType
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.time.TimeBounds
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

object EvaluateInsights {
    const val MIN_DATA_DAYS = 14L
    const val MIN_WEEKDAY_DATA_DAYS = 28L
    const val COOLDOWN_DAYS = 14L
    const val MAX_INSIGHTS = 2
    private const val SPIKE_MIN_COUNT = 5
    private const val SPIKE_MIN_DELTA_VND = 100_000L
    private const val SPIKE_MIN_PERCENT = 30L
    private const val WEEKDAY_MIN_PERCENT = 25L
    private const val UNCATEGORIZED_MIN_COUNT = 5
    private const val MILLIS_PER_DAY = 86_400_000L

    fun evaluate(
        allTransactions: List<Transaction>,
        categoriesById: Map<Long, Category>,
        earliestDataMillis: Long?,
        insightsShown: Map<InsightType, Long>,
        nowMillis: Long,
        zoneId: ZoneId,
        totalUncategorizedCount: Int? = null,
    ): List<Insight> {
        if (earliestDataMillis == null) return emptyList()
        val today = TimeBounds.localDateOf(nowMillis, zoneId)
        val earliestDate = TimeBounds.localDateOf(earliestDataMillis, zoneId)
        val dataDays = today.toEpochDay() - earliestDate.toEpochDay()
        if (dataDays < MIN_DATA_DAYS) return emptyList()

        val candidates = mutableListOf<Insight>()

        if (!isInCooldown(InsightType.CATEGORY_SPIKE, insightsShown, nowMillis)) {
            evaluateCategorySpike(
                allTransactions = allTransactions,
                categoriesById = categoriesById,
                today = today,
                zoneId = zoneId,
            )?.let(candidates::add)
        }

        if (dataDays >= MIN_WEEKDAY_DATA_DAYS &&
            !isInCooldown(InsightType.WEEKDAY_PATTERN, insightsShown, nowMillis)
        ) {
            evaluateWeekdayPattern(
                allTransactions = allTransactions,
                zoneId = zoneId,
            )?.let(candidates::add)
        }

        if (!isInCooldown(InsightType.UNCATEGORIZED_BACKLOG, insightsShown, nowMillis)) {
            evaluateUncategorizedBacklog(allTransactions, totalUncategorizedCount)?.let(candidates::add)
        }

        return candidates.take(MAX_INSIGHTS)
    }

    private fun isInCooldown(
        type: InsightType,
        insightsShown: Map<InsightType, Long>,
        nowMillis: Long,
    ): Boolean {
        val lastShown = insightsShown[type] ?: return false
        return (nowMillis - lastShown) < COOLDOWN_DAYS * MILLIS_PER_DAY
    }

    private fun evaluateCategorySpike(
        allTransactions: List<Transaction>,
        categoriesById: Map<Long, Category>,
        today: LocalDate,
        zoneId: ZoneId,
    ): Insight.CategorySpike? {
        val currentMonth = YearMonth.from(today)
        val prevMonth = currentMonth.minusMonths(1)
        val currentStart =
            currentMonth
                .atDay(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        val currentEnd =
            today
                .plusDays(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()

        val prevSameDay = today.dayOfMonth.coerceAtMost(prevMonth.lengthOfMonth())
        val prevStart =
            prevMonth
                .atDay(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        val prevEnd =
            prevMonth
                .atDay(prevSameDay)
                .plusDays(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()

        val expenses = allTransactions.filter { it.type == TransactionType.EXPENSE && it.categoryId != null }
        val currentByCat =
            expenses
                .filter { it.occurredAtMillis in currentStart until currentEnd }
                .groupBy { it.categoryId!! }
        val prevByCat =
            expenses
                .filter { it.occurredAtMillis in prevStart until prevEnd }
                .groupBy { it.categoryId!! }

        var bestSpike: Insight.CategorySpike? = null
        var bestDelta = 0L

        for ((catId, currentList) in currentByCat) {
            if (currentList.size < SPIKE_MIN_COUNT) continue
            val category = categoriesById[catId] ?: continue
            val currentTotal = currentList.sumOf { it.amount.amountVnd }
            val prevTotal = prevByCat[catId].orEmpty().sumOf { it.amount.amountVnd }
            val delta = currentTotal - prevTotal
            if (delta < SPIKE_MIN_DELTA_VND) continue
            if (prevTotal <= 0L) continue
            if (delta * 100L < prevTotal * SPIKE_MIN_PERCENT) continue

            if (delta > bestDelta) {
                bestDelta = delta
                bestSpike =
                    Insight.CategorySpike(
                        categoryName = category.name,
                        currentMonthTotal = Money(currentTotal),
                        deltaFromPrevMonth = Money(delta),
                    )
            }
        }

        return bestSpike
    }

    private fun evaluateWeekdayPattern(
        allTransactions: List<Transaction>,
        zoneId: ZoneId,
    ): Insight.WeekdayPattern? {
        val expenses = allTransactions.filter { it.type == TransactionType.EXPENSE }
        if (expenses.isEmpty()) return null
        val totalExpense = expenses.sumOf { it.amount.amountVnd }
        if (totalExpense <= 0L) return null

        val byDayOfWeek = LongArray(8)
        for (tx in expenses) {
            val dow = TimeBounds.localDateOf(tx.occurredAtMillis, zoneId).dayOfWeek.value
            byDayOfWeek[dow] += tx.amount.amountVnd
        }

        var topDow = 1
        var topAmount = 0L
        for (dow in 1..7) {
            if (byDayOfWeek[dow] > topAmount) {
                topAmount = byDayOfWeek[dow]
                topDow = dow
            }
        }

        return if (topAmount * 100L >= totalExpense * WEEKDAY_MIN_PERCENT) {
            Insight.WeekdayPattern(dayOfWeekValue = topDow)
        } else {
            null
        }
    }

    private fun evaluateUncategorizedBacklog(
        allTransactions: List<Transaction>,
        totalUncategorizedCount: Int?,
    ): Insight.UncategorizedBacklog? {
        val count =
            totalUncategorizedCount
                ?: allTransactions.count {
                    (it.type == TransactionType.EXPENSE || it.type == TransactionType.INCOME) && it.categoryId == null
                }
        return if (count >= UNCATEGORIZED_MIN_COUNT) {
            Insight.UncategorizedBacklog(count = count)
        } else {
            null
        }
    }
}
