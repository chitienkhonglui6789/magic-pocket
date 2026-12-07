package com.magicpocket.domain.parser

import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountParserTest {
    @Test
    fun `K and D modes parse valid inputs accurately`() {
        assertValid(AmountParser.parse("25", AmountUnit.K), 25_000L)
        assertValid(AmountParser.parse("1.5", AmountUnit.K), 1_500L)
        assertValid(AmountParser.parse("0.5", AmountUnit.K), 500L)
        assertValid(AmountParser.parse("1.5tr", AmountUnit.K), 1_500_000L)
        assertValid(AmountParser.parse("25000", AmountUnit.D), 25_000L)

        val dWith000 = AmountParser.appendToken("25", KeypadToken.D000, AmountUnit.D)
        assertEquals("25000", dWith000)
        assertValid(AmountParser.parse(dWith000, AmountUnit.D), 25_000L)
    }

    @Test
    fun `empty and whitespace inputs return Empty`() {
        assertEquals(AmountParseResult.Empty, AmountParser.parse("", AmountUnit.K))
        assertEquals(AmountParseResult.Empty, AmountParser.parse("   ", AmountUnit.D))
    }

    @Test
    fun `expressions signs and invalid syntax return InvalidSyntax`() {
        val invalidK =
            listOf(
                "25+15",
                "25-15",
                "50+30+20",
                "25+",
                "100-25",
                "100−25",
                "25−30",
                "50−",
                "1tr5−250k",
                "1.5tr+500",
                "+25",
                "-25",
                "−25",
                "+",
                "−",
                "-",
                "abc",
                "25a",
                "1.2.3",
                "1.2345",
                "1.5tr2",
                "tr",
                ".5",
                "1.",
                "1.tr",
                "1234567890",
            )
        for (input in invalidK) {
            assertEquals(
                "Expected InvalidSyntax for K input '$input'",
                AmountParseResult.InvalidSyntax,
                AmountParser.parse(input, AmountUnit.K),
            )
        }

        val invalidD =
            listOf(
                "25+15",
                "+25",
                "-25",
                "−25",
                "25+",
                "1.5",
                "1tr",
                "0.001",
                "25000a",
                "25+.",
            )
        for (input in invalidD) {
            assertEquals(
                "Expected InvalidSyntax for D input '$input'",
                AmountParseResult.InvalidSyntax,
                AmountParser.parse(input, AmountUnit.D),
            )
        }
    }

    @Test
    fun `decimal rounding uses half-up to nearest vnd in K mode`() {
        assertValid(AmountParser.parse("1.234", AmountUnit.K), 1_234L)
        assertValid(AmountParser.parse("0.001", AmountUnit.K), 1L)
        assertValid(AmountParser.parse("1.234tr", AmountUnit.K), 1_234_000L)
    }

    @Test
    fun `non-positive zero inputs return NonPositive`() {
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("0", AmountUnit.K))
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("0.000", AmountUnit.K))
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("0tr", AmountUnit.K))
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("0", AmountUnit.D))
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("000", AmountUnit.D))
    }

    @Test
    fun `cap overflow and max valid boundary`() {
        assertValid(AmountParser.parse("999999999999", AmountUnit.D), Money.MAX_AMOUNT.amountVnd)
        assertValid(AmountParser.parse("999999.999tr", AmountUnit.K), 999_999_999_000L)
        assertValid(AmountParser.parse("999999999", AmountUnit.K), 999_999_999_000L)
        assertValid(AmountParser.parse("999999999.999", AmountUnit.K), Money.MAX_AMOUNT.amountVnd)

        assertEquals(
            AmountParseResult.ExceedsCap(1_000_000_000_000L),
            AmountParser.parse("1000000000000", AmountUnit.D),
        )
        assertEquals(
            AmountParseResult.ExceedsCap(1_000_000_000_000L),
            AmountParser.parse("1000000tr", AmountUnit.K),
        )
        // 10 digits + tr exceeds 9 integer digit K grammar -> InvalidSyntax
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("1000000000tr", AmountUnit.K))
        // 9 digits + tr parses to BigInteger and reports ExceedsCap
        assertEquals(
            AmountParseResult.ExceedsCap(999_999_999_000_000L),
            AmountParser.parse("999999999tr", AmountUnit.K),
        )
        // Arbitrary-length D overflow clamps cleanly without Long overflow
        assertEquals(
            AmountParseResult.ExceedsCap(Long.MAX_VALUE),
            AmountParser.parse("99999999999999999999999", AmountUnit.D),
        )
    }

    @Test
    fun `appendToken enforces K and D keypad rules and SELECT tokens do not mutate rawInput`() {
        // SELECT_INCOME and SELECT_EXPENSE never mutate rawInput
        for (unit in listOf(AmountUnit.K, AmountUnit.D)) {
            for (raw in listOf("", "0", "25", "1.5tr")) {
                assertEquals(raw, AmountParser.appendToken(raw, KeypadToken.SELECT_INCOME, unit))
                assertEquals(raw, AmountParser.appendToken(raw, KeypadToken.SELECT_EXPENSE, unit))
            }
        }

        // K mode: DOT, TR, D000, digit limits, BACKSPACE, CLEAR
        var expr = ""
        expr = AmountParser.appendToken(expr, KeypadToken.DOT, AmountUnit.K)
        assertEquals("0.", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.D5, AmountUnit.K)
        assertEquals("0.5", expr)
        // Duplicate DOT and D000 after DOT blocked
        assertEquals("0.5", AmountParser.appendToken(expr, KeypadToken.DOT, AmountUnit.K))
        assertEquals("0.5", AmountParser.appendToken(expr, KeypadToken.D000, AmountUnit.K))

        // Decimal places capped at 3
        expr = AmountParser.appendToken(expr, KeypadToken.D2, AmountUnit.K)
        expr = AmountParser.appendToken(expr, KeypadToken.D3, AmountUnit.K)
        assertEquals("0.523", expr)
        assertEquals("0.523", AmountParser.appendToken(expr, KeypadToken.D9, AmountUnit.K))

        // TR appends and blocks further digits / DOT / TR / D000
        expr = AmountParser.appendToken(expr, KeypadToken.TR, AmountUnit.K)
        assertEquals("0.523tr", expr)
        assertEquals("0.523tr", AmountParser.appendToken(expr, KeypadToken.D2, AmountUnit.K))
        assertEquals("0.523tr", AmountParser.appendToken(expr, KeypadToken.DOT, AmountUnit.K))
        assertEquals("0.523tr", AmountParser.appendToken(expr, KeypadToken.TR, AmountUnit.K))
        assertEquals("0.523tr", AmountParser.appendToken(expr, KeypadToken.D000, AmountUnit.K))

        // BACKSPACE strips "tr" as 2 characters
        expr = AmountParser.appendToken(expr, KeypadToken.BACKSPACE, AmountUnit.K)
        assertEquals("0.523", expr)

        // CLEAR resets to empty
        expr = AmountParser.appendToken(expr, KeypadToken.CLEAR, AmountUnit.K)
        assertEquals("", expr)

        // TR blocked when empty, "0", or ending with "."
        assertEquals("", AmountParser.appendToken("", KeypadToken.TR, AmountUnit.K))
        assertEquals("0", AmountParser.appendToken("0", KeypadToken.TR, AmountUnit.K))
        assertEquals("1.", AmountParser.appendToken("1.", KeypadToken.TR, AmountUnit.K))

        // D000 in K mode: blocked on empty / "0", allowed up to 9 int digits
        assertEquals("", AmountParser.appendToken("", KeypadToken.D000, AmountUnit.K))
        assertEquals("0", AmountParser.appendToken("0", KeypadToken.D000, AmountUnit.K))
        assertEquals("123456000", AmountParser.appendToken("123456", KeypadToken.D000, AmountUnit.K))
        assertEquals("1234567", AmountParser.appendToken("1234567", KeypadToken.D000, AmountUnit.K))

        // Leading zero replacement
        var zero = AmountParser.appendToken("", KeypadToken.D0, AmountUnit.K)
        assertEquals("0", zero)
        zero = AmountParser.appendToken(zero, KeypadToken.D0, AmountUnit.K)
        assertEquals("0", zero)
        assertEquals("7", AmountParser.appendToken(zero, KeypadToken.D7, AmountUnit.K))

        // D mode blocks DOT and TR, allows 000 and digits up to 12 digits
        assertEquals("", AmountParser.appendToken("", KeypadToken.DOT, AmountUnit.D))
        assertEquals("7", AmountParser.appendToken("7", KeypadToken.DOT, AmountUnit.D))
        assertEquals("7", AmountParser.appendToken("7", KeypadToken.TR, AmountUnit.D))
        assertEquals("", AmountParser.appendToken("", KeypadToken.D000, AmountUnit.D))
        assertEquals("0", AmountParser.appendToken("0", KeypadToken.D000, AmountUnit.D))
        assertEquals("7000", AmountParser.appendToken("7", KeypadToken.D000, AmountUnit.D))
        assertEquals("123456789000", AmountParser.appendToken("123456789", KeypadToken.D000, AmountUnit.D))
        assertEquals("1234567890", AmountParser.appendToken("1234567890", KeypadToken.D000, AmountUnit.D))
        assertEquals("123456789012", AmountParser.appendToken("123456789012", KeypadToken.D3, AmountUnit.D))
        assertEquals("", AmountParser.appendToken("", KeypadToken.BACKSPACE, AmountUnit.D))
    }

    @Test
    fun `sanitizeOnUnitSwitch strips dot and tr when switching K to D and preserves K`() {
        assertEquals("", AmountParser.sanitizeOnUnitSwitch("", AmountUnit.D))
        assertEquals("", AmountParser.sanitizeOnUnitSwitch("", AmountUnit.K))
        assertEquals("1.5tr", AmountParser.sanitizeOnUnitSwitch("1.5tr", AmountUnit.K))

        assertEquals("15", AmountParser.sanitizeOnUnitSwitch("1.5tr", AmountUnit.D))
        assertEquals("5", AmountParser.sanitizeOnUnitSwitch("0.5", AmountUnit.D))
        assertEquals("25", AmountParser.sanitizeOnUnitSwitch("25tr", AmountUnit.D))
        assertEquals("0", AmountParser.sanitizeOnUnitSwitch("00.000", AmountUnit.D))
        assertEquals("0", AmountParser.sanitizeOnUnitSwitch("0.tr", AmountUnit.D))
        assertEquals("", AmountParser.sanitizeOnUnitSwitch(".", AmountUnit.D))
        assertEquals("123456789012", AmountParser.sanitizeOnUnitSwitch("1234567890123", AmountUnit.D))
    }

    private fun assertValid(
        result: AmountParseResult,
        expectedVnd: Long,
    ) {
        assertTrue("Expected Valid but got $result", result is AmountParseResult.Valid)
        val valid = result as AmountParseResult.Valid
        assertEquals(Money(expectedVnd), valid.amount)
    }
}
