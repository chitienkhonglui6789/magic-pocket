package com.magicpocket.app.di

import com.magicpocket.domain.time.AppClock
import java.time.ZoneId

class SystemAppClock : AppClock {
    override fun nowMillis(): Long = System.currentTimeMillis()

    override fun zoneId(): ZoneId = ZoneId.systemDefault()
}
