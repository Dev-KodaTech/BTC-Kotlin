package com.bitcoins.infrastructure.persistence.account

import com.bitcoins.domain.account.BitcoinMovement
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.LedgerEntryType
import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome

/**
 * Reconstrói o [LedgerEntry] de uma linha pela fábrica do tipo, que garante os campos daquele tipo.
 * Falha com [IllegalStateException] se a linha viola alguma regra: as `CHECK` do banco a impedem,
 * então é dado inconsistente, não erro do cliente.
 */
object LedgerEntryMapper {
    fun toDomain(entity: LedgerEntryEntity): LedgerEntry {
        val stamp = OperationStamp(CustomerId(entity.customerId), OperationId(entity.operationId), entity.occurredAt)
        return when (typeOf(entity)) {
            LedgerEntryType.DEPOSIT -> {
                val amount = OperationAmount.of(entity.brlAmount).valueOrFail(entity, "brl_amount")
                LedgerEntry.deposit(entity.id, stamp, amount)
            }

            LedgerEntryType.PURCHASE -> {
                LedgerEntry.purchase(entity.id, stamp, money(entity), movement(entity))
            }

            LedgerEntryType.REDEMPTION -> {
                LedgerEntry.redemption(entity.id, stamp, money(entity), movement(entity))
            }

            LedgerEntryType.REINVESTMENT -> {
                val source = entity.sourceInvestmentId ?: inconsistent(entity, "source_investment_id")
                LedgerEntry.reinvestment(entity.id, stamp, money(entity), movement(entity), InvestmentId(source))
            }
        }
    }

    private fun typeOf(entity: LedgerEntryEntity): LedgerEntryType =
        LedgerEntryType.entries.firstOrNull { it.name == entity.type } ?: inconsistent(entity, "type")

    private fun money(entity: LedgerEntryEntity): Money = Money.of(entity.brlAmount).valueOrFail(entity, "brl_amount")

    private fun movement(entity: LedgerEntryEntity): BitcoinMovement =
        BitcoinMovement(
            quantity =
                BitcoinAmount
                    .of(entity.btcQuantity ?: inconsistent(entity, "btc_quantity"))
                    .valueOrFail(entity, "btc_quantity"),
            price = BitcoinPrice.of(entity.price ?: inconsistent(entity, "price")).valueOrFail(entity, "price"),
            investmentId = InvestmentId(entity.investmentId ?: inconsistent(entity, "investment_id")),
        )

    private fun <T> Outcome<T, *>.valueOrFail(
        entity: LedgerEntryEntity,
        field: String,
    ): T = (this as? Outcome.Success)?.value ?: inconsistent(entity, field)

    private fun inconsistent(
        entity: LedgerEntryEntity,
        field: String,
    ): Nothing = error("Lançamento ${entity.id} inconsistente: $field")
}
