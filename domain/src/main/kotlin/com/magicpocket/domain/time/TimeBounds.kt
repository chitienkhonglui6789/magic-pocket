package com.magicpocket.domain.time

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object TimeBounds {
    fun todayDate(clock: AppClock): LocalDate =
        Instant.ofEpochMilli(clock.nowMillis()).atZone(clock.zoneId()).toLocalDate()

    fun todayEpochDay(clock: AppClock): Long = todayDate(clock).toEpochDay()

    fun localDateOf(
        epochMillis: Long,
        zoneId: ZoneId,
    ): LocalDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()

    fun epochDayOf(
        epochMillis: Long,
        zoneId: ZoneId,
    ): Long = localDateOf(epochMillis, zoneId).toEpochDay()

    fun yearMonthOf(
        epochMillis: Long,
        zoneId: ZoneId,
    ): YearMonth = YearMonth.from(localDateOf(epochMillis, zoneId))

    fun dayRangeMillis(
        epochDay: Long,
        zoneId: ZoneId,
    ): Pair<Long, Long> {
        val date = LocalDate.ofEpochDay(epochDay)
        val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end =
            date
                .plusDays(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        return start to end
    }

    fun monthRangeMillis(
        yearMonth: YearMonth,
        zoneId: ZoneId,
    ): Pair<Long, Long> {
        val start =
            yearMonth
                .atDay(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        val end =
            yearMonth
                .plusMonths(1)
                .atDay(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        return start to end
    }

    fun weekRangeEpochDays(referenceDate: LocalDate): Pair<Long, Long> {
        val monday = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        return monday.toEpochDay() to sunday.toEpochDay()
    }

    fun weekRangeMillis(
        weekStartEpochDay: Long,
        weekEndEpochDay: Long,
        zoneId: ZoneId,
    ): Pair<Long, Long> {
        val start =
            LocalDate
                .ofEpochDay(weekStartEpochDay)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        val end =
            LocalDate
                .ofEpochDay(weekEndEpochDay)
                .plusDays(1)
                .atStartOfDay(zoneId)
                .toInstant()
                .toEpochMilli()
        return start to end
    }

    fun currentWeekMondayMillis(clock: AppClock): Long {
        val monday = todayDate(clock).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return monday.atStartOfDay(clock.zoneId()).toInstant().toEpochMilli()
    }

    fun occurredAtForDate(
        selectedDate: LocalDate,
        clock: AppClock,
    ): Long {
        val today = todayDate(clock)
        return if (selectedDate == today) {
            clock.nowMillis()
        } else {
            selectedDate
                .atTime(12, 0)
                .atZone(clock.zoneId())
                .toInstant()
                .toEpochMilli()
        }
    }
}
