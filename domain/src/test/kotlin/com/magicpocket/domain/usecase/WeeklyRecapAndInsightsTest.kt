package com.magicpocket.domain.usecase

import com.magicpocket.domain.logic.EvaluateInsights
import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.Insight
import com.magicpocket.domain.model.InsightType
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.model.WeeklyAction
import com.magicpocket.domain.testutil.DomainTestFixtures
import com.magicpocket.domain.testutil.FakeCategoryRepository
import com.magicpocket.domain.testutil.FakeDayMarkRepository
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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class WeeklyRecapAndInsightsTest {
    private val hcmZone = ZoneId.of("Asia/Ho_Chi_Minh")
    private lateinit var clock: TestClock
    private lateinit var txnRepo: FakeTransactionRepository
    private lateinit var dayMarkRepo: FakeDayMarkRepository
    private lateinit var categoryRepo: FakeCategoryRepository
    private lateinit var pocketRepo: FakePocketRepository
    private lateinit var prefsRepo: FakePreferencesRepository
    private lateinit var getWeeklyRecap: GetWeeklyRecap

    @Before
    fun setUp() {
        clock = TestClock(initialZoneId = hcmZone)
        txnRepo = FakeTransactionRepository()
        dayMarkRepo = FakeDayMarkRepository()
        categoryRepo = FakeCategoryRepository(txnRepo)
        pocketRepo = FakePocketRepository(txnRepo)
        prefsRepo = FakePreferencesRepository()

        pocketRepo.seed(listOf(DomainTestFixtures.cashPocket, DomainTestFixtures.bankPocket))
        categoryRepo.seed(DomainTestFixtures.defaultCategories)

        getWeeklyRecap =
            GetWeeklyRecap(
                transactionRepository = txnRepo,
                dayMarkRepository = dayMarkRepo,
                categoryRepository = categoryRepo,
                pocketRepository = pocketRepo,
                preferencesRepository = prefsRepo,
                clock = clock,
            )
    }

    @Test
    fun `empty week and zero previous week avoid division by zero`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 22, 20, 0, 0) // Sunday
            val emptyRecap = getWeeklyRecap()

            assertEquals(LocalDate.of(2026, 3, 16).toEpochDay(), emptyRecap.weekStartEpochDay)
            assertEquals(LocalDate.of(2026, 3, 22).toEpochDay(), emptyRecap.weekEndEpochDay)
            assertEquals(Money.ZERO, emptyRecap.weekExpense)
            assertEquals(Money.ZERO, emptyRecap.previousWeekExpense)
            assertNull(emptyRecap.changePercent)
            assertEquals(0, emptyRecap.recordedDaysCount)
            assertNull(emptyRecap.topInsight)

            // Add expense in current week while previous week stays 0 -> changePercent remains null
            txnRepo.seed(
                listOf(
                    DomainTestFixtures.txn(
                        id = 1L,
                        type = TransactionType.EXPENSE,
                        amountVnd = 100_000L,
                        categoryId = 1L,
                        pocketId = 1L,
                        occurredAtMillis = millisAt(2026, 3, 18, 12),
                    ),
                ),
            )
            val recapWithZeroPrev = getWeeklyRecap()
            assertEquals(Money(100_000L), recapWithZeroPrev.weekExpense)
            assertNull(recapWithZeroPrev.changePercent)
            assertEquals(1, recapWithZeroPrev.recordedDaysCount)
        }

    @Test
    fun `recordedDaysCount unions transactions and dayMarks without double counting`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 22, 20, 0, 0) // Week 2026-03-16..2026-03-22
            txnRepo.seed(
                listOf(
                    DomainTestFixtures.txn(
                        1L,
                        TransactionType.EXPENSE,
                        50_000L,
                        1L,
                        1L,
                        occurredAtMillis = millisAt(2026, 3, 16, 9),
                    ),
                    DomainTestFixtures.txn(
                        2L,
                        TransactionType.TRANSFER,
                        200_000L,
                        null,
                        2L,
                        toPocketId = 1L,
                        occurredAtMillis = millisAt(2026, 3, 17, 15),
                    ),
                ),
            )
            // DayMark on 2026-03-16 (same day as txn #1) and 2026-03-18 (no txn)
            dayMarkRepo.setNoSpend(LocalDate.of(2026, 3, 16).toEpochDay(), millisAt(2026, 3, 16, 21))
            dayMarkRepo.setNoSpend(LocalDate.of(2026, 3, 18).toEpochDay(), millisAt(2026, 3, 18, 21))

            val recap = getWeeklyRecap()
            assertEquals(Money(50_000L), recap.weekExpense)
            assertEquals(3, recap.recordedDaysCount)
        }

    @Test
    fun `recommendedAction follows strict priority Categorize then Reconcile then Backup`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 22, 20, 0, 0)
            val now = clock.nowMillis()
            val txns = mutableListOf<Transaction>()

            // 55 transactions in the last 10 days, 3 uncategorized, plus large cash expense 600k, and null backup
            for (i in 1..51) {
                txns +=
                    DomainTestFixtures.txn(
                        id = i.toLong(),
                        type = TransactionType.EXPENSE,
                        amountVnd = 20_000L,
                        categoryId = 1L,
                        pocketId = 2L,
                        occurredAtMillis = millisAt(2026, 3, 17, 12) + i * 1_000L,
                    )
            }
            txns +=
                DomainTestFixtures.txn(
                    52L,
                    TransactionType.EXPENSE,
                    600_000L,
                    1L,
                    1L,
                    occurredAtMillis = millisAt(2026, 3, 18, 12),
                )
            txns +=
                DomainTestFixtures.txn(
                    53L,
                    TransactionType.EXPENSE,
                    30_000L,
                    null,
                    1L,
                    occurredAtMillis = millisAt(2026, 3, 19, 12),
                )
            txns +=
                DomainTestFixtures.txn(
                    54L,
                    TransactionType.EXPENSE,
                    30_000L,
                    null,
                    1L,
                    occurredAtMillis = millisAt(2026, 3, 20, 12),
                )
            txns +=
                DomainTestFixtures.txn(
                    55L,
                    TransactionType.EXPENSE,
                    30_000L,
                    null,
                    1L,
                    occurredAtMillis = millisAt(2026, 3, 21, 12),
                )
            txnRepo.seed(txns)

            // Priority 1: Categorize (>= 3)
            assertEquals(WeeklyAction.Categorize(3), getWeeklyRecap().recommendedAction)

            // Assign category to one so uncategorized == 2 (< 3) -> Priority 2: ReconcileBalance (large cash expense)
            txnRepo.bulkAssignCategory(listOf(53L), 1L)
            assertEquals(WeeklyAction.ReconcileBalance(1L, "Tiền mặt"), getWeeklyRecap().recommendedAction)

            // Replace large cash expense with small bank expense & add recent adjustment -> Priority 3: BackupData
            txnRepo.update(
                DomainTestFixtures.txn(
                    52L,
                    TransactionType.EXPENSE,
                    50_000L,
                    1L,
                    2L,
                    occurredAtMillis = millisAt(2026, 3, 18, 12),
                ),
            )
            txnRepo.insert(
                DomainTestFixtures.txn(
                    56L,
                    TransactionType.ADJUSTMENT,
                    10_000L,
                    null,
                    1L,
                    occurredAtMillis =
                        now - 2L * 86_400_000L,
                ),
                preserveId = true,
            )
            prefsRepo.update { AppPreferences(lastBackupAtMillis = now - 35L * 86_400_000L) }

            val backupRecap = getWeeklyRecap()
            assertTrue(backupRecap.recommendedAction is WeeklyAction.BackupData)
            val action = backupRecap.recommendedAction as WeeklyAction.BackupData
            assertEquals(35, action.daysSinceLastBackup)
            assertEquals(56, action.newTransactionCount)
        }

    @Test
    fun `evaluateInsights enforces 14-day minimum data I1 I2 I3 thresholds max 2 and 14-day cooldown`() {
        val now = millisAt(2026, 3, 22, 20)
        val categoriesById = DomainTestFixtures.defaultCategories.associateBy { it.id }

        // Less than 14 days of data -> empty
        val shortTxns =
            (1..6).map { i ->
                DomainTestFixtures.txn(
                    id = i.toLong(),
                    type = TransactionType.EXPENSE,
                    amountVnd = 50_000L,
                    categoryId = null,
                    occurredAtMillis = now - 10L * 86_400_000L,
                )
            }
        assertTrue(
            EvaluateInsights
                .evaluate(
                    allTransactions = shortTxns,
                    categoriesById = categoriesById,
                    earliestDataMillis = now - 10L * 86_400_000L,
                    insightsShown = emptyMap(),
                    nowMillis = now,
                    zoneId = hcmZone,
                ).isEmpty(),
        )

        // Build >= 28 days of data triggering all 3 insights (I1 Coffee spike, I2 Saturday pattern, I3 5 uncategorized)
        val earliest = millisAt(2026, 2, 10, 10)
        val allTxns = mutableListOf<Transaction>()
        var id = 1L

        // Previous month MTD (Feb 10..22): Coffee = 200k
        allTxns +=
            DomainTestFixtures.txn(
                id++,
                TransactionType.EXPENSE,
                200_000L,
                2L,
                1L,
                occurredAtMillis = millisAt(2026, 2, 14, 9),
            )

        // Current month MTD (Mar 1..22): 5 Coffee txns totaling 620k (delta 420k >= 100k and +210% >= 30%)
        // Also put 2_000_000 on Saturday (2026-03-21) so Saturday >= 25% of total expense
        for (day in listOf(2, 5, 9, 12, 16)) {
            allTxns +=
                DomainTestFixtures.txn(
                    id++,
                    TransactionType.EXPENSE,
                    124_000L,
                    2L,
                    1L,
                    occurredAtMillis = millisAt(2026, 3, day, 9),
                )
        }
        val saturdayDate = LocalDate.of(2026, 3, 21)
        assertEquals(DayOfWeek.SATURDAY, saturdayDate.dayOfWeek)
        allTxns +=
            DomainTestFixtures.txn(
                id++,
                TransactionType.EXPENSE,
                1_500_000L,
                4L,
                1L,
                occurredAtMillis = millisAt(2026, 3, 21, 15),
            )

        // 5 uncategorized expenses
        for (i in 1..5) {
            allTxns +=
                DomainTestFixtures.txn(
                    id++,
                    TransactionType.EXPENSE,
                    10_000L,
                    null,
                    1L,
                    occurredAtMillis = millisAt(2026, 3, 18, 12),
                )
        }

        // First evaluation returns max 2 insights: CategorySpike and WeekdayPattern
        val firstRun =
            EvaluateInsights.evaluate(
                allTransactions = allTxns,
                categoriesById = categoriesById,
                earliestDataMillis = earliest,
                insightsShown = emptyMap(),
                nowMillis = now,
                zoneId = hcmZone,
            )
        assertEquals(2, firstRun.size)
        assertTrue(firstRun[0] is Insight.CategorySpike)
        val spike = firstRun[0] as Insight.CategorySpike
        assertEquals("Cà phê", spike.categoryName)
        assertEquals(Money(620_000L), spike.currentMonthTotal)
        assertEquals(Money(420_000L), spike.deltaFromPrevMonth)
        assertEquals(Insight.WeekdayPattern(DayOfWeek.SATURDAY.value), firstRun[1])

        // Put I1 and I2 into 14-day cooldown (shown 5 days ago) -> only I3 UncategorizedBacklog returns
        val fiveDaysAgo = now - 5L * 86_400_000L
        val secondRun =
            EvaluateInsights.evaluate(
                allTransactions = allTxns,
                categoriesById = categoriesById,
                earliestDataMillis = earliest,
                insightsShown =
                    mapOf(
                        InsightType.CATEGORY_SPIKE to fiveDaysAgo,
                        InsightType.WEEKDAY_PATTERN to fiveDaysAgo,
                    ),
                nowMillis = now,
                zoneId = hcmZone,
            )
        assertEquals(listOf(Insight.UncategorizedBacklog(5)), secondRun)

        // After 14 days cooldown expires, I1 returns again
        val fourteenDaysAgo = now - 14L * 86_400_000L
        val thirdRun =
            EvaluateInsights.evaluate(
                allTransactions = allTxns,
                categoriesById = categoriesById,
                earliestDataMillis = earliest,
                insightsShown =
                    mapOf(
                        InsightType.CATEGORY_SPIKE to fourteenDaysAgo,
                        InsightType.WEEKDAY_PATTERN to fiveDaysAgo,
                        InsightType.UNCATEGORIZED_BACKLOG to fiveDaysAgo,
                    ),
                nowMillis = now,
                zoneId = hcmZone,
            )
        assertEquals(1, thirdRun.size)
        assertTrue(thirdRun[0] is Insight.CategorySpike)
    }

    @Test
    fun `weeklyRecap surfaces I3 UncategorizedBacklog even when uncategorized txns are older than 90 days`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 22, 20, 0, 0)
            val oldTime = millisAt(2025, 11, 1, 10) // > 140 days ago (outside 90-day lookback)
            val txns =
                (1..6).map { i ->
                    DomainTestFixtures.txn(
                        id = i.toLong(),
                        type = TransactionType.EXPENSE,
                        amountVnd = 25_000L,
                        categoryId = null,
                        pocketId = 1L,
                        occurredAtMillis = oldTime + i * 1_000L,
                    )
                }
            txnRepo.seed(txns)

            val recap = getWeeklyRecap()
            assertEquals(6, recap.uncategorizedCount)
            assertEquals(Insight.UncategorizedBacklog(6), recap.topInsight)
        }

    @Test
    fun `new user day 1 with recent installedAtMillis and 50 txns does not falsely trigger backup action`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 22, 20, 0, 0)
            val now = clock.nowMillis()
            val txns =
                (1..55).map { i ->
                    DomainTestFixtures.txn(
                        id = i.toLong(),
                        type = TransactionType.EXPENSE,
                        amountVnd = 20_000L,
                        categoryId = 1L,
                        pocketId = 2L,
                        // Backdated > 35 days ago on day 1
                        occurredAtMillis = now - 35L * 86_400_000L + i * 1_000L,
                    )
                }
            txnRepo.seed(txns)
            // Recent adjustment so ReconcileBalance doesn't mask BackupData check
            txnRepo.insert(
                DomainTestFixtures.txn(
                    id = 99L,
                    type = TransactionType.ADJUSTMENT,
                    amountVnd = 1_000L,
                    categoryId = null,
                    pocketId = 1L,
                    occurredAtMillis = now - 1_000L,
                ),
                preserveId = true,
            )

            // Installed 1 day ago, lastBackupAtMillis == null -> must NOT claim 35 days since backup
            prefsRepo.update {
                AppPreferences(
                    installedAtMillis = now - 86_400_000L,
                    lastBackupAtMillis = null,
                )
            }
            assertNull(getWeeklyRecap().recommendedAction)

            // Installed 32 days ago, lastBackupAtMillis == null -> triggers BackupData
            prefsRepo.update {
                AppPreferences(
                    installedAtMillis = now - 32L * 86_400_000L,
                    lastBackupAtMillis = null,
                )
            }
            val action = getWeeklyRecap().recommendedAction
            assertTrue(action is WeeklyAction.BackupData)
            assertEquals(32, (action as WeeklyAction.BackupData).daysSinceLastBackup)
            assertEquals(56, action.newTransactionCount)
        }

    @Test
    fun `preloaded insight transactions avoid duplicate 90-day period scan and match direct invocation`() =
        runTest {
            clock.setLocalDateTime(2026, 3, 22, 20, 0, 0)
            val now = clock.nowMillis()
            val txns =
                buildList {
                    add(
                        DomainTestFixtures.txn(
                            id = 1L,
                            type = TransactionType.EXPENSE,
                            amountVnd = 200_000L,
                            categoryId = 2L,
                            pocketId = 1L,
                            occurredAtMillis = millisAt(2026, 2, 14, 9),
                        ),
                    )
                    for (day in listOf(2, 5, 9, 12, 16)) {
                        add(
                            DomainTestFixtures.txn(
                                id = 10L + day,
                                type = TransactionType.EXPENSE,
                                amountVnd = 124_000L,
                                categoryId = 2L,
                                pocketId = 1L,
                                occurredAtMillis = millisAt(2026, 3, day, 9),
                            ),
                        )
                    }
                    for (i in 1..4) {
                        add(
                            DomainTestFixtures.txn(
                                id = 100L + i,
                                type = TransactionType.EXPENSE,
                                amountVnd = 20_000L,
                                categoryId = null,
                                pocketId = 1L,
                                occurredAtMillis = now - 100L * 86_400_000L + i * 1_000L,
                            ),
                        )
                    }
                }
            txnRepo.seed(txns)

            val directRecap = getWeeklyRecap()

            var periodQueryCalls = 0
            var earliestQueryCalls = 0
            val countingRepo =
                object : com.magicpocket.domain.repository.TransactionRepository by txnRepo {
                    override suspend fun getPeriodTransactions(
                        startMillis: Long,
                        endMillis: Long,
                    ): List<Transaction> {
                        periodQueryCalls++
                        return txnRepo.getPeriodTransactions(startMillis, endMillis)
                    }

                    override suspend fun getEarliestOccurredAtMillis(): Long? {
                        earliestQueryCalls++
                        return txnRepo.getEarliestOccurredAtMillis()
                    }
                }
            val countingRecap =
                GetWeeklyRecap(
                    transactionRepository = countingRepo,
                    dayMarkRepository = dayMarkRepo,
                    categoryRepository = categoryRepo,
                    pocketRepository = pocketRepo,
                    preferencesRepository = prefsRepo,
                    clock = clock,
                )

            val preloadedRecap =
                countingRecap(
                    preloadedInsightTransactions = txns.filter { it.occurredAtMillis >= now - 90L * 86_400_000L },
                    preloadedEarliestDataMillis = txnRepo.getEarliestOccurredAtMillis(),
                    preloadedUncategorizedCount = 4,
                )

            assertEquals(0, periodQueryCalls)
            assertEquals(0, earliestQueryCalls)
            assertEquals(directRecap, preloadedRecap)
        }

    private fun millisAt(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
    ): Long =
        LocalDateTime
            .of(year, month, day, hour, 0, 0)
            .atZone(hcmZone)
            .toInstant()
            .toEpochMilli()
}
