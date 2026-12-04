package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.ReminderPolicy
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.DayMark
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds

class ToggleNoSpendDay(
    private val dayMarkRepository: DayMarkRepository,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) {
    suspend operator fun invoke(epochDay: Long = TimeBounds.todayEpochDay(clock)): AppResult<DayMark?> {
        val existing = dayMarkRepository.get(epochDay)
        return if (existing != null) {
            when (val res = dayMarkRepository.delete(epochDay)) {
                is AppResult.Success -> AppResult.Success(null)
                is AppResult.Failure -> res
            }
        } else {
            markNoSpend(epochDay)
        }
    }

    suspend fun markNoSpend(epochDay: Long = TimeBounds.todayEpochDay(clock)): AppResult<DayMark> {
        val existing = dayMarkRepository.get(epochDay)
        val result =
            if (existing != null) {
                AppResult.Success(existing)
            } else {
                dayMarkRepository.setNoSpend(epochDay = epochDay, createdAtMillis = clock.nowMillis())
            }

        if (result is AppResult.Success) {
            preferencesRepository.update { current ->
                current.copy(reminderState = ReminderPolicy.onUserAction(current.reminderState))
            }
        }
        return result
    }
}
