package com.bitcoins.infrastructure.persistence.idempotency

import com.bitcoins.application.account.DepositResult
import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.shared.IdempotencyKey
import com.bitcoins.application.shared.IdempotentOperation
import com.bitcoins.application.shared.IdempotentRecord
import com.bitcoins.application.shared.IdempotentRequest
import com.bitcoins.application.trading.PurchaseResult
import com.bitcoins.application.trading.SaleReinvestment
import com.bitcoins.application.trading.SaleResult
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Redemption
import com.bitcoins.infrastructure.InfrastructureTestBase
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
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class JpaIdempotencyStoreTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private var now = Instant.parse("2026-12-07T17:30:00.123456Z")
    private val clock = Clock { now }
    private val entityManager by lazy { SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory) }
    private val transactions by lazy { TransactionTemplate(transactionManager) }
    private val deposits by lazy {
        JpaIdempotencyStore(entityManager, IdempotentOperation.DEPOSIT, DepositResultCodec, clock)
    }
    private val purge by lazy { IdempotencyKeyPurge(jdbc, clock) }

    private val ana = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val bia = CustomerId(UUID.fromString("8c1f5d2f-3a5b-4e66-8d2c-1b4a6f7e8d9c"))
    private val key = IdempotencyKey(UUID.fromString("6f9c2b1e-8d4a-4c3b-9e2f-1a7d5c0b3e84"))
    private val operationId = OperationId(UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b"))
    private val request = IdempotentRequest(IdempotentOperation.DEPOSIT, money("1000.00"))
    private val result = DepositResult(operationId, money("1000.00"), money("1100.50"), now)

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
    fun `grava e le o pedido e o resultado da chave do cliente`() {
        assertEquals(Outcome.Success(null), deposits.find(ana, key))

        transactions.executeWithoutResult { deposits.record(ana, key, request, operationId, result) }

        assertEquals(Outcome.Success(IdempotentRecord(request, result)), deposits.find(ana, key))
        assertEquals(Outcome.Success(null), deposits.find(bia, key))
        assertEquals(
            operationId.value,
            jdbc.queryForObject("SELECT operation_id FROM idempotency_key", UUID::class.java),
        )
    }

    @Test
    fun `a chave gravada por outra operacao volta sem resultado`() {
        val purchases = JpaIdempotencyStore(entityManager, IdempotentOperation.PURCHASE, DepositResultCodec, clock)
        transactions.executeWithoutResult { deposits.record(ana, key, request, operationId, result) }

        assertEquals(Outcome.Success(IdempotentRecord(request, null)), purchases.find(ana, key))
    }

    @Test
    fun `grava e le o resultado da compra, e a chave da compra nao vale para o deposito`() {
        val purchases = JpaIdempotencyStore(entityManager, IdempotentOperation.PURCHASE, PurchaseResultCodec, clock)
        val purchaseRequest = IdempotentRequest(IdempotentOperation.PURCHASE, money("500.00"))
        val purchase =
            PurchaseResult(
                operationId = operationId,
                investmentId = InvestmentId(UUID.fromString("5a1d2c3b-4e5f-4a6b-8c7d-9e0f1a2b3c4d")),
                investedAmount = money("500.00"),
                quantity = (BitcoinAmount.of(BigDecimal("0.00100000")) as Outcome.Success).value,
                price = (BitcoinPrice.of(BigDecimal("500000.00")) as Outcome.Success).value,
                balance = money("500.00"),
                occurredAt = now,
            )

        transactions.executeWithoutResult { purchases.record(ana, key, purchaseRequest, operationId, purchase) }

        assertEquals(Outcome.Success(IdempotentRecord(purchaseRequest, purchase)), purchases.find(ana, key))
        assertEquals(Outcome.Success(IdempotentRecord(purchaseRequest, null)), deposits.find(ana, key))
    }

    @Test
    fun `grava e le o resultado da venda, com e sem reinvestimento`() {
        val sales = JpaIdempotencyStore(entityManager, IdempotentOperation.SALE, SaleResultCodec, clock)
        val first = UUID.fromString("5a1d2c3b-4e5f-4a6b-8c7d-9e0f1a2b3c4d")
        val second = UUID.fromString("6b2e3d4c-5f60-4b7c-9d8e-0f1a2b3c4d5e")
        val sale =
            SaleResult(
                operationId = operationId,
                requestedAmount = money("750.00"),
                redeemedAmount = money("750.00"),
                soldQuantity = btc("0.00150000"),
                price = price("500000.00"),
                balance = money("850.00"),
                occurredAt = now,
                redemptions =
                    listOf(
                        Redemption(InvestmentId(first), btc("0.00100000"), money("500.00")),
                        Redemption(InvestmentId(second), btc("0.00050000"), money("250.00")),
                    ),
                reinvestment =
                    SaleReinvestment(
                        investmentId = InvestmentId(UUID.fromString("7c3f4e5d-6a71-4c8d-8e9f-1a2b3c4d5e6f")),
                        sourceInvestmentId = InvestmentId(second),
                        quantity = btc("0.00050000"),
                        investedAmount = money("225.00"),
                        purchasePrice = price("450000.00"),
                        purchasedAt = Instant.parse("2026-01-02T12:00:00Z"),
                    ),
            )
        val saleRequest = IdempotentRequest(IdempotentOperation.SALE, money("750.00"))
        val otherKey = IdempotencyKey(UUID.randomUUID())
        val withoutReinvestment = sale.copy(reinvestment = null, redemptions = sale.redemptions.take(1))

        transactions.executeWithoutResult {
            sales.record(ana, key, saleRequest, operationId, sale)
            sales.record(ana, otherKey, saleRequest, operationId, withoutReinvestment)
        }

        assertEquals(Outcome.Success(IdempotentRecord(saleRequest, sale)), sales.find(ana, key))
        assertEquals(Outcome.Success(IdempotentRecord(saleRequest, withoutReinvestment)), sales.find(ana, otherKey))
        assertEquals(Outcome.Success(IdempotentRecord(saleRequest, null)), deposits.find(ana, key))
        assertNull(SaleResultCodec.decode(SaleResultCodec.encode(sale).replace("\"750.00\"", "\"-1\"")))
    }

    @Test
    fun `a chave so existe se a transacao da operacao for confirmada`() {
        transactions.executeWithoutResult { status ->
            deposits.record(ana, key, request, operationId, result)
            status.setRollbackOnly()
        }

        assertEquals(Outcome.Success(null), deposits.find(ana, key))
    }

    @Test
    fun `expurga somente as chaves com mais de 24 horas`() {
        val old = IdempotencyKey(UUID.randomUUID())
        transactions.executeWithoutResult { deposits.record(ana, old, request, operationId, result) }
        now = now.plus(Duration.ofHours(23))
        transactions.executeWithoutResult { deposits.record(ana, key, request, operationId, result) }
        now = now.plus(Duration.ofHours(1)).plusSeconds(1)

        assertEquals(1, purge.purgeExpired())

        assertEquals(Outcome.Success(null), deposits.find(ana, old))
        assertEquals(Outcome.Success(IdempotentRecord(request, result)), deposits.find(ana, key))
    }

    @Test
    fun `a chave com mais de 24 horas e esquecida mesmo antes do expurgo e substituida na gravacao`() {
        transactions.executeWithoutResult { deposits.record(ana, key, request, operationId, result) }
        now = now.plus(Duration.ofHours(24)).minusMillis(1)
        assertEquals(Outcome.Success(IdempotentRecord(request, result)), deposits.find(ana, key))

        now = now.plusMillis(2)

        assertEquals(Outcome.Success(null), deposits.find(ana, key))
        val newRequest = IdempotentRequest(IdempotentOperation.DEPOSIT, money("50.00"))
        val newResult = DepositResult(operationId, money("50.00"), money("1150.50"), now)
        val written =
            transactions.execute { deposits.record(ana, key, newRequest, operationId, newResult) }
        assertEquals(Outcome.Success(Unit), written)
        assertEquals(Outcome.Success(IdempotentRecord(newRequest, newResult)), deposits.find(ana, key))
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM idempotency_key", Int::class.java))
    }

    @Test
    fun `gravar de novo uma chave ainda valida nao a substitui e responde indisponivel`() {
        transactions.executeWithoutResult { deposits.record(ana, key, request, operationId, result) }
        val other = IdempotentRequest(IdempotentOperation.DEPOSIT, money("50.00"))

        val written = transactions.execute { deposits.record(ana, key, other, operationId, result) }

        assertEquals(Outcome.Failure(DependencyUnavailable), written)
        assertEquals(Outcome.Success(IdempotentRecord(request, result)), deposits.find(ana, key))
    }

    @Test
    fun `resultado gravado ilegivel vira indisponibilidade registrada, e nao excecao`() {
        transactions.executeWithoutResult { deposits.record(ana, key, request, operationId, result) }
        jdbc.update("UPDATE idempotency_key SET response = '{\"quebrado\": true}'")

        assertEquals(Outcome.Failure(DependencyUnavailable), deposits.find(ana, key))
    }

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value

    private fun btc(raw: String): BitcoinAmount = (BitcoinAmount.of(BigDecimal(raw)) as Outcome.Success).value

    private fun price(raw: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(raw)) as Outcome.Success).value
}
