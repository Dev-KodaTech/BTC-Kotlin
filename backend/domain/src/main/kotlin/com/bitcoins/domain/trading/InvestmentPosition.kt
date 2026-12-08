package com.bitcoins.domain.trading

import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import java.time.Instant

/** Avaliação de um investimento aberto por uma cotação (FR-027, FR-028). */
data class InvestmentValuation(
    val investment: Investment,
    val variationPercent: VariationPercent,
    val currentGrossValue: Money,
)

/** Resgate de um investimento alcançado pela venda: quantidade vendida e valor creditado (FR-035, FR-036). */
data class Redemption(
    val investmentId: InvestmentId,
    val soldQuantity: BitcoinAmount,
    val redeemedAmount: Money,
)

/**
 * Sobra do último investimento alcançado pela venda, reinvestida (FR-034): [investment] é o novo
 * investimento aberto e [source] o investimento liquidado de onde a sobra veio (FR-036).
 */
data class Reinvestment(
    val investment: Investment,
    val source: InvestmentId,
)

/**
 * Resultado da venda (data-model.md seção 2.4): [liquidated] são os investimentos alcançados, já
 * `LIQUIDATED`, na ordem FIFO, cada um com o seu [Redemption]; [reinvestment] é a sobra do último,
 * quando houver. [price] é o preço de compra da fonte usado em todos os resgates (FR-036).
 */
data class Liquidation(
    val price: BitcoinPrice,
    val redemptions: List<Redemption>,
    val liquidated: List<Investment>,
    val reinvestment: Reinvestment?,
) {
    /** Valor creditado na conta; nunca maior que o pedido (FR-035). */
    val totalRedeemed: Money = redemptions.fold(Money.ZERO) { sum, redemption -> sum + redemption.redeemedAmount }

    val soldQuantity: BitcoinAmount =
        redemptions.fold(BitcoinAmount.ZERO) { sum, redemption -> sum + redemption.soldQuantity }
}

/** Recusa previsível da venda. */
sealed interface LiquidationError

/** O valor pedido supera o valor bruto atual da posição inteira (FR-032). */
data object AmountExceedsPosition : LiquidationError

/** A posição só contém investimentos abertos; um liquidado entre eles é dado inconsistente. */
data object InvestmentNotOpen

/**
 * Posição do cliente (data-model.md seção 2.4): os investimentos abertos em ordem FIFO, pela data
 * de compra **original**. A ordenação é estável: na mesma data, vale a ordem recebida, que o
 * repositório entrega pela sequência de gravação. Assim um reinvestimento, gravado depois, ocupa o
 * lugar da sua data original (spec.md US5, cenário 3a).
 */
class InvestmentPosition private constructor(
    val investments: List<Investment>,
) {
    companion object {
        /** Posição dos [investments]; recusa com [InvestmentNotOpen] se algum não está aberto. */
        fun of(investments: List<Investment>): Outcome<InvestmentPosition, InvestmentNotOpen> =
            if (investments.all { it.status == InvestmentStatus.OPEN }) {
                Outcome.Success(InvestmentPosition(investments.sortedBy { it.purchasedAt }))
            } else {
                Outcome.Failure(InvestmentNotOpen)
            }
    }

    /**
     * Avalia cada investimento pelo preço de compra da fonte (`quote.buyPrice`), o que o cliente
     * receberia ao vender (FR-028):
     * - `currentGrossValue = floor2(quantity × buyPrice)`;
     * - `variationPercent = floor2(((buyPrice − purchasePrice) / purchasePrice) × 100)`.
     */
    fun evaluate(quote: Quote): List<InvestmentValuation> =
        investments.map {
            InvestmentValuation(
                investment = it,
                variationPercent = VariationPercent.between(it.purchasePrice, quote.buyPrice),
                currentGrossValue = it.quantity * quote.buyPrice,
            )
        }

    /**
     * Venda de [requested] reais pelo preço de compra da fonte (FR-032 a FR-035):
     *
     * 1. O valor da posição é a soma de `floor2(quantity × buyPrice)` de cada investimento
     *    (research.md R-16 D-2); acima dele, [AmountExceedsPosition].
     * 2. Percorre os investimentos em FIFO enquanto falta valor. Quem cabe inteiro no que falta é
     *    vendido por inteiro. O primeiro que não cabe vende `floor8(restante / buyPrice)`; se isso
     *    for zero, não é tocado; senão é liquidado, e a sobra vira um reinvestimento com a data e o
     *    preço originais e o identificador dado por [newInvestmentId]. Em ambos os casos a venda
     *    termina nele.
     * 3. Sem nenhuma quantidade vendida, [AmountBelowMinimumFraction] (research.md R-16 D-3).
     *
     * Cada resgate vale `floor2(vendido × buyPrice)`, de modo que o total creditado nunca supera o
     * pedido e pode ficar alguns centavos abaixo dele.
     */
    fun executeLiquidation(
        requested: OperationAmount,
        quote: Quote,
        now: Instant,
        newInvestmentId: () -> InvestmentId,
    ): Outcome<Liquidation, LiquidationError> {
        val price = quote.buyPrice
        val positionValue = investments.fold(Money.ZERO) { sum, investment -> sum + investment.quantity * price }
        if (requested.money > positionValue) return Outcome.Failure(AmountExceedsPosition)
        val liquidation = liquidate(requested.money, price, now, newInvestmentId)
        return if (liquidation.redemptions.isEmpty()) {
            Outcome.Failure(AmountBelowMinimumFraction)
        } else {
            Outcome.Success(liquidation)
        }
    }

    /** O laço do passo 2 de [executeLiquidation]; sem resgates, nada foi vendido. */
    private fun liquidate(
        requested: Money,
        price: BitcoinPrice,
        now: Instant,
        newInvestmentId: () -> InvestmentId,
    ): Liquidation {
        val redemptions = mutableListOf<Redemption>()
        val liquidated = mutableListOf<Investment>()
        var reinvestment: Reinvestment? = null
        var remaining = requested
        val pending = investments.iterator()
        var finished = false
        while (!finished && remaining > Money.ZERO && pending.hasNext()) {
            val investment = pending.next()
            val whole = investment.quantity * price
            // Cabe inteiro no que falta: vende tudo e segue com o restante.
            val wholeRemainder = (remaining - whole) as? Outcome.Success
            if (wholeRemainder != null) {
                redemptions += Redemption(investment.id, investment.quantity, whole)
                liquidated += investment.liquidate(now)
                remaining = wholeRemainder.value
            } else {
                // Não cabe: vende só o necessário, e a venda termina nele. Como o valor inteiro
                // supera o restante, a quantidade vendida é menor que a do investimento.
                val sold = remaining / price
                val leftover = (investment.quantity - sold) as? Outcome.Success
                if (!sold.isZero() && leftover != null) {
                    redemptions += Redemption(investment.id, sold, sold * price)
                    liquidated += investment.liquidate(now)
                    if (!leftover.value.isZero()) {
                        val reinvested = Investment.reinvest(newInvestmentId(), investment, leftover.value, now)
                        reinvestment = Reinvestment(reinvested, investment.id)
                    }
                }
                finished = true
            }
        }
        return Liquidation(price, redemptions, liquidated, reinvestment)
    }
}
