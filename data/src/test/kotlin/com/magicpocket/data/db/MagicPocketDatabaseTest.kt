package com.magicpocket.data.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.db.entity.TransactionEntity
import com.magicpocket.data.repository.PocketRepositoryImpl
import com.magicpocket.data.repository.TransactionRepositoryImpl
import com.magicpocket.data.testutil.DataTestClock
import com.magicpocket.domain.model.AppError
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.ConflictError
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Pocket
import com.magicpocket.domain.model.PocketKind
import com.magicpocket.domain.model.PocketMonthlySummary
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionFilter
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.time.TimeBounds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class MagicPocketDatabaseTest {
    private lateinit var clock: DataTestClock
    private lateinit var database: MagicPocketDatabase
    private lateinit var pocketRepo: PocketRepositoryImpl
    private lateinit var txnRepo: TransactionRepositoryImpl

    @Before
    fun setUp() {
        clock = DataTestClock()
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = MagicPocketDatabase.createInMemory(context, clock)
        pocketRepo = PocketRepositoryImpl(database, database.pocketDao())
        txnRepo = TransactionRepositoryImpl(transactionDao = database.transactionDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `database callback seeds only default Tien mat pocket and no legacy tables`() =
        runTest {
            val pockets = pocketRepo.observeAllWithBalances().first()
            assertEquals(1, pockets.size)
            assertEquals("Tiền mặt", pockets[0].pocket.name)
            assertEquals(PocketKind.CASH, pockets[0].pocket.kind)
            assertEquals(Money.ZERO, pockets[0].balance)

            val tableNames = mutableSetOf<String>()
            database.openHelper.readableDatabase
                .query("SELECT name FROM sqlite_master WHERE type = 'table'")
                .use { cursor ->
                    while (cursor.moveToNext()) {
                        tableNames += cursor.getString(0)
                    }
                }
            assertTrue("pocket" in tableNames)
            assertTrue("txn" in tableNames)
            assertTrue("category" !in tableNames)
            assertTrue("day_mark" !in tableNames)
        }

    @Test
    fun `computed pocket balances and monthly summaries reflect v2 types and exclude adjustments`() =
        runTest {
            val bankId =
                database.pocketDao().insert(
                    PocketEntity(
                        name = "Ngân hàng",
                        kind = PocketKind.BANK.name,
                        initialBalance = 5_000_000L,
                        sortOrder = 1,
                        isArchived = false,
                        createdAt = clock.nowMillis(),
                    ),
                )
            val cashId = 1L
            val now = clock.nowMillis()

            // Cash: 0 + 1_000_000 (INCOME) - 250_000 (EXPENSE) - 150_000 (EXPENSE) + 100_000 (+ADJ) - 50_000 (-ADJ)
            //     = 650_000
            // Bank: 5_000_000 - 400_000 (-ADJ) + 2_000_000 (INCOME) = 6_600_000
            val txns =
                listOf(
                    Transaction(0L, TransactionType.INCOME, Money(1_000_000L), cashId, "Thưởng", now, now, now),
                    Transaction(0L, TransactionType.EXPENSE, Money(250_000L), cashId, "Ăn trưa", now, now, now),
                    Transaction(0L, TransactionType.EXPENSE, Money(150_000L), cashId, "Cà phê", now, now, now),
                    Transaction(0L, TransactionType.ADJUSTMENT, Money(100_000L), cashId, "Kiểm+", now, now, now),
                    Transaction(0L, TransactionType.ADJUSTMENT, Money(-50_000L), cashId, "Kiểm-", now, now, now),
                    Transaction(0L, TransactionType.ADJUSTMENT, Money(-400_000L), bankId, "Điều chỉnh", now, now, now),
                    Transaction(0L, TransactionType.INCOME, Money(2_000_000L), bankId, "Lương", now, now, now),
                )
            txns.forEach { assertTrue(txnRepo.insert(it) is AppResult.Success) }

            assertEquals(Money(650_000L), pocketRepo.getBalanceById(cashId))
            assertEquals(Money(6_600_000L), pocketRepo.getBalanceById(bankId))

            val (start, end) = TimeBounds.monthRangeMillis(YearMonth.of(2026, 3), clock.zoneId())
            val periodTotals = txnRepo.getPeriodTotals(start, end)
            assertEquals(Money(400_000L), periodTotals.expense)
            assertEquals(Money(3_000_000L), periodTotals.income)

            val summaries = txnRepo.observePocketMonthlySummaries(start, end).first()
            assertEquals(
                setOf(
                    PocketMonthlySummary(cashId, incomeTotal = Money(1_000_000L), expenseTotal = Money(400_000L)),
                    PocketMonthlySummary(bankId, incomeTotal = Money(2_000_000L), expenseTotal = Money.ZERO),
                ),
                summaries.toSet(),
            )

            assertEquals(
                PocketMonthlySummary(cashId, incomeTotal = Money(1_000_000L), expenseTotal = Money(400_000L)),
                txnRepo.observePocketMonthlySummary(cashId, start, end).first(),
            )
            assertEquals(
                PocketMonthlySummary(bankId, incomeTotal = Money(2_000_000L), expenseTotal = Money.ZERO),
                txnRepo.observePocketMonthlySummary(bankId, start, end).first(),
            )
        }

    @Test
    fun `observePocketAllTimeSummaries aggregates across months and excludes adjustments`() =
        runTest {
            val bankId =
                database.pocketDao().insert(
                    PocketEntity(
                        name = "Ngân hàng",
                        kind = PocketKind.BANK.name,
                        initialBalance = 0L,
                        sortOrder = 1,
                        isArchived = false,
                        createdAt = clock.nowMillis(),
                    ),
                )
            val cashId = 1L
            val marchNow = clock.nowMillis()
            val febMillis =
                LocalDateTime
                    .of(2026, 2, 15, 12, 0)
                    .atZone(clock.zoneId())
                    .toInstant()
                    .toEpochMilli()

            val txns =
                listOf(
                    Transaction(
                        0L,
                        TransactionType.INCOME,
                        Money(1_000_000L),
                        cashId,
                        "Thưởng T3",
                        marchNow,
                        marchNow,
                        marchNow,
                    ),
                    Transaction(
                        0L,
                        TransactionType.EXPENSE,
                        Money(250_000L),
                        cashId,
                        "Ăn T2",
                        febMillis,
                        febMillis,
                        febMillis,
                    ),
                    Transaction(
                        0L,
                        TransactionType.ADJUSTMENT,
                        Money(500_000L),
                        cashId,
                        "Điều chỉnh",
                        marchNow,
                        marchNow,
                        marchNow,
                    ),
                    Transaction(
                        0L,
                        TransactionType.INCOME,
                        Money(2_000_000L),
                        bankId,
                        "Lương T2",
                        febMillis,
                        febMillis,
                        febMillis,
                    ),
                    Transaction(
                        0L,
                        TransactionType.EXPENSE,
                        Money(300_000L),
                        bankId,
                        "Mua T3",
                        marchNow,
                        marchNow,
                        marchNow,
                    ),
                )
            txns.forEach { assertTrue(txnRepo.insert(it) is AppResult.Success) }

            val allTime = txnRepo.observePocketAllTimeSummaries().first()
            assertEquals(
                setOf(
                    PocketMonthlySummary(cashId, incomeTotal = Money(1_000_000L), expenseTotal = Money(250_000L)),
                    PocketMonthlySummary(bankId, incomeTotal = Money(2_000_000L), expenseTotal = Money(300_000L)),
                ),
                allTime.toSet(),
            )
        }

    @Test
    fun `month summaries and period queries respect Asia_Ho_Chi_Minh 23_59_59 boundary`() =
        runTest {
            val hcm = ZoneId.of("Asia/Ho_Chi_Minh")
            val lastMilliMarch =
                LocalDateTime
                    .of(2026, 3, 31, 23, 59, 59, 999_000_000)
                    .atZone(hcm)
                    .toInstant()
                    .toEpochMilli()
            val firstMilliApril =
                LocalDateTime
                    .of(2026, 4, 1, 0, 0, 0, 0)
                    .atZone(hcm)
                    .toInstant()
                    .toEpochMilli()

            txnRepo.insert(
                Transaction(
                    0L,
                    TransactionType.EXPENSE,
                    Money(45_000L),
                    1L,
                    "cuối tháng 3",
                    lastMilliMarch,
                    lastMilliMarch,
                    lastMilliMarch,
                ),
            )
            txnRepo.insert(
                Transaction(
                    0L,
                    TransactionType.INCOME,
                    Money(1_200_000L),
                    1L,
                    "đầu tháng 4",
                    firstMilliApril,
                    firstMilliApril,
                    firstMilliApril,
                ),
            )

            val (marStart, marEnd) = TimeBounds.monthRangeMillis(YearMonth.of(2026, 3), hcm)
            val (aprStart, aprEnd) = TimeBounds.monthRangeMillis(YearMonth.of(2026, 4), hcm)

            val marTxns = txnRepo.observeByPocketAndPeriod(1L, marStart, marEnd).first()
            assertEquals(1, marTxns.size)
            assertEquals("cuối tháng 3", marTxns.first().note)
            assertEquals(
                PocketMonthlySummary(1L, incomeTotal = Money.ZERO, expenseTotal = Money(45_000L)),
                txnRepo.observePocketMonthlySummary(1L, marStart, marEnd).first(),
            )

            val aprTxns = txnRepo.observeByPocketAndPeriod(1L, aprStart, aprEnd).first()
            assertEquals(1, aprTxns.size)
            assertEquals("đầu tháng 4", aprTxns.first().note)
            assertEquals(
                PocketMonthlySummary(1L, incomeTotal = Money(1_200_000L), expenseTotal = Money.ZERO),
                txnRepo.observePocketMonthlySummary(1L, aprStart, aprEnd).first(),
            )
        }

    @Test
    fun `observeFiltered paginates 5000 rows in single pocket and searches note and amount shorthands`() =
        runTest {
            val baseMillis = clock.nowMillis()
            val entities =
                (1..5_000).map { i ->
                    TransactionEntity(
                        id = i.toLong(),
                        type = if (i % 10 == 0) TransactionType.INCOME.name else TransactionType.EXPENSE.name,
                        amount = i * 1_000L,
                        pocketId = 1L,
                        note = if (i % 2 == 0) "cà phê #$i" else "cơm #$i",
                        occurredAt = baseMillis + i * 1_000L,
                        createdAt = baseMillis + i * 1_000L,
                        updatedAt = baseMillis + i * 1_000L,
                    )
                }
            database.transactionDao().insertAll(entities)

            val startNs = System.nanoTime()
            val page1 =
                txnRepo
                    .observeFiltered(TransactionFilter(pocketId = 1L), limit = 80, offset = 0)
                    .first()
            val page2 =
                txnRepo
                    .observeFiltered(TransactionFilter(pocketId = 1L), limit = 80, offset = 80)
                    .first()
            val incomeOnly =
                txnRepo
                    .observeFiltered(
                        TransactionFilter(pocketId = 1L, type = TransactionType.INCOME),
                        limit = 50,
                        offset = 0,
                    ).first()
            val shorthandSearch =
                txnRepo
                    .observeFiltered(
                        TransactionFilter(pocketId = 1L, query = "25k"),
                        limit = 20,
                        offset = 0,
                    ).first()
            val noteSearch =
                txnRepo
                    .observeFiltered(
                        TransactionFilter(pocketId = 1L, query = "cà phê #5000"),
                        limit = 20,
                        offset = 0,
                    ).first()
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

            assertEquals(80, page1.size)
            assertEquals(5_000L, page1.first().id)
            assertEquals(4_921L, page1.last().id)
            assertEquals(80, page2.size)
            assertEquals(4_920L, page2.first().id)
            assertEquals(50, incomeOnly.size)
            assertTrue(incomeOnly.all { it.type == TransactionType.INCOME })
            assertTrue(shorthandSearch.any { it.amount == Money(25_000L) })
            assertEquals(listOf(5_000L), noteSearch.map { it.id })
            assertTrue("Expected paginated query < 2000ms, took ${elapsedMs}ms", elapsedMs < 2_000L)
        }

    @Test
    fun `pocketRepository protects last active pocket on update archive delete and prevents deleting used pocket`() =
        runTest {
            val onlyPocket = pocketRepo.getById(1L)!!
            val updateArchiveRes = pocketRepo.update(onlyPocket.copy(isArchived = true))
            assertEquals(
                AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET),
                (updateArchiveRes as AppResult.Failure).error,
            )
            assertEquals(
                AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET),
                (pocketRepo.archive(1L) as AppResult.Failure).error,
            )
            assertEquals(
                AppError.Conflict(ConflictError.CANNOT_ARCHIVE_LAST_POCKET),
                (pocketRepo.deleteIfUnused(1L) as AppResult.Failure).error,
            )

            val p2 =
                (
                    pocketRepo.insert(
                        Pocket(
                            id = 0L,
                            name = "Ngân hàng",
                            kind = PocketKind.BANK,
                            initialBalance = Money.ZERO,
                            sortOrder = 1,
                            isArchived = false,
                            createdAtMillis = clock.nowMillis(),
                        ),
                    ) as AppResult.Success
                ).value

            // Used pocket cannot be deleted
            txnRepo.insert(
                Transaction(
                    0L,
                    TransactionType.EXPENSE,
                    Money(10_000L),
                    p2.id,
                    null,
                    clock.nowMillis(),
                    clock.nowMillis(),
                    clock.nowMillis(),
                ),
            )
            assertEquals(
                AppError.Conflict(ConflictError.POCKET_HAS_TRANSACTIONS),
                (pocketRepo.deleteIfUnused(p2.id) as AppResult.Failure).error,
            )

            // Last-active protection remains after archiving one pocket
            val firstArchive = pocketRepo.update(onlyPocket.copy(isArchived = true))
            val secondArchive = pocketRepo.update(p2.copy(isArchived = true))
            assertTrue(firstArchive is AppResult.Success)
            assertTrue(secondArchive is AppResult.Failure)
            assertEquals(1, pocketRepo.observeActiveWithBalances().first().size)
        }

    @Test
    fun `pocketDao left join balances handle archived empty negative adjustments and 5000 rows`() =
        runTest {
            val now = clock.nowMillis()
            val bankId =
                database.pocketDao().insert(
                    PocketEntity(
                        name = "Ngân hàng",
                        kind = PocketKind.BANK.name,
                        initialBalance = 2_000_000L,
                        sortOrder = 1,
                        isArchived = false,
                        createdAt = now,
                    ),
                )
            val archivedId =
                database.pocketDao().insert(
                    PocketEntity(
                        name = "Ví cũ",
                        kind = PocketKind.EWALLET.name,
                        initialBalance = 300_000L,
                        sortOrder = 2,
                        isArchived = true,
                        createdAt = now,
                    ),
                )
            val emptyPocketId =
                database.pocketDao().insert(
                    PocketEntity(
                        name = "Tiết kiệm",
                        kind = PocketKind.BANK.name,
                        initialBalance = 750_000L,
                        sortOrder = 3,
                        isArchived = false,
                        createdAt = now,
                    ),
                )

            val txns =
                buildList {
                    var id = 1L
                    // 4995 expenses on cash (id=1) of 1_000 each -> -4_995_000
                    for (i in 1..4_995) {
                        add(
                            TransactionEntity(
                                id = id++,
                                type = TransactionType.EXPENSE.name,
                                amount = 1_000L,
                                pocketId = 1L,
                                note = null,
                                occurredAt = now + i,
                                createdAt = now + i,
                                updatedAt = now + i,
                            ),
                        )
                    }
                    // Income on cash: +6_000_000
                    add(
                        TransactionEntity(
                            id = id++,
                            type = TransactionType.INCOME.name,
                            amount = 6_000_000L,
                            pocketId = 1L,
                            note = null,
                            occurredAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    // Negative adjustment on cash: -105_000
                    add(
                        TransactionEntity(
                            id = id++,
                            type = TransactionType.ADJUSTMENT.name,
                            amount = -105_000L,
                            pocketId = 1L,
                            note = null,
                            occurredAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    // Two-sided adjustment representing moved 500_000 from bank to cash
                    add(
                        TransactionEntity(
                            id = id++,
                            type = TransactionType.ADJUSTMENT.name,
                            amount = -500_000L,
                            pocketId = bankId,
                            note = null,
                            occurredAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    add(
                        TransactionEntity(
                            id = id++,
                            type = TransactionType.ADJUSTMENT.name,
                            amount = 500_000L,
                            pocketId = 1L,
                            note = null,
                            occurredAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    // Negative adjustment on archived pocket: -50_000 -> archived = 250_000
                    add(
                        TransactionEntity(
                            id = id,
                            type = TransactionType.ADJUSTMENT.name,
                            amount = -50_000L,
                            pocketId = archivedId,
                            note = null,
                            occurredAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                }
            assertEquals(5_000, txns.size)
            database.transactionDao().insertAll(txns)

            val activeRows = database.pocketDao().observeActiveWithBalances().first()
            assertEquals(3, activeRows.size)
            assertEquals(1_400_000L, activeRows.first { it.pocket.id == 1L }.balance)
            assertEquals(1_500_000L, activeRows.first { it.pocket.id == bankId }.balance)
            assertEquals(750_000L, activeRows.first { it.pocket.id == emptyPocketId }.balance)

            val allRows = database.pocketDao().observeBalances().first()
            assertEquals(4, allRows.size)
            assertEquals(250_000L, allRows.first { it.pocket.id == archivedId }.balance)

            assertEquals(1_400_000L, database.pocketDao().getBalanceById(1L))
            assertEquals(1_500_000L, database.pocketDao().getBalanceById(bankId))
            assertEquals(250_000L, database.pocketDao().getBalanceById(archivedId))
            assertEquals(750_000L, database.pocketDao().getBalanceById(emptyPocketId))
            assertNull(database.pocketDao().getBalanceById(999_999L))
        }

    @Test
    fun `observeFiltered searches 1_5tr shorthand 120k shorthand and escapes LIKE wildcards`() =
        runTest {
            val now = clock.nowMillis()
            database.transactionDao().insertAll(
                listOf(
                    TransactionEntity(1L, TransactionType.INCOME.name, 1_500_000L, 1L, "thưởng", now, now, now),
                    TransactionEntity(
                        2L,
                        TransactionType.EXPENSE.name,
                        120_000L,
                        1L,
                        "bún chả",
                        now - 1_000L,
                        now,
                        now,
                    ),
                    TransactionEntity(
                        3L,
                        TransactionType.EXPENSE.name,
                        50_000L,
                        1L,
                        "giảm 100% vé",
                        now - 2_000L,
                        now,
                        now,
                    ),
                    TransactionEntity(
                        4L,
                        TransactionType.EXPENSE.name,
                        60_000L,
                        1L,
                        "giảm 100k vé",
                        now - 3_000L,
                        now,
                        now,
                    ),
                ),
            )

            val trResults = txnRepo.observeFiltered(TransactionFilter(pocketId = 1L, query = "1.5tr"), 20, 0).first()
            assertEquals(listOf(1L), trResults.map { it.id })

            val commaTrResults =
                txnRepo
                    .observeFiltered(
                        TransactionFilter(pocketId = 1L, query = "1,5tr"),
                        20,
                        0,
                    ).first()
            assertEquals(listOf(1L), commaTrResults.map { it.id })

            val kResults = txnRepo.observeFiltered(TransactionFilter(pocketId = 1L, query = "120k"), 20, 0).first()
            assertEquals(listOf(2L), kResults.map { it.id })

            val percentResults =
                txnRepo
                    .observeFiltered(
                        TransactionFilter(pocketId = 1L, query = "100%"),
                        20,
                        0,
                    ).first()
            assertEquals(listOf(3L), percentResults.map { it.id })
        }
}
