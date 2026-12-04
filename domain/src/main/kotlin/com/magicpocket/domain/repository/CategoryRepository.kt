package com.magicpocket.domain.repository

import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
import kotlinx.coroutines.flow.Flow

interface CategoryRepository {
    fun observeVisible(kind: CategoryKind): Flow<List<Category>>

    fun observeAll(kind: CategoryKind? = null): Flow<List<Category>>

    suspend fun getById(id: Long): Category?

    suspend fun insert(category: Category): AppResult<Category>

    suspend fun update(category: Category): AppResult<Category>

    suspend fun updateSortOrders(orderedIds: List<Long>): AppResult<Unit>

    suspend fun deleteReplacingCategory(
        targetId: Long,
        replacementId: Long?,
    ): AppResult<Unit>

    suspend fun mergeCategories(
        sourceId: Long,
        targetId: Long,
    ): AppResult<Unit>

    suspend fun countTransactions(categoryId: Long): Int
}
