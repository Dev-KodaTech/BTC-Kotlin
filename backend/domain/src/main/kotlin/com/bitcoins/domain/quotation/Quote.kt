package com.bitcoins.domain.quotation

import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import java.time.Instant

/**
 * Cotação do bitcoin em reais (data-model.md seção 1).
 *
 * - [buyPrice]: preço pelo qual a fonte **compra** (usado em venda e posição).
 * - [sellPrice]: preço pelo qual a fonte **vende** (usado em compra).
 * - [quotedAt]: data e hora informada pela fonte.
 * - [receivedAt]: instante em que a plataforma recebeu a resposta da fonte; é dele que se conta a
 *   idade máxima para negociar (FR-021, FR-031).
 *
 * Invariante: `buyPrice <= sellPrice` (FR-019).
 */
class Quote private constructor(
    val buyPrice: BitcoinPrice,
    val sellPrice: BitcoinPrice,
    val quotedAt: Instant,
    val receivedAt: Instant,
) {
    /** `true` se a cotação foi recebida há no máximo [MAX_TRADING_AGE] em [now]. */
    fun isFreshForTrading(now: Instant): Boolean = !receivedAt.plus(MAX_TRADING_AGE).isBefore(now)

    override fun equals(other: Any?): Boolean =
        other is Quote &&
            buyPrice == other.buyPrice &&
            sellPrice == other.sellPrice &&
            quotedAt == other.quotedAt &&
            receivedAt == other.receivedAt

    override fun hashCode(): Int = listOf(buyPrice, sellPrice, quotedAt, receivedAt).hashCode()

    override fun toString(): String =
        "Quote(buy=$buyPrice, sell=$sellPrice, quotedAt=$quotedAt, receivedAt=$receivedAt)"

    companion object {
        /** Idade máxima da cotação no instante em que a compra ou a venda é efetivada. */
        val MAX_TRADING_AGE: Duration = Duration.ofSeconds(5)

        fun of(
            buyPrice: BitcoinPrice,
            sellPrice: BitcoinPrice,
            quotedAt: Instant,
            receivedAt: Instant,
        ): Outcome<Quote, QuoteError> =
            if (buyPrice > sellPrice) {
                Outcome.Failure(QuoteError.BuyAboveSell)
            } else {
                Outcome.Success(Quote(buyPrice, sellPrice, quotedAt, receivedAt))
            }
    }
}

/** Violação do invariante de [Quote]. */
sealed interface QuoteError {
    data object BuyAboveSell : QuoteError
}
