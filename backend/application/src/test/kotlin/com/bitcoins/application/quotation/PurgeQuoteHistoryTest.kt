package com.bitcoins.application.quotation

import com.bitcoins.application.shared.FakeClock
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.quotation.TenMinuteMark
import com.bitcoins.domain.shared.Outcome
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

/** Expurgo automático do histórico (spec.md US9, cenário 4; FR-047; SC-005). */
class PurgeQuoteHistoryTest {
    private val history = InMemoryQuoteHistoryRepository()
    private val now = Instant.parse("2026-12-07T11:10:00Z")
    private val purgeQuoteHistory = PurgeQuoteHistory(history, FakeClock(now))

    @Test
    fun `remove so os pontos com mais de 90 dias`() {
        val older = mark("2026-09-08T11:00:00Z")
        val exactly90Days = mark("2026-09-08T11:10:00Z")
        val recent = mark("2026-12-07T11:00:00Z")
        listOf(older, exactly90Days, recent).forEach(::store)

        val removed = purgeQuoteHistory()

        assertEquals(Outcome.Success(1), removed)
        assertEquals(listOf(exactly90Days, recent), history.points.keys.toList())
        assertEquals(listOf(Instant.parse("2026-09-08T11:10:00Z")), history.cutoffs)
    }

    @Test
    fun `sem pontos antigos nada e removido`() {
        store(mark("2026-12-07T11:00:00Z"))

        assertEquals(Outcome.Success(0), purgeQuoteHistory())
        assertEquals(1, history.points.size)
    }

    @Test
    fun `banco indisponivel resulta em ServiceUnavailable`() {
        history.unavailable = true

        assertEquals(Outcome.Failure(PurgeQuoteHistoryError.ServiceUnavailable), purgeQuoteHistory())
    }

    private fun mark(at: String): TenMinuteMark = TenMinuteMark.containing(Instant.parse(at))

    private fun store(mark: TenMinuteMark) {
        history.saveIfAbsent(QuoteHistoryPoint.collected(quote("263899.00", "264100.00"), mark.instant))
    }
}
