package com.magicpocket.app.dogfood

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.app.di.EntryLaunchSource
import com.magicpocket.app.di.NoOpDogfoodTelemetryHook
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.FakeAppDayMarkRepository
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.FakeAppTransactionRepository
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DebugDogfoodTrackerTest {
    private lateinit var context: Context
    private lateinit var clock: AppTestClock
    private lateinit var txnRepo: FakeAppTransactionRepository
    private lateinit var dayMarkRepo: FakeAppDayMarkRepository
    private lateinit var prefsRepo: FakeAppPreferencesRepository
    private var fakeUptimeMs = 10_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        clock = AppTestClock()
        clock.setLocalDateTime(2026, 3, 15, 20, 0)
        txnRepo = FakeAppTransactionRepository()
        dayMarkRepo = FakeAppDayMarkRepository()
        prefsRepo = FakeAppPreferencesRepository(AppPreferences(installedAtMillis = clock.nowMillis() - 86_400_000L))
        fakeUptimeMs = 10_000L
    }

    @Test
    fun `noop hook is disabled and returns null snapshot for release builds`() =
        runTest {
            assertFalse(NoOpDogfoodTelemetryHook.isAvailable)
            assertNull(NoOpDogfoodTelemetryHook.loadSnapshot())
        }

    @Test
    fun `debug tracker computes all seven Section 16_1 metrics locally and resets cleanly`() =
        runTest {
            val tracker =
                DebugDogfoodTracker(
                    context = context,
                    transactionRepository = txnRepo,
                    dayMarkRepository = dayMarkRepo,
                    preferencesRepository = prefsRepo,
                    clock = clock,
                    ioDispatcher = UnconfinedTestDispatcher(),
                    uptimeProvider = { fakeUptimeMs },
                )
            tracker.resetCounters()
            assertTrue(tracker.isAvailable)

            val now = clock.nowMillis()
            val yesterday = now - 86_400_000L
            txnRepo.seed(
                listOf(
                    Transaction(
                        1L,
                        TransactionType.EXPENSE,
                        Money(30_000L),
                        1L,
                        1L,
                        null,
                        "phở",
                        yesterday,
                        yesterday,
                        yesterday,
                    ),
                    Transaction(2L, TransactionType.EXPENSE, Money(25_000L), null, 1L, null, "cf", now, now, now),
                ),
            )
            val todayEpochDay = TimeBounds.todayEpochDay(clock)
            dayMarkRepo.setNoSpend(todayEpochDay, now)

            // App launch -> save in 2500ms
            tracker.setActiveLaunchSource(EntryLaunchSource.APP)
            tracker.onEntryScreenOpened()
            fakeUptimeMs += 2_500L
            tracker.onTransactionSaved(isEdit = false, originalCreatedAtMillis = null)

            // Widget launch -> save in 1500ms
            tracker.setActiveLaunchSource(EntryLaunchSource.WIDGET)
            tracker.onEntryScreenOpened()
            fakeUptimeMs += 1_500L
            tracker.onTransactionSaved(isEdit = false, originalCreatedAtMillis = null)

            // Shortcut launch -> save in 3500ms
            tracker.setActiveLaunchSource(EntryLaunchSource.SHORTCUT)
            tracker.onEntryScreenOpened()
            fakeUptimeMs += 3_500L
            tracker.onTransactionSaved(isEdit = false, originalCreatedAtMillis = null)

            // Edit within 1 minute of creation + 1 undo
            tracker.onTransactionSaved(isEdit = true, originalCreatedAtMillis = now - 30_000L)
            // Edit after 1 minute should not increment editedWithinOneMinuteCount
            tracker.onTransactionSaved(isEdit = true, originalCreatedAtMillis = now - 120_000L)
            tracker.onUndoPerformed()

            val snap = tracker.loadSnapshot()
            assertEquals(2, snap.recordedDaysCount)
            assertEquals(2, snap.totalDaysObserved)
            assertEquals(100, snap.recordedDaysPercent)
            assertEquals("1.0", snap.averageTxnsPerDay)
            assertEquals(1, snap.uncategorizedCount)
            assertEquals(2, snap.totalCategorizableCount)
            assertEquals(50, snap.uncategorizedPercent)
            assertEquals(3, snap.totalSavedCount)
            assertEquals(1, snap.editedWithinOneMinuteCount)
            assertEquals(33, snap.editedWithinOneMinutePercent)
            assertEquals(1, snap.undoCount)
            assertEquals(1, snap.appSourceCount)
            assertEquals(1, snap.widgetSourceCount)
            assertEquals(1, snap.shortcutSourceCount)
            assertEquals(0, snap.tileSourceCount)
            assertEquals(0, snap.reminderSourceCount)
            assertEquals(2_500L, snap.medianOpenToSaveMs)
            assertEquals(2_500L, snap.averageOpenToSaveMs)

            tracker.resetCounters()
            val afterReset = tracker.loadSnapshot()
            assertEquals(0, afterReset.totalSavedCount)
            assertEquals(0, afterReset.undoCount)
            assertNull(afterReset.medianOpenToSaveMs)
        }
}
