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
    private val validPockets = setOf(1L, 2L)
    private val validExpenseCats = setOf(1L, 2L, 3L)
    private val validIncomeCats = setOf(11L, 12L)

    @Test
    fun `parses non-add routes and rejects invalid schemes or hosts`() {
        assertEquals(
            DeeplinkDestination.Overview,
            DeeplinkSpecParser.parse("magicpocket://overview", today, validPockets, validExpenseCats, validIncomeCats),
        )
        assertEquals(
            DeeplinkDestination.Recap,
            DeeplinkSpecParser.parse("magicpocket://recap", today, validPockets, validExpenseCats, validIncomeCats),
        )
        assertEquals(
            DeeplinkDestination.Categorize,
            DeeplinkSpecParser.parse(
                "magicpocket://categorize",
                today,
                validPockets,
                validExpenseCats,
                validIncomeCats,
            ),
        )

        assertNull(
            DeeplinkSpecParser.parse("https://overview", today, validPockets, validExpenseCats, validIncomeCats),
        )
        assertNull(
            DeeplinkSpecParser.parse("magicpocket://unknown", today, validPockets, validExpenseCats, validIncomeCats),
        )
        assertNull(
            DeeplinkSpecParser.parse("not a valid uri :::", today, validPockets, validExpenseCats, validIncomeCats),
        )
    }

    @Test
    fun `parses valid add deeplink for expense income and transfer`() {
        val dest =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=transfer&amount=500000&pocket=1&to=2&date=2026-03-17&note=chuyen%20tien&foo=bar",
                today,
                validPockets,
                validExpenseCats,
                validIncomeCats,
            )

        assertTrue(dest is DeeplinkDestination.Add)
        val prefill = (dest as DeeplinkDestination.Add).prefill
        assertEquals(TransactionType.TRANSFER, prefill.type)
        assertEquals(Money(500_000L), prefill.amount)
        assertEquals(1L, prefill.pocketId)
        assertEquals(2L, prefill.toPocketId)
        assertNull(prefill.categoryId)
        assertEquals(LocalDate.of(2026, 3, 17), prefill.date)
        assertEquals("chuyen tien", prefill.note)
    }

    @Test
    fun `invalid params non-existent ids and future dates beyond tomorrow are sanitized safely`() {
        val longNote = "a".repeat(250)
        val dest =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=bogus&amount=0&category=999&pocket=999&to=2&date=2026-03-18&note=$longNote&extra=123",
                today,
                validPockets,
                validExpenseCats,
                validIncomeCats,
            ) as DeeplinkDestination.Add

        assertEquals(TransactionType.EXPENSE, dest.prefill.type)
        assertNull(dest.prefill.amount)
        assertNull(dest.prefill.categoryId)
        assertNull(dest.prefill.pocketId)
        assertNull(dest.prefill.toPocketId)
        assertEquals(today, dest.prefill.date)
        assertEquals(NoteNormalizer.MAX_NOTE_LENGTH, dest.prefill.note?.length)
    }

    @Test
    fun `enforces amount cap negative amounts category kind matching and same-pocket transfer`() {
        val overCap =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=income&amount=1000000000000&category=1&pocket=1&date=bad-date",
                today,
                validPockets,
                validExpenseCats,
                validIncomeCats,
            ) as DeeplinkDestination.Add

        assertEquals(TransactionType.INCOME, overCap.prefill.type)
        assertNull(overCap.prefill.amount)
        // category=1 is EXPENSE, invalid for INCOME
        assertNull(overCap.prefill.categoryId)
        assertEquals(1L, overCap.prefill.pocketId)
        assertEquals(today, overCap.prefill.date)

        val samePocketTransfer =
            DeeplinkSpecParser.parse(
                "magicpocket://add?type=transfer&amount=-50&pocket=1&to=1&category=1",
                today,
                validPockets,
                validExpenseCats,
                validIncomeCats,
            ) as DeeplinkDestination.Add

        assertEquals(TransactionType.TRANSFER, samePocketTransfer.prefill.type)
        assertNull(samePocketTransfer.prefill.amount)
        assertEquals(1L, samePocketTransfer.prefill.pocketId)
        assertNull(samePocketTransfer.prefill.toPocketId)
        assertNull(samePocketTransfer.prefill.categoryId)
    }
}
