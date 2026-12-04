package com.magicpocket.data.testutil

import com.magicpocket.domain.time.AppClock
import java.time.LocalDateTime
import java.time.ZoneId

class DataTestClock(
    initialMillis: Long = DEFAULT_MILLIS,
    initialZoneId: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh"),
) : AppClock {
    private var currentMillis: Long = initialMillis
    private var currentZoneId: ZoneId = initialZoneId

    override fun nowMillis(): Long = currentMillis

    override fun zoneId(): ZoneId = currentZoneId

    fun setNowMillis(millis: Long) {
        currentMillis = millis
    }

    fun setZoneId(zoneId: ZoneId) {
        currentZoneId = zoneId
    }

    fun advanceDays(days: Long) {
        currentMillis += days * 86_400_000L
    }

    companion object {
        val DEFAULT_MILLIS: Long =
            LocalDateTime
                .of(2026, 3, 16, 10, 0, 0)
                .atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
                .toInstant()
                .toEpochMilli()
    }
}
