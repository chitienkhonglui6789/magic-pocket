package com.magicpocket.app.platform.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.magicpocket.app.R

object NotificationChannels {
    const val CHANNEL_REMINDER_DAILY = "reminder_daily"
    const val NOTIF_ID_DAILY_REMINDER = 1001

    fun ensureCreated(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val reminderChannel =
            NotificationChannel(
                CHANNEL_REMINDER_DAILY,
                context.getString(R.string.notif_channel_reminder_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_reminder_desc)
            }

        manager.createNotificationChannel(reminderChannel)
    }
}
