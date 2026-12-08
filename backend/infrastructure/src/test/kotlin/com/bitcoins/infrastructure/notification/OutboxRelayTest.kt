package com.bitcoins.infrastructure.notification

import com.bitcoins.application.shared.Clock
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import jakarta.persistence.EntityManagerFactory
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.common.serialization.StringDeserializer
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.kafka.KafkaContainer
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.Executors
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class OutboxRelayTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var kafkaTemplate: KafkaTemplate<String, String>

    @Autowired
    private lateinit var kafkaContainer: KafkaContainer

    private val now = Instant.parse("2026-12-07T17:30:00.123456Z")
    private val clock = Clock { now }
    private val topic = "outbox-relay-test-${UUID.randomUUID()}"
    private val entityManager by lazy { SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory) }
    private val transactions by lazy { TransactionTemplate(transactionManager) }
    private val publisher by lazy { OutboxEventPublisher(entityManager) }
    private val relay by lazy { OutboxRelay(jdbc, transactions, kafkaTemplate, clock, topic) }

    private val ana = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))

    @BeforeTest
    fun createCustomer() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        jdbc.update(
            "INSERT INTO customer (id, name, email, password_hash, registered_at) " +
                "VALUES (?, 'Ana', 'ana@exemplo.com', 'h', now())",
            ana.value,
        )
    }

    @Test
    fun `o evento so existe na outbox se a transacao da operacao for confirmada`() {
        val committed = event()
        val rolledBack = event()

        transactions.executeWithoutResult { assertEquals(Outcome.Success(Unit), publisher.publish(committed)) }
        transactions.executeWithoutResult { status ->
            publisher.publish(rolledBack)
            status.setRollbackOnly()
        }

        assertEquals(listOf(committed.eventId), jdbc.queryForList("SELECT id FROM outbox_event", UUID::class.java))
    }

    @Test
    fun `publica os pendentes no topico com a chave do cliente e marca published_at`() {
        val events = List(3) { event() }
        transactions.executeWithoutResult { events.forEach { publisher.publish(it) } }

        assertEquals(3, relay.publishPending())

        val records = consume(expected = 3)
        assertEquals(List(3) { ana.toString() }, records.map { it.key() })
        assertEquals(events, records.map { NotificationEventCodec.decode(it.value()) })
        events.forEach { assertEquals(Timestamp.from(now), publishedAt(it.eventId)) }
        assertEquals(0, relay.publishPending())
    }

    @Test
    fun `com outra replica publicando, esta nao publica nada e os eventos seguem pendentes`() {
        val event = event()
        transactions.executeWithoutResult { publisher.publish(event) }

        val published =
            transactions.execute {
                jdbc.queryForObject(
                    "SELECT pg_advisory_xact_lock(?) IS NOT NULL",
                    Boolean::class.java,
                    OutboxRelay.PUBLISHER_LOCK_KEY,
                )
                // O relay roda em outra conexão, como numa segunda réplica.
                Executors.newSingleThreadExecutor().use { it.submit<Int> { relay.publishPending() }.get() }
            }

        assertEquals(0, published)
        assertNull(publishedAt(event.eventId))
        assertEquals(1, relay.publishPending())
    }

    @Test
    fun `expurga somente os publicados ha mais de 7 dias`() {
        val old = event()
        val recent = event()
        val pending = event()
        transactions.executeWithoutResult { listOf(old, recent, pending).forEach { publisher.publish(it) } }
        markPublished(old, now.minus(Duration.ofDays(7)).minusSeconds(1))
        markPublished(recent, now.minus(Duration.ofDays(6)))

        assertEquals(1, relay.purgePublished())

        val remaining = jdbc.queryForList("SELECT id FROM outbox_event", UUID::class.java).toSet()
        assertEquals(setOf(recent.eventId, pending.eventId), remaining)
        assertNull(publishedAt(pending.eventId))
        assertNotNull(publishedAt(recent.eventId))
    }

    private fun event(): NotificationEvent =
        NotificationEvent.depositCompleted(
            eventId = UUID.randomUUID(),
            operation = OperationStamp(ana, OperationId(UUID.randomUUID()), now.truncatedTo(ChronoUnit.MICROS)),
            recipient = Recipient("Ana", (EmailAddress.of("ana@exemplo.com") as Outcome.Success).value),
            deposited = (Money.of(BigDecimal("1000.00")) as Outcome.Success).value,
        )

    private fun markPublished(
        event: NotificationEvent,
        at: Instant,
    ) {
        jdbc.update("UPDATE outbox_event SET published_at = ? WHERE id = ?", Timestamp.from(at), event.eventId)
    }

    private fun publishedAt(eventId: UUID): Timestamp? =
        jdbc.queryForObject("SELECT published_at FROM outbox_event WHERE id = ?", Timestamp::class.java, eventId)

    private fun consume(expected: Int): List<ConsumerRecord<String, String>> {
        val properties =
            mapOf(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG to kafkaContainer.bootstrapServers,
                ConsumerConfig.GROUP_ID_CONFIG to "outbox-relay-test-${UUID.randomUUID()}",
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG to "earliest",
            )
        return KafkaConsumer(properties, StringDeserializer(), StringDeserializer()).use { consumer ->
            consumer.subscribe(listOf(topic))
            val records = mutableListOf<ConsumerRecord<String, String>>()
            val deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos()
            while (records.size < expected && System.nanoTime() < deadline) {
                records += consumer.poll(Duration.ofMillis(500))
            }
            records
        }
    }
}
