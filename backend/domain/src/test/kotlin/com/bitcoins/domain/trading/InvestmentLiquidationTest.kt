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
import kotlin.test.assertTrue

/**
 * Regra de venda (data-model.md seção 2.4; spec.md US6, cenários 1, 2, 3, 4 e 7 e Edge Cases;
 * FR-032 a FR-035; research.md R-16 D-2 e D-3).
 */
class InvestmentLiquidationTest {
    private val customerId = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val now = Instant.parse("2026-12-07T17:30:00Z")
    private val reinvestmentId = InvestmentId(UUID(0, 99))
    private var reinvestmentIds = 0

    @Test
    fun `cenario 1 - resgate do valor exato liquida o investimento por completo, sem reinvestimento`() {
        val only = open(1, "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val liquidation = liquidate(listOf(only), requested = "500.00", buy = "500000.00")

        assertEquals(listOf(Redemption(only.id, btc("0.00100000"), money("500.00"))), liquidation.redemptions)
        assertEquals(money("500.00"), liquidation.totalRedeemed)
        assertEquals(btc("0.00100000"), liquidation.soldQuantity)
        assertEquals(price("500000.00"), liquidation.price)
        assertNull(liquidation.reinvestment)
        val liquidated = liquidation.liquidated.single()
        assertEquals(only.id, liquidated.id)
        assertEquals(InvestmentStatus.LIQUIDATED, liquidated.status)
        assertEquals(now, liquidated.liquidatedAt)
        assertEquals(0, reinvestmentIds)
    }

    @Test
    fun `cenario 2 - liquida I1 por inteiro, I2 em parte e reinveste a sobra com data e preco originais`() {
        val i1 = open(1, "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "400000.00")
        val i2 = open(2, "2026-01-02T12:00:00Z", quantity = "0.00100000", price = "450000.00")

        val liquidation = liquidate(listOf(i1, i2), requested = "750.00", buy = "500000.00")

        assertEquals(
            listOf(
                Redemption(i1.id, btc("0.00100000"), money("500.00")),
                Redemption(i2.id, btc("0.00050000"), money("250.00")),
            ),
            liquidation.redemptions,
        )
        assertEquals(money("750.00"), liquidation.totalRedeemed)
        assertEquals(btc("0.00150000"), liquidation.soldQuantity)
        assertEquals(listOf(i1.id, i2.id), liquidation.liquidated.map { it.id })
        assertTrue(liquidation.liquidated.all { it.status == InvestmentStatus.LIQUIDATED && it.liquidatedAt == now })

        assertEquals(i2.id, liquidation.reinvestment?.source)
        val reinvestment = assertIs<Reinvestment>(liquidation.reinvestment).investment
        assertEquals(reinvestmentId, reinvestment.id)
        assertEquals(customerId, reinvestment.customerId)
        assertEquals(InvestmentOrigin.REINVESTMENT, reinvestment.origin)
        assertEquals(InvestmentStatus.OPEN, reinvestment.status)
        assertEquals(i2.id, reinvestment.sourceInvestmentId)
        assertEquals(btc("0.00050000"), reinvestment.quantity)
        assertEquals(i2.purchasedAt, reinvestment.purchasedAt)
        assertEquals(price("450000.00"), reinvestment.purchasePrice)
        // floor2(0,0005 × 450.000) = 225,00.
        assertEquals(money("225.00"), reinvestment.investedAmount)
        assertEquals(now, reinvestment.createdAt)
        assertNull(reinvestment.liquidatedAt)
    }

    @Test
    fun `cenario 3 - o reinvestimento e liquidado pela data de compra original, nao pela de criacao`() {
        val i3 = open(3, "2026-01-03T12:00:00Z", quantity = "0.00100000", price = "500000.00")
        val reinvested = reinvestment(2, "2026-01-02T12:00:00Z", createdAt = "2026-12-01T12:00:00Z", source = 1)

        // Na ordem de gravação: o reinvestimento foi criado depois de I3.
        val liquidation = liquidate(listOf(i3, reinvested), requested = "250.00", buy = "500000.00")

        assertEquals(listOf(reinvested.id), liquidation.liquidated.map { it.id })
        assertEquals(listOf(Redemption(reinvested.id, btc("0.00050000"), money("250.00"))), liquidation.redemptions)
        assertNull(liquidation.reinvestment)
    }

    @Test
    fun `cenario 4 - valor acima do valor da posicao recusa com AmountExceedsPosition`() {
        val i1 = open(1, "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "400000.00")
        val i2 = open(2, "2026-01-02T12:00:00Z", quantity = "0.00100000", price = "450000.00")

        val result = position(i1, i2).executeLiquidation(amount("1000.01"), quote("500000.00"), now, ::nextId)

        assertEquals(Outcome.Failure(AmountExceedsPosition), result)
        assertEquals(0, reinvestmentIds)
    }

    @Test
    fun `o valor da posicao inteira pode ser resgatado e liquida tudo`() {
        val i1 = open(1, "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "400000.00")
        val i2 = open(2, "2026-01-02T12:00:00Z", quantity = "0.00100000", price = "450000.00")

        val liquidation = liquidate(listOf(i1, i2), requested = "1000.00", buy = "500000.00")

        assertEquals(listOf(i1.id, i2.id), liquidation.liquidated.map { it.id })
        assertEquals(money("1000.00"), liquidation.totalRedeemed)
        assertNull(liquidation.reinvestment)
    }

    @Test
    fun `o valor da posicao e a soma dos valores de cada investimento arredondados para baixo (D-2)`() {
        // Cada um vale floor2(0,00000003 × 500.000) = floor2(0,015) = 0,01; a soma exata seria 0,03.
        val i1 = open(1, "2026-01-01T12:00:00Z", quantity = "0.00000003", price = "500000.00")
        val i2 = open(2, "2026-01-02T12:00:00Z", quantity = "0.00000003", price = "500000.00")

        val result = position(i1, i2).executeLiquidation(amount("0.03"), quote("500000.00"), now, ::nextId)

        assertEquals(Outcome.Failure(AmountExceedsPosition), result)
        assertIs<Outcome.Success<Liquidation>>(
            position(i1, i2).executeLiquidation(amount("0.02"), quote("500000.00"), now, ::nextId),
        )
    }

    @Test
    fun `cenario 7 - quantidade vendida para baixo na 8a casa e valor resgatado para baixo na 2a casa`() {
        val only = open(1, "2026-01-01T12:00:00Z", quantity = "0.01000000", price = "300000.00")

        // 100 / 333.333,33 = 0,000300000003 → 0,00030000; 0,0003 × 333.333,33 = 99,999999 → 99,99.
        val liquidation = liquidate(listOf(only), requested = "100.00", buy = "333333.33")

        val redemption = liquidation.redemptions.single()
        assertEquals(btc("0.00030000"), redemption.soldQuantity)
        assertEquals(money("99.99"), redemption.redeemedAmount)
        assertEquals(money("99.99"), liquidation.totalRedeemed)
        assertTrue(liquidation.totalRedeemed < money("100.00"))
        assertEquals(btc("0.00970000"), liquidation.reinvestment?.investment?.quantity)
    }

    @Test
    fun `o valor creditado nunca excede o pedido`() {
        val investments =
            listOf(
                open(1, "2026-01-01T12:00:00Z", quantity = "0.00123457", price = "287654.32"),
                open(2, "2026-01-02T12:00:00Z", quantity = "0.00098765", price = "312345.67"),
                open(3, "2026-01-03T12:00:00Z", quantity = "0.00314159", price = "299999.99"),
            )
        listOf("0.01", "1.23", "333.33", "999.99", "1234.56", "1580.00").forEach { requested ->
            val liquidation = liquidate(investments, requested, buy = "301234.56")

            assertTrue(liquidation.totalRedeemed <= money(requested), requested)
            assertEquals(
                liquidation.totalRedeemed,
                liquidation.redemptions.fold(Money.ZERO) { sum, redemption -> sum + redemption.redeemedAmount },
                requested,
            )
        }
    }

    @Test
    fun `a quantidade e conservada - vendida mais reinvestida e igual a dos investimentos alcancados`() {
        val i1 = open(1, "2026-01-01T12:00:00Z", quantity = "0.00123457", price = "287654.32")
        val i2 = open(2, "2026-01-02T12:00:00Z", quantity = "0.00098765", price = "312345.67")

        val liquidation = liquidate(listOf(i1, i2), requested = "500.00", buy = "301234.56")

        val reached = liquidation.liquidated.fold(BitcoinAmount.ZERO) { sum, investment -> sum + investment.quantity }
        val reinvested = liquidation.reinvestment?.investment?.quantity ?: BitcoinAmount.ZERO
        assertEquals(reached, liquidation.soldQuantity + reinvested)
    }

    @Test
    fun `liquidacao total de um investimento cujo valor zera nao conta como venda de zero`() {
        // 0,00000001 × 500.000 = 0,005 → 0,00: o investimento é alcançado e vendido por inteiro.
        val dust = open(1, "2026-01-01T12:00:00Z", quantity = "0.00000001", price = "500000.00")
        val big = open(2, "2026-01-02T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val liquidation = liquidate(listOf(dust, big), requested = "100.00", buy = "500000.00")

        assertEquals(
            listOf(
                Redemption(dust.id, btc("0.00000001"), money("0.00")),
                Redemption(big.id, btc("0.00020000"), money("100.00")),
            ),
            liquidation.redemptions,
        )
        assertEquals(btc("0.00080000"), liquidation.reinvestment?.investment?.quantity)
    }

    @Test
    fun `venda cuja quantidade vendida seria zero recusa com AmountBelowMinimumFraction (D-3)`() {
        // 0,01 / 2.000.000 = 0,000000005 → 0,00000000.
        val only = open(1, "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val result = position(only).executeLiquidation(amount("0.01"), quote("2000000.00"), now, ::nextId)

        assertEquals(Outcome.Failure(AmountBelowMinimumFraction), result)
        assertEquals(0, reinvestmentIds)
    }

    @Test
    fun `parcela final com quantidade zero nao toca o investimento e encerra a liquidacao`() {
        // I1 vale 500,00; os 0,01 restantes compram 0,000000005 BTC de I2 → 0: I2 fica intacto.
        val i1 = open(1, "2026-01-01T12:00:00Z", quantity = "0.00025000", price = "500000.00")
        val i2 = open(2, "2026-01-02T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val liquidation = liquidate(listOf(i1, i2), requested = "500.01", buy = "2000000.00")

        assertEquals(listOf(i1.id), liquidation.liquidated.map { it.id })
        assertEquals(money("500.00"), liquidation.totalRedeemed)
        assertNull(liquidation.reinvestment)
    }

    @Test
    fun `a venda usa o preco de compra da fonte, nao o de venda`() {
        val only = open(1, "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "500000.00")

        val liquidation =
            assertIs<Outcome.Success<Liquidation>>(
                position(only).executeLiquidation(amount("500.00"), quote("500000.00", "600000.00"), now, ::nextId),
            ).value

        assertEquals(price("500000.00"), liquidation.price)
        assertEquals(listOf(only.id), liquidation.liquidated.map { it.id })
        assertNull(liquidation.reinvestment)
    }

    @Test
    fun `investimento que vale exatamente o restante e vendido inteiro e o seguinte nao e tocado`() {
        val i1 = open(1, "2026-01-01T12:00:00Z", quantity = "0.00100000", price = "400000.00")
        val i2 = open(2, "2026-01-02T12:00:00Z", quantity = "0.00100000", price = "450000.00")
        val i3 = open(3, "2026-01-03T12:00:00Z", quantity = "0.00100000", price = "450000.00")

        val liquidation = liquidate(listOf(i1, i2, i3), requested = "1000.00", buy = "500000.00")

        assertEquals(listOf(i1.id, i2.id), liquidation.liquidated.map { it.id })
        assertEquals(listOf(btc("0.00100000"), btc("0.00100000")), liquidation.redemptions.map { it.soldQuantity })
        assertNull(liquidation.reinvestment)
        assertEquals(0, reinvestmentIds)
    }

    @Test
    fun `parcela que nao cabe sempre deixa sobra positiva, ainda que de 1 satoshi`() {
        // Vale floor2(0,00100001 × 500.000) = 500,00 e o pedido é 499,99: vende 0,00099998 e sobra 0,00000003.
        val only = open(1, "2026-01-01T12:00:00Z", quantity = "0.00100001", price = "500000.00")

        val liquidation = liquidate(listOf(only), requested = "499.99", buy = "500000.00")

        assertEquals(btc("0.00099998"), liquidation.soldQuantity)
        val reinvested = assertIs<Reinvestment>(liquidation.reinvestment).investment
        assertEquals(btc("0.00000003"), reinvested.quantity)
        assertEquals(only.quantity, liquidation.soldQuantity + reinvested.quantity)
    }

    @Test
    fun `posicao vazia recusa qualquer valor com AmountExceedsPosition`() {
        assertEquals(
            Outcome.Failure(AmountExceedsPosition),
            position().executeLiquidation(amount("0.01"), quote("500000.00"), now, ::nextId),
        )
    }

    private fun liquidate(
        investments: List<Investment>,
        requested: String,
        buy: String,
    ): Liquidation =
        assertIs<Outcome.Success<Liquidation>>(
            position(investments).executeLiquidation(amount(requested), quote(buy), now, ::nextId),
        ).value

    private fun nextId(): InvestmentId {
        reinvestmentIds++
        return reinvestmentId
    }

    private fun position(vararg investments: Investment): InvestmentPosition = position(investments.toList())

    private fun position(investments: List<Investment>): InvestmentPosition =
        assertIs<Outcome.Success<InvestmentPosition>>(InvestmentPosition.of(investments)).value

    private fun open(
        index: Long,
        purchasedAt: String,
        quantity: String,
        price: String,
    ): Investment = restored(index, purchasedAt, purchasedAt, btc(quantity), price(price), source = null)

    private fun reinvestment(
        index: Long,
        purchasedAt: String,
        createdAt: String,
        source: Long,
    ): Investment =
        restored(
            index,
            purchasedAt,
            createdAt,
            btc("0.00050000"),
            price("450000.00"),
            source = InvestmentId(UUID(0, source)),
        )

    @Suppress("LongParameterList")
    private fun restored(
        id: Long,
        purchasedAt: String,
        createdAt: String,
        quantity: BitcoinAmount,
        price: BitcoinPrice,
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
                origin = if (source == null) InvestmentOrigin.PURCHASE else InvestmentOrigin.REINVESTMENT,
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
                Instant.parse("2026-12-07T17:29:59Z"),
            ) as Outcome.Success
        ).value

    private fun amount(raw: String): OperationAmount = (OperationAmount.of(BigDecimal(raw)) as Outcome.Success).value

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value

    private fun price(raw: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(raw)) as Outcome.Success).value

    private fun btc(raw: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(raw)) as Outcome.Success).value
}
