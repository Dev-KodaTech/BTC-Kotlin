package com.bitcoins.infrastructure.persistence.identity

import com.bitcoins.application.identity.AddCustomerFailure
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import com.bitcoins.infrastructure.persistence.SpringTransactionRunner
import com.bitcoins.infrastructure.persistence.account.JpaAccountRepository
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JpaCustomerRepositoryTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val entityManager by lazy { SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory) }
    private val repository by lazy { JpaCustomerRepository(entityManager) }
    private val accounts by lazy { JpaAccountRepository(entityManager) }
    private val transactions by lazy { SpringTransactionRunner(TransactionTemplate(transactionManager)) }

    @BeforeTest
    fun cleanTables() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
    }

    @Test
    fun `grava e le o cliente pelo email normalizado`() {
        val ana = customer("Ana@Exemplo.com")

        assertEquals(Outcome.Success(Unit), add(ana))

        assertEquals(Outcome.Success(ana), repository.findByEmail(email("ANA@exemplo.com")))
        assertEquals("ana@exemplo.com", jdbc.queryForObject("SELECT email FROM customer", String::class.java))
    }

    @Test
    fun `email inexistente devolve nulo`() {
        assertEquals(Outcome.Success(null), repository.findByEmail(email("ninguem@exemplo.com")))
    }

    @Test
    fun `email repetido vira EmailAlreadyRegistered e nada e gravado`() {
        add(customer("ana@exemplo.com"))

        assertEquals(Outcome.Failure(AddCustomerFailure.EmailAlreadyRegistered), add(customer("ANA@exemplo.com")))
        assertEquals(1, count("customer"))
    }

    @Test
    fun `abre a conta com saldo zero na mesma transacao do cliente`() {
        val ana = customer("ana@exemplo.com")

        TransactionTemplate(transactionManager).executeWithoutResult {
            assertEquals(Outcome.Success(Unit), repository.add(ana))
            assertEquals(Outcome.Success(Unit), accounts.open(ana.id))
        }

        val balance =
            jdbc.queryForObject(
                "SELECT balance FROM account WHERE customer_id = ?",
                BigDecimal::class.java,
                ana.id.value,
            )
        assertEquals(BigDecimal("0.00"), balance)
    }

    @Test
    fun `dois cadastros simultaneos do mesmo email gravam exatamente um`() {
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        val results =
            try {
                List(2) { index ->
                    executor.submit<Outcome<Unit, AddCustomerFailure>> {
                        start.await()
                        add(customer(if (index == 0) "bia@exemplo.com" else "BIA@exemplo.com"))
                    }
                }.also { start.countDown() }
                    .map { it.get(30, TimeUnit.SECONDS) }
            } finally {
                executor.shutdownNow()
            }

        assertEquals(
            setOf(Outcome.Success(Unit), Outcome.Failure(AddCustomerFailure.EmailAlreadyRegistered)),
            results.toSet(),
        )
        assertEquals(1, count("customer"))
    }

    private fun add(customer: Customer): Outcome<Unit, AddCustomerFailure> =
        transactions.inTransaction(AddCustomerFailure.Unavailable) { repository.add(customer) }

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!

    private fun customer(email: String): Customer =
        Customer(
            id = CustomerId.random(),
            name = "Ana Souza",
            email = email(email),
            passwordHash = PasswordHash("\$argon2id\$hash"),
            // O PostgreSQL guarda microssegundos.
            registeredAt = Instant.parse("2026-12-07T17:30:00.123456Z").truncatedTo(ChronoUnit.MICROS),
        )

    private fun email(raw: String): EmailAddress = (EmailAddress.of(raw) as Outcome.Success).value
}
