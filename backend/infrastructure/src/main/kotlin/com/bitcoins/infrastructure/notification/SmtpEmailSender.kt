package com.bitcoins.infrastructure.notification

import com.bitcoins.application.notification.EmailDeliveryFailure
import com.bitcoins.application.notification.EmailSender
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.shared.Outcome
import org.springframework.mail.MailException
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender

/**
 * Envio por SMTP (research.md R-14): Mailpit no ambiente local, o provedor em produção; trocar é
 * só configuração. O motivo da falha é a causa raiz resumida: a exceção do Spring Mail traz a
 * mensagem inteira no texto e nunca é registrada.
 */
class SmtpEmailSender(
    private val mailSender: JavaMailSender,
    private val from: String,
) : EmailSender {
    override fun send(event: NotificationEvent): Outcome<Unit, EmailDeliveryFailure> {
        val content = EmailTemplates.render(event)
        val message =
            SimpleMailMessage().apply {
                setFrom(from)
                setTo(event.recipient.email.value)
                subject = content.subject
                text = content.body
            }
        return try {
            mailSender.send(message)
            Outcome.Success(Unit)
        } catch (exception: MailException) {
            Outcome.Failure(EmailDeliveryFailure(exception.rootCauseSummary()))
        }
    }

    private fun MailException.rootCauseSummary(): String {
        val root = generateSequence<Throwable>(this) { it.cause }.last()
        val detail = if (root === this) "" else root.message?.let { ": $it" }.orEmpty()
        return "${root.javaClass.simpleName}$detail"
    }
}
