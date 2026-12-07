package com.bitcoins.infrastructure.notification

import com.bitcoins.application.notification.NotificationFailureRepository
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.notification.NotificationFailure
import com.bitcoins.domain.shared.Outcome
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.transaction.TransactionException
import org.springframework.transaction.support.TransactionTemplate

/**
 * Registro das falhas de envio (data-model.md seção 2.8). Um registro por evento: a reentrega do
 * Kafka não o duplica (`ON CONFLICT DO NOTHING`). Roda fora da transação de uma operação, por
 * isso abre a sua.
 */
class JpaNotificationFailureRepository(
    private val entityManager: EntityManager,
    private val transactions: TransactionTemplate,
) : NotificationFailureRepository {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun record(failure: NotificationFailure): Outcome<Unit, DependencyUnavailable> =
        try {
            transactions.executeWithoutResult {
                entityManager
                    .createNativeQuery(
                        """
                        INSERT INTO notification_failure (event_id, operation_id, customer_id, event_type, reason, failed_at)
                        VALUES (:eventId, :operationId, :customerId, :eventType, :reason, :failedAt)
                        ON CONFLICT (event_id) DO NOTHING
                        """.trimIndent(),
                    ).setParameter("eventId", failure.eventId)
                    .setParameter("operationId", failure.operationId.value)
                    .setParameter("customerId", failure.customerId.value)
                    .setParameter("eventType", failure.eventType.name)
                    .setParameter("reason", failure.reason)
                    .setParameter("failedAt", failure.failedAt)
                    .executeUpdate()
            }
            Outcome.Success(Unit)
        } catch (exception: PersistenceException) {
            failed(failure, exception)
        } catch (exception: DataAccessException) {
            failed(failure, exception)
        } catch (exception: TransactionException) {
            failed(failure, exception)
        }

    private fun failed(
        failure: NotificationFailure,
        exception: RuntimeException,
    ): Outcome<Unit, DependencyUnavailable> {
        logger.error("Falha ao registrar a falha de envio do evento {}", failure.eventId, exception)
        return Outcome.Failure(DependencyUnavailable)
    }
}
