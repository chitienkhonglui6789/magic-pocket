package com.magicpocket.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.magicpocket.data.db.entity.PocketEntity
import kotlinx.coroutines.flow.Flow

data class PocketWithBalanceRow(
    @Embedded
    val pocket: PocketEntity,
    val balance: Long,
)

@Dao
interface PocketDao {
    @Query(
        """
        SELECT p.*,
               p.initialBalance + COALESCE(out_agg.netDelta, 0) + COALESCE(in_agg.inDelta, 0) AS balance
        FROM pocket p
        LEFT JOIN (
            SELECT pocketId,
                   SUM(
                       CASE type
                           WHEN 'INCOME' THEN amount
                           WHEN 'EXPENSE' THEN -amount
                           WHEN 'TRANSFER' THEN -amount
                           WHEN 'ADJUSTMENT' THEN amount
                           ELSE 0
                       END
                   ) AS netDelta
            FROM txn
            GROUP BY pocketId
        ) out_agg ON out_agg.pocketId = p.id
        LEFT JOIN (
            SELECT toPocketId,
                   SUM(amount) AS inDelta
            FROM txn
            WHERE type = 'TRANSFER' AND toPocketId IS NOT NULL
            GROUP BY toPocketId
        ) in_agg ON in_agg.toPocketId = p.id
        WHERE p.isArchived = 0
        ORDER BY p.sortOrder ASC, p.id ASC
        """,
    )
    fun observeActiveWithBalances(): Flow<List<PocketWithBalanceRow>>

    @Query(
        """
        SELECT p.*,
               p.initialBalance + COALESCE(out_agg.netDelta, 0) + COALESCE(in_agg.inDelta, 0) AS balance
        FROM pocket p
        LEFT JOIN (
            SELECT pocketId,
                   SUM(
                       CASE type
                           WHEN 'INCOME' THEN amount
                           WHEN 'EXPENSE' THEN -amount
                           WHEN 'TRANSFER' THEN -amount
                           WHEN 'ADJUSTMENT' THEN amount
                           ELSE 0
                       END
                   ) AS netDelta
            FROM txn
            GROUP BY pocketId
        ) out_agg ON out_agg.pocketId = p.id
        LEFT JOIN (
            SELECT toPocketId,
                   SUM(amount) AS inDelta
            FROM txn
            WHERE type = 'TRANSFER' AND toPocketId IS NOT NULL
            GROUP BY toPocketId
        ) in_agg ON in_agg.toPocketId = p.id
        ORDER BY p.isArchived ASC, p.sortOrder ASC, p.id ASC
        """,
    )
    fun observeBalances(): Flow<List<PocketWithBalanceRow>>

    @Query(
        """
        SELECT p.initialBalance + COALESCE(out_agg.netDelta, 0) + COALESCE(in_agg.inDelta, 0)
        FROM pocket p
        LEFT JOIN (
            SELECT pocketId,
                   SUM(
                       CASE type
                           WHEN 'INCOME' THEN amount
                           WHEN 'EXPENSE' THEN -amount
                           WHEN 'TRANSFER' THEN -amount
                           WHEN 'ADJUSTMENT' THEN amount
                           ELSE 0
                       END
                   ) AS netDelta
            FROM txn
            WHERE pocketId = :id
            GROUP BY pocketId
        ) out_agg ON out_agg.pocketId = p.id
        LEFT JOIN (
            SELECT toPocketId,
                   SUM(amount) AS inDelta
            FROM txn
            WHERE type = 'TRANSFER' AND toPocketId = :id
            GROUP BY toPocketId
        ) in_agg ON in_agg.toPocketId = p.id
        WHERE p.id = :id
        """,
    )
    suspend fun getBalanceById(id: Long): Long?

    @Query("SELECT * FROM pocket WHERE id = :id")
    suspend fun getById(id: Long): PocketEntity?

    @Query("SELECT * FROM pocket ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllOnce(): List<PocketEntity>

    @Query("SELECT COUNT(*) FROM pocket WHERE isArchived = 0")
    suspend fun countActive(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM txn WHERE pocketId = :pocketId OR toPocketId = :pocketId)")
    suspend fun hasTransactions(pocketId: Long): Boolean

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: PocketEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<PocketEntity>)

    @Update
    suspend fun update(entity: PocketEntity)

    @Query("UPDATE pocket SET isArchived = 1 WHERE id = :id")
    suspend fun archive(id: Long): Int

    @Query("DELETE FROM pocket WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("DELETE FROM pocket")
    suspend fun deleteAll()

    @Query("UPDATE pocket SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(
        id: Long,
        sortOrder: Int,
    )

    @Transaction
    suspend fun updateSortOrders(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id ->
            updateSortOrder(id = id, sortOrder = index)
        }
    }
}
