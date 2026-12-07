package com.bitcoins.infrastructure.persistence.trading

import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Investment
import com.bitcoins.domain.trading.InvestmentOrigin
import com.bitcoins.domain.trading.InvestmentStatus

/** Conversão entre [Investment] e [InvestmentEntity]. */
object InvestmentMapper {
    fun toEntity(investment: Investment): InvestmentEntity =
        InvestmentEntity(
            id = investment.id.value,
            customerId = investment.customerId.value,
            purchasedAt = investment.purchasedAt,
            investedAmount = investment.investedAmount.amount,
            purchasePrice = investment.purchasePrice.amount,
            quantity = investment.quantity.quantity,
            status = investment.status.name,
            origin = investment.origin.name,
            sourceInvestmentId = investment.sourceInvestmentId?.value,
            createdAt = investment.createdAt,
            liquidatedAt = investment.liquidatedAt,
        )

    /**
     * Falha com [IllegalStateException] se a linha viola alguma regra do domínio: o banco a impede,
     * então é dado inconsistente, não erro do cliente.
     */
    fun toDomain(entity: InvestmentEntity): Investment =
        Investment
            .restore(
                id = InvestmentId(entity.id),
                customerId = CustomerId(entity.customerId),
                purchasedAt = entity.purchasedAt,
                investedAmount = Money.of(entity.investedAmount).valueOrFail(entity, "invested_amount"),
                purchasePrice = BitcoinPrice.of(entity.purchasePrice).valueOrFail(entity, "purchase_price"),
                quantity = BitcoinAmount.of(entity.quantity).valueOrFail(entity, "quantity"),
                status = enumOf<InvestmentStatus>(entity, entity.status),
                origin = enumOf<InvestmentOrigin>(entity, entity.origin),
                sourceInvestmentId = entity.sourceInvestmentId?.let(::InvestmentId),
                createdAt = entity.createdAt,
                liquidatedAt = entity.liquidatedAt,
            ).valueOrFail(entity, "regras de presença")

    private fun <T> Outcome<T, *>.valueOrFail(
        entity: InvestmentEntity,
        field: String,
    ): T = (this as? Outcome.Success)?.value ?: error("Investimento ${entity.id} inconsistente: $field")

    private inline fun <reified E : Enum<E>> enumOf(
        entity: InvestmentEntity,
        name: String,
    ): E = enumValues<E>().firstOrNull { it.name == name } ?: error("Investimento ${entity.id} inconsistente: $name")
}
