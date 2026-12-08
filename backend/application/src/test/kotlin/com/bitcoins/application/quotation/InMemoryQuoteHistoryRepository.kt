package com.bitcoins.application.quotation

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.quotation.QuoteHistoryWindow
import com.bitcoins.domain.quotation.TenMinuteMark
import com.bitcoins.domain.shared.Outcome
import java.time.Instant

/**
 * Histórico em memória com a mesma regra do banco: um ponto por marca, o primeiro a gravar vence.
 * [findIn] devolve na ordem de inserção, para o teste conferir que o caso de uso ordena. Com
 * [unavailable] = `true`, simula o banco fora do ar.
 */
class InMemoryQuoteHistoryRepository(
    var unavailable: Boolean = false,
) : QuoteHistoryRepository {
    val points = linkedMapOf<TenMinuteMark, QuoteHistoryPoint>()
    val windows = mutableListOf<QuoteHistoryWindow>()
    val cutoffs = mutableListOf<Instant>()

    override fun saveIfAbsent(point: QuoteHistoryPoint): Outcome<Boolean, DependencyUnavailable> =
        guarded { points.putIfAbsent(point.markAt, point) == null }

    override fun findIn(window: QuoteHistoryWindow): Outcome<List<QuoteHistoryPoint>, DependencyUnavailable> =
        guarded {
            windows += window
            points.values.filter { it.markAt.instant > window.after && it.markAt.instant <= window.until }
        }

    override fun deleteBefore(cutoff: Instant): Outcome<Int, DependencyUnavailable> =
        guarded {
            cutoffs += cutoff
            val old = points.keys.filter { it.instant < cutoff }
            old.forEach(points::remove)
            old.size
        }

    private fun <T> guarded(block: () -> T): Outcome<T, DependencyUnavailable> =
        if (unavailable) Outcome.Failure(DependencyUnavailable) else Outcome.Success(block())
}
