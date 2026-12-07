package com.magicpocket.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteQuery
import com.magicpocket.data.db.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

data class TypeTotalRow(
    val type: String,
    val total: Long,
)

data class PocketTypeTotalRow(
    val pocketId: Long,
    val type: String,
    val total: Long,
)

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT * FROM txn
        WHERE occurredAt >= :startMillis AND occurredAt < :endMillis
        ORDER BY occurredAt DESC, createdAt DESC, id DESC
        """,
    )
    fun observeByPeriod(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM txn
        WHERE pocketId = :pocketId AND occurredAt >= :startMillis AND occurredAt < :endMillis
        ORDER BY occurredAt DESC, createdAt DESC, id DESC
        """,
    )
    fun observeByPocketAndPeriod(
        pocketId: Long,
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT pocketId, type, COALESCE(SUM(amount), 0) AS total
        FROM txn
        WHERE type IN ('INCOME', 'EXPENSE') AND occurredAt >= :startMillis AND occurredAt < :endMillis
        GROUP BY pocketId, type
        """,
    )
    fun observePocketTotals(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<PocketTypeTotalRow>>

    @Query(
        """
        SELECT pocketId, type, COALESCE(SUM(amount), 0) AS total
        FROM txn
        WHERE pocketId = :pocketId AND type IN ('INCOME', 'EXPENSE') AND occurredAt >= :startMillis AND occurredAt < :endMillis
        GROUP BY pocketId, type
        """,
    )
    fun observePocketTotalsById(
        pocketId: Long,
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<PocketTypeTotalRow>>

    @Query(
        """
        SELECT pocketId, type, COALESCE(SUM(amount), 0) AS total
        FROM txn
        WHERE type IN ('INCOME', 'EXPENSE')
        GROUP BY pocketId, type
        """,
    )
    fun observePocketAllTimeTotals(): Flow<List<PocketTypeTotalRow>>

    @RawQuery(observedEntities = [TransactionEntity::class])
    fun observeFiltered(query: SupportSQLiteQuery): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM txn ORDER BY occurredAt DESC, createdAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM txn ORDER BY occurredAt DESC, createdAt DESC, id DESC LIMIT 1")
    fun observeLatest(): Flow<TransactionEntity?>

    @Query("SELECT * FROM txn WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM txn ORDER BY occurredAt ASC, id ASC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<TransactionEntity>)

    @Update
    suspend fun update(entity: TransactionEntity): Int

    @Query("DELETE FROM txn WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM txn")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM txn")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM txn WHERE createdAt >= :millis")
    suspend fun countSince(millis: Long): Int

    @Query(
        """
        SELECT note FROM txn
        WHERE note IS NOT NULL AND TRIM(note) != ''
        ORDER BY occurredAt DESC, createdAt DESC, id DESC
        LIMIT :limit
        """,
    )
    suspend fun getAllNotes(limit: Int): List<String>

    @Query("SELECT MAX(occurredAt) FROM txn WHERE type = 'ADJUSTMENT'")
    suspend fun getLastAdjustmentMillis(): Long?

    @Query("SELECT MIN(occurredAt) FROM txn")
    suspend fun getEarliestOccurredAtMillis(): Long?

    @Query(
        """
        SELECT * FROM txn
        WHERE occurredAt >= :startMillis AND occurredAt < :endMillis
        ORDER BY occurredAt DESC, createdAt DESC, id DESC
        """,
    )
    suspend fun getPeriodTransactions(
        startMillis: Long,
        endMillis: Long,
    ): List<TransactionEntity>

    @Query(
        """
        SELECT type, COALESCE(SUM(amount), 0) AS total
        FROM txn
        WHERE type IN ('INCOME', 'EXPENSE') AND occurredAt >= :startMillis AND occurredAt < :endMillis
        GROUP BY type
        """,
    )
    fun observeTotals(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<TypeTotalRow>>

    @Query(
        """
        SELECT type, COALESCE(SUM(amount), 0) AS total
        FROM txn
        WHERE type IN ('INCOME', 'EXPENSE') AND occurredAt >= :startMillis AND occurredAt < :endMillis
        GROUP BY type
        """,
    )
    suspend fun getPeriodTotals(
        startMillis: Long,
        endMillis: Long,
    ): List<TypeTotalRow>
}
