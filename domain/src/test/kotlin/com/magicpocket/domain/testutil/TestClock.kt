package com.magicpocket.domain.testutil

import com.magicpocket.domain.time.AppClock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class TestClock(
    initialMillis: Long = DEFAULT_START_MILLIS,
    initialZoneId: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh"),
) : AppClock {
    private var currentMillis: Long = initialMillis
    private var currentZoneId: ZoneId = initialZoneId

    override fun nowMillis(): Long = currentMillis

    override fun zoneId(): ZoneId = currentZoneId

    fun setNowMillis(millis: Long) {
        currentMillis = millis
    }

    fun setLocalDateTime(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 12,
        minute: Int = 0,
        second: Int = 0,
    ) {
        currentMillis =
            LocalDateTime
                .of(year, month, day, hour, minute, second)
                .atZone(currentZoneId)
                .toInstant()
                .toEpochMilli()
    }

    fun setLocalDate(
        date: LocalDate,
        hour: Int = 12,
        minute: Int = 0,
    ) {
        currentMillis =
            date
                .atTime(hour, minute)
                .atZone(currentZoneId)
                .toInstant()
                .toEpochMilli()
    }

    fun advanceMillis(deltaMillis: Long) {
        currentMillis += deltaMillis
    }

    fun advanceDays(days: Long) {
        currentMillis += days * 86_400_000L
    }

    fun setZoneId(zoneId: ZoneId) {
        currentZoneId = zoneId
    }

    fun currentInstant(): Instant = Instant.ofEpochMilli(currentMillis)

    companion object {
        // 2026-03-16T10:00:00+07:00 (Monday)
        val DEFAULT_START_MILLIS: Long =
            LocalDateTime
                .of(2026, 3, 16, 10, 0, 0)
                .atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
                .toInstant()
                .toEpochMilli()
    }
}
