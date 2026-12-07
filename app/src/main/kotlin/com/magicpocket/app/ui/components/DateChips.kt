package com.magicpocket.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
import com.magicpocket.app.ui.theme.LocalSemanticColors
import com.magicpocket.app.ui.theme.PillShape
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateChipsRow(
    selectedDate: LocalDate,
    todayDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDatePicker by remember { mutableStateOf(false) }

    val yesterday = todayDate.minusDays(1)
    val dayBefore = todayDate.minusDays(2)

    LazyRow(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            DatePillChip(
                label = stringResource(R.string.date_today),
                isSelected = selectedDate == todayDate,
                onClick = { onSelectDate(todayDate) },
            )
        }
        item {
            DatePillChip(
                label = stringResource(R.string.date_yesterday),
                isSelected = selectedDate == yesterday,
                onClick = { onSelectDate(yesterday) },
            )
        }
        item {
            DatePillChip(
                label = stringResource(R.string.date_day_before_yesterday),
                isSelected = selectedDate == dayBefore,
                onClick = { onSelectDate(dayBefore) },
            )
        }
        item {
            val isCustomDate =
                selectedDate != todayDate &&
                    selectedDate != yesterday &&
                    selectedDate != dayBefore
            val label =
                if (isCustomDate) {
                    FormatHelpers
                        .formatRelativeDateUiText(
                            epochDay = selectedDate.toEpochDay(),
                            todayEpochDay = todayDate.toEpochDay(),
                        ).asString()
                } else {
                    stringResource(R.string.date_pick_other)
                }
            DatePillChip(
                label = label,
                isSelected = isCustomDate,
                onClick = { showDatePicker = true },
            )
        }
    }

    if (showDatePicker) {
        val maxUtcMillis =
            todayDate
                .plusDays(1)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        val initialUtcMillis =
            selectedDate
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()

        val pickerState =
            rememberDatePickerState(
                initialSelectedDateMillis = initialUtcMillis,
                selectableDates =
                    object : SelectableDates {
                        override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= maxUtcMillis
                    },
            )

        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked =
                                Instant
                                    .ofEpochMilli(millis)
                                    .atZone(ZoneOffset.UTC)
                                    .toLocalDate()
                            onSelectDate(picked)
                        }
                        showDatePicker = false
                    },
                ) {
                    Text(stringResource(R.string.date_picker_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.date_picker_cancel))
                }
            },
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                DatePicker(state = pickerState)
            }
        }
    }
}

@Composable
private fun DatePillChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    val semanticColors = LocalSemanticColors.current
    Surface(
        onClick = onClick,
        shape = PillShape,
        color =
            if (isSelected) {
                semanticColors.accentBlueTint
            } else {
                semanticColors.entryBackground
            },
        border =
            BorderStroke(
                width = 1.dp,
                color =
                    if (isSelected) {
                        semanticColors.accentBlueBorder
                    } else {
                        semanticColors.hairlineBorder
                    },
            ),
        modifier =
            Modifier
                .defaultMinSize(minHeight = 40.dp)
                .semantics { selected = isSelected },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color =
                    if (isSelected) {
                        semanticColors.accentBlue
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
            )
        }
    }
}
