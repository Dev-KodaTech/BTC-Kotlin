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
