package com.magicpocket.domain.repository

import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    fun observe(): Flow<AppPreferences>

    suspend fun getSnapshot(): AppPreferences

    suspend fun update(transform: (AppPreferences) -> AppPreferences): AppResult<AppPreferences>
}
