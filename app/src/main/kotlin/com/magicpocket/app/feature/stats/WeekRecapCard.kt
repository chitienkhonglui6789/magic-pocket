package com.magicpocket.app.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.domain.model.Insight
import com.magicpocket.domain.model.WeeklyAction
import com.magicpocket.domain.model.WeeklyRecap
import com.magicpocket.domain.parser.MoneyFormatter
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

private val RECAP_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekRecapCard(
    recap: WeeklyRecap,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onActionCategorize: () -> Unit,
    onActionReconcile: () -> Unit,
    onActionBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val startStr = RECAP_DATE_FORMATTER.format(LocalDate.ofEpochDay(recap.weekStartEpochDay))
    val endStr = RECAP_DATE_FORMATTER.format(LocalDate.ofEpochDay(recap.weekEndEpochDay))

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
            ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.recap_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.recap_period_format, startStr, endStr),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(
                    onClick = onToggleExpanded,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(
                        if (expanded) {
                            stringResource(R.string.recap_toggle_collapse)
                        } else {
                            stringResource(R.string.recap_toggle_expand)
                        },
                    )
                }
            }

            if (recap.recordedDaysCount == 0 && recap.weekExpense.isZero) {
                Text(
                    text = stringResource(R.string.recap_empty_week),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val summaryLine =
                    if (recap.changePercent != null) {
                        val pct = recap.changePercent ?: 0
                        val pctText =
                            when {
                                pct > 0 -> stringResource(R.string.percent_increase_format, pct)
                                pct < 0 -> stringResource(R.string.percent_decrease_format, abs(pct))
                                else -> stringResource(R.string.percent_zero)
                            }
                        stringResource(
                            R.string.recap_summary_line_format,
                            MoneyFormatter.formatCompact(recap.weekExpense),
                            pctText,
                            recap.recordedDaysCount,
                        )
                    } else {
                        stringResource(
                            R.string.recap_summary_no_prev_format,
                            MoneyFormatter.formatCompact(recap.weekExpense),
                            recap.recordedDaysCount,
                        )
                    }
                Text(
                    text = summaryLine,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }

            if (expanded) {
                recap.topInsight?.let { insight ->
                    Text(
                        text = formatInsightText(insight),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                recap.recommendedAction?.let { action ->
                    val (label, onClick) =
                        when (action) {
                            is WeeklyAction.Categorize -> {
                                stringResource(
                                    R.string.recap_action_categorize_format,
                                    action.count,
                                ) to onActionCategorize
                            }

                            is WeeklyAction.ReconcileBalance -> {
                                stringResource(
                                    R.string.recap_action_reconcile_format,
                                    action.pocketName,
                                ) to onActionReconcile
                            }

                            is WeeklyAction.BackupData -> {
                                stringResource(
                                    R.string.recap_action_backup_format,
                                    action.newTransactionCount,
                                ) to onActionBackup
                            }
                        }

                    FilledTonalButton(
                        onClick = onClick,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(label)
                    }
                }
            }
        }
    }
}

@Composable
fun formatInsightText(insight: Insight): String =
    when (insight) {
        is Insight.CategorySpike -> {
            stringResource(
                R.string.insight_category_spike_format,
                insight.categoryName,
                MoneyFormatter.formatCompact(insight.currentMonthTotal),
                MoneyFormatter.formatCompact(insight.deltaFromPrevMonth),
            )
        }

        is Insight.WeekdayPattern -> {
            val weekdayName =
                when (insight.dayOfWeekValue) {
                    1 -> stringResource(R.string.weekday_monday)
                    2 -> stringResource(R.string.weekday_tuesday)
                    3 -> stringResource(R.string.weekday_wednesday)
                    4 -> stringResource(R.string.weekday_thursday)
                    5 -> stringResource(R.string.weekday_friday)
                    6 -> stringResource(R.string.weekday_saturday)
                    else -> stringResource(R.string.weekday_sunday)
                }
            stringResource(R.string.insight_weekday_pattern_format, weekdayName)
        }

        is Insight.UncategorizedBacklog -> {
            stringResource(R.string.insight_uncategorized_backlog_format, insight.count)
        }
    }
