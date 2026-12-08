package com.bitcoins.application.quotation

import com.bitcoins.domain.shared.Outcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GetCurrentQuoteTest {
    private val fresh = quote("263899.00", "264100.00")
    private val previous =
        quote("250000.00", "251000.00", quotedAt = "2026-12-07T17:00:00Z", receivedAt = "2026-12-07T17:00:01Z")
    private val provider = FakeQuoteProvider()
    private val cache = InMemoryQuoteCache()
    private val getCurrentQuote = GetCurrentQuote(provider, cache)

    @Test
    fun `acerto de cache devolve a cotacao corrente sem ir a fonte (FR-017)`() {
        cache.current = fresh

        val result = getCurrentQuote()

        assertEquals(Outcome.Success(CurrentQuote(fresh, stale = false)), result)
        assertEquals(0, provider.calls)
    }

    @Test
    fun `sem cache vai a fonte, devolve a cotacao fresca e grava o cache`() {
        provider.enqueue(Outcome.Success(fresh))

        val result = getCurrentQuote()

        assertEquals(Outcome.Success(CurrentQuote(fresh, stale = false)), result)
        assertEquals(1, provider.calls)
        assertEquals(fresh, cache.current)
    }

    @Test
    fun `a segunda consulta reaproveita o cache gravado pela primeira`() {
        provider.enqueue(Outcome.Success(fresh))

        getCurrentQuote()
        val second = getCurrentQuote()

        assertEquals(Outcome.Success(CurrentQuote(fresh, stale = false)), second)
        assertEquals(1, provider.calls)
    }

    @Test
    fun `fonte indisponivel devolve a ultima conhecida sinalizada como defasada (FR-018)`() {
        cache.lastKnown = previous
        provider.enqueue(Outcome.Failure(QuoteUnavailable))

        val result = getCurrentQuote()

        assertEquals(Outcome.Success(CurrentQuote(previous, stale = true)), result)
        assertNull(cache.current, "a última conhecida não vira cotação corrente")
    }

    @Test
    fun `fonte indisponivel e nenhuma cotacao conhecida vira QuoteUnavailable`() {
        provider.enqueue(Outcome.Failure(QuoteUnavailable))

        assertEquals(Outcome.Failure(GetCurrentQuoteError.QuoteUnavailable), getCurrentQuote())
    }

    @Test
    fun `cache fora do ar nao impede a cotacao fresca`() {
        cache.unavailable = true
        provider.enqueue(Outcome.Success(fresh))

        assertEquals(Outcome.Success(CurrentQuote(fresh, stale = false)), getCurrentQuote())
    }

    @Test
    fun `cache e fonte fora do ar viram QuoteUnavailable`() {
        cache.unavailable = true
        provider.enqueue(Outcome.Failure(QuoteUnavailable))

        assertEquals(Outcome.Failure(GetCurrentQuoteError.QuoteUnavailable), getCurrentQuote())
    }

    @Test
    fun `falha ao gravar o cache nao muda a resposta e a proxima consulta volta a fonte`() {
        cache.writesUnavailable = true
        provider.enqueue(Outcome.Success(fresh))
        provider.enqueue(Outcome.Success(fresh))

        assertEquals(Outcome.Success(CurrentQuote(fresh, stale = false)), getCurrentQuote())
        assertEquals(Outcome.Success(CurrentQuote(fresh, stale = false)), getCurrentQuote())
        assertEquals(2, provider.calls)
    }

    @Test
    fun `cache fora do ar com a fonte respondendo nao sinaliza defasagem`() {
        cache.unavailable = true
        cache.lastKnown = previous
        provider.enqueue(Outcome.Success(fresh))

        assertEquals(Outcome.Success(CurrentQuote(fresh, stale = false)), getCurrentQuote())
        assertEquals(1, provider.calls)
    }
}
