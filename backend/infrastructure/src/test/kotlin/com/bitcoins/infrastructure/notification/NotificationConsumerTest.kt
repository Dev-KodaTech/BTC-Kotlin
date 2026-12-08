package com.bitcoins.infrastructure.notification

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.bitcoins.application.notification.EmailDeliveryFailure
import com.bitcoins.application.notification.EmailSender
import com.bitcoins.application.notification.NotificationFailureRepository
import com.bitcoins.application.notification.SendNotification
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.NotificationFailure
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import org.slf4j.LoggerFactory
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Fronteira do consumidor com o Kafka (FR-050, SC-008): só pede a reentrega quando nem a falha de
 * envio pôde ser registrada, e o evento ilegível é descartado com a identificação legível no log.
 */
class NotificationConsumerTest {
    private val now = Instant.parse("2026-12-07T17:30:00Z")
    private val recorded = mutableListOf<NotificationFailure>()
    private var smtpUp = true
    private var databaseUp = true
    private val appender = ListAppender<ILoggingEvent>()
    private val consumerLogger = LoggerFactory.getLogger(NotificationConsumer::class.java) as Logger

    private val emailSender =
        object : EmailSender {
            override fun send(event: NotificationEvent): Outcome<Unit, EmailDeliveryFailure> =
                if (smtpUp) Outcome.Success(Unit) else Outcome.Failure(EmailDeliveryFailure("conexão recusada"))
        }
    private val failures =
        object : NotificationFailureRepository {
            override fun record(failure: NotificationFailure): Outcome<Unit, DependencyUnavailable> =
                if (databaseUp) {
                    recorded += failure
                    Outcome.Success(Unit)
                } else {
                    Outcome.Failure(DependencyUnavailable)
                }
        }
    private val consumer =
        NotificationConsumer(SendNotification(emailSender, failures, { now }, Duration.ZERO) {})

    @BeforeTest
    fun captureLogs() {
        appender.start()
        consumerLogger.addAppender(appender)
    }

    @AfterTest
    fun releaseLogs() {
        consumerLogger.detachAppender(appender)
    }

    @Test
    fun `email entregue nao registra falha nem pede reentrega`() {
        consumer.onMessage(NotificationEventCodec.encode(event()))

        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `falha de envio registrada confirma a mensagem sem reentrega`() {
        smtpUp = false
        val event = event()

        consumer.onMessage(NotificationEventCodec.encode(event))

        assertEquals(listOf(event.eventId), recorded.map { it.eventId })
    }

    @Test
    fun `sem conseguir registrar a falha lanca NotificationNotRecordedException para o Kafka reentregar`() {
        smtpUp = false
        databaseUp = false

        assertFailsWith<NotificationNotRecordedException> {
            consumer.onMessage(NotificationEventCodec.encode(event()))
        }
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `evento ilegivel e descartado com eventId e operationId no log, sem o conteudo`() {
        val eventId = UUID.fromString("0f2f6d3c-5b1e-4f7a-9c11-2b3c4d5e6f70")
        val operationId = UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b")
        val payload =
            """{"eventId":"$eventId","eventType":"DESCONHECIDO","operationId":"$operationId","recipientEmail":"ana@exemplo.com"}"""

        consumer.onMessage(payload)

        val log = appender.list.single()
        assertEquals(Level.ERROR, log.level)
        assertTrue(eventId.toString() in log.formattedMessage, log.formattedMessage)
        assertTrue(operationId.toString() in log.formattedMessage, log.formattedMessage)
        assertEquals(operationId.toString(), log.mdcPropertyMap["operationId"])
        assertFalse("ana@exemplo.com" in log.formattedMessage, log.formattedMessage)
        assertTrue(recorded.isEmpty())
    }

    @Test
    fun `evento que nem e JSON e descartado com identificacao desconhecida`() {
        consumer.onMessage("isto não é JSON ana@exemplo.com")

        val log = appender.list.single()
        assertEquals(Level.ERROR, log.level)
        assertEquals(
            "Evento de notificação ilegível descartado (eventId=desconhecido, operationId=desconhecido)",
            log.formattedMessage,
        )
    }

    @Test
    fun `identificadores fora do formato UUID nao vao para o log`() {
        val identity = NotificationEventCodec.identify("""{"eventId":"<script>","operationId":42}""")

        assertEquals(UnreadableEventIdentity(eventId = null, operationId = null), identity)
    }

    private fun event(): NotificationEvent =
        NotificationEvent.depositCompleted(
            eventId = UUID.randomUUID(),
            operation =
                OperationStamp(
                    CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b")),
                    OperationId(UUID.randomUUID()),
                    now,
                ),
            recipient = Recipient("Ana", (EmailAddress.of("ana@exemplo.com") as Outcome.Success).value),
            deposited = (Money.of(BigDecimal("1000.00")) as Outcome.Success).value,
        )
}
