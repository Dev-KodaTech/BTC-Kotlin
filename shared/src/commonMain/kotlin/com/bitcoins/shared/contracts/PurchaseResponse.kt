package com.bitcoins.shared.contracts

import kotlinx.serialization.Serializable

/**
 * Compra executada (`POST /investments/purchases`). `investedAmount`, `price` (preço de venda da
 * fonte usado na compra) e `balance` (saldo já debitado) em reais com 2 casas; `btcQuantity` com 8
 * casas; `occurredAt` em ISO-8601 com offset. Todos os números como string decimal neutra.
 */
@Serializable
data class PurchaseResponse(
    val operationId: String,
    val investmentId: String,
    val investedAmount: String,
    val btcQuantity: String,
    val price: String,
    val balance: String,
    val occurredAt: String,
)
