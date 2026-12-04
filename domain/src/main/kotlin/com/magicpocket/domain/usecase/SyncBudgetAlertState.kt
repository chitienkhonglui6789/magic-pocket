package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.BudgetEvaluator
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds

class SyncBudgetAlertState(
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(newMonthlyBudget: Money?): AppResult<AppPreferences> {
        if (newMonthlyBudget != null &&
            newMonthlyBudget.amountVnd !in 1L..Money.MAX_AMOUNT.amountVnd
        ) {
            return AppResult.Failure(AppError.Validation(ValidationError.INVALID_AMOUNT))
        }

        val zoneId = clock.zoneId()
        val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), zoneId)
        val (start, end) = TimeBounds.monthRangeMillis(currentMonth, zoneId)
        val monthExpense = transactionRepository.getPeriodTotals(start, end).expense

        return preferencesRepository.update { current ->
            val evaluation =
                BudgetEvaluator.evaluateThresholds(
                    budget = newMonthlyBudget,
                    monthExpense = monthExpense,
                    monthKey = BudgetEvaluator.monthKey(currentMonth),
                    currentAlerted = current.budgetAlerted,
                    allowNotify = false,
                )
            current.copy(
                monthlyBudget = newMonthlyBudget,
                budgetAlerted = evaluation.updatedAlerted,
            )
        }
    }
}
