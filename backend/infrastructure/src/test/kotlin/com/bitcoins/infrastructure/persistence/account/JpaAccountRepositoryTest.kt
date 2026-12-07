package com.bitcoins.infrastructure.persistence.account

import com.bitcoins.application.account.LockAccountFailure
import com.bitcoins.domain.account.Account
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import com.bitcoins.infrastructure.persistence.SpringTransactionRunner
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JpaAccountRepositoryTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val entityManager by lazy { SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory) }
    private val lockWait = Duration.ofSeconds(1)
    private val accounts by lazy { JpaAccountRepository(entityManager, lockWait) }
    private val ledger by lazy { JpaFinancialLedger(entityManager) }
    private val transactions by lazy { SpringTransactionRunner(TransactionTemplate(transactionManager)) }

    private val ana = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val bia = CustomerId(UUID.fromString("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c"))

    @BeforeTest
    fun createCustomers() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        listOf(ana to "ana@exemplo.com", bia to "bia@exemplo.com").forEach { (id, email) ->
            jdbc.update(
                "INSERT INTO customer (id, name, email, password_hash, registered_at) " +
                    "VALUES (?, 'Cliente', ?, 'h', now())",
                id.value,
                email,
            )
            jdbc.update("INSERT INTO account (customer_id, balance) VALUES (?, 0)", id.value)
        }
    }

    @Test
    fun `le e grava o saldo somente da conta do cliente informado`() {
        transactions.inTransaction(Unit) { accounts.save(Account(ana, money("150.75"))).mapUnit() }

        assertEquals(Outcome.Success(Account(ana, money("150.75"))), accounts.find(ana))
        assertEquals(Outcome.Success(Account(bia, Money.ZERO)), accounts.find(bia))
    }

    @Test
    fun `a espera maxima vale so para travar a conta, nao para o resto da transacao`() {
        val after =
            TransactionTemplate(transactionManager).execute {
                accounts.findForUpdate(ana)
                jdbc.queryForObject("SELECT current_setting('lock_timeout')", String::class.java)
            }

        assertEquals(jdbc.queryForObject("SELECT current_setting('lock_timeout')", String::class.java), after)
    }

    @Test
    fun `conta travada por outra transacao alem da espera maxima responde LockTimeout sem alterar nada`() {
        val locked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        try {
            val holder =
                executor.submit<Outcome<Unit, Unit>> {
                    transactions.inTransaction(Unit) {
                        accounts.findForUpdate(ana)
                        locked.countDown()
                        release.await(30, TimeUnit.SECONDS)
                        Outcome.Success(Unit)
                    }
                }
            assertTrue(locked.await(30, TimeUnit.SECONDS))

            val startedAt = System.nanoTime()
            val second =
                transactions.inTransaction(LockAccountFailure.Unavailable) {
                    accounts.findForUpdate(ana).flatMapToBalance(money("10.00"))
                }
            val waited = Duration.ofNanos(System.nanoTime() - startedAt)

            assertEquals(Outcome.Failure(LockAccountFailure.LockTimeout), second)
            assertTrue(waited >= lockWait.minusMillis(100), "esperou $waited")

            // A trava é por cliente: a conta de outro cliente não espera.
            val other = transactions.inTransaction(LockAccountFailure.Unavailable) { accounts.findForUpdate(bia) }
            assertEquals(Outcome.Success(Account(bia, Money.ZERO)), other)

            release.countDown()
            assertEquals(Outcome.Success(Unit), holder.get(30, TimeUnit.SECONDS))
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
        assertEquals(Outcome.Success(Account(ana, Money.ZERO)), accounts.find(ana))
    }

    @Test
    fun `liberada a trava, a operacao seguinte ve o saldo gravado pela anterior`() {
        repeat(2) {
            val result =
                transactions.inTransaction(LockAccountFailure.Unavailable) {
                    accounts.findForUpdate(ana).flatMapToBalance(money("10.00"))
                }
            assertTrue(result is Outcome.Success, "$result")
        }

        assertEquals(Outcome.Success(Account(ana, money("20.00"))), accounts.find(ana))
    }

    @Test
    fun `insere o lancamento de deposito com o cliente e a operacao`() {
        val operationId = OperationId(UUID.randomUUID())
        val stamp = OperationStamp(ana, operationId, Instant.parse("2026-12-07T17:30:00.123456Z"))
        val amount = (OperationAmount.of(BigDecimal("1000.00")) as Outcome.Success).value

        val entry = LedgerEntry.deposit(UUID.randomUUID(), stamp, amount)

        val result = transactions.inTransaction(Unit) { ledger.append(entry).mapUnit() }

        assertEquals(Outcome.Success(Unit), result)
        val row =
            jdbc.queryForMap(
                "SELECT customer_id, operation_id, type, brl_amount, btc_quantity, sequence FROM ledger_entry",
            )
        assertEquals(ana.value, row["customer_id"])
        assertEquals(operationId.value, row["operation_id"])
        assertEquals("DEPOSIT", row["type"])
        assertEquals(BigDecimal("1000.00"), row["brl_amount"])
        assertEquals(null, row["btc_quantity"])
        assertTrue((row["sequence"] as Long) > 0)
    }

    private fun Outcome<Account, LockAccountFailure>.flatMapToBalance(
        increment: Money,
    ): Outcome<Unit, LockAccountFailure> =
        when (this) {
            is Outcome.Success -> {
                accounts.save(value.credit(increment)).mapUnit(LockAccountFailure.Unavailable)
            }

            is Outcome.Failure -> {
                this
            }
        }

    private fun <E> Outcome<Unit, *>.mapUnit(error: E): Outcome<Unit, E> =
        if (this is Outcome.Success) Outcome.Success(Unit) else Outcome.Failure(error)

    private fun Outcome<Unit, *>.mapUnit(): Outcome<Unit, Unit> = mapUnit(Unit)

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value
}
