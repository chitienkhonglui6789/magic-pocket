package com.magicpocket.app.platform.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.domain.logic.ReminderPolicy
import com.magicpocket.domain.time.TimeBounds

class EndOfDayReminderCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? MagicPocketApplication ?: return Result.success()
        val container = app.container

        val zoneId = container.clock.zoneId()
        val todayEpochDay = TimeBounds.todayEpochDay(container.clock)
        val prefs = container.preferencesRepository.getSnapshot()
        val notifiedDay = prefs.reminderState.lastNotifiedEpochDay

        if (notifiedDay != null && notifiedDay < todayEpochDay) {
            val (dayStart, dayEnd) = TimeBounds.dayRangeMillis(notifiedDay, zoneId)
            val hasTxns = container.transactionRepository.getPeriodTransactions(dayStart, dayEnd).isNotEmpty()
            val hasMark = container.dayMarkRepository.get(notifiedDay) != null
            val transition =
                ReminderPolicy.onEndOfDayUnanswered(
                    state = prefs.reminderState,
                    notifiedEpochDay = notifiedDay,
                    hasRecordedOnDay = hasTxns || hasMark,
                )
            container.preferencesRepository.update { current ->
                current.copy(
                    reminderState = transition.newState.copy(lastNotifiedEpochDay = null),
                    reminderStoppedNoticePending =
                        current.reminderStoppedNoticePending || transition.becameStopped,
                )
            }
        }

        container.reminderSchedulerHook.rescheduleAll()
        return Result.success()
    }
}
