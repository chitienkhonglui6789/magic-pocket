package com.magicpocket.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.magicpocket.app.R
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
                .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = selectedDate == todayDate,
                onClick = { onSelectDate(todayDate) },
                label = { Text(stringResource(R.string.date_today)) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            )
        }
        item {
            FilterChip(
                selected = selectedDate == yesterday,
                onClick = { onSelectDate(yesterday) },
                label = { Text(stringResource(R.string.date_yesterday)) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            )
        }
        item {
            FilterChip(
                selected = selectedDate == dayBefore,
                onClick = { onSelectDate(dayBefore) },
                label = { Text(stringResource(R.string.date_day_before_yesterday)) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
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
            FilterChip(
                selected = isCustomDate,
                onClick = { showDatePicker = true },
                label = { Text(label) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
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
