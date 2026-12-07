package com.bitcoins.domain.trading

import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.Money

/** Avaliação de um investimento aberto por uma cotação (FR-027, FR-028). */
data class InvestmentValuation(
    val investment: Investment,
    val variationPercent: VariationPercent,
    val currentGrossValue: Money,
)

/**
 * Posição do cliente (data-model.md seção 2.4): os investimentos abertos em ordem FIFO, pela data
 * de compra **original**. A ordenação é estável: na mesma data, vale a ordem recebida, que o
 * repositório entrega pela sequência de gravação. Assim um reinvestimento, gravado depois, ocupa o
 * lugar da sua data original (spec.md US5, cenário 3a).
 */
class InvestmentPosition(
    investments: List<Investment>,
) {
    val investments: List<Investment> = investments.sortedBy { it.purchasedAt }

    /**
     * Avalia cada investimento pelo preço de compra da fonte (`quote.buyPrice`), o que o cliente
     * receberia ao vender (FR-028):
     * - `currentGrossValue = floor2(quantity × buyPrice)`;
     * - `variationPercent = floor2(((buyPrice − purchasePrice) / purchasePrice) × 100)`.
     */
    fun evaluate(quote: Quote): List<InvestmentValuation> =
        investments.map {
            InvestmentValuation(
                investment = it,
                variationPercent = VariationPercent.between(it.purchasePrice, quote.buyPrice),
                currentGrossValue = it.quantity * quote.buyPrice,
            )
        }
}
