package com.bitcoins.infrastructure.persistence.trading

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.account.BitcoinMovement
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.OperationAmount
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Investment
import com.bitcoins.infrastructure.InfrastructureTestBase
import com.bitcoins.infrastructure.persistence.SpringTransactionRunner
import com.bitcoins.infrastructure.persistence.account.JpaFinancialLedger
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs

class JpaInvestmentRepositoryTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val entityManager by lazy { SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory) }
    private val investments by lazy { JpaInvestmentRepository(entityManager) }
    private val ledger by lazy { JpaFinancialLedger(entityManager) }
    private val transactions by lazy { SpringTransactionRunner(TransactionTemplate(transactionManager)) }

    private val ana = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val bia = CustomerId(UUID.fromString("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c"))
    private val morning = Instant.parse("2026-12-07T12:00:00.123456Z")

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
        }
    }

    @Test
    fun `insere e le o investimento sem perda de dados, so do cliente informado`() {
        val investment = purchase(ana, "500.00", "500000.00", morning)

        add(investment)

        assertEquals(Outcome.Success(listOf(investment)), investments.findOpen(ana))
        assertEquals(Outcome.Success(emptyList()), investments.findOpen(bia))
        val row = jdbc.queryForMap("SELECT status, origin, quantity, liquidated_at FROM investment")
        assertEquals("OPEN", row["status"])
        assertEquals("PURCHASE", row["origin"])
        assertEquals(BigDecimal("0.00100000"), row["quantity"])
        assertEquals(null, row["liquidated_at"])
    }

    @Test
    fun `abertos voltam em ordem FIFO por data de compra e, no empate, pela ordem de insercao`() {
        val later = purchase(ana, "30.00", "500000.00", morning.plusSeconds(60))
        val first = purchase(ana, "10.00", "500000.00", morning)
        val sameInstant = purchase(ana, "20.00", "500000.00", morning)

        listOf(later, first, sameInstant).forEach(::add)

        assertEquals(Outcome.Success(listOf(first, sameInstant, later)), investments.findOpen(ana))
    }

    @Test
    fun `o lancamento de compra referencia o investimento por chave estrangeira`() {
        val investment = purchase(ana, "500.00", "500000.00", morning)
        val stamp = OperationStamp(ana, OperationId(UUID.randomUUID()), morning)
        val entry =
            LedgerEntry.purchase(
                UUID.randomUUID(),
                stamp,
                investment.investedAmount,
                BitcoinMovement(investment.quantity, investment.purchasePrice, investment.id),
            )

        val withInvestment =
            transactions.inTransaction(DependencyUnavailable) {
                when (val added = investments.add(investment)) {
                    is Outcome.Success -> ledger.append(entry)
                    is Outcome.Failure -> added
                }
            }
        assertEquals(Outcome.Success(Unit), withInvestment)

        val orphan =
            LedgerEntry.purchase(
                UUID.randomUUID(),
                stamp,
                investment.investedAmount,
                BitcoinMovement(investment.quantity, investment.purchasePrice, InvestmentId(UUID.randomUUID())),
            )
        assertEquals(
            Outcome.Failure(DependencyUnavailable),
            transactions.inTransaction(DependencyUnavailable) { ledger.append(orphan) },
        )
    }

    @Test
    fun `o banco recusa reinvestimento sem origem e liquidado sem data`() {
        val insert =
            "INSERT INTO investment (id, customer_id, purchased_at, invested_amount, purchase_price, quantity, " +
                "status, origin, source_investment_id, created_at, liquidated_at) " +
                "VALUES (?, ?, now(), 10, 500000, 0.00002, ?, ?, NULL, now(), NULL)"

        assertFailsWith<DataIntegrityViolationException> {
            jdbc.update(insert, UUID.randomUUID(), ana.value, "OPEN", "REINVESTMENT")
        }
        assertFailsWith<DataIntegrityViolationException> {
            jdbc.update(insert, UUID.randomUUID(), ana.value, "LIQUIDATED", "PURCHASE")
        }
    }

    private fun add(investment: Investment) {
        assertEquals(
            Outcome.Success(Unit),
            transactions.inTransaction(DependencyUnavailable) { investments.add(investment) },
        )
    }

    private fun purchase(
        customerId: CustomerId,
        amount: String,
        sellPrice: String,
        at: Instant,
    ): Investment {
        val price = (BitcoinPrice.of(BigDecimal(sellPrice)) as Outcome.Success).value
        val quote = (Quote.of(price, price, at, at) as Outcome.Success).value
        val value = (OperationAmount.of(BigDecimal(amount)) as Outcome.Success).value
        val result = Investment.purchase(InvestmentId(UUID.randomUUID()), customerId, value, quote, at)
        return assertIs<Outcome.Success<Investment>>(result).value
    }
}
