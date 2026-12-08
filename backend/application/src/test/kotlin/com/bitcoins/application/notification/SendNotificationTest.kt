package com.bitcoins.application.notification

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.shared.FakeClock
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.NotificationFailure
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class SendNotificationTest {
    private val clock = FakeClock()
    private val sender = ScriptedEmailSender()
    private val failures = InMemoryNotificationFailureRepository()
    private val pauses = mutableListOf<Duration>()

    private val sendNotification =
        SendNotification(sender, failures, clock, firstRetryDelay = Duration.ofSeconds(1)) { pauses += it }

    private val event =
        NotificationEvent.depositCompleted(
            eventId = UUID.fromString("0f2f6d3c-5b1e-4f7a-9c11-2b3c4d5e6f70"),
            operation =
                OperationStamp(
                    CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b")),
                    OperationId(UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b")),
                    Instant.parse("2026-12-07T17:30:00Z"),
                ),
            recipient = Recipient("Ana Souza", (EmailAddress.of("ana@exemplo.com") as Outcome.Success).value),
            deposited = (Money.of(BigDecimal("1000.00")) as Outcome.Success).value,
        )

    @Test
    fun `entrega na primeira tentativa sem pausa e sem registro de falha`() {
        assertEquals(Outcome.Success(NotificationResult.DELIVERED), sendNotification(event))

        assertEquals(1, sender.attempts)
        assertEquals(emptyList(), pauses)
        assertEquals(emptyList(), failures.recorded)
    }

    @Test
    fun `tenta de novo com intervalo crescente e entrega na terceira tentativa`() {
        sender.failuresBeforeSuccess = 2

        assertEquals(Outcome.Success(NotificationResult.DELIVERED), sendNotification(event))

        assertEquals(3, sender.attempts)
        assertEquals(listOf(Duration.ofSeconds(1), Duration.ofSeconds(2)), pauses)
        assertEquals(emptyList(), failures.recorded)
    }

    @Test
    fun `apos 3 tentativas sem sucesso registra a falha com a operacao e o ultimo motivo`() {
        sender.failuresBeforeSuccess = Int.MAX_VALUE

        assertEquals(Outcome.Success(NotificationResult.FAILURE_RECORDED), sendNotification(event))

        assertEquals(3, sender.attempts)
        assertEquals(listOf(NotificationFailure.of(event, "falha 3", clock.current)), failures.recorded)
        assertEquals(event.operationId, failures.recorded.single().operationId)
    }

    @Test
    fun `sem conseguir registrar a falha devolve DependencyUnavailable para a reentrega`() {
        sender.failuresBeforeSuccess = Int.MAX_VALUE
        failures.unavailable = true

        assertEquals(Outcome.Failure(DependencyUnavailable), sendNotification(event))
    }
}

/** Falha nas primeiras [failuresBeforeSuccess] tentativas, com motivo "falha N". */
class ScriptedEmailSender : EmailSender {
    var failuresBeforeSuccess = 0
    var attempts = 0
        private set

    override fun send(event: NotificationEvent): Outcome<Unit, EmailDeliveryFailure> {
        attempts++
        return if (attempts <= failuresBeforeSuccess) {
            Outcome.Failure(EmailDeliveryFailure("falha $attempts"))
        } else {
            Outcome.Success(Unit)
        }
    }
}

class InMemoryNotificationFailureRepository : NotificationFailureRepository {
    val recorded = mutableListOf<NotificationFailure>()
    var unavailable = false

    override fun record(failure: NotificationFailure): Outcome<Unit, DependencyUnavailable> =
        if (unavailable) Outcome.Failure(DependencyUnavailable) else Outcome.Success(Unit).also { recorded += failure }
}
