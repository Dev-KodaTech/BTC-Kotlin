package com.bitcoins.infrastructure.quotation

import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.Outcome

/**
 * Uma chamada à fonte externa de cotação. Diferente da porta `QuoteProvider`, distingue o bloqueio
 * da fonte (403, 429) das demais falhas, para o [LiveQuoteGate] suspender as chamadas (research.md R-12).
 */
fun interface QuoteSource {
    fun fetch(): Outcome<Quote, QuoteSourceFailure>
}

sealed interface QuoteSourceFailure {
    /** A fonte recusou a chamada por limite ou bloqueio (403, 429). */
    data object Blocked : QuoteSourceFailure

    /** Tempo esgotado, falha de rede, status inesperado ou resposta inválida. */
    data object Unavailable : QuoteSourceFailure
}
