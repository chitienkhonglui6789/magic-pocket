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
import com.magicpocket.app.di.BudgetAlertNotifier
import com.magicpocket.app.di.DogfoodIntents
import com.magicpocket.app.di.EntryLaunchSource
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.WeeklyRecap
import com.magicpocket.domain.parser.MoneyFormatter
import com.magicpocket.domain.repository.PreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotificationHelper(
    private val context: Context,
    private val preferencesRepository: PreferencesRepository,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BudgetAlertNotifier {
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    override fun notifyBudgetThreshold(
        thresholdPercent: Int,
        spent: Money,
        budget: Money,
    ) {
        scope.launch {
            val prefs = preferencesRepository.getSnapshot()
            if (!prefs.budgetAlertEnabled) return@launch
            val hideAmounts = prefs.lockEnabled && prefs.hideAmountsInNotificationsWhenLocked
            showBudgetThreshold(
                thresholdPercent = thresholdPercent,
                spent = spent,
                budget = budget,
                hideAmounts = hideAmounts,
            )
        }
    }

    fun showBudgetThreshold(
        thresholdPercent: Int,
        spent: Money,
        budget: Money,
        hideAmounts: Boolean,
    ) {
        if (!hasNotificationPermission(context)) return
        NotificationChannels.ensureCreated(context)

        val title =
            if (thresholdPercent >= 100) {
                context.getString(R.string.notif_budget_100_title)
            } else {
                context.getString(R.string.notif_budget_80_title)
            }

        val body =
            if (hideAmounts) {
                context.getString(R.string.notif_budget_body_hidden_format, thresholdPercent)
            } else {
                context.getString(
                    R.string.notif_budget_body_format,
                    MoneyFormatter.formatCompact(spent),
                    MoneyFormatter.formatCompact(budget),
                )
            }

        val openIntent =
            deeplinkPendingIntent(
                uri = "magicpocket://overview",
                requestCode = REQUEST_CODE_BUDGET_OPEN,
            )

        val notification =
            NotificationCompat
                .Builder(context, NotificationChannels.CHANNEL_BUDGET_ALERT)
                .setSmallIcon(R.drawable.ic_cat_payments)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .build()

        notifySafely(NotificationChannels.NOTIF_ID_BUDGET_ALERT, notification)
    }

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
                uri = "magicpocket://add?type=expense",
                requestCode = REQUEST_CODE_REMINDER_QUICK_ADD,
                launchSource = EntryLaunchSource.REMINDER,
            )

        val noSpendBroadcast =
            Intent(context, NoSpendReceiver::class.java).apply {
                setPackage(context.packageName)
                action = NoSpendReceiver.ACTION_MARK_NO_SPEND
            }
        val noSpendPendingIntent =
            PendingIntent.getBroadcast(
                context,
                REQUEST_CODE_NO_SPEND,
                noSpendBroadcast,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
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
                ).addAction(
                    R.drawable.ic_no_spend,
                    context.getString(R.string.notif_reminder_action_no_spend),
                    noSpendPendingIntent,
                ).setAutoCancel(true)
                .build()

        notifySafely(NotificationChannels.NOTIF_ID_DAILY_REMINDER, notification)
    }

    fun showWeeklyRecap(
        recap: WeeklyRecap,
        hideAmounts: Boolean,
    ) {
        if (!hasNotificationPermission(context)) return
        NotificationChannels.ensureCreated(context)

        val body =
            when {
                hideAmounts -> {
                    context.getString(
                        R.string.notif_recap_body_hidden_format,
                        recap.recordedDaysCount,
                    )
                }

                recap.changePercent != null -> {
                    val pct = recap.changePercent ?: 0
                    val pctLabel =
                        when {
                            pct > 0 -> context.getString(R.string.percent_increase_format, pct)
                            pct < 0 -> context.getString(R.string.percent_decrease_format, kotlin.math.abs(pct))
                            else -> context.getString(R.string.percent_zero)
                        }
                    context.getString(
                        R.string.notif_recap_body_format,
                        MoneyFormatter.formatCompact(recap.weekExpense),
                        pctLabel,
                        recap.recordedDaysCount,
                    )
                }

                else -> {
                    context.getString(
                        R.string.notif_recap_body_no_prev_format,
                        MoneyFormatter.formatCompact(recap.weekExpense),
                        recap.recordedDaysCount,
                    )
                }
            }

        val openRecapIntent =
            deeplinkPendingIntent(
                uri = "magicpocket://recap",
                requestCode = REQUEST_CODE_RECAP_OPEN,
            )

        val notification =
            NotificationCompat
                .Builder(context, NotificationChannels.CHANNEL_RECAP_WEEKLY)
                .setSmallIcon(R.drawable.ic_nav_overview)
                .setContentTitle(context.getString(R.string.notif_recap_title))
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(openRecapIntent)
                .setAutoCancel(true)
                .build()

        notifySafely(NotificationChannels.NOTIF_ID_WEEKLY_RECAP, notification)
    }

    fun cancelDailyReminder() {
        NotificationManagerCompat.from(context).cancel(NotificationChannels.NOTIF_ID_DAILY_REMINDER)
    }

    fun cancelWeeklyRecap() {
        NotificationManagerCompat.from(context).cancel(NotificationChannels.NOTIF_ID_WEEKLY_RECAP)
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
        private const val REQUEST_CODE_NO_SPEND = 2002
        private const val REQUEST_CODE_RECAP_OPEN = 2003
        private const val REQUEST_CODE_BUDGET_OPEN = 2004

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
