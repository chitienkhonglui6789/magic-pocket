package com.magicpocket.domain.model

data class TransactionFilter(
    val query: String = "",
    val pocketId: Long? = null,
    val categoryId: Long? = null,
    val uncategorizedOnly: Boolean = false,
    val type: TransactionType? = null,
    val startMillis: Long? = null,
    val endMillis: Long? = null,
)

data class CategorySpend(
    val category: Category?,
    val total: Money,
    val count: Int,
    val shareFraction: Float,
)

data class BudgetStatus(
    val budget: Money,
    val spent: Money,
    val remaining: Money,
    val daysLeftInclusive: Int,
    val dailyAllowance: Money?,
    val overspentAmount: Money?,
    val percentUsed: Int,
)

data class MonthlyStats(
    val year: Int,
    val month: Int,
    val totalExpense: Money,
    val totalIncome: Money,
    val net: Money,
    val previousMonthExpense: Money,
    val expenseChangePercent: Int?,
    val categoryBreakdown: List<CategorySpend>,
    val budgetStatus: BudgetStatus?,
)

enum class InsightType {
    CATEGORY_SPIKE,
    WEEKDAY_PATTERN,
    UNCATEGORIZED_BACKLOG,
}

sealed interface Insight {
    val type: InsightType

    data class CategorySpike(
        val categoryName: String,
        val currentMonthTotal: Money,
        val deltaFromPrevMonth: Money,
    ) : Insight {
        override val type: InsightType = InsightType.CATEGORY_SPIKE
    }

    data class WeekdayPattern(
        val dayOfWeekValue: Int,
    ) : Insight {
        override val type: InsightType = InsightType.WEEKDAY_PATTERN
    }

    data class UncategorizedBacklog(
        val count: Int,
    ) : Insight {
        override val type: InsightType = InsightType.UNCATEGORIZED_BACKLOG
    }
}

sealed interface WeeklyAction {
    data class Categorize(
        val count: Int,
    ) : WeeklyAction

    data class ReconcileBalance(
        val pocketId: Long,
        val pocketName: String,
    ) : WeeklyAction

    data class BackupData(
        val daysSinceLastBackup: Int,
        val newTransactionCount: Int,
    ) : WeeklyAction
}

data class WeeklyRecap(
    val weekStartEpochDay: Long,
    val weekEndEpochDay: Long,
    val weekExpense: Money,
    val previousWeekExpense: Money,
    val changePercent: Int?,
    val recordedDaysCount: Int,
    val uncategorizedCount: Int,
    val topInsight: Insight?,
    val recommendedAction: WeeklyAction?,
)
