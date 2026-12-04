package com.magicpocket.domain.testutil

import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.ConflictError
import com.magicpocket.domain.model.DayMark
import com.magicpocket.domain.model.DayMarkKind
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.CategorySpendAggregate
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PeriodTotals
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.ZoneId

class FakeTransactionRepository : TransactionRepository {
    private val items = MutableStateFlow<List<Transaction>>(emptyList())
    private var nextId = 1L

    fun snapshot(): List<Transaction> = items.value

    fun seed(transactions: List<Transaction>) {
        items.value =
            transactions.sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.id })
        nextId = (transactions.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    override fun observeByPeriod(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<Transaction>> =
        items.map { list ->
            list.filter { it.occurredAtMillis in startMillis until endMillis }
        }

    override fun observeFiltered(
        filter: TransactionFilter,
        limit: Int,
        offset: Int,
    ): Flow<List<Transaction>> =
        items.map { list ->
            val query = NoteNormalizer.normalizeForComparison(filter.query)
            list
                .asSequence()
                .filter { tx ->
                    val matchesPocket =
                        filter.pocketId == null ||
                            tx.pocketId == filter.pocketId ||
                            tx.toPocketId == filter.pocketId
                    val matchesCategory =
                        when {
                            filter.uncategorizedOnly -> tx.categoryId == null
                            filter.categoryId != null -> tx.categoryId == filter.categoryId
                            else -> true
                        }
                    val matchesType = filter.type == null || tx.type == filter.type
                    val matchesStart = filter.startMillis == null || tx.occurredAtMillis >= filter.startMillis
                    val matchesEnd = filter.endMillis == null || tx.occurredAtMillis < filter.endMillis
                    val matchesQuery =
                        query.isEmpty() ||
                            NoteNormalizer.normalizeForComparison(tx.note).contains(query)
                    matchesPocket && matchesCategory && matchesType && matchesStart && matchesEnd && matchesQuery
                }.drop(offset)
                .take(limit)
                .toList()
        }

    override fun observeRecent(limit: Int): Flow<List<Transaction>> = items.map { it.take(limit) }

    override fun observeLatest(): Flow<Transaction?> = items.map { it.firstOrNull() }

    override fun observeUncategorizedCount(): Flow<Int> =
        items.map { list ->
            list.count {
                (it.type == TransactionType.EXPENSE || it.type == TransactionType.INCOME) &&
                    it.categoryId == null
            }
        }

    override fun observeUncategorized(): Flow<List<Transaction>> =
        items.map { list ->
            list.filter {
                (it.type == TransactionType.EXPENSE || it.type == TransactionType.INCOME) &&
                    it.categoryId == null
            }
        }

    override suspend fun getById(id: Long): Transaction? = items.value.firstOrNull { it.id == id }

    override suspend fun insert(
        transaction: Transaction,
        preserveId: Boolean,
    ): AppResult<Transaction> {
        val assignedId =
            if (preserveId && transaction.id > 0L) {
                if (transaction.id >= nextId) nextId = transaction.id + 1L
                transaction.id
            } else {
                nextId++
            }
        val stored = transaction.copy(id = assignedId)
        items.value =
            (items.value.filterNot { it.id == stored.id } + stored)
                .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.id })
        return AppResult.Success(stored)
    }

    override suspend fun update(transaction: Transaction): AppResult<Transaction> {
        if (items.value.none { it.id == transaction.id }) {
            return AppResult.Failure(AppError.NotFound("Transaction"))
        }
        items.value =
            items.value
                .map { if (it.id == transaction.id) transaction else it }
                .sortedWith(compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.id })
        return AppResult.Success(transaction)
    }

    override suspend fun deleteById(id: Long): AppResult<Unit> {
        if (items.value.none { it.id == id }) {
            return AppResult.Failure(AppError.NotFound("Transaction"))
        }
        items.value = items.value.filterNot { it.id == id }
        return AppResult.Success(Unit)
    }

    override suspend fun bulkAssignCategory(
        transactionIds: List<Long>,
        categoryId: Long,
    ): AppResult<Int> {
        val idSet = transactionIds.toSet()
        var count = 0
        items.value =
            items.value.map { tx ->
                if (tx.id in idSet) {
                    count++
                    tx.copy(categoryId = categoryId)
                } else {
                    tx
                }
            }
        return AppResult.Success(count)
    }

    override fun observeRecordedEpochDays(
        startMillis: Long,
        endMillis: Long,
        zoneId: ZoneId,
    ): Flow<Set<Long>> =
        items.map { list ->
            list
                .filter { it.occurredAtMillis in startMillis until endMillis }
                .map { TimeBounds.epochDayOf(it.occurredAtMillis, zoneId) }
                .toSet()
        }

    override suspend fun countAll(): Int = items.value.size

    override suspend fun countSince(millis: Long): Int = items.value.count { it.occurredAtMillis >= millis }

    override suspend fun getAllNotes(limit: Int): List<String> =
        items.value
            .mapNotNull { it.note }
            .distinct()
            .take(limit)

    override suspend fun getRecentForCategory(
        categoryId: Long,
        limit: Int,
    ): List<Transaction> =
        items.value
            .filter { it.categoryId == categoryId }
            .sortedByDescending { it.occurredAtMillis }
            .take(limit)

    override suspend fun getLastAdjustmentMillis(): Long? =
        items.value
            .filter { it.type == TransactionType.ADJUSTMENT }
            .maxOfOrNull { it.occurredAtMillis }

    override suspend fun getEarliestOccurredAtMillis(): Long? = items.value.minOfOrNull { it.occurredAtMillis }

    override suspend fun getPeriodTransactions(
        startMillis: Long,
        endMillis: Long,
    ): List<Transaction> = items.value.filter { it.occurredAtMillis in startMillis until endMillis }

    override suspend fun getPeriodTotals(
        startMillis: Long,
        endMillis: Long,
    ): PeriodTotals {
        var expense = 0L
        var income = 0L
        for (tx in items.value) {
            if (tx.occurredAtMillis in startMillis until endMillis) {
                when (tx.type) {
                    TransactionType.EXPENSE -> expense += tx.amount.amountVnd
                    TransactionType.INCOME -> income += tx.amount.amountVnd
                    TransactionType.TRANSFER, TransactionType.ADJUSTMENT -> Unit
                }
            }
        }
        return PeriodTotals(expense = Money(expense), income = Money(income))
    }

    override suspend fun getCategorySpend(
        startMillis: Long,
        endMillis: Long,
    ): List<CategorySpendAggregate> {
        val grouped = LinkedHashMap<Long?, Pair<Long, Int>>()
        for (tx in items.value) {
            if (tx.type == TransactionType.EXPENSE && tx.occurredAtMillis in startMillis until endMillis) {
                val (prevTotal, prevCount) = grouped[tx.categoryId] ?: (0L to 0)
                grouped[tx.categoryId] = (prevTotal + tx.amount.amountVnd) to (prevCount + 1)
            }
        }
        return grouped.entries
            .map { (categoryId, pair) ->
                CategorySpendAggregate(
                    categoryId = categoryId,
                    total = Money(pair.first),
                    count = pair.second,
                )
            }.sortedByDescending { it.total.amountVnd }
    }

    override fun observeTotals(
        startMillis: Long,
        endMillis: Long,
    ): Flow<PeriodTotals> =
        items.map { list ->
            var expense = 0L
            var income = 0L
            for (tx in list) {
                if (tx.occurredAtMillis in startMillis until endMillis) {
                    when (tx.type) {
                        TransactionType.EXPENSE -> expense += tx.amount.amountVnd
                        TransactionType.INCOME -> income += tx.amount.amountVnd
                        TransactionType.TRANSFER, TransactionType.ADJUSTMENT -> Unit
                    }
                }
            }
            PeriodTotals(expense = Money(expense), income = Money(income))
        }

    override suspend fun getCategoryUsageCountsSince(sinceMillis: Long): Map<Long, Int> =
        items.value
            .filter { it.occurredAtMillis >= sinceMillis && it.categoryId != null }
            .groupingBy { it.categoryId!! }
            .eachCount()

    fun reassignCategory(
        oldCategoryId: Long,
        newCategoryId: Long?,
    ) {
        items.value =
            items.value.map { tx ->
                if (tx.categoryId == oldCategoryId) tx.copy(categoryId = newCategoryId) else tx
            }
    }
}

class FakePocketRepository(
    private val transactionRepository: FakeTransactionRepository,
) : PocketRepository {
    private val pockets = MutableStateFlow<List<Pocket>>(emptyList())
    private var nextId = 1L

    fun seed(initialPockets: List<Pocket>) {
        pockets.value = initialPockets.sortedBy { it.sortOrder }
        nextId = (initialPockets.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    override fun observeActiveWithBalances(): Flow<List<PocketWithBalance>> =
        observeAllWithBalances().map { list -> list.filter { !it.pocket.isArchived } }

    override fun observeAllWithBalances(): Flow<List<PocketWithBalance>> =
        combine(
            pockets,
            transactionRepository.observeByPeriod(Long.MIN_VALUE, Long.MAX_VALUE),
        ) { pocketList, txns ->
            pocketList.sortedBy { it.sortOrder }.map { pocket ->
                PocketWithBalance(
                    pocket = pocket,
                    balance = computeBalance(pocket, txns),
                )
            }
        }

    override suspend fun getById(id: Long): Pocket? = pockets.value.firstOrNull { it.id == id }

    override suspend fun getBalanceById(id: Long): Money? {
        val pocket = getById(id) ?: return null
        return computeBalance(pocket, transactionRepository.snapshot())
    }

    override suspend fun insert(pocket: Pocket): AppResult<Pocket> {
        val id = if (pocket.id > 0L) pocket.id else nextId++
        if (id >= nextId) nextId = id + 1L
        val stored = pocket.copy(id = id)
        pockets.value = (pockets.value + stored).sortedBy { it.sortOrder }
        return AppResult.Success(stored)
    }

    override suspend fun update(pocket: Pocket): AppResult<Pocket> {
        if (pockets.value.none { it.id == pocket.id }) {
            return AppResult.Failure(AppError.NotFound("Pocket"))
        }
        pockets.value = pockets.value.map { if (it.id == pocket.id) pocket else it }.sortedBy { it.sortOrder }
        return AppResult.Success(pocket)
    }

    override suspend fun archive(id: Long): AppResult<Unit> {
        val target = getById(id) ?: return AppResult.Failure(AppError.NotFound("Pocket"))
        if (!target.isArchived && pockets.value.count { !it.isArchived } <= 1) {
            return AppResult.Failure(AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET))
        }
        pockets.value = pockets.value.map { if (it.id == id) it.copy(isArchived = true) else it }
        return AppResult.Success(Unit)
    }

    override suspend fun deleteIfUnused(id: Long): AppResult<Unit> {
        if (hasTransactions(id)) {
            return AppResult.Failure(AppError.Conflict(ConflictError.POCKET_HAS_TRANSACTIONS))
        }
        pockets.value = pockets.value.filterNot { it.id == id }
        return AppResult.Success(Unit)
    }

    override suspend fun updateSortOrders(orderedIds: List<Long>): AppResult<Unit> {
        val orderMap = orderedIds.withIndex().associate { (index, id) -> id to index }
        pockets.value =
            pockets.value
                .map { pocket ->
                    orderMap[pocket.id]?.let { pocket.copy(sortOrder = it) } ?: pocket
                }.sortedBy { it.sortOrder }
        return AppResult.Success(Unit)
    }

    override suspend fun hasTransactions(pocketId: Long): Boolean =
        transactionRepository.snapshot().any { it.pocketId == pocketId || it.toPocketId == pocketId }

    private fun computeBalance(
        pocket: Pocket,
        txns: List<Transaction>,
    ): Money {
        var balance = pocket.initialBalance.amountVnd
        for (tx in txns) {
            when (tx.type) {
                TransactionType.INCOME -> {
                    if (tx.pocketId == pocket.id) balance += tx.amount.amountVnd
                }

                TransactionType.EXPENSE -> {
                    if (tx.pocketId == pocket.id) balance -= tx.amount.amountVnd
                }

                TransactionType.TRANSFER -> {
                    if (tx.pocketId == pocket.id) balance -= tx.amount.amountVnd
                    if (tx.toPocketId == pocket.id) balance += tx.amount.amountVnd
                }

                TransactionType.ADJUSTMENT -> {
                    if (tx.pocketId == pocket.id) balance += tx.amount.amountVnd
                }
            }
        }
        return Money(balance)
    }
}

class FakeCategoryRepository(
    private val transactionRepository: FakeTransactionRepository? = null,
) : CategoryRepository {
    private val categories = MutableStateFlow<List<Category>>(emptyList())
    private var nextId = 1L

    fun seed(initialCategories: List<Category>) {
        categories.value = initialCategories.sortedBy { it.sortOrder }
        nextId = (initialCategories.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    override fun observeVisible(kind: CategoryKind): Flow<List<Category>> =
        categories.map { list ->
            list.filter { !it.isHidden && it.kind == kind }.sortedBy { it.sortOrder }
        }

    override fun observeAll(kind: CategoryKind?): Flow<List<Category>> =
        categories.map { list ->
            list
                .filter { kind == null || it.kind == kind }
                .sortedBy { it.sortOrder }
        }

    override suspend fun getById(id: Long): Category? = categories.value.firstOrNull { it.id == id }

    override suspend fun insert(category: Category): AppResult<Category> {
        val id = if (category.id > 0L) category.id else nextId++
        if (id >= nextId) nextId = id + 1L
        val stored = category.copy(id = id)
        categories.value = (categories.value + stored).sortedBy { it.sortOrder }
        return AppResult.Success(stored)
    }

    override suspend fun update(category: Category): AppResult<Category> {
        if (categories.value.none { it.id == category.id }) {
            return AppResult.Failure(AppError.NotFound("Category"))
        }
        categories.value =
            categories.value
                .map { if (it.id == category.id) category else it }
                .sortedBy { it.sortOrder }
        return AppResult.Success(category)
    }

    override suspend fun updateSortOrders(orderedIds: List<Long>): AppResult<Unit> {
        val orderMap = orderedIds.withIndex().associate { (index, id) -> id to index }
        categories.value =
            categories.value
                .map { cat ->
                    orderMap[cat.id]?.let { cat.copy(sortOrder = it) } ?: cat
                }.sortedBy { it.sortOrder }
        return AppResult.Success(Unit)
    }

    override suspend fun deleteReplacingCategory(
        targetId: Long,
        replacementId: Long?,
    ): AppResult<Unit> {
        transactionRepository?.reassignCategory(targetId, replacementId)
        categories.value = categories.value.filterNot { it.id == targetId }
        return AppResult.Success(Unit)
    }

    override suspend fun mergeCategories(
        sourceId: Long,
        targetId: Long,
    ): AppResult<Unit> = deleteReplacingCategory(sourceId, targetId)

    override suspend fun countTransactions(categoryId: Long): Int =
        transactionRepository?.snapshot()?.count { it.categoryId == categoryId } ?: 0
}

class FakeDayMarkRepository : DayMarkRepository {
    private val marks = MutableStateFlow<Map<Long, DayMark>>(emptyMap())

    override fun observeByRange(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<DayMark>> =
        marks.map { map ->
            map.values
                .filter { it.dateEpochDay in startEpochDay..endEpochDay }
                .sortedBy { it.dateEpochDay }
        }

    override suspend fun get(epochDay: Long): DayMark? = marks.value[epochDay]

    override suspend fun setNoSpend(
        epochDay: Long,
        createdAtMillis: Long,
    ): AppResult<DayMark> {
        val mark = DayMark(dateEpochDay = epochDay, kind = DayMarkKind.NO_SPEND, createdAtMillis = createdAtMillis)
        marks.value = marks.value + (epochDay to mark)
        return AppResult.Success(mark)
    }

    override suspend fun delete(epochDay: Long): AppResult<Unit> {
        marks.value = marks.value - epochDay
        return AppResult.Success(Unit)
    }
}

class FakePreferencesRepository(
    initialPreferences: AppPreferences = AppPreferences(),
) : PreferencesRepository {
    private val state = MutableStateFlow(initialPreferences)

    override fun observe(): Flow<AppPreferences> = state

    override suspend fun getSnapshot(): AppPreferences = state.value

    override suspend fun update(transform: (AppPreferences) -> AppPreferences): AppResult<AppPreferences> {
        val next = transform(state.value)
        state.value = next
        return AppResult.Success(next)
    }
}
