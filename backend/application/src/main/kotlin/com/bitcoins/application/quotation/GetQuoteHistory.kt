package com.bitcoins.application.quotation

import com.bitcoins.application.shared.Clock
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.quotation.QuoteHistoryWindow
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.map
import com.bitcoins.domain.shared.mapError

sealed interface GetQuoteHistoryError {
    data object ServiceUnavailable : GetQuoteHistoryError
}

/**
 * Histórico das últimas 24 horas (FR-046): os pontos gravados na janela, em ordem cronológica. As
 * marcas cuja coleta falhou ficam ausentes; nada é preenchido no lugar (FR-045).
 */
class GetQuoteHistory(
    private val history: QuoteHistoryRepository,
    private val clock: Clock,
) {
    operator fun invoke(): Outcome<List<QuoteHistoryPoint>, GetQuoteHistoryError> =
        history
            .findIn(QuoteHistoryWindow.last24Hours(clock.now()))
            .map { points -> points.sortedBy { it.markAt } }
            .mapError { GetQuoteHistoryError.ServiceUnavailable }
}
