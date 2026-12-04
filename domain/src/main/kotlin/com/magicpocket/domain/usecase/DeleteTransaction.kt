package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.BudgetEvaluator
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds

class DeleteTransaction(
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(transactionId: Long): AppResult<Transaction> {
        val existing =
            transactionRepository.getById(transactionId)
                ?: return AppResult.Failure(AppError.NotFound("Transaction"))

        when (val result = transactionRepository.deleteById(transactionId)) {
            is AppResult.Success -> Unit
            is AppResult.Failure -> return result
        }

        val prefs = preferencesRepository.getSnapshot()
        if (prefs.monthlyBudget != null && existing.type == TransactionType.EXPENSE) {
            val zoneId = clock.zoneId()
            val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), zoneId)
            if (TimeBounds.yearMonthOf(existing.occurredAtMillis, zoneId) == currentMonth) {
                val (start, end) = TimeBounds.monthRangeMillis(currentMonth, zoneId)
                val monthExpense = transactionRepository.getPeriodTotals(start, end).expense
                preferencesRepository.update { current ->
                    val evaluation =
                        BudgetEvaluator.evaluateThresholds(
                            budget = current.monthlyBudget,
                            monthExpense = monthExpense,
                            monthKey = BudgetEvaluator.monthKey(currentMonth),
                            currentAlerted = current.budgetAlerted,
                            allowNotify = false,
                        )
                    current.copy(budgetAlerted = evaluation.updatedAlerted)
                }
            }
        }

        return AppResult.Success(existing)
    }
}
