package com.magicpocket.app.platform.worker

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.ReminderState
import com.magicpocket.domain.model.ReminderStatus
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class WorkersAndReceiversTest {
    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        runBlocking {
            val db = app.container.database
            db.openHelper.writableDatabase
            db.transactionDao().deleteAll()
            app.container.preferencesRepository.update { AppPreferences() }
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancelAll()
        }
    }

    @Test
    fun `dailyReminderWorker skips when transaction recorded today and sends when empty`() =
        runTest {
            val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
            shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            val notifManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val container = app.container
            val now = container.clock.nowMillis()
            val todayEpochDay = TimeBounds.todayEpochDay(container.clock)

            container.preferencesRepository.update {
                it.copy(
                    reminderEnabled = true,
                    reminderState = ReminderState(status = ReminderStatus.ACTIVE, consecutiveIgnored = 0),
                )
            }

            // Record a transaction today -> reminder must be skipped
            container.transactionRepository.insert(
                Transaction(
                    id = 0L,
                    type = TransactionType.EXPENSE,
                    amount = Money(45_000L),
                    pocketId = 1L,
                    note = "cơm",
                    occurredAtMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
            )
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<DailyReminderWorker>(app).build().doWork(),
            )
            assertEquals(0, shadowOf(notifManager).allNotifications.size)
            assertNull(
                container.preferencesRepository
                    .getSnapshot()
                    .reminderState.lastNotifiedEpochDay,
            )

            // Delete today's transaction -> reminder fires and marks lastNotifiedEpochDay = today
            container.database.transactionDao().deleteAll()
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<DailyReminderWorker>(app).build().doWork(),
            )
            assertEquals(1, shadowOf(notifManager).allNotifications.size)
            assertEquals(
                todayEpochDay,
                container.preferencesRepository
                    .getSnapshot()
                    .reminderState.lastNotifiedEpochDay,
            )
        }

    @Test
    fun `endOfDayWorker escalates unanswered reminders to PAUSED and STOPPED and skips when recorded`() =
        runTest {
            val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
            val container = app.container
            val todayEpochDay = TimeBounds.todayEpochDay(container.clock)
            val yesterday = todayEpochDay - 1L
            val (yStart, _) = TimeBounds.dayRangeMillis(yesterday, container.clock.zoneId())

            // 1) Yesterday had a transaction -> no escalation
            container.transactionRepository.insert(
                Transaction(0L, TransactionType.EXPENSE, Money(20_000L), 1L, null, yStart + 60_000L, yStart, yStart),
            )
            container.preferencesRepository.update {
                it.copy(
                    reminderEnabled = true,
                    reminderState =
                        ReminderState(
                            status = ReminderStatus.ACTIVE,
                            consecutiveIgnored = 1,
                            lastNotifiedEpochDay = yesterday,
                        ),
                    reminderStoppedNoticePending = false,
                )
            }
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<EndOfDayReminderCheckWorker>(app).build().doWork(),
            )
            var prefs = container.preferencesRepository.getSnapshot()
            assertEquals(ReminderStatus.ACTIVE, prefs.reminderState.status)
            assertEquals(1, prefs.reminderState.consecutiveIgnored)
            assertFalse(prefs.reminderStoppedNoticePending)

            // 2) Unanswered 2nd ignore -> PAUSED 3 days
            container.database.transactionDao().deleteAll()
            container.preferencesRepository.update {
                it.copy(
                    reminderState =
                        ReminderState(
                            status = ReminderStatus.ACTIVE,
                            consecutiveIgnored = 1,
                            lastNotifiedEpochDay = yesterday,
                        ),
                )
            }
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<EndOfDayReminderCheckWorker>(app).build().doWork(),
            )
            prefs = container.preferencesRepository.getSnapshot()
            assertEquals(ReminderStatus.PAUSED, prefs.reminderState.status)
            assertEquals(2, prefs.reminderState.consecutiveIgnored)
            assertEquals(yesterday + 3L, prefs.reminderState.pausedUntilEpochDay)
            assertNull(prefs.reminderState.lastNotifiedEpochDay)

            // 3) 7th unanswered ignore -> STOPPED + notice pending
            container.preferencesRepository.update {
                it.copy(
                    reminderState =
                        ReminderState(
                            status = ReminderStatus.ACTIVE,
                            consecutiveIgnored = 6,
                            lastNotifiedEpochDay = yesterday,
                        ),
                )
            }
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<EndOfDayReminderCheckWorker>(app).build().doWork(),
            )
            prefs = container.preferencesRepository.getSnapshot()
            assertEquals(ReminderStatus.STOPPED, prefs.reminderState.status)
            assertEquals(7, prefs.reminderState.consecutiveIgnored)
            assertTrue(prefs.reminderStoppedNoticePending)
            assertNull(prefs.reminderState.lastNotifiedEpochDay)
        }
}
