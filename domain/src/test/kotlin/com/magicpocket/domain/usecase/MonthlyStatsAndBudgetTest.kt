package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.BudgetEvaluator
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.testutil.DomainTestFixtures
import com.magicpocket.domain.testutil.FakeCategoryRepository
import com.magicpocket.domain.testutil.FakePocketRepository
import com.magicpocket.domain.testutil.FakePreferencesRepository
import com.magicpocket.domain.testutil.FakeTransactionRepository
import com.magicpocket.domain.testutil.TestClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthlyStatsAndBudgetTest {
    private lateinit var clock: TestClock
    private lateinit var txnRepo: FakeTransactionRepository
    private lateinit var pocketRepo: FakePocketRepository
    private lateinit var categoryRepo: FakeCategoryRepository
    private lateinit var prefsRepo: FakePreferencesRepository
    private lateinit var addTransaction: AddTransaction
    private lateinit var updateTransaction: UpdateTransaction
    private lateinit var deleteTransaction: DeleteTransaction
    private lateinit var restoreDeletedTransaction: RestoreDeletedTransaction
    private lateinit var getMonthlyStats: GetMonthlyStats
    private lateinit var syncBudgetAlertState: SyncBudgetAlertState

    @Before
    fun setUp() {
        clock = TestClock()
        txnRepo = FakeTransactionRepository()
        pocketRepo = FakePocketRepository(txnRepo)
        categoryRepo = FakeCategoryRepository(txnRepo)
        prefsRepo = FakePreferencesRepository()

        pocketRepo.seed(listOf(DomainTestFixtures.cashPocket, DomainTestFixtures.bankPocket))
        categoryRepo.seed(DomainTestFixtures.defaultCategories)

        addTransaction = AddTransaction(txnRepo, pocketRepo, categoryRepo, prefsRepo, clock)
        updateTransaction = UpdateTransaction(txnRepo, pocketRepo, categoryRepo, prefsRepo, clock)
        deleteTransaction = DeleteTransaction(txnRepo, prefsRepo, clock)
        restoreDeletedTransaction = RestoreDeletedTransaction(txnRepo, prefsRepo, clock)
        getMonthlyStats = GetMonthlyStats(txnRepo, categoryRepo, prefsRepo, clock)
        syncBudgetAlertState = SyncBudgetAlertState(txnRepo, prefsRepo, clock)
    }

    @Test
    fun `monthlyStats excludes transfer and adjustment and separates uncategorized expenses`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 15, 10, 0, 0)
            val marchMillis = clock.nowMillis()

            txnRepo.seed(
                listOf(
                    DomainTestFixtures.txn(
                        1L,
                        TransactionType.EXPENSE,
                        200_000L,
                        1L,
                        1L,
                        occurredAtMillis = marchMillis,
                    ),
                    DomainTestFixtures.txn(
                        2L,
                        TransactionType.EXPENSE,
                        100_000L,
                        null,
                        1L,
                        occurredAtMillis = marchMillis,
                    ),
                    DomainTestFixtures.txn(
                        3L,
                        TransactionType.INCOME,
                        1_000_000L,
                        11L,
                        2L,
                        occurredAtMillis = marchMillis,
                    ),
                    DomainTestFixtures.txn(
                        4L,
                        TransactionType.TRANSFER,
                        500_000L,
                        null,
                        2L,
                        toPocketId = 1L,
                        occurredAtMillis = marchMillis,
                    ),
                    DomainTestFixtures.txn(
                        5L,
                        TransactionType.ADJUSTMENT,
                        400_000L,
                        null,
                        1L,
                        occurredAtMillis = marchMillis,
                    ),
                    DomainTestFixtures.txn(
                        6L,
                        TransactionType.ADJUSTMENT,
                        -250_000L,
                        null,
                        1L,
                        occurredAtMillis = marchMillis,
                    ),
                ),
            )

            val stats = getMonthlyStats(YearMonth.of(2026, 3))
            assertEquals(Money(300_000L), stats.totalExpense)
            assertEquals(Money(1_000_000L), stats.totalIncome)
            assertEquals(Money(700_000L), stats.net)
            assertNull(stats.expenseChangePercent)
            assertEquals(2, stats.categoryBreakdown.size)
            assertEquals(1L, stats.categoryBreakdown[0].category?.id)
            assertEquals(Money(200_000L), stats.categoryBreakdown[0].total)
            assertNull(stats.categoryBreakdown[1].category)
            assertEquals(Money(100_000L), stats.categoryBreakdown[1].total)
        }

    @Test
    fun `budgetStatus computes dailyAllowance across 28 29 30 31 day months last day and overspend`() =
        runTest {
            val budget = Money(3_100_000L)

            // 28-day month (Feb 2026), day 1 -> 28 days left
            val feb28 =
                BudgetEvaluator.computeBudgetStatus(
                    budget,
                    Money(1_000_000L),
                    YearMonth.of(2026, 2),
                    LocalDate.of(2026, 2, 1),
                )
            assertEquals(28, feb28.daysLeftInclusive)
            // 2_100_000 / 28 = 75_000
            assertEquals(Money(75_000L), feb28.dailyAllowance)

            // 29-day leap month (Feb 2024), day 1 -> 29 days left, floored to 1_000
            val feb29 =
                BudgetEvaluator.computeBudgetStatus(
                    budget,
                    Money(1_000_000L),
                    YearMonth.of(2024, 2),
                    LocalDate.of(2024, 2, 1),
                )
            assertEquals(29, feb29.daysLeftInclusive)
            // 2_100_000 / 29 = 72_413 -> floored 72_000
            assertEquals(Money(72_000L), feb29.dailyAllowance)

            // 30-day month (Apr 2026), day 21 -> 10 days left
            val apr30 =
                BudgetEvaluator.computeBudgetStatus(
                    budget,
                    Money(2_095_000L),
                    YearMonth.of(2026, 4),
                    LocalDate.of(2026, 4, 21),
                )
            assertEquals(10, apr30.daysLeftInclusive)
            // 1_005_000 / 10 = 100_500 -> floored 100_000
            assertEquals(Money(100_000L), apr30.dailyAllowance)

            // 31-day month (Mar 2026), last day -> 1 day left
            val marLast =
                BudgetEvaluator.computeBudgetStatus(
                    budget,
                    Money(2_500_000L),
                    YearMonth.of(2026, 3),
                    LocalDate.of(2026, 3, 31),
                )
            assertEquals(1, marLast.daysLeftInclusive)
            assertEquals(Money(600_000L), marLast.dailyAllowance)
            assertNull(marLast.overspentAmount)

            // Exact 100% and overspend
            val overspent =
                BudgetEvaluator.computeBudgetStatus(
                    budget,
                    Money(3_350_000L),
                    YearMonth.of(2026, 3),
                    LocalDate.of(2026, 3, 20),
                )
            assertNull(overspent.dailyAllowance)
            assertEquals(Money(250_000L), overspent.overspentAmount)
            assertEquals(108, overspent.percentUsed)
        }

    @Test
    fun `budget threshold 80 and 100 crossing jumping and clearing on edit delete restore sync`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 10, 12, 0, 0)
            prefsRepo.update { AppPreferences(monthlyBudget = Money(1_000_000L)) }

            // 1) Below 80% -> null
            val t1 =
                (
                    addTransaction(
                        AddTransactionRequest(TransactionType.EXPENSE, Money(500_000L), 1L, 1L),
                    ) as AppResult.Success
                ).value
            assertNull(t1.crossedBudgetThreshold)

            // 2) Cross 80% -> 80
            val t2 =
                (
                    addTransaction(
                        AddTransactionRequest(TransactionType.EXPENSE, Money(350_000L), 1L, 1L),
                    ) as AppResult.Success
                ).value
            assertEquals(80, t2.crossedBudgetThreshold)
            assertEquals(setOf(80), prefsRepo.getSnapshot().budgetAlerted["2026-03"])

            // 3) Another expense still below 100% -> null (80 not repeated)
            val t3 =
                (
                    addTransaction(
                        AddTransactionRequest(TransactionType.EXPENSE, Money(50_000L), 1L, 1L),
                    ) as AppResult.Success
                ).value
            assertNull(t3.crossedBudgetThreshold)

            // 4) Edit t3 down so total < 80% (500k + 350k -> delete t3, edit t2 to 200k = 700k)
            deleteTransaction(t3.transaction.id)
            updateTransaction(
                UpdateTransactionRequest(
                    id = t2.transaction.id,
                    type = TransactionType.EXPENSE,
                    amount = Money(200_000L),
                    categoryId = 1L,
                    pocketId = 1L,
                    occurredAtMillis = t2.transaction.occurredAtMillis,
                ),
            )
            assertTrue(prefsRepo.getSnapshot().budgetAlerted["2026-03"].isNullOrEmpty())

            // 5) Jump directly from 70% past 100% (add 400k -> 1_100k): marks BOTH 80 and 100, returns 100
            val t4 =
                (
                    addTransaction(
                        AddTransactionRequest(TransactionType.EXPENSE, Money(400_000L), 1L, 1L),
                    ) as AppResult.Success
                ).value
            assertEquals(100, t4.crossedBudgetThreshold)
            assertEquals(setOf(80, 100), prefsRepo.getSnapshot().budgetAlerted["2026-03"])

            // 6) Delete t4 -> total drops back to 70% -> clears both 80 and 100
            deleteTransaction(t4.transaction.id)
            assertTrue(prefsRepo.getSnapshot().budgetAlerted["2026-03"].isNullOrEmpty())

            // 7) Restore t4 -> re-crosses 100%
            val restored = (restoreDeletedTransaction(t4.transaction) as AppResult.Success).value
            assertEquals(100, restored.crossedBudgetThreshold)
            assertEquals(setOf(80, 100), prefsRepo.getSnapshot().budgetAlerted["2026-03"])

            // 8) Raise budget in settings via SyncBudgetAlertState to 1_300_000 (1_100k = 84.6%) -> clears 100, keeps 80
            syncBudgetAlertState(Money(1_300_000L))
            assertEquals(setOf(80), prefsRepo.getSnapshot().budgetAlerted["2026-03"])

            // 9) Raise budget to 2_000_000 (55%) -> clears 80 as well
            syncBudgetAlertState(Money(2_000_000L))
            assertTrue(prefsRepo.getSnapshot().budgetAlerted["2026-03"].isNullOrEmpty())
        }

    @Test
    fun `monthlyStats aggregates category spend counts shareFraction and MoM using repository aggregates`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 15, 10, 0, 0)
            val febMillis =
                java.time.LocalDateTime
                    .of(2026, 2, 10, 12, 0)
                    .atZone(clock.zoneId())
                    .toInstant()
                    .toEpochMilli()
            val marMillis = clock.nowMillis()

            txnRepo.seed(
                listOf(
                    DomainTestFixtures.txn(
                        1L,
                        TransactionType.EXPENSE,
                        500_000L,
                        1L,
                        1L,
                        occurredAtMillis = febMillis,
                    ),
                    DomainTestFixtures.txn(
                        2L,
                        TransactionType.EXPENSE,
                        450_000L,
                        1L,
                        1L,
                        occurredAtMillis = marMillis,
                    ),
                    DomainTestFixtures.txn(
                        3L,
                        TransactionType.EXPENSE,
                        150_000L,
                        1L,
                        1L,
                        occurredAtMillis = marMillis,
                    ),
                    DomainTestFixtures.txn(
                        4L,
                        TransactionType.EXPENSE,
                        300_000L,
                        2L,
                        1L,
                        occurredAtMillis = marMillis,
                    ),
                    DomainTestFixtures.txn(
                        5L,
                        TransactionType.EXPENSE,
                        100_000L,
                        null,
                        1L,
                        occurredAtMillis = marMillis,
                    ),
                ),
            )

            val stats = getMonthlyStats(YearMonth.of(2026, 3))
            assertEquals(Money(1_000_000L), stats.totalExpense)
            assertEquals(Money(500_000L), stats.previousMonthExpense)
            assertEquals(100, stats.expenseChangePercent)
            assertEquals(3, stats.categoryBreakdown.size)

            assertEquals(1L, stats.categoryBreakdown[0].category?.id)
            assertEquals(Money(600_000L), stats.categoryBreakdown[0].total)
            assertEquals(2, stats.categoryBreakdown[0].count)
            assertEquals(0.6f, stats.categoryBreakdown[0].shareFraction, 0.001f)

            assertEquals(2L, stats.categoryBreakdown[1].category?.id)
            assertEquals(Money(300_000L), stats.categoryBreakdown[1].total)
            assertEquals(1, stats.categoryBreakdown[1].count)
            assertEquals(0.3f, stats.categoryBreakdown[1].shareFraction, 0.001f)

            assertNull(stats.categoryBreakdown[2].category)
            assertEquals(Money(100_000L), stats.categoryBreakdown[2].total)
            assertEquals(1, stats.categoryBreakdown[2].count)
            assertEquals(0.1f, stats.categoryBreakdown[2].shareFraction, 0.001f)
        }
}
