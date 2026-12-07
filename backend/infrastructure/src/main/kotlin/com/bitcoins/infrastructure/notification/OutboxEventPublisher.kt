package com.bitcoins.infrastructure.notification

import com.bitcoins.application.notification.EventPublisher
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.shared.Outcome
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException

/**
 * Grava o evento em `outbox_event` na transação corrente: confirmada a operação, o evento existe;
 * desfeita, ele some junto (plan.md, Notificações). `created_at` é o instante da operação.
 */
class OutboxEventPublisher(
    private val entityManager: EntityManager,
) : EventPublisher {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun publish(event: NotificationEvent): Outcome<Unit, DependencyUnavailable> =
        try {
            entityManager
                .createNativeQuery(
                    """
                    INSERT INTO outbox_event (id, customer_id, operation_id, event_type, payload, created_at)
                    VALUES (:id, :customerId, :operationId, :eventType, :payload, :createdAt)
                    """.trimIndent(),
                ).setParameter("id", event.eventId)
                .setParameter("customerId", event.customerId.value)
                .setParameter("operationId", event.operationId.value)
                .setParameter("eventType", event.eventType.name)
                .setParameter("payload", NotificationEventCodec.encode(event))
                .setParameter("createdAt", event.occurredAt)
                .executeUpdate()
            Outcome.Success(Unit)
        } catch (exception: PersistenceException) {
            failed(event, exception)
        } catch (exception: DataAccessException) {
            failed(event, exception)
        }

    private fun failed(
        event: NotificationEvent,
        exception: RuntimeException,
    ): Outcome<Unit, DependencyUnavailable> {
        logger.error(
            "Falha ao gravar o evento {} da operação {} na outbox",
            event.eventType,
            event.operationId,
            exception,
        )
        return Outcome.Failure(DependencyUnavailable)
    }
}
