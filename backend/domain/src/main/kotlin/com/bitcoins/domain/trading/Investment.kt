package com.bitcoins.domain.trading

import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import java.time.Instant

enum class InvestmentStatus {
    OPEN,
    LIQUIDATED,
}

enum class InvestmentOrigin {
    PURCHASE,
    REINVESTMENT,
}

/**
 * Investimento em bitcoin do cliente (data-model.md seção 2.3).
 *
 * - [purchasedAt]: data de compra **original**, preservada no reinvestimento.
 * - [investedAmount]: na compra, o valor pedido; no reinvestimento, `floor2(quantity × purchasePrice)`.
 * - [purchasePrice]: preço de venda da fonte na compra original.
 * - [quantity]: sempre maior que zero.
 * - [sourceInvestmentId]: presente se, e somente se, [origin] é `REINVESTMENT`.
 * - [liquidatedAt]: presente se, e somente se, [status] é `LIQUIDATED`.
 *
 * Transição única, sem volta: `OPEN → LIQUIDATED`.
 */
@ConsistentCopyVisibility
data class Investment private constructor(
    val id: InvestmentId,
    val customerId: CustomerId,
    val purchasedAt: Instant,
    val investedAmount: Money,
    val purchasePrice: BitcoinPrice,
    val quantity: BitcoinAmount,
    val status: InvestmentStatus,
    val origin: InvestmentOrigin,
    val sourceInvestmentId: InvestmentId?,
    val createdAt: Instant,
    val liquidatedAt: Instant?,
) {
    /**
     * Liquidação na venda (FR-033): o investimento deixa de ser aberto em [at]. Só a
     * [InvestmentPosition], que contém apenas investimentos abertos, a aplica.
     */
    internal fun liquidate(at: Instant): Investment {
        check(status == InvestmentStatus.OPEN) { "Investimento $id já liquidado" }
        return copy(status = InvestmentStatus.LIQUIDATED, liquidatedAt = at)
    }

    companion object {
        /**
         * Reinvestimento da sobra de [source] na venda (FR-034): preserva a data e o preço da
         * compra original, de modo que a ordem de liquidação futura não muda;
         * `investedAmount = floor2(quantity × purchasePrice)`.
         */
        internal fun reinvest(
            id: InvestmentId,
            source: Investment,
            quantity: BitcoinAmount,
            now: Instant,
        ): Investment =
            Investment(
                id = id,
                customerId = source.customerId,
                purchasedAt = source.purchasedAt,
                investedAmount = quantity * source.purchasePrice,
                purchasePrice = source.purchasePrice,
                quantity = quantity,
                status = InvestmentStatus.OPEN,
                origin = InvestmentOrigin.REINVESTMENT,
                sourceInvestmentId = source.id,
                createdAt = now,
                liquidatedAt = null,
            )

        /**
         * Compra de bitcoin (FR-023, FR-024): `quantity = floor8(amount / quote.sellPrice)`. Se a
         * quantidade for zero, o valor não compra a menor fração e a compra é recusada.
         */
        fun purchase(
            id: InvestmentId,
            customerId: CustomerId,
            amount: OperationAmount,
            quote: Quote,
            now: Instant,
        ): Outcome<Investment, AmountBelowMinimumFraction> {
            val quantity = amount.money / quote.sellPrice
            if (quantity.isZero()) return Outcome.Failure(AmountBelowMinimumFraction)
            return Outcome.Success(
                Investment(
                    id = id,
                    customerId = customerId,
                    purchasedAt = now,
                    investedAmount = amount.money,
                    purchasePrice = quote.sellPrice,
                    quantity = quantity,
                    status = InvestmentStatus.OPEN,
                    origin = InvestmentOrigin.PURCHASE,
                    sourceInvestmentId = null,
                    createdAt = now,
                    liquidatedAt = null,
                ),
            )
        }

        /** Reconstrói um investimento gravado, conferindo as regras de presença por origem e estado. */
        @Suppress("LongParameterList")
        fun restore(
            id: InvestmentId,
            customerId: CustomerId,
            purchasedAt: Instant,
            investedAmount: Money,
            purchasePrice: BitcoinPrice,
            quantity: BitcoinAmount,
            status: InvestmentStatus,
            origin: InvestmentOrigin,
            sourceInvestmentId: InvestmentId?,
            createdAt: Instant,
            liquidatedAt: Instant?,
        ): Outcome<Investment, InvalidInvestment> {
            val consistent =
                !quantity.isZero() &&
                    (origin == InvestmentOrigin.REINVESTMENT) == (sourceInvestmentId != null) &&
                    (status == InvestmentStatus.LIQUIDATED) == (liquidatedAt != null)
            if (!consistent) return Outcome.Failure(InvalidInvestment)
            return Outcome.Success(
                Investment(
                    id = id,
                    customerId = customerId,
                    purchasedAt = purchasedAt,
                    investedAmount = investedAmount,
                    purchasePrice = purchasePrice,
                    quantity = quantity,
                    status = status,
                    origin = origin,
                    sourceInvestmentId = sourceInvestmentId,
                    createdAt = createdAt,
                    liquidatedAt = liquidatedAt,
                ),
            )
        }
    }
}

/** O valor não compra (ou não vende) a menor fração de bitcoin, 0,00000001 BTC (FR-023, FR-032). */
data object AmountBelowMinimumFraction : LiquidationError

/** Dados gravados que violam as regras de presença do investimento. */
data object InvalidInvestment
