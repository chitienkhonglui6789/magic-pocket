package com.magicpocket.app.platform.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.WeeklyRecap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class NotificationHelperTest {
    @Test
    fun `notifications require POST_NOTIFICATIONS permission use FLAG_IMMUTABLE and hide amounts when locked`() {
        val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
        val notifManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = shadowOf(notifManager)
        val shadowApp = shadowOf(app)
        val helper =
            NotificationHelper(
                context = app,
                preferencesRepository = app.container.preferencesRepository,
                ioDispatcher = UnconfinedTestDispatcher(),
            )

        // 1) Denied permission -> zero notifications posted
        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        helper.showDailyReminder(todayExpense = Money(230_000L), hideAmounts = false)
        assertEquals(0, shadowNotifManager.allNotifications.size)

        // 2) Granted permission + hideAmounts=true -> posted, no amounts leaked, FLAG_IMMUTABLE on intents
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        helper.showDailyReminder(todayExpense = Money(230_000L), hideAmounts = true)
        helper.showBudgetThreshold(thresholdPercent = 80, spent = Money(4_000_000L), budget = Money(5_000_000L), true)
        helper.showWeeklyRecap(
            recap =
                WeeklyRecap(
                    weekStartEpochDay = 20_500L,
                    weekEndEpochDay = 20_506L,
                    weekExpense = Money(1_800_000L),
                    previousWeekExpense = Money(2_000_000L),
                    changePercent = -10,
                    recordedDaysCount = 6,
                    uncategorizedCount = 0,
                    topInsight = null,
                    recommendedAction = null,
                ),
            hideAmounts = true,
        )

        val posted = shadowNotifManager.allNotifications
        assertEquals(3, posted.size)
        for (notif in posted) {
            val text =
                notif.extras
                    .getCharSequence(Notification.EXTRA_TEXT)
                    ?.toString()
                    .orEmpty()
            assertFalse("Notification leaked amount: $text", text.contains("230k") || text.contains("1,8tr"))
            assertNotNull(notif.contentIntent)
            assertTrue(
                "Expected FLAG_IMMUTABLE on contentIntent",
                (shadowOf(notif.contentIntent).flags and PendingIntent.FLAG_IMMUTABLE) != 0,
            )
            notif.actions?.forEach { action ->
                assertTrue(
                    "Expected FLAG_IMMUTABLE on actionIntent",
                    (shadowOf(action.actionIntent).flags and PendingIntent.FLAG_IMMUTABLE) != 0,
                )
            }
        }
    }

    @Test
    fun `notifyBudgetThreshold skips notification when budgetAlertEnabled is false`() =
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
            val notifManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val shadowNotifManager = shadowOf(notifManager)
            val shadowApp = shadowOf(app)
            shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            notifManager.cancelAll()

            app.container.preferencesRepository.update {
                it.copy(budgetAlertEnabled = false)
            }

            val helper =
                NotificationHelper(
                    context = app,
                    preferencesRepository = app.container.preferencesRepository,
                    ioDispatcher = UnconfinedTestDispatcher(),
                )
            helper.notifyBudgetThreshold(
                thresholdPercent = 80,
                spent = Money(4_000_000L),
                budget = Money(5_000_000L),
            )

            assertEquals(0, shadowNotifManager.allNotifications.size)
        }
}
