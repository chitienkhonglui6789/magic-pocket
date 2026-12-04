package com.magicpocket.domain.logic

import com.magicpocket.domain.model.AppPreferences
import com.magicpocket.domain.model.AppResult
import com.magicpocket.domain.model.Category
import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.Transaction
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.testutil.DomainTestFixtures
import com.magicpocket.domain.testutil.FakeCategoryRepository
import com.magicpocket.domain.testutil.FakePreferencesRepository
import com.magicpocket.domain.testutil.FakeTransactionRepository
import com.magicpocket.domain.testutil.TestClock
import com.magicpocket.domain.usecase.RefreshCategorySortOrder
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class CategorySuggesterTest {
    private val hcmZone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val suggester = CategorySuggester()

    @Test
    fun `returns empty when total transactions under 20 or for transfer and adjustment`() {
        val now = millisAt(2026, 3, 20, 8, 30)
        val history =
            (1..19).map { i ->
                DomainTestFixtures.txn(
                    id = i.toLong(),
                    amountVnd = 30_000L,
                    categoryId = 2L,
                    note = "cà phê",
                    occurredAtMillis =
                        now - i * 3_600_000L,
                )
            }

        assertTrue(
            suggester
                .suggest(
                    transactionType = TransactionType.EXPENSE,
                    visibleCategories = DomainTestFixtures.defaultExpenseCategories,
                    allTransactionsCount = 19,
                    historicalTransactions = history,
                    amount = Money(30_000L),
                    note = "cà phê",
                    nowMillis = now,
                    zoneId = hcmZone,
                ).isEmpty(),
        )

        assertTrue(
            suggester
                .suggest(
                    transactionType = TransactionType.TRANSFER,
                    visibleCategories = DomainTestFixtures.defaultExpenseCategories,
                    allTransactionsCount = 50,
                    historicalTransactions = history,
                    amount = Money(30_000L),
                    note = "cà phê",
                    nowMillis = now,
                    zoneId = hcmZone,
                ).isEmpty(),
        )
    }

    @Test
    fun `persona dataset achieves at least 80 percent accuracy and preserves chip order`() {
        val now = millisAt(2026, 3, 22, 10, 0)
        val categories = DomainTestFixtures.defaultExpenseCategories
        val originalOrders = categories.map { it.id to it.sortOrder }
        val history = buildPersonaHistory(now)

        data class Query(
            val hour: Int,
            val amountVnd: Long,
            val note: String,
            val expectedCategoryId: Long,
        )

        val queries =
            listOf(
                Query(8, 25_000L, "ca phe sua da", 2L),
                Query(8, 30_000L, "cf sang", 2L),
                Query(12, 45_000L, "com trua", 1L),
                Query(12, 50_000L, "bun cha", 1L),
                Query(18, 20_000L, "grab xe om", 3L),
                Query(18, 120_000L, "do xang", 3L),
                Query(20, 250_000L, "tien dien", 5L),
                Query(15, 300_000L, "shopee", 4L),
                Query(20, 150_000L, "xem phim cgv", 6L),
                Query(16, 80_000L, "mua thuoc", 7L),
            )

        var hits = 0
        for (query in queries) {
            val queryMillis = millisAt(2026, 3, 22, query.hour, 15)
            val suggested =
                suggester.suggest(
                    transactionType = TransactionType.EXPENSE,
                    visibleCategories = categories,
                    allTransactionsCount = history.size,
                    historicalTransactions = history,
                    amount = Money(query.amountVnd),
                    note = query.note,
                    nowMillis = queryMillis,
                    zoneId = hcmZone,
                )
            assertTrue("Expected at most 2 highlights, got $suggested", suggested.size <= 2)
            if (query.expectedCategoryId in suggested) {
                hits++
            }
        }

        val accuracy = hits.toDouble() / queries.size.toDouble()
        assertTrue(
            "Expected >= 80% accuracy on persona dataset, got ${accuracy * 100}% ($hits/${queries.size})",
            accuracy >= 0.80,
        )

        // Fixed chip order invariant: category sortOrder untouched
        assertEquals(originalOrders, categories.map { it.id to it.sortOrder })
    }

    @Test
    fun `refreshCategorySortOrder recomputes on Monday and respects user customization`() =
        runTest {
            val clock = TestClock(initialZoneId = hcmZone)
            // Monday 2026-03-16 09:00
            clock.setLocalDateTime(2026, 3, 16, 9, 0, 0)
            val now = clock.nowMillis()

            val txnRepo = FakeTransactionRepository()
            val catRepo = FakeCategoryRepository(txnRepo)
            val prefsRepo =
                FakePreferencesRepository(
                    AppPreferences(chipOrderComputedAtMillis = null, chipOrderUserCustomized = false),
                )

            catRepo.seed(DomainTestFixtures.defaultCategories)
            // Give category 3 (Đi lại) 5 usages and category 2 (Cà phê) 3 usages in last 30 days
            val txns = mutableListOf<Transaction>()
            var id = 1L
            repeat(5) { txns += DomainTestFixtures.txn(id++, categoryId = 3L, occurredAtMillis = now - 86_400_000L) }
            repeat(3) { txns += DomainTestFixtures.txn(id++, categoryId = 2L, occurredAtMillis = now - 86_400_000L) }
            txnRepo.seed(txns)

            val refresh = RefreshCategorySortOrder(catRepo, txnRepo, prefsRepo, clock)

            // 1) First run on Monday -> recomputes
            assertEquals(AppResult.Success(true), refresh())
            val orderedIds =
                catRepo
                    .observeVisible(
                        com.magicpocket.domain.model.CategoryKind.EXPENSE,
                    ).first()
                    .map { it.id }
            assertEquals(listOf(3L, 2L, 1L, 4L, 5L, 6L, 7L), orderedIds)

            // 2) Second run same week -> skipped
            assertEquals(AppResult.Success(false), refresh())

            // 3) Next Monday when user customized -> skipped unless force=true
            clock.advanceDays(7)
            prefsRepo.update { it.copy(chipOrderUserCustomized = true) }
            assertEquals(AppResult.Success(false), refresh())
            assertEquals(AppResult.Success(true), refresh(force = true))
            assertEquals(false, prefsRepo.getSnapshot().chipOrderUserCustomized)
        }

    private fun buildPersonaHistory(nowMillis: Long): List<Transaction> {
        val txns = mutableListOf<Transaction>()
        var id = 1L

        fun addBatch(
            count: Int,
            catId: Long,
            amountVnd: Long,
            hour: Int,
            note: String,
        ) {
            repeat(count) { idx ->
                val dayOffset = (idx + 1).toLong()
                val baseDate = LocalDateTime.of(2026, 3, 22, hour, 0).minusDays(dayOffset)
                val millis = baseDate.atZone(hcmZone).toInstant().toEpochMilli()
                if (millis <= nowMillis) {
                    txns +=
                        DomainTestFixtures.txn(
                            id = id++,
                            type = TransactionType.EXPENSE,
                            amountVnd = amountVnd,
                            categoryId = catId,
                            pocketId = 1L,
                            note = note,
                            occurredAtMillis = millis,
                        )
                }
            }
        }

        addBatch(10, 2L, 25_000L, 8, "cà phê sữa đá")
        addBatch(12, 1L, 45_000L, 12, "cơm trưa bún chả")
        addBatch(4, 3L, 20_000L, 18, "grab xe ôm")
        addBatch(4, 3L, 120_000L, 18, "đổ xăng")
        addBatch(4, 5L, 250_000L, 20, "tiền điện internet")
        addBatch(3, 4L, 300_000L, 15, "shopee mua đồ")
        addBatch(2, 6L, 150_000L, 20, "xem phim cgv")
        addBatch(2, 7L, 80_000L, 16, "mua thuốc")

        return txns
    }

    private fun millisAt(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
    ): Long =
        LocalDateTime
            .of(year, month, day, hour, minute, 0)
            .atZone(hcmZone)
            .toInstant()
            .toEpochMilli()
}
