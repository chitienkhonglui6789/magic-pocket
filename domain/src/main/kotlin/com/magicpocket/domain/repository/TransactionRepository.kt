package com.magicpocket.domain.repository

import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import kotlinx.coroutines.flow.Flow
import java.time.ZoneId

data class PeriodTotals(
    val expense: Money,
    val income: Money,
)

data class CategorySpendAggregate(
    val categoryId: Long?,
    val total: Money,
    val count: Int,
)

interface TransactionRepository {
    fun observeByPeriod(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<Transaction>>

    fun observeFiltered(
        filter: TransactionFilter,
        limit: Int,
        offset: Int,
    ): Flow<List<Transaction>>

    fun observeRecent(limit: Int): Flow<List<Transaction>>

    fun observeLatest(): Flow<Transaction?>

    fun observeUncategorizedCount(): Flow<Int>

    fun observeUncategorized(): Flow<List<Transaction>>

    suspend fun getById(id: Long): Transaction?

    suspend fun insert(
        transaction: Transaction,
        preserveId: Boolean = false,
    ): AppResult<Transaction>

    suspend fun update(transaction: Transaction): AppResult<Transaction>

    suspend fun deleteById(id: Long): AppResult<Unit>

    suspend fun bulkAssignCategory(
        transactionIds: List<Long>,
        categoryId: Long,
    ): AppResult<Int>

    fun observeRecordedEpochDays(
        startMillis: Long,
        endMillis: Long,
        zoneId: ZoneId,
    ): Flow<Set<Long>>

    suspend fun countAll(): Int

    suspend fun countSince(millis: Long): Int

    suspend fun getAllNotes(limit: Int): List<String>

    suspend fun getRecentForCategory(
        categoryId: Long,
        limit: Int,
    ): List<Transaction>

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

    suspend fun getCategorySpend(
        startMillis: Long,
        endMillis: Long,
    ): List<CategorySpendAggregate>

    fun observeTotals(
        startMillis: Long,
        endMillis: Long,
    ): Flow<PeriodTotals>

    suspend fun getCategoryUsageCountsSince(sinceMillis: Long): Map<Long, Int>
}
