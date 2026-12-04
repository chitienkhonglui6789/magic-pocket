package com.magicpocket.app.platform.worker

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.magicpocket.app.di.ReminderSchedulerHook
import com.magicpocket.app.platform.widget.MidnightWidgetWorker
import com.magicpocket.domain.model.ReminderStatus
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.CancellationException
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

class ReminderScheduler(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository,
    private val clock: AppClock,
) : ReminderSchedulerHook {
    override suspend fun rescheduleAll() {
        try {
            val workManager = WorkManager.getInstance(context)
            val prefs = preferencesRepository.getSnapshot()
            val zoneId = clock.zoneId()
            val nowMillis = clock.nowMillis()
            val nowZoned =
                java.time.Instant
                    .ofEpochMilli(nowMillis)
                    .atZone(zoneId)

            if (prefs.reminderEnabled && prefs.reminderState.status != ReminderStatus.STOPPED) {
                val reminderDelayMs =
                    computeNextDailyDelayMillis(
                        now = nowZoned,
                        minuteOfDay = prefs.reminderMinuteOfDay,
                        alreadyNotifiedToday =
                            prefs.reminderState.lastNotifiedEpochDay == TimeBounds.todayEpochDay(clock),
                    )
                val dailyRequest =
                    OneTimeWorkRequestBuilder<DailyReminderWorker>()
                        .setInitialDelay(reminderDelayMs, TimeUnit.MILLISECONDS)
                        .build()
                workManager.enqueueUniqueWork(
                    WORK_DAILY_REMINDER,
                    ExistingWorkPolicy.REPLACE,
                    dailyRequest,
                )

                val eodDelayMs = computeNextMidnightOffsetDelayMillis(now = nowZoned, minuteOffset = 5)
                val eodRequest =
                    OneTimeWorkRequestBuilder<EndOfDayReminderCheckWorker>()
                        .setInitialDelay(eodDelayMs, TimeUnit.MILLISECONDS)
                        .build()
                workManager.enqueueUniqueWork(
                    WORK_END_OF_DAY_CHECK,
                    ExistingWorkPolicy.REPLACE,
                    eodRequest,
                )
            } else {
                workManager.cancelUniqueWork(WORK_DAILY_REMINDER)
                workManager.cancelUniqueWork(WORK_END_OF_DAY_CHECK)
            }

            if (prefs.recapEnabled && !prefs.recapAutoStopped) {
                val recapDelayMs =
                    computeNextWeeklyDelayMillis(
                        now = nowZoned,
                        dayOfWeek = DayOfWeek.SUNDAY,
                        minuteOfDay = prefs.recapMinuteOfDay,
                        alreadyNotifiedToday = prefs.lastRecapNotifiedEpochDay == TimeBounds.todayEpochDay(clock),
                    )
                val recapRequest =
                    OneTimeWorkRequestBuilder<WeeklyRecapWorker>()
                        .setInitialDelay(recapDelayMs, TimeUnit.MILLISECONDS)
                        .build()
                workManager.enqueueUniqueWork(
                    WORK_WEEKLY_RECAP,
                    ExistingWorkPolicy.REPLACE,
                    recapRequest,
                )
            } else {
                workManager.cancelUniqueWork(WORK_WEEKLY_RECAP)
            }

            if (prefs.widgetPlaced) {
                val midnightDelayMs = computeNextMidnightOffsetDelayMillis(now = nowZoned, minuteOffset = 1)
                val midnightRequest =
                    OneTimeWorkRequestBuilder<MidnightWidgetWorker>()
                        .setInitialDelay(midnightDelayMs, TimeUnit.MILLISECONDS)
                        .build()
                workManager.enqueueUniqueWork(
                    WORK_MIDNIGHT_WIDGET,
                    ExistingWorkPolicy.REPLACE,
                    midnightRequest,
                )
            } else {
                workManager.cancelUniqueWork(WORK_MIDNIGHT_WIDGET)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // WorkManager scheduling best-effort
        }
    }

    private fun computeNextDailyDelayMillis(
        now: ZonedDateTime,
        minuteOfDay: Int,
        alreadyNotifiedToday: Boolean,
    ): Long {
        val safeMinute = minuteOfDay.coerceIn(0, 23 * 60 + 59)
        val targetTime = LocalTime.of(safeMinute / 60, safeMinute % 60)
        var target = now.toLocalDate().atTime(targetTime).atZone(now.zone)
        if (alreadyNotifiedToday || !target.isAfter(now)) {
            target =
                now
                    .toLocalDate()
                    .plusDays(1)
                    .atTime(targetTime)
                    .atZone(now.zone)
        }
        return (target.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()).coerceAtLeast(MIN_DELAY_MS)
    }

    private fun computeNextWeeklyDelayMillis(
        now: ZonedDateTime,
        dayOfWeek: DayOfWeek,
        minuteOfDay: Int,
        alreadyNotifiedToday: Boolean,
    ): Long {
        val safeMinute = minuteOfDay.coerceIn(0, 23 * 60 + 59)
        val targetTime = LocalTime.of(safeMinute / 60, safeMinute % 60)
        val targetDate = now.toLocalDate().with(TemporalAdjusters.nextOrSame(dayOfWeek))
        var target = targetDate.atTime(targetTime).atZone(now.zone)
        if (alreadyNotifiedToday || !target.isAfter(now)) {
            target = targetDate.plusWeeks(1).atTime(targetTime).atZone(now.zone)
        }
        return (target.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()).coerceAtLeast(MIN_DELAY_MS)
    }

    private fun computeNextMidnightOffsetDelayMillis(
        now: ZonedDateTime,
        minuteOffset: Int,
    ): Long {
        val target =
            now
                .toLocalDate()
                .plusDays(1)
                .atTime(0, minuteOffset.coerceIn(0, 59))
                .atZone(now.zone)
        return (target.toInstant().toEpochMilli() - now.toInstant().toEpochMilli()).coerceAtLeast(MIN_DELAY_MS)
    }

    companion object {
        private const val WORK_DAILY_REMINDER = "magicpocket_daily_reminder"
        private const val WORK_END_OF_DAY_CHECK = "magicpocket_eod_reminder_check"
        private const val WORK_WEEKLY_RECAP = "magicpocket_weekly_recap"
        private const val WORK_MIDNIGHT_WIDGET = "magicpocket_midnight_widget"
        private const val MIN_DELAY_MS = 1_000L
    }
}
