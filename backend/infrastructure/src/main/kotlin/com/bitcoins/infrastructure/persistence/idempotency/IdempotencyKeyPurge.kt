package com.bitcoins.infrastructure.persistence.idempotency

import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.IdempotencyKey
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import java.sql.Timestamp

/**
 * Remove as chaves de idempotência com mais de [IdempotencyKey.RETENTION] (FR-055). Roda em todas as réplicas:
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
                Timestamp.from(clock.now().minus(IdempotencyKey.RETENTION)),
            )
        } catch (exception: DataAccessException) {
            logger.error("Falha ao expurgar as chaves de idempotência", exception)
            0
        }
}
