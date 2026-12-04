package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.BudgetEvaluator
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds

class RestoreDeletedTransaction(
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(transaction: Transaction): AppResult<UpdateTransactionResult> {
        val restored =
            when (val result = transactionRepository.insert(transaction, preserveId = true)) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> return result
            }

        val prefs = preferencesRepository.getSnapshot()
        var crossedThreshold: Int? = null
        if (prefs.monthlyBudget != null && restored.type == TransactionType.EXPENSE) {
            val zoneId = clock.zoneId()
            val currentMonth = TimeBounds.yearMonthOf(clock.nowMillis(), zoneId)
            if (TimeBounds.yearMonthOf(restored.occurredAtMillis, zoneId) == currentMonth) {
                val (start, end) = TimeBounds.monthRangeMillis(currentMonth, zoneId)
                val monthExpense = transactionRepository.getPeriodTotals(start, end).expense
                preferencesRepository.update { current ->
                    val evaluation =
                        BudgetEvaluator.evaluateThresholds(
                            budget = current.monthlyBudget,
                            monthExpense = monthExpense,
                            monthKey = BudgetEvaluator.monthKey(currentMonth),
                            currentAlerted = current.budgetAlerted,
                            allowNotify = true,
                        )
                    crossedThreshold = evaluation.crossedThreshold
                    current.copy(budgetAlerted = evaluation.updatedAlerted)
                }
            }
        }

        return AppResult.Success(
            UpdateTransactionResult(
                transaction = restored,
                crossedBudgetThreshold = crossedThreshold,
            ),
        )
    }
}
