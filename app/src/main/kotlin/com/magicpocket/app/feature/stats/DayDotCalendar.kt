package com.magicpocket.app.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.LocalSemanticColors
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayDotCalendar(
    yearMonth: YearMonth,
    recordedEpochDays: Set<Long>,
    todayEpochDay: Long,
    onTapEmptyDay: (Long) -> Unit,
    onTapRecordedDay: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticColors.current
    val daysInMonth = yearMonth.lengthOfMonth()
    val firstDayOfWeekIndex = yearMonth.atDay(1).dayOfWeek.value - 1 // 0 = Monday .. 6 = Sunday
    val todayDate = LocalDate.ofEpochDay(todayEpochDay)
    val currentMonth = YearMonth.from(todayDate)

    val denominatorDays =
        when {
            yearMonth == currentMonth -> todayDate.dayOfMonth
            yearMonth < currentMonth -> daysInMonth
            else -> 0
        }
    val monthStartEpoch = yearMonth.atDay(1).toEpochDay()
    val monthEndEpoch =
        if (yearMonth == currentMonth) {
            todayEpochDay
        } else {
            yearMonth.atEndOfMonth().toEpochDay()
        }
    val recordedCount =
        if (denominatorDays > 0) {
            recordedEpochDays.count { it in monthStartEpoch..monthEndEpoch }
        } else {
            0
        }

    val dayHeaders =
        listOf(
            stringResource(R.string.cal_dow_mon),
            stringResource(R.string.cal_dow_tue),
            stringResource(R.string.cal_dow_wed),
            stringResource(R.string.cal_dow_thu),
            stringResource(R.string.cal_dow_fri),
            stringResource(R.string.cal_dow_sat),
            stringResource(R.string.cal_dow_sun),
        )

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.stats_calendar_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text =
                        stringResource(
                            R.string.stats_calendar_summary_format,
                            recordedCount,
                            denominatorDays.coerceAtLeast(1),
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                dayHeaders.forEach { label ->
                    Text(
                        text = label,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            val totalCells = firstDayOfWeekIndex + daysInMonth
            val rows = (totalCells + 6) / 7

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (rowIndex in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        for (colIndex in 0 until 7) {
                            val cellIndex = rowIndex * 7 + colIndex
                            val dayOfMonth = cellIndex - firstDayOfWeekIndex + 1
                            if (dayOfMonth in 1..daysInMonth) {
                                val date = yearMonth.atDay(dayOfMonth)
                                val epochDay = date.toEpochDay()
                                val isFuture = epochDay > todayEpochDay
                                val isRecorded = epochDay in recordedEpochDays
                                val isToday = epochDay == todayEpochDay
                                val cdText =
                                    when {
                                        isFuture -> {
                                            stringResource(
                                                R.string.cd_calendar_day_future_format,
                                                dayOfMonth,
                                                yearMonth.monthValue,
                                            )
                                        }

                                        isToday && isRecorded -> {
                                            stringResource(
                                                R.string.cd_calendar_day_today_recorded_format,
                                                dayOfMonth,
                                                yearMonth.monthValue,
                                            )
                                        }

                                        isToday -> {
                                            stringResource(
                                                R.string.cd_calendar_day_today_empty_format,
                                                dayOfMonth,
                                                yearMonth.monthValue,
                                            )
                                        }

                                        isRecorded -> {
                                            stringResource(
                                                R.string.cd_calendar_day_recorded_format,
                                                dayOfMonth,
                                                yearMonth.monthValue,
                                            )
                                        }

                                        else -> {
                                            stringResource(
                                                R.string.cd_calendar_day_empty_format,
                                                dayOfMonth,
                                                yearMonth.monthValue,
                                            )
                                        }
                                    }

                                val cellModifier =
                                    Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .then(
                                            if (isToday) {
                                                Modifier.background(
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ).then(
                                            if (!isFuture) {
                                                Modifier
                                                    .clickable(role = Role.Button) {
                                                        if (isRecorded) {
                                                            onTapRecordedDay(epochDay)
                                                        } else {
                                                            onTapEmptyDay(epochDay)
                                                        }
                                                    }.semantics {
                                                        role = Role.Button
                                                        contentDescription = cdText
                                                    }
                                            } else {
                                                Modifier.clearAndSetSemantics {
                                                    contentDescription = cdText
                                                }
                                            },
                                        )

                                Box(
                                    modifier = cellModifier,
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Text(
                                            text = dayOfMonth.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                            color =
                                                when {
                                                    isFuture -> {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                                    }

                                                    isToday -> {
                                                        MaterialTheme.colorScheme.primary
                                                    }

                                                    else -> {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                },
                                        )
                                        Box(
                                            modifier =
                                                Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .then(
                                                        when {
                                                            isFuture -> {
                                                                Modifier.background(
                                                                    MaterialTheme.colorScheme.outlineVariant.copy(
                                                                        alpha = 0.25f,
                                                                    ),
                                                                )
                                                            }

                                                            isRecorded -> {
                                                                Modifier.background(semanticColors.noSpend)
                                                            }

                                                            else -> {
                                                                Modifier.border(
                                                                    width = 1.5.dp,
                                                                    color = MaterialTheme.colorScheme.outline,
                                                                    shape = CircleShape,
                                                                )
                                                            }
                                                        },
                                                    ),
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier =
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(semanticColors.noSpend),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.stats_calendar_legend_recorded),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier =
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.stats_calendar_legend_empty),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
