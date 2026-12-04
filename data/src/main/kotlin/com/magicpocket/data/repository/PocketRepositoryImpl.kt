package com.magicpocket.data.repository

import androidx.room.withTransaction
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.db.dao.PocketDao
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.data.mapper.toDomain
import com.magicpocket.data.mapper.toEntity
import com.magicpocket.domain.logic.DomainValidator
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.ConflictError
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.repository.PocketRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PocketRepositoryImpl(
    private val database: MagicPocketDatabase,
    private val pocketDao: PocketDao,
    private val logger: AppLogger? = null,
) : PocketRepository {
    override fun observeActiveWithBalances(): Flow<List<PocketWithBalance>> =
        pocketDao.observeActiveWithBalances().map { rows -> rows.map { it.toDomain() } }

    override fun observeAllWithBalances(): Flow<List<PocketWithBalance>> =
        pocketDao.observeBalances().map { rows -> rows.map { it.toDomain() } }

    override suspend fun getById(id: Long): Pocket? = pocketDao.getById(id)?.toDomain()

    override suspend fun getBalanceById(id: Long): Money? = pocketDao.getBalanceById(id)?.let(::Money)

    override suspend fun insert(pocket: Pocket): AppResult<Pocket> {
        DomainValidator.validatePocket(pocket)?.let { return AppResult.Failure(it) }
        val sanitized = pocket.copy(name = pocket.name.trim())
        return try {
            val newId = pocketDao.insert(sanitized.toEntity().copy(id = 0L))
            AppResult.Success(sanitized.copy(id = newId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "POCKET_INSERT_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }
    }

    override suspend fun update(pocket: Pocket): AppResult<Pocket> {
        DomainValidator.validatePocket(pocket)?.let { return AppResult.Failure(it) }
        val sanitized = pocket.copy(name = pocket.name.trim())
        return try {
            database.withTransaction {
                val existing =
                    pocketDao.getById(sanitized.id)
                        ?: return@withTransaction AppResult.Failure(AppError.NotFound("Pocket"))
                if (!existing.isArchived && sanitized.isArchived && pocketDao.countActive() <= 1) {
                    return@withTransaction AppResult.Failure(
                        AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET),
                    )
                }
                pocketDao.update(sanitized.toEntity())
                AppResult.Success(sanitized)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "POCKET_UPDATE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }
    }

    override suspend fun archive(id: Long): AppResult<Unit> =
        try {
            database.withTransaction {
                val existing =
                    pocketDao.getById(id)
                        ?: return@withTransaction AppResult.Failure(AppError.NotFound("Pocket"))
                if (existing.isArchived) {
                    return@withTransaction AppResult.Success(Unit)
                }
                if (pocketDao.countActive() <= 1) {
                    return@withTransaction AppResult.Failure(
                        AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET),
                    )
                }
                pocketDao.archive(id)
                AppResult.Success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "POCKET_ARCHIVE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun deleteIfUnused(id: Long): AppResult<Unit> =
        try {
            database.withTransaction {
                val existing =
                    pocketDao.getById(id)
                        ?: return@withTransaction AppResult.Failure(AppError.NotFound("Pocket"))
                if (pocketDao.hasTransactions(id)) {
                    return@withTransaction AppResult.Failure(AppError.Conflict(ConflictError.POCKET_HAS_TRANSACTIONS))
                }
                if (!existing.isArchived && pocketDao.countActive() <= 1) {
                    return@withTransaction AppResult.Failure(
                        AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET),
                    )
                }
                pocketDao.deleteById(id)
                AppResult.Success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "POCKET_DELETE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun updateSortOrders(orderedIds: List<Long>): AppResult<Unit> =
        try {
            pocketDao.updateSortOrders(orderedIds)
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "POCKET_REORDER_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun hasTransactions(pocketId: Long): Boolean = pocketDao.hasTransactions(pocketId)

    companion object {
        private const val TAG = "PocketRepository"
    }
}
