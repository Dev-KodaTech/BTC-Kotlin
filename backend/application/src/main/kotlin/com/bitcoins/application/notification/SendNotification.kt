package com.bitcoins.application.notification

import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.NotificationFailure
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.map
import java.time.Duration

enum class NotificationResult {
    DELIVERED,
    FAILURE_RECORDED,
}

/**
 * Entrega o email de uma operação (FR-014, FR-050; research.md R-16 D-8): até [MAX_ATTEMPTS]
 * tentativas, com intervalo crescente a partir de [firstRetryDelay] (dobra a cada tentativa).
 * Persistindo a falha, registra-a com a operação de origem e segue: a operação nunca é afetada.
 *
 * Devolve [DependencyUnavailable] só quando nem a falha pôde ser registrada; quem consome o evento
 * deve então pedir a reentrega. A entrega é "pelo menos uma vez" (research.md R-16 D-7).
 */
class SendNotification(
    private val emailSender: EmailSender,
    private val failures: NotificationFailureRepository,
    private val clock: Clock,
    private val firstRetryDelay: Duration,
    private val pause: (Duration) -> Unit,
) {
    operator fun invoke(event: NotificationEvent): Outcome<NotificationResult, DependencyUnavailable> {
        var delay = firstRetryDelay
        var attempt = 1
        var outcome = emailSender.send(event)
        while (outcome is Outcome.Failure && attempt < MAX_ATTEMPTS) {
            pause(delay)
            delay = delay.multipliedBy(2)
            attempt++
            outcome = emailSender.send(event)
        }
        return when (outcome) {
            is Outcome.Success -> {
                Outcome.Success(NotificationResult.DELIVERED)
            }

            is Outcome.Failure -> {
                failures
                    .record(NotificationFailure.of(event, outcome.error.reason, clock.now()))
                    .map { NotificationResult.FAILURE_RECORDED }
            }
        }
    }

    companion object {
        const val MAX_ATTEMPTS = 3
    }
}
