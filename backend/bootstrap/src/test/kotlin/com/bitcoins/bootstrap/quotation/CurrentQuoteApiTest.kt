package com.bitcoins.bootstrap.quotation

import com.bitcoins.application.quotation.QuoteCache
import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.body
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.QuoteResponse
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import java.math.BigDecimal
import java.time.Instant
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Contrato HTTP de `GET /quotes/current` (openapi.yaml; errors.md), com a fonte simulada. */
class CurrentQuoteApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var redis: StringRedisTemplate

    @Autowired
    private lateinit var cache: QuoteCache

    private val api by lazy { AccountApiClient(mockMvc) }
    private lateinit var token: String

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        redis.keys("quote:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
        token = api.registerAndLogin("ana@exemplo.com").token
    }

    @Test
    fun `fonte disponivel responde 200 com os dois precos, a data da fonte e stale false`() {
        enqueueTicker()

        val result = currentQuote(token)

        assertEquals(200, result.response.status, result.body())
        assertEquals(
            QuoteResponse(buyPrice = "263899.00", sellPrice = "264100.00", quotedAt = SOURCE_DATE_SP, stale = false),
            ApiJson.decodeFromString(QuoteResponse.serializer(), result.body()),
        )
    }

    @Test
    fun `consultas seguintes reaproveitam a cotacao corrente sem ir a fonte (FR-017)`() {
        enqueueTicker()
        val requestsBefore = source.requestCount

        val first = currentQuote(token).body()
        val second = currentQuote(token).body()

        assertEquals(first, second)
        assertEquals(requestsBefore + 1, source.requestCount)
    }

    @Test
    fun `fonte indisponivel com cotacao anterior responde 200 com a ultima conhecida e stale true (FR-018)`() {
        cache.storeLastKnown(lastKnown)
        source.enqueue(
            MockResponse
                .Builder()
                .code(500)
                .body("erro")
                .build(),
        )

        val result = currentQuote(token)

        assertEquals(200, result.response.status, result.body())
        assertEquals(
            QuoteResponse(
                buyPrice = "250000.00",
                sellPrice = "251000.00",
                quotedAt = "2026-12-07T13:00:00-03:00",
                stale = true,
            ),
            ApiJson.decodeFromString(QuoteResponse.serializer(), result.body()),
        )
    }

    @Test
    fun `cotacao obtida da fonte vira a ultima conhecida usada quando a fonte cai`() {
        enqueueTicker()
        currentQuote(token)
        redis.delete("quote:current")
        redis.delete("quote:live:slot")
        source.enqueue(
            MockResponse
                .Builder()
                .code(500)
                .body("erro")
                .build(),
        )

        val result = ApiJson.decodeFromString(QuoteResponse.serializer(), currentQuote(token).body())

        assertEquals(QuoteResponse("263899.00", "264100.00", SOURCE_DATE_SP, stale = true), result)
    }

    @Test
    fun `fonte indisponivel sem cotacao conhecida responde 503 QUOTE_UNAVAILABLE`() {
        source.enqueue(
            MockResponse
                .Builder()
                .code(500)
                .body("erro")
                .build(),
        )

        val result = currentQuote(token)

        assertEquals(503, result.response.status, result.body())
        val error = ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())
        assertEquals(ErrorCode.QUOTE_UNAVAILABLE, error.code)
        assertEquals(ErrorCode.QUOTE_UNAVAILABLE.message, error.message)
    }

    @Test
    fun `sem token valido responde 401 UNAUTHENTICATED`() {
        listOf(null, "invalido").forEach { invalidToken ->
            val result = currentQuote(invalidToken)

            assertEquals(401, result.response.status)
            val error = ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())
            assertEquals(ErrorCode.UNAUTHENTICATED, error.code)
        }
    }

    private fun currentQuote(token: String?): MvcResult {
        val request = get("/api/v1/quotes/current")
        token?.let { request.header(HttpHeaders.AUTHORIZATION, "Bearer $it") }
        return mockMvc.perform(request).andReturn()
    }

    private fun enqueueTicker() {
        source.enqueue(
            MockResponse
                .Builder()
                .addHeader("Content-Type", "application/json")
                .body(
                    """[{"pair":"BTC-BRL","high":"265000.00000000","low":"260000.00000000","vol":"12.3",""" +
                        """"last":"264000.00000000","buy":"263899.00000000","sell":"264100.00000000",""" +
                        """"open":"262000.00000000","date":$SOURCE_DATE}]""",
                ).build(),
        )
    }

    private val lastKnown: Quote =
        (
            Quote.of(
                price("250000.00"),
                price("251000.00"),
                Instant.parse("2026-12-07T16:00:00Z"),
                Instant.parse("2026-12-07T16:00:01Z"),
            ) as Outcome.Success
        ).value

    private fun price(value: String): BitcoinPrice = (BitcoinPrice.of(BigDecimal(value)) as Outcome.Success).value

    companion object {
        private const val SOURCE_DATE = 1796655092L

        /** [SOURCE_DATE] como a API o devolve: ISO-8601 com o offset de America/Sao_Paulo. */
        private val SOURCE_DATE_SP: String =
            Instant
                .ofEpochSecond(SOURCE_DATE)
                .atZone(java.time.ZoneId.of("America/Sao_Paulo"))
                .format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME)

        private val source = MockWebServer().apply { start() }

        @JvmStatic
        @DynamicPropertySource
        fun quoteSource(registry: DynamicPropertyRegistry) {
            registry.add("bitcoins.quotation.source.base-url") { source.url("/").toString().trimEnd('/') }
        }
    }
}
