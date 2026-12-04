package com.magicpocket.data.repository

import androidx.room.withTransaction
import com.magicpocket.data.db.MagicPocketDatabase
import com.magicpocket.data.db.dao.CategoryDao
import com.magicpocket.data.db.dao.TransactionDao
import com.magicpocket.data.logging.AppLogger
import com.magicpocket.data.mapper.toDomain
import com.magicpocket.data.mapper.toEntity
import com.magicpocket.domain.logic.DomainValidator
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.ConflictError
import com.magicpocket.domain.model.ValidationError
import com.magicpocket.domain.repository.CategoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CategoryRepositoryImpl(
    private val database: MagicPocketDatabase,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val logger: AppLogger? = null,
) : CategoryRepository {
    override fun observeVisible(kind: CategoryKind): Flow<List<Category>> =
        categoryDao.observeVisible(kind.name).map { list -> list.map { it.toDomain() } }

    override fun observeAll(kind: CategoryKind?): Flow<List<Category>> {
        val flow =
            if (kind == null) {
                categoryDao.observeAll()
            } else {
                categoryDao.observeAllByKind(kind.name)
            }
        return flow.map { list -> list.map { it.toDomain() } }
    }

    override suspend fun getById(id: Long): Category? = categoryDao.getById(id)?.toDomain()

    override suspend fun insert(category: Category): AppResult<Category> {
        DomainValidator.validateCategory(category)?.let { return AppResult.Failure(it) }
        val sanitized = category.copy(name = category.name.trim())
        return try {
            val newId = categoryDao.insert(sanitized.toEntity().copy(id = 0L))
            AppResult.Success(sanitized.copy(id = newId))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "CATEGORY_INSERT_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }
    }

    override suspend fun update(category: Category): AppResult<Category> {
        DomainValidator.validateCategory(category)?.let { return AppResult.Failure(it) }
        val sanitized = category.copy(name = category.name.trim())
        return try {
            if (categoryDao.getById(sanitized.id) == null) {
                return AppResult.Failure(AppError.NotFound("Category"))
            }
            categoryDao.update(sanitized.toEntity())
            AppResult.Success(sanitized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "CATEGORY_UPDATE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }
    }

    override suspend fun updateSortOrders(orderedIds: List<Long>): AppResult<Unit> =
        try {
            categoryDao.updateSortOrders(orderedIds)
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "CATEGORY_REORDER_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun deleteReplacingCategory(
        targetId: Long,
        replacementId: Long?,
    ): AppResult<Unit> =
        try {
            database.withTransaction {
                val target =
                    categoryDao.getById(targetId)
                        ?: return@withTransaction AppResult.Failure(AppError.NotFound("Category"))

                val txCount = categoryDao.countTransactions(targetId)
                if (replacementId == null) {
                    if (txCount > 0) {
                        return@withTransaction AppResult.Failure(
                            AppError.Conflict(ConflictError.CATEGORY_HAS_TRANSACTIONS),
                        )
                    }
                    categoryDao.deleteById(targetId)
                    return@withTransaction AppResult.Success(Unit)
                }

                if (replacementId == targetId) {
                    return@withTransaction AppResult.Failure(
                        AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY),
                    )
                }

                val replacement =
                    categoryDao.getById(replacementId)
                        ?: return@withTransaction AppResult.Failure(AppError.NotFound("Category"))
                if (replacement.kind != target.kind) {
                    return@withTransaction AppResult.Failure(
                        AppError.Validation(ValidationError.HIDDEN_OR_INVALID_CATEGORY),
                    )
                }

                if (txCount > 0) {
                    transactionDao.reassignCategory(oldCategoryId = targetId, newCategoryId = replacementId)
                }
                categoryDao.deleteById(targetId)
                AppResult.Success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger?.e(TAG, "CATEGORY_DELETE_FAILED", e)
            AppResult.Failure(AppError.Database(e.javaClass.simpleName))
        }

    override suspend fun mergeCategories(
        sourceId: Long,
        targetId: Long,
    ): AppResult<Unit> = deleteReplacingCategory(targetId = sourceId, replacementId = targetId)

    override suspend fun countTransactions(categoryId: Long): Int = categoryDao.countTransactions(categoryId)

    companion object {
        private const val TAG = "CategoryRepository"
    }
}
