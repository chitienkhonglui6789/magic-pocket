package com.magicpocket.app.platform.notification

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.magicpocket.app.MainActivity
import com.magicpocket.app.R
import com.magicpocket.app.di.DogfoodIntents
import com.magicpocket.app.di.EntryLaunchSource
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.parser.MoneyFormatter

class NotificationHelper(
    private val context: Context,
) {
    fun showDailyReminder(
        todayExpense: Money,
        hideAmounts: Boolean,
    ) {
        if (!hasNotificationPermission(context)) return
        NotificationChannels.ensureCreated(context)

        val body =
            when {
                hideAmounts -> {
                    context.getString(R.string.notif_reminder_body_hidden)
                }

                todayExpense.isPositive -> {
                    context.getString(
                        R.string.notif_reminder_body_with_amount_format,
                        MoneyFormatter.formatCompact(todayExpense),
                    )
                }

                else -> {
                    context.getString(R.string.notif_reminder_body_empty)
                }
            }

        val quickAddIntent =
            deeplinkPendingIntent(
                uri = "magicpocket://add",
                requestCode = REQUEST_CODE_REMINDER_QUICK_ADD,
                launchSource = EntryLaunchSource.REMINDER,
            )

        val notification =
            NotificationCompat
                .Builder(context, NotificationChannels.CHANNEL_REMINDER_DAILY)
                .setSmallIcon(R.drawable.ic_nav_entry)
                .setContentTitle(context.getString(R.string.notif_reminder_title))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(quickAddIntent)
                .addAction(
                    R.drawable.ic_add,
                    context.getString(R.string.notif_reminder_action_quick_add),
                    quickAddIntent,
                ).setAutoCancel(true)
                .build()

        notifySafely(NotificationChannels.NOTIF_ID_DAILY_REMINDER, notification)
    }

    fun cancelDailyReminder() {
        NotificationManagerCompat.from(context).cancel(NotificationChannels.NOTIF_ID_DAILY_REMINDER)
    }

    private fun deeplinkPendingIntent(
        uri: String,
        requestCode: Int,
        launchSource: EntryLaunchSource? = null,
    ): PendingIntent {
        val intent =
            Intent(Intent.ACTION_VIEW, uri.toUri(), context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                if (launchSource != null) {
                    putExtra(DogfoodIntents.EXTRA_ENTRY_SOURCE, launchSource.wireValue)
                }
            }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun notifySafely(
        notificationId: Int,
        notification: android.app.Notification,
    ) {
        if (!hasNotificationPermission(context)) return
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Permission revoked between check and notify
        }
    }

    companion object {
        private const val REQUEST_CODE_REMINDER_QUICK_ADD = 2001

        fun hasNotificationPermission(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
    }
}
