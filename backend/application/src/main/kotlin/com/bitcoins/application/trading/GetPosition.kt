package com.bitcoins.application.trading

import com.bitcoins.application.quotation.CurrentQuote
import com.bitcoins.application.quotation.GetCurrentQuote
import com.bitcoins.application.quotation.GetCurrentQuoteError
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.flatMap
import com.bitcoins.domain.trading.Investment
import com.bitcoins.domain.trading.InvestmentPosition
import com.bitcoins.domain.trading.VariationPercent

sealed interface GetPositionError {
    data object ServiceUnavailable : GetPositionError
}

/** Investimento aberto com a avaliação; [variationPercent] e [currentGrossValue] `null` sem cotação (FR-029). */
data class PositionEntry(
    val investment: Investment,
    val variationPercent: VariationPercent?,
    val currentGrossValue: Money?,
)

/** Posição avaliada. [quote] é a cotação usada; `null` quando nunca houve cotação. */
data class Position(
    val quote: CurrentQuote?,
    val entries: List<PositionEntry>,
)

/**
 * Posição do cliente autenticado (FR-027 a FR-029; plan.md, Posição): investimentos abertos em
 * ordem FIFO, avaliados pela cotação do caminho de telas ([GetCurrentQuote]: cache curto, fonte e,
 * na falha, a última conhecida marcada como defasada). Leitura sem trava e sem transação de escrita.
 */
class GetPosition(
    private val investments: InvestmentRepository,
    private val getCurrentQuote: GetCurrentQuote,
) {
    operator fun invoke(customerId: CustomerId): Outcome<Position, GetPositionError> {
        val position =
            when (val read = investments.findOpen(customerId).flatMap(InvestmentPosition::of)) {
                is Outcome.Success -> read.value

                // Repositório fora do ar, ou investimento não aberto entre os abertos (dado inconsistente).
                is Outcome.Failure -> return Outcome.Failure(GetPositionError.ServiceUnavailable)
            }
        val quote =
            when (val current = getCurrentQuote()) {
                is Outcome.Success -> {
                    current.value
                }

                is Outcome.Failure -> {
                    when (current.error) {
                        // Fonte fora do ar e nenhuma cotação conhecida: a posição sai sem avaliação (FR-029).
                        GetCurrentQuoteError.QuoteUnavailable -> null
                    }
                }
            }
        val entries =
            if (quote == null) {
                position.investments.map { PositionEntry(it, variationPercent = null, currentGrossValue = null) }
            } else {
                position.evaluate(quote.quote).map {
                    PositionEntry(it.investment, it.variationPercent, it.currentGrossValue)
                }
            }
        return Outcome.Success(Position(quote, entries))
    }
}
