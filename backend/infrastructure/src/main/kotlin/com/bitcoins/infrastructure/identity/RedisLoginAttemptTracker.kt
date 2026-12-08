package com.bitcoins.infrastructure.identity

import com.bitcoins.application.identity.LoginAttemptTracker
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.shared.Outcome
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import java.security.MessageDigest
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Contador de falhas e bloqueio de login no Redis, comuns a todas as réplicas (data-model.md
 * seção 4). O email entra na chave como SHA-256, para não aparecer no keyspace. Falhas do Redis
 * viram [DependencyUnavailable] e o login é recusado (research.md R-16 D-6).
 */
class RedisLoginAttemptTracker(
    private val redis: StringRedisTemplate,
) : LoginAttemptTracker {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun remainingBlock(email: EmailAddress): Outcome<Duration?, DependencyUnavailable> =
        redisCall {
            val millis = redis.getExpire(blockedKey(email), TimeUnit.MILLISECONDS)
            if (millis > 0) Duration.ofMillis(millis) else null
        }

    override fun recordFailure(
        email: EmailAddress,
        window: Duration,
    ): Outcome<Int, DependencyUnavailable> =
        redisCall {
            val count = redis.execute(incrementWithinWindow, listOf(failuresKey(email)), window.toMillis().toString())
            checkNotNull(count) { "Script de contagem sem resultado" }.toInt()
        }

    override fun block(
        email: EmailAddress,
        duration: Duration,
    ): Outcome<Unit, DependencyUnavailable> =
        redisCall {
            redis.opsForValue().set(blockedKey(email), BLOCKED_MARKER, duration)
            redis.delete(failuresKey(email))
            Unit
        }

    override fun clearFailures(email: EmailAddress): Outcome<Unit, DependencyUnavailable> =
        redisCall {
            redis.delete(failuresKey(email))
            Unit
        }

    private fun <T> redisCall(block: () -> T): Outcome<T, DependencyUnavailable> =
        try {
            Outcome.Success(block())
        } catch (exception: DataAccessException) {
            logger.error("Redis indisponível no controle de tentativas de login", exception)
            Outcome.Failure(DependencyUnavailable)
        }

    companion object {
        private const val FAILURES_PREFIX = "login:failures:"
        private const val BLOCKED_PREFIX = "login:blocked:"
        private const val BLOCKED_MARKER = "1"

        /**
         * Incrementa e, na primeira falha da janela, define a expiração; atômico no Redis. Uma chave
         * sem expiração (que não deveria existir) também recebe a janela, para nunca durar para sempre.
         */
        private val incrementWithinWindow =
            DefaultRedisScript(
                """
                local count = redis.call('INCR', KEYS[1])
                if count == 1 or redis.call('PTTL', KEYS[1]) == -1 then
                    redis.call('PEXPIRE', KEYS[1], ARGV[1])
                end
                return count
                """.trimIndent(),
                Long::class.java,
            )

        fun failuresKey(email: EmailAddress): String = FAILURES_PREFIX + sha256(email.value)

        fun blockedKey(email: EmailAddress): String = BLOCKED_PREFIX + sha256(email.value)

        private fun sha256(value: String): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest(value.toByteArray(Charsets.UTF_8))
                .toHexString()
    }
}
