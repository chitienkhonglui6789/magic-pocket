package com.magicpocket.app.feature.stats

import app.cash.turbine.test
import com.magicpocket.app.R
import com.magicpocket.app.testutil.AppTestClock
import com.magicpocket.app.testutil.AppTestFixtures
import com.magicpocket.app.testutil.FakeAppCategoryRepository
import com.magicpocket.app.testutil.FakeAppDayMarkRepository
import com.magicpocket.app.testutil.FakeAppPocketRepository
import com.magicpocket.app.testutil.FakeAppPreferencesRepository
import com.magicpocket.app.testutil.FakeAppTransactionRepository
import com.magicpocket.app.testutil.MainDispatcherRule
import com.magicpocket.app.ui.components.UiText
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.Insight
import com.magicpocket.domain.model.InsightType
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.WeeklyAction
import com.magicpocket.domain.repository.PeriodTotals
import com.magicpocket.domain.repository.TransactionRepository
import com.magicpocket.domain.usecase.GetMonthlyStats
import com.magicpocket.domain.usecase.GetWeeklyRecap
import com.magicpocket.domain.usecase.SyncBudgetAlertState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.LocalDateTime
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var clock: AppTestClock
    private lateinit var txnRepo: FakeAppTransactionRepository
    private lateinit var pocketRepo: FakeAppPocketRepository
    private lateinit var categoryRepo: FakeAppCategoryRepository
    private lateinit var dayMarkRepo: FakeAppDayMarkRepository
    private lateinit var prefsRepo: FakeAppPreferencesRepository

    @Before
    fun setUp() {
        clock = AppTestClock()
        txnRepo = FakeAppTransactionRepository()
        pocketRepo = FakeAppPocketRepository(txnRepo)
        categoryRepo = FakeAppCategoryRepository(txnRepo)
        dayMarkRepo = FakeAppDayMarkRepository()
        prefsRepo = FakeAppPreferencesRepository()

        pocketRepo.seed(listOf(AppTestFixtures.cashPocket, AppTestFixtures.bankPocket))
        categoryRepo.seed(
            listOf(
                AppTestFixtures.foodCategory,
                AppTestFixtures.coffeeCategory,
                AppTestFixtures.salaryCategory,
            ),
        )
    }

    private fun createViewModel(openRecapImmediately: Boolean = false): StatsViewModel =
        StatsViewModel(
            openRecapImmediately = openRecapImmediately,
            getMonthlyStats = GetMonthlyStats(txnRepo, categoryRepo, prefsRepo, clock),
            getWeeklyRecap = GetWeeklyRecap(txnRepo, dayMarkRepo, categoryRepo, pocketRepo, prefsRepo, clock),
            syncBudgetAlertState = SyncBudgetAlertState(txnRepo, prefsRepo, clock),
            transactionRepository = txnRepo,
            categoryRepository = categoryRepo,
            dayMarkRepository = dayMarkRepo,
            preferencesRepository = prefsRepo,
            clock = clock,
        )

    @Test
    fun `navigates months computes Expense Income Net MoM percent and updates budget via SyncBudgetAlertState`() =
        runTest {
            val zone = clock.zoneId()
            val febMillis =
                LocalDateTime
                    .of(2026, 2, 10, 12, 0)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
            val marMillis =
                LocalDateTime
                    .of(2026, 3, 18, 12, 0)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

            txnRepo.seed(
                listOf(
                    Transaction(
                        1L,
                        TransactionType.EXPENSE,
                        Money(1_000_000L),
                        1L,
                        1L,
                        null,
                        null,
                        febMillis,
                        febMillis,
                        febMillis,
                    ),
                    Transaction(
                        2L,
                        TransactionType.EXPENSE,
                        Money(1_200_000L),
                        1L,
                        1L,
                        null,
                        null,
                        marMillis,
                        marMillis,
                        marMillis,
                    ),
                    Transaction(
                        3L,
                        TransactionType.INCOME,
                        Money(5_000_000L),
                        11L,
                        2L,
                        null,
                        null,
                        marMillis,
                        marMillis,
                        marMillis,
                    ),
                    Transaction(
                        4L,
                        TransactionType.TRANSFER,
                        Money(500_000L),
                        null,
                        2L,
                        1L,
                        null,
                        marMillis,
                        marMillis,
                        marMillis,
                    ),
                    Transaction(
                        5L,
                        TransactionType.ADJUSTMENT,
                        Money(100_000L),
                        null,
                        1L,
                        null,
                        null,
                        marMillis,
                        marMillis,
                        marMillis,
                    ),
                ),
            )
            prefsRepo.update {
                AppPreferences(
                    monthlyBudget = Money(1_000_000L),
                    budgetAlerted = mapOf("2026-03" to setOf(80, 100)),
                )
            }

            val vm = createViewModel()
            runCurrent()

            val marState = vm.uiState.value
            assertEquals(YearMonth.of(2026, 3), marState.selectedMonth)
            assertFalse(marState.canGoNextMonth)
            assertEquals(Money(1_200_000L), marState.monthlyStats?.totalExpense)
            assertEquals(Money(5_000_000L), marState.monthlyStats?.totalIncome)
            assertEquals(Money(3_800_000L), marState.monthlyStats?.net)
            assertEquals(20, marState.monthlyStats?.expenseChangePercent)

            // Cannot go forward past currentMonth
            vm.onEvent(StatsEvent.NextMonth)
            runCurrent()
            assertEquals(YearMonth.of(2026, 3), vm.uiState.value.selectedMonth)

            // Navigate to Feb
            vm.onEvent(StatsEvent.PrevMonth)
            runCurrent()
            assertEquals(YearMonth.of(2026, 2), vm.uiState.value.selectedMonth)
            assertTrue(vm.uiState.value.canGoNextMonth)
            assertEquals(
                Money(1_000_000L),
                vm.uiState.value.monthlyStats
                    ?.totalExpense,
            )
            assertNull(
                vm.uiState.value.monthlyStats
                    ?.expenseChangePercent,
            )

            // Navigate back to Mar & raise budget -> SyncBudgetAlertState clears stale 100 & 80 flags
            vm.onEvent(StatsEvent.NextMonth)
            vm.effects.test {
                vm.onEvent(StatsEvent.SaveBudget(2_000_000L))
                runCurrent()
                val msg = awaitItem()
                assertTrue(msg is StatsEffect.ShowMessage)
                assertEquals(
                    R.string.stats_budget_saved,
                    ((msg as StatsEffect.ShowMessage).message as UiText.StringResource).resId,
                )
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(Money(2_000_000L), prefsRepo.getSnapshot().monthlyBudget)
            assertTrue(prefsRepo.getSnapshot().budgetAlerted["2026-03"].isNullOrEmpty())
        }

    @Test
    fun `openRecap resets recapIgnoredCount and widget tip dismisses cleanly`() =
        runTest {
            prefsRepo.update {
                AppPreferences(
                    savedEntryCount = 3,
                    widgetTipDismissed = false,
                    widgetPlaced = false,
                    recapIgnoredCount = 2,
                    lastRecapNotifiedEpochDay = 20_520L,
                )
            }

            val vm = createViewModel(openRecapImmediately = true)
            runCurrent()

            assertTrue(vm.uiState.value.isRecapExpanded)
            assertEquals(0, prefsRepo.getSnapshot().recapIgnoredCount)
            assertNull(prefsRepo.getSnapshot().lastRecapNotifiedEpochDay)
            assertTrue(vm.uiState.value.showWidgetTip)

            vm.onEvent(StatsEvent.DismissWidgetTip)
            runCurrent()
            assertTrue(prefsRepo.getSnapshot().widgetTipDismissed)
            assertFalse(vm.uiState.value.showWidgetTip)
        }

    @Test
    fun `uncategorized backlog insight counts uncategorized expenses older than 90-day lookback`() =
        runTest {
            val nowMillis = clock.nowMillis()
            val dayMillis = 86_400_000L
            val oldMillis = nowMillis - 100L * dayMillis
            val recentMillis = nowMillis - 10L * dayMillis

            val oldUncategorized =
                (1L..5L).map { id ->
                    Transaction(
                        id = id,
                        type = TransactionType.EXPENSE,
                        amount = Money(50_000L),
                        categoryId = null,
                        pocketId = 1L,
                        toPocketId = null,
                        note = null,
                        occurredAtMillis = oldMillis,
                        createdAtMillis = oldMillis,
                        updatedAtMillis = oldMillis,
                    )
                }
            val recentUncategorized =
                Transaction(
                    id = 6L,
                    type = TransactionType.EXPENSE,
                    amount = Money(30_000L),
                    categoryId = null,
                    pocketId = 1L,
                    toPocketId = null,
                    note = null,
                    occurredAtMillis = recentMillis,
                    createdAtMillis = recentMillis,
                    updatedAtMillis = recentMillis,
                )

            txnRepo.seed(oldUncategorized + recentUncategorized)

            val vm = createViewModel()
            runCurrent()

            val backlog =
                vm.uiState.value.insights
                    .filterIsInstance<Insight.UncategorizedBacklog>()
                    .singleOrNull()
            assertEquals(Insight.UncategorizedBacklog(count = 6), backlog)
        }

    @Test
    fun `shares single 90-day transaction query uses observeTotals and ignores insightsShown writes`() =
        runTest {
            val nowMillis = clock.nowMillis()
            val dayMillis = 86_400_000L
            val txns =
                (1L..6L).map { id ->
                    val occurred = nowMillis - (20L - id) * dayMillis
                    Transaction(
                        id = id,
                        type = TransactionType.EXPENSE,
                        amount = Money(40_000L),
                        categoryId = null,
                        pocketId = 1L,
                        toPocketId = null,
                        note = null,
                        occurredAtMillis = occurred,
                        createdAtMillis = occurred,
                        updatedAtMillis = occurred,
                    )
                }
            txnRepo.seed(txns)

            var observeByPeriodCalls = 0
            var observeTotalsCalls = 0
            var getPeriodTransactionsCalls = 0
            val spyRepo =
                object : TransactionRepository by txnRepo {
                    override fun observeByPeriod(
                        startMillis: Long,
                        endMillis: Long,
                    ): Flow<List<Transaction>> {
                        observeByPeriodCalls++
                        return txnRepo.observeByPeriod(startMillis, endMillis)
                    }

                    override fun observeTotals(
                        startMillis: Long,
                        endMillis: Long,
                    ): Flow<PeriodTotals> {
                        observeTotalsCalls++
                        return txnRepo.observeTotals(startMillis, endMillis)
                    }

                    override suspend fun getPeriodTransactions(
                        startMillis: Long,
                        endMillis: Long,
                    ): List<Transaction> {
                        getPeriodTransactionsCalls++
                        return txnRepo.getPeriodTransactions(startMillis, endMillis)
                    }
                }

            val vm =
                StatsViewModel(
                    openRecapImmediately = false,
                    getMonthlyStats = GetMonthlyStats(spyRepo, categoryRepo, prefsRepo, clock),
                    getWeeklyRecap = GetWeeklyRecap(spyRepo, dayMarkRepo, categoryRepo, pocketRepo, prefsRepo, clock),
                    syncBudgetAlertState = SyncBudgetAlertState(spyRepo, prefsRepo, clock),
                    transactionRepository = spyRepo,
                    categoryRepository = categoryRepo,
                    dayMarkRepository = dayMarkRepo,
                    preferencesRepository = prefsRepo,
                    clock = clock,
                )
            runCurrent()

            assertEquals(0, observeByPeriodCalls)
            assertEquals(1, observeTotalsCalls)
            assertEquals(1, getPeriodTransactionsCalls)
            assertTrue(
                vm.uiState.value.insights
                    .filterIsInstance<Insight.UncategorizedBacklog>()
                    .isNotEmpty(),
            )
            assertTrue(InsightType.UNCATEGORIZED_BACKLOG in prefsRepo.getSnapshot().insightsShown)
        }

    @Test
    fun `updating lastBackupAtMillis clears BackupData weekly action`() =
        runTest {
            val nowMillis = clock.nowMillis()
            val dayMillis = 86_400_000L
            val txns =
                (1L..55L).map { id ->
                    Transaction(
                        id = id,
                        type = TransactionType.EXPENSE,
                        amount = Money(20_000L),
                        categoryId = 1L,
                        pocketId = 2L,
                        toPocketId = null,
                        note = null,
                        occurredAtMillis = nowMillis - 2L * dayMillis + id * 1_000L,
                        createdAtMillis = nowMillis,
                        updatedAtMillis = nowMillis,
                    )
                } +
                    Transaction(
                        id = 99L,
                        type = TransactionType.ADJUSTMENT,
                        amount = Money(1_000L),
                        categoryId = null,
                        pocketId = 1L,
                        toPocketId = null,
                        note = null,
                        occurredAtMillis = nowMillis - 1_000L,
                        createdAtMillis = nowMillis,
                        updatedAtMillis = nowMillis,
                    )
            txnRepo.seed(txns)
            prefsRepo.update {
                AppPreferences(
                    installedAtMillis = nowMillis - 35L * dayMillis,
                    lastBackupAtMillis = null,
                )
            }

            val vm = createViewModel()
            runCurrent()

            val initialRecap = vm.uiState.value.weeklyRecap
            assertTrue(initialRecap?.recommendedAction is WeeklyAction.BackupData)

            prefsRepo.update { it.copy(lastBackupAtMillis = nowMillis) }
            runCurrent()

            val updatedRecap = vm.uiState.value.weeklyRecap
            assertNull(updatedRecap?.recommendedAction)
        }

    @Test
    fun `categorizing uncategorized income refreshes insights and weeklyRecap uncategorizedCount`() =
        runTest {
            val nowMillis = clock.nowMillis()
            val dayMillis = 86_400_000L
            val oldExpense =
                Transaction(
                    id = 1L,
                    type = TransactionType.EXPENSE,
                    amount = Money(50_000L),
                    categoryId = 1L,
                    pocketId = 1L,
                    toPocketId = null,
                    note = null,
                    occurredAtMillis = nowMillis - 20L * dayMillis,
                    createdAtMillis = nowMillis - 20L * dayMillis,
                    updatedAtMillis = nowMillis - 20L * dayMillis,
                )
            val uncategorizedIncomes =
                (2L..6L).map { id ->
                    Transaction(
                        id = id,
                        type = TransactionType.INCOME,
                        amount = Money(100_000L),
                        categoryId = null,
                        pocketId = 2L,
                        toPocketId = null,
                        note = null,
                        occurredAtMillis = nowMillis,
                        createdAtMillis = nowMillis,
                        updatedAtMillis = nowMillis,
                    )
                }
            txnRepo.seed(listOf(oldExpense) + uncategorizedIncomes)

            val vm = createViewModel()
            runCurrent()

            val initialRecap = vm.uiState.value.weeklyRecap
            assertEquals(5, initialRecap?.uncategorizedCount)
            assertEquals(
                Insight.UncategorizedBacklog(5),
                vm.uiState.value.insights
                    .filterIsInstance<Insight.UncategorizedBacklog>()
                    .singleOrNull(),
            )

            txnRepo.bulkAssignCategory(listOf(2L), 11L)
            runCurrent()

            val updatedRecap = vm.uiState.value.weeklyRecap
            assertEquals(4, updatedRecap?.uncategorizedCount)
            assertTrue(
                vm.uiState.value.insights
                    .filterIsInstance<Insight.UncategorizedBacklog>()
                    .isEmpty(),
            )
        }
}
