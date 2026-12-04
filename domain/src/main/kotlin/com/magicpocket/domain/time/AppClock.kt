package com.magicpocket.domain.time

import java.time.ZoneId

interface AppClock {
    fun nowMillis(): Long

    fun zoneId(): ZoneId
}
