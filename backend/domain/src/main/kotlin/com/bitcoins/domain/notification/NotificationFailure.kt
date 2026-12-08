package com.bitcoins.domain.notification

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import java.time.Instant
import java.util.UUID

/**
 * Registro, para diagnóstico, de um email que não pôde ser entregue (data-model.md seção 2.8;
 * FR-050). Um registro por evento. O motivo é a causa técnica resumida, sem segredos nem corpo do
 * email, com no máximo [REASON_MAX_LENGTH] caracteres.
 */
@ConsistentCopyVisibility
data class NotificationFailure private constructor(
    val eventId: UUID,
    val operationId: OperationId,
    val customerId: CustomerId,
    val eventType: NotificationEventType,
    val reason: String,
    val failedAt: Instant,
) {
    companion object {
        const val REASON_MAX_LENGTH = 500

        /** Cria o registro, truncando o motivo para [REASON_MAX_LENGTH] caracteres. */
        fun of(
            eventId: UUID,
            operationId: OperationId,
            customerId: CustomerId,
            eventType: NotificationEventType,
            reason: String,
            failedAt: Instant,
        ): NotificationFailure =
            NotificationFailure(eventId, operationId, customerId, eventType, reason.take(REASON_MAX_LENGTH), failedAt)

        /** Falha de entrega de [event]. */
        fun of(
            event: NotificationEvent,
            reason: String,
            failedAt: Instant,
        ): NotificationFailure =
            of(event.eventId, event.operationId, event.customerId, event.eventType, reason, failedAt)
    }
}
