package com.magicpocket.domain.logic

import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.ReminderState
import com.magicpocket.domain.model.ReminderStatus
import com.magicpocket.domain.testutil.FakeDayMarkRepository
import com.magicpocket.domain.testutil.FakePreferencesRepository
import com.magicpocket.domain.testutil.TestClock
import com.magicpocket.domain.time.TimeBounds
import com.magicpocket.domain.usecase.ToggleNoSpendDay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ReminderPolicyTest {
    @Test
    fun `shouldSendReminder skips when disabled recorded today already notified paused or stopped`() {
        val day = 20_500L
        val active = ReminderState(status = ReminderStatus.ACTIVE)

        assertFalse(ReminderPolicy.shouldSendReminder(active, reminderEnabled = false, day, hasRecordedToday = false))
        assertFalse(ReminderPolicy.shouldSendReminder(active, reminderEnabled = true, day, hasRecordedToday = true))
        assertFalse(
            ReminderPolicy.shouldSendReminder(
                active.copy(lastNotifiedEpochDay = day),
                reminderEnabled = true,
                day,
                hasRecordedToday = false,
            ),
        )
        assertTrue(ReminderPolicy.shouldSendReminder(active, reminderEnabled = true, day, hasRecordedToday = false))

        val paused =
            ReminderState(status = ReminderStatus.PAUSED, consecutiveIgnored = 2, pausedUntilEpochDay = day + 3)
        assertFalse(
            ReminderPolicy.shouldSendReminder(paused, reminderEnabled = true, day + 2, hasRecordedToday = false),
        )
        assertTrue(ReminderPolicy.shouldSendReminder(paused, reminderEnabled = true, day + 3, hasRecordedToday = false))

        val stopped = ReminderState(status = ReminderStatus.STOPPED, consecutiveIgnored = 7)
        assertFalse(
            ReminderPolicy.shouldSendReminder(stopped, reminderEnabled = true, day + 10, hasRecordedToday = false),
        )
    }

    @Test
    fun `full escalation path transitions ACTIVE to PAUSED at 2 and 4 then STOPPED at 7`() {
        var state = ReminderState()
        var day = 20_500L

        // Ignore 1 -> ACTIVE (1)
        state = ReminderPolicy.onReminderSent(state, day)
        var transition = ReminderPolicy.onEndOfDayUnanswered(state, day, hasRecordedOnDay = false)
        state = transition.newState
        assertEquals(ReminderStatus.ACTIVE, state.status)
        assertEquals(1, state.consecutiveIgnored)
        assertFalse(transition.becameStopped)

        // Ignore 2 -> PAUSED for 3 days
        day += 1
        state = ReminderPolicy.onReminderSent(state, day)
        transition = ReminderPolicy.onEndOfDayUnanswered(state, day, hasRecordedOnDay = false)
        state = transition.newState
        assertEquals(ReminderStatus.PAUSED, state.status)
        assertEquals(2, state.consecutiveIgnored)
        assertEquals(day + 3, state.pausedUntilEpochDay)
        assertFalse(transition.becameStopped)

        // Ignore 3 (after pause) -> ACTIVE (3)
        day += 3
        assertTrue(ReminderPolicy.shouldSendReminder(state, true, day, false))
        state = ReminderPolicy.onReminderSent(state, day)
        transition = ReminderPolicy.onEndOfDayUnanswered(state, day, hasRecordedOnDay = false)
        state = transition.newState
        assertEquals(ReminderStatus.ACTIVE, state.status)
        assertEquals(3, state.consecutiveIgnored)

        // Ignore 4 -> PAUSED for 3 days
        day += 1
        state = ReminderPolicy.onReminderSent(state, day)
        transition = ReminderPolicy.onEndOfDayUnanswered(state, day, hasRecordedOnDay = false)
        state = transition.newState
        assertEquals(ReminderStatus.PAUSED, state.status)
        assertEquals(4, state.consecutiveIgnored)
        assertEquals(day + 3, state.pausedUntilEpochDay)

        // Ignore 5, 6 -> ACTIVE
        day += 3
        state = ReminderPolicy.onReminderSent(state, day)
        state = ReminderPolicy.onEndOfDayUnanswered(state, day, hasRecordedOnDay = false).newState
        assertEquals(ReminderStatus.ACTIVE, state.status)
        assertEquals(5, state.consecutiveIgnored)

        day += 1
        state = ReminderPolicy.onReminderSent(state, day)
        state = ReminderPolicy.onEndOfDayUnanswered(state, day, hasRecordedOnDay = false).newState
        assertEquals(ReminderStatus.ACTIVE, state.status)
        assertEquals(6, state.consecutiveIgnored)

        // Ignore 7 -> STOPPED with becameStopped = true
        day += 1
        state = ReminderPolicy.onReminderSent(state, day)
        transition = ReminderPolicy.onEndOfDayUnanswered(state, day, hasRecordedOnDay = false)
        state = transition.newState
        assertEquals(ReminderStatus.STOPPED, state.status)
        assertEquals(7, state.consecutiveIgnored)
        assertNull(state.pausedUntilEpochDay)
        assertTrue(transition.becameStopped)
    }

    @Test
    fun `onUserAction resets PAUSED to ACTIVE and never reactivates STOPPED`() {
        val paused =
            ReminderState(
                status = ReminderStatus.PAUSED,
                consecutiveIgnored = 2,
                pausedUntilEpochDay = 20_505L,
            )
        val afterPaused = ReminderPolicy.onUserAction(paused)
        assertEquals(ReminderStatus.ACTIVE, afterPaused.status)
        assertEquals(0, afterPaused.consecutiveIgnored)
        assertNull(afterPaused.pausedUntilEpochDay)

        val stopped = ReminderState(status = ReminderStatus.STOPPED, consecutiveIgnored = 7)
        val afterStopped = ReminderPolicy.onUserAction(stopped)
        assertEquals(ReminderStatus.STOPPED, afterStopped.status)
        assertEquals(0, afterStopped.consecutiveIgnored)

        val reEnabled = ReminderPolicy.reEnableFromSettings(afterStopped)
        assertEquals(ReminderStatus.ACTIVE, reEnabled.status)
        assertEquals(0, reEnabled.consecutiveIgnored)
    }

    @Test
    fun `markNoSpend via ToggleNoSpendDay resets paused reminder and timezone shift updates eligibility`() =
        runTest {
            val hcm = ZoneId.of("Asia/Ho_Chi_Minh")
            val la = ZoneId.of("America/Los_Angeles")
            val clock = TestClock(initialZoneId = hcm)
            // 2026-03-17 01:00+07:00 -> in LA it is still 2026-03-16 11:00-07:00
            clock.setLocalDateTime(2026, 3, 17, 1, 0, 0)
            val hcmDay = TimeBounds.todayEpochDay(clock)

            val dayMarkRepo = FakeDayMarkRepository()
            val prefsRepo =
                FakePreferencesRepository(
                    AppPreferences(
                        reminderEnabled = true,
                        reminderState =
                            ReminderState(
                                status = ReminderStatus.PAUSED,
                                consecutiveIgnored = 2,
                                pausedUntilEpochDay = hcmDay + 2,
                                lastNotifiedEpochDay = hcmDay - 1,
                            ),
                    ),
                )
            val toggleNoSpend = ToggleNoSpendDay(dayMarkRepo, prefsRepo, clock)

            val markRes = toggleNoSpend.markNoSpend()
            assertTrue(markRes is AppResult.Success)
            val updatedState = prefsRepo.getSnapshot().reminderState
            assertEquals(ReminderStatus.ACTIVE, updatedState.status)
            assertEquals(0, updatedState.consecutiveIgnored)

            // Same day in HCM -> skip because recorded via day_mark
            assertFalse(ReminderPolicy.shouldSendReminder(updatedState, true, hcmDay, hasRecordedToday = true))

            // Switch timezone to LA where today is previous calendar day -> different epochDay
            clock.setZoneId(la)
            val laDay = TimeBounds.todayEpochDay(clock)
            assertEquals(hcmDay - 1, laDay)
            // Because lastNotifiedEpochDay == laDay, still skipped for that local day
            assertFalse(ReminderPolicy.shouldSendReminder(updatedState, true, laDay, hasRecordedToday = false))
        }

    @Test
    fun `markNoSpend never reactivates STOPPED reminder state`() =
        runTest {
            val clock = TestClock()
            val dayMarkRepo = FakeDayMarkRepository()
            val prefsRepo =
                FakePreferencesRepository(
                    AppPreferences(
                        reminderEnabled = true,
                        reminderState =
                            ReminderState(
                                status = ReminderStatus.STOPPED,
                                consecutiveIgnored = 7,
                                lastNotifiedEpochDay = TimeBounds.todayEpochDay(clock) - 1L,
                            ),
                    ),
                )
            val toggleNoSpend = ToggleNoSpendDay(dayMarkRepo, prefsRepo, clock)

            val res = toggleNoSpend.markNoSpend()
            assertTrue(res is AppResult.Success)
            val after = prefsRepo.getSnapshot().reminderState
            assertEquals(ReminderStatus.STOPPED, after.status)
            assertEquals(0, after.consecutiveIgnored)
        }
}
