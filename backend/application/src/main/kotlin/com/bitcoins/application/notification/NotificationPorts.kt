package com.bitcoins.application.notification

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.NotificationFailure
import com.bitcoins.domain.shared.Outcome

/**
 * Grava o evento de notificação na transação corrente (outbox). O evento existe se, e somente se,
 * a operação foi confirmada; a entrega acontece depois, fora da transação (plan.md, Notificações).
 */
interface EventPublisher {
    fun publish(event: NotificationEvent): Outcome<Unit, DependencyUnavailable>
}

/** Envia o email em pt-BR correspondente ao evento. */
interface EmailSender {
    fun send(event: NotificationEvent): Outcome<Unit, EmailDeliveryFailure>
}

/** Causa técnica resumida da falha de envio, sem segredos nem corpo do email. */
data class EmailDeliveryFailure(
    val reason: String,
)

/** Registro das notificações que não puderam ser entregues (FR-050). */
interface NotificationFailureRepository {
    /** Grava a falha; um registro por evento, de modo que a reentrega não o duplica. */
    fun record(failure: NotificationFailure): Outcome<Unit, DependencyUnavailable>
}
