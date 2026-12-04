package com.magicpocket.domain.repository

import com.magicpocket.domain.model.AppErrorLogEntry
import kotlinx.coroutines.flow.Flow

interface AppErrorLogRepository {
    fun observeLogs(): Flow<List<AppErrorLogEntry>>

    suspend fun recordError(
        tag: String,
        errorCode: String,
        exceptionName: String,
    )

    suspend fun clear()
}
