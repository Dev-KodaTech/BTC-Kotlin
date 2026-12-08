package com.bitcoins.application.trading

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.shared.FakeTransactionRunner
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Investment
import com.bitcoins.domain.trading.InvestmentStatus

/** Investimentos em memória; registra se cada inserção ocorreu dentro da transação. */
class InMemoryInvestmentRepository(
    private val transactions: FakeTransactionRunner,
) : InvestmentRepository {
    val investments = mutableListOf<Investment>()
    val addedInTransaction = mutableListOf<Boolean>()
    var unavailable = false

    /** Cliente de cada leitura dos investimentos abertos, na ordem das chamadas. */
    val openReads = mutableListOf<CustomerId>()

    val liquidatedInTransaction = mutableListOf<Boolean>()

    override fun add(investment: Investment): Outcome<Unit, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        investments += investment
        addedInTransaction += transactions.active
        return Outcome.Success(Unit)
    }

    /** Substitui o investimento aberto pelo liquidado, como o `UPDATE` do adaptador real. */
    override fun liquidate(investment: Investment): Outcome<Unit, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        val index =
            investments.indexOfFirst {
                it.id == investment.id && it.customerId == investment.customerId && it.status == InvestmentStatus.OPEN
            }
        check(index >= 0) { "Investimento ${investment.id} não está aberto" }
        investments[index] = investment
        liquidatedInTransaction += transactions.active
        return Outcome.Success(Unit)
    }

    override fun findOpen(customerId: CustomerId): Outcome<List<Investment>, DependencyUnavailable> {
        openReads += customerId
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        // Ordenação estável: na mesma data de compra, vale a ordem de gravação (a `sequence` do banco).
        return Outcome.Success(
            investments
                .filter { it.customerId == customerId && it.status == InvestmentStatus.OPEN }
                .sortedBy { it.purchasedAt },
        )
    }
}
