package com.bitcoins.application.quotation

import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.Outcome

sealed interface GetCurrentQuoteError {
    /** Fonte indisponível e nenhuma cotação conhecida (FR-018). */
    data object QuoteUnavailable : GetCurrentQuoteError
}

/** Cotação para exibição. [stale] = `true` quando é a última conhecida, porque a fonte falhou. */
data class CurrentQuote(
    val quote: Quote,
    val stale: Boolean,
)

/**
 * Cotação atual para as telas (FR-016 a FR-018; plan.md, Cotação): usa a cotação corrente em cache
 * se houver; senão vai à fonte e grava o cache; se a fonte falhar, devolve a última conhecida
 * sinalizada como defasada. Falha do cache nunca impede a resposta: só faz ir à fonte ou perder o
 * fallback. A última conhecida é gravada pelo adaptador da fonte, a cada resposta válida.
 */
class GetCurrentQuote(
    private val provider: QuoteProvider,
    private val cache: QuoteCache,
) {
    operator fun invoke(): Outcome<CurrentQuote, GetCurrentQuoteError> {
        cachedCurrent()?.let { return Outcome.Success(CurrentQuote(it, stale = false)) }
        return when (val live = provider.fetchLive()) {
            is Outcome.Success -> {
                cache.storeCurrent(live.value)
                Outcome.Success(CurrentQuote(live.value, stale = false))
            }

            is Outcome.Failure -> {
                lastKnown()
                    ?.let { Outcome.Success(CurrentQuote(it, stale = true)) }
                    ?: Outcome.Failure(GetCurrentQuoteError.QuoteUnavailable)
            }
        }
    }

    private fun cachedCurrent(): Quote? = (cache.current() as? Outcome.Success)?.value

    private fun lastKnown(): Quote? = (cache.lastKnown() as? Outcome.Success)?.value
}
