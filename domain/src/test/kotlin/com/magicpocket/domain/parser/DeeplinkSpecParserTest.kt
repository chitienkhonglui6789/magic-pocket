package com.magicpocket.domain.parser

import com.magicpocket.domain.model.Money
import com.magicpocket.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DeeplinkSpecParserTest {
    private val today = LocalDate.of(2026, 3, 16)
    private val activePocketIds = setOf(1L, 2L)

    @Test
    fun `parses pockets host and rejects legacy or invalid schemes and hosts`() {
        assertEquals(
            DeeplinkDestination.Pockets,
            DeeplinkSpecParser.parse("magicpocket://pockets", today, activePocketIds),
        )
        assertEquals(
            DeeplinkDestination.Pockets,
            DeeplinkSpecParser.parse("MAGICPOCKET://POCKETS", today, activePocketIds),
        )

        assertNull(DeeplinkSpecParser.parse("magicpocket://overview", today, activePocketIds))
        assertNull(DeeplinkSpecParser.parse("magicpocket://recap", today, activePocketIds))
        assertNull(DeeplinkSpecParser.parse("magicpocket://categorize", today, activePocketIds))
        assertNull(DeeplinkSpecParser.parse("https://pockets", today, activePocketIds))
        assertNull(DeeplinkSpecParser.parse("magicpocket://unknown", today, activePocketIds))
        assertNull(DeeplinkSpecParser.parse("not a valid uri :::", today, activePocketIds))
    }

    @Test
    fun `omitted or blank type yields neutral null type for prefill without auto-save`() {
        val noQuery =
            DeeplinkSpecParser.parse("magicpocket://add", today, activePocketIds) as DeeplinkDestination.Add
        assertNull(noQuery.prefill.type)
        assertNull(noQuery.prefill.amount)
        assertNull(noQuery.prefill.pocketId)
        assertEquals(today, noQuery.prefill.date)
        assertNull(noQuery.prefill.note)

        val blankType =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=%20&amount=25000&pocket=1",
                today,
                activePocketIds,
            ) as DeeplinkDestination.Add
        assertNull(blankType.prefill.type)
        assertEquals(Money(25_000L), blankType.prefill.amount)
        assertEquals(1L, blankType.prefill.pocketId)
    }

    @Test
    fun `parses valid expense and income add deeplinks`() {
        val expense =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=expense&amount=500000&pocket=1&date=2026-03-17&note=an%20trua",
                today,
                activePocketIds,
            )
        assertTrue(expense is DeeplinkDestination.Add)
        val expensePrefill = (expense as DeeplinkDestination.Add).prefill
        assertEquals(TransactionType.EXPENSE, expensePrefill.type)
        assertEquals(Money(500_000L), expensePrefill.amount)
        assertEquals(1L, expensePrefill.pocketId)
        assertEquals(LocalDate.of(2026, 3, 17), expensePrefill.date)
        assertEquals("an trua", expensePrefill.note)

        val income =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=INCOME&amount=999999999999&pocket=2&date=2026-03-10",
                today,
                activePocketIds,
            ) as DeeplinkDestination.Add
        assertEquals(TransactionType.INCOME, income.prefill.type)
        assertEquals(Money.MAX_AMOUNT, income.prefill.amount)
        assertEquals(2L, income.prefill.pocketId)
        assertEquals(LocalDate.of(2026, 3, 10), income.prefill.date)
    }

    @Test
    fun `explicit invalid type defaults to EXPENSE and invalid or archived pocket and bad dates are sanitized`() {
        val longNote = "a".repeat(250)
        val archivedPocketId = 3L
        val sanitized =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=bogus&amount=0&pocket=$archivedPocketId" +
                    "&date=2026-03-18&note=$longNote&extra=123",
                today,
                activePocketIds,
            ) as DeeplinkDestination.Add

        assertEquals(TransactionType.EXPENSE, sanitized.prefill.type)
        assertNull(sanitized.prefill.amount)
        assertNull(sanitized.prefill.pocketId)
        assertEquals(today, sanitized.prefill.date)
        assertEquals(NoteNormalizer.MAX_NOTE_LENGTH, sanitized.prefill.note?.length)

        val legacyTransfer =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=transfer&amount=-50&pocket=abc&date=bad-date&note=%20%20",
                today,
                activePocketIds,
            ) as DeeplinkDestination.Add

        assertEquals(TransactionType.EXPENSE, legacyTransfer.prefill.type)
        assertNull(legacyTransfer.prefill.amount)
        assertNull(legacyTransfer.prefill.pocketId)
        assertEquals(today, legacyTransfer.prefill.date)
        assertNull(legacyTransfer.prefill.note)

        val overCap =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=income&amount=1000000000000&pocket=1",
                today,
                activePocketIds,
            ) as DeeplinkDestination.Add
        assertEquals(TransactionType.INCOME, overCap.prefill.type)
        assertNull(overCap.prefill.amount)
        assertEquals(1L, overCap.prefill.pocketId)
    }
}
