package com.bitcoins.application.account

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.account.Account
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome

/** Persistência da conta do cliente (data-model.md seção 2.2). Toda operação recebe o `customerId` (FR-009). */
interface AccountRepository {
    /** Abre a conta do cliente com saldo zero, na transação corrente. */
    fun open(customerId: CustomerId): Outcome<Unit, DependencyUnavailable>

    /** Lê a conta sem travar (consultas). */
    fun find(customerId: CustomerId): Outcome<Account, DependencyUnavailable>

    /**
     * Lê a conta travada até o fim da transação corrente (`SELECT ... FOR UPDATE`). É o ponto de
     * serialização das operações do cliente: se outra operação a segurar por mais de
     * `Account.MAX_LOCK_WAIT`, devolve [LockAccountFailure.LockTimeout] (FR-052).
     */
    fun findForUpdate(customerId: CustomerId): Outcome<Account, LockAccountFailure>

    /** Grava o saldo da conta na transação corrente. */
    fun save(account: Account): Outcome<Unit, DependencyUnavailable>
}

sealed interface LockAccountFailure {
    /** Outra operação do mesmo cliente segurou a conta além da espera máxima. */
    data object LockTimeout : LockAccountFailure

    data object Unavailable : LockAccountFailure
}
