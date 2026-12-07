package com.bitcoins.application.quotation

import com.bitcoins.application.shared.FakeClock
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.quotation.TenMinuteMark
import com.bitcoins.domain.shared.Outcome
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Coleta de 10 minutos (spec.md US9, cenários 1 e 3; FR-044, FR-045; edge case da coleta atrasada). */
class CollectQuoteTest {
    private val provider = FakeQuoteProvider()
    private val history = InMemoryQuoteHistoryRepository()

    // Coleta atrasada: executa às 08h10min30s em São Paulo.
    private val clock = FakeClock(Instant.parse("2026-12-07T11:10:30Z"))
    private val collectQuote = CollectQuote(provider, history, clock)
    private val fresh =
        quote("263899.00", "264100.00", quotedAt = "2026-12-07T11:10:28Z", receivedAt = "2026-12-07T11:10:31Z")
    private val mark0810 = TenMinuteMark.containing(Instant.parse("2026-12-07T11:10:00Z"))

    @Test
    fun `grava o ponto na marca do instante da coleta com os precos e a data da fonte`() {
        provider.enqueue(Outcome.Success(fresh))

        val result = collectQuote()

        assertIs<Outcome.Success<CollectedQuote>>(result)
        assertTrue(result.value.recorded)
        val point = history.points.values.single()
        assertEquals(mark0810, point.markAt)
        assertEquals(fresh.buyPrice, point.buyPrice)
        assertEquals(fresh.sellPrice, point.sellPrice)
        assertEquals(fresh.quotedAt, point.quotedAt)
        assertEquals(1, provider.calls)
    }

    @Test
    fun `a marca vem do inicio da coleta, mesmo que a resposta chegue na marca seguinte`() {
        clock.current = Instant.parse("2026-12-07T11:19:59Z")
        provider.enqueue(Outcome.Success(quote("1.00", "2.00", receivedAt = "2026-12-07T11:20:01Z")))

        collectQuote()

        assertEquals(
            listOf(TenMinuteMark.containing(Instant.parse("2026-12-07T11:10:00Z"))),
            history.points.keys.toList(),
        )
    }

    @Test
    fun `falha da fonte nao grava ponto nem repete valores (FR-045)`() {
        history.saveIfAbsent(QuoteHistoryPoint.collected(fresh, Instant.parse("2026-12-07T11:00:00Z")))
        provider.enqueue(Outcome.Failure(QuoteUnavailable))

        val result = collectQuote()

        assertEquals(Outcome.Failure(CollectQuoteError.QuoteUnavailable), result)
        assertFalse(history.points.containsKey(mark0810))
        assertEquals(1, history.points.size)
    }

    @Test
    fun `segunda coleta da mesma marca nao grava outro ponto (FR-044)`() {
        provider.enqueue(Outcome.Success(fresh))
        provider.enqueue(Outcome.Success(quote("270000.00", "271000.00", receivedAt = "2026-12-07T11:12:00Z")))
        collectQuote()
        clock.current = Instant.parse("2026-12-07T11:12:00Z")

        val second = collectQuote()

        assertIs<Outcome.Success<CollectedQuote>>(second)
        assertFalse(second.value.recorded)
        assertEquals(fresh.buyPrice, history.points.getValue(mark0810).buyPrice)
        assertEquals(1, history.points.size)
    }

    @Test
    fun `banco indisponivel resulta em ServiceUnavailable`() {
        provider.enqueue(Outcome.Success(fresh))
        history.unavailable = true

        assertEquals(Outcome.Failure(CollectQuoteError.ServiceUnavailable), collectQuote())
    }
}
