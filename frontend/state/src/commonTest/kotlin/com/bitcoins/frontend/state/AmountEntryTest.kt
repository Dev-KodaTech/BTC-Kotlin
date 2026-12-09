package com.bitcoins.frontend.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Normalização do valor digitado no teclado decimal do iOS, que mostra o separador da região do
 * aparelho (specs/002-ios-app/research.md R-11 D-9; data-model.md §7).
 */
class AmountEntryTest {
    @Test
    fun theConfirmedAmountAlwaysShowsTheCents() {
        assertEquals("R$ 1.000,00", AmountEntry.display("1000"))
        assertEquals("R$ 1.000,50", AmountEntry.display("1000.5"))
        assertEquals("R$ 0,01", AmountEntry.display("0.01"))
        assertEquals("R$ 500,00", AmountEntry.display("500."))
    }

    @Test
    fun thousandsAreGroupedWithDots() {
        assertEquals("1.000", AmountEntry.normalize("1000"))
        assertEquals("1.234.567", AmountEntry.normalize("1234567"))
        assertEquals("100", AmountEntry.normalize("100"))
    }

    @Test
    fun commaIsTheDecimalSeparator() {
        assertEquals("1.000,5", AmountEntry.normalize("1000,5"))
    }

    @Test
    fun typedDotBecomesTheDecimalSeparator() {
        assertEquals("1.000,50", AmountEntry.normalize("1000.50"))
        assertEquals("1.000,", AmountEntry.normalize("1000."))
    }

    @Test
    fun decimalsAreLimitedToTwoPlaces() {
        assertEquals("1,23", AmountEntry.normalize("1,234"))
    }

    @Test
    fun emptyStaysEmpty() {
        assertEquals("", AmountEntry.normalize(""))
    }

    @Test
    fun nonNumericCharactersAreIgnored() {
        assertEquals("1.000,50", AmountEntry.normalize("R$ 1a000,5b0"))
        assertEquals("", AmountEntry.normalize("abc"))
    }

    @Test
    fun typingOnTopOfAnAlreadyNormalizedTextKeepsGrouping() {
        // O campo mostra o texto normalizado; o próximo dígito chega depois dele.
        assertEquals("10.000", AmountEntry.normalize("1.0000"))
        assertEquals("1.000,", AmountEntry.normalize("1.000."))
        assertEquals("1.000,55", AmountEntry.normalize("1.000,55"))
    }

    @Test
    fun deletingADigitOfAGroupedTextKeepsAnInteger() {
        assertEquals("100", AmountEntry.normalize("1.00"))
        assertEquals("1.000", AmountEntry.normalize("10.00"))
    }

    @Test
    fun separatorWithoutIntegerPartStartsAtZero() {
        assertEquals("0,5", AmountEntry.normalize(",5"))
        assertEquals("0", AmountEntry.normalize("000"))
    }

    @Test
    fun theOutputIsAcceptedByBrInput() {
        listOf("1000", "1000,5", "1000.50", "1,234", "10000000.00").forEach { typed ->
            assertIs<ScreenInput.Valid>(BrInput.amount(AmountEntry.normalize(typed)), typed)
        }
    }
}
