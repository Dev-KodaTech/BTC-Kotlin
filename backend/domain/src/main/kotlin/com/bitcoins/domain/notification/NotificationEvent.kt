package com.bitcoins.domain.notification

import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import java.time.Instant
import java.util.UUID

enum class NotificationEventType {
    DEPOSIT_COMPLETED,
    PURCHASE_COMPLETED,
    SALE_COMPLETED,
}

/** Destinatário do email da operação. */
data class Recipient(
    val name: String,
    val email: EmailAddress,
)

/**
 * Pedido de notificação por email de uma operação concluída (data-model.md seção 5). Gravado na
 * mesma transação da operação e entregue depois, de modo que a falha do envio nunca afeta a
 * operação (FR-050). Cada tipo tem a sua fábrica, que garante a presença dos campos:
 *
 * - `brlAmount`: depósito, valor depositado; compra, valor investido; venda, valor resgatado.
 * - `btcQuantity`: compra, quantidade comprada; venda, quantidade vendida; ausente no depósito.
 */
@ConsistentCopyVisibility
data class NotificationEvent private constructor(
    val eventId: UUID,
    val eventType: NotificationEventType,
    val operationId: OperationId,
    val customerId: CustomerId,
    val recipient: Recipient,
    val occurredAt: Instant,
    val brlAmount: Money,
    val btcQuantity: BitcoinAmount?,
) {
    companion object {
        /** FR-014: informa o valor depositado. */
        fun depositCompleted(
            eventId: UUID,
            operation: OperationStamp,
            recipient: Recipient,
            deposited: Money,
        ): NotificationEvent =
            event(eventId, NotificationEventType.DEPOSIT_COMPLETED, operation, recipient, deposited, quantity = null)

        /** FR-026: informa o valor investido e a quantidade comprada. */
        fun purchaseCompleted(
            eventId: UUID,
            operation: OperationStamp,
            recipient: Recipient,
            invested: Money,
            quantity: BitcoinAmount,
        ): NotificationEvent =
            event(eventId, NotificationEventType.PURCHASE_COMPLETED, operation, recipient, invested, quantity)

        /** FR-037: informa a quantidade vendida e o valor resgatado. */
        fun saleCompleted(
            eventId: UUID,
            operation: OperationStamp,
            recipient: Recipient,
            redeemed: Money,
            quantity: BitcoinAmount,
        ): NotificationEvent =
            event(eventId, NotificationEventType.SALE_COMPLETED, operation, recipient, redeemed, quantity)

        private fun event(
            eventId: UUID,
            type: NotificationEventType,
            operation: OperationStamp,
            recipient: Recipient,
            brlAmount: Money,
            quantity: BitcoinAmount?,
        ): NotificationEvent =
            NotificationEvent(
                eventId = eventId,
                eventType = type,
                operationId = operation.operationId,
                customerId = operation.customerId,
                recipient = recipient,
                occurredAt = operation.occurredAt,
                brlAmount = brlAmount,
                btcQuantity = quantity,
            )
    }
}
