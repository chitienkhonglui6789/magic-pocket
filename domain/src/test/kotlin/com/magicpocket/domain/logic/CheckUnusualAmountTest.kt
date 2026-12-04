package com.magicpocket.domain.logic

import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.TransactionType
import com.magicpocket.domain.testutil.DomainTestFixtures
import com.magicpocket.domain.testutil.TestClock
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckUnusualAmountTest {
    private val baseMillis = TestClock.DEFAULT_START_MILLIS

    @Test
    fun `returns false when category has fewer than 10 samples`() {
        val samples =
            (1..9).map { i ->
                DomainTestFixtures.txn(id = i.toLong(), amountVnd = 20_000L, occurredAtMillis = baseMillis + i * 1_000L)
            }
        assertFalse(CheckUnusualAmount.isUnusual(Money(5_000_000L), samples))
    }

    @Test
    fun `enforces 500k floor when 3x median is lower than 500k`() {
        // 10 samples of 30_000 -> median = 30_000, 3*median = 90_000, floor = 500_000
        val samples =
            (1..10).map { i ->
                DomainTestFixtures.txn(id = i.toLong(), amountVnd = 30_000L, occurredAtMillis = baseMillis + i * 1_000L)
            }
        assertFalse(CheckUnusualAmount.isUnusual(Money(500_000L), samples))
        assertTrue(CheckUnusualAmount.isUnusual(Money(500_001L), samples))
    }

    @Test
    fun `uses 3x median of most recent 20 expenses when above 500k`() {
        // 5 old huge outliers (ignored because window = most recent 20)
        val oldOutliers =
            (1..5).map { i ->
                DomainTestFixtures.txn(
                    id = i.toLong(),
                    amountVnd = 5_000_000L,
                    occurredAtMillis = baseMillis + i * 1_000L,
                )
            }
        // 20 recent expenses at 300_000 -> median = 300_000, threshold = 900_000
        val recent =
            (6..25).map { i ->
                DomainTestFixtures.txn(
                    id = i.toLong(),
                    amountVnd = 300_000L,
                    occurredAtMillis = baseMillis + i * 1_000L,
                )
            }
        // Non-expense ignored
        val nonExpense =
            DomainTestFixtures.txn(
                id = 26L,
                type = TransactionType.INCOME,
                amountVnd = 10_000_000L,
                occurredAtMillis = baseMillis + 26_000L,
            )

        val all = oldOutliers + recent + nonExpense
        assertFalse(CheckUnusualAmount.isUnusual(Money(900_000L), all))
        assertTrue(CheckUnusualAmount.isUnusual(Money(900_001L), all))
        assertFalse(CheckUnusualAmount.isUnusual(Money.ZERO, all))
    }
}
