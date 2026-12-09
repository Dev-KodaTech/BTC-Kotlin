package com.bitcoins.frontend.iosui.quotation

import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.state.quotation.QuoteHistoryItem
import kotlin.test.Test
import kotlin.test.assertEquals

/** Resumo falado do gráfico de cotações (spec.md Edge Cases: leitor de tela e gráfico; US4 cenário 5). */
class QuoteSummaryTest {
    private val first = QuoteHistoryItem("09/12/2026 10:00", "R$ 263.899,00", "R$ 264.100,00")
    private val lowest = QuoteHistoryItem("09/12/2026 10:10", "R$ 263.000,00", "R$ 263.500,50")
    private val last = QuoteHistoryItem("09/12/2026 10:30", "R$ 264.000,00", "R$ 265.000,00")

    @Test
    fun summaryHasTheCountTheFirstAndLastPointsAndTheSellPriceExtremes() {
        val summary = quoteChartSummary(listOf(first, lowest, last))

        assertEquals(
            "Histórico das últimas 24 horas: 3 pontos; " +
                "primeiro em 9 de dezembro de 2026 às 10 horas, " +
                "compra ${SpokenValues.currency("R$ 263.899,00")}, venda ${SpokenValues.currency("R$ 264.100,00")}; " +
                "último em 9 de dezembro de 2026 às 10 horas e 30 minutos, " +
                "compra ${SpokenValues.currency("R$ 264.000,00")}, venda ${SpokenValues.currency("R$ 265.000,00")}; " +
                "maior preço de venda ${SpokenValues.currency("R$ 265.000,00")}; " +
                "menor preço de venda ${SpokenValues.currency("R$ 263.500,50")}",
            summary,
        )
    }

    @Test
    fun pricesAreSpokenInWords() {
        val summary = quoteChartSummary(listOf(first))

        assertEquals(
            "Histórico das últimas 24 horas: 1 ponto, em 9 de dezembro de 2026 às 10 horas, " +
                "compra duzentos e sessenta e três mil oitocentos e noventa e nove reais, " +
                "venda duzentos e sessenta e quatro mil e cem reais; " +
                "maior preço de venda duzentos e sessenta e quatro mil e cem reais; " +
                "menor preço de venda duzentos e sessenta e quatro mil e cem reais",
            summary,
        )
    }

    @Test
    fun noPointsIsSaidPlainly() {
        assertEquals("Sem pontos nas últimas 24 horas", quoteChartSummary(emptyList()))
    }
}
