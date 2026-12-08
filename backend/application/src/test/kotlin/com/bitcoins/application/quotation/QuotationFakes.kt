package com.bitcoins.application.quotation

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import java.math.BigDecimal
import java.time.Instant

/** Fonte falsa: devolve, em ordem, as respostas definidas pelo teste e conta as chamadas. */
class FakeQuoteProvider(
    vararg responses: Outcome<Quote, QuoteUnavailable>,
) : QuoteProvider {
    private val queue = ArrayDeque(responses.toList())
    var calls = 0
        private set

    fun enqueue(response: Outcome<Quote, QuoteUnavailable>) {
        queue.addLast(response)
    }

    override fun fetchLive(): Outcome<Quote, QuoteUnavailable> {
        calls++
        return queue.removeFirstOrNull() ?: Outcome.Failure(QuoteUnavailable)
    }
}

/** Cache em memória; com [unavailable] = `true`, simula o Redis fora do ar. */
class InMemoryQuoteCache(
    var current: Quote? = null,
    var lastKnown: Quote? = null,
    var unavailable: Boolean = false,
    /** Só as gravações falham; as leituras seguem respondendo. */
    var writesUnavailable: Boolean = false,
) : QuoteCache {
    override fun current(): Outcome<Quote?, DependencyUnavailable> = read { current }

    override fun storeCurrent(quote: Quote): Outcome<Unit, DependencyUnavailable> =
        if (writesUnavailable) Outcome.Failure(DependencyUnavailable) else read { current = quote }

    override fun lastKnown(): Outcome<Quote?, DependencyUnavailable> = read { lastKnown }

    override fun storeLastKnown(quote: Quote): Outcome<Unit, DependencyUnavailable> = read { lastKnown = quote }

    private fun <T> read(block: () -> T): Outcome<T, DependencyUnavailable> =
        if (unavailable) Outcome.Failure(DependencyUnavailable) else Outcome.Success(block())
}

fun quote(
    buy: String,
    sell: String,
    quotedAt: String = "2026-12-07T17:29:58Z",
    receivedAt: String = "2026-12-07T17:30:00Z",
): Quote =
    (
        Quote.of(
            price(buy),
            price(sell),
            Instant.parse(quotedAt),
            Instant.parse(receivedAt),
        ) as Outcome.Success
    ).value

private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value
