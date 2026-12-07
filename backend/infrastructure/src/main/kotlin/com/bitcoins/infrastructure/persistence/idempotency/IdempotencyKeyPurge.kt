package com.bitcoins.infrastructure.persistence.idempotency

import com.bitcoins.application.shared.Clock
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.Timestamp
import java.time.Duration

/**
 * Remove as chaves de idempotência com mais de [RETENTION] (FR-055). Roda em todas as réplicas:
 * o `DELETE` é idempotente e não precisa de coordenação.
 */
class IdempotencyKeyPurge(
    private val jdbc: JdbcTemplate,
    private val clock: Clock,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /** Devolve quantas chaves foram removidas; 0 se o banco falhar (tenta de novo na próxima execução). */
    fun purgeExpired(): Int =
        try {
            jdbc.update(
                "DELETE FROM idempotency_key WHERE created_at < ?",
                Timestamp.from(clock.now().minus(RETENTION)),
            )
        } catch (exception: DataAccessException) {
            logger.error("Falha ao expurgar as chaves de idempotência", exception)
            0
        }

    companion object {
        /** As chaves são lembradas por no mínimo 24 horas (spec.md FR-055). */
        val RETENTION: Duration = Duration.ofHours(24)
    }
}
