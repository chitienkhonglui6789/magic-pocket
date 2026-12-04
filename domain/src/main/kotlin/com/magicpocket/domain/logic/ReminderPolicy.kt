package com.magicpocket.domain.logic

import com.magicpocket.domain.model.ReminderState
import com.magicpocket.domain.model.ReminderStatus

data class EndOfDayReminderTransition(
    val newState: ReminderState,
    val becameStopped: Boolean,
)

object ReminderPolicy {
    const val PAUSE_DAYS = 3L
    const val STOP_AFTER_IGNORED = 7

    fun shouldSendReminder(
        state: ReminderState,
        reminderEnabled: Boolean,
        todayEpochDay: Long,
        hasRecordedToday: Boolean,
    ): Boolean {
        if (!reminderEnabled) return false
        if (hasRecordedToday) return false
        if (state.lastNotifiedEpochDay == todayEpochDay) return false
        return when (state.status) {
            ReminderStatus.ACTIVE -> true
            ReminderStatus.PAUSED -> state.pausedUntilEpochDay != null && todayEpochDay >= state.pausedUntilEpochDay
            ReminderStatus.STOPPED -> false
        }
    }

    fun onReminderSent(
        state: ReminderState,
        todayEpochDay: Long,
    ): ReminderState =
        state.copy(
            status = ReminderStatus.ACTIVE,
            pausedUntilEpochDay = null,
            lastNotifiedEpochDay = todayEpochDay,
        )

    fun onUserAction(state: ReminderState): ReminderState =
        when (state.status) {
            ReminderStatus.ACTIVE -> {
                state.copy(consecutiveIgnored = 0)
            }

            ReminderStatus.PAUSED -> {
                state.copy(
                    status = ReminderStatus.ACTIVE,
                    consecutiveIgnored = 0,
                    pausedUntilEpochDay = null,
                )
            }

            ReminderStatus.STOPPED -> {
                state.copy(consecutiveIgnored = 0)
            }
        }

    fun onEndOfDayUnanswered(
        state: ReminderState,
        notifiedEpochDay: Long,
        hasRecordedOnDay: Boolean,
    ): EndOfDayReminderTransition {
        if (state.status == ReminderStatus.STOPPED ||
            state.lastNotifiedEpochDay != notifiedEpochDay ||
            hasRecordedOnDay
        ) {
            return EndOfDayReminderTransition(newState = state, becameStopped = false)
        }

        val nextIgnored = state.consecutiveIgnored + 1
        return when {
            nextIgnored >= STOP_AFTER_IGNORED -> {
                EndOfDayReminderTransition(
                    newState =
                        state.copy(
                            status = ReminderStatus.STOPPED,
                            consecutiveIgnored = nextIgnored,
                            pausedUntilEpochDay = null,
                        ),
                    becameStopped = true,
                )
            }

            nextIgnored == 2 || nextIgnored == 4 -> {
                EndOfDayReminderTransition(
                    newState =
                        state.copy(
                            status = ReminderStatus.PAUSED,
                            consecutiveIgnored = nextIgnored,
                            pausedUntilEpochDay = notifiedEpochDay + PAUSE_DAYS,
                        ),
                    becameStopped = false,
                )
            }

            else -> {
                EndOfDayReminderTransition(
                    newState =
                        state.copy(
                            status = ReminderStatus.ACTIVE,
                            consecutiveIgnored = nextIgnored,
                            pausedUntilEpochDay = null,
                        ),
                    becameStopped = false,
                )
            }
        }
    }

    fun reEnableFromSettings(state: ReminderState): ReminderState =
        state.copy(
            status = ReminderStatus.ACTIVE,
            consecutiveIgnored = 0,
            pausedUntilEpochDay = null,
        )
}
