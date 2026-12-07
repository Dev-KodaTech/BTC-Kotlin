package com.bitcoins.infrastructure.quotation

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RedisQuoteCacheTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var redis: StringRedisTemplate

    private val cache by lazy { RedisQuoteCache(redis) }
    private val quote = quote("263899.00", "264100.00")

    @BeforeTest
    fun cleanKeys() {
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
    }

    @Test
    fun `sem nada gravado as duas cotacoes estao ausentes`() {
        assertEquals(Outcome.Success(null), cache.current())
        assertEquals(Outcome.Success(null), cache.lastKnown())
    }

    @Test
    fun `cotacao corrente e lida de volta com todos os campos e expira em 30 s (FR-017)`() {
        assertEquals(Outcome.Success(Unit), cache.storeCurrent(quote))

        assertEquals(Outcome.Success(quote), cache.current())
        val ttl = redis.getExpire(RedisQuoteCache.CURRENT_KEY, TimeUnit.SECONDS)
        assertTrue(ttl in 1..30, "ttl: $ttl")
    }

    @Test
    fun `cotacao corrente some quando o TTL vence`() {
        val shortLived = RedisQuoteCache(redis, currentTtl = Duration.ofMillis(200))
        shortLived.storeCurrent(quote)
        Thread.sleep(400)

        assertEquals(Outcome.Success(null), shortLived.current())
    }

    @Test
    fun `ultima conhecida nao expira e e substituida pela mais recente (FR-018)`() {
        cache.storeLastKnown(quote("250000.00", "251000.00"))
        cache.storeLastKnown(quote)

        assertEquals(Outcome.Success(quote), cache.lastKnown())
        assertEquals(-1L, redis.getExpire(RedisQuoteCache.LAST_KNOWN_KEY))
        assertEquals(Outcome.Success(null), cache.current(), "gravar a última conhecida não grava a corrente")
    }

    @Test
    fun `valor ilegivel e tratado como ausente`() {
        redis.opsForValue().set(RedisQuoteCache.LAST_KNOWN_KEY, "{lixo")

        assertEquals(Outcome.Success(null), cache.lastKnown())
    }

    @Test
    fun `Redis fora do ar vira DependencyUnavailable`() {
        val down = RedisQuoteCache(unreachableRedis())

        assertEquals(Outcome.Failure(DependencyUnavailable), down.current())
        assertEquals(Outcome.Failure(DependencyUnavailable), down.storeLastKnown(quote))
    }
}

fun quote(
    buy: String,
    sell: String,
    quotedAt: Instant = Instant.parse("2026-12-07T17:29:58Z"),
    receivedAt: Instant = Instant.parse("2026-12-07T17:30:00.123456Z"),
): Quote = (Quote.of(price(buy), price(sell), quotedAt, receivedAt) as Outcome.Success).value

private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value
