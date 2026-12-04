package com.magicpocket.data.repository

import com.magicpocket.data.db.dao.DayMarkDao
import com.magicpocket.data.db.entity.DayMarkEntity
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.data.mapper.toDomain
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.DayMark
import com.magicpocket.domain.model.DayMarkKind
import com.magicpocket.domain.repository.DayMarkRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DayMarkRepositoryImpl(
    private val dayMarkDao: DayMarkDao,
    private val logger: AppLogger? = null,
) : DayMarkRepository {
    override fun observeByRange(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<DayMark>> =
        dayMarkDao.observeByRange(startEpochDay, endEpochDay).map { list -> list.map { it.toDomain() } }

    override suspend fun get(epochDay: Long): DayMark? = dayMarkDao.get(epochDay)?.toDomain()

    override suspend fun setNoSpend(
        epochDay: Long,
        createdAtMillis: Long,
    ): AppResult<DayMark> =
        try {
            val entity =
                DayMarkEntity(
                    dateEpochDay = epochDay,
                    kind = DayMarkKind.NO_SPEND.name,
                    createdAt = createdAtMillis,
                )
            dayMarkDao.upsert(entity)
            AppResult.Success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "DAY_MARK_UPSERT_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun delete(epochDay: Long): AppResult<Unit> =
        try {
            dayMarkDao.delete(epochDay)
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "DAY_MARK_DELETE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    companion object {
        private const val TAG = "DayMarkRepository"
    }
}
