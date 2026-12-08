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

/** Tipo de uma movimentação do extrato (data-model.md seção 2.5). */
@Serializable
enum class MovementType {
    DEPOSIT,
    PURCHASE,
    REDEMPTION,
    REINVESTMENT,
}

/**
 * Página do extrato (`GET /statement`), da movimentação mais recente para a mais antiga. As demais
 * páginas vão de `page = 1` até `totalPages - 1` (FR-040).
 */
@Serializable
data class StatementResponse(
    val items: List<LedgerEntryResponse>,
    val page: Int,
    val size: Int,
    val totalItems: Long,
    val totalPages: Int,
)

/**
 * Movimentação do extrato. `occurredAt` em ISO-8601 com offset; `brlAmount` e `price` com 2 casas;
 * `btcQuantity` com 8. `btcQuantity`, `price` e `investmentId` são `null` só em `DEPOSIT`;
 * `sourceInvestmentId` é preenchido só em `REINVESTMENT`. `price` é a cotação usada (compra e
 * resgate) ou o preço original (reinvestimento).
 */
@Serializable
data class LedgerEntryResponse(
    val id: String,
    val type: MovementType,
    val occurredAt: String,
    val operationId: String,
    val brlAmount: String,
    val btcQuantity: String?,
    val price: String?,
    val investmentId: String?,
    val sourceInvestmentId: String?,
)
