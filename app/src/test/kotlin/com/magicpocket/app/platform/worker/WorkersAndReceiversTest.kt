package com.magicpocket.app.platform.worker

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.app.platform.notification.NoSpendReceiver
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
import org.junit.Assert.assertNotNull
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
            db.dayMarkDao().deleteAll()
            app.container.preferencesRepository.update { AppPreferences() }
        }
    }

    @Test
    fun `weeklyRecapWorker auto-stops after 3 ignored weekly notifications and sets notice pending`() =
        runTest {
            val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
            val container = app.container
            val now = container.clock.nowMillis()
            val todayEpochDay = TimeBounds.todayEpochDay(container.clock)

            // Seed one expense today so week has recorded activity
            container.transactionRepository.insert(
                Transaction(
                    id = 0L,
                    type = TransactionType.EXPENSE,
                    amount = Money(50_000L),
                    categoryId = 1L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "test",
                    occurredAtMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                ),
            )
            container.preferencesRepository.update {
                it.copy(
                    recapEnabled = true,
                    recapAutoStopped = false,
                    recapIgnoredCount = 0,
                    recapStoppedNoticePending = false,
                    lastRecapNotifiedEpochDay = null,
                )
            }

            // Week 1 notification
            val w1 = TestListenableWorkerBuilder<WeeklyRecapWorker>(app).build()
            assertEquals(ListenableWorker.Result.success(), w1.doWork())
            var prefs = container.preferencesRepository.getSnapshot()
            assertEquals(0, prefs.recapIgnoredCount)
            assertEquals(todayEpochDay, prefs.lastRecapNotifiedEpochDay)
            assertFalse(prefs.recapAutoStopped)

            // Simulate Week 2 (previous notification was 7 days ago, unanswered) -> ignored=1
            container.preferencesRepository.update {
                it.copy(lastRecapNotifiedEpochDay = todayEpochDay - 7L)
            }
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<WeeklyRecapWorker>(app).build().doWork(),
            )
            prefs = container.preferencesRepository.getSnapshot()
            assertEquals(1, prefs.recapIgnoredCount)
            assertFalse(prefs.recapAutoStopped)

            // Simulate Week 3 -> ignored=2
            container.preferencesRepository.update {
                it.copy(lastRecapNotifiedEpochDay = todayEpochDay - 7L)
            }
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<WeeklyRecapWorker>(app).build().doWork(),
            )
            prefs = container.preferencesRepository.getSnapshot()
            assertEquals(2, prefs.recapIgnoredCount)
            assertFalse(prefs.recapAutoStopped)

            // Simulate Week 4 -> 3rd consecutive ignore triggers auto-stop
            container.preferencesRepository.update {
                it.copy(lastRecapNotifiedEpochDay = todayEpochDay - 7L)
            }
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<WeeklyRecapWorker>(app).build().doWork(),
            )
            prefs = container.preferencesRepository.getSnapshot()
            assertEquals(3, prefs.recapIgnoredCount)
            assertTrue(prefs.recapAutoStopped)
            assertTrue(prefs.recapStoppedNoticePending)
            assertFalse(prefs.recapEnabled)
            assertNull(prefs.lastRecapNotifiedEpochDay)
        }

    @Test
    fun `dailyReminderWorker and endOfDayWorker escalate unanswered reminders and skip when recorded`() =
        runTest {
            val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
            val container = app.container
            val todayEpochDay = TimeBounds.todayEpochDay(container.clock)

            container.preferencesRepository.update {
                it.copy(
                    reminderEnabled = true,
                    reminderState = ReminderState(status = ReminderStatus.ACTIVE, consecutiveIgnored = 0),
                    reminderStoppedNoticePending = false,
                )
            }

            // No data today -> sends reminder & sets lastNotifiedEpochDay = today
            assertEquals(
                ListenableWorker.Result.success(),
                TestListenableWorkerBuilder<DailyReminderWorker>(app).build().doWork(),
            )
            var prefs = container.preferencesRepository.getSnapshot()
            assertEquals(todayEpochDay, prefs.reminderState.lastNotifiedEpochDay)

            // Simulate unanswered end-of-day check for yesterday (6 prior ignores -> 7th -> STOPPED)
            val yesterday = todayEpochDay - 1L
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

    @Test
    fun `noSpendReceiver marks today NO_SPEND and does not reactivate STOPPED reminder`() =
        runTest {
            val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
            val container = app.container
            val todayEpochDay = TimeBounds.todayEpochDay(container.clock)

            container.preferencesRepository.update {
                it.copy(
                    reminderEnabled = true,
                    reminderState = ReminderState(status = ReminderStatus.STOPPED, consecutiveIgnored = 7),
                )
            }

            val receiver = NoSpendReceiver()
            val intent = Intent(NoSpendReceiver.ACTION_MARK_NO_SPEND)
            receiver.onReceive(app, intent)

            // Wait for background IO coroutine spawned by NoSpendReceiver
            val deadline = System.currentTimeMillis() + 5_000L
            while (
                (
                    container.dayMarkRepository.get(todayEpochDay) == null ||
                        container.preferencesRepository
                            .getSnapshot()
                            .reminderState.consecutiveIgnored != 0
                ) &&
                System.currentTimeMillis() < deadline
            ) {
                shadowOf(android.os.Looper.getMainLooper()).idle()
                Thread.sleep(20L)
            }

            assertNotNull(container.dayMarkRepository.get(todayEpochDay))
            val prefs = container.preferencesRepository.getSnapshot()
            assertEquals(ReminderStatus.STOPPED, prefs.reminderState.status)
            assertEquals(0, prefs.reminderState.consecutiveIgnored)
        }
}
