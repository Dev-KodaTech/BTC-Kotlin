package com.bitcoins.domain.trading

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

/**
 * Avaliação da posição (data-model.md seção 2.4; spec.md US5, cenários 1, 2 e 3a; FR-027, FR-028;
 * research.md R-16 D-1).
 */
class InvestmentPositionEvaluationTest {
    private val customerId = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))

    @Test
    fun `cenario 1 - cotacao acima do preco de compra da variacao +10,00 e valor bruto R$ 550,00`() {
        val investment = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val valuation = position(listOf(investment)).evaluate(quote(buy = "550000.00")).single()

        assertEquals(investment, valuation.investment)
        assertEquals("10.00", valuation.variationPercent.toPlainString())
        assertEquals(money("550.00"), valuation.currentGrossValue)
    }

    @Test
    fun `cenario 2 - cotacao abaixo do preco de compra da variacao -10,00 e valor bruto R$ 450,00`() {
        val investment = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val valuation = position(listOf(investment)).evaluate(quote(buy = "450000.00")).single()

        assertEquals("-10.00", valuation.variationPercent.toPlainString())
        assertEquals(money("450.00"), valuation.currentGrossValue)
    }

    @Test
    fun `a avaliacao usa o preco de compra da fonte, nao o de venda`() {
        val investment = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val valuation =
            position(listOf(investment)).evaluate(quote(buy = "550000.00", sell = "600000.00")).single()

        assertEquals("10.00", valuation.variationPercent.toPlainString())
        assertEquals(money("550.00"), valuation.currentGrossValue)
    }

    @Test
    fun `variacao negativa e arredondada para o valor mais baixo (FLOOR), -5,1724 vira -5,18`() {
        // (275000 − 290000) / 290000 × 100 = −5,172413...
        val investment = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "290000.00")

        val valuation = position(listOf(investment)).evaluate(quote(buy = "275000.00")).single()

        assertEquals("-5.18", valuation.variationPercent.toPlainString())
    }

    @Test
    fun `variacao positiva e arredondada para baixo, +5,1724 vira +5,17`() {
        // (305000 − 290000) / 290000 × 100 = 5,172413...
        val investment = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "290000.00")

        val valuation = position(listOf(investment)).evaluate(quote(buy = "305000.00")).single()

        assertEquals("5.17", valuation.variationPercent.toPlainString())
    }

    @Test
    fun `sem variacao o percentual e 0,00`() {
        val investment = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val valuation = position(listOf(investment)).evaluate(quote(buy = "500000.00")).single()

        assertEquals("0.00", valuation.variationPercent.toPlainString())
    }

    @Test
    fun `valor bruto atual e arredondado para baixo na 2a casa`() {
        // 0,00030000 × 333.333,33 = 99,999999 → 99,99.
        val investment = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00030000", price = "333333.33")

        val valuation = position(listOf(investment)).evaluate(quote(buy = "333333.33")).single()

        assertEquals(money("99.99"), valuation.currentGrossValue)
    }

    @Test
    fun `cenario 3a - reinvestimento criado hoje com data original 2 de janeiro fica entre 1 e 3 de janeiro`() {
        val first = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")
        val third = open(3, purchasedAt = "2026-01-03T12:00:00Z", quantity = "0.00100000", price = "500000.00")
        val reinvested =
            reinvestment(2, purchasedAt = "2026-01-02T12:00:00Z", createdAt = "2026-12-07T17:30:00Z", source = 9)

        // Na ordem de criação: o reinvestimento foi gravado por último.
        val position = position(listOf(first, third, reinvested))

        assertEquals(listOf(first, reinvested, third), position.investments)
        assertEquals(
            listOf(first.id, reinvested.id, third.id),
            position.evaluate(quote(buy = "550000.00")).map { it.investment.id },
        )
    }

    @Test
    fun `mesma data de compra mantem a ordem recebida, que vem da sequencia de gravacao`() {
        val earlier = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")
        val later = open(2, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00200000", price = "500000.00")

        assertEquals(listOf(earlier, later), position(listOf(earlier, later)).investments)
    }

    @Test
    fun `cada investimento e avaliado pelo seu proprio preco de compra`() {
        val cheap = open(1, purchasedAt = "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "400000.00")
        val expensive = open(2, purchasedAt = "2026-01-02T12:00:00Z", quantity = "0.00200000", price = "600000.00")

        val valuations = position(listOf(cheap, expensive)).evaluate(quote(buy = "500000.00"))

        assertEquals(listOf("25.00", "-16.67"), valuations.map { it.variationPercent.toPlainString() })
        assertEquals(listOf(money("500.00"), money("1000.00")), valuations.map { it.currentGrossValue })
    }

    @Test
    fun `posicao vazia nao tem avaliacoes`() {
        assertEquals(emptyList(), position(emptyList()).evaluate(quote(buy = "500000.00")))
    }

    @Test
    fun `posicao recusa investimento que nao esta aberto`() {
        val liquidated =
            (
                Investment.restore(
                    id = InvestmentId(UUID.fromString("00000000-0000-0000-0000-000000000001")),
                    customerId = customerId,
                    purchasedAt = Instant.parse("2026-01-01T12:00:00Z"),
                    investedAmount = money("500.00"),
                    purchasePrice = (BitcoinPrice.of(BigDecimal("500000.00")) as Outcome.Success).value,
                    quantity = (BitcoinAmount.of(BigDecimal("0.00100000")) as Outcome.Success).value,
                    status = InvestmentStatus.LIQUIDATED,
                    origin = InvestmentOrigin.PURCHASE,
                    sourceInvestmentId = null,
                    createdAt = Instant.parse("2026-01-01T12:00:00Z"),
                    liquidatedAt = Instant.parse("2026-01-02T12:00:00Z"),
                ) as Outcome.Success
            ).value
        val open = open(2, purchasedAt = "2026-01-02T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        assertEquals(Outcome.Failure(InvestmentNotOpen), InvestmentPosition.of(listOf(open, liquidated)))
    }

    private fun position(investments: List<Investment>): InvestmentPosition =
        (InvestmentPosition.of(investments) as Outcome.Success).value

    private fun open(
        index: Long,
        purchasedAt: String,
        quantity: String,
        price: String,
    ): Investment =
        restored(
            id = index,
            purchasedAt = purchasedAt,
            createdAt = purchasedAt,
            quantity = btc(quantity),
            price = price(price),
            origin = InvestmentOrigin.PURCHASE,
            source = null,
        )

    private fun reinvestment(
        index: Long,
        purchasedAt: String,
        createdAt: String,
        source: Long,
    ): Investment =
        restored(
            id = index,
            purchasedAt = purchasedAt,
            createdAt = createdAt,
            quantity = btc("0.00050000"),
            price = price("500000.00"),
            origin = InvestmentOrigin.REINVESTMENT,
            source = InvestmentId(UUID(0, source)),
        )

    @Suppress("LongParameterList")
    private fun restored(
        id: Long,
        purchasedAt: String,
        createdAt: String,
        quantity: BitcoinAmount,
        price: BitcoinPrice,
        origin: InvestmentOrigin,
        source: InvestmentId?,
    ): Investment =
        (
            Investment.restore(
                id = InvestmentId(UUID(0, id)),
                customerId = customerId,
                purchasedAt = Instant.parse(purchasedAt),
                investedAmount = quantity * price,
                purchasePrice = price,
                quantity = quantity,
                status = InvestmentStatus.OPEN,
                origin = origin,
                sourceInvestmentId = source,
                createdAt = Instant.parse(createdAt),
                liquidatedAt = null,
            ) as Outcome.Success
        ).value

    private fun quote(
        buy: String,
        sell: String = buy,
    ): Quote =
        (
            Quote.of(
                price(buy),
                price(sell),
                Instant.parse("2026-12-07T17:29:58Z"),
                Instant.parse("2026-12-07T17:30:00Z"),
            ) as Outcome.Success
        ).value

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value

    private fun price(raw: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(raw)) as Outcome.Success).value

    private fun btc(raw: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(raw)) as Outcome.Success).value
}
