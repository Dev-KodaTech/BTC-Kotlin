package com.bitcoins.application.quotation

import com.bitcoins.application.shared.FakeClock
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.quotation.QuoteHistoryWindow
import com.bitcoins.domain.quotation.TenMinuteMark
import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/** Consulta do histórico das últimas 24 horas (spec.md US9, cenários 2 e 3; FR-046). */
class GetQuoteHistoryTest {
    private val history = InMemoryQuoteHistoryRepository()
    private val now = Instant.parse("2026-12-07T11:15:00Z")
    private val getQuoteHistory = GetQuoteHistory(history, FakeClock(now))

    @Test
    fun `consulta a janela das ultimas 24 horas a partir do relogio`() {
        success(getQuoteHistory())

        assertEquals(listOf(QuoteHistoryWindow.last24Hours(now)), history.windows)
    }

    @Test
    fun `24 horas de coletas dao 144 pontos em ordem cronologica`() {
        val marks = marksEndingAt(Instant.parse("2026-12-07T11:10:00Z"), count = 150)
        marks.shuffled().forEach(::store)

        val points = success(getQuoteHistory())

        assertEquals(144, points.size)
        assertEquals(marks.takeLast(144), points.map { it.markAt })
    }

    @Test
    fun `marca cuja coleta falhou fica ausente, sem valor inventado`() {
        val marks = marksEndingAt(Instant.parse("2026-12-07T11:10:00Z"), count = 4)
        val failed = marks[2]
        marks.filter { it != failed }.forEach(::store)

        val points = success(getQuoteHistory())

        assertEquals(marks - failed, points.map { it.markAt })
    }

    @Test
    fun `sem pontos devolve lista vazia`() {
        assertEquals(emptyList(), success(getQuoteHistory()))
    }

    @Test
    fun `banco indisponivel resulta em ServiceUnavailable`() {
        history.unavailable = true

        assertEquals(Outcome.Failure(GetQuoteHistoryError.ServiceUnavailable), getQuoteHistory())
    }

    private fun store(mark: TenMinuteMark) {
        history.saveIfAbsent(QuoteHistoryPoint.collected(quote("263899.00", "264100.00"), mark.instant))
    }

    private fun marksEndingAt(
        last: Instant,
        count: Int,
    ): List<TenMinuteMark> =
        (count - 1 downTo 0).map { TenMinuteMark.containing(last.minus(Duration.ofMinutes(10L * it))) }

    private fun success(result: Outcome<List<QuoteHistoryPoint>, GetQuoteHistoryError>): List<QuoteHistoryPoint> {
        assertIs<Outcome.Success<List<QuoteHistoryPoint>>>(result, "esperado sucesso: $result")
        return result.value
    }
}
