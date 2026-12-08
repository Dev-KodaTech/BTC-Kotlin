package com.bitcoins.infrastructure.identity

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import org.mockito.Mockito
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.connection.RedisStandaloneConfiguration
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory
import org.springframework.data.redis.core.StringRedisTemplate
import java.net.ServerSocket
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RedisLoginAttemptTrackerTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var redis: StringRedisTemplate

    private val tracker by lazy { RedisLoginAttemptTracker(redis) }
    private val ana = (EmailAddress.of("ana@exemplo.com") as Outcome.Success).value
    private val window = Duration.ofMinutes(15)

    @BeforeTest
    fun cleanKeys() {
        redis.keys("login:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
    }

    @Test
    fun `conta as falhas e a chave expira com a janela`() {
        assertEquals(Outcome.Success(1), tracker.recordFailure(ana, window))
        assertEquals(Outcome.Success(2), tracker.recordFailure(ana, window))

        val ttl = redis.getExpire(RedisLoginAttemptTracker.failuresKey(ana), TimeUnit.SECONDS)
        assertTrue(ttl in 1..window.seconds, "ttl: $ttl")
    }

    @Test
    fun `a janela desliza - cada falha deixa de contar quando passa da janela`() {
        val short = Duration.ofMillis(1500)
        tracker.recordFailure(ana, short)
        Thread.sleep(1000)
        tracker.recordFailure(ana, short)
        tracker.recordFailure(ana, short)

        Thread.sleep(700)

        // A primeira saiu da janela; as duas seguintes, de 700 ms atrás, ainda contam.
        assertEquals(Outcome.Success(3), tracker.recordFailure(ana, short))
    }

    @Test
    fun `a chave usa o SHA-256 do email e nunca o endereco`() {
        tracker.recordFailure(ana, window)
        tracker.block(ana, Duration.ofMinutes(15))

        val keys = redis.keys("login:*")
        assertTrue(keys.isNotEmpty())
        keys.forEach { assertTrue("ana" !in it && it.substringAfterLast(':').length == 64, it) }
    }

    @Test
    fun `contagem expira com a janela`() {
        tracker.recordFailure(ana, Duration.ofMillis(200))
        Thread.sleep(400)

        assertEquals(Outcome.Success(1), tracker.recordFailure(ana, window))
    }

    @Test
    fun `bloqueio informa o tempo restante, zera a contagem e expira sozinho`() {
        tracker.recordFailure(ana, window)

        tracker.block(ana, Duration.ofMillis(500))

        val remaining = (tracker.remainingBlock(ana) as Outcome.Success).value
        assertTrue(remaining != null && remaining <= Duration.ofMillis(500) && !remaining.isNegative, "$remaining")
        assertEquals(false, redis.hasKey(RedisLoginAttemptTracker.failuresKey(ana)))
        Thread.sleep(700)
        assertEquals(Outcome.Success(null), tracker.remainingBlock(ana))
    }

    @Test
    fun `sem bloqueio o tempo restante e nulo e clearFailures zera a contagem`() {
        assertNull((tracker.remainingBlock(ana) as Outcome.Success).value)
        tracker.recordFailure(ana, window)

        tracker.clearFailures(ana)

        assertEquals(Outcome.Success(1), tracker.recordFailure(ana, window))
    }

    @Test
    fun `script de contagem sem resultado vira DependencyUnavailable, e nao excecao`() {
        // Um template simulado devolve null em qualquer chamada, inclusive na execução do script.
        val silent = Mockito.mock(StringRedisTemplate::class.java)

        val result = RedisLoginAttemptTracker(silent).recordFailure(ana, window)

        assertEquals(Outcome.Failure(DependencyUnavailable), result)
    }

    @Test
    fun `Redis indisponivel vira DependencyUnavailable`() {
        val unusedPort = ServerSocket(0).use { it.localPort }
        val factory =
            LettuceConnectionFactory(
                RedisStandaloneConfiguration("localhost", unusedPort),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofSeconds(1)).build(),
            ).apply {
                afterPropertiesSet()
                start()
            }
        val offline = RedisLoginAttemptTracker(StringRedisTemplate(factory))
        val unavailable = Outcome.Failure(DependencyUnavailable)

        try {
            assertEquals(unavailable, offline.remainingBlock(ana))
            assertEquals(unavailable, offline.recordFailure(ana, window))
            assertEquals(unavailable, offline.block(ana, window))
            assertEquals(unavailable, offline.clearFailures(ana))
        } finally {
            factory.destroy()
        }
    }
}
