package com.bitcoins.infrastructure.notification

import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.NotificationEventType
import com.bitcoins.shared.formatting.BrFormat
import kotlin.time.Instant as KotlinInstant

/** Assunto e texto do email. */
data class EmailContent(
    val subject: String,
    val body: String,
)

/**
 * Modelos dos emails em pt-BR (FR-014, FR-026, FR-037), formatados com `/shared/formatting`:
 * reais e bitcoin no padrão brasileiro, data e hora em America/Sao_Paulo.
 */
object EmailTemplates {
    fun render(event: NotificationEvent): EmailContent {
        val reais = BrFormat.reais(event.brlAmount.toPlainString())
        val bitcoin = event.btcQuantity?.let { BrFormat.bitcoin(it.toPlainString()) }
        val at = BrFormat.dateTime(KotlinInstant.fromEpochSeconds(event.occurredAt.epochSecond, event.occurredAt.nano))
        val (subject, summary) =
            when (event.eventType) {
                NotificationEventType.DEPOSIT_COMPLETED -> {
                    "Depósito confirmado" to "Seu depósito de $reais foi registrado em $at."
                }

                NotificationEventType.PURCHASE_COMPLETED -> {
                    "Compra de bitcoin confirmada" to "Você investiu $reais e comprou $bitcoin em $at."
                }

                NotificationEventType.SALE_COMPLETED -> {
                    "Venda de bitcoin confirmada" to "Você vendeu $bitcoin e resgatou $reais em $at."
                }
            }
        val body =
            """
            |Olá, ${event.recipient.name}.
            |
            |$summary
            |
            |Código da operação: ${event.operationId}
            |
            |Este é um email automático; não é preciso respondê-lo.
            """.trimMargin()
        return EmailContent(subject, body)
    }
}
