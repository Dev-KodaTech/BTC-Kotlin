package com.bitcoins.application.trading

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Investment

/** Persistência dos investimentos (data-model.md seção 2.3). Toda leitura recebe o `customerId` (FR-009). */
interface InvestmentRepository {
    /** Insere o investimento na transação corrente. */
    fun add(investment: Investment): Outcome<Unit, DependencyUnavailable>

    /** Investimentos `OPEN` do cliente em ordem FIFO: `purchasedAt ASC, sequence ASC`. */
    fun findOpen(customerId: CustomerId): Outcome<List<Investment>, DependencyUnavailable>
}
