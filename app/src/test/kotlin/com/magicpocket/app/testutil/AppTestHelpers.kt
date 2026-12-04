package com.magicpocket.app.testutil

import com.magicpocket.app.di.AppLockController
import com.magicpocket.app.di.BudgetAlertNotifier
import com.magicpocket.app.di.ReminderSchedulerHook
import com.magicpocket.app.di.ShortcutRefreshHook
import com.magicpocket.app.di.WidgetRefreshHook
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppErrorLogEntry
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.ConflictError
import com.magicpocket.domain.model.DayMark
import com.magicpocket.domain.model.DayMarkKind
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.PocketWithBalance
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.parser.NoteNormalizer
import com.magicpocket.domain.repository.AppErrorLogRepository
import com.magicpocket.domain.repository.CategoryRepository
import com.magicpocket.domain.repository.CategorySpendAggregate
import com.magicpocket.domain.repository.DayMarkRepository
import com.magicpocket.domain.repository.PeriodTotals
import com.magicpocket.domain.repository.PocketRepository
import com.magicpocket.domain.repository.PreferencesRepository
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.time.AppClock
import com.magicpocket.domain.time.TimeBounds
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

class FakeBudgetAlertNotifier : BudgetAlertNotifier {
    data class AlertCall(
        val thresholdPercent: Int,
        val spent: Money,
        val budget: Money,
    )

    val calls = mutableListOf<AlertCall>()

    override fun notifyBudgetThreshold(
        thresholdPercent: Int,
        spent: Money,
        budget: Money,
    ) {
        calls += AlertCall(thresholdPercent, spent, budget)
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
                    val matchPocket =
                        filter.pocketId == null ||
                            tx.pocketId == filter.pocketId ||
                            tx.toPocketId == filter.pocketId
                    val matchCategory =
                        when {
                            filter.uncategorizedOnly -> tx.categoryId == null
                            filter.categoryId != null -> tx.categoryId == filter.categoryId
                            else -> true
                        }
                    val matchType = filter.type == null || tx.type == filter.type
                    val matchStart = filter.startMillis == null || tx.occurredAtMillis >= filter.startMillis!!
                    val matchEnd = filter.endMillis == null || tx.occurredAtMillis < filter.endMillis!!
                    val matchQuery =
                        query.isEmpty() ||
                            NoteNormalizer.normalizeForComparison(tx.note).contains(query) ||
                            tx.amount.amountVnd
                                .toString()
                                .contains(query)
                    matchPocket && matchCategory && matchType && matchStart && matchEnd && matchQuery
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
    ): List<Transaction> = items.value.filter { it.categoryId == categoryId }.take(limit)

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
                when (tx.type) {
                    TransactionType.EXPENSE -> expense += tx.amount.amountVnd
                    TransactionType.INCOME -> income += tx.amount.amountVnd
                    TransactionType.TRANSFER, TransactionType.ADJUSTMENT -> Unit
                }
            }
        }
        return PeriodTotals(Money(expense), Money(income))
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
            PeriodTotals(Money(expense), Money(income))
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
        val id = if (pocket.id > 0L) pocket.id else nextId++
        if (id >= nextId) nextId = id + 1L
        val stored = pocket.copy(id = id)
        pockets.value = (pockets.value + stored).sortedBy { it.sortOrder }
        return AppResult.Success(stored)
    }

    override suspend fun update(pocket: Pocket): AppResult<Pocket> {
        pockets.value = pockets.value.map { if (it.id == pocket.id) pocket else it }.sortedBy { it.sortOrder }
        return AppResult.Success(pocket)
    }

    override suspend fun archive(id: Long): AppResult<Unit> {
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
        val order = orderedIds.withIndex().associate { (i, id) -> id to i }
        pockets.value =
            pockets.value.map { p -> order[p.id]?.let { p.copy(sortOrder = it) } ?: p }.sortedBy { it.sortOrder }
        return AppResult.Success(Unit)
    }

    override suspend fun hasTransactions(pocketId: Long): Boolean =
        transactionRepository.snapshot().any { it.pocketId == pocketId || it.toPocketId == pocketId }

    private fun computeBalance(
        pocket: Pocket,
        txns: List<Transaction>,
    ): Money {
        var bal = pocket.initialBalance.amountVnd
        for (tx in txns) {
            when (tx.type) {
                TransactionType.INCOME -> {
                    if (tx.pocketId == pocket.id) bal += tx.amount.amountVnd
                }

                TransactionType.EXPENSE -> {
                    if (tx.pocketId == pocket.id) bal -= tx.amount.amountVnd
                }

                TransactionType.TRANSFER -> {
                    if (tx.pocketId == pocket.id) bal -= tx.amount.amountVnd
                    if (tx.toPocketId == pocket.id) bal += tx.amount.amountVnd
                }

                TransactionType.ADJUSTMENT -> {
                    if (tx.pocketId == pocket.id) bal += tx.amount.amountVnd
                }
            }
        }
        return Money(bal)
    }
}

class FakeAppCategoryRepository(
    private val transactionRepository: FakeAppTransactionRepository,
) : CategoryRepository {
    private val categories = MutableStateFlow<List<Category>>(emptyList())
    private var nextId = 1L

    fun seed(initial: List<Category>) {
        categories.value = initial.sortedBy { it.sortOrder }
        nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L
    }

    override fun observeVisible(kind: CategoryKind): Flow<List<Category>> =
        categories.map { list -> list.filter { !it.isHidden && it.kind == kind }.sortedBy { it.sortOrder } }

    override fun observeAll(kind: CategoryKind?): Flow<List<Category>> =
        categories.map { list -> list.filter { kind == null || it.kind == kind }.sortedBy { it.sortOrder } }

    override suspend fun getById(id: Long): Category? = categories.value.firstOrNull { it.id == id }

    override suspend fun insert(category: Category): AppResult<Category> {
        val id = if (category.id > 0L) category.id else nextId++
        if (id >= nextId) nextId = id + 1L
        val stored = category.copy(id = id)
        categories.value = (categories.value + stored).sortedBy { it.sortOrder }
        return AppResult.Success(stored)
    }

    override suspend fun update(category: Category): AppResult<Category> {
        categories.value =
            categories.value.map { if (it.id == category.id) category else it }.sortedBy { it.sortOrder }
        return AppResult.Success(category)
    }

    override suspend fun updateSortOrders(orderedIds: List<Long>): AppResult<Unit> {
        val order = orderedIds.withIndex().associate { (i, id) -> id to i }
        categories.value =
            categories.value
                .map { c -> order[c.id]?.let { c.copy(sortOrder = it) } ?: c }
                .sortedBy { it.sortOrder }
        return AppResult.Success(Unit)
    }

    override suspend fun deleteReplacingCategory(
        targetId: Long,
        replacementId: Long?,
    ): AppResult<Unit> {
        transactionRepository.reassignCategory(targetId, replacementId)
        categories.value = categories.value.filterNot { it.id == targetId }
        return AppResult.Success(Unit)
    }

    override suspend fun mergeCategories(
        sourceId: Long,
        targetId: Long,
    ): AppResult<Unit> = deleteReplacingCategory(sourceId, targetId)

    override suspend fun countTransactions(categoryId: Long): Int =
        transactionRepository.snapshot().count { it.categoryId == categoryId }
}

class FakeAppDayMarkRepository : DayMarkRepository {
    private val marks = MutableStateFlow<Map<Long, DayMark>>(emptyMap())

    override fun observeByRange(
        startEpochDay: Long,
        endEpochDay: Long,
    ): Flow<List<DayMark>> =
        marks.map { m ->
            m.values
                .filter { it.dateEpochDay in startEpochDay..endEpochDay }
                .sortedBy { it.dateEpochDay }
        }

    override suspend fun get(epochDay: Long): DayMark? = marks.value[epochDay]

    override suspend fun setNoSpend(
        epochDay: Long,
        createdAtMillis: Long,
    ): AppResult<DayMark> {
        val mark = DayMark(epochDay, DayMarkKind.NO_SPEND, createdAtMillis)
        marks.value = marks.value + (epochDay to mark)
        return AppResult.Success(mark)
    }

    override suspend fun delete(epochDay: Long): AppResult<Unit> {
        marks.value = marks.value - epochDay
        return AppResult.Success(Unit)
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

    val foodCategory =
        Category(
            id = 1L,
            name = "Ăn uống",
            iconKey = "restaurant",
            colorIndex = 0,
            kind = CategoryKind.EXPENSE,
            sortOrder = 0,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val coffeeCategory =
        Category(
            id = 2L,
            name = "Cà phê",
            iconKey = "coffee",
            colorIndex = 1,
            kind = CategoryKind.EXPENSE,
            sortOrder = 1,
            isHidden = false,
            createdAtMillis = 1_000L,
        )

    val salaryCategory =
        Category(
            id = 11L,
            name = "Lương",
            iconKey = "payments",
            colorIndex = 0,
            kind = CategoryKind.INCOME,
            sortOrder = 0,
            isHidden = false,
            createdAtMillis = 1_000L,
        )
}
