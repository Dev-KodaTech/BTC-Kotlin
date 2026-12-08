package com.bitcoins.infrastructure.quotation

import com.bitcoins.application.quotation.QuoteCache
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.core.StringRedisTemplate
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * Cotações das telas no Redis, comuns a todas as réplicas (data-model.md seção 4): `quote:current`
 * com TTL de 30 s (FR-017) e `quote:last-known` sem TTL (FR-018, FR-029). Falha do Redis vira
 * [DependencyUnavailable]; valor ilegível é tratado como ausente.
 */
class RedisQuoteCache(
    private val redis: StringRedisTemplate,
    private val currentTtl: Duration = DEFAULT_CURRENT_TTL,
) : QuoteCache {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun current(): Outcome<Quote?, DependencyUnavailable> = read(CURRENT_KEY)

    override fun storeCurrent(quote: Quote): Outcome<Unit, DependencyUnavailable> =
        redisCall { redis.opsForValue().set(CURRENT_KEY, encode(quote), currentTtl) }

    override fun lastKnown(): Outcome<Quote?, DependencyUnavailable> = read(LAST_KNOWN_KEY)

    override fun storeLastKnown(quote: Quote): Outcome<Unit, DependencyUnavailable> =
        redisCall { redis.opsForValue().set(LAST_KNOWN_KEY, encode(quote)) }

    private fun read(key: String): Outcome<Quote?, DependencyUnavailable> =
        redisCall { redis.opsForValue().get(key)?.let { decode(key, it) } }

    private fun <T> redisCall(block: () -> T): Outcome<T, DependencyUnavailable> =
        try {
            Outcome.Success(block())
        } catch (exception: DataAccessException) {
            logger.warn("Redis indisponível no cache de cotação: {}", exception.message)
            Outcome.Failure(DependencyUnavailable)
        }

    private fun decode(
        key: String,
        json: String,
    ): Quote? {
        val quote =
            try {
                Json.decodeFromString(StoredQuote.serializer(), json).toQuote()
            } catch (_: SerializationException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: DateTimeParseException) {
                null
            }
        if (quote == null) logger.warn("Valor ilegível em {} ignorado", key)
        return quote
    }

    @Serializable
    private data class StoredQuote(
        val buyPrice: String,
        val sellPrice: String,
        val quotedAt: String,
        val receivedAt: String,
    ) {
        fun toQuote(): Quote? {
            val buy = (BitcoinPrice.of(BigDecimal(buyPrice)) as? Outcome.Success)?.value ?: return null
            val sell = (BitcoinPrice.of(BigDecimal(sellPrice)) as? Outcome.Success)?.value
            return sell?.let {
                (
                    Quote.of(
                        buy,
                        it,
                        Instant.parse(quotedAt),
                        Instant.parse(receivedAt),
                    ) as? Outcome.Success
                )?.value
            }
        }
    }

    companion object {
        const val CURRENT_KEY = "quote:current"
        const val LAST_KNOWN_KEY = "quote:last-known"

        /** FR-017: a cotação corrente vale por até 30 s. */
        val DEFAULT_CURRENT_TTL: Duration = Duration.ofSeconds(30)

        private fun encode(quote: Quote): String =
            Json.encodeToString(
                StoredQuote.serializer(),
                StoredQuote(
                    buyPrice = quote.buyPrice.toPlainString(),
                    sellPrice = quote.sellPrice.toPlainString(),
                    quotedAt = quote.quotedAt.toString(),
                    receivedAt = quote.receivedAt.toString(),
                ),
            )
    }
}
