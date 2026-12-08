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
 * sinalizada como defasada. A última conhecida é gravada pelo adaptador da fonte, a cada resposta
 * válida.
 *
 * O cache é otimização (FR-017) e fallback (FR-018), nunca condição da resposta: cada falha dele é
 * tratada aqui de forma explícita, sem virar erro para o cliente. O adaptador registra a falha da
 * tecnologia em log ao convertê-la em [DependencyUnavailable].
 */
class GetCurrentQuote(
    private val provider: QuoteProvider,
    private val cache: QuoteCache,
) {
    operator fun invoke(): Outcome<CurrentQuote, GetCurrentQuoteError> =
        when (val cached = cache.current()) {
            is Outcome.Success -> cached.value?.let { Outcome.Success(CurrentQuote(it, stale = false)) } ?: fromSource()

            // Sem leitura do cache, a cotação corrente vem da fonte, como num cache vazio.
            is Outcome.Failure -> fromSource()
        }

    private fun fromSource(): Outcome<CurrentQuote, GetCurrentQuoteError> =
        when (val live = provider.fetchLive()) {
            is Outcome.Success -> {
                when (cache.storeCurrent(live.value)) {
                    is Outcome.Success -> Unit

                    // Sem gravar o cache, a próxima consulta volta à fonte; esta resposta não muda.
                    is Outcome.Failure -> Unit
                }
                Outcome.Success(CurrentQuote(live.value, stale = false))
            }

            is Outcome.Failure -> {
                lastKnownAsStale()
            }
        }

    private fun lastKnownAsStale(): Outcome<CurrentQuote, GetCurrentQuoteError> =
        when (val lastKnown = cache.lastKnown()) {
            is Outcome.Success -> {
                lastKnown.value
                    ?.let { Outcome.Success(CurrentQuote(it, stale = true)) }
                    ?: Outcome.Failure(GetCurrentQuoteError.QuoteUnavailable)
            }

            // Fonte e cache fora do ar: não há cotação conhecida que possa ser exibida (FR-018).
            is Outcome.Failure -> {
                Outcome.Failure(GetCurrentQuoteError.QuoteUnavailable)
            }
        }
}
