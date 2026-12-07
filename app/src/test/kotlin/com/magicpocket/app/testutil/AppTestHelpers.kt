package com.magicpocket.app.testutil

import com.magicpocket.app.di.AppLockController
import com.magicpocket.app.di.ReminderSchedulerHook
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppErrorLogEntry
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.ConflictError
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.PocketMonthlySummary
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.AmountParseResult
import com.magicpocket.domain.parser.AmountParser
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.repository.AppErrorLogRepository
import com.magicpocket.domain.repository.PeriodTotals
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}

class AppTestClock(
    initialMillis: Long = DEFAULT_MILLIS,
    initialZoneId: ZoneId = ZoneId.of("Asia/Ho_Chi_Minh"),
) : AppClock {
    private var currentMillis = initialMillis
    private var currentZoneId = initialZoneId

    override fun nowMillis(): Long = currentMillis

    override fun zoneId(): ZoneId = currentZoneId

    fun setNowMillis(millis: Long) {
        currentMillis = millis
    }

    fun setLocalDateTime(
        year: Int,
        month: Int,
        day: Int,
        hour: Int = 10,
        minute: Int = 0,
    ) {
        currentMillis =
            LocalDateTime
                .of(year, month, day, hour, minute, 0)
                .atZone(currentZoneId)
                .toInstant()
                .toEpochMilli()
    }

    companion object {
        val DEFAULT_MILLIS: Long =
            LocalDateTime
                .of(2026, 3, 18, 10, 0, 0)
                .atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
                .toInstant()
                .toEpochMilli()
    }
}

class FakeWidgetRefreshHook : WidgetRefreshHook {
    var refreshCount: Int = 0
        private set

    override suspend fun refresh() {
        refreshCount++
    }
}

class FakeShortcutRefreshHook : ShortcutRefreshHook {
    var refreshCount: Int = 0
        private set

    override suspend fun refreshDynamicShortcuts() {
        refreshCount++
    }
}

class FakeReminderSchedulerHook : ReminderSchedulerHook {
    var rescheduleCount: Int = 0
        private set

    override suspend fun rescheduleAll() {
        rescheduleCount++
    }
}

class FakeAppLockController(
    initialLocked: Boolean = false,
) : AppLockController {
    private val _isLocked = MutableStateFlow(initialLocked)
    override val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    override fun onUserUnlocked() {
        _isLocked.value = false
    }

    override fun lockNow() {
        _isLocked.value = true
    }
}

class FakeAppErrorLogRepository : AppErrorLogRepository {
    private val logs = MutableStateFlow<List<AppErrorLogEntry>>(emptyList())

    override fun observeLogs(): Flow<List<AppErrorLogEntry>> = logs

    override suspend fun recordError(
        tag: String,
        errorCode: String,
        exceptionName: String,
    ) {
        val entry =
            AppErrorLogEntry(
                id = (logs.value.size + 1).toString(),
                timestampMillis = System.currentTimeMillis(),
                tag = tag,
                errorCode = errorCode,
                exceptionName = exceptionName,
            )
        logs.value = (logs.value + entry).takeLast(50)
    }

    override suspend fun clear() {
        logs.value = emptyList()
    }
}

class FakeAppTransactionRepository : TransactionRepository {
    private val items = MutableStateFlow<List<Transaction>>(emptyList())
    private var nextId = 1L

    fun snapshot(): List<Transaction> = items.value

    fun seed(transactions: List<Transaction>) {
        items.value =
            transactions.sortedWith(
                compareByDescending<Transaction> { it.occurredAtMillis }.thenByDescending { it.id },
            )
        nextId = (transactions.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    override fun observeByPeriod(
        startMillis: Long,
        endMillis: Long,
    ): Flow<List<Transaction>> =
        items.map { list -> list.filter { it.occurredAtMillis in startMillis until endMillis } }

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
            pocketIds.map { id ->
                PocketMonthlySummary(
                    pocketId = id,
                    incomeTotal = Money(incomeByPocket[id] ?: 0L),
                    expenseTotal = Money(expenseByPocket[id] ?: 0L),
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
                    if (tx.type == TransactionType.INCOME) {
                        income += tx.amount.amountVnd
                    } else if (tx.type == TransactionType.EXPENSE) {
                        expense += tx.amount.amountVnd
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
            pocketIds.map { id ->
                PocketMonthlySummary(
                    pocketId = id,
                    incomeTotal = Money(incomeByPocket[id] ?: 0L),
                    expenseTotal = Money(expenseByPocket[id] ?: 0L),
                )
            }
        }

    override fun observeFiltered(
        filter: TransactionFilter,
        limit: Int,
        offset: Int,
    ): Flow<List<Transaction>> =
        items.map { list ->
            val trimmed = filter.query.trim()
            val normalizedQuery = NoteNormalizer.normalizeForComparison(trimmed)
            val shorthandVnd =
                trimmed
                    .takeIf { it.isNotEmpty() }
                    ?.lowercase()
                    ?.replace(",", ".")
                    ?.replace(" ", "")
                    ?.let { q ->
                        when {
                            q.endsWith("k") -> {
                                (AmountParser.parse(q.removeSuffix("k"), AmountUnit.K) as? AmountParseResult.Valid)
                                    ?.amount
                                    ?.amountVnd
                            }

                            q.endsWith("tr") -> {
                                (AmountParser.parse(q, AmountUnit.K) as? AmountParseResult.Valid)
                                    ?.amount
                                    ?.amountVnd
                            }

                            else -> {
                                q.toLongOrNull()?.takeIf { it in 1L..999_999L }?.let { it * 1_000L }
                            }
                        }
                    }

            list
                .asSequence()
                .filter { tx ->
                    val matchPocket = filter.pocketId == null || tx.pocketId == filter.pocketId
                    val matchType = filter.type == null || tx.type == filter.type
                    val matchStart = filter.startMillis == null || tx.occurredAtMillis >= filter.startMillis!!
                    val matchEnd = filter.endMillis == null || tx.occurredAtMillis < filter.endMillis!!
                    val matchQuery =
                        normalizedQuery.isEmpty() ||
                            NoteNormalizer.normalizeForComparison(tx.note).contains(normalizedQuery) ||
                            abs(tx.amount.amountVnd).toString().contains(normalizedQuery) ||
                            (shorthandVnd != null && abs(tx.amount.amountVnd) == shorthandVnd)
                    matchPocket && matchType && matchStart && matchEnd && matchQuery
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
        items.value.filter { it.type == TransactionType.ADJUSTMENT }.maxOfOrNull { it.occurredAtMillis }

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
                if (tx.type == TransactionType.EXPENSE) {
                    expense += tx.amount.amountVnd
                } else if (tx.type == TransactionType.INCOME) {
                    income += tx.amount.amountVnd
                }
            }
        }
        return PeriodTotals(Money(expense), Money(income))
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
                    if (tx.type == TransactionType.EXPENSE) {
                        expense += tx.amount.amountVnd
                    } else if (tx.type == TransactionType.INCOME) {
                        income += tx.amount.amountVnd
                    }
                }
            }
            PeriodTotals(Money(expense), Money(income))
        }
}

class FakeAppPocketRepository(
    private val transactionRepository: FakeAppTransactionRepository,
) : PocketRepository {
    private val pockets = MutableStateFlow<List<Pocket>>(emptyList())
    private var nextId = 1L

    fun seed(initial: List<Pocket>) {
        pockets.value = initial.sortedBy { it.sortOrder }
        nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    override fun observeActiveWithBalances(): Flow<List<PocketWithBalance>> =
        observeAllWithBalances().map { list -> list.filter { !it.pocket.isArchived } }

    override fun observeAllWithBalances(): Flow<List<PocketWithBalance>> =
        combine(
            pockets,
            transactionRepository.observeByPeriod(Long.MIN_VALUE, Long.MAX_VALUE),
        ) { list, txns ->
            list.sortedBy { it.sortOrder }.map { p -> PocketWithBalance(p, computeBalance(p, txns)) }
        }

    override suspend fun getById(id: Long): Pocket? = pockets.value.firstOrNull { it.id == id }

    override suspend fun getBalanceById(id: Long): Money? {
        val p = getById(id) ?: return null
        return computeBalance(p, transactionRepository.snapshot())
    }

    override suspend fun insert(pocket: Pocket): AppResult<Pocket> {
        com.magicpocket.domain.logic.DomainValidator.validatePocket(pocket)?.let {
            return AppResult.Failure(it)
        }
        val id = if (pocket.id > 0L) pocket.id else nextId++
        if (id >= nextId) nextId = id + 1L
        val stored = pocket.copy(id = id, name = pocket.name.trim())
        pockets.value = (pockets.value + stored).sortedBy { it.sortOrder }
        return AppResult.Success(stored)
    }

    override suspend fun update(pocket: Pocket): AppResult<Pocket> {
        com.magicpocket.domain.logic.DomainValidator.validatePocket(pocket)?.let {
            return AppResult.Failure(it)
        }
        val existing = getById(pocket.id) ?: return AppResult.Failure(AppError.NotFound("Pocket"))
        if (!existing.isArchived && pocket.isArchived && pockets.value.count { !it.isArchived } <= 1) {
            return AppResult.Failure(AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET))
        }
        val sanitized = pocket.copy(name = pocket.name.trim())
        pockets.value = pockets.value.map { if (it.id == sanitized.id) sanitized else it }.sortedBy { it.sortOrder }
        return AppResult.Success(sanitized)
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
        val target = getById(id) ?: return AppResult.Failure(AppError.NotFound("Pocket"))
        if (hasTransactions(id)) {
            return AppResult.Failure(AppError.Conflict(ConflictError.POCKET_HAS_TRANSACTIONS))
        }
        if (!target.isArchived && pockets.value.count { !it.isArchived } <= 1) {
            return AppResult.Failure(AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET))
        }
        pockets.value = pockets.value.filterNot { it.id == id }
        return AppResult.Success(Unit)
    }

    override suspend fun updateSortOrders(orderedIds: List<Long>): AppResult<Unit> {
        val order = orderedIds.withIndex().associate { (i, id) -> id to i }
        pockets.value =
            pockets.value.map { p -> order[p.id]?.let { p.copy(sortOrder = it) } ?: p }.sortedBy { it.sortOrder }
        return AppResult.Success(Unit)
    }

    override suspend fun hasTransactions(pocketId: Long): Boolean =
        transactionRepository.snapshot().any { it.pocketId == pocketId }

    private fun computeBalance(
        pocket: Pocket,
        txns: List<Transaction>,
    ): Money {
        var bal = pocket.initialBalance.amountVnd
        for (tx in txns) {
            if (tx.pocketId == pocket.id) {
                when (tx.type) {
                    TransactionType.INCOME -> bal += tx.amount.amountVnd
                    TransactionType.EXPENSE -> bal -= tx.amount.amountVnd
                    TransactionType.ADJUSTMENT -> bal += tx.amount.amountVnd
                }
            }
        }
        return Money(bal)
    }
}

class FakeAppPreferencesRepository(
    initial: AppPreferences = AppPreferences(),
) : PreferencesRepository {
    private val state = MutableStateFlow(initial)

    override fun observe(): Flow<AppPreferences> = state

    override suspend fun getSnapshot(): AppPreferences = state.value

    override suspend fun update(transform: (AppPreferences) -> AppPreferences): AppResult<AppPreferences> {
        val next = transform(state.value)
        state.value = next
        return AppResult.Success(next)
    }
}

object AppTestFixtures {
    val cashPocket =
        Pocket(
            id = 1L,
            name = "Tiền mặt",
            kind = PocketKind.CASH,
            initialBalance = Money(1_000_000L),
            sortOrder = 0,
            isArchived = false,
            createdAtMillis = 1_000L,
        )

    val bankPocket =
        Pocket(
            id = 2L,
            name = "Ngân hàng",
            kind = PocketKind.BANK,
            initialBalance = Money(5_000_000L),
            sortOrder = 1,
            isArchived = false,
            createdAtMillis = 1_000L,
        )

    val archivedPocket =
        Pocket(
            id = 3L,
            name = "Ví cũ",
            kind = PocketKind.EWALLET,
            initialBalance = Money(200_000L),
            sortOrder = 2,
            isArchived = true,
            createdAtMillis = 1_000L,
        )

    fun txn(
        id: Long = 0L,
        type: TransactionType = TransactionType.EXPENSE,
        amountVnd: Long = 25_000L,
        pocketId: Long = 1L,
        note: String? = null,
        occurredAtMillis: Long = AppTestClock.DEFAULT_MILLIS,
    ): Transaction =
        Transaction(
            id = id,
            type = type,
            amount = Money(amountVnd),
            pocketId = pocketId,
            note = note,
            occurredAtMillis = occurredAtMillis,
            createdAtMillis = occurredAtMillis,
            updatedAtMillis = occurredAtMillis,
        )
}
