package com.magicpocket.app.platform.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.magicpocket.app.R

object NotificationChannels {
    const val CHANNEL_REMINDER_DAILY = "reminder_daily"
    const val CHANNEL_RECAP_WEEKLY = "recap_weekly"
    const val CHANNEL_BUDGET_ALERT = "budget_alert"

    const val NOTIF_ID_DAILY_REMINDER = 1001
    const val NOTIF_ID_WEEKLY_RECAP = 1002
    const val NOTIF_ID_BUDGET_ALERT = 1003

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

        val recapChannel =
            NotificationChannel(
                CHANNEL_RECAP_WEEKLY,
                context.getString(R.string.notif_channel_recap_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_recap_desc)
            }

        val budgetChannel =
            NotificationChannel(
                CHANNEL_BUDGET_ALERT,
                context.getString(R.string.notif_channel_budget_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notif_channel_budget_desc)
            }

        manager.createNotificationChannels(listOf(reminderChannel, recapChannel, budgetChannel))
    }
}
