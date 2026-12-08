package com.bitcoins.infrastructure.notification

import com.bitcoins.application.notification.NotificationResult
import com.bitcoins.application.notification.SendNotification
import com.bitcoins.domain.shared.Outcome
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.kafka.annotation.KafkaListener

/**
 * Consome `notification.email.v1` e entrega o email pelo [SendNotification] (3 tentativas com
 * intervalo crescente; persistindo a falha, registra-a e segue). Fronteira com o Kafka: se nem a
 * falha pôde ser registrada, lança [NotificationNotRecordedException] para o Kafka reentregar a
 * mensagem ("pelo menos uma vez", research.md R-16 D-7).
 */
class NotificationConsumer(
    private val sendNotification: SendNotification,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @KafkaListener(topics = [NotificationTopic.NAME], groupId = GROUP_ID)
    fun onMessage(payload: String) {
        val event = NotificationEventCodec.decode(payload)
        if (event == null) {
            discardUnreadable(payload)
            return
        }
        MDC.putCloseable(OPERATION_ID, event.operationId.toString()).use {
            MDC.putCloseable(CUSTOMER_ID, event.customerId.toString()).use {
                when (val result = sendNotification(event)) {
                    is Outcome.Success -> {
                        if (result.value == NotificationResult.DELIVERED) {
                            logger.info("Email {} enviado", event.eventType)
                        } else {
                            logger.warn("Email {} não entregue; falha registrada", event.eventType)
                        }
                    }

                    is Outcome.Failure -> {
                        throw NotificationNotRecordedException()
                    }
                }
            }
        }
    }

    /**
     * Mensagem fora do formato nunca poderá ser entregue: descartada com o que dá para identificar
     * (`eventId` e `operationId`, quando legíveis), sem o conteúdo no log (FR-050, SC-008).
     */
    private fun discardUnreadable(payload: String) {
        val identity = NotificationEventCodec.identify(payload)
        val operationId = identity.operationId?.toString() ?: UNKNOWN
        MDC.putCloseable(OPERATION_ID, operationId).use {
            logger.error(
                "Evento de notificação ilegível descartado (eventId={}, operationId={})",
                identity.eventId?.toString() ?: UNKNOWN,
                operationId,
            )
        }
    }

    companion object {
        const val GROUP_ID = "bitcoins-notification"
        private const val OPERATION_ID = "operationId"
        private const val CUSTOMER_ID = "customerId"
        private const val UNKNOWN = "desconhecido"
    }
}

/** Nem o email nem o registro da falha foram gravados; o Kafka deve reentregar a mensagem. */
class NotificationNotRecordedException : RuntimeException("Falha de envio não pôde ser registrada")
