package com.bitcoins.domain.trading

import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Regra de compra (data-model.md seção 2.4; spec.md US4, cenários 1 e 2; FR-023, FR-024). */
class InvestmentPurchaseTest {
    private val id = InvestmentId(UUID.fromString("5a1d2c3b-4e5f-4a6b-8c7d-9e0f1a2b3c4d"))
    private val customerId = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val now = Instant.parse("2026-12-07T17:30:00Z")

    @Test
    fun `cenario 1 - R$ 500,00 a R$ 500 mil compra 0,00100000 BTC com os dados da operacao`() {
        val investment = purchased("500.00", sellPrice = "500000.00")

        assertEquals(id, investment.id)
        assertEquals(customerId, investment.customerId)
        assertEquals(now, investment.purchasedAt)
        assertEquals(now, investment.createdAt)
        assertEquals(money("500.00"), investment.investedAmount)
        assertEquals(price("500000.00"), investment.purchasePrice)
        assertEquals(btc("0.00100000"), investment.quantity)
        assertEquals(InvestmentStatus.OPEN, investment.status)
        assertEquals(InvestmentOrigin.PURCHASE, investment.origin)
        assertNull(investment.sourceInvestmentId)
        assertNull(investment.liquidatedAt)
    }

    @Test
    fun `cenario 2 - a quantidade e arredondada para baixo na 8a casa, nunca a favor do cliente`() {
        val investment = purchased("100.00", sellPrice = "333333.33")

        assertEquals(btc("0.00030000"), investment.quantity)
        assertEquals(money("100.00"), investment.investedAmount)
    }

    @Test
    fun `a compra usa o preco de venda da fonte, nao o de compra`() {
        val investment = purchased("1000.00", buyPrice = "400000.00", sellPrice = "500000.00")

        assertEquals(price("500000.00"), investment.purchasePrice)
        assertEquals(btc("0.00200000"), investment.quantity)
    }

    @Test
    fun `valor que nao compra a menor fracao de bitcoin e recusado`() {
        // R$ 0,01 a R$ 2.000.000,00 dá 0,000000005 BTC, que vira zero na 8ª casa.
        val result = Investment.purchase(id, customerId, amount("0.01"), quote(sellPrice = "2000000.00"), now)

        assertEquals(Outcome.Failure(AmountBelowMinimumFraction), result)
    }

    @Test
    fun `o menor valor que compra 1 satoshi e aceito`() {
        val investment = purchased("0.02", sellPrice = "2000000.00")

        assertEquals(btc("0.00000001"), investment.quantity)
    }

    @Test
    fun `investimento restaurado do banco mantem os dados e confere origem e liquidacao`() {
        val purchased = purchased("500.00", sellPrice = "500000.00")

        val restored =
            Investment.restore(
                id = purchased.id,
                customerId = purchased.customerId,
                purchasedAt = purchased.purchasedAt,
                investedAmount = purchased.investedAmount,
                purchasePrice = purchased.purchasePrice,
                quantity = purchased.quantity,
                status = InvestmentStatus.OPEN,
                origin = InvestmentOrigin.PURCHASE,
                sourceInvestmentId = null,
                createdAt = purchased.createdAt,
                liquidatedAt = null,
            )
        assertEquals(Outcome.Success(purchased), restored)

        val withoutSource =
            Investment.restore(
                id = purchased.id,
                customerId = purchased.customerId,
                purchasedAt = purchased.purchasedAt,
                investedAmount = purchased.investedAmount,
                purchasePrice = purchased.purchasePrice,
                quantity = purchased.quantity,
                status = InvestmentStatus.LIQUIDATED,
                origin = InvestmentOrigin.REINVESTMENT,
                sourceInvestmentId = null,
                createdAt = purchased.createdAt,
                liquidatedAt = null,
            )
        assertEquals(Outcome.Failure(InvalidInvestment), withoutSource)
    }

    private fun purchased(
        amount: String,
        buyPrice: String? = null,
        sellPrice: String,
    ): Investment {
        val result = Investment.purchase(id, customerId, amount(amount), quote(buyPrice ?: sellPrice, sellPrice), now)
        return assertIs<Outcome.Success<Investment>>(result).value
    }

    private fun quote(
        buyPrice: String? = null,
        sellPrice: String,
    ): Quote =
        (
            Quote.of(
                price(buyPrice ?: sellPrice),
                price(sellPrice),
                now.minusSeconds(2),
                now.minusSeconds(1),
            ) as Outcome.Success
        ).value

    private fun amount(raw: String): OperationAmount = (OperationAmount.of(BigDecimal(raw)) as Outcome.Success).value

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value

    private fun price(raw: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(raw)) as Outcome.Success).value

    private fun btc(raw: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(raw)) as Outcome.Success).value
}
