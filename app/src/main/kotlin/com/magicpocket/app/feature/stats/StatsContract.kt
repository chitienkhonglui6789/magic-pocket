package com.magicpocket.app.feature.stats

import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.model.Insight
import com.magicpocket.domain.model.MonthlyStats
import com.magicpocket.domain.model.WeeklyRecap
import java.time.YearMonth

data class StatsUiState(
    val selectedMonth: YearMonth,
    val currentMonth: YearMonth,
    val todayEpochDay: Long,
    val monthlyStats: MonthlyStats? = null,
    val recordedEpochDays: Set<Long> = emptySet(),
    val insights: List<Insight> = emptyList(),
    val weeklyRecap: WeeklyRecap? = null,
    val isRecapExpanded: Boolean = false,
    val showWidgetTip: Boolean = false,
    val showBudgetDialog: Boolean = false,
    val isLoading: Boolean = true,
) {
    val canGoNextMonth: Boolean
        get() = selectedMonth < currentMonth
}

sealed interface StatsEvent {
    data object PrevMonth : StatsEvent

    data object NextMonth : StatsEvent

    data class SelectMonth(
        val yearMonth: YearMonth,
    ) : StatsEvent

    data object ToggleRecapExpanded : StatsEvent

    data object MarkRecapOpened : StatsEvent

    data object DismissWidgetTip : StatsEvent

    data object OpenBudgetDialog : StatsEvent

    data object CloseBudgetDialog : StatsEvent

    data class SaveBudget(
        val budgetVnd: Long?,
    ) : StatsEvent
}

sealed interface StatsEffect {
    data class ShowMessage(
        val message: UiText,
    ) : StatsEffect
}
