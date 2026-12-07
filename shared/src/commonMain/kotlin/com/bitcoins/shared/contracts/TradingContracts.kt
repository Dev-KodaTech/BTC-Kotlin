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

/**
 * Venda executada (`POST /investments/sales`). `redeemedAmount` é o valor efetivamente creditado e
 * pode ser alguns centavos menor que `requestedAmount` (FR-035); `price` é o preço de compra da
 * fonte usado em todos os resgates; `balance` é o saldo já creditado. `redemptions` traz um item
 * por investimento liquidado, em ordem FIFO; `reinvestment` é `null` quando não sobrou bitcoin.
 */
@Serializable
data class SaleResponse(
    val operationId: String,
    val requestedAmount: String,
    val redeemedAmount: String,
    val btcQuantitySold: String,
    val price: String,
    val balance: String,
    val occurredAt: String,
    val redemptions: List<RedemptionResponse>,
    val reinvestment: ReinvestmentResponse?,
)

/** Resgate de um investimento: quantidade vendida (8 casas) e valor resgatado (2 casas). */
@Serializable
data class RedemptionResponse(
    val investmentId: String,
    val btcQuantity: String,
    val amount: String,
)

/**
 * Sobra de bitcoin reinvestida (FR-034): novo investimento com o preço e a data de compra do
 * investimento de origem; `investedAmount = floor2(btcQuantity × purchasePrice)`.
 */
@Serializable
data class ReinvestmentResponse(
    val investmentId: String,
    val sourceInvestmentId: String,
    val btcQuantity: String,
    val investedAmount: String,
    val purchasePrice: String,
    val purchasedAt: String,
)

/**
 * Volume do dia na plataforma inteira (`GET /market/daily-volume`; FR-041 a FR-043). `date` é o dia
 * civil corrente em America/Sao_Paulo (`AAAA-MM-DD`); `boughtBtc` e `soldBtc` com 8 casas. O
 * reinvestimento de uma venda parcial não conta como compra.
 */
@Serializable
data class DailyVolumeResponse(
    val date: String,
    val boughtBtc: String,
    val soldBtc: String,
)
