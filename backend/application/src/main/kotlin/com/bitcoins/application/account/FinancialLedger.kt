package com.bitcoins.application.account

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.StatementPeriod
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome

/** Página pedida do extrato: [page] a partir de 0, [size] itens por página. */
data class StatementPageRequest(
    val page: Int,
    val size: Int,
)

/** Lançamentos de uma página e o total de lançamentos do período, em todas as páginas. */
data class LedgerPage(
    val entries: List<LedgerEntry>,
    val totalItems: Long,
)

/** Extrato imutável (data-model.md seção 2.5): só inserção; nenhum lançamento é alterado ou removido. */
interface FinancialLedger {
    /** Insere o lançamento na transação corrente. */
    fun append(entry: LedgerEntry): Outcome<Unit, DependencyUnavailable>

    /**
     * Lê uma página dos lançamentos do cliente cujo `occurredAt` está no [period], em
     * `occurredAt DESC, sequence DESC` (data-model.md seção 2.5). Leitura sem trava.
     */
    fun findPage(
        customerId: CustomerId,
        period: StatementPeriod,
        request: StatementPageRequest,
    ): Outcome<LedgerPage, DependencyUnavailable>
}
