package com.bitcoins.frontend.state.trading

import com.bitcoins.frontend.state.home.totalPatrimony
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PositionTotalsTest {
    @Test
    fun sumsTheOpenInvestmentsExactly() {
        val totals = totalsOf(listOf(FakeTradingApi.gain, FakeTradingApi.loss))

        assertEquals(
            PositionTotals(
                count = 2,
                investedAmount = "R$ 1.734,56",
                btcQuantity = "0,00302000 BTC",
                currentGrossValue = "R$ 1.661,00",
                currentGrossAmount = "1661.00",
                result = "- R$ 73,56",
                resultPercent = "-4,24%",
                trend = VariationTrend.LOSS,
            ),
            totals,
        )
    }

    @Test
    fun aGainHasThePlusSign() {
        val totals = totalsOf(listOf(FakeTradingApi.gain))

        assertEquals("+ R$ 50,00", totals?.result)
        assertEquals("+10,00%", totals?.resultPercent)
        assertEquals(VariationTrend.GAIN, totals?.trend)
    }

    @Test
    fun withoutInvestmentsTheTotalsAreZeroAndThereIsNoPercent() {
        val totals = totalsOf(emptyList())

        assertEquals("R$ 0,00", totals?.currentGrossValue)
        assertEquals("R$ 0,00", totals?.result)
        assertNull(totals?.resultPercent)
        assertEquals(VariationTrend.NONE, totals?.trend)
    }

    @Test
    fun withoutQuoteTheValuationIsUnavailable() {
        val unvalued = FakeTradingApi.gain.copy(variationPercent = null, currentGrossValue = null)

        val totals = totalsOf(listOf(unvalued, FakeTradingApi.loss))

        assertEquals("R$ 1.734,56", totals?.investedAmount)
        assertNull(totals?.currentGrossValue)
        assertNull(totals?.currentGrossAmount)
        assertNull(totals?.result)
        assertNull(totals?.resultPercent)
        assertNull(totals?.trend)
    }

    @Test
    fun anUnreadableAmountGivesNoTotals() {
        assertNull(totalsOf(listOf(FakeTradingApi.gain.copy(investedAmount = "abc"))))
    }

    @Test
    fun patrimonyIsTheBalancePlusTheInvestments() {
        assertEquals("R$ 2.895,56", totalPatrimony("1234.56", "1661.00"))
        assertNull(totalPatrimony(null, "1661.00"))
        assertNull(totalPatrimony("1234.56", null))
    }
}
