package com.bitcoins.bootstrap.trading

import com.bitcoins.application.quotation.QuoteCache
import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.body
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.QuoteResponse
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Contrato HTTP de `GET /investments/position` (openapi.yaml; errors.md; spec.md US5), com a fonte
 * de cotação simulada e investimentos gravados com datas e preços conhecidos.
 */
class PositionApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var redis: StringRedisTemplate

    @Autowired
    private lateinit var cache: QuoteCache

    private val api by lazy { AccountApiClient(mockMvc) }

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        clearQuotes()
        source.available = true
        source.buyPrice = "550000.00"
        source.sellPrice = "551000.00"
    }

    @AfterTest
    fun restoreSource() {
        source.available = true
    }

    @Test
    fun `cenario 3 - cliente sem investimentos recebe 200 com lista vazia e a cotacao usada`() {
        val ana = api.registerAndLogin("ana@exemplo.com")

        val position = position(ana)

        assertEquals(emptyList(), position.investments)
        assertEquals(QuoteResponse("550000.00", "551000.00", SOURCE_DATE_SP, stale = false), position.quote)
    }

    @Test
    fun `cenarios 1 e 2 - cada investimento com seus dados, variacao e valor bruto pela cotacao de compra`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val gain = insertInvestment(ana, purchasedAt = "2026-01-01T12:00:00Z", price = "500000.00")
        val loss = insertInvestment(ana, purchasedAt = "2026-01-02T12:00:00Z", price = "611111.11")

        val position = position(ana)

        assertEquals(
            listOf(
                InvestmentResponse(
                    id = gain.toString(),
                    purchasedAt = "2026-01-01T09:00:00-03:00",
                    investedAmount = "500.00",
                    purchasePrice = "500000.00",
                    btcQuantity = "0.00100000",
                    variationPercent = "10.00",
                    currentGrossValue = "550.00",
                ),
                InvestmentResponse(
                    id = loss.toString(),
                    purchasedAt = "2026-01-02T09:00:00-03:00",
                    investedAmount = "500.00",
                    purchasePrice = "611111.11",
                    btcQuantity = "0.00100000",
                    // (550000 − 611111,11) / 611111,11 × 100 = −9,99999...: FLOOR dá −10,00.
                    variationPercent = "-10.00",
                    currentGrossValue = "550.00",
                ),
            ),
            position.investments,
        )
    }

    @Test
    fun `cenario 3a - ordem FIFO pela data de compra original, com o reinvestimento no meio`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        val liquidated = insertInvestment(ana, "2025-12-30T12:00:00Z", status = "LIQUIDATED")
        val first = insertInvestment(ana, "2026-01-01T12:00:00Z")
        val third = insertInvestment(ana, "2026-01-03T12:00:00Z")
        val reinvested = insertInvestment(ana, "2026-01-02T12:00:00Z", sourceInvestmentId = liquidated)

        val ids = position(ana).investments.map { UUID.fromString(it.id) }

        assertEquals(listOf(first, reinvested, third), ids)
    }

    @Test
    fun `cenario 4 - investimento liquidado nao aparece`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z", status = "LIQUIDATED")
        val open = insertInvestment(ana, "2026-01-02T12:00:00Z")

        assertEquals(listOf(open.toString()), position(ana).investments.map { it.id })
    }

    @Test
    fun `compra feita pela API aparece na posicao avaliada pelo preco de compra da fonte`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        api.deposit(ana, "1000.00")
        source.buyPrice = "500000.00"
        source.sellPrice = "500000.00"
        val purchase = ApiJson.decodeFromString(PurchaseResponse.serializer(), api.purchase(ana, "500.00").body())
        clearQuotes()
        source.buyPrice = "450000.00"

        val item = position(ana).investments.single()

        assertEquals(purchase.investmentId, item.id)
        assertEquals(purchase.occurredAt, item.purchasedAt)
        assertEquals("-10.00", item.variationPercent)
        assertEquals("450.00", item.currentGrossValue)
    }

    @Test
    fun `cenario 5 - fonte fora do ar avalia pela ultima cotacao conhecida com stale true`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")
        cache.storeLastKnown(lastKnown)
        source.available = false

        val position = position(ana)

        assertEquals(QuoteResponse("450000.00", "451000.00", "2026-12-07T13:00:00-03:00", stale = true), position.quote)
        val item = position.investments.single()
        assertEquals("-10.00", item.variationPercent)
        assertEquals("450.00", item.currentGrossValue)
    }

    @Test
    fun `sem nenhuma cotacao conhecida responde quote null e os campos de avaliacao null`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        insertInvestment(ana, "2026-01-01T12:00:00Z")
        source.available = false

        val result = api.position(ana.token)

        assertEquals(200, result.response.status, result.body())
        val json = ApiJson.parseToJsonElement(result.body()).jsonObject
        assertEquals(JsonNull, json["quote"])
        val item = json["investments"]!!.jsonArray.single().jsonObject
        assertEquals(JsonNull, item["variationPercent"])
        assertEquals(JsonNull, item["currentGrossValue"])
        val decoded = ApiJson.decodeFromString(PositionResponse.serializer(), result.body())
        assertEquals("500.00", decoded.investments.single().investedAmount)
    }

    @Test
    fun `cenario 6 - cada cliente ve apenas os seus investimentos`() {
        val ana = api.registerAndLogin("ana@exemplo.com", "Ana Souza")
        val bia = api.registerAndLogin("bia@exemplo.com", "Bia Lima")
        val ofAna = insertInvestment(ana, "2026-01-01T12:00:00Z")
        val ofBia = insertInvestment(bia, "2026-01-01T12:00:00Z")

        assertEquals(listOf(ofAna.toString()), position(ana).investments.map { it.id })
        assertEquals(listOf(ofBia.toString()), position(bia).investments.map { it.id })
    }

    @Test
    fun `sem token valido responde 401 UNAUTHENTICATED`() {
        listOf(null, "invalido").forEach { token ->
            val result = api.position(token)

            assertEquals(401, result.response.status)
            assertEquals(ErrorCode.UNAUTHENTICATED, error(result).code)
        }
    }

    private fun position(customer: AuthenticatedCustomer): PositionResponse {
        val result = api.position(customer.token)
        assertEquals(200, result.response.status, result.body())
        return ApiJson.decodeFromString(PositionResponse.serializer(), result.body())
    }

    /** Grava um investimento de 0,001 BTC e R$ 500,00 investidos; reinvestimento quando há origem. */
    private fun insertInvestment(
        customer: AuthenticatedCustomer,
        purchasedAt: String,
        price: String = "500000.00",
        status: String = "OPEN",
        sourceInvestmentId: UUID? = null,
    ): UUID {
        val id = UUID.randomUUID()
        val purchased = Timestamp.from(Instant.parse(purchasedAt))
        jdbc.update(
            """
            INSERT INTO investment (id, customer_id, purchased_at, invested_amount, purchase_price, quantity,
                status, origin, source_investment_id, created_at, liquidated_at)
            VALUES (?, ?, ?, 500.00, ?, 0.00100000, ?, ?, ?, now(), ?)
            """.trimIndent(),
            id,
            customer.id,
            purchased,
            BigDecimal(price),
            status,
            if (sourceInvestmentId == null) "PURCHASE" else "REINVESTMENT",
            sourceInvestmentId,
            if (status == "LIQUIDATED") Timestamp.from(Instant.now()) else null,
        )
        return id
    }

    private fun clearQuotes() {
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
    }

    private fun error(result: MvcResult): ErrorResponse =
        ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())

    private val lastKnown: Quote =
        (
            Quote.of(
                price("450000.00"),
                price("451000.00"),
                Instant.parse("2026-12-07T16:00:00Z"),
                Instant.parse("2026-12-07T16:00:01Z"),
            ) as Outcome.Success
        ).value

    private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value

    /** Fonte simulada: responde o ticker com [buyPrice] e [sellPrice], ou 500 se não [available]. */
    private class TickerSource : Dispatcher() {
        @Volatile
        var buyPrice: String = "550000.00"

        @Volatile
        var sellPrice: String = "551000.00"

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
                        """"buy":"$buyPrice","sell":"$sellPrice","open":"$sellPrice","date":$SOURCE_DATE}]""",
                ).build()
        }
    }

    companion object {
        private const val SOURCE_DATE = 1796655092L

        /** [SOURCE_DATE] como a API o devolve: ISO-8601 com o offset de America/Sao_Paulo. */
        private val SOURCE_DATE_SP: String =
            Instant
                .ofEpochSecond(SOURCE_DATE)
                .atZone(ZoneId.of("America/Sao_Paulo"))
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)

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
