package com.magicpocket.domain.testutil

import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.ConflictError
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketMonthlySummary
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.AmountParser
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.repository.PeriodTotals
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlin.math.abs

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

    override fun observeByPocketAndPeriod(
        pocketId: Long,
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<Transaction>> =
        items.map { list ->
            list.filter { it.pocketId == pocketId && it.occurredAtMillis in startMillis until endMillis }
        }

    override fun observePocketMonthlySummaries(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<PocketMonthlySummary>> =
        items.map { list ->
            val incomeByPocket = LinkedHashMap<Long, Long>()
            val expenseByPocket = LinkedHashMap<Long, Long>()
            val pocketIds = LinkedHashSet<Long>()
            for (tx in list) {
                if (tx.occurredAtMillis in startMillis until endMillis) {
                    if (tx.type == TransactionType.INCOME) {
                        pocketIds.add(tx.pocketId)
                        incomeByPocket[tx.pocketId] = (incomeByPocket[tx.pocketId] ?: 0L) + tx.amount.amountVnd
                    } else if (tx.type == TransactionType.EXPENSE) {
                        pocketIds.add(tx.pocketId)
                        expenseByPocket[tx.pocketId] = (expenseByPocket[tx.pocketId] ?: 0L) + tx.amount.amountVnd
                    }
                }
            }
            pocketIds.map { pocketId ->
                PocketMonthlySummary(
                    pocketId = pocketId,
                    incomeTotal = Money(incomeByPocket[pocketId] ?: 0L),
                    expenseTotal = Money(expenseByPocket[pocketId] ?: 0L),
                )
            }
        }

    override fun observePocketMonthlySummary(
        pocketId: Long,
        startMillis: Long,
        endMillis: Long,
    ): Flow<PocketMonthlySummary> =
        items.map { list ->
            var income = 0L
            var expense = 0L
            for (tx in list) {
                if (tx.pocketId == pocketId && tx.occurredAtMillis in startMillis until endMillis) {
                    when (tx.type) {
                        TransactionType.INCOME -> income += tx.amount.amountVnd
                        TransactionType.EXPENSE -> expense += tx.amount.amountVnd
                        TransactionType.ADJUSTMENT -> Unit
                    }
                }
            }
            PocketMonthlySummary(
                pocketId = pocketId,
                incomeTotal = Money(income),
                expenseTotal = Money(expense),
            )
        }

    override fun observePocketAllTimeSummaries(): Flow<List<PocketMonthlySummary>> =
        items.map { list ->
            val incomeByPocket = LinkedHashMap<Long, Long>()
            val expenseByPocket = LinkedHashMap<Long, Long>()
            val pocketIds = LinkedHashSet<Long>()
            for (tx in list) {
                if (tx.type == TransactionType.INCOME) {
                    pocketIds.add(tx.pocketId)
                    incomeByPocket[tx.pocketId] = (incomeByPocket[tx.pocketId] ?: 0L) + tx.amount.amountVnd
                } else if (tx.type == TransactionType.EXPENSE) {
                    pocketIds.add(tx.pocketId)
                    expenseByPocket[tx.pocketId] = (expenseByPocket[tx.pocketId] ?: 0L) + tx.amount.amountVnd
                }
            }
            pocketIds.map { pocketId ->
                PocketMonthlySummary(
                    pocketId = pocketId,
                    incomeTotal = Money(incomeByPocket[pocketId] ?: 0L),
                    expenseTotal = Money(expenseByPocket[pocketId] ?: 0L),
                )
            }
        }

    override fun observeFiltered(
        filter: TransactionFilter,
        limit: Int,
        offset: Int,
    ): Flow<List<Transaction>> =
        items.map { list ->
            val trimmedQuery = filter.query.trim()
            val normalizedQuery = NoteNormalizer.normalizeForComparison(trimmedQuery)
            val parsedAmountQuery =
                trimmedQuery
                    .takeIf { it.isNotEmpty() }
                    ?.let { q ->
                        val lower = q.lowercase()
                        when {
                            lower.endsWith("k") -> {
                                val raw = lower.dropLast(1)
                                (AmountParser.parse(raw, AmountUnit.K) as? AmountParseResult.Valid)
                                    ?.amount
                                    ?.amountVnd
                            }

                            lower.contains("tr") -> {
                                (AmountParser.parse(lower, AmountUnit.K) as? AmountParseResult.Valid)
                                    ?.amount
                                    ?.amountVnd
                            }

                            else -> {
                                q.toLongOrNull()?.takeIf { it > 0L }
                            }
                        }
                    }

            list
                .asSequence()
                .filter { tx ->
                    val matchesPocket = filter.pocketId == null || tx.pocketId == filter.pocketId
                    val matchesType = filter.type == null || tx.type == filter.type
                    val matchesStart = filter.startMillis == null || tx.occurredAtMillis >= filter.startMillis
                    val matchesEnd = filter.endMillis == null || tx.occurredAtMillis < filter.endMillis
                    val matchesQuery =
                        normalizedQuery.isEmpty() ||
                            NoteNormalizer.normalizeForComparison(tx.note).contains(normalizedQuery) ||
                            (parsedAmountQuery != null && abs(tx.amount.amountVnd) == parsedAmountQuery)
                    matchesPocket && matchesType && matchesStart && matchesEnd && matchesQuery
                }.drop(offset)
                .take(limit)
                .toList()
        }

    override fun observeRecent(limit: Int): Flow<List<Transaction>> = items.map { it.take(limit) }

    override fun observeLatest(): Flow<Transaction?> = items.map { it.firstOrNull() }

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

    override suspend fun countAll(): Int = items.value.size

    override suspend fun countSince(millis: Long): Int = items.value.count { it.occurredAtMillis >= millis }

    override suspend fun getAllNotes(limit: Int): List<String> =
        items.value
            .mapNotNull { it.note }
            .distinct()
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
                    TransactionType.ADJUSTMENT -> Unit
                }
            }
        }
        return PeriodTotals(expense = Money(expense), income = Money(income))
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
                        TransactionType.ADJUSTMENT -> Unit
                    }
                }
            }
            PeriodTotals(expense = Money(expense), income = Money(income))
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
        transactionRepository.snapshot().any { it.pocketId == pocketId }

    private fun computeBalance(
        pocket: Pocket,
        txns: List<Transaction>,
    ): Money {
        var balance = pocket.initialBalance.amountVnd
        for (tx in txns) {
            if (tx.pocketId == pocket.id) {
                when (tx.type) {
                    TransactionType.INCOME -> balance += tx.amount.amountVnd
                    TransactionType.EXPENSE -> balance -= tx.amount.amountVnd
                    TransactionType.ADJUSTMENT -> balance += tx.amount.amountVnd
                }
            }
        }
        return Money(balance)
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
