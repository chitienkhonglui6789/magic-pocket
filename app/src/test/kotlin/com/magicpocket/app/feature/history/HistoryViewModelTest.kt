package com.magicpocket.app.feature.history

import app.cash.turbine.test
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.AppTestFixtures
import com.magicpocket.app.testutil.FakeAppCategoryRepository
import com.magicpocket.app.testutil.FakeAppDayMarkRepository
import com.magicpocket.app.testutil.FakeAppPocketRepository
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.FakeAppTransactionRepository
import com.magicpocket.app.testutil.FakeBudgetAlertNotifier
import com.magicpocket.app.testutil.FakeShortcutRefreshHook
import com.magicpocket.app.testutil.FakeWidgetRefreshHook
import com.magicpocket.app.testutil.MainDispatcherRule
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.usecase.DeleteTransaction
import com.magicpocket.domain.usecase.RestoreDeletedTransaction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var clock: AppTestClock
    private lateinit var txnRepo: FakeAppTransactionRepository
    private lateinit var pocketRepo: FakeAppPocketRepository
    private lateinit var categoryRepo: FakeAppCategoryRepository
    private lateinit var dayMarkRepo: FakeAppDayMarkRepository
    private lateinit var prefsRepo: FakeAppPreferencesRepository
    private lateinit var widgetHook: FakeWidgetRefreshHook
    private lateinit var shortcutHook: FakeShortcutRefreshHook
    private lateinit var budgetNotifier: FakeBudgetAlertNotifier

    @Before
    fun setUp() {
        clock = AppTestClock()
        txnRepo = FakeAppTransactionRepository()
        pocketRepo = FakeAppPocketRepository(txnRepo)
        categoryRepo = FakeAppCategoryRepository(txnRepo)
        dayMarkRepo = FakeAppDayMarkRepository()
        prefsRepo = FakeAppPreferencesRepository()
        widgetHook = FakeWidgetRefreshHook()
        shortcutHook = FakeShortcutRefreshHook()
        budgetNotifier = FakeBudgetAlertNotifier()

        pocketRepo.seed(listOf(AppTestFixtures.cashPocket, AppTestFixtures.bankPocket))
        categoryRepo.seed(
            listOf(
                AppTestFixtures.foodCategory,
                AppTestFixtures.coffeeCategory,
                AppTestFixtures.salaryCategory,
            ),
        )
    }

    private fun createViewModel(
        args: HistoryRouteArgs = HistoryRouteArgs(),
        openQuickCategorize: Boolean = false,
    ): HistoryViewModel =
        HistoryViewModel(
            initialArgs = args,
            openQuickCategorizeImmediately = openQuickCategorize,
            transactionRepository = txnRepo,
            categoryRepository = categoryRepo,
            pocketRepository = pocketRepo,
            dayMarkRepository = dayMarkRepo,
            preferencesRepository = prefsRepo,
            deleteTransactionUseCase = DeleteTransaction(txnRepo, prefsRepo, clock),
            restoreDeletedTransaction = RestoreDeletedTransaction(txnRepo, prefsRepo, clock),
            widgetRefreshHook = widgetHook,
            shortcutRefreshHook = shortcutHook,
            budgetAlertNotifier = budgetNotifier,
            clock = clock,
        )

    @Test
    fun `groups transactions by day excludes transfers from day expense total and deletes with exact-id undo`() =
        runTest {
            val zone = clock.zoneId()
            val mar18 =
                LocalDateTime
                    .of(2026, 3, 18, 9, 0)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
            val mar17 =
                LocalDateTime
                    .of(2026, 3, 17, 19, 0)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

            val t1 =
                Transaction(
                    id = 101L,
                    type = TransactionType.EXPENSE,
                    amount = Money(40_000L),
                    categoryId = 1L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "Phở bò",
                    occurredAtMillis = mar18,
                    createdAtMillis = mar18,
                    updatedAtMillis = mar18,
                )
            val t2 =
                Transaction(
                    id = 102L,
                    type = TransactionType.TRANSFER,
                    amount = Money(500_000L),
                    categoryId = null,
                    pocketId = 2L,
                    toPocketId = 1L,
                    note = "Rút ATM",
                    occurredAtMillis = mar18,
                    createdAtMillis = mar18,
                    updatedAtMillis = mar18,
                )
            val t3 =
                Transaction(
                    id = 103L,
                    type = TransactionType.EXPENSE,
                    amount = Money(25_000L),
                    categoryId = 2L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = "Cà phê",
                    occurredAtMillis = mar17,
                    createdAtMillis = mar17,
                    updatedAtMillis = mar17,
                )
            txnRepo.seed(listOf(t1, t2, t3))
            dayMarkRepo.setNoSpend(LocalDate.of(2026, 3, 18).toEpochDay(), mar18)

            val vm = createViewModel()
            runCurrent()

            val groups = vm.uiState.value.dayGroups
            assertEquals(2, groups.size)
            assertEquals(LocalDate.of(2026, 3, 18).toEpochDay(), groups[0].epochDay)
            assertEquals(Money(40_000L), groups[0].dayExpenseTotal)
            assertTrue(groups[0].hasNoSpendMark)
            assertEquals(2, groups[0].transactions.size)

            // Delete t1 and undo -> exact ID restored
            vm.effects.test {
                vm.onEvent(HistoryEvent.DeleteTransaction(t1))
                runCurrent()
                assertEquals(HistoryEffect.ShowDeletedUndoSnackbar, awaitItem())
                cancelAndIgnoreRemainingEvents()
            }
            assertNull(txnRepo.getById(101L))

            vm.onEvent(HistoryEvent.UndoDelete)
            runCurrent()
            val restored = txnRepo.getById(101L)
            assertNotNull(restored)
            assertEquals(t1, restored)
        }

    @Test
    fun `search query and multi-filter narrow results and resetFilter preserves query`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    Transaction(
                        1L,
                        TransactionType.EXPENSE,
                        Money(30_000L),
                        2L,
                        1L,
                        null,
                        "Cà phê Highlands",
                        now,
                        now,
                        now,
                    ),
                    Transaction(
                        2L,
                        TransactionType.EXPENSE,
                        Money(50_000L),
                        1L,
                        2L,
                        null,
                        "Cơm trưa",
                        now,
                        now,
                        now,
                    ),
                    Transaction(
                        3L,
                        TransactionType.INCOME,
                        Money(1_000_000L),
                        11L,
                        2L,
                        null,
                        "Lương tháng",
                        now,
                        now,
                        now,
                    ),
                ),
            )

            val vm = createViewModel()
            runCurrent()
            assertEquals(
                3,
                vm.uiState.value.dayGroups
                    .sumOf { it.transactions.size },
            )

            vm.onEvent(HistoryEvent.SearchQueryChanged("highlands"))
            runCurrent()
            val searchItems =
                vm.uiState.value.dayGroups
                    .flatMap { it.transactions }
            assertEquals(1, searchItems.size)
            assertEquals(1L, searchItems.first().transaction.id)

            vm.onEvent(HistoryEvent.SearchQueryChanged(""))
            vm.onEvent(
                HistoryEvent.ApplyFilter(
                    filter = TransactionFilter(pocketId = 2L, type = TransactionType.INCOME),
                    preset = DateRangePreset.THIS_MONTH,
                ),
            )
            runCurrent()
            val filtered =
                vm.uiState.value.dayGroups
                    .flatMap { it.transactions }
            assertEquals(1, filtered.size)
            assertEquals(3L, filtered.first().transaction.id)
            assertTrue(vm.uiState.value.hasAnyFilterActive)

            vm.onEvent(HistoryEvent.SearchQueryChanged("Lương"))
            vm.onEvent(HistoryEvent.ResetFilter)
            runCurrent()
            assertEquals("Lương", vm.uiState.value.filter.query)
            assertEquals(DateRangePreset.ALL, vm.uiState.value.datePreset)
        }

    @Test
    fun `quickCategorize offers MP-302 bulk apply for 3+ matching normalized notes and supports undo`() =
        runTest {
            val now = clock.nowMillis()
            txnRepo.seed(
                listOf(
                    Transaction(
                        1L,
                        TransactionType.EXPENSE,
                        Money(25_000L),
                        null,
                        1L,
                        null,
                        "Cà phê sáng",
                        now,
                        now,
                        now,
                    ),
                    Transaction(
                        2L,
                        TransactionType.EXPENSE,
                        Money(25_000L),
                        null,
                        1L,
                        null,
                        "ca phe sang",
                        now - 1000L,
                        now,
                        now,
                    ),
                    Transaction(
                        3L,
                        TransactionType.EXPENSE,
                        Money(30_000L),
                        null,
                        1L,
                        null,
                        "CÀ PHÊ SÁNG",
                        now - 2000L,
                        now,
                        now,
                    ),
                    Transaction(
                        4L,
                        TransactionType.EXPENSE,
                        Money(40_000L),
                        null,
                        1L,
                        null,
                        "Ăn trưa",
                        now - 3000L,
                        now,
                        now,
                    ),
                ),
            )

            val vm = createViewModel(openQuickCategorize = true)
            runCurrent()

            assertEquals(4, vm.uiState.value.uncategorizedCount)
            assertEquals(
                1L,
                vm.uiState.value.quickCategorize.currentTransaction
                    ?.id,
            )

            // Assign category 2 to #1 -> 2 other matching normalized notes (#2, #3) -> bulkPrompt with totalCount = 3
            vm.onEvent(HistoryEvent.AssignQuickCategory(2L))
            runCurrent()

            val prompt = vm.uiState.value.quickCategorize.bulkPrompt
            assertNotNull(prompt)
            assertEquals(3, prompt?.totalCount)
            assertEquals(listOf(2L, 3L), prompt?.targetIds)

            // Confirm bulk categorize -> #2 and #3 also get category 2, leaving only #4 uncategorized
            vm.onEvent(HistoryEvent.ConfirmBulkCategorize)
            runCurrent()

            assertEquals(1, vm.uiState.value.uncategorizedCount)
            assertEquals(
                4L,
                vm.uiState.value.quickCategorize.currentTransaction
                    ?.id,
            )
            assertEquals(2L, txnRepo.getById(1L)?.categoryId)
            assertEquals(2L, txnRepo.getById(2L)?.categoryId)
            assertEquals(2L, txnRepo.getById(3L)?.categoryId)

            // Undo last single quick categorization (#1)
            vm.onEvent(HistoryEvent.UndoQuickCategorize)
            runCurrent()
            assertNull(txnRepo.getById(1L)?.categoryId)
            assertEquals(2, vm.uiState.value.uncategorizedCount)
        }

    @Test
    fun `defers observeUncategorized until sheet opens and precomputes row subtitles`() =
        runTest {
            val zone = clock.zoneId()
            val mar18 =
                LocalDateTime
                    .of(2026, 3, 18, 9, 0)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

            txnRepo.seed(
                listOf(
                    Transaction(
                        id = 1L,
                        type = TransactionType.EXPENSE,
                        amount = Money(40_000L),
                        categoryId = null,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "Phở bò",
                        occurredAtMillis = mar18,
                        createdAtMillis = mar18,
                        updatedAtMillis = mar18,
                    ),
                    Transaction(
                        id = 2L,
                        type = TransactionType.EXPENSE,
                        amount = Money(20_000L),
                        categoryId = null,
                        pocketId = 1L,
                        toPocketId = null,
                        note = null,
                        occurredAtMillis = mar18 - 1_000L,
                        createdAtMillis = mar18,
                        updatedAtMillis = mar18,
                    ),
                    Transaction(
                        id = 3L,
                        type = TransactionType.TRANSFER,
                        amount = Money(500_000L),
                        categoryId = null,
                        pocketId = 2L,
                        toPocketId = 1L,
                        note = "Rút ATM",
                        occurredAtMillis = mar18 - 2_000L,
                        createdAtMillis = mar18,
                        updatedAtMillis = mar18,
                    ),
                    Transaction(
                        id = 4L,
                        type = TransactionType.TRANSFER,
                        amount = Money(100_000L),
                        categoryId = null,
                        pocketId = 2L,
                        toPocketId = 1L,
                        note = null,
                        occurredAtMillis = mar18 - 3_000L,
                        createdAtMillis = mar18,
                        updatedAtMillis = mar18,
                    ),
                ),
            )

            var uncategorizedObserveCount = 0
            val spyRepo =
                object : TransactionRepository by txnRepo {
                    override fun observeUncategorized(): Flow<List<Transaction>> =
                        txnRepo.observeUncategorized().onStart { uncategorizedObserveCount++ }
                }

            val vm =
                HistoryViewModel(
                    initialArgs = HistoryRouteArgs(),
                    openQuickCategorizeImmediately = false,
                    transactionRepository = spyRepo,
                    categoryRepository = categoryRepo,
                    pocketRepository = pocketRepo,
                    dayMarkRepository = dayMarkRepo,
                    preferencesRepository = prefsRepo,
                    deleteTransactionUseCase = DeleteTransaction(spyRepo, prefsRepo, clock),
                    restoreDeletedTransaction = RestoreDeletedTransaction(spyRepo, prefsRepo, clock),
                    widgetRefreshHook = widgetHook,
                    shortcutRefreshHook = shortcutHook,
                    budgetAlertNotifier = budgetNotifier,
                    clock = clock,
                )
            runCurrent()

            assertEquals(0, uncategorizedObserveCount)
            assertEquals(2, vm.uiState.value.uncategorizedCount)

            val itemsById =
                vm.uiState.value.dayGroups
                    .flatMap { it.transactions }
                    .associateBy { it.transaction.id }
            assertEquals("09:00 · Tiền mặt · Phở bò", itemsById[1L]?.subtitle)
            assertEquals("08:59 · Tiền mặt", itemsById[2L]?.subtitle)
            assertEquals("08:59 · Rút ATM", itemsById[3L]?.subtitle)
            assertEquals("08:59", itemsById[4L]?.subtitle)

            vm.onEvent(HistoryEvent.OpenQuickCategorize)
            runCurrent()

            assertEquals(1, uncategorizedObserveCount)
            assertEquals(
                1L,
                vm.uiState.value.quickCategorize.currentTransaction
                    ?.id,
            )
        }

    @Test
    fun `quickCategorize skip cycles through all pending transactions and advances index`() =
        runTest {
            val mar18 =
                LocalDateTime
                    .of(2026, 3, 18, 9, 0)
                    .atZone(clock.zoneId())
                    .toInstant()
                    .toEpochMilli()
            txnRepo.seed(
                listOf(
                    Transaction(
                        id = 1L,
                        type = TransactionType.EXPENSE,
                        amount = Money(25_000L),
                        categoryId = null,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "Morning",
                        occurredAtMillis = mar18,
                        createdAtMillis = mar18,
                        updatedAtMillis = mar18,
                    ),
                    Transaction(
                        id = 2L,
                        type = TransactionType.EXPENSE,
                        amount = Money(60_000L),
                        categoryId = null,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "Noon",
                        occurredAtMillis = mar18 - 1_000L,
                        createdAtMillis = mar18,
                        updatedAtMillis = mar18,
                    ),
                ),
            )

            val vm =
                HistoryViewModel(
                    initialArgs = HistoryRouteArgs(),
                    openQuickCategorizeImmediately = false,
                    transactionRepository = txnRepo,
                    categoryRepository = categoryRepo,
                    pocketRepository = pocketRepo,
                    dayMarkRepository = dayMarkRepo,
                    preferencesRepository = prefsRepo,
                    deleteTransactionUseCase = DeleteTransaction(txnRepo, prefsRepo, clock),
                    restoreDeletedTransaction = RestoreDeletedTransaction(txnRepo, prefsRepo, clock),
                    widgetRefreshHook = widgetHook,
                    shortcutRefreshHook = shortcutHook,
                    budgetAlertNotifier = budgetNotifier,
                    clock = clock,
                )
            runCurrent()

            vm.onEvent(HistoryEvent.OpenQuickCategorize)
            runCurrent()

            assertEquals(2, vm.uiState.value.quickCategorize.totalPendingCount)
            assertEquals(1, vm.uiState.value.quickCategorize.currentIndex)
            assertEquals(
                1L,
                vm.uiState.value.quickCategorize.currentTransaction
                    ?.id,
            )

            vm.onEvent(HistoryEvent.SkipQuickCategorize)
            runCurrent()

            assertEquals(2, vm.uiState.value.quickCategorize.currentIndex)
            assertEquals(
                2L,
                vm.uiState.value.quickCategorize.currentTransaction
                    ?.id,
            )

            vm.onEvent(HistoryEvent.SkipQuickCategorize)
            runCurrent()

            assertEquals(1, vm.uiState.value.quickCategorize.currentIndex)
            assertEquals(
                1L,
                vm.uiState.value.quickCategorize.currentTransaction
                    ?.id,
            )
        }

    @Test
    fun `sortByAmountDesc orders filtered history descending by amount`() =
        runTest {
            val mar18 =
                LocalDateTime
                    .of(2026, 3, 18, 10, 0)
                    .atZone(clock.zoneId())
                    .toInstant()
                    .toEpochMilli()
            txnRepo.seed(
                listOf(
                    Transaction(
                        id = 1L,
                        type = TransactionType.EXPENSE,
                        amount = Money(30_000L),
                        categoryId = 1L,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "Small",
                        occurredAtMillis = mar18,
                        createdAtMillis = mar18,
                        updatedAtMillis = mar18,
                    ),
                    Transaction(
                        id = 2L,
                        type = TransactionType.EXPENSE,
                        amount = Money(250_000L),
                        categoryId = 1L,
                        pocketId = 1L,
                        toPocketId = null,
                        note = "Large",
                        occurredAtMillis = mar18 - 1_000L,
                        createdAtMillis = mar18,
                        updatedAtMillis = mar18,
                    ),
                ),
            )

            val vm =
                HistoryViewModel(
                    initialArgs = HistoryRouteArgs(sortByAmountDesc = true),
                    openQuickCategorizeImmediately = false,
                    transactionRepository = txnRepo,
                    categoryRepository = categoryRepo,
                    pocketRepository = pocketRepo,
                    dayMarkRepository = dayMarkRepo,
                    preferencesRepository = prefsRepo,
                    deleteTransactionUseCase = DeleteTransaction(txnRepo, prefsRepo, clock),
                    restoreDeletedTransaction = RestoreDeletedTransaction(txnRepo, prefsRepo, clock),
                    widgetRefreshHook = widgetHook,
                    shortcutRefreshHook = shortcutHook,
                    budgetAlertNotifier = budgetNotifier,
                    clock = clock,
                )
            runCurrent()

            val orderedIds =
                vm.uiState.value.dayGroups
                    .flatMap { it.transactions }
                    .map { it.transaction.id }
            assertEquals(listOf(2L, 1L), orderedIds)
            assertTrue(vm.uiState.value.sortByAmountDesc)
        }
}
