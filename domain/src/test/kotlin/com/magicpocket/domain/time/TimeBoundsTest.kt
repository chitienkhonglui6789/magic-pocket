package com.magicpocket.domain.time

import com.magicpocket.domain.testutil.TestClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class TimeBoundsTest {
    private val hcmZone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val utcZone = ZoneId.of("UTC")

    @Test
    fun `monthRangeMillis respects 23_59_59 boundary in Asia_Ho_Chi_Minh`() {
        val (start, end) = TimeBounds.monthRangeMillis(YearMonth.of(2026, 3), hcmZone)
        val lastSecondMarch =
            LocalDateTime
                .of(2026, 3, 31, 23, 59, 59)
                .atZone(hcmZone)
                .toInstant()
                .toEpochMilli()
        val firstMillisApril =
            LocalDateTime
                .of(2026, 4, 1, 0, 0, 0)
                .atZone(hcmZone)
                .toInstant()
                .toEpochMilli()

        assertTrue(lastSecondMarch in start until end)
        assertFalse(firstMillisApril in start until end)
        assertEquals(firstMillisApril, end)
        assertEquals(YearMonth.of(2026, 3), TimeBounds.yearMonthOf(lastSecondMarch, hcmZone))
        assertEquals(YearMonth.of(2026, 4), TimeBounds.yearMonthOf(firstMillisApril, hcmZone))
    }

    @Test
    fun `leap year feb 29 boundary is handled properly`() {
        val (start2024, end2024) = TimeBounds.monthRangeMillis(YearMonth.of(2024, 2), hcmZone)
        val feb29 =
            LocalDateTime
                .of(2024, 2, 29, 23, 59, 59)
                .atZone(hcmZone)
                .toInstant()
                .toEpochMilli()
        val mar1 =
            LocalDateTime
                .of(2024, 3, 1, 0, 0, 0)
                .atZone(hcmZone)
                .toInstant()
                .toEpochMilli()

        assertTrue(feb29 in start2024 until end2024)
        assertEquals(mar1, end2024)
        assertEquals(29L * 86_400_000L, end2024 - start2024)

        val (start2026, end2026) = TimeBounds.monthRangeMillis(YearMonth.of(2026, 2), hcmZone)
        assertEquals(28L * 86_400_000L, end2026 - start2026)
    }

    @Test
    fun `weekRangeEpochDays always spans Monday through Sunday inclusive`() {
        // Wednesday 2026-03-18
        val wed = LocalDate.of(2026, 3, 18)
        val (monEpoch, sunEpoch) = TimeBounds.weekRangeEpochDays(wed)
        assertEquals(LocalDate.of(2026, 3, 16).toEpochDay(), monEpoch)
        assertEquals(LocalDate.of(2026, 3, 22).toEpochDay(), sunEpoch)
        assertEquals(DayOfWeek.MONDAY, LocalDate.ofEpochDay(monEpoch).dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, LocalDate.ofEpochDay(sunEpoch).dayOfWeek)

        // Monday & Sunday map to the exact same week
        assertEquals(monEpoch to sunEpoch, TimeBounds.weekRangeEpochDays(LocalDate.of(2026, 3, 16)))
        assertEquals(monEpoch to sunEpoch, TimeBounds.weekRangeEpochDays(LocalDate.of(2026, 3, 22)))
    }

    @Test
    fun `timezone switch recalculates today dayRange and occurredAt`() {
        // 2026-04-01 01:00:00+07:00 == 2026-03-31 18:00:00Z
        val instantMillis =
            LocalDateTime
                .of(2026, 4, 1, 1, 0, 0)
                .atZone(hcmZone)
                .toInstant()
                .toEpochMilli()
        val clock = TestClock(initialMillis = instantMillis, initialZoneId = hcmZone)

        assertEquals(LocalDate.of(2026, 4, 1), TimeBounds.todayDate(clock))
        assertEquals(LocalDate.of(2026, 4, 1).toEpochDay(), TimeBounds.todayEpochDay(clock))
        assertEquals(instantMillis, TimeBounds.occurredAtForDate(LocalDate.of(2026, 4, 1), clock))

        // Past date defaults to 12:00 local time
        val pastAtNoonHcm =
            LocalDateTime
                .of(2026, 3, 31, 12, 0, 0)
                .atZone(hcmZone)
                .toInstant()
                .toEpochMilli()
        assertEquals(pastAtNoonHcm, TimeBounds.occurredAtForDate(LocalDate.of(2026, 3, 31), clock))

        // Switch timezone to UTC on the exact same instant
        clock.setZoneId(utcZone)
        assertEquals(LocalDate.of(2026, 3, 31), TimeBounds.todayDate(clock))
        assertEquals(LocalDate.of(2026, 3, 31).toEpochDay(), TimeBounds.todayEpochDay(clock))
        assertEquals(instantMillis, TimeBounds.occurredAtForDate(LocalDate.of(2026, 3, 31), clock))

        val (dayStartUtc, dayEndUtc) = TimeBounds.dayRangeMillis(TimeBounds.todayEpochDay(clock), utcZone)
        assertTrue(instantMillis in dayStartUtc until dayEndUtc)
    }
}
