package com.bitcoins.shared.contracts

import kotlinx.serialization.Serializable

/** Saldo disponível (`GET /account/balance`), em reais como string decimal neutra com 2 casas. */
@Serializable
data class BalanceResponse(
    val balance: String,
)

/**
 * Depósito registrado (`POST /account/deposits`). `amount` é o valor depositado e `balance` o saldo
 * já atualizado, ambos com 2 casas; `occurredAt` em ISO-8601 com offset.
 */
@Serializable
data class DepositResponse(
    val operationId: String,
    val amount: String,
    val balance: String,
    val occurredAt: String,
)
