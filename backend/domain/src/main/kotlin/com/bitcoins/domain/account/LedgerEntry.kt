package com.bitcoins.domain.account

import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import java.time.Instant
import java.util.UUID

enum class LedgerEntryType {
    DEPOSIT,
    PURCHASE,
    REDEMPTION,
    REINVESTMENT,
}

/** Parte em bitcoin de um lançamento de compra, resgate ou reinvestimento. */
data class BitcoinMovement(
    val quantity: BitcoinAmount,
    val price: BitcoinPrice,
    val investmentId: InvestmentId,
)

/**
 * Lançamento imutável do extrato (data-model.md seção 2.5). Cada tipo tem a sua fábrica, que
 * garante a presença dos campos daquele tipo:
 *
 * | Campo | DEPOSIT | PURCHASE | REDEMPTION | REINVESTMENT |
 * |---|---|---|---|---|
 * | `btcQuantity`, `price`, `investmentId` | — | sim | sim | sim |
 * | `sourceInvestmentId` | — | — | — | sim |
 */
@ConsistentCopyVisibility
data class LedgerEntry private constructor(
    val id: UUID,
    val type: LedgerEntryType,
    val customerId: CustomerId,
    val operationId: OperationId,
    val occurredAt: Instant,
    val brlAmount: Money,
    val btcQuantity: BitcoinAmount?,
    val price: BitcoinPrice?,
    val investmentId: InvestmentId?,
    val sourceInvestmentId: InvestmentId?,
) {
    companion object {
        fun deposit(
            id: UUID,
            operation: OperationStamp,
            amount: OperationAmount,
        ): LedgerEntry = entry(id, LedgerEntryType.DEPOSIT, operation, amount.money, movement = null, source = null)

        /** [invested]: valor investido; [movement]: quantidade comprada e `sellPrice` usado. */
        fun purchase(
            id: UUID,
            operation: OperationStamp,
            invested: Money,
            movement: BitcoinMovement,
        ): LedgerEntry = entry(id, LedgerEntryType.PURCHASE, operation, invested, movement, source = null)

        /** [redeemed]: valor resgatado; [movement]: quantidade vendida e `buyPrice` usado. */
        fun redemption(
            id: UUID,
            operation: OperationStamp,
            redeemed: Money,
            movement: BitcoinMovement,
        ): LedgerEntry = entry(id, LedgerEntryType.REDEMPTION, operation, redeemed, movement, source = null)

        /** [movement]: quantidade reinvestida e preço original; [source]: investimento de origem. */
        fun reinvestment(
            id: UUID,
            operation: OperationStamp,
            amount: Money,
            movement: BitcoinMovement,
            source: InvestmentId,
        ): LedgerEntry = entry(id, LedgerEntryType.REINVESTMENT, operation, amount, movement, source)

        private fun entry(
            id: UUID,
            type: LedgerEntryType,
            operation: OperationStamp,
            brlAmount: Money,
            movement: BitcoinMovement?,
            source: InvestmentId?,
        ): LedgerEntry =
            LedgerEntry(
                id = id,
                type = type,
                customerId = operation.customerId,
                operationId = operation.operationId,
                occurredAt = operation.occurredAt,
                brlAmount = brlAmount,
                btcQuantity = movement?.quantity,
                price = movement?.price,
                investmentId = movement?.investmentId,
                sourceInvestmentId = source,
            )
    }
}
