package com.bitcoins.infrastructure.quotation

import com.bitcoins.application.quotation.QuoteCache
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.Outcome
import org.springframework.data.redis.connection.RedisStandaloneConfiguration
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory
import org.springframework.data.redis.core.StringRedisTemplate
import java.net.ServerSocket
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Redis apontado para uma porta sem servidor: toda operação falha como Redis fora do ar. */
fun unreachableRedis(): StringRedisTemplate {
    val unusedPort = ServerSocket(0).use { it.localPort }
    val factory =
        LettuceConnectionFactory(
            RedisStandaloneConfiguration("localhost", unusedPort),
            LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(1)).build(),
        ).apply {
            afterPropertiesSet()
            start()
        }
    return StringRedisTemplate(factory)
}

/**
 * Fonte falsa e segura entre threads: registra o instante (nanoTime) em que cada chamada começa e
 * responde com [respond], que recebe o número da chamada a partir de 1.
 */
class RecordingQuoteSource(
    private val delay: Duration = Duration.ZERO,
    private val respond: (Int) -> Outcome<Quote, QuoteSourceFailure>,
) : QuoteSource {
    private val counter = AtomicInteger()
    val startedAt: MutableList<Long> = CopyOnWriteArrayList()

    val calls: Int get() = counter.get()

    override fun fetch(): Outcome<Quote, QuoteSourceFailure> {
        startedAt += System.nanoTime()
        val call = counter.incrementAndGet()
        if (!delay.isZero) Thread.sleep(delay)
        return respond(call)
    }
}

/** Vaga controlada pelo teste. */
class ControlledSlot(
    @Volatile var attempt: SlotAttempt = SlotAttempt.ACQUIRED,
) : LiveQuoteSlot {
    override fun tryAcquire(): SlotAttempt = attempt
}

/** Cache em memória do portão; com [unavailable], toda gravação falha. */
class RecordingQuoteCache(
    @Volatile var unavailable: Boolean = false,
) : QuoteCache {
    @Volatile var lastKnown: Quote? = null

    override fun current(): Outcome<Quote?, DependencyUnavailable> = Outcome.Success(null)

    override fun storeCurrent(quote: Quote): Outcome<Unit, DependencyUnavailable> = Outcome.Success(Unit)

    override fun lastKnown(): Outcome<Quote?, DependencyUnavailable> = Outcome.Success(lastKnown)

    override fun storeLastKnown(quote: Quote): Outcome<Unit, DependencyUnavailable> {
        if (unavailable) return Outcome.Failure(DependencyUnavailable)
        lastKnown = quote
        return Outcome.Success(Unit)
    }
}
