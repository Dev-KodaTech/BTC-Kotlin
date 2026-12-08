package com.bitcoins.application.quotation

import com.bitcoins.application.shared.Clock
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.mapError

sealed interface PurgeQuoteHistoryError {
    data object ServiceUnavailable : PurgeQuoteHistoryError
}

/**
 * Expurgo automático (FR-047; SC-005): remove os pontos com mais de 90 dias e devolve quantos
 * removeu. Idempotente: roda em todas as réplicas sem coordenação (research.md R-16 D-9).
 */
class PurgeQuoteHistory(
    private val history: QuoteHistoryRepository,
    private val clock: Clock,
) {
    operator fun invoke(): Outcome<Int, PurgeQuoteHistoryError> =
        history
            .deleteBefore(QuoteHistoryPoint.retentionCutoff(clock.now()))
            .mapError { PurgeQuoteHistoryError.ServiceUnavailable }
}
