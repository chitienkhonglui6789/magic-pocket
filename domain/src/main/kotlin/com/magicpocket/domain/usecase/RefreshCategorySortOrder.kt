package com.magicpocket.domain.usecase

import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.flow.first

class RefreshCategorySortOrder(
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(force: Boolean = false): AppResult<Boolean> {
        val prefs = preferencesRepository.getSnapshot()
        val mondayMillis = TimeBounds.currentWeekMondayMillis(clock)
        val lastComputed = prefs.chipOrderComputedAtMillis ?: 0L

        if (!force) {
            if (prefs.chipOrderUserCustomized || lastComputed >= mondayMillis) {
                return AppResult.Success(false)
            }
        }

        val now = clock.nowMillis()
        val usageCounts = transactionRepository.getCategoryUsageCountsSince(now - LOOKBACK_DAYS * MILLIS_PER_DAY)
        val allCategories = categoryRepository.observeAll().first()

        val expenseIds =
            allCategories
                .filter { it.kind == CategoryKind.EXPENSE }
                .sortedWith(
                    compareByDescending<com.magicpocket.domain.model.Category> { usageCounts[it.id] ?: 0 }
                        .thenBy { it.sortOrder },
                ).map { it.id }

        val incomeIds =
            allCategories
                .filter { it.kind == CategoryKind.INCOME }
                .sortedWith(
                    compareByDescending<com.magicpocket.domain.model.Category> { usageCounts[it.id] ?: 0 }
                        .thenBy { it.sortOrder },
                ).map { it.id }

        when (val res = categoryRepository.updateSortOrders(expenseIds + incomeIds)) {
            is AppResult.Success -> Unit
            is AppResult.Failure -> return res
        }

        preferencesRepository.update { current ->
            current.copy(
                chipOrderComputedAtMillis = now,
                chipOrderUserCustomized = if (force) false else current.chipOrderUserCustomized,
            )
        }

        return AppResult.Success(true)
    }

    companion object {
        private const val LOOKBACK_DAYS = 30L
        private const val MILLIS_PER_DAY = 86_400_000L
    }
}
