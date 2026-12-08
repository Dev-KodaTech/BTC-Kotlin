package com.bitcoins.bootstrap.trading

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.InFlightOperation
import com.bitcoins.bootstrap.account.body
import com.bitcoins.infrastructure.MailpitContainer
import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import com.bitcoins.shared.contracts.PurchaseResponse
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.awaitility.Awaitility.await
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Contrato HTTP de `POST /investments/purchases` (openapi.yaml; errors.md; spec.md US4), com a
 * fonte de cotação simulada, email no Mailpit e `Idempotency-Key` (FR-055).
 */
class PurchaseApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var redis: StringRedisTemplate

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var mailpit: MailpitContainer

    @Autowired
    private lateinit var mailSender: JavaMailSender

    private val api by lazy { AccountApiClient(mockMvc) }
    private val http = HttpClient.newHttpClient()
    private val key = UUID.randomUUID().toString()

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
        mailpitRequest("DELETE", "/messages")
        source.available = true
        source.sellPrice = "500000.00"
    }

    @AfterTest
    fun restoreSource() {
        source.available = true
    }

    @Test
    fun `cenario 1 - compra responde 201, debita o saldo, cria o investimento e o lancamento`() {
        val ana = customerWithBalance("ana@exemplo.com", "1000.00")

        val result = api.purchase(ana, "500.00")

        assertEquals(201, result.response.status, result.body())
        val purchase = ApiJson.decodeFromString(PurchaseResponse.serializer(), result.body())
        assertEquals("500.00", purchase.investedAmount)
        assertEquals("0.00100000", purchase.btcQuantity)
        assertEquals("500000.00", purchase.price)
        assertEquals("500.00", purchase.balance)
        assertEquals("-03:00", OffsetDateTime.parse(purchase.occurredAt).offset.id)
        assertEquals("500.00", balanceOf(ana))

        val investment =
            jdbc.queryForMap(
                "SELECT customer_id, invested_amount, purchase_price, quantity, status, origin " +
                    "FROM investment WHERE id = ?",
                UUID.fromString(purchase.investmentId),
            )
        assertEquals(ana.id, investment["customer_id"])
        assertEquals(BigDecimal("500.00"), investment["invested_amount"])
        assertEquals(BigDecimal("500000.00"), investment["purchase_price"])
        assertEquals(BigDecimal("0.00100000"), investment["quantity"])
        assertEquals("OPEN", investment["status"])
        assertEquals("PURCHASE", investment["origin"])

        val entry =
            jdbc.queryForMap(
                "SELECT brl_amount, btc_quantity, price, investment_id FROM ledger_entry WHERE type = 'PURCHASE' " +
                    "AND operation_id = ?",
                UUID.fromString(purchase.operationId),
            )
        assertEquals(BigDecimal("500.00"), entry["brl_amount"])
        assertEquals(BigDecimal("0.00100000"), entry["btc_quantity"])
        assertEquals(BigDecimal("500000.00"), entry["price"])
        assertEquals(UUID.fromString(purchase.investmentId), entry["investment_id"])
    }

    @Test
    fun `cenario 2 - quantidade arredondada para baixo na 8a casa`() {
        source.sellPrice = "333333.33"
        val ana = customerWithBalance("ana@exemplo.com", "100.00")

        val purchase = purchased(api.purchase(ana, "100.00"))

        assertEquals("0.00030000", purchase.btcQuantity)
        assertEquals("0.00", purchase.balance)
    }

    @Test
    fun `cenario 6 - o cliente recebe um email com o valor investido e a quantidade comprada`() {
        val ana = customerWithBalance("ana.email@exemplo.com", "1000.00")

        val purchase = purchased(api.purchase(ana, "500.00"))

        val message =
            await().atMost(TIMEOUT).until({ messagesTo(ana.email).firstOrNull(::isPurchaseEmail) }) { it != null }!!
        val body = mailpitJson("/message/${message.text("ID")}").text("Text")
        assertTrue("R$ 500,00" in body, body)
        assertTrue("0,00100000 BTC" in body, body)
        assertTrue(purchase.operationId in body, body)
    }

    @Test
    fun `com SMTP fora do ar a compra vale e a falha e registrada com a operacao (SC-008)`() {
        val ana = customerWithBalance("ana.smtp@exemplo.com", "1000.00")
        val sender = mailSender as JavaMailSenderImpl
        val originalPort = sender.port
        sender.port = closedPort()
        try {
            val purchase = purchased(api.purchase(ana, "500.00"))

            assertEquals("500.00", balanceOf(ana))
            val eventType =
                await().atMost(TIMEOUT).until(
                    {
                        jdbc
                            .queryForList(
                                "SELECT event_type FROM notification_failure WHERE operation_id = ?",
                                String::class.java,
                                UUID.fromString(purchase.operationId),
                            ).firstOrNull()
                    },
                ) { it != null }
            assertEquals("PURCHASE_COMPLETED", eventType)
            assertEquals("500.00", balanceOf(ana))
            assertEquals(1, count("investment"))
        } finally {
            sender.port = originalPort
        }
    }

    @Test
    fun `cenario 3 - valor acima do saldo responde 422 INSUFFICIENT_BALANCE e nada muda`() {
        val ana = customerWithBalance("ana@exemplo.com", "100.00")

        assertError(api.purchase(ana, "100.01"), 422, ErrorCode.INSUFFICIENT_BALANCE)
        assertNothingBought(ana, "100.00")
    }

    @Test
    fun `valor que nao compra a menor fracao responde 422 AMOUNT_BELOW_MINIMUM_FRACTION e nada muda`() {
        source.sellPrice = "2000000.00"
        val ana = customerWithBalance("ana@exemplo.com", "100.00")

        assertError(api.purchase(ana, "0.01"), 422, ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION)
        assertNothingBought(ana, "100.00")
    }

    @Test
    fun `cenario 4 - valor invalido responde 400 VALIDATION_FAILED com o codigo do campo`() {
        val ana = customerWithBalance("ana@exemplo.com", "100.00")
        val cases =
            mapOf(
                """{}""" to FieldErrorCode.REQUIRED,
                """{"amount":"10,00"}""" to FieldErrorCode.INVALID_AMOUNT_FORMAT,
                """{"amount":"0.00"}""" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                """{"amount":"-1"}""" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                """{"amount":"10.001"}""" to FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS,
                """{"amount":"10000000.01"}""" to FieldErrorCode.AMOUNT_ABOVE_LIMIT,
            )

        cases.forEach { (body, code) ->
            val result = api.purchase(ana.token, body)
            assertError(result, 400, ErrorCode.VALIDATION_FAILED)
            assertEquals(listOf(FieldError("amount", code, code.message)), error(result).fields, body)
        }
        assertNothingBought(ana, "100.00")
    }

    @Test
    fun `cenario 5 - fonte indisponivel responde 503 QUOTE_UNAVAILABLE mesmo com ultima cotacao conhecida`() {
        val ana = customerWithBalance("ana@exemplo.com", "1000.00")
        // Uma consulta de tela grava a última cotação conhecida; a compra não pode usá-la.
        api.currentQuote(ana.token)
        assertTrue(redis.hasKey("quote:last-known"))
        source.available = false
        redis.delete("quote:live:slot")

        assertError(api.purchase(ana, "500.00"), 503, ErrorCode.QUOTE_UNAVAILABLE)
        assertNothingBought(ana, "1000.00")
    }

    @Test
    fun `sem token valido responde 401 UNAUTHENTICATED`() {
        listOf(null, "invalido").forEach { token ->
            assertError(api.purchase(token, """{"amount":"10.00"}"""), 401, ErrorCode.UNAUTHENTICATED)
        }
    }

    @Test
    fun `cenario 7 - duas compras simultaneas de todo o saldo, exatamente uma e aceita`() {
        val ana = customerWithBalance("ana@exemplo.com", "100.00")
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        val results =
            try {
                val futures =
                    List(2) {
                        executor.submit<MvcResult> {
                            start.await(30, TimeUnit.SECONDS)
                            api.purchase(ana, "100.00")
                        }
                    }
                start.countDown()
                futures.map { it.get(60, TimeUnit.SECONDS) }
            } finally {
                executor.shutdown()
            }

        val statuses = results.map { it.response.status }.sorted()
        assertEquals(listOf(201, 422), statuses, results.joinToString { it.body() })
        assertEquals(ErrorCode.INSUFFICIENT_BALANCE, error(results.single { it.response.status == 422 }).code)
        assertEquals("0.00", balanceOf(ana))
        assertEquals(1, count("investment"))
    }

    @Test
    fun `conta travada por outra operacao por mais de 5 s responde 409 OPERATION_IN_PROGRESS sem alterar nada`() {
        val ana = customerWithBalance("ana@exemplo.com", "100.00")
        val locked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        try {
            executor.submit {
                TransactionTemplate(transactionManager).executeWithoutResult {
                    jdbc.queryForList("SELECT balance FROM account WHERE customer_id = ? FOR UPDATE", ana.id)
                    locked.countDown()
                    release.await(30, TimeUnit.SECONDS)
                }
            }
            assertTrue(locked.await(30, TimeUnit.SECONDS))

            assertError(api.purchase(ana, "10.00"), 409, ErrorCode.OPERATION_IN_PROGRESS)
        } finally {
            release.countDown()
            executor.shutdown()
            executor.awaitTermination(30, TimeUnit.SECONDS)
        }
        assertNothingBought(ana, "100.00")
    }

    // Idempotency-Key (FR-055; T173)

    @Test
    fun `cabecalho ausente ou fora do formato responde 400 VALIDATION_FAILED e nada muda`() {
        val ana = customerWithBalance("ana@exemplo.com", "100.00")
        val cases =
            mapOf(
                null to FieldErrorCode.REQUIRED,
                "nao-e-uuid" to FieldErrorCode.INVALID_IDEMPOTENCY_KEY,
            )

        cases.forEach { (header, code) ->
            val result = api.purchase(ana, "10.00", idempotencyKey = header)
            assertError(result, 400, ErrorCode.VALIDATION_FAILED)
            assertEquals(listOf(FieldError(ApiHeaders.IDEMPOTENCY_KEY, code, code.message)), error(result).fields)
        }
        assertNothingBought(ana, "100.00")
    }

    @Test
    fun `repeticao com a mesma chave devolve 201 com o mesmo corpo e compra uma unica vez`() {
        val ana = customerWithBalance("ana@exemplo.com", "1000.00")

        val first = api.purchase(ana, "500.00", key)
        source.sellPrice = "600000.00"
        val again = api.purchase(ana, "500", key)

        assertEquals(201, first.response.status, first.body())
        assertNull(first.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals(201, again.response.status, again.body())
        assertEquals("true", again.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals(first.body(), again.body())
        assertEquals("500.00", balanceOf(ana))
        assertEquals(1, count("investment"))
        assertEquals(1, purchaseEntries())
        assertEquals(1, purchaseEvents())
    }

    @Test
    fun `a mesma chave com outro valor ou ja usada em deposito responde 422 IDEMPOTENCY_KEY_REUSED`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        assertEquals(201, api.deposit(ana, "1000.00", key).response.status)

        assertError(api.purchase(ana, "1000.00", key), 422, ErrorCode.IDEMPOTENCY_KEY_REUSED)

        val purchaseKey = UUID.randomUUID().toString()
        assertEquals(201, api.purchase(ana, "100.00", purchaseKey).response.status)
        assertError(api.purchase(ana, "100.01", purchaseKey), 422, ErrorCode.IDEMPOTENCY_KEY_REUSED)
        assertEquals("900.00", balanceOf(ana))
        assertEquals(1, count("investment"))
    }

    @Test
    fun `repeticao com a fonte fora do ar devolve 201 com o resultado original sem comprar de novo`() {
        val ana = customerWithBalance("ana@exemplo.com", "1000.00")
        val first = api.purchase(ana, "500.00", key)
        source.available = false
        redis.delete("quote:live:slot")

        val again = api.purchase(ana, "500.00", key)

        assertEquals(201, first.response.status, first.body())
        assertEquals(201, again.response.status, again.body())
        assertEquals("true", again.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals(first.body(), again.body())
        assertEquals("500.00", balanceOf(ana))
        assertEquals(1, count("investment"))
        assertEquals(1, purchaseEvents())
    }

    @Test
    fun `repeticao durante a primeira execucao responde 409 e a posterior devolve o resultado original`() {
        val ana = customerWithBalance("ana@exemplo.com", "1000.00")

        InFlightOperation(jdbc, transactionManager, ana.id, key, "PURCHASE", "500.00") {
            api.purchase(ana, "500.00", key)
        }.use { inFlight ->
            redis.delete("quote:live:slot")
            assertError(api.purchase(ana, "500.00", key), 409, ErrorCode.OPERATION_IN_PROGRESS)
            assertEquals("1000.00", balanceOf(ana))
            assertEquals(0, count("investment"))

            val first = inFlight.finish()
            redis.delete("quote:live:slot")
            val after = api.purchase(ana, "500.00", key)

            assertEquals(201, first.response.status, first.body())
            assertEquals(201, after.response.status, after.body())
            assertEquals("true", after.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
            assertEquals(first.body(), after.body())
        }
        assertEquals("500.00", balanceOf(ana))
        assertEquals(1, count("investment"))
        assertEquals(1, purchaseEvents())
    }

    @Test
    fun `repeticao com a fonte fora do ar durante a primeira execucao responde 409, e nao 503, e depois o original`() {
        val ana = customerWithBalance("ana@exemplo.com", "1000.00")

        InFlightOperation(jdbc, transactionManager, ana.id, key, "PURCHASE", "500.00") {
            api.purchase(ana, "500.00", key)
        }.use { inFlight ->
            source.available = false
            redis.delete("quote:live:slot")
            assertError(api.purchase(ana, "500.00", key), 409, ErrorCode.OPERATION_IN_PROGRESS)

            val first = inFlight.finish()
            redis.delete("quote:live:slot")
            val after = api.purchase(ana, "500.00", key)

            assertEquals(201, first.response.status, first.body())
            assertEquals(201, after.response.status, after.body())
            assertEquals("true", after.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
            assertEquals(first.body(), after.body())
        }
        assertEquals("500.00", balanceOf(ana))
        assertEquals(1, count("investment"))
        assertEquals(1, purchaseEvents())
    }

    private fun customerWithBalance(
        email: String,
        balance: String,
    ): AuthenticatedCustomer {
        val customer = api.registerAndLogin(email)
        assertEquals(201, api.deposit(customer, balance).response.status)
        return customer
    }

    private fun purchased(result: MvcResult): PurchaseResponse {
        assertEquals(201, result.response.status, result.body())
        return ApiJson.decodeFromString(PurchaseResponse.serializer(), result.body())
    }

    private fun assertNothingBought(
        customer: AuthenticatedCustomer,
        balance: String,
    ) {
        assertEquals(balance, balanceOf(customer))
        assertEquals(0, count("investment"))
        assertEquals(0, purchaseEntries())
        assertEquals(0, purchaseEvents())
    }

    private fun balanceOf(customer: AuthenticatedCustomer): String =
        ApiJson.decodeFromString(BalanceResponse.serializer(), api.balance(customer.token).body()).balance

    private fun assertError(
        result: MvcResult,
        status: Int,
        code: ErrorCode,
    ) {
        assertEquals(status, result.response.status, result.body())
        val error = error(result)
        assertEquals(code, error.code)
        assertEquals(code.message, error.message)
    }

    private fun error(result: MvcResult): ErrorResponse =
        ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!

    private fun purchaseEntries(): Int =
        jdbc.queryForObject("SELECT count(*) FROM ledger_entry WHERE type = 'PURCHASE'", Int::class.java)!!

    private fun purchaseEvents(): Int =
        jdbc.queryForObject(
            "SELECT count(*) FROM outbox_event WHERE event_type = 'PURCHASE_COMPLETED'",
            Int::class.java,
        )!!

    private fun isPurchaseEmail(message: JsonObject): Boolean =
        message.text("Subject") == "Compra de bitcoin confirmada"

    private fun messagesTo(email: String): List<JsonObject> =
        mailpitJson("/messages")["messages"]!!.jsonArray.map { it.jsonObject }.filter { message ->
            message["To"]!!.jsonArray.any { it.jsonObject.text("Address") == email }
        }

    private fun mailpitJson(path: String): JsonObject =
        ApiJson.parseToJsonElement(mailpitRequest("GET", path)).jsonObject

    private fun mailpitRequest(
        method: String,
        path: String,
    ): String {
        val request =
            HttpRequest
                .newBuilder(URI.create(mailpit.apiBaseUrl() + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build()
        return http.send(request, HttpResponse.BodyHandlers.ofString()).body()
    }

    private fun JsonObject.text(name: String): String = this[name]!!.jsonPrimitive.content

    private fun closedPort(): Int = ServerSocket(0).use { it.localPort }

    /** Fonte simulada: responde sempre o ticker com [sellPrice], ou 500 se não [available]. */
    private class TickerSource : Dispatcher() {
        @Volatile
        var sellPrice: String = "500000.00"

        @Volatile
        var available: Boolean = true

        override fun dispatch(request: RecordedRequest): MockResponse {
            if (!available) {
                return MockResponse
                    .Builder()
                    .code(500)
                    .body("erro")
                    .build()
            }
            return MockResponse
                .Builder()
                .addHeader("Content-Type", "application/json")
                .body(
                    """[{"pair":"BTC-BRL","high":"$sellPrice","low":"$sellPrice","vol":"1","last":"$sellPrice",""" +
                        """"buy":"$sellPrice","sell":"$sellPrice","open":"$sellPrice","date":1796655092}]""",
                ).build()
        }
    }

    companion object {
        private val TIMEOUT: Duration = Duration.ofSeconds(60)

        private val source = TickerSource()

        private val server =
            MockWebServer().apply {
                dispatcher = source
                start()
            }

        @JvmStatic
        @DynamicPropertySource
        fun quoteSource(registry: DynamicPropertyRegistry) {
            registry.add("bitcoins.quotation.source.base-url") { server.url("/").toString().trimEnd('/') }
        }
    }
}
