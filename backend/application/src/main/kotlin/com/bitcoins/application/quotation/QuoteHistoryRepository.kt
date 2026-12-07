package com.bitcoins.application.quotation

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.quotation.QuoteHistoryWindow
import com.bitcoins.domain.shared.Outcome
import java.time.Instant

/**
 * Histórico de cotações (data-model.md seção 2.6). Global, sem `customerId`: os pontos são os mesmos
 * para todos os clientes e não contêm dado de cliente.
 */
interface QuoteHistoryRepository {
    /**
     * Grava o ponto se a marca ainda não tem um. `false` quando outra coleta (de outra réplica ou
     * atrasada) já gravou a marca: o ponto existente é mantido (FR-044).
     */
    fun saveIfAbsent(point: QuoteHistoryPoint): Outcome<Boolean, DependencyUnavailable>

    /** Pontos com marca na [window]; a ordem não é garantida. */
    fun findIn(window: QuoteHistoryWindow): Outcome<List<QuoteHistoryPoint>, DependencyUnavailable>

    /** Remove os pontos com marca anterior a [cutoff]; devolve quantos removeu. */
    fun deleteBefore(cutoff: Instant): Outcome<Int, DependencyUnavailable>
}
