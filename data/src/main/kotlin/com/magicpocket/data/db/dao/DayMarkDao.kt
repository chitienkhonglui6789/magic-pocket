package com.magicpocket.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.magicpocket.data.db.entity.DayMarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DayMarkDao {
    @Query(
        """
        SELECT * FROM day_mark
        WHERE dateEpochDay >= :startEpochDay AND dateEpochDay <= :endEpochDay
        ORDER BY dateEpochDay ASC
        """,
    )
    fun observeByRange(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<DayMarkEntity>>

    @Query("SELECT * FROM day_mark WHERE dateEpochDay = :epochDay")
    suspend fun get(epochDay: Long): DayMarkEntity?

    @Query("SELECT * FROM day_mark ORDER BY dateEpochDay ASC")
    suspend fun getAllOnce(): List<DayMarkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DayMarkEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entities: List<DayMarkEntity>)

    @Query("DELETE FROM day_mark WHERE dateEpochDay = :epochDay")
    suspend fun delete(epochDay: Long): Int

    @Query("DELETE FROM day_mark")
    suspend fun deleteAll()
}
