package com.magicpocket.app.platform.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.app.R
import com.magicpocket.app.di.DogfoodIntents
import com.magicpocket.app.di.EntryLaunchSource
import com.magicpocket.domain.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class NotificationHelperTest {
    @Test
    fun `daily reminder uses reminder_daily channel single Ghi nhanh action and neutral deeplink`() {
        val app = ApplicationProvider.getApplicationContext<MagicPocketApplication>()
        val notifManager = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val shadowNotifManager = shadowOf(notifManager)
        val shadowApp = shadowOf(app)
        val helper = NotificationHelper(context = app)

        // 1) Denied permission -> zero notifications posted
        shadowApp.denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        helper.showDailyReminder(todayExpense = Money(230_000L), hideAmounts = false)
        assertEquals(0, shadowNotifManager.allNotifications.size)

        // 2) Granted permission + hideAmounts=true -> posted on reminder_daily, hides amounts, single neutral action
        shadowApp.grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        helper.showDailyReminder(todayExpense = Money(230_000L), hideAmounts = true)

        val posted = shadowNotifManager.allNotifications
        assertEquals(1, posted.size)
        val notif = posted.first()
        assertEquals(NotificationChannels.CHANNEL_REMINDER_DAILY, notif.channelId)

        val hiddenText =
            notif.extras
                .getCharSequence(Notification.EXTRA_TEXT)
                ?.toString()
                .orEmpty()
        assertFalse("Notification leaked amount: $hiddenText", hiddenText.contains("230k"))
        assertEquals(app.getString(R.string.notif_reminder_body_hidden), hiddenText)

        assertNotNull(notif.contentIntent)
        val shadowContentPending = shadowOf(notif.contentIntent)
        assertTrue((shadowContentPending.flags and PendingIntent.FLAG_IMMUTABLE) != 0)
        assertEquals("magicpocket://add", shadowContentPending.savedIntent.dataString)
        assertEquals(
            EntryLaunchSource.REMINDER.wireValue,
            shadowContentPending.savedIntent.getStringExtra(DogfoodIntents.EXTRA_ENTRY_SOURCE),
        )

        val actions = notif.actions.orEmpty()
        assertEquals(1, actions.size)
        assertEquals(app.getString(R.string.notif_reminder_action_quick_add), actions[0].title.toString())
        val shadowActionPending = shadowOf(actions[0].actionIntent)
        assertTrue((shadowActionPending.flags and PendingIntent.FLAG_IMMUTABLE) != 0)
        assertEquals("magicpocket://add", shadowActionPending.savedIntent.dataString)

        // 3) hideAmounts=false formats compact expense; cancel removes notification
        helper.showDailyReminder(todayExpense = Money(230_000L), hideAmounts = false)
        val visibleNotif = shadowNotifManager.allNotifications.first()
        val visibleText =
            visibleNotif.extras
                .getCharSequence(Notification.EXTRA_TEXT)
                ?.toString()
                .orEmpty()
        assertTrue("Expected compact 230k in '$visibleText'", visibleText.contains("230k"))

        helper.cancelDailyReminder()
        assertEquals(0, shadowNotifManager.allNotifications.size)
    }
}
