package com.bitcoins.frontend.iosui.quotation

import com.bitcoins.frontend.core.accessibility.SpokenValues
import com.bitcoins.frontend.state.quotation.QuoteHistoryItem

/**
 * O que o VoiceOver anuncia no desenho do gráfico de cotações (Edge Cases: leitor de tela e gráfico):
 * quantos pontos há, o primeiro e o último com os dois preços e o maior e o menor preço de venda,
 * tudo falado em português ([SpokenValues]). Cada ponto, um a um, está na lista abaixo do gráfico
 * (US4 cenário 5).
 */
fun quoteChartSummary(items: List<QuoteHistoryItem>): String {
    if (items.isEmpty()) return NO_POINTS
    val first = items.first()
    val last = items.last()
    val points =
        if (items.size == 1) {
            "1 ponto, em ${spoken(first)}"
        } else {
            "${items.size} pontos; primeiro em ${spoken(first)}; último em ${spoken(last)}"
        }
    val highest = items.maxBy { priceOf(it.sellPrice) }
    val lowest = items.minBy { priceOf(it.sellPrice) }
    return "Histórico das últimas 24 horas: $points; " +
        "maior preço de venda ${SpokenValues.currency(highest.sellPrice)}; " +
        "menor preço de venda ${SpokenValues.currency(lowest.sellPrice)}"
}

private fun spoken(item: QuoteHistoryItem): String =
    "${SpokenValues.dateTime(item.markAt)}, compra ${SpokenValues.currency(item.buyPrice)}, " +
        "venda ${SpokenValues.currency(item.sellPrice)}"

/** `"R$ 264.100,50"` → `264100.5`, só para comparar; o texto falado vem do valor formatado. */
private fun priceOf(formatted: String): Double =
    formatted
        .filter { it.isDigit() || it == ',' }
        .replace(',', '.')
        .toDoubleOrNull() ?: 0.0

internal const val NO_POINTS = "Sem pontos nas últimas 24 horas"
