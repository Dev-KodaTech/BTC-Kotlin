package com.bitcoins.infrastructure.quotation

import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.data.redis.core.StringRedisTemplate
import java.time.Duration
import java.util.UUID

/** Vaga para chamar a fonte no segundo corrente, comum a todas as réplicas (research.md R-12). */
fun interface LiveQuoteSlot {
    fun tryAcquire(): SlotAttempt
}

enum class SlotAttempt {
    /** Esta réplica pode chamar a fonte agora. */
    ACQUIRED,

    /** Outra chamada já usou a vaga do segundo corrente. */
    TAKEN,

    /** Não foi possível consultar a vaga (Redis fora do ar). */
    UNAVAILABLE,
}

/**
 * Vaga no Redis: `SET quote:live:slot <id da réplica> NX PX 1000` (data-model.md seção 4). Só
 * decide quem pode chamar a fonte; nunca guarda preço.
 */
class RedisLiveQuoteSlot(
    private val redis: StringRedisTemplate,
    private val replicaId: String = UUID.randomUUID().toString(),
    private val ttl: Duration = Duration.ofSeconds(1),
) : LiveQuoteSlot {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun tryAcquire(): SlotAttempt =
        try {
            when (redis.opsForValue().setIfAbsent(KEY, replicaId, ttl)) {
                true -> SlotAttempt.ACQUIRED
                else -> SlotAttempt.TAKEN
            }
        } catch (exception: DataAccessException) {
            logger.debug("Vaga de consulta ao vivo indisponível no Redis", exception)
            SlotAttempt.UNAVAILABLE
        }

    companion object {
        const val KEY = "quote:live:slot"
    }
}
