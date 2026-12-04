package com.magicpocket.domain.parser

import com.magicpocket.domain.model.Money
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {
    @Test
    fun `formatFull formats zero positive negative and max amounts with dot separators`() {
        assertEquals("0 ₫", MoneyFormatter.formatFull(Money.ZERO))
        assertEquals("500 ₫", MoneyFormatter.formatFull(Money(500L)))
        assertEquals("25.000 ₫", MoneyFormatter.formatFull(Money(25_000L)))
        assertEquals("1.500.000 ₫", MoneyFormatter.formatFull(Money(1_500_000L)))
        assertEquals("-50.000 ₫", MoneyFormatter.formatFull(Money(-50_000L)))
        assertEquals("999.999.999.999 ₫", MoneyFormatter.formatFull(Money.MAX_AMOUNT))
    }

    @Test
    fun `formatCompact formats sub-thousand thousand million and negative values`() {
        assertEquals("0₫", MoneyFormatter.formatCompact(Money.ZERO))
        assertEquals("500₫", MoneyFormatter.formatCompact(Money(500L)))
        assertEquals("25k", MoneyFormatter.formatCompact(Money(25_000L)))
        assertEquals("25,5k", MoneyFormatter.formatCompact(Money(25_500L)))
        assertEquals("1tr", MoneyFormatter.formatCompact(Money(999_950L)))
        assertEquals("1,5tr", MoneyFormatter.formatCompact(Money(1_500_000L)))
        assertEquals("1,25tr", MoneyFormatter.formatCompact(Money(1_250_000L)))
        assertEquals("-25k", MoneyFormatter.formatCompact(Money(-25_000L)))
        assertEquals("-1,5tr", MoneyFormatter.formatCompact(Money(-1_500_000L)))
    }

    @Test
    fun `formatVietnameseWords produces accurate Vietnamese spoken strings`() {
        assertEquals("không đồng", MoneyFormatter.formatVietnameseWords(Money.ZERO))
        assertEquals("năm trăm đồng", MoneyFormatter.formatVietnameseWords(Money(500L)))
        assertEquals("mười lăm nghìn đồng", MoneyFormatter.formatVietnameseWords(Money(15_000L)))
        assertEquals("hai mươi mốt nghìn đồng", MoneyFormatter.formatVietnameseWords(Money(21_000L)))
        assertEquals("hai mươi lăm nghìn đồng", MoneyFormatter.formatVietnameseWords(Money(25_000L)))
        assertEquals("một trăm linh năm nghìn đồng", MoneyFormatter.formatVietnameseWords(Money(105_000L)))
        assertEquals(
            "một triệu không trăm linh năm nghìn đồng",
            MoneyFormatter.formatVietnameseWords(Money(1_005_000L)),
        )
        assertEquals("một tỷ đồng", MoneyFormatter.formatVietnameseWords(Money(1_000_000_000L)))
        assertEquals("âm năm mươi nghìn đồng", MoneyFormatter.formatVietnameseWords(Money(-50_000L)))
    }
}
