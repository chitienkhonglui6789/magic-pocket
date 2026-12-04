package com.magicpocket.domain.repository

import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.DayMark
import kotlinx.coroutines.flow.Flow

interface DayMarkRepository {
    fun observeByRange(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<DayMark>>

    suspend fun get(epochDay: Long): DayMark?

    suspend fun setNoSpend(
        epochDay: Long,
        createdAtMillis: Long,
    ): AppResult<DayMark>

    suspend fun delete(epochDay: Long): AppResult<Unit>
}
