package com.bitcoins.infrastructure.identity

import com.bitcoins.application.identity.LoginAttemptTracker
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.flatMap
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import java.security.MessageDigest
import java.time.Duration
import java.util.concurrent.TimeUnit

/**
 * Falhas e bloqueio de login no Redis, comuns a todas as réplicas (data-model.md seção 4). As
 * falhas são contadas numa janela deslizante. O email entra na chave como SHA-256, para não
 * aparecer no keyspace. Falhas do Redis viram [DependencyUnavailable] e o login é recusado
 * (research.md R-16 D-6).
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
            redis.execute(countWithinSlidingWindow, listOf(failuresKey(email)), window.toMillis().toString())
        }.flatMap { count ->
            if (count == null) {
                logger.error("Script de contagem de falhas de login sem resultado")
                Outcome.Failure(DependencyUnavailable)
            } else {
                Outcome.Success(count.toInt())
            }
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
         * Janela deslizante, atômica no Redis: cada falha é um membro do conjunto ordenado com o
         * instante (relógio do Redis, comum às réplicas) como pontuação. Remove as falhas com mais de
         * ARGV[1] ms, acrescenta a atual e devolve quantas restam. A chave expira junto com a falha
         * mais recente, para não durar para sempre.
         */
        private val countWithinSlidingWindow =
            DefaultRedisScript(
                """
                local time = redis.call('TIME')
                local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
                local window = tonumber(ARGV[1])
                redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now - window)
                local member = time[1] .. '.' .. time[2]
                local suffix = 0
                while redis.call('ZADD', KEYS[1], 'NX', now, member .. ':' .. suffix) == 0 do
                    suffix = suffix + 1
                end
                redis.call('PEXPIRE', KEYS[1], window)
                return redis.call('ZCARD', KEYS[1])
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
