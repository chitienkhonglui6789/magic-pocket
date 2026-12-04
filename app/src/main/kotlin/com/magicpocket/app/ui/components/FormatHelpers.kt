package com.magicpocket.app.ui.components

import com.magicpocket.app.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object FormatHelpers {
    private val DAY_MONTH_FORMATTER = DateTimeFormatter.ofPattern("dd/MM")
    private val DAY_MONTH_YEAR_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm")

    fun formatRelativeDateUiText(
        epochDay: Long,
        todayEpochDay: Long,
    ): UiText {
        val diff = todayEpochDay - epochDay
        return when (diff) {
            0L -> {
                UiText.StringResource(R.string.date_today)
            }

            1L -> {
                UiText.StringResource(R.string.date_yesterday)
            }

            2L -> {
                UiText.StringResource(R.string.date_day_before_yesterday)
            }

            else -> {
                val date = LocalDate.ofEpochDay(epochDay)
                val today = LocalDate.ofEpochDay(todayEpochDay)
                UiText.DynamicString(formatDateOnly(date, today))
            }
        }
    }

    fun formatDateOnly(
        date: LocalDate,
        today: LocalDate,
    ): String =
        if (date.year == today.year) {
            DAY_MONTH_FORMATTER.format(date)
        } else {
            DAY_MONTH_YEAR_FORMATTER.format(date)
        }

    fun formatTime(
        epochMillis: Long,
        zoneId: ZoneId,
    ): String = TIME_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
}
