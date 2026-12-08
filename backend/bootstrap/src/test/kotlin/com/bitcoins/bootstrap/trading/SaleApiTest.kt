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
import com.bitcoins.shared.contracts.RedemptionResponse
import com.bitcoins.shared.contracts.ReinvestmentResponse
import com.bitcoins.shared.contracts.SaleResponse
import kotlinx.serialization.json.JsonNull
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
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Contrato HTTP de `POST /investments/sales` (openapi.yaml; errors.md; spec.md US6), com a fonte
 * de cotação simulada, investimentos gravados com datas e preços conhecidos, email no Mailpit e
 * `Idempotency-Key` (FR-055).
 */
class SaleApiTest : IntegrationTestBase() {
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
        source.buyPrice = "500000.00"
        source.sellPrice = "510000.00"
    }

    @AfterTest
    fun restoreSource() {
        source.available = true
    }

    @Test
    fun `cenario 1 - resgate do valor total responde 201, liquida o investimento e credita o saldo`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val only = insertInvestment(ana, "2026-01-01T12:00:00Z", price = "500000.00")

        val result = api.sale(ana, "500.00")

        assertEquals(201, result.response.status, result.body())
        assertEquals(JsonNull, ApiJson.parseToJsonElement(result.body()).jsonObject["reinvestment"])
        val sale = sold(result)
        assertEquals("500.00", sale.requestedAmount)
        assertEquals("500.00", sale.redeemedAmount)
        assertEquals("0.00100000", sale.btcQuantitySold)
        assertEquals("500000.00", sale.price)
        assertEquals("500.00", sale.balance)
        assertEquals("-03:00", OffsetDateTime.parse(sale.occurredAt).offset.id)
        assertEquals(listOf(RedemptionResponse(only.toString(), "0.00100000", "500.00")), sale.redemptions)
        assertNull(sale.reinvestment)
        assertEquals("500.00", balanceOf(ana))

        val row = jdbc.queryForMap("SELECT status, liquidated_at FROM investment WHERE id = ?", only)
        assertEquals("LIQUIDATED", row["status"])
        assertNotNull(row["liquidated_at"])
        assertEquals(0, openInvestments())
    }

    @Test
    fun `cenario 2 - liquida I1 e I2, reinveste a sobra com data e preco originais e registra o extrato`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val i1 = insertInvestment(ana, "2026-01-01T12:00:00Z", price = "400000.00")
        val i2 = insertInvestment(ana, "2026-01-02T12:00:00Z", price = "450000.00")

        val sale = sold(api.sale(ana, "750.00"))

        assertEquals("750.00", sale.redeemedAmount)
        assertEquals("0.00150000", sale.btcQuantitySold)
        assertEquals("750.00", sale.balance)
        assertEquals(
            listOf(
                RedemptionResponse(i1.toString(), "0.00100000", "500.00"),
                RedemptionResponse(i2.toString(), "0.00050000", "250.00"),
            ),
            sale.redemptions,
        )
        val reinvestment = assertNotNull(sale.reinvestment)
        assertEquals(
            ReinvestmentResponse(
                investmentId = reinvestment.investmentId,
                sourceInvestmentId = i2.toString(),
                btcQuantity = "0.00050000",
                investedAmount = "225.00",
                purchasePrice = "450000.00",
                purchasedAt = "2026-01-02T09:00:00-03:00",
            ),
            reinvestment,
        )
        val row =
            jdbc.queryForMap(
                "SELECT status, origin, source_investment_id, quantity, purchase_price, purchased_at " +
                    "FROM investment WHERE id = ?",
                UUID.fromString(reinvestment.investmentId),
            )
        assertEquals("OPEN", row["status"])
        assertEquals("REINVESTMENT", row["origin"])
        assertEquals(i2, row["source_investment_id"])
        assertEquals(BigDecimal("0.00050000"), row["quantity"])
        assertEquals(BigDecimal("450000.00"), row["purchase_price"])
        assertEquals(Instant.parse("2026-01-02T12:00:00Z"), (row["purchased_at"] as Timestamp).toInstant())

        val entries =
            jdbc.queryForList(
                "SELECT type, brl_amount, btc_quantity, price, investment_id, source_investment_id, occurred_at " +
                    "FROM ledger_entry WHERE operation_id = ? ORDER BY sequence",
                UUID.fromString(sale.operationId),
            )
        assertEquals(listOf("REDEMPTION", "REDEMPTION", "REINVESTMENT"), entries.map { it["type"] })
        assertEquals(
            listOf(BigDecimal("500.00"), BigDecimal("250.00"), BigDecimal("225.00")),
            entries.map { it["brl_amount"] },
        )
        assertEquals(
            listOf(BigDecimal("500000.00"), BigDecimal("500000.00"), BigDecimal("450000.00")),
            entries.map { it["price"] },
        )
        assertEquals(listOf(i1, i2, UUID.fromString(reinvestment.investmentId)), entries.map { it["investment_id"] })
        assertEquals(listOf(null, null, i2), entries.map { it["source_investment_id"] })
        assertEquals(1, entries.map { it["occurred_at"] }.toSet().size)
    }

    @Test
    fun `cenario 3 - o reinvestimento e vendido pela data de compra original, antes de um investimento posterior`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z", price = "400000.00")
        insertInvestment(ana, "2026-01-02T12:00:00Z", price = "450000.00")
        val i3 = insertInvestment(ana, "2026-01-03T12:00:00Z", price = "500000.00")
        val reinvestment = assertNotNull(sold(api.sale(ana, "750.00")).reinvestment)

        val second = sold(api.sale(ana, "250.00"))

        assertEquals(listOf(reinvestment.investmentId), second.redemptions.map { it.investmentId })
        assertNull(second.reinvestment)
        assertEquals(listOf(i3), openInvestmentIds())
    }

    @Test
    fun `compra e venda pela API - reinvestimento com a data e o preco da compra`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        assertEquals(201, api.deposit(ana, "1000.00").response.status)
        source.sellPrice = "500000.00"
        val purchase = ApiJson.decodeFromString(PurchaseResponse.serializer(), api.purchase(ana, "500.00").body())

        val sale = sold(api.sale(ana, "100.00"))

        assertEquals("100.00", sale.redeemedAmount)
        assertEquals("600.00", sale.balance)
        assertEquals(listOf(purchase.investmentId), sale.redemptions.map { it.investmentId })
        val reinvestment = assertNotNull(sale.reinvestment)
        assertEquals(purchase.occurredAt, reinvestment.purchasedAt)
        assertEquals(purchase.price, reinvestment.purchasePrice)
        assertEquals("0.00080000", reinvestment.btcQuantity)
        assertEquals("600.00", balanceOf(ana))
    }

    @Test
    fun `cenario 4 - valor acima do valor da posicao responde 422 AMOUNT_EXCEEDS_POSITION e nada muda`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")
        insertInvestment(ana, "2026-01-02T12:00:00Z")

        assertError(api.sale(ana, "1000.01"), 422, ErrorCode.AMOUNT_EXCEEDS_POSITION)
        assertNothingSold(ana, openInvestments = 2)
    }

    @Test
    fun `valor que nao vende a menor fracao responde 422 AMOUNT_BELOW_MINIMUM_FRACTION e nada muda`() {
        source.buyPrice = "2000000.00"
        source.sellPrice = "2000000.00"
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")

        assertError(api.sale(ana, "0.01"), 422, ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION)
        assertNothingSold(ana, openInvestments = 1)
    }

    @Test
    fun `cenario 5 - fonte indisponivel responde 503 QUOTE_UNAVAILABLE mesmo com ultima cotacao conhecida`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")
        // Uma consulta de tela grava a última cotação conhecida; a venda não pode usá-la.
        api.currentQuote(ana.token)
        assertTrue(redis.hasKey("quote:last-known"))
        source.available = false
        redis.delete("quote:live:slot")

        assertError(api.sale(ana, "100.00"), 503, ErrorCode.QUOTE_UNAVAILABLE)
        assertNothingSold(ana, openInvestments = 1)
    }

    @Test
    fun `cenario 6 - valor invalido responde 400 VALIDATION_FAILED com o codigo do campo`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")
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
            val result = api.sale(ana.token, body)
            assertError(result, 400, ErrorCode.VALIDATION_FAILED)
            assertEquals(listOf(FieldError("amount", code, code.message)), error(result).fields, body)
        }
        assertNothingSold(ana, openInvestments = 1)
    }

    @Test
    fun `sem token valido responde 401 UNAUTHENTICATED`() {
        listOf(null, "invalido").forEach { token ->
            assertError(api.sale(token, """{"amount":"10.00"}"""), 401, ErrorCode.UNAUTHENTICATED)
        }
    }

    @Test
    fun `cenario 8 - o cliente recebe um email com a quantidade vendida e o valor resgatado`() {
        val ana = api.registerAndLogin("ana.email@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z", price = "400000.00")
        insertInvestment(ana, "2026-01-02T12:00:00Z", price = "450000.00")

        val sale = sold(api.sale(ana, "750.00"))

        val message =
            await().atMost(TIMEOUT).until({ messagesTo(ana.email).firstOrNull(::isSaleEmail) }) { it != null }!!
        val body = mailpitJson("/message/${message.text("ID")}").text("Text")
        assertTrue("R$ 750,00" in body, body)
        assertTrue("0,00150000 BTC" in body, body)
        assertTrue(sale.operationId in body, body)
    }

    @Test
    fun `com SMTP fora do ar a venda vale e a falha e registrada com a operacao (SC-008)`() {
        val ana = api.registerAndLogin("ana.smtp@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")
        val sender = mailSender as JavaMailSenderImpl
        val originalPort = sender.port
        sender.port = closedPort()
        try {
            val sale = sold(api.sale(ana, "500.00"))

            assertEquals("500.00", balanceOf(ana))
            val eventType =
                await().atMost(TIMEOUT).until(
                    {
                        jdbc
                            .queryForList(
                                "SELECT event_type FROM notification_failure WHERE operation_id = ?",
                                String::class.java,
                                UUID.fromString(sale.operationId),
                            ).firstOrNull()
                    },
                ) { it != null }
            assertEquals("SALE_COMPLETED", eventType)
            assertEquals("500.00", balanceOf(ana))
            assertEquals(0, openInvestments())
        } finally {
            sender.port = originalPort
        }
    }

    @Test
    fun `cenario 9 - duas vendas simultaneas de toda a posicao, exatamente uma e aceita`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val only = insertInvestment(ana, "2026-01-01T12:00:00Z")
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        val results =
            try {
                val futures =
                    List(2) {
                        executor.submit<MvcResult> {
                            start.await(30, TimeUnit.SECONDS)
                            api.sale(ana, "500.00")
                        }
                    }
                start.countDown()
                futures.map { it.get(60, TimeUnit.SECONDS) }
            } finally {
                executor.shutdown()
            }

        val statuses = results.map { it.response.status }.sorted()
        assertEquals(listOf(201, 422), statuses, results.joinToString { it.body() })
        assertEquals(ErrorCode.AMOUNT_EXCEEDS_POSITION, error(results.single { it.response.status == 422 }).code)
        assertEquals("500.00", balanceOf(ana))
        assertEquals(
            1,
            jdbc.queryForObject(
                "SELECT count(*) FROM ledger_entry WHERE type = 'REDEMPTION' AND investment_id = ?",
                Int::class.java,
                only,
            ),
        )
        assertEquals(1, saleEvents())
    }

    @Test
    fun `conta travada por outra operacao por mais de 5 s responde 409 OPERATION_IN_PROGRESS sem alterar nada`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")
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

            assertError(api.sale(ana, "100.00"), 409, ErrorCode.OPERATION_IN_PROGRESS)
        } finally {
            release.countDown()
            executor.shutdown()
            executor.awaitTermination(30, TimeUnit.SECONDS)
        }
        assertNothingSold(ana, openInvestments = 1)
    }

    // Idempotency-Key (FR-055; T174)

    @Test
    fun `cabecalho ausente ou fora do formato responde 400 VALIDATION_FAILED e nada muda`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")
        val cases =
            mapOf(
                null to FieldErrorCode.REQUIRED,
                "nao-e-uuid" to FieldErrorCode.INVALID_IDEMPOTENCY_KEY,
            )

        cases.forEach { (header, code) ->
            val result = api.sale(ana, "10.00", idempotencyKey = header)
            assertError(result, 400, ErrorCode.VALIDATION_FAILED)
            assertEquals(listOf(FieldError(ApiHeaders.IDEMPOTENCY_KEY, code, code.message)), error(result).fields)
        }
        assertNothingSold(ana, openInvestments = 1)
    }

    @Test
    fun `repeticao com a mesma chave devolve 201 com o mesmo corpo e vende uma unica vez`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z", price = "400000.00")
        insertInvestment(ana, "2026-01-02T12:00:00Z", price = "450000.00")

        val first = api.sale(ana, "750.00", key)
        source.buyPrice = "600000.00"
        source.sellPrice = "600000.00"
        val again = api.sale(ana, "750", key)

        assertEquals(201, first.response.status, first.body())
        assertNull(first.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals(201, again.response.status, again.body())
        assertEquals("true", again.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals(first.body(), again.body())
        assertEquals("750.00", balanceOf(ana))
        assertEquals(1, openInvestments())
        assertEquals(3, saleEntries())
        assertEquals(1, saleEvents())
    }

    @Test
    fun `a mesma chave com outro valor ou ja usada em compra responde 422 IDEMPOTENCY_KEY_REUSED`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        assertEquals(201, api.deposit(ana, "1000.00").response.status)
        assertEquals(201, api.purchase(ana, "500.00", key).response.status)

        assertError(api.sale(ana, "500.00", key), 422, ErrorCode.IDEMPOTENCY_KEY_REUSED)

        val saleKey = UUID.randomUUID().toString()
        assertEquals(201, api.sale(ana, "100.00", saleKey).response.status, "primeira venda")
        assertError(api.sale(ana, "100.01", saleKey), 422, ErrorCode.IDEMPOTENCY_KEY_REUSED)
        assertEquals(1, saleEvents())
        assertEquals(2, saleEntries())
    }

    @Test
    fun `repeticao com a fonte fora do ar devolve 201 com o resultado original sem vender de novo`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z", price = "400000.00")
        insertInvestment(ana, "2026-01-02T12:00:00Z", price = "450000.00")
        val first = api.sale(ana, "750.00", key)
        source.available = false
        redis.delete("quote:live:slot")

        val again = api.sale(ana, "750.00", key)

        assertEquals(201, first.response.status, first.body())
        assertEquals(201, again.response.status, again.body())
        assertEquals("true", again.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
        assertEquals(first.body(), again.body())
        assertEquals("750.00", balanceOf(ana))
        assertEquals(3, saleEntries())
        assertEquals(1, saleEvents())
    }

    @Test
    fun `repeticao durante a primeira execucao responde 409 e a posterior devolve o resultado original`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")

        InFlightOperation(jdbc, transactionManager, ana.id, key, "SALE", "100.00") {
            api.sale(ana, "100.00", key)
        }.use { inFlight ->
            redis.delete("quote:live:slot")
            assertError(api.sale(ana, "100.00", key), 409, ErrorCode.OPERATION_IN_PROGRESS)
            assertNothingSold(ana, openInvestments = 1)

            val first = inFlight.finish()
            redis.delete("quote:live:slot")
            val after = api.sale(ana, "100.00", key)

            assertEquals(201, first.response.status, first.body())
            assertEquals(201, after.response.status, after.body())
            assertEquals("true", after.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
            assertEquals(first.body(), after.body())
        }
        assertEquals("100.00", balanceOf(ana))
        assertEquals(1, saleEvents())
    }

    @Test
    fun `repeticao com a fonte fora do ar durante a primeira execucao responde 409, e nao 503, e depois o original`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")

        InFlightOperation(jdbc, transactionManager, ana.id, key, "SALE", "100.00") {
            api.sale(ana, "100.00", key)
        }.use { inFlight ->
            source.available = false
            redis.delete("quote:live:slot")
            assertError(api.sale(ana, "100.00", key), 409, ErrorCode.OPERATION_IN_PROGRESS)

            val first = inFlight.finish()
            redis.delete("quote:live:slot")
            val after = api.sale(ana, "100.00", key)

            assertEquals(201, first.response.status, first.body())
            assertEquals(201, after.response.status, after.body())
            assertEquals("true", after.response.getHeader(ApiHeaders.IDEMPOTENT_REPLAYED))
            assertEquals(first.body(), after.body())
        }
        assertEquals("100.00", balanceOf(ana))
        assertEquals(1, saleEvents())
    }

    private fun sold(result: MvcResult): SaleResponse {
        assertEquals(201, result.response.status, result.body())
        return ApiJson.decodeFromString(SaleResponse.serializer(), result.body())
    }

    private fun assertNothingSold(
        customer: AuthenticatedCustomer,
        openInvestments: Int,
    ) {
        assertEquals("0.00", balanceOf(customer))
        assertEquals(openInvestments, openInvestments())
        assertEquals(0, saleEntries())
        assertEquals(0, saleEvents())
    }

    /** Grava um investimento de 0,001 BTC aberto; o valor investido é o da compra a [price]. */
    private fun insertInvestment(
        customer: AuthenticatedCustomer,
        purchasedAt: String,
        price: String = "500000.00",
    ): UUID {
        val id = UUID.randomUUID()
        jdbc.update(
            """
            INSERT INTO investment (id, customer_id, purchased_at, invested_amount, purchase_price, quantity,
                status, origin, source_investment_id, created_at, liquidated_at)
            VALUES (?, ?, ?, ?, ?, 0.00100000, 'OPEN', 'PURCHASE', NULL, now(), NULL)
            """.trimIndent(),
            id,
            customer.id,
            Timestamp.from(Instant.parse(purchasedAt)),
            BigDecimal(price).multiply(BigDecimal("0.001")).setScale(2),
            BigDecimal(price),
        )
        return id
    }

    private fun openInvestmentIds(): List<UUID> =
        jdbc
            .queryForList(
                "SELECT id FROM investment WHERE status = 'OPEN' ORDER BY purchased_at, sequence",
                UUID::class.java,
            ).filterNotNull()

    private fun openInvestments(): Int = openInvestmentIds().size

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

    private fun saleEntries(): Int =
        jdbc.queryForObject(
            "SELECT count(*) FROM ledger_entry WHERE type IN ('REDEMPTION', 'REINVESTMENT')",
            Int::class.java,
        )!!

    private fun saleEvents(): Int =
        jdbc.queryForObject(
            "SELECT count(*) FROM outbox_event WHERE event_type = 'SALE_COMPLETED'",
            Int::class.java,
        )!!

    private fun isSaleEmail(message: JsonObject): Boolean = message.text("Subject") == "Venda de bitcoin confirmada"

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

    /** Fonte simulada: responde o ticker com [buyPrice] e [sellPrice], ou 500 se não [available]. */
    private class TickerSource : Dispatcher() {
        @Volatile
        var buyPrice: String = "500000.00"

        @Volatile
        var sellPrice: String = "510000.00"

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
                    """[{"pair":"BTC-BRL","high":"$sellPrice","low":"$buyPrice","vol":"1","last":"$sellPrice",""" +
                        """"buy":"$buyPrice","sell":"$sellPrice","open":"$sellPrice","date":1796655092}]""",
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
