package com.magicpocket.data.db

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.magicpocket.data.db.entity.PocketEntity
import com.magicpocket.data.repository.CategoryRepositoryImpl
import com.magicpocket.data.repository.DayMarkRepositoryImpl
import com.magicpocket.data.repository.PocketRepositoryImpl
import com.magicpocket.data.repository.TransactionRepositoryImpl
import com.magicpocket.data.testutil.DataTestClock
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.CategoryKind
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.PocketKind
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
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
class MagicPocketDatabaseTest {
    private lateinit var clock: DataTestClock
    private lateinit var database: MagicPocketDatabase
    private lateinit var pocketRepo: PocketRepositoryImpl
    private lateinit var categoryRepo: CategoryRepositoryImpl
    private lateinit var txnRepo: TransactionRepositoryImpl
    private lateinit var dayMarkRepo: DayMarkRepositoryImpl

    @Before
    fun setUp() {
        clock = DataTestClock()
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = MagicPocketDatabase.createInMemory(context, clock)
        pocketRepo = PocketRepositoryImpl(database, database.pocketDao())
        categoryRepo = CategoryRepositoryImpl(database, database.categoryDao(), database.transactionDao())
        dayMarkRepo = DayMarkRepositoryImpl(database.dayMarkDao())
        txnRepo =
            TransactionRepositoryImpl(
                database = database,
                transactionDao = database.transactionDao(),
                categoryDao = database.categoryDao(),
                dayMarkDao = database.dayMarkDao(),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `database callback seeds default pocket and 10 expense plus 3 income categories`() =
        runTest {
            val pockets = pocketRepo.observeAllWithBalances().first()
            assertEquals(1, pockets.size)
            assertEquals("Tiền mặt", pockets[0].pocket.name)
            assertEquals(PocketKind.CASH, pockets[0].pocket.kind)
            assertEquals(Money.ZERO, pockets[0].balance)

            val expenseCategories = categoryRepo.observeVisible(CategoryKind.EXPENSE).first()
            val incomeCategories = categoryRepo.observeVisible(CategoryKind.INCOME).first()
            assertEquals(10, expenseCategories.size)
            assertEquals(3, incomeCategories.size)
            assertEquals("Ăn uống", expenseCategories.first().name)
            assertEquals("Khác", expenseCategories.last().name)
            assertEquals("Lương", incomeCategories.first().name)
        }

    @Test
    fun `computed pocket balances and period stats reflect all transaction types accurately`() =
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

            // Cash: 0 + 1_000_000 (INCOME) - 250_000 (EXPENSE) + 400_000 (in TRANSFER) + 100_000 (+ADJ) - 50_000 (-ADJ) = 1_200_000
            // Bank: 5_000_000 - 400_000 (out TRANSFER) = 4_600_000
            val txns =
                listOf(
                    Transaction(
                        0L,
                        TransactionType.INCOME,
                        Money(1_000_000L),
                        11L,
                        cashId,
                        null,
                        "Thưởng",
                        now,
                        now,
                        now,
                    ),
                    Transaction(
                        0L,
                        TransactionType.EXPENSE,
                        Money(250_000L),
                        1L,
                        cashId,
                        null,
                        "Ăn trưa",
                        now,
                        now,
                        now,
                    ),
                    Transaction(
                        0L,
                        TransactionType.EXPENSE,
                        Money(150_000L),
                        null,
                        cashId,
                        null,
                        "Chưa phân loại",
                        now,
                        now,
                        now,
                    ),
                    Transaction(
                        0L,
                        TransactionType.TRANSFER,
                        Money(400_000L),
                        null,
                        bankId,
                        cashId,
                        "Rút tiền",
                        now,
                        now,
                        now,
                    ),
                    Transaction(
                        0L,
                        TransactionType.ADJUSTMENT,
                        Money(100_000L),
                        null,
                        cashId,
                        null,
                        "Kiểm+",
                        now,
                        now,
                        now,
                    ),
                    Transaction(
                        0L,
                        TransactionType.ADJUSTMENT,
                        Money(-50_000L),
                        null,
                        cashId,
                        null,
                        "Kiểm-",
                        now,
                        now,
                        now,
                    ),
                )
            txns.forEach { assertTrue(txnRepo.insert(it) is AppResult.Success) }

            // Cash balance = 1_200_000 - 150_000 = 1_050_000
            assertEquals(Money(1_050_000L), pocketRepo.getBalanceById(cashId))
            assertEquals(Money(4_600_000L), pocketRepo.getBalanceById(bankId))

            val (start, end) = TimeBounds.monthRangeMillis(YearMonth.of(2026, 3), clock.zoneId())
            val periodTotals = txnRepo.getPeriodTotals(start, end)
            // Excludes TRANSFER & ADJUSTMENT
            assertEquals(Money(400_000L), periodTotals.expense)
            assertEquals(Money(1_000_000L), periodTotals.income)

            val totalsRows =
                database
                    .transactionDao()
                    .observeTotals(
                        start,
                        end,
                    ).first()
                    .associate { it.type to it.total }
            assertEquals(400_000L, totalsRows[TransactionType.EXPENSE.name])
            assertEquals(1_000_000L, totalsRows[TransactionType.INCOME.name])
            assertEquals(null, totalsRows[TransactionType.TRANSFER.name])
            assertEquals(null, totalsRows[TransactionType.ADJUSTMENT.name])

            val categorySpend = database.transactionDao().observeCategorySpend(start, end).first()
            assertEquals(2, categorySpend.size)
            assertEquals(1L, categorySpend[0].categoryId)
            assertEquals(250_000L, categorySpend[0].total)
            assertEquals(null, categorySpend[1].categoryId)
            assertEquals(150_000L, categorySpend[1].total)
        }

    @Test
    fun `observeRecordedEpochDays converts timestamps using injected ZoneId and unions dayMarks`() =
        runTest {
            val hcm = ZoneId.of("Asia/Ho_Chi_Minh")
            val utc = ZoneId.of("UTC")

            // 2026-03-31 23:30:00+07:00 == 2026-03-31 16:30:00Z (same day in both)
            val lateMarch =
                LocalDateTime
                    .of(2026, 3, 31, 23, 30)
                    .atZone(hcm)
                    .toInstant()
                    .toEpochMilli()
            // 2026-04-01 01:00:00+07:00 == 2026-03-31 18:00:00Z (Apr 1 in HCM, Mar 31 in UTC!)
            val afterMidnightHcm =
                LocalDateTime
                    .of(2026, 4, 1, 1, 0)
                    .atZone(hcm)
                    .toInstant()
                    .toEpochMilli()

            txnRepo.insert(
                Transaction(
                    0L,
                    TransactionType.EXPENSE,
                    Money(20_000L),
                    1L,
                    1L,
                    null,
                    null,
                    lateMarch,
                    lateMarch,
                    lateMarch,
                ),
            )
            txnRepo.insert(
                Transaction(
                    0L,
                    TransactionType.EXPENSE,
                    Money(30_000L),
                    1L,
                    1L,
                    null,
                    null,
                    afterMidnightHcm,
                    afterMidnightHcm,
                    afterMidnightHcm,
                ),
            )

            // Add NO_SPEND day mark on 2026-04-02
            val apr2EpochDay = LocalDate.of(2026, 4, 2).toEpochDay()
            dayMarkRepo.setNoSpend(apr2EpochDay, clock.nowMillis())

            val rangeStart =
                LocalDate
                    .of(2026, 3, 30)
                    .atStartOfDay(hcm)
                    .toInstant()
                    .toEpochMilli()
            val rangeEnd =
                LocalDate
                    .of(2026, 4, 5)
                    .atStartOfDay(hcm)
                    .toInstant()
                    .toEpochMilli()

            val hcmDays = txnRepo.observeRecordedEpochDays(rangeStart, rangeEnd, hcm).first()
            assertEquals(
                setOf(
                    LocalDate.of(2026, 3, 31).toEpochDay(),
                    LocalDate.of(2026, 4, 1).toEpochDay(),
                    apr2EpochDay,
                ),
                hcmDays,
            )

            val utcDays = txnRepo.observeRecordedEpochDays(rangeStart, rangeEnd, utc).first()
            assertEquals(
                setOf(
                    LocalDate.of(2026, 3, 31).toEpochDay(),
                    apr2EpochDay,
                ),
                utcDays,
            )
        }

    @Test
    fun `observeFiltered paginates 5000 rows cleanly and quickly`() =
        runTest {
            val baseMillis = clock.nowMillis()
            val entities =
                (1..5_000).map { i ->
                    com.magicpocket.data.db.entity.TransactionEntity(
                        id = i.toLong(),
                        type = TransactionType.EXPENSE.name,
                        amount = (i * 1_000L),
                        categoryId = if (i % 5 == 0) null else 1L,
                        pocketId = 1L,
                        toPocketId = null,
                        note = if (i % 2 == 0) "cà phê #$i" else "cơm #$i",
                        occurredAt = baseMillis + i * 1_000L,
                        createdAt = baseMillis + i * 1_000L,
                        updatedAt = baseMillis + i * 1_000L,
                    )
                }
            database.transactionDao().insertAll(entities)

            val startNs = System.nanoTime()
            val page1 = txnRepo.observeFiltered(TransactionFilter(), limit = 50, offset = 0).first()
            val page2 = txnRepo.observeFiltered(TransactionFilter(), limit = 50, offset = 50).first()
            val uncatPage =
                txnRepo
                    .observeFiltered(
                        TransactionFilter(uncategorizedOnly = true),
                        limit = 100,
                        offset = 0,
                    ).first()
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L

            assertEquals(50, page1.size)
            assertEquals(5_000L, page1.first().id)
            assertEquals(4_951L, page1.last().id)
            assertEquals(50, page2.size)
            assertEquals(4_950L, page2.first().id)
            assertEquals(100, uncatPage.size)
            assertTrue(uncatPage.all { it.categoryId == null })
            assertTrue("Expected paginated query < 2000ms, took ${elapsedMs}ms", elapsedMs < 2_000L)
        }

    @Test
    fun `pocketRepository protects last active pocket on update archive delete and concurrent archival`() =
        runTest {
            val onlyPocket = pocketRepo.getById(1L)!!
            val updateArchiveRes = pocketRepo.update(onlyPocket.copy(isArchived = true))
            assertTrue(updateArchiveRes is AppResult.Failure)
            assertEquals(
                com.magicpocket.domain.model.AppError.Conflict(
                    com.magicpocket.domain.model.ConflictError.CANNOT_ARCHIVE_LAST_POCKET,
                ),
                (updateArchiveRes as AppResult.Failure).error,
            )
            assertEquals(
                com.magicpocket.domain.model.AppError.Conflict(
                    com.magicpocket.domain.model.ConflictError.CANNOT_ARCHIVE_LAST_POCKET,
                ),
                (pocketRepo.archive(1L) as AppResult.Failure).error,
            )
            assertEquals(
                com.magicpocket.domain.model.AppError.Conflict(
                    com.magicpocket.domain.model.ConflictError.CANNOT_ARCHIVE_LAST_POCKET,
                ),
                (pocketRepo.deleteIfUnused(1L) as AppResult.Failure).error,
            )

            // Add a second pocket and try concurrent/sequential archival of both
            val p2 =
                (
                    pocketRepo.insert(
                        com.magicpocket.domain.model.Pocket(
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

            val firstArchive = pocketRepo.update(onlyPocket.copy(isArchived = true))
            val secondArchive = pocketRepo.update(p2.copy(isArchived = true))
            assertTrue(firstArchive is AppResult.Success)
            assertTrue(secondArchive is AppResult.Failure)
            assertEquals(1, pocketRepo.observeActiveWithBalances().first().size)
        }

    @Test
    fun `pocketDao left join balances handle archived empty negative adjustment transfers and 5000 rows`() =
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
                    // 4996 expenses on cash (id=1) of 1_000 each -> -4_996_000
                    for (i in 1..4_996) {
                        add(
                            com.magicpocket.data.db.entity.TransactionEntity(
                                id = id++,
                                type = TransactionType.EXPENSE.name,
                                amount = 1_000L,
                                categoryId = if (i % 10 == 0) null else 1L,
                                pocketId = 1L,
                                toPocketId = null,
                                note = null,
                                occurredAt = now + i,
                                createdAt = now + i,
                                updatedAt = now + i,
                            ),
                        )
                    }
                    // Income on cash: +6_000_000
                    add(
                        com.magicpocket.data.db.entity.TransactionEntity(
                            id = id++,
                            type = TransactionType.INCOME.name,
                            amount = 6_000_000L,
                            categoryId = 11L,
                            pocketId = 1L,
                            toPocketId = null,
                            note = null,
                            occurredAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    // Negative adjustment on cash: -104_000 -> cash net so far = 900_000
                    add(
                        com.magicpocket.data.db.entity.TransactionEntity(
                            id = id++,
                            type = TransactionType.ADJUSTMENT.name,
                            amount = -104_000L,
                            categoryId = null,
                            pocketId = 1L,
                            toPocketId = null,
                            note = null,
                            occurredAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    // Transfer from bank to cash: 500_000 -> bank = 1_500_000, cash = 1_400_000
                    add(
                        com.magicpocket.data.db.entity.TransactionEntity(
                            id = id++,
                            type = TransactionType.TRANSFER.name,
                            amount = 500_000L,
                            categoryId = null,
                            pocketId = bankId,
                            toPocketId = 1L,
                            note = null,
                            occurredAt = now,
                            createdAt = now,
                            updatedAt = now,
                        ),
                    )
                    // Negative adjustment on archived pocket: -50_000 -> archived = 250_000
                    add(
                        com.magicpocket.data.db.entity.TransactionEntity(
                            id = id,
                            type = TransactionType.ADJUSTMENT.name,
                            amount = -50_000L,
                            categoryId = null,
                            pocketId = archivedId,
                            toPocketId = null,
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

            val (start, end) = TimeBounds.monthRangeMillis(YearMonth.of(2026, 3), clock.zoneId())
            val spendAggregates = txnRepo.getCategorySpend(start, end)
            assertEquals(2, spendAggregates.size)
            assertEquals(1L, spendAggregates[0].categoryId)
            assertEquals(Money(4_497_000L), spendAggregates[0].total)
            assertEquals(4_497, spendAggregates[0].count)
            assertEquals(null, spendAggregates[1].categoryId)
            assertEquals(Money(499_000L), spendAggregates[1].total)
            assertEquals(499, spendAggregates[1].count)
        }
}
