package com.magicpocket.app.platform.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.domain.logic.ReminderPolicy
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.time.TimeBounds

class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? MagicPocketApplication ?: return Result.success()
        val container = app.container

        val zoneId = container.clock.zoneId()
        val todayEpochDay = TimeBounds.todayEpochDay(container.clock)
        var prefs = container.preferencesRepository.getSnapshot()

        // Catch up end-of-day check if midnight worker missed a previous notified day
        val previousNotifiedDay = prefs.reminderState.lastNotifiedEpochDay
        if (previousNotifiedDay != null && previousNotifiedDay < todayEpochDay) {
            val (prevStart, prevEnd) = TimeBounds.dayRangeMillis(previousNotifiedDay, zoneId)
            val prevHasTxns = container.transactionRepository.getPeriodTransactions(prevStart, prevEnd).isNotEmpty()
            val prevHasMark = container.dayMarkRepository.get(previousNotifiedDay) != null
            val transition =
                ReminderPolicy.onEndOfDayUnanswered(
                    state = prefs.reminderState,
                    notifiedEpochDay = previousNotifiedDay,
                    hasRecordedOnDay = prevHasTxns || prevHasMark,
                )
            container.preferencesRepository.update { current ->
                current.copy(
                    reminderState = transition.newState.copy(lastNotifiedEpochDay = null),
                    reminderStoppedNoticePending =
                        current.reminderStoppedNoticePending || transition.becameStopped,
                )
            }
            prefs = container.preferencesRepository.getSnapshot()
        }

        val (todayStart, todayEnd) = TimeBounds.dayRangeMillis(todayEpochDay, zoneId)
        val todayTxns = container.transactionRepository.getPeriodTransactions(todayStart, todayEnd)
        val todayMark = container.dayMarkRepository.get(todayEpochDay)
        val hasRecordedToday = todayTxns.isNotEmpty() || todayMark != null

        val shouldSend =
            ReminderPolicy.shouldSendReminder(
                state = prefs.reminderState,
                reminderEnabled = prefs.reminderEnabled,
                todayEpochDay = todayEpochDay,
                hasRecordedToday = hasRecordedToday,
            )

        if (shouldSend) {
            val todayExpense =
                Money(
                    todayTxns
                        .filter { it.type == TransactionType.EXPENSE }
                        .sumOf { it.amount.amountVnd },
                )
            val hideAmounts = prefs.lockEnabled && prefs.hideAmountsInNotificationsWhenLocked
            container.notificationHelper.showDailyReminder(
                todayExpense = todayExpense,
                hideAmounts = hideAmounts,
            )
            container.preferencesRepository.update { current ->
                current.copy(
                    reminderState =
                        ReminderPolicy.onReminderSent(
                            state = current.reminderState,
                            todayEpochDay = todayEpochDay,
                        ),
                )
            }
        }

        container.reminderSchedulerHook.rescheduleAll()
        return Result.success()
    }
}
