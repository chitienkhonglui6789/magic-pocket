package com.magicpocket.app.platform.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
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
                    val todayExpenseVnd =
                        todayTxns
                            .filter { it.type == TransactionType.EXPENSE }
                            .sumOf { it.amount.amountVnd }
                    WidgetSnapshot(
                        hasRecordedToday = todayTxns.isNotEmpty(),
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
            WidgetContent(
                context = context,
                state = widgetState,
            )
        }
    }

    @Composable
    private fun WidgetContent(
        context: Context,
        state: WidgetSnapshot,
    ) {
        val quickAddIntent =
            Intent(
                Intent.ACTION_VIEW,
                "magicpocket://add".toUri(),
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
                    context.getString(R.string.widget_today_recorded_summary)
                }
            }

        val ctaText = context.getString(R.string.widget_plus_cta)
        val cdLabel = context.getString(R.string.widget_a11y_summary_format, statusText)

        Box(
            modifier =
                GlanceModifier
                    .fillMaxSize()
                    .background(WidgetBorderColor)
                    .cornerRadius(16.dp)
                    .padding(1.dp)
                    .clickable(actionStartActivity(quickAddIntent))
                    .semantics {
                        contentDescription = cdLabel
                    },
        ) {
            Row(
                modifier =
                    GlanceModifier
                        .fillMaxSize()
                        .background(WidgetSurfaceColor)
                        .cornerRadius(15.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusText,
                    modifier = GlanceModifier.defaultWeight(),
                    style =
                        TextStyle(
                            color =
                                if (state.hasRecordedToday) {
                                    WidgetPrimaryTextColor
                                } else {
                                    WidgetSecondaryTextColor
                                },
                            fontSize = 15.sp,
                            fontWeight = if (state.hasRecordedToday) FontWeight.Bold else FontWeight.Medium,
                        ),
                    maxLines = 1,
                )

                Spacer(modifier = GlanceModifier.width(12.dp))

                Box(
                    modifier =
                        GlanceModifier
                            .background(WidgetCtaBgColor)
                            .cornerRadius(16.dp)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = ctaText,
                        style =
                            TextStyle(
                                color = WidgetCtaTextColor,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        maxLines = 1,
                    )
                }
            }
        }
    }

    private data class WidgetSnapshot(
        val hasRecordedToday: Boolean,
        val todayExpense: Money,
        val hideAmount: Boolean,
    )

    private companion object {
        val WidgetSurfaceColor =
            ColorProvider(
                day = Color(0xFFFFFFFF),
                night = Color(0xFF121418),
            )
        val WidgetBorderColor =
            ColorProvider(
                day = Color(0xFFE5E7EB),
                night = Color(0xFF2B303B),
            )
        val WidgetPrimaryTextColor =
            ColorProvider(
                day = Color(0xFF111827),
                night = Color(0xFFF3F4F6),
            )
        val WidgetSecondaryTextColor =
            ColorProvider(
                day = Color(0xFF6B7280),
                night = Color(0xFF9CA3AF),
            )
        val WidgetCtaBgColor =
            ColorProvider(
                day = Color(0xFF171717),
                night = Color(0xFFF3F4F6),
            )
        val WidgetCtaTextColor =
            ColorProvider(
                day = Color(0xFFFFFFFF),
                night = Color(0xFF111827),
            )
    }
}
