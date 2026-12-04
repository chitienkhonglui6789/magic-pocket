package com.magicpocket.app.platform.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.domain.time.TimeBounds
import java.time.DayOfWeek

class WeeklyRecapWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? MagicPocketApplication ?: return Result.success()
        val container = app.container

        val prefs = container.preferencesRepository.getSnapshot()
        if (!prefs.recapEnabled || prefs.recapAutoStopped) {
            return Result.success()
        }

        val today = TimeBounds.todayDate(container.clock)
        val todayEpochDay = today.toEpochDay()
        if (prefs.lastRecapNotifiedEpochDay == todayEpochDay) {
            container.reminderSchedulerHook.rescheduleAll()
            return Result.success()
        }

        // Check if previous week's recap notification went unanswered
        val previousNotifiedDay = prefs.lastRecapNotifiedEpochDay
        val nextIgnoredCount =
            if (previousNotifiedDay != null && previousNotifiedDay < todayEpochDay) {
                prefs.recapIgnoredCount + 1
            } else {
                prefs.recapIgnoredCount
            }

        if (nextIgnoredCount >= MAX_IGNORED_WEEKS) {
            container.preferencesRepository.update { current ->
                current.copy(
                    recapIgnoredCount = nextIgnoredCount,
                    recapAutoStopped = true,
                    recapStoppedNoticePending = true,
                    recapEnabled = false,
                    lastRecapNotifiedEpochDay = null,
                )
            }
            return Result.success()
        }

        val currentWeekRecap = container.getWeeklyRecap(today)
        val recap =
            if (
                today.dayOfWeek == DayOfWeek.MONDAY &&
                previousNotifiedDay != today.minusDays(1).toEpochDay() &&
                currentWeekRecap.recordedDaysCount == 0
            ) {
                // Handle Doze-delayed Sunday night execution arriving Monday morning
                container.getWeeklyRecap(today.minusDays(1))
            } else {
                currentWeekRecap
            }
        if (recap.recordedDaysCount > 0 || recap.previousWeekExpense.isPositive) {
            val hideAmounts = prefs.lockEnabled && prefs.hideAmountsInNotificationsWhenLocked
            container.notificationHelper.showWeeklyRecap(
                recap = recap,
                hideAmounts = hideAmounts,
            )
            container.preferencesRepository.update { current ->
                current.copy(
                    recapIgnoredCount = nextIgnoredCount,
                    lastRecapNotifiedEpochDay = todayEpochDay,
                )
            }
        }

        container.reminderSchedulerHook.rescheduleAll()
        return Result.success()
    }

    companion object {
        private const val MAX_IGNORED_WEEKS = 3
    }
}
