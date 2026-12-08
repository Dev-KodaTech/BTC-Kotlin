package com.bitcoins.bootstrap.system

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.body
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.ErrorResponse
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.math.BigDecimal
import java.math.RoundingMode
import java.sql.Timestamp
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertEquals

/**
 * Base dos testes de sistema (SC-002, SC-003, SC-004, SC-006, FR-052): aplicação completa com uma
 * única fonte de cotação simulada, compartilhada pelas classes para que reaproveitem o mesmo
 * contexto do Spring.
 */
abstract class SystemTestBase : IntegrationTestBase() {
    @Autowired
    protected lateinit var mockMvc: MockMvc

    @Autowired
    protected lateinit var jdbc: JdbcTemplate

    @Autowired
    protected lateinit var redis: StringRedisTemplate

    protected val api by lazy { AccountApiClient(mockMvc) }

    protected val source: TickerSource get() = SOURCE

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
        SOURCE.reset()
    }

    @AfterTest
    fun restoreSource() {
        SOURCE.reset()
    }

    /** Libera a vaga de consulta ao vivo, para que operações em sequência não esperem o próximo segundo. */
    protected fun releaseLiveSlot() {
        redis.delete("quote:live:slot")
    }

    protected fun balanceOf(customer: AuthenticatedCustomer): BigDecimal {
        val result = api.balance(customer.token)
        assertEquals(200, result.response.status, result.body())
        return BigDecimal(ApiJson.decodeFromString(BalanceResponse.serializer(), result.body()).balance)
    }

    protected fun errorOf(result: MvcResult): ErrorResponse =
        ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())

    protected fun assertError(
        result: MvcResult,
        status: Int,
        code: ErrorCode,
    ) {
        assertEquals(status, result.response.status, result.body())
        assertEquals(code, errorOf(result).code, result.body())
    }

    /** Grava um investimento aberto de [quantity] BTC comprado a [price] em [purchasedAt]. */
    protected fun insertInvestment(
        customer: AuthenticatedCustomer,
        purchasedAt: String,
        price: String = "500000.00",
        quantity: String = "0.00100000",
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO investment (id, customer_id, purchased_at, invested_amount, purchase_price, quantity,
                status, origin, source_investment_id, created_at, liquidated_at)
            VALUES (?, ?, ?, ?, ?, ?, 'OPEN', 'PURCHASE', NULL, now(), NULL)
            """.trimIndent(),
            id,
            customer.id,
            Timestamp.from(Instant.parse(purchasedAt)),
            BigDecimal(price).multiply(BigDecimal(quantity)).setScale(2, RoundingMode.DOWN),
            BigDecimal(price),
            BigDecimal(quantity),
        )
        return id
    }

    /** Saldo, movimentações e investimentos abertos de um cliente lidos do banco. */
    protected fun ledgerOf(customer: AuthenticatedCustomer): LedgerSnapshot {
        fun sum(
            column: String,
            type: String,
        ): BigDecimal =
            jdbc.queryForObject(
                "SELECT COALESCE(SUM($column), 0) FROM ledger_entry WHERE customer_id = ? AND type = ?",
                BigDecimal::class.java,
                customer.id,
                type,
            )!!
        return LedgerSnapshot(
            balance =
                jdbc.queryForObject(
                    "SELECT balance FROM account WHERE customer_id = ?",
                    BigDecimal::class.java,
                    customer.id,
                )!!,
            deposited = sum("brl_amount", "DEPOSIT"),
            invested = sum("brl_amount", "PURCHASE"),
            redeemed = sum("brl_amount", "REDEMPTION"),
            bought = sum("btc_quantity", "PURCHASE"),
            sold = sum("btc_quantity", "REDEMPTION"),
            open =
                jdbc.queryForObject(
                    "SELECT COALESCE(SUM(quantity), 0) FROM investment WHERE customer_id = ? AND status = 'OPEN'",
                    BigDecimal::class.java,
                    customer.id,
                )!!,
        )
    }

    /** SC-002 (identidade de caixa) e SC-003 (conservação de bitcoin) para o cliente, lidas do banco. */
    protected fun assertLedgerInvariants(customer: AuthenticatedCustomer): LedgerSnapshot {
        val ledger = ledgerOf(customer)
        assertEquals(
            0,
            (ledger.deposited + ledger.redeemed).compareTo(ledger.balance + ledger.invested),
            "SC-002 de ${customer.email}: $ledger",
        )
        assertEquals(0, ledger.open.compareTo(ledger.bought - ledger.sold), "SC-003 de ${customer.email}: $ledger")
        assertEquals(0, ledger.balance.compareTo(balanceOf(customer)), "saldo da API de ${customer.email}")
        return ledger
    }

    /** Executa [tasks] ao mesmo tempo, liberadas juntas por uma largada comum. */
    protected fun <T> simultaneously(tasks: List<() -> T>): List<T> {
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(tasks.size)
        return try {
            val futures =
                tasks.map { task ->
                    executor.submit<T> {
                        start.await(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        task()
                    }
                }
            start.countDown()
            futures.map { it.get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
        } finally {
            executor.shutdown()
        }
    }

    data class LedgerSnapshot(
        val balance: BigDecimal,
        val deposited: BigDecimal,
        val invested: BigDecimal,
        val redeemed: BigDecimal,
        val bought: BigDecimal,
        val sold: BigDecimal,
        val open: BigDecimal,
    )

    /** Como a fonte simulada responde a `/tickers`. */
    enum class SourceMode {
        AVAILABLE,
        SERVER_ERROR,
        MALFORMED,
        INVALID_PRICES,
        DISCONNECT,
    }

    /** Fonte simulada: o ticker com [buyPrice] e [sellPrice] no modo [SourceMode.AVAILABLE]; falha nos demais. */
    class TickerSource : Dispatcher() {
        @Volatile
        var buyPrice: String = DEFAULT_BUY

        @Volatile
        var sellPrice: String = DEFAULT_SELL

        @Volatile
        var mode: SourceMode = SourceMode.AVAILABLE

        fun reset() {
            buyPrice = DEFAULT_BUY
            sellPrice = DEFAULT_SELL
            mode = SourceMode.AVAILABLE
        }

        override fun dispatch(request: RecordedRequest): MockResponse =
            when (mode) {
                SourceMode.AVAILABLE -> {
                    ticker(buyPrice, sellPrice)
                }

                SourceMode.SERVER_ERROR -> {
                    MockResponse
                        .Builder()
                        .code(500)
                        .body("erro")
                        .build()
                }

                SourceMode.MALFORMED -> {
                    MockResponse
                        .Builder()
                        .addHeader(
                            "Content-Type",
                            "application/json",
                        ).body("{")
                        .build()
                }

                SourceMode.INVALID_PRICES -> {
                    ticker(buy = "510000.00", sell = "500000.00")
                }

                SourceMode.DISCONNECT -> {
                    MockResponse.Builder().onRequestStart(SocketEffect.CloseSocket()).build()
                }
            }

        private fun ticker(
            buy: String,
            sell: String,
        ): MockResponse =
            MockResponse
                .Builder()
                .addHeader("Content-Type", "application/json")
                .body(
                    """[{"pair":"BTC-BRL","high":"$sell","low":"$buy","vol":"1","last":"$sell",""" +
                        """"buy":"$buy","sell":"$sell","open":"$sell","date":1796655092}]""",
                ).build()

        companion object {
            const val DEFAULT_BUY = "500000.00"
            const val DEFAULT_SELL = "500000.00"
        }
    }

    companion object {
        const val TASK_TIMEOUT_SECONDS = 60L

        private val SOURCE = TickerSource()

        private val server =
            MockWebServer().apply {
                dispatcher = SOURCE
                start()
            }

        @JvmStatic
        @DynamicPropertySource
        fun quoteSource(registry: DynamicPropertyRegistry) {
            registry.add("bitcoins.quotation.source.base-url") { server.url("/").toString().trimEnd('/') }
        }
    }
}
