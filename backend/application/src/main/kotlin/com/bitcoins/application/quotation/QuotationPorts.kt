package com.bitcoins.application.quotation

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.Outcome

/** A fonte não entregou uma cotação válida a tempo (falha, bloqueio, resposta inválida ou espera esgotada). */
data object QuoteUnavailable

/**
 * Cotação ao vivo, obtida da fonte durante a chamada (FR-016, FR-021, FR-031). Nunca lê cache: o
 * adaptador só devolve a resposta de uma chamada à fonte iniciada depois desta chamada começar
 * (research.md R-12).
 */
fun interface QuoteProvider {
    fun fetchLive(): Outcome<Quote, QuoteUnavailable>
}

/**
 * Cotações guardadas para as telas (data-model.md seção 4): a corrente, reaproveitada por até 30 s
 * entre consultas e clientes (FR-017), e a última conhecida, sem expiração (FR-018, FR-029).
 * Compra e venda nunca leem esta porta.
 */
interface QuoteCache {
    /** Cotação corrente; `null` se expirou ou nunca foi gravada. */
    fun current(): Outcome<Quote?, DependencyUnavailable>

    fun storeCurrent(quote: Quote): Outcome<Unit, DependencyUnavailable>

    /** Última cotação obtida com sucesso; `null` se nunca houve. */
    fun lastKnown(): Outcome<Quote?, DependencyUnavailable>

    fun storeLastKnown(quote: Quote): Outcome<Unit, DependencyUnavailable>
}
