package com.bitcoins.domain.account

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import java.time.Duration

/**
 * Conta do cliente (data-model.md seção 2.2): saldo em reais, nunca negativo e sem teto.
 *
 * A linha da conta é o ponto de serialização de todas as operações de escrita do cliente: o caso
 * de uso a carrega travada antes de ler saldo ou investimentos (FR-052).
 */
data class Account(
    val customerId: CustomerId,
    val balance: Money,
) {
    fun deposit(amount: OperationAmount): Account = credit(amount.money)

    fun credit(amount: Money): Account = copy(balance = balance + amount)

    fun debit(amount: Money): Outcome<Account, InsufficientBalance> =
        when (val remaining = balance - amount) {
            is Outcome.Success -> Outcome.Success(copy(balance = remaining.value))
            is Outcome.Failure -> Outcome.Failure(InsufficientBalance)
        }

    companion object {
        /**
         * Espera máxima pela conta travada por outra operação do mesmo cliente; passado esse
         * tempo, a operação é recusada sem alterar nada (FR-052; research.md R-16 D-4).
         */
        val MAX_LOCK_WAIT: Duration = Duration.ofSeconds(5)

        fun open(customerId: CustomerId): Account = Account(customerId, Money.ZERO)
    }
}

/** Débito maior que o saldo (FR-022). */
data object InsufficientBalance
