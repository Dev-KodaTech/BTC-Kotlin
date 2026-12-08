package com.bitcoins.application.trading

import com.bitcoins.application.quotation.CurrentQuote
import com.bitcoins.application.quotation.FakeQuoteProvider
import com.bitcoins.application.quotation.GetCurrentQuote
import com.bitcoins.application.quotation.InMemoryQuoteCache
import com.bitcoins.application.quotation.QuoteUnavailable
import com.bitcoins.application.quotation.quote
import com.bitcoins.application.shared.FakeTransactionRunner
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Investment
import com.bitcoins.domain.trading.InvestmentOrigin
import com.bitcoins.domain.trading.InvestmentStatus
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Caso de uso da posição (plan.md, Posição; spec.md US5; FR-027 a FR-029). */
class GetPositionTest {
    private val investments = InMemoryInvestmentRepository(FakeTransactionRunner())
    private val source = FakeQuoteProvider()
    private val cache = InMemoryQuoteCache()
    private val getPosition = GetPosition(investments, GetCurrentQuote(source, cache))

    private val ana = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val bia = CustomerId(UUID.fromString("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c"))

    private val fresh = quote("550000.00", "551000.00")
    private val lastKnown =
        quote("450000.00", "451000.00", quotedAt = "2026-12-07T16:00:00Z", receivedAt = "2026-12-07T16:00:01Z")

    @Test
    fun `cenario 1 - le os abertos do cliente em FIFO e avalia pela cotacao fresca`() {
        val first = investment(ana, 1, "2026-01-01T12:00:00Z")
        val third = investment(ana, 3, "2026-01-03T12:00:00Z")
        val second = investment(ana, 2, "2026-01-02T12:00:00Z", origin = InvestmentOrigin.REINVESTMENT)
        investments.investments += listOf(first, third, second)
        source.enqueue(Outcome.Success(fresh))

        val position = success(getPosition(ana))

        assertEquals(listOf(ana), investments.openReads)
        assertEquals(CurrentQuote(fresh, stale = false), position.quote)
        assertEquals(listOf(first, second, third), position.entries.map { it.investment })
        position.entries.forEach {
            assertEquals("10.00", it.variationPercent?.toPlainString())
            assertEquals(money("550.00"), it.currentGrossValue)
        }
    }

    @Test
    fun `cotacao em cache e reaproveitada sem ir a fonte (FR-017)`() {
        investments.investments += investment(ana, 1, "2026-01-01T12:00:00Z")
        cache.current = fresh

        val position = success(getPosition(ana))

        assertEquals(CurrentQuote(fresh, stale = false), position.quote)
        assertEquals(0, source.calls)
    }

    @Test
    fun `cenario 5 - fonte fora do ar avalia pela ultima conhecida sinalizada como defasada (FR-029)`() {
        investments.investments += investment(ana, 1, "2026-01-01T12:00:00Z")
        cache.lastKnown = lastKnown
        source.enqueue(Outcome.Failure(QuoteUnavailable))

        val position = success(getPosition(ana))

        assertEquals(CurrentQuote(lastKnown, stale = true), position.quote)
        val entry = position.entries.single()
        assertEquals("-10.00", entry.variationPercent?.toPlainString())
        assertEquals(money("450.00"), entry.currentGrossValue)
    }

    @Test
    fun `QuoteUnavailable sem nenhuma cotacao conhecida vira posicao sem variacao e valor bruto (FR-029)`() {
        val only = investment(ana, 1, "2026-01-01T12:00:00Z")
        investments.investments += only
        source.enqueue(Outcome.Failure(QuoteUnavailable))

        val position = success(getPosition(ana))

        assertNull(position.quote)
        assertEquals(listOf(PositionEntry(only, variationPercent = null, currentGrossValue = null)), position.entries)
    }

    @Test
    fun `cenario 3 - cliente sem investimentos abertos recebe lista vazia`() {
        source.enqueue(Outcome.Success(fresh))

        val position = success(getPosition(ana))

        assertEquals(emptyList(), position.entries)
        assertEquals(CurrentQuote(fresh, stale = false), position.quote)
    }

    @Test
    fun `cenario 4 - investimento liquidado nao aparece`() {
        val open = investment(ana, 1, "2026-01-01T12:00:00Z")
        val liquidated = investment(ana, 2, "2026-01-02T12:00:00Z", status = InvestmentStatus.LIQUIDATED)
        investments.investments += listOf(open, liquidated)
        source.enqueue(Outcome.Success(fresh))

        assertEquals(listOf(open), success(getPosition(ana)).entries.map { it.investment })
    }

    @Test
    fun `cenario 6 - cada cliente ve apenas os seus investimentos`() {
        val ofAna = investment(ana, 1, "2026-01-01T12:00:00Z")
        val ofBia = investment(bia, 2, "2026-01-01T12:00:00Z")
        investments.investments += listOf(ofAna, ofBia)
        cache.current = fresh

        assertEquals(listOf(ofBia), success(getPosition(bia)).entries.map { it.investment })
        assertEquals(listOf(bia), investments.openReads)
    }

    @Test
    fun `falha ao ler os investimentos vira ServiceUnavailable sem consultar a cotacao`() {
        investments.unavailable = true

        assertEquals(Outcome.Failure(GetPositionError.ServiceUnavailable), getPosition(ana))
        assertEquals(0, source.calls)
    }

    private fun success(result: Outcome<Position, GetPositionError>): Position =
        assertIs<Outcome.Success<Position>>(result).value

    private fun investment(
        customer: CustomerId,
        index: Long,
        purchasedAt: String,
        origin: InvestmentOrigin = InvestmentOrigin.PURCHASE,
        status: InvestmentStatus = InvestmentStatus.OPEN,
    ): Investment {
        val quantity = btc("0.00100000")
        val price = price("500000.00")
        return (
            Investment.restore(
                id = InvestmentId(UUID(0, index)),
                customerId = customer,
                purchasedAt = Instant.parse(purchasedAt),
                investedAmount = money("500.00"),
                purchasePrice = price,
                quantity = quantity,
                status = status,
                origin = origin,
                sourceInvestmentId = InvestmentId(UUID(1, index)).takeIf { origin == InvestmentOrigin.REINVESTMENT },
                createdAt = Instant.parse(purchasedAt),
                liquidatedAt = Instant.parse("2026-12-07T17:00:00Z").takeIf { status == InvestmentStatus.LIQUIDATED },
            ) as Outcome.Success
        ).value
    }

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value

    private fun price(raw: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(raw)) as Outcome.Success).value

    private fun btc(raw: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(raw)) as Outcome.Success).value
}
