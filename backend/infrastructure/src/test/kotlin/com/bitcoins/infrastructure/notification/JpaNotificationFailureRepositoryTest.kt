package com.bitcoins.infrastructure.notification

import com.bitcoins.domain.notification.NotificationEventType
import com.bitcoins.domain.notification.NotificationFailure
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.time.Instant
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Registro das falhas de envio (data-model.md seção 2.8; FR-050): a reentrega do Kafka não o duplica. */
class JpaNotificationFailureRepositoryTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val repository by lazy {
        JpaNotificationFailureRepository(
            SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
            TransactionTemplate(transactionManager),
        )
    }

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
    fun `reentrega do mesmo evento nao duplica o registro e mantem o primeiro motivo`() {
        val eventId = UUID.randomUUID()
        val operationId = OperationId(UUID.randomUUID())

        val first = repository.record(failure(eventId, operationId, "conexão recusada"))
        val redelivered = repository.record(failure(eventId, operationId, "tempo esgotado"))

        assertEquals(Outcome.Success(Unit), first)
        assertEquals(Outcome.Success(Unit), redelivered)
        assertEquals(
            listOf("conexão recusada"),
            jdbc.queryForList(
                "SELECT reason FROM notification_failure WHERE event_id = ?",
                String::class.java,
                eventId,
            ),
        )
    }

    @Test
    fun `eventos diferentes da mesma operacao geram registros distintos`() {
        val operationId = OperationId(UUID.randomUUID())

        repository.record(failure(UUID.randomUUID(), operationId, "conexão recusada"))
        repository.record(failure(UUID.randomUUID(), operationId, "conexão recusada"))

        assertEquals(
            2,
            jdbc.queryForObject(
                "SELECT count(*) FROM notification_failure WHERE operation_id = ?",
                Int::class.java,
                operationId.value,
            ),
        )
    }

    private fun failure(
        eventId: UUID,
        operationId: OperationId,
        reason: String,
    ): NotificationFailure =
        NotificationFailure.of(
            eventId = eventId,
            operationId = operationId,
            customerId = ana,
            eventType = NotificationEventType.DEPOSIT_COMPLETED,
            reason = reason,
            failedAt = Instant.parse("2026-12-07T17:30:00Z"),
        )
}
