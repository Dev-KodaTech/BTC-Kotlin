package com.bitcoins.infrastructure.notification

import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.NotificationEventType
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.shared.contracts.ApiJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.math.BigDecimal
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.UUID

/** Tópico único das notificações por email; a chave da mensagem é o `customerId` (data-model.md seção 5). */
object NotificationTopic {
    const val NAME = "notification.email.v1"
}

/** Evento como trafega no Kafka: números como string decimal neutra, instante ISO-8601 com offset. */
@Serializable
internal data class NotificationEventMessage(
    val eventId: String,
    val eventType: String,
    val operationId: String,
    val customerId: String,
    val recipientName: String,
    val recipientEmail: String,
    val occurredAt: String,
    val brlAmount: String,
    val btcQuantity: String? = null,
) {
    override fun toString(): String = "NotificationEventMessage(eventId=$eventId, eventType=$eventType)"
}

/**
 * Identificação de um evento que não pôde ser decodificado, lida do JSON bruto quando possível,
 * para diagnóstico (FR-050). Só identificadores no formato UUID: nada do conteúdo vai para o log.
 */
data class UnreadableEventIdentity(
    val eventId: UUID?,
    val operationId: UUID?,
)

/** Conversão entre [NotificationEvent] e o JSON gravado na outbox e publicado no Kafka. */
object NotificationEventCodec {
    fun encode(event: NotificationEvent): String =
        ApiJson.encodeToString(
            NotificationEventMessage.serializer(),
            NotificationEventMessage(
                eventId = event.eventId.toString(),
                eventType = event.eventType.name,
                operationId = event.operationId.toString(),
                customerId = event.customerId.toString(),
                recipientName = event.recipient.name,
                recipientEmail = event.recipient.email.value,
                occurredAt = event.occurredAt.atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
                brlAmount = event.brlAmount.toPlainString(),
                btcQuantity = event.btcQuantity?.toPlainString(),
            ),
        )

    /** `null` quando o texto não é um evento válido (mensagem que nunca poderá ser entregue). */
    fun decode(text: String): NotificationEvent? =
        try {
            ApiJson.decodeFromString(NotificationEventMessage.serializer(), text).toEvent()
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DateTimeParseException) {
            null
        }

    /** `eventId` e `operationId` de um texto que [decode] recusou, cada um `null` se ausente ou fora do formato. */
    fun identify(text: String): UnreadableEventIdentity {
        val json =
            try {
                ApiJson.parseToJsonElement(text) as? JsonObject
            } catch (_: SerializationException) {
                null
            }
        return UnreadableEventIdentity(json?.uuidAt("eventId"), json?.uuidAt("operationId"))
    }

    private fun JsonObject.uuidAt(name: String): UUID? {
        val value = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
        return try {
            UUID.fromString(value)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private fun NotificationEventMessage.toEvent(): NotificationEvent? {
        val stamp =
            OperationStamp(
                customerId = CustomerId(UUID.fromString(customerId)),
                operationId = OperationId(UUID.fromString(operationId)),
                occurredAt = OffsetDateTime.parse(occurredAt).toInstant(),
            )
        val email = (EmailAddress.of(recipientEmail) as? Outcome.Success)?.value
        val amount = (Money.of(BigDecimal(brlAmount)) as? Outcome.Success)?.value
        if (email == null || amount == null) return null
        val recipient = Recipient(recipientName, email)
        val quantity = btcQuantity?.let { (BitcoinAmount.of(BigDecimal(it)) as? Outcome.Success)?.value }
        val id = UUID.fromString(eventId)
        return when (NotificationEventType.valueOf(eventType)) {
            NotificationEventType.DEPOSIT_COMPLETED -> {
                NotificationEvent.depositCompleted(id, stamp, recipient, amount)
            }

            NotificationEventType.PURCHASE_COMPLETED -> {
                quantity?.let { NotificationEvent.purchaseCompleted(id, stamp, recipient, amount, it) }
            }

            NotificationEventType.SALE_COMPLETED -> {
                quantity?.let { NotificationEvent.saleCompleted(id, stamp, recipient, amount, it) }
            }
        }
    }
}
