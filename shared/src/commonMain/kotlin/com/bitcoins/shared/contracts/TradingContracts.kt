package com.bitcoins.shared.contracts

import kotlinx.serialization.Serializable

/**
 * Posição do cliente (`GET /investments/position`): investimentos abertos do mais antigo para o
 * mais recente. `quote` é a cotação usada na avaliação, com `stale = true` quando é a última
 * conhecida; `null` se nunca houve cotação, e então a avaliação de cada item vem `null`.
 */
@Serializable
data class PositionResponse(
    val quote: QuoteResponse?,
    val investments: List<InvestmentResponse>,
)

/**
 * Investimento aberto avaliado. `purchasedAt` é a data de compra original, em ISO-8601 com offset;
 * `investedAmount`, `purchasePrice` e `currentGrossValue` em reais com 2 casas; `btcQuantity` com
 * 8 casas; `variationPercent` com 2 casas e sinal quando negativo. Os dois campos de avaliação são
 * `null` quando não há cotação (FR-029).
 */
@Serializable
data class InvestmentResponse(
    val id: String,
    val purchasedAt: String,
    val investedAmount: String,
    val purchasePrice: String,
    val btcQuantity: String,
    val variationPercent: String?,
    val currentGrossValue: String?,
)
