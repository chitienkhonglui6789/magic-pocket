package com.magicpocket.domain.repository

import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketWithBalance
import kotlinx.coroutines.flow.Flow

interface PocketRepository {
    fun observeActiveWithBalances(): Flow<List<PocketWithBalance>>

    fun observeAllWithBalances(): Flow<List<PocketWithBalance>>

    suspend fun getById(id: Long): Pocket?

    suspend fun getBalanceById(id: Long): Money?

    suspend fun insert(pocket: Pocket): AppResult<Pocket>

    suspend fun update(pocket: Pocket): AppResult<Pocket>

    suspend fun archive(id: Long): AppResult<Unit>

    suspend fun deleteIfUnused(id: Long): AppResult<Unit>

    suspend fun updateSortOrders(orderedIds: List<Long>): AppResult<Unit>

    suspend fun hasTransactions(pocketId: Long): Boolean
}
