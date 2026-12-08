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

/** Marca de 10 minutos (data-model.md seção 1) e ponto do histórico (seção 2.6; FR-044 a FR-047). */
class TenMinuteMarkTest {
    private val tenMinutes = Duration.ofMinutes(10)

    @Test
    fun `instante ja na marca e a propria marca`() {
        val at = Instant.parse("2026-12-07T11:10:00Z") // 08:10 em São Paulo

        assertEquals(at, TenMinuteMark.containing(at).instant)
    }

    @Test
    fun `coleta atrasada cai na marca a que pertence (08h10min30s vira 08h10)`() {
        val late = Instant.parse("2026-12-07T11:10:30Z")

        assertEquals(Instant.parse("2026-12-07T11:10:00Z"), TenMinuteMark.containing(late).instant)
    }

    @Test
    fun `trunca minutos, segundos e nanos para o multiplo de 10 anterior`() {
        val at = Instant.parse("2026-12-07T11:29:59.999999Z")

        assertEquals(Instant.parse("2026-12-07T11:20:00Z"), TenMinuteMark.containing(at).instant)
    }

    @Test
    fun `a marca segue o relogio de Sao Paulo, inclusive na virada do dia civil`() {
        // 23h59 de 7/dez em São Paulo (02h59 de 8/dez em UTC).
        val at = Instant.parse("2026-12-08T02:59:10Z")

        assertEquals(Instant.parse("2026-12-08T02:50:00Z"), TenMinuteMark.containing(at).instant)
    }

    @Test
    fun `instantes da mesma marca dao marcas iguais`() {
        val first = TenMinuteMark.containing(Instant.parse("2026-12-07T11:10:00.001Z"))
        val second = TenMinuteMark.containing(Instant.parse("2026-12-07T11:19:59Z"))

        assertEquals(first, second)
        assertEquals(first.hashCode(), second.hashCode())
    }

    @Test
    fun `of aceita so instantes alinhados`() {
        assertIs<Outcome.Success<TenMinuteMark>>(TenMinuteMark.of(Instant.parse("2026-12-07T11:40:00Z")))
        assertEquals(
            Outcome.Failure(TenMinuteMarkError.NotAligned),
            TenMinuteMark.of(Instant.parse("2026-12-07T11:41:00Z")),
        )
        assertEquals(
            Outcome.Failure(TenMinuteMarkError.NotAligned),
            TenMinuteMark.of(Instant.parse("2026-12-07T11:40:00.000001Z")),
        )
    }

    @Test
    fun `marcas sao ordenadas no tempo`() {
        val earlier = TenMinuteMark.containing(Instant.parse("2026-12-07T11:10:00Z"))
        val later = TenMinuteMark.containing(Instant.parse("2026-12-07T11:20:00Z"))

        assertTrue(earlier < later)
        assertEquals(later, TenMinuteMark.containing(earlier.instant.plus(tenMinutes)))
    }

    @Test
    fun `ponto coletado usa a marca do instante da coleta e os dados da cotacao`() {
        val quote = quote(buy = "263899.00", sell = "264100.00")

        val point = QuoteHistoryPoint.collected(quote, Instant.parse("2026-12-07T11:10:30Z"))

        assertEquals(TenMinuteMark.containing(Instant.parse("2026-12-07T11:10:00Z")), point.markAt)
        assertEquals(quote.buyPrice, point.buyPrice)
        assertEquals(quote.sellPrice, point.sellPrice)
        assertEquals(quote.quotedAt, point.quotedAt)
    }

    @Test
    fun `ponto reconstruido recusa preco de compra acima do de venda`() {
        val mark = TenMinuteMark.containing(Instant.parse("2026-12-07T11:10:00Z"))

        assertEquals(
            Outcome.Failure(QuoteError.BuyAboveSell),
            QuoteHistoryPoint.of(mark, price("2.00"), price("1.00"), Instant.parse("2026-12-07T11:09:58Z")),
        )
    }

    @Test
    fun `janela das ultimas 24 horas tem inicio exclusivo e fim inclusivo, no maximo 144 marcas`() {
        val now = Instant.parse("2026-12-07T11:10:00Z")
        val window = QuoteHistoryWindow.last24Hours(now)

        fun inWindow(mark: TenMinuteMark) = mark.instant > window.after && mark.instant <= window.until

        assertFalse(inWindow(TenMinuteMark.containing(Instant.parse("2026-12-06T11:10:00Z"))))
        assertTrue(inWindow(TenMinuteMark.containing(Instant.parse("2026-12-06T11:20:00Z"))))
        assertTrue(inWindow(TenMinuteMark.containing(now)))
        val marks =
            generateSequence(Instant.parse("2026-12-06T00:00:00Z")) { it.plus(tenMinutes) }
                .takeWhile { it <= now }
                .map(TenMinuteMark::containing)
                .count(::inWindow)
        assertEquals(144, marks)
    }

    @Test
    fun `corte do expurgo e o mesmo horario de 90 dias atras no calendario de Sao Paulo`() {
        val now = Instant.parse("2026-12-07T11:10:00Z")

        assertEquals(Instant.parse("2026-09-08T11:10:00Z"), QuoteHistoryPoint.retentionCutoff(now))
    }

    private fun quote(
        buy: String,
        sell: String,
    ): Quote =
        (
            Quote.of(
                price(buy),
                price(sell),
                Instant.parse("2026-12-07T11:10:28Z"),
                Instant.parse("2026-12-07T11:10:30Z"),
            ) as Outcome.Success
        ).value

    private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value
}
