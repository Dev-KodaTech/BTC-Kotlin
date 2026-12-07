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

    override fun add(investment: Investment): Outcome<Unit, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        investments += investment
        addedInTransaction += transactions.active
        return Outcome.Success(Unit)
    }

    override fun findOpen(customerId: CustomerId): Outcome<List<Investment>, DependencyUnavailable> =
        if (unavailable) {
            Outcome.Failure(DependencyUnavailable)
        } else {
            Outcome.Success(
                investments
                    .filter { it.customerId == customerId && it.status == InvestmentStatus.OPEN }
                    .sortedBy { it.purchasedAt },
            )
        }
}
