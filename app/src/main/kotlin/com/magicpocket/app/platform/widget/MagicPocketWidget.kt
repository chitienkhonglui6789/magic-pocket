package com.magicpocket.app.platform.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.magicpocket.app.MagicPocketApplication
import com.magicpocket.app.MainActivity
import com.magicpocket.app.R
import com.magicpocket.app.di.DogfoodIntents
import com.magicpocket.app.di.EntryLaunchSource
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.MoneyFormatter
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.withContext

class MagicPocketWidget : GlanceAppWidget() {
    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val app = context.applicationContext as? MagicPocketApplication
        val widgetState =
            if (app != null) {
                val container = app.container
                withContext(container.ioDispatcher) {
                    val todayEpochDay = TimeBounds.todayDate(container.clock).toEpochDay()
                    val (todayStart, todayEnd) =
                        TimeBounds.dayRangeMillis(todayEpochDay, container.clock.zoneId())
                    val prefs = container.preferencesRepository.getSnapshot()
                    val todayTxns =
                        container.transactionRepository.getPeriodTransactions(
                            startMillis = todayStart,
                            endMillis = todayEnd,
                        )
                    val todayMark = container.dayMarkRepository.get(todayEpochDay)
                    val todayExpenseVnd =
                        todayTxns
                            .filter { it.type == TransactionType.EXPENSE }
                            .sumOf { it.amount.amountVnd }
                    WidgetSnapshot(
                        hasRecordedToday = todayTxns.isNotEmpty() || todayMark != null,
                        todayExpense = Money(todayExpenseVnd),
                        hideAmount = prefs.lockEnabled && prefs.hideAmountsInNotificationsWhenLocked,
                    )
                }
            } else {
                WidgetSnapshot(
                    hasRecordedToday = false,
                    todayExpense = Money.ZERO,
                    hideAmount = false,
                )
            }

        provideContent {
            GlanceTheme {
                WidgetContent(
                    context = context,
                    state = widgetState,
                )
            }
        }
    }

    @Composable
    private fun WidgetContent(
        context: Context,
        state: WidgetSnapshot,
    ) {
        val addExpenseIntent =
            Intent(
                Intent.ACTION_VIEW,
                "magicpocket://add?type=expense".toUri(),
                context,
                MainActivity::class.java,
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(DogfoodIntents.EXTRA_ENTRY_SOURCE, EntryLaunchSource.WIDGET.wireValue)
            }

        val statusText =
            when {
                !state.hasRecordedToday -> {
                    context.getString(R.string.widget_empty_today)
                }

                state.hideAmount -> {
                    context.getString(R.string.widget_today_recorded_hidden)
                }

                state.todayExpense.isPositive -> {
                    context.getString(
                        R.string.widget_today_spent_format,
                        MoneyFormatter.formatCompact(state.todayExpense),
                    )
                }

                else -> {
                    context.getString(R.string.widget_today_no_spend)
                }
            }

        val ctaText =
            if (state.hasRecordedToday) {
                context.getString(R.string.widget_plus_cta)
            } else {
                context.getString(R.string.widget_add_expense_cta)
            }

        val cdLabel = context.getString(R.string.widget_a11y_summary_format, statusText)

        Row(
            modifier =
                GlanceModifier
                    .fillMaxSize()
                    .background(GlanceTheme.colors.surface)
                    .cornerRadius(20.dp)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clickable(actionStartActivity(addExpenseIntent))
                    .semantics {
                        contentDescription = cdLabel
                    },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = statusText,
                modifier = GlanceModifier.defaultWeight(),
                style =
                    TextStyle(
                        color = GlanceTheme.colors.onSurface,
                        fontSize = 15.sp,
                        fontWeight = if (state.hasRecordedToday) FontWeight.Bold else FontWeight.Medium,
                    ),
                maxLines = 1,
            )

            Spacer(modifier = GlanceModifier.width(12.dp))

            Box(
                modifier =
                    GlanceModifier
                        .background(GlanceTheme.colors.primary)
                        .cornerRadius(18.dp)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ctaText,
                    style =
                        TextStyle(
                            color = GlanceTheme.colors.onPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                    maxLines = 1,
                )
            }
        }
    }

    private data class WidgetSnapshot(
        val hasRecordedToday: Boolean,
        val todayExpense: Money,
        val hideAmount: Boolean,
    )
}
