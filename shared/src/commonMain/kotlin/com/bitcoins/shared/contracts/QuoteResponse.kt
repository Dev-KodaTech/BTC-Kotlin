package com.bitcoins.shared.contracts

import kotlinx.serialization.Serializable

/**
 * Cotação atual (`GET /quotes/current`). `buyPrice` é o preço pelo qual a fonte compra (o cliente
 * recebe ao vender) e `sellPrice` o preço pelo qual a fonte vende (o cliente paga ao comprar), ambos
 * com 2 casas. `quotedAt` é a data e hora informada pela fonte, em ISO-8601 com offset. `stale` é
 * `true` quando é a última cotação conhecida, devolvida porque a fonte está indisponível.
 */
@Serializable
data class QuoteResponse(
    val buyPrice: String,
    val sellPrice: String,
    val quotedAt: String,
    val stale: Boolean,
)
