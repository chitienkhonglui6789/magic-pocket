package com.magicpocket.domain.repository

import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketMonthlySummary
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import kotlinx.coroutines.flow.Flow

data class PeriodTotals(
    val expense: Money,
    val income: Money,
)

interface TransactionRepository {
    fun observeByPeriod(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<Transaction>>

    fun observeByPocketAndPeriod(
        pocketId: Long,
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<Transaction>>

    fun observePocketMonthlySummaries(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<PocketMonthlySummary>>

    fun observePocketMonthlySummary(
        pocketId: Long,
        startMillis: Long,
        endMillis: Long,
    ): Flow<PocketMonthlySummary>

    fun observePocketAllTimeSummaries(): Flow<List<PocketMonthlySummary>>

    fun observeFiltered(
        filter: TransactionFilter,
        limit: Int,
        offset: Int,
    ): Flow<List<Transaction>>

    fun observeRecent(limit: Int): Flow<List<Transaction>>

    fun observeLatest(): Flow<Transaction?>

    suspend fun getById(id: Long): Transaction?

    suspend fun insert(
        transaction: Transaction,
        preserveId: Boolean = false,
    ): AppResult<Transaction>

    suspend fun update(transaction: Transaction): AppResult<Transaction>

    suspend fun deleteById(id: Long): AppResult<Unit>

    suspend fun countAll(): Int

    suspend fun countSince(millis: Long): Int

    suspend fun getAllNotes(limit: Int): List<String>

    suspend fun getLastAdjustmentMillis(): Long?

    suspend fun getEarliestOccurredAtMillis(): Long?

    suspend fun getPeriodTransactions(
        startMillis: Long,
        endMillis: Long,
    ): List<Transaction>

    suspend fun getPeriodTotals(
        startMillis: Long,
        endMillis: Long,
    ): PeriodTotals

    fun observeTotals(
        startMillis: Long,
        endMillis: Long,
    ): Flow<PeriodTotals>
}
