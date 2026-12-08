package com.bitcoins.shared.formatting

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class FormattingTest {
    @Test
    fun formatsReais() {
        assertEquals("R$ 0,00", BrFormat.reais("0.00"))
        assertEquals("R$ 1,50", BrFormat.reais("1.50"))
        assertEquals("R$ 999,99", BrFormat.reais("999.99"))
        assertEquals("R$ 1.234,56", BrFormat.reais("1234.56"))
        assertEquals("R$ 10.000.000,00", BrFormat.reais("10000000.00"))
    }

    @Test
    fun formatsBitcoinWithEightDecimals() {
        assertEquals("0,00100000 BTC", BrFormat.bitcoin("0.00100000"))
        assertEquals("1.234,00000001 BTC", BrFormat.bitcoin("1234.00000001"))
    }

    @Test
    fun formatsCountWithThousandsSeparator() {
        assertEquals("0", BrFormat.count(0))
        assertEquals("999", BrFormat.count(999))
        assertEquals("1.234", BrFormat.count(1234))
        assertEquals("1.234.567", BrFormat.count(1_234_567))
    }

    @Test
    fun formatsPercentKeepingTheSign() {
        assertEquals("12,34%", BrFormat.percent("12.34"))
        assertEquals("-5,18%", BrFormat.percent("-5.18"))
        assertEquals("-1.234,00%", BrFormat.percent("-1234.00"))
    }

    @Test
    fun formatsDateTimeInSaoPaulo() {
        assertEquals("07/12/2026 14:30", BrFormat.dateTime(Instant.parse("2026-12-07T17:30:00Z")))
        // Virada do dia: 02:05 UTC ainda é o dia anterior em São Paulo (UTC-3).
        assertEquals("06/12/2026 23:05", BrFormat.dateTime(Instant.parse("2026-12-07T02:05:59Z")))
        assertEquals("07/12/2026 14:30", BrFormat.dateTime(Instant.parse("2026-12-07T14:30:00-03:00")))
    }

    @Test
    fun formatsDate() {
        assertEquals("01/02/2026", BrFormat.date(LocalDate(2026, 2, 1)))
    }

    @Test
    fun formatsIsoDateText() {
        assertEquals("07/12/2026", BrFormat.isoDate("2026-12-07"))
        assertNull(BrFormat.isoDate("2026-02-30"))
        assertNull(BrFormat.isoDate("07/12/2026"))
        assertNull(BrFormat.isoDate(""))
    }
}
