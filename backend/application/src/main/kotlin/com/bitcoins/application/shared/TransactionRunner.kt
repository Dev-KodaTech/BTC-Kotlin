package com.bitcoins.application.shared

import com.bitcoins.domain.shared.Outcome

/**
 * Porta de transação: executa [block] em uma única transação, que é confirmada quando o bloco
 * retorna [Outcome.Success] e desfeita quando retorna [Outcome.Failure].
 *
 * Se a própria transação não puder ser aberta ou confirmada (banco indisponível), o resultado é
 * `Failure(whenUnavailable)` e nada é alterado; o erro faz parte do contrato do caso de uso.
 */
interface TransactionRunner {
    fun <T, E> inTransaction(
        whenUnavailable: E,
        block: () -> Outcome<T, E>,
    ): Outcome<T, E>
}
