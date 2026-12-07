package com.bitcoins.application.account

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome

/** Persistência da conta do cliente (data-model.md seção 2.2). */
interface AccountRepository {
    /** Abre a conta do cliente com saldo zero, na transação corrente. */
    fun open(customerId: CustomerId): Outcome<Unit, DependencyUnavailable>
}
