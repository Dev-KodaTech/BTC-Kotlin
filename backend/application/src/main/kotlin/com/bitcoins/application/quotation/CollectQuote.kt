package com.bitcoins.application.quotation

import com.bitcoins.application.shared.Clock
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.fold
import com.bitcoins.domain.shared.map
import com.bitcoins.domain.shared.mapError

sealed interface CollectQuoteError {
    /** A fonte falhou: nenhum ponto é gravado para a marca (FR-045). */
    data object QuoteUnavailable : CollectQuoteError

    data object ServiceUnavailable : CollectQuoteError
}

/** Resultado da coleta. [recorded] = `false` quando a marca já tinha ponto de outra coleta. */
data class CollectedQuote(
    val point: QuoteHistoryPoint,
    val recorded: Boolean,
)

/**
 * Coleta de 10 minutos (FR-044, FR-045; plan.md, Cotação): obtém a cotação ao vivo pelo portão e a
 * grava na marca do instante em que a coleta começou. Roda em todas as réplicas: a unicidade da
 * marca no repositório deixa um só ponto (research.md R-16 D-9).
 */
class CollectQuote(
    private val provider: QuoteProvider,
    private val history: QuoteHistoryRepository,
    private val clock: Clock,
) {
    operator fun invoke(): Outcome<CollectedQuote, CollectQuoteError> {
        val collectedAt = clock.now()
        return provider.fetchLive().fold(
            onSuccess = { quote ->
                val point = QuoteHistoryPoint.collected(quote, collectedAt)
                history
                    .saveIfAbsent(point)
                    .map { recorded -> CollectedQuote(point, recorded) }
                    .mapError { CollectQuoteError.ServiceUnavailable }
            },
            onFailure = { Outcome.Failure(CollectQuoteError.QuoteUnavailable) },
        )
    }
}
