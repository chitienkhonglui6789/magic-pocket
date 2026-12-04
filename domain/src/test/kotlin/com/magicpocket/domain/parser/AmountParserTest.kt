package com.magicpocket.domain.parser

import com.magicpocket.domain.model.AmountUnit
import com.magicpocket.domain.model.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountParserTest {
    @Test
    fun `section 9_1 table cases evaluate accurately`() {
        assertValid(AmountParser.parse("25", AmountUnit.K), 25_000L, hasOp = false, hasTrailing = false)
        assertValid(AmountParser.parse("1.5", AmountUnit.K), 1_500L, hasOp = false, hasTrailing = false)
        assertValid(AmountParser.parse("0.5", AmountUnit.K), 500L, hasOp = false, hasTrailing = false)
        assertValid(AmountParser.parse("50+30+20", AmountUnit.K), 100_000L, hasOp = true, hasTrailing = false)
        assertValid(AmountParser.parse("1.5tr", AmountUnit.K), 1_500_000L, hasOp = false, hasTrailing = false)
        assertValid(AmountParser.parse("25+", AmountUnit.K), 25_000L, hasOp = true, hasTrailing = true)

        assertEquals(AmountParseResult.NonPositive(-5_000L), AmountParser.parse("25−30", AmountUnit.K))
        assertValid(AmountParser.parse("25000", AmountUnit.D), 25_000L, hasOp = false, hasTrailing = false)

        val dWith000 = AmountParser.appendToken("25", KeypadToken.D000, AmountUnit.D)
        assertEquals("25000", dWith000)
        assertValid(AmountParser.parse(dWith000, AmountUnit.D), 25_000L, hasOp = false, hasTrailing = false)

        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("0", AmountUnit.K))
    }

    @Test
    fun `empty and whitespace inputs return Empty`() {
        assertEquals(AmountParseResult.Empty, AmountParser.parse("", AmountUnit.K))
        assertEquals(AmountParseResult.Empty, AmountParser.parse("   ", AmountUnit.D))
    }

    @Test
    fun `invalid syntax and invalid characters return InvalidSyntax`() {
        val invalidK =
            listOf(
                "abc",
                "25a",
                "+",
                "−",
                "-",
                "+25",
                "−25",
                "25++30",
                "25+-30",
                "1.2.3",
                "1.2345",
                "1.5tr2",
                "tr",
                ".5",
                "1234567890",
            )
        for (input in invalidK) {
            assertEquals(
                "Expected InvalidSyntax for K input '$input'",
                AmountParseResult.InvalidSyntax,
                AmountParser.parse(input, AmountUnit.K),
            )
        }

        val invalidD = listOf("1.5", "1tr", "25000a", "25+", "25+.")
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("1.5", AmountUnit.D))
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("1tr", AmountUnit.D))
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("25000a", AmountUnit.D))
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("25+.", AmountUnit.D))
        assertTrue(AmountParser.parse(invalidD[3], AmountUnit.D) is AmountParseResult.Valid)
    }

    @Test
    fun `ascii hyphen and unicode minus behave identically`() {
        assertValid(AmountParser.parse("100-25", AmountUnit.K), 75_000L, hasOp = true, hasTrailing = false)
        assertValid(AmountParser.parse("100−25", AmountUnit.K), 75_000L, hasOp = true, hasTrailing = false)
        assertValid(AmountParser.parse("50−", AmountUnit.K), 50_000L, hasOp = true, hasTrailing = true)
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("25-25", AmountUnit.K))
    }

    @Test
    fun `decimal rounding uses half-up to nearest vnd in K mode`() {
        assertValid(AmountParser.parse("1.234", AmountUnit.K), 1_234L, hasOp = false, hasTrailing = false)
        assertValid(AmountParser.parse("0.001", AmountUnit.K), 1L, hasOp = false, hasTrailing = false)
        assertValid(AmountParser.parse("1.234tr", AmountUnit.K), 1_234_000L, hasOp = false, hasTrailing = false)
    }

    @Test
    fun `cap overflow and max valid boundary`() {
        assertValid(
            AmountParser.parse("999999999999", AmountUnit.D),
            Money.MAX_AMOUNT.amountVnd,
            hasOp = false,
            hasTrailing = false,
        )
        assertEquals(
            AmountParseResult.ExceedsCap(1_000_000_000_000L),
            AmountParser.parse("1000000000000", AmountUnit.D),
        )
        assertEquals(
            AmountParseResult.ExceedsCap(1_000_000_000_000L),
            AmountParser.parse("999999999+1", AmountUnit.K),
        )
        assertEquals(
            AmountParseResult.ExceedsCap(1_000_000_000_000L),
            AmountParser.parse("1000000tr", AmountUnit.K),
        )
    }

    @Test
    fun `negative and zero sums return NonPositive`() {
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("0", AmountUnit.D))
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("50−50", AmountUnit.K))
        assertEquals(AmountParseResult.NonPositive(-10_000L), AmountParser.parse("20−30", AmountUnit.K))
    }

    @Test
    fun `appendToken enforces keypad rules across K and D modes`() {
        var expr = ""
        expr = AmountParser.appendToken(expr, KeypadToken.PLUS, AmountUnit.K)
        assertEquals("", expr)

        expr = AmountParser.appendToken(expr, KeypadToken.DOT, AmountUnit.K)
        assertEquals("0.", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.D5, AmountUnit.K)
        assertEquals("0.5", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.DOT, AmountUnit.K)
        assertEquals("0.5", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.D000, AmountUnit.K)
        assertEquals("0.5", expr)

        expr = AmountParser.appendToken(expr, KeypadToken.TR, AmountUnit.K)
        assertEquals("0.5tr", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.D2, AmountUnit.K)
        assertEquals("0.5tr", expr)

        expr = AmountParser.appendToken(expr, KeypadToken.BACKSPACE, AmountUnit.K)
        assertEquals("0.5", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.PLUS, AmountUnit.K)
        assertEquals("0.5+", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.MINUS, AmountUnit.K)
        assertEquals("0.5−", expr)

        expr = AmountParser.appendToken(expr, KeypadToken.CLEAR, AmountUnit.K)
        assertEquals("", expr)

        // Leading zero replacement
        expr = AmountParser.appendToken("", KeypadToken.D0, AmountUnit.K)
        assertEquals("0", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.D0, AmountUnit.K)
        assertEquals("0", expr)
        expr = AmountParser.appendToken(expr, KeypadToken.D7, AmountUnit.K)
        assertEquals("7", expr)

        // D mode blocks DOT and TR, allows 000 up to 12 digits
        assertEquals("7", AmountParser.appendToken("7", KeypadToken.DOT, AmountUnit.D))
        assertEquals("7", AmountParser.appendToken("7", KeypadToken.TR, AmountUnit.D))
        assertEquals("7000", AmountParser.appendToken("7", KeypadToken.D000, AmountUnit.D))
        assertEquals("1234567890", AmountParser.appendToken("1234567890", KeypadToken.D000, AmountUnit.D))
    }

    @Test
    fun `sanitizeOnUnitSwitch cleans K syntax when switching to D and preserves K`() {
        assertEquals("", AmountParser.sanitizeOnUnitSwitch("", AmountUnit.D))
        assertEquals("1.5tr+25", AmountParser.sanitizeOnUnitSwitch("1.5tr+25", AmountUnit.K))
        assertEquals("15+25", AmountParser.sanitizeOnUnitSwitch("1.5tr+25", AmountUnit.D))
        assertEquals("5+25", AmountParser.sanitizeOnUnitSwitch("0.5+25", AmountUnit.D))
        assertEquals("123456789012", AmountParser.sanitizeOnUnitSwitch("1234567890123", AmountUnit.D))
        assertEquals("25−", AmountParser.sanitizeOnUnitSwitch("25+−", AmountUnit.D))
        assertEquals("15+5−5", AmountParser.sanitizeOnUnitSwitch("1.5tr+0.5tr−0.005", AmountUnit.D))
        assertEquals("0+12", AmountParser.sanitizeOnUnitSwitch("00.000+1.2tr", AmountUnit.D))
        assertEquals("0+", AmountParser.sanitizeOnUnitSwitch("0.tr+", AmountUnit.D))
        assertEquals("", AmountParser.sanitizeOnUnitSwitch(".+", AmountUnit.D))
    }

    @Test
    fun `extreme overflow boundaries multiple trailing operators and tr plus 000 interactions`() {
        // 10 digits + tr exceeds 9 integer digit K grammar -> InvalidSyntax
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("1000000000tr", AmountUnit.K))
        // 9 digits + tr parses to BigInteger and reports ExceedsCap
        assertEquals(
            AmountParseResult.ExceedsCap(999_999_999_000_000L),
            AmountParser.parse("999999999tr", AmountUnit.K),
        )
        assertValid(AmountParser.parse("999999.999tr", AmountUnit.K), 999_999_999_000L, false, false)

        // Arbitrary-length D overflow clamps cleanly without Long overflow
        assertEquals(
            AmountParseResult.ExceedsCap(Long.MAX_VALUE),
            AmountParser.parse("99999999999999999999999", AmountUnit.D),
        )
        assertEquals(
            AmountParseResult.NonPositive(Long.MIN_VALUE),
            AmountParser.parse("0-99999999999999999999999", AmountUnit.D),
        )

        // 0.001 in K vs D, and 0.000 in K
        assertValid(AmountParser.parse("0.001", AmountUnit.K), 1L, false, false)
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("0.001", AmountUnit.D))
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("0.000", AmountUnit.K))

        // Multiple trailing operators
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("25++", AmountUnit.K))
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("25+−", AmountUnit.K))
        assertEquals(AmountParseResult.InvalidSyntax, AmountParser.parse("25−+−", AmountUnit.D))

        // Multi-term subtraction to zero and negative
        assertEquals(AmountParseResult.NonPositive(0L), AmountParser.parse("100-60-40", AmountUnit.K))
        assertEquals(AmountParseResult.NonPositive(-1_000L), AmountParser.parse("100-60-41", AmountUnit.K))

        // tr + 000 interactions
        assertEquals("1tr", AmountParser.appendToken("1tr", KeypadToken.D000, AmountUnit.K))
        assertEquals("1.5", AmountParser.appendToken("1.5", KeypadToken.D000, AmountUnit.K))
        assertEquals("123456000", AmountParser.appendToken("123456", KeypadToken.D000, AmountUnit.K))
        assertEquals("1234567", AmountParser.appendToken("1234567", KeypadToken.D000, AmountUnit.K))
    }

    private fun assertValid(
        result: AmountParseResult,
        expectedVnd: Long,
        hasOp: Boolean,
        hasTrailing: Boolean,
    ) {
        assertTrue("Expected Valid but got $result", result is AmountParseResult.Valid)
        val valid = result as AmountParseResult.Valid
        assertEquals(Money(expectedVnd), valid.amount)
        if (hasOp) {
            assertTrue("Expected hasOperator=true", valid.hasOperator)
        } else {
            assertFalse("Expected hasOperator=false", valid.hasOperator)
        }
        if (hasTrailing) {
            assertTrue("Expected hasTrailingOperator=true", valid.hasTrailingOperator)
        } else {
            assertFalse("Expected hasTrailingOperator=false", valid.hasTrailingOperator)
        }
    }
}
