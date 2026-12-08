package com.bitcoins.domain.quotation

import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class QuoteTest {
    private val quotedAt = Instant.parse("2026-12-07T17:29:58Z")
    private val receivedAt = Instant.parse("2026-12-07T17:30:00Z")

    @Test
    fun `cotacao com preco de compra menor que o de venda e valida`() {
        val quote = quote(buy = "263899.00", sell = "264100.00")

        assertEquals(price("263899.00"), quote.buyPrice)
        assertEquals(price("264100.00"), quote.sellPrice)
        assertEquals(quotedAt, quote.quotedAt)
        assertEquals(receivedAt, quote.receivedAt)
    }

    @Test
    fun `precos iguais sao aceitos`() {
        assertIs<Outcome.Success<Quote>>(Quote.of(price("1000.00"), price("1000.00"), quotedAt, receivedAt))
    }

    @Test
    fun `preco de compra maior que o de venda e recusado (FR-019)`() {
        val result = Quote.of(price("264100.01"), price("264100.00"), quotedAt, receivedAt)

        assertEquals(Outcome.Failure(QuoteError.BuyAboveSell), result)
    }

    @Test
    fun `da fonte, buy maior que sell e conferido antes do corte para 2 casas (FR-019)`() {
        val result = Quote.fromSource(BigDecimal("100.009"), BigDecimal("100.001"), quotedAt, receivedAt)

        assertEquals(Outcome.Failure(QuoteError.BuyAboveSell), result)
    }

    @Test
    fun `da fonte, preco zero, negativo ou que vira zero no corte e recusado`() {
        listOf("0", "-1.00", "0.004").forEach { raw ->
            assertEquals(
                Outcome.Failure(QuoteError.NotPositive),
                Quote.fromSource(BigDecimal(raw), BigDecimal("100.00"), quotedAt, receivedAt),
                raw,
            )
        }
    }

    @Test
    fun `da fonte, os precos sao cortados para 2 casas para baixo (FR-049)`() {
        val result = Quote.fromSource(BigDecimal("263899.999"), BigDecimal("264100.009"), quotedAt, receivedAt)

        val quote = assertIs<Outcome.Success<Quote>>(result).value
        assertEquals(price("263899.99"), quote.buyPrice)
        assertEquals(price("264100.00"), quote.sellPrice)
    }

    @Test
    fun `serve para negociar ate 5 segundos depois de recebida (FR-021, FR-031)`() {
        val quote = quote()

        assertTrue(quote.isFreshForTrading(receivedAt))
        assertTrue(quote.isFreshForTrading(receivedAt.plusSeconds(5)))
        assertFalse(quote.isFreshForTrading(receivedAt.plusSeconds(5).plusMillis(1)))
        assertFalse(quote.isFreshForTrading(receivedAt.plus(Duration.ofMinutes(1))))
    }

    @Test
    fun `a idade conta do recebimento e nao da data informada pela fonte`() {
        val oldAtSource =
            (Quote.of(price("1.00"), price("2.00"), receivedAt.minusSeconds(60), receivedAt) as Outcome.Success).value

        assertTrue(oldAtSource.isFreshForTrading(receivedAt.plusSeconds(4)))
        assertEquals(Duration.ofSeconds(5), Quote.MAX_TRADING_AGE)
    }

    private fun quote(
        buy: String = "263899.00",
        sell: String = "264100.00",
    ): Quote = (Quote.of(price(buy), price(sell), quotedAt, receivedAt) as Outcome.Success).value

    private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value
}
